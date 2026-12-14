package com.velocompanion.companion.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.velocompanion.companion.ble.FrameTransport
import com.velocompanion.companion.ble.LinkLossReason
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.ble.TransportError
import com.velocompanion.companion.ble.TransportResult
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.PermissionGateway
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.BulkReassembler
import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.ReassemblyResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Состояние OS-bond глазами приложения (E01-REQ-50, G3). */
sealed interface CompanionBondState {

    /** Ещё не спрашивали. */
    data object Unknown : CompanionBondState

    /** ОС показывает системный диалог спаривания. */
    data object Bonding : CompanionBondState

    /** Bond есть: линк зашифрован, кадры проходят. */
    data object Bonded : CompanionBondState

    /**
     * Bond нужен. [encryptionRequiredByOs] — ОС уже отказала в доступе до
     * шифрования, то есть INV-12 исполняется самой ОС, а не кодом приложения.
     */
    data class Required(val encryptionRequiredByOs: Boolean) : CompanionBondState
}

/**
 * Что стало с нажатием «Сопрячь телефоны» (E01-REQ-80).
 *
 * Спаривание инициирует райдер кнопкой: приложение не подсовывает системный
 * диалог само (ADR-006, E01-REQ-50). Поэтому у попытки есть явный исход, и
 * экран говорит, что делать дальше, вместо молчания.
 */
sealed interface BondRequestResult {

    /** `createBond()` принят: ОС показывает системный диалог. */
    data object Requested : BondRequestResult

    /** Ещё не найден основной телефон: спаривать нечего. */
    data object NoPeer : BondRequestResult

    /** Нет `BLUETOOTH_CONNECT`: сначала шаг разрешений. */
    data object MissingPermissions : BondRequestResult

    /** ОС отказала в запуске спаривания (стек занят, адаптер выключился). */
    data object Refused : BondRequestResult
}

/**
 * `FrameTransport` поверх GATT-клиента `companion` (INV-1, INV-12, E01-REQ-42).
 *
 * Шов s03 не меняется: снаружи те же `state`/`incoming`/`send`/`close`. Внутри:
 * поиск `primary` по UUID сервиса через фасад платформы, подключение, системный
 * bond, подписка на характеристику кадров и запись с подтверждением.
 *
 * До bond подписка (CCCD с правами `ENCRYPTED_MITM`) отклоняется самой ОС со
 * статусом `GATT_INSUFFICIENT_ENCRYPTION` — именно это состояние показывает
 * [CompanionBondState.Required.encryptionRequiredByOs], и именно его проверяет
 * G3 на стенде. Приложение не обходит отказ, а просит ОС спариться.
 *
 * MTU не запрашивается (это s05): `attPayload` — 20 байт, `pair_request`
 * фрагментируется на шесть частей, `pair_proof` — на две (ADR-004).
 */
@SuppressLint("MissingPermission")
class BleCompanionTransport(
    context: Context,
    private val capabilities: PlatformCapabilities,
    private val permissions: PermissionGateway,
    private val clock: MonotonicClock,
    /**
     * Адрес пира из записи пары (ADR-006, шаг 3 порядка сессии): провайдер
     * читается в момент старта скана, чтобы только что сохранённая пара
     * подхватилась без пересоздания транспорта. `null` — пары нет.
     */
    private val expectedPeerAddress: () -> String?,
) : FrameTransport {

    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reassembler = BulkReassembler()

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    override val state: StateFlow<LinkState> = _state.asStateFlow()

    private val _bond = MutableStateFlow<CompanionBondState>(CompanionBondState.Unknown)
    val bond: StateFlow<CompanionBondState> = _bond.asStateFlow()

    private val incomingChannel = Channel<Frame>(capacity = INCOMING_CAPACITY)
    override val incoming: Flow<Frame> = incomingChannel.receiveAsFlow()

    private val _peerAddress = MutableStateFlow<String?>(null)

    /**
     * BLE-адрес подключённого `primary` (ADR-006, правило идентичности).
     * Адрес приходит из линка, а не из кадра; `null` — соединения нет.
     */
    val peerAddress: StateFlow<String?> = _peerAddress.asStateFlow()

    private val outgoing = Channel<Frame>(capacity = OUTGOING_CAPACITY)
    private val writeLock = Mutex()

    private var scanner: BluetoothLeScanner? = null
    private var selector: PeerSelector = PeerSelector(null)
    private var gatt: BluetoothGatt? = null

    /**
     * Устройство, найденное сканом, до и после подключения.
     *
     * Нужно кнопке «Сопрячь телефоны»: `createBond()` вызывается по нажатию
     * райдера, а адрес есть уже на первом результате скана — до `gatt`.
     */
    private var foundDevice: BluetoothDevice? = null
    private var frameCharacteristic: BluetoothGattCharacteristic? = null
    private var configurationDescriptor: BluetoothGattDescriptor? = null
    private var messageId: Int = 0
    private var writerJob: Job? = null
    private var writeCompletion: CompletableDeferred<Int>? = null
    private var receiverRegistered: Boolean = false

    /** Начать поиск `primary`; вызывается действием райдера. */
    fun startScan(): LinkStartResult {
        if (_state.value is LinkState.Closed) return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        val access = permissions.bleAccess(setOf(BleAccess.SCAN, BleAccess.CONNECT))
        if (access !is PermissionState.Granted) {
            return LinkStartResult.Refused(LinkStartFailure.PERMISSION_DENIED)
        }
        val manager = appContext.getSystemService(BluetoothManager::class.java)
            ?: return LinkStartResult.Refused(LinkStartFailure.NO_ADAPTER)
        val adapter = manager.adapter
            ?: return LinkStartResult.Refused(LinkStartFailure.NO_ADAPTER)
        if (!adapter.isEnabled) return LinkStartResult.Refused(LinkStartFailure.BLUETOOTH_OFF)
        val leScanner = adapter.bluetoothLeScanner
            ?: return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        scanner = leScanner
        selector = PeerSelector(expectedPeerAddress())
        _state.value = LinkState.Connecting
        leScanner.startScan(scanFilters(), scanSettings(), scanCallback)
        writerJob = scope.launch { writeLoop() }
        return LinkStartResult.Started
    }

    override suspend fun send(frame: Frame): TransportResult {
        when (_state.value) {
            is LinkState.Closed -> return TransportResult.Rejected(TransportError.Closed)
            is LinkState.Lost -> return TransportResult.Rejected(TransportError.NotConnected)
            is LinkState.Idle, is LinkState.Connecting ->
                return TransportResult.Rejected(TransportError.NotConnected)

            is LinkState.Live -> Unit
        }
        return try {
            outgoing.send(frame)
            TransportResult.Accepted
        } catch (closed: ClosedSendChannelException) {
            TransportResult.Rejected(TransportError.Closed)
        }
    }

    fun stop() {
        if (_state.value is LinkState.Closed) return
        scanner?.stopScan(scanCallback)
        scanner = null
        gatt?.close()
        gatt = null
        foundDevice = null
        unregisterBondReceiver()
        writerJob?.cancel()
        writerJob = null
        incomingChannel.close()
        outgoing.close()
        _state.value = LinkState.Closed
    }

    override suspend fun close() {
        stop()
        scope.cancel()
    }

    /**
     * Системное спаривание по нажатию райдера (E01-REQ-80, ADR-006).
     *
     * Раньше здесь был только текст «нужно спаривание»: райдер должен был сам
     * догадаться уйти в настройки. Теперь кнопка вызывает `createBond()` у
     * найденного устройства, а состояние `Bonding` показывает, что диалог ОС
     * уже на экране. Автоматического вызова нет ни на одном пути.
     */
    @SuppressLint("MissingPermission")
    fun createBond(): BondRequestResult {
        if (permissions.bleAccess(setOf(BleAccess.CONNECT)) !is PermissionState.Granted) {
            return BondRequestResult.MissingPermissions
        }
        val device = gatt?.device ?: foundDevice ?: return BondRequestResult.NoPeer
        if (device.bondState == BluetoothDevice.BOND_BONDED) {
            _bond.value = CompanionBondState.Bonded
            return BondRequestResult.Requested
        }
        val started = runCatching { device.createBond() }.getOrDefault(false)
        if (!started) return BondRequestResult.Refused
        _bond.value = CompanionBondState.Bonding
        return BondRequestResult.Requested
    }

    private fun scanFilters(): List<ScanFilter> = listOf(
        ScanFilter.Builder().apply {
            setServiceUuid(ParcelUuid(LinkUuids.SERVICE))
            // Запись пары знает адрес — фильтруем по нему, а не по первому
            // рекламирующему: иначе на стенде с двумя primary выбор случаен (N-1).
            selector.scanAddress?.let { setDeviceAddress(it) }
        }.build(),
    )

    private fun scanSettings(): ScanSettings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
        .build()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            // Фильтр по адресу — не единственная защита: результат сверяется ещё
            // раз, и чужой не останавливает скан, а игнорируется.
            if (!selector.accepts(result.device.address)) return
            scanner?.stopScan(this)
            scanner = null
            foundDevice = result.device
            connect(result.device)
        }

        override fun onScanFailed(errorCode: Int) {
            markLost(LinkLossReason.CONNECTION_FAILED)
        }
    }

    private fun connect(device: BluetoothDevice) {
        _state.value = LinkState.Connecting
        gatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        registerBondReceiver()
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(connection: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _peerAddress.value = connection.device.address
                    connection.discoverServices()
                }

                BluetoothProfile.STATE_DISCONNECTED -> markLost(
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        LinkLossReason.PEER_CLOSED
                    } else {
                        LinkLossReason.LINK_ERROR
                    },
                )
            }
        }

        override fun onServicesDiscovered(connection: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                markLost(LinkLossReason.CONNECTION_FAILED)
                return
            }
            val service = connection.getService(LinkUuids.SERVICE)
            val characteristic = service?.getCharacteristic(LinkUuids.FRAME)
            val descriptor = characteristic?.getDescriptor(LinkUuids.CLIENT_CONFIGURATION)
            if (characteristic == null || descriptor == null) {
                markLost(LinkLossReason.CONNECTION_FAILED)
                return
            }
            frameCharacteristic = characteristic
            configurationDescriptor = descriptor
            connection.setCharacteristicNotification(characteristic, true)
            // Подписка до bond: ОС откажет, и этот отказ — доказательство INV-12.
            subscribe(connection, descriptor)
            // Спаривание инициирует райдер (или онбординг s06), а не приложение:
            // после потери пары мы показываем состояние, а не подсовываем
            // системный диалог (E01-REQ-50, INV-5).
            _bond.value = if (connection.device.bondState == BluetoothDevice.BOND_BONDED) {
                CompanionBondState.Bonded
            } else {
                CompanionBondState.Required(encryptionRequiredByOs = false)
            }
        }

        override fun onDescriptorWrite(
            connection: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (descriptor.uuid != LinkUuids.CLIENT_CONFIGURATION) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _bond.value = CompanionBondState.Bonded
                _state.value = LinkState.Live(ATT_PAYLOAD_BYTES)
            } else if (status == BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION) {
                _bond.value = CompanionBondState.Required(encryptionRequiredByOs = true)
            }
        }

        override fun onCharacteristicWrite(
            connection: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (characteristic.uuid != LinkUuids.FRAME) return
            writeCompletion?.complete(status)
            writeCompletion = null
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            connection: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid != LinkUuids.FRAME) return
            acceptFrameBytes(characteristic.value ?: return)
        }
    }

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)) {
                BluetoothDevice.BOND_BONDED -> {
                    _bond.value = CompanionBondState.Bonded
                    val connection = gatt ?: return
                    val descriptor = configurationDescriptor ?: return
                    subscribe(connection, descriptor)
                }

                BluetoothDevice.BOND_BONDING -> _bond.value = CompanionBondState.Bonding

                BluetoothDevice.BOND_NONE -> {
                    val wasBonded = _bond.value is CompanionBondState.Bonded
                    _bond.value = CompanionBondState.Required(encryptionRequiredByOs = wasBonded)
                }
            }
        }
    }

    private fun registerBondReceiver() {
        if (receiverRegistered) return
        ContextCompat.registerReceiver(
            appContext,
            bondReceiver,
            IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    private fun unregisterBondReceiver() {
        if (!receiverRegistered) return
        appContext.unregisterReceiver(bondReceiver)
        receiverRegistered = false
    }

    @Suppress("DEPRECATION")
    private fun subscribe(connection: BluetoothGatt, descriptor: BluetoothGattDescriptor) {
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        connection.writeDescriptor(descriptor)
    }

    private fun acceptFrameBytes(bytes: ByteArray) {
        val decoded = FrameCodec.decode(bytes)
        if (decoded !is DecodeResult.Decoded) return
        val acceptance = reassembler.accept(decoded.frame, clock.nowMillis())
        val complete = acceptance.result as? ReassemblyResult.Complete ?: return
        incomingChannel.trySend(complete.frame)
    }

    private suspend fun writeLoop() {
        for (frame in outgoing) {
            val fragments = fragmentsFor(frame)
            for (fragment in fragments) {
                val status = writeOne(FrameCodec.encode(fragment))
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    markLost(LinkLossReason.LINK_ERROR)
                    return
                }
            }
        }
    }

    private suspend fun writeOne(bytes: ByteArray): Int =
        withTimeoutOrNull(WRITE_TIMEOUT_MILLIS) {
            val completion = CompletableDeferred<Int>()
            writeCompletion = completion
            writeLock.withLock {
                val connection = gatt
                val characteristic = frameCharacteristic
                if (connection == null || characteristic == null) {
                    completion.complete(BluetoothGatt.GATT_FAILURE)
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = bytes
                    if (!connection.writeCharacteristic(characteristic)) {
                        completion.complete(BluetoothGatt.GATT_FAILURE)
                    }
                }
            }
            completion.await()
        } ?: BluetoothGatt.GATT_FAILURE

    private fun fragmentsFor(frame: Frame): List<Frame> {
        val total = FrameCodec.encode(frame).size
        if (!frame.type.isBulk || total <= ATT_PAYLOAD_BYTES) return listOf(frame)
        val id = messageId
        messageId = (messageId + 1) and 0xFF
        return BulkFragmenter.fragment(frame, ATT_PAYLOAD_BYTES, id)
    }

    private fun markLost(reason: LinkLossReason) {
        if (_state.value is LinkState.Closed) return
        _peerAddress.value = null
        _state.value = LinkState.Lost(reason)
        gatt?.close()
        gatt = null
        unregisterBondReceiver()
        incomingChannel.close()
        outgoing.close()
        writerJob?.cancel()
        writerJob = null
    }

    private companion object {
        /** `attPayload` при MTU 23; переговоры MTU — s05. */
        const val ATT_PAYLOAD_BYTES: Int = 20
        const val INCOMING_CAPACITY: Int = 32
        const val OUTGOING_CAPACITY: Int = 16
        const val WRITE_TIMEOUT_MILLIS: Long = 2_000L
    }
}
