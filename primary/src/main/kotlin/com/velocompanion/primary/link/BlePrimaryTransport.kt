package com.velocompanion.primary.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.ParcelUuid
import com.velocompanion.primary.ble.FrameTransport
import com.velocompanion.primary.ble.LinkLossReason
import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.ble.TransportError
import com.velocompanion.primary.ble.TransportResult
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.PermissionGateway
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.BulkReassembler
import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * `FrameTransport` поверх GATT-сервера `primary` (INV-1, INV-12, E01-REQ-41/42).
 *
 * Реализация подключается к шву s03 без его изменения: снаружи те же
 * `state`/`incoming`/`send`/`close`, внутри — сервер, реклама и характеристики.
 * Кадры несутся только характеристикой кадров, объявленной с
 * `PERMISSION_READ_ENCRYPTED_MITM` и `PERMISSION_WRITE_ENCRYPTED_MITM`: до
 * шифрования ОС отклоняет доступ, и приложение не может это обойти (INV-12).
 * Отдельная характеристика обнаружения читается без bond и несёт одну
 * публичную строку версии (E01-REQ-42).
 *
 * MTU здесь не запрашивается: `attPayload` — 20 байт по умолчанию, `pair_proof`
 * при этом идёт двумя фрагментами (ADR-004). Переговоры MTU — история s05.
 *
 * Сборка входящих и нарезка исходящих — `BulkReassembler`/`BulkFragmenter` из
 * `:protocol`: транспорт не разбирает кадры сам.
 */
@SuppressLint("MissingPermission")
class BlePrimaryTransport(
    context: Context,
    private val capabilities: PlatformCapabilities,
    private val permissions: PermissionGateway,
    private val clock: MonotonicClock,
) : FrameTransport {

    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reassembler = BulkReassembler()

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    override val state: StateFlow<LinkState> = _state.asStateFlow()

    private val incomingChannel = Channel<Frame>(capacity = INCOMING_CAPACITY)
    override val incoming: Flow<Frame> = incomingChannel.receiveAsFlow()

    private val _peerAddress = MutableStateFlow<String?>(null)

    /**
     * BLE-адрес подключившегося централа (ADR-006, правило идентичности).
     * Адрес приходит из линка, а не из кадра, поэтому именно он решает, та ли
     * это пара; `null` — соединения нет.
     */
    val peerAddress: StateFlow<String?> = _peerAddress.asStateFlow()

    private val outgoing = Channel<Frame>(capacity = OUTGOING_CAPACITY)
    private val notifyLock = Mutex()

    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var frameCharacteristic: BluetoothGattCharacteristic? = null
    private var central: BluetoothDevice? = null
    private var messageId: Int = 0
    private var writerJob: Job? = null

    /**
     * Поднять сервер и рекламу. Повторный вызов после [close] не работает —
     * транспорт живёт столько же, сколько одна сессия связки.
     */
    fun start(): LinkStartResult {
        if (_state.value is LinkState.Closed) return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        val access = permissions.bleAccess(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT))
        if (access !is PermissionState.Granted) {
            return LinkStartResult.Refused(LinkStartFailure.PERMISSION_DENIED)
        }
        val manager = appContext.getSystemService(BluetoothManager::class.java)
            ?: return LinkStartResult.Refused(LinkStartFailure.NO_ADAPTER)
        val adapter = manager.adapter
            ?: return LinkStartResult.Refused(LinkStartFailure.NO_ADAPTER)
        if (!adapter.isEnabled) return LinkStartResult.Refused(LinkStartFailure.BLUETOOTH_OFF)
        if (!capabilities.supportsLeAdvertising) {
            return LinkStartResult.Refused(LinkStartFailure.NO_LE_ADVERTISER)
        }
        val leAdvertiser = adapter.bluetoothLeAdvertiser
            ?: return LinkStartResult.Refused(LinkStartFailure.NO_LE_ADVERTISER)

        val gattServer = manager.openGattServer(appContext, gattCallback)
            ?: return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        if (!gattServer.addService(buildService())) {
            gattServer.close()
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        server = gattServer
        advertiser = leAdvertiser
        leAdvertiser.startAdvertising(advertiseSettings(), advertiseData(), scanResponse(), advertiseCallback)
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
        } catch (closed: kotlinx.coroutines.channels.ClosedSendChannelException) {
            TransportResult.Rejected(TransportError.Closed)
        }
    }

    /** Остановить рекламу и сервер; кадры больше не принимаются. */
    fun stop() {
        if (_state.value is LinkState.Closed) return
        advertiser?.stopAdvertising(advertiseCallback)
        advertiser = null
        server?.close()
        server = null
        central = null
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

    private fun buildService(): BluetoothGattService {
        val encrypted = BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED_MITM or
            BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED_MITM
        val service = BluetoothGattService(
            LinkUuids.SERVICE,
            BluetoothGattService.SERVICE_TYPE_PRIMARY,
        )
        val frames = BluetoothGattCharacteristic(
            LinkUuids.FRAME,
            BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            encrypted,
        )
        frames.addDescriptor(
            BluetoothGattDescriptor(LinkUuids.CLIENT_CONFIGURATION, encrypted),
        )
        val discovery = BluetoothGattCharacteristic(
            LinkUuids.DISCOVERY,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        discovery.value = LinkUuids.DISCOVERY_VALUE.toByteArray(Charsets.UTF_8)
        service.addCharacteristic(frames)
        service.addCharacteristic(discovery)
        frameCharacteristic = frames
        return service
    }

    private fun advertiseSettings(): AdvertiseSettings = AdvertiseSettings.Builder()
        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
        .setConnectable(true)
        .setTimeout(0)
        .build()

    private fun advertiseData(): AdvertiseData = AdvertiseData.Builder()
        .addServiceUuid(ParcelUuid(LinkUuids.SERVICE))
        .setIncludeDeviceName(false)
        .build()

    private fun scanResponse(): AdvertiseData = AdvertiseData.Builder()
        .setIncludeDeviceName(true)
        .build()

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            markLost(LinkLossReason.CONNECTION_FAILED)
        }
    }

    private val gattCallback = object : BluetoothGattServerCallback() {

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    // Второй централ при живом первом не получает линк: гейт пары
                    // привязан к одному соединению, и подмена `central` открыла бы
                    // поток без доказательства (F-7, A-2).
                    val current = central
                    if (current != null && current != device) {
                        server?.cancelConnection(device)
                        return
                    }
                    central = device
                    _peerAddress.value = device.address
                    if (_state.value !is LinkState.Live) _state.value = LinkState.Connecting
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (central == device) {
                        markLost(
                            if (status == BluetoothGatt.GATT_SUCCESS) {
                                LinkLossReason.PEER_CLOSED
                            } else {
                                LinkLossReason.LINK_ERROR
                            },
                        )
                    }
                }
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            val value = if (characteristic.uuid == LinkUuids.DISCOVERY) {
                LinkUuids.DISCOVERY_VALUE.toByteArray(Charsets.UTF_8)
            } else {
                ByteArray(0)
            }
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray,
        ) {
            var status = BluetoothGatt.GATT_FAILURE
            if (characteristic.uuid == LinkUuids.FRAME && !preparedWrite && offset == 0) {
                status = acceptFrameBytes(value)
            }
            if (responseNeeded) {
                server?.sendResponse(device, requestId, status, offset, null)
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray,
        ) {
            var status = BluetoothGatt.GATT_FAILURE
            if (descriptor.uuid == LinkUuids.CLIENT_CONFIGURATION && !preparedWrite && offset == 0) {
                status = BluetoothGatt.GATT_SUCCESS
                // Подписка оформлена — значит линк уже зашифрован (права CCCD
                // те же ENCRYPTED_MITM), и поток можно считать открытым по паре.
                _state.value = LinkState.Live(ATT_PAYLOAD_BYTES)
            }
            if (responseNeeded) {
                server?.sendResponse(device, requestId, status, offset, null)
            }
        }
    }

    private fun acceptFrameBytes(bytes: ByteArray): Int {
        val decoded = FrameCodec.decode(bytes)
        if (decoded !is DecodeResult.Decoded) return BluetoothGatt.GATT_FAILURE
        val acceptance = reassembler.accept(decoded.frame, clock.nowMillis())
        val complete = acceptance.result as? com.velocompanion.protocol.ReassemblyResult.Complete
            ?: return BluetoothGatt.GATT_SUCCESS
        incomingChannel.trySend(complete.frame)
        return BluetoothGatt.GATT_SUCCESS
    }

    private suspend fun writeLoop() {
        for (frame in outgoing) {
            val device = central ?: continue
            val gattServer = server ?: continue
            val characteristic = frameCharacteristic ?: continue
            val fragments = fragmentsFor(frame)
            var accepted = true
            for (fragment in fragments) {
                val sent = notifyLock.withLock {
                    notifyFrame(gattServer, device, characteristic, FrameCodec.encode(fragment))
                }
                if (!sent) {
                    accepted = false
                    break
                }
            }
            if (!accepted) {
                markLost(LinkLossReason.LINK_ERROR)
                return
            }
        }
    }

    private fun fragmentsFor(frame: Frame): List<Frame> {
        val total = FrameCodec.encode(frame).size
        if (!frame.type.isBulk || total <= ATT_PAYLOAD_BYTES) return listOf(frame)
        val id = messageId
        messageId = (messageId + 1) and 0xFF
        return BulkFragmenter.fragment(frame, ATT_PAYLOAD_BYTES, id)
    }

    @Suppress("DEPRECATION")
    private fun notifyFrame(
        gattServer: BluetoothGattServer,
        device: BluetoothDevice,
        characteristic: BluetoothGattCharacteristic,
        bytes: ByteArray,
    ): Boolean {
        characteristic.value = bytes
        return gattServer.notifyCharacteristicChanged(device, characteristic, false)
    }

    private fun markLost(reason: LinkLossReason) {
        if (_state.value is LinkState.Closed) return
        central = null
        _peerAddress.value = null
        _state.value = LinkState.Lost(reason)
        // Контракт шва: на Lost поток завершается; переподключение — история s05,
        // поэтому транспорт на этом заканчивается, а не переиспользуется.
        incomingChannel.close()
        outgoing.close()
        writerJob?.cancel()
        writerJob = null
    }

    private companion object {
        /** `attPayload` при MTU 23 (ADR-004); переговоры MTU — s05. */
        const val ATT_PAYLOAD_BYTES: Int = 20
        const val INCOMING_CAPACITY: Int = 32
        const val OUTGOING_CAPACITY: Int = 16
    }
}
