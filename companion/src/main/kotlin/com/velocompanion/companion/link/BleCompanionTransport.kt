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
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.velocompanion.companion.ble.FrameTransport
import com.velocompanion.companion.ble.LinkLossReason
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.ble.TransportError
import com.velocompanion.companion.ble.TransportResult
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.pairing.PeerBond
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * `FrameTransport` on top of the GATT client of `companion` (INV-1, INV-12, AD-6).
 *
 * The seam (s03) does not change: the same `state`/`incoming`/`send`/`close`, and
 * inside a scan, a client and three characteristics. Frames travel only over the
 * frame characteristic, which the primary declared with
 * `PERMISSION_READ_ENCRYPTED_MITM` / `PERMISSION_WRITE_ENCRYPTED_MITM`: before
 * encryption the OS refuses the subscription and the app cannot work around it
 * (INV-12).
 *
 * The order is **GATT first, bond second** (ADR-006):
 *
 * 1. The scan finds the primary by service UUID, GATT connects unencrypted.
 * 2. Before the bond this side writes the `announce` characteristic —
 *    `[len:u8][name:UTF-8 ≤ 20]`, at most one write per second, nothing but the
 *    name — so the primary can show "found the phone on the bars" (R41). The
 *    name is cleared on disconnect and is never used for identity.
 * 3. `createBond()` is **not** called here: the rider pairs the found device on
 *    the primary (R42), and both phones show the system passkey dialog.
 * 4. After `BOND_BONDED` the `CCCD` subscription is retried and succeeds; the
 *    link becomes [LinkState.Live] and `hello` goes out.
 *
 * A pair made by hand in the Android settings arrives as `BOND_BONDED` already:
 * the subscription is written right after service discovery, without a second
 * ceremony (ADR-006).
 *
 * MTU is not negotiated here: `attPayload` stays 20 bytes, so bulk frames are
 * fragmented by `:protocol` (ADR-004).
 */
@SuppressLint("MissingPermission")
class BleCompanionTransport(
    context: Context,
    private val capabilities: PlatformCapabilities,
    private val permissions: PermissionGateway,
    private val clock: MonotonicClock,
    /**
     * Address of the recorded peer (ADR-006): the scan then takes exactly that
     * device instead of the first one advertising the service. `null` — no pair
     * yet, the first result wins. Read at scan start, so a pair saved a moment
     * ago is picked up without recreating the transport.
     */
    private val expectedPeerAddress: () -> String?,
    /**
     * The app's scan budget; the OS limit is five starts per 30 s **per app**,
     * so it has to outlive one transport: the graph owns the instance and hands
     * the same one to every attempt.
     */
    private val scanThrottle: ScanThrottle = ScanThrottle(),
) : FrameTransport {

    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reassembler = BulkReassembler()

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    override val state: StateFlow<LinkState> = _state.asStateFlow()

    private val _bond = MutableStateFlow(PeerBond.NONE)

    /** Bond state of the connected primary, as the OS broadcasts it (R43). */
    val bond: StateFlow<PeerBond> = _bond.asStateFlow()

    private val incomingChannel = Channel<Frame>(capacity = INCOMING_CAPACITY)
    override val incoming: Flow<Frame> = incomingChannel.receiveAsFlow()

    private val _peer = MutableStateFlow<PairingPeer?>(null)

    /**
     * The connected primary: its BLE identity address (the only fact the OS gives
     * us) and the system device name, if one was readable. Display material only
     * — identity never uses the name.
     */
    val peer: StateFlow<PairingPeer?> = _peer.asStateFlow()

    private val outgoing = Channel<Frame>(capacity = OUTGOING_CAPACITY)
    private val writeLock = Mutex()

    private var scanner: BluetoothLeScanner? = null
    private var selector: PeerSelector = PeerSelector(null)
    private var gatt: BluetoothGatt? = null
    private var frameCharacteristic: BluetoothGattCharacteristic? = null
    private var announceCharacteristic: BluetoothGattCharacteristic? = null
    private var configurationDescriptor: BluetoothGattDescriptor? = null
    private var messageId: Int = 0
    private var writerJob: Job? = null
    private var announceJob: Job? = null
    private var writeCompletion: CompletableDeferred<Int>? = null
    private var receiverRegistered: Boolean = false

    /** `true` once the `CCCD` write of this link went through: the link may go live. */
    private var subscribed: Boolean = false

    /** Refused `writeDescriptor` calls of this link, so a stuck stack cannot spin. */
    private var subscribeRetries: Int = 0

    private val _startFailure = MutableStateFlow<LinkStartResult.Refused?>(null)

    /**
     * Почему поиск не пошёл, если платформа отказала уже после запуска.
     *
     * До вызова виден только один отказ — израсходованный бюджет запусков (его
     * ловит `startScan()`); всё остальное приходит позже в `onScanFailed(code)`,
     * и без этого потока экран продолжал бы показывать «Ищем…» при мёртвом
     * скане. Значение переживает переход в `Lost`: райдеру нужно прочитать
     * причину, а не увидеть, как она мигает и исчезает.
     */
    val startFailure: StateFlow<LinkStartResult.Refused?> = _startFailure.asStateFlow()

    /** Start the search for the primary; called by the rider's action. */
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
        val now = clock.nowMillis()
        // The only refusal visible before the call: the public SDK's
        // `startScan(filters, settings, callback)` returns `void`, not a
        // boolean, so «система не приняла запуск» either shows up in the budget
        // here or in `onScanFailed(code)` right after. Without this check a
        // throttled retry would look like a running search all over again.
        scanThrottle.startRefusal(now)?.let { return it }
        scanThrottle.record(now)
        selector = PeerSelector(expectedPeerAddress())
        // Никакого `setDeviceAddress`: поиск идёт по service UUID, адрес — только
        // проверка идентичности (PeerSelector, INV-20).
        selector.onScanStarted(now)
        scanner = leScanner
        leScanner.startScan(scanFilters(), scanSettings(), scanCallback)
        _startFailure.value = null
        _state.value = LinkState.Connecting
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
        unregisterBondReceiver()
        stopAnnouncing()
        writerJob?.cancel()
        writerJob = null
        subscribed = false
        subscribeRetries = 0
        _peer.value = null
        _bond.value = PeerBond.NONE
        incomingChannel.close()
        outgoing.close()
        _state.value = LinkState.Closed
    }

    override suspend fun close() {
        stop()
        scope.cancel()
    }

    /**
     * Только service UUID, без адреса (ADR-006, INV-20).
     *
     * Записанный адрес в фильтре запирал поиск: приватный адрес меняется, а
     * запись может остаться от прошлого телефона, и тогда скан не отдаёт ничего
     * вовсе. Адрес проверяется на каждом результате — [PeerSelector.choose].
     */
    private fun scanFilters(): List<ScanFilter> = listOf(
        ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(LinkUuids.SERVICE))
            .build(),
    )

    private fun scanSettings(): ScanSettings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
        .build()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            // Адрес — проверка идентичности, а не фильтр: несовпадение означает
            // «продолжай искать», а не «поиск закончен». Совпадающий адрес
            // берётся сразу, чужой — после 10 секунд без совпадений, чтобы
            // райдер увидел «это не та пара», а не пустое окно.
            if (selector.choose(result.device.address, clock.nowMillis()) == null) return
            scanner?.stopScan(this)
            scanner = null
            connect(result.device)
        }

        override fun onScanFailed(errorCode: Int) {
            // Отказ приходит уже после принятого запуска: без явного состояния
            // экран продолжал бы считать секунды мёртвого поиска.
            val refused = LinkStartResult.Refused(scanFailure(errorCode), errorCode)
            _startFailure.value = refused
            scanner?.stopScan(this)
            scanner = null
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
                    // The bond state is readable as soon as the link exists, and
                    // it decides "waiting for the primary" versus "bonded": the
                    // screen must not flash "the pair is lost" at a phone that
                    // was paired by hand in the Android settings (ADR-006).
                    _bond.value = bondOf(connection.device)
                    _peer.value = PairingPeer(
                        address = connection.device.address,
                        name = runCatching { connection.device.name }.getOrNull().orEmpty(),
                    )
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
            announceCharacteristic = service.getCharacteristic(LinkUuids.ANNOUNCE)
            // The bond may already exist — made by hand in the Android settings,
            // or kept from the previous session. Then the order is simply
            // GATT → subscribe → `hello`, with no second pairing (ADR-006).
            val bond = bondOf(connection.device)
            _bond.value = bond
            if (bond == PeerBond.BONDED) {
                applyBond(bond)
            } else {
                startAnnouncing()
            }
        }

        override fun onDescriptorWrite(
            connection: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (descriptor.uuid != LinkUuids.CLIENT_CONFIGURATION) return
            when (status) {
                BluetoothGatt.GATT_SUCCESS -> {
                    // A subscription means the link is already encrypted, so the
                    // bond exists: nothing is announced any more.
                    subscribed = true
                    subscribeRetries = 0
                    stopAnnouncing()
                    _bond.value = PeerBond.BONDED
                    _state.value = LinkState.Live(ATT_PAYLOAD_BYTES)
                }

                // Expected before the bond: the OS refuses the encrypted CCCD.
                // The rider pairs on the primary, and the bond broadcast below
                // repeats the subscription — that repetition is what lets
                // `hello` leave at all (ADR-006 step 4). A stack that reports
                // both facts at once is retried here instead of waiting a round.
                BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> {
                    val bond = bondOf(connection.device)
                    _bond.value = bond
                    applyBond(bond)
                }

                else -> markLost(LinkLossReason.CONNECTION_FAILED)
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

    /**
     * The OS bond changes arrive as a broadcast: the rider accepts the passkey
     * outside our process, and the OS is the only source of truth (R43).
     */
    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            val device = IntentCompat.getParcelableExtra(
                intent,
                BluetoothDevice.EXTRA_DEVICE,
                BluetoothDevice::class.java,
            ) ?: return
            val current = gatt?.device ?: return
            if (device.address != current.address) return
            val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
            when (state) {
                BluetoothDevice.BOND_BONDED -> {
                    _bond.value = PeerBond.BONDED
                    stopAnnouncing()
                    // The subscription the OS refused before the bond is written
                    // again here, and only then can `hello` follow: this is the
                    // event that proves the pair is ready (ADR-006 step 4).
                    applyBond(PeerBond.BONDED)
                }

                BluetoothDevice.BOND_BONDING -> _bond.value = PeerBond.BONDING
                else -> _bond.value = PeerBond.NONE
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
        try {
            appContext.unregisterReceiver(bondReceiver)
        } catch (notRegistered: IllegalArgumentException) {
            // The receiver was already gone: nothing to release.
        }
        receiverRegistered = false
    }

    /**
     * `announce` while the bond is missing: `[len:u8][name:UTF-8 ≤ 20]`, at most
     * one write per second, nothing but the name (ADR-006, R41).
     *
     * The loop stops on the bond, on `Live` and on disconnect, and the name is
     * never used for identity.
     */
    private fun startAnnouncing() {
        val characteristic = announceCharacteristic ?: return
        if (announceJob?.isActive == true) return
        announceJob = scope.launch {
            while (isActive) {
                writeAnnounce(characteristic)
                delay(LinkUuids.ANNOUNCE_MIN_INTERVAL_MILLIS)
            }
        }
    }

    private fun stopAnnouncing() {
        announceJob?.cancel()
        announceJob = null
    }

    @Suppress("DEPRECATION")
    private fun writeAnnounce(characteristic: BluetoothGattCharacteristic) {
        val connection = gatt ?: return
        val payload = announcePayload()
        characteristic.value = payload
        characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        runCatching { connection.writeCharacteristic(characteristic) }
    }

    /** The announced name: this phone's model, cut to 20 UTF-8 bytes. */
    private fun announcePayload(): ByteArray {
        val model = runCatching { Build.MODEL }.getOrNull().orEmpty()
        val bytes = fitAnnounceName(model).toByteArray(Charsets.UTF_8)
        return ByteArray(bytes.size + 1).also { out ->
            out[0] = bytes.size.toByte()
            bytes.copyInto(out, destinationOffset = 1)
        }
    }

    /**
     * Cut [name] so that its UTF-8 encoding fits
     * [LinkUuids.ANNOUNCE_NAME_MAX_BYTES]: whole characters only, never half of
     * a code point. A blank model falls back to a fixed short name.
     */
    private fun fitAnnounceName(name: String): String {
        val limit = LinkUuids.ANNOUNCE_NAME_MAX_BYTES
        val fitted = StringBuilder()
        for (character in name) {
            val candidate = fitted.toString() + character
            if (candidate.toByteArray(Charsets.UTF_8).size > limit) break
            fitted.append(character)
        }
        return fitted.toString().ifBlank { ANNOUNCE_FALLBACK_NAME }
    }

    /**
     * The bond is ready: write the frame `CCCD` — now, or after discovery when the
     * descriptor is not known yet (ADR-006 step 4).
     *
     * The subscription is what turns the link [LinkState.Live], and `hello` only
     * leaves from there. A bond that arrives before service discovery is not a
     * dead end: `onServicesDiscovered` runs the same decision again, and the OS
     * bond outlives that moment.
     */
    private fun applyBond(bond: PeerBond) {
        val decision = bondSubscription(
            bond = bond,
            servicesReady = frameCharacteristic != null && configurationDescriptor != null,
            alreadySubscribed = subscribed,
        )
        when (decision) {
            BondSubscription.None -> Unit
            BondSubscription.Subscribe -> writeSubscription()
            // Nothing to write yet; discovery re-runs this decision.
            BondSubscription.DeferredUntilServices -> Unit
        }
    }

    /**
     * Write the `CCCD` once, and retry a call the stack refused.
     *
     * `writeDescriptor` returns `false` when another GATT operation is still in
     * flight — on a real phone that is the moment right after the bond, and a
     * refusal treated as done leaves the link `Connecting` until the six-second
     * deadline. One short retry is enough for that race and cannot become a loop.
     */
    private fun writeSubscription() {
        val connection = gatt ?: return
        val characteristic = frameCharacteristic
        val descriptor = configurationDescriptor
        // Discovery is still running: its callback calls back into `applyBond`.
        if (characteristic == null || descriptor == null) return
        @Suppress("DEPRECATION")
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        connection.setCharacteristicNotification(characteristic, true)
        if (connection.writeDescriptor(descriptor)) return
        if (subscribeRetries >= SUBSCRIBE_RETRY_LIMIT) return
        subscribeRetries++
        scope.launch {
            delay(SUBSCRIBE_RETRY_MILLIS)
            if (gatt != null && !subscribed) writeSubscription()
        }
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

    private fun bondOf(device: BluetoothDevice): PeerBond = when (device.bondState) {
        BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
        BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
        else -> PeerBond.NONE
    }

    private fun markLost(reason: LinkLossReason) {
        if (_state.value is LinkState.Closed) return
        stopAnnouncing()
        // The announced name lives for one connection: after the bond the name
        // and the address come from the record, and a stale name would lie.
        announceCharacteristic = null
        subscribed = false
        subscribeRetries = 0
        _peer.value = null
        _bond.value = PeerBond.NONE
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
        /** `attPayload` at MTU 23 (ADR-004); MTU negotiation is a later story. */
        const val ATT_PAYLOAD_BYTES: Int = 20
        const val INCOMING_CAPACITY: Int = 32
        const val OUTGOING_CAPACITY: Int = 16
        const val WRITE_TIMEOUT_MILLIS: Long = 2_000L

        /** One short retry of a refused `CCCD` write; enough for the post-bond race. */
        const val SUBSCRIBE_RETRY_MILLIS: Long = 250L
        const val SUBSCRIBE_RETRY_LIMIT: Int = 2

        /** Name used when the model is unreadable; fits the 20-byte cap. */
        const val ANNOUNCE_FALLBACK_NAME: String = "companion"
    }
}
