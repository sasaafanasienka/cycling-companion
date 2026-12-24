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
import com.velocompanion.companion.journal.DecodeDropWatcher
import com.velocompanion.companion.journal.DropKind
import com.velocompanion.companion.pairing.AnnouncePayload
import com.velocompanion.companion.pairing.GATT_SUCCESS
import com.velocompanion.companion.pairing.IDENTITY_SCHEMA_MAJOR
import com.velocompanion.companion.pairing.IdentityStep
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.pairing.PeerBond
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.PermissionGateway
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.BulkReassembler
import com.velocompanion.protocol.DecodeCounters
import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.reassembleOrComplete
import com.velocompanion.protocol.ReassemblyResult
import kotlinx.coroutines.CancellationException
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

/**
 * `FrameTransport` on top of the GATT client of `companion` (INV-1, INV-12, AD-6).
 *
 * The seam (s03) does not change: the same `state`/`incoming`/`send`/`close`, and
 * inside a scan, a client and four characteristics. Frames travel only over the
 * frame characteristic, which the primary declared with
 * `PERMISSION_READ_ENCRYPTED_MITM` / `PERMISSION_WRITE_ENCRYPTED_MITM`: before
 * encryption the OS refuses the subscription and the app cannot work around it
 * (INV-12).
 *
 * The order is **GATT first, bond second** (ADR-006), and identity is an
 * exchange of **reads and writes, never a notification**:
 *
 * 1. The scan finds the primary by service UUID, GATT connects unencrypted.
 * 2. Before the bond this side writes the `announce` characteristic —
 *    `[len:u8][name:UTF-8 ≤ 20][deviceId:8][schemaMajor:u8]`, at most one write
 *    per second — so the primary can show "found the phone on the bars" (R41).
 *    The name is never used for identity; the `deviceId` is.
 * 3. `createBond()` is **not** called here: the rider pairs the found device on
 *    the primary (R42), and both phones show the system passkey dialog.
 * 4. After `BOND_BONDED` the identity exchange runs: [IdentityStep.WriteAnnounce]
 *    with a response, then [IdentityStep.ReadIdentity] of the primary's answer.
 *    Each operation has a callback and a status, and each is retried by the
 *    model — a notification that never arrives is not part of the path any more.
 * 5. The frame `CCCD` subscription is retried after the bond and reported as its
 *    own fact: a subscription that never comes up is «связь есть, но данные не
 *    идут», not a failed handshake.
 *
 * A pair made by hand in the Android settings arrives as `BOND_BONDED` already:
 * the exchange starts right after service discovery, without a second ceremony.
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
     * The peer's stable identity address from the pair record (bug 16), when
     * the system bond exposed one. The scan accepts either recorded address:
     * the RPA may rotate, the identity stays.
     */
    private val expectedPeerIdentityAddress: () -> String? = { null },
    /**
     * Resolves a scanned LE address to the peer's stable identity from the
     * system bond (bug 16); `null` when no such bond fact exists.
     */
    private val resolvePeerIdentity: (String) -> String? = { null },
    /**
     * The app's own `deviceId`, written into `ANNOUNCE`: the fact `primary`
     * checks against its pair record. Not a secret and not a key (ADR-006).
     */
    private val localDeviceId: ByteArray,
    /** The link journal: every fact of this connection, for the screen (INV-5). */
    private val events: LinkEventLog = LinkEventLog(),
    /**
     * The app's scan budget; the OS limit is five starts per 30 s **per app**,
     * so it has to outlive one transport: the graph owns the instance and hands
     * the same one to every attempt.
     */
    private val scanThrottle: ScanThrottle = ScanThrottle(),
    /** Drop counter observer for the session journal (E01-REQ-95). */
    private val onDrop: (DropKind) -> Unit = {},
) : FrameTransport {

    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val counters = DecodeCounters()
    private val drops = DecodeDropWatcher(counters, onDrop)
    private val reassembler = BulkReassembler(counters = counters)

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

    /**
     * One GATT request at a time, held from the call until its callback or
     * timeout (bug 1.12). The `CCCD` descriptor write, the identity operations
     * and the frame writes all share it, so the announce cannot collide with a
     * descriptor write that is still outstanding.
     */
    private val gattOperations = GattOperationGate()
    private val subscriptionLock = Any()
    private var subscriptionWriteInFlight: Boolean = false
    private var subscriptionJob: Job? = null

    /** Identity operations requested by the model, performed one at a time. */
    private val identityRequests = Channel<IdentityStep>(capacity = IDENTITY_QUEUE_CAPACITY)
    private val identityResultChannel = Channel<IdentityOpResult>(capacity = IDENTITY_QUEUE_CAPACITY)

    /**
     * Answers of the identity exchange: one value per requested [IdentityStep].
     *
     * A GATT operation has a callback and a status, so the model sees either an
     * `OK` with the value it asked for, a refusal with the stack's code, or a
     * failure the transport gave up on after its own window.
     */
    val identityResults: Flow<IdentityOpResult> = identityResultChannel.receiveAsFlow()

    private val _subscribed = MutableStateFlow(false)

    /** `true` while the frame `CCCD` is in place: frames can travel. */
    val subscribed: StateFlow<Boolean> = _subscribed.asStateFlow()

    private val _subscriptionFailure = MutableStateFlow<Int?>(null)

    /** Last GATT status of a refused frame subscription, or `null` while none. */
    val subscriptionFailure: StateFlow<Int?> = _subscriptionFailure.asStateFlow()

    private var scanner: BluetoothLeScanner? = null
    private var selector: PeerSelector = PeerSelector(null)
    private var gatt: BluetoothGatt? = null
    private var attPayloadBytes: Int = ATT_PAYLOAD_BYTES
    private var mtuRequested: Boolean = false

    /** The serialized connection setup; one GATT request at a time (bug 1.11). */
    private var setup = GattSetup()
    private var mtuTimeoutJob: Job? = null
    private var discoveryTimeoutJob: Job? = null
    private var discoveryRetryJob: Job? = null
    private var frameCharacteristic: BluetoothGattCharacteristic? = null
    private var announceCharacteristic: BluetoothGattCharacteristic? = null
    private var identityCharacteristic: BluetoothGattCharacteristic? = null
    private var configurationDescriptor: BluetoothGattDescriptor? = null
    private var messageId: Int = 0
    private var writerJob: Job? = null
    private var identityJob: Job? = null
    private var announceJob: Job? = null
    @Volatile private var announcingEnabled: Boolean = false
    @Volatile private var writeCompletion: CompletableDeferred<Int>? = null
    @Volatile private var opWriteCompletion: CompletableDeferred<Int>? = null
    @Volatile private var readCompletion: CompletableDeferred<Pair<Int, ByteArray?>>? = null
    @Volatile private var descriptorCompletion: CompletableDeferred<Int>? = null
    private var receiverRegistered: Boolean = false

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
        selector = PeerSelector(
            expectedAddress = expectedPeerAddress(),
            expectedIdentityAddress = expectedPeerIdentityAddress(),
            resolveAddress = resolvePeerIdentity,
        )
        // Никакого `setDeviceAddress`: поиск идёт по service UUID, адрес — только
        // проверка идентичности (PeerSelector, INV-20).
        selector.onScanStarted(now)
        scanner = leScanner
        try {
            leScanner.startScan(scanFilters(), scanSettings(), scanCallback)
        } catch (failure: Exception) {
            // The Bluetooth process can be mid-restart after a reset: a refused
            // scan is a value, not a crash in the auto-connect ticker (bug 17).
            scanner = null
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        prepareConnection()
        return LinkStartResult.Started
    }

    /**
     * Bring the recorded pair up without a scan (R51, R52, AD-10).
     *
     * `connectGatt(address, autoConnect = true)` is the reconnect path: the OS
     * owns the retry and wakes this process only on a callback. The supervisor
     * owns the schedule and re-arms the call after each step; this method only
     * performs one attempt. No scan runs here, and the caller closes the previous
     * transport before opening this one, so one attempt is always in flight.
     */
    fun startAutoConnect(address: String): LinkStartResult {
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
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (invalid: IllegalArgumentException) {
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        prepareConnection()
        gatt = try {
            device.connectGatt(appContext, true, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (failure: Exception) {
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        if (gatt == null) return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        registerBondReceiver()
        return LinkStartResult.Started
    }

    private fun prepareConnection() {
        _startFailure.value = null
        _state.value = LinkState.Connecting
        writerJob = scope.launch { writeLoop() }
        identityJob = scope.launch { identityLoop() }
    }

    /**
     * Run one operation of the identity exchange.
     *
     * Called by the graph with the step the model returned; the answer arrives
     * once, on [identityResults]. The operations are queued and performed one at
     * a time, because a GATT client may have only one outstanding request.
     */
    fun performIdentity(step: IdentityStep) {
        identityRequests.trySend(step)
    }

    /** Write the frame `CCCD` again: the rider's «Повторить подписку» (INV-5). */
    fun resubscribe() {
        val connection = gatt ?: return
        if (_state.value is LinkState.Lost || _state.value is LinkState.Closed) return
        val bond = bondOf(connection.device)
        _bond.value = bond
        _subscriptionFailure.value = null
        subscribeRetries = 0
        applyBond(bond)
    }

    /**
     * One automatic retry of the frame `CCCD` after identity is confirmed.
     *
     * The graph checks the same conditions before calling; they are repeated here
     * because a GATT callback can change the link between the tick and the write.
     * A link that is gone, a missing bond or an already-present subscription is
     * not written. The refusal code stays on the flow for the screen.
     */
    fun retrySubscription() {
        val connection = gatt ?: return
        if (_state.value is LinkState.Lost || _state.value is LinkState.Closed) return
        if (_subscribed.value) return
        if (bondOf(connection.device) != PeerBond.BONDED) return
        if (frameCharacteristic == null || configurationDescriptor == null) return
        // One automatic attempt is one scheduled write: the short in-call retry
        // below would add calls the rider-facing attempt count did not promise.
        writeSubscription(allowImmediateRetry = false)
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

    /**
     * The graph's frame-flow watchdog saw no complete frame for its window
     * while the link still claimed live (bug 17). Report the link lost so the
     * existing auto-connect schedule reconnects; the GATT client is closed by
     * [markLost] and the old link is never reused.
     */
    fun reportFramesStalled() {
        if (_state.value !is LinkState.Live) return
        markLost(LinkLossReason.LINK_ERROR, BluetoothGatt.GATT_FAILURE)
    }

    fun stop() {
        if (_state.value is LinkState.Closed) return
        // A dying Bluetooth process makes the stack calls throw; teardown is
        // best-effort so the process survives and the auto path can retry (bug 17).
        try {
            scanner?.stopScan(scanCallback)
        } catch (failure: Exception) {
            // Already gone; nothing left to stop.
        }
        scanner = null
        try {
            gatt?.close()
        } catch (failure: Exception) {
            // Same: best-effort teardown.
        }
        gatt = null
        cancelGattSetup()
        unregisterBondReceiver()
        cancelAnnouncing()
        subscriptionJob?.cancel()
        subscriptionJob = null
        synchronized(subscriptionLock) { subscriptionWriteInFlight = false }
        descriptorCompletion = null
        writerJob?.cancel()
        writerJob = null
        identityJob?.cancel()
        identityJob = null
        identityRequests.close()
        _subscribed.value = false
        _subscriptionFailure.value = null
        subscribeRetries = 0
        _peer.value = null
        _bond.value = PeerBond.NONE
        attPayloadBytes = ATT_PAYLOAD_BYTES
        mtuRequested = false
        incomingChannel.close()
        identityResultChannel.close()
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
            markLost(LinkLossReason.CONNECTION_FAILED, errorCode)
        }
    }

    private fun connect(device: BluetoothDevice) {
        _state.value = LinkState.Connecting
        gatt = try {
            device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (failure: Exception) {
            markLost(LinkLossReason.CONNECTION_FAILED, BluetoothGatt.GATT_FAILURE)
            return
        }
        registerBondReceiver()
    }

    /** Start the serialized connection setup of this GATT connection. */
    private fun startGattSetup(connection: BluetoothGatt) {
        runSetupActions(connection, setup.onConnected())
    }

    /** Run the pure setup's next requests in order. */
    private fun runSetupActions(connection: BluetoothGatt, actions: List<GattSetupAction>) {
        actions.forEach { action ->
            when (action) {
                GattSetupAction.RequestMtu -> requestMtuOnce(connection)
                GattSetupAction.DiscoverServices -> requestServicesDiscovery(connection)
                GattSetupAction.RequestBalancedPriority ->
                    // E01-REQ-62: the link stays balanced, not high priority. No
                    // callback exists for this request; the stack refuses it with
                    // `false` while another request is in flight, and the setup
                    // has already finished its own operations by now.
                    connection.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
            }
        }
    }

    /**
     * E01-REQ-61: request MTU 247 once per connection.
     *
     * The exchange is the first GATT request of the connection. A refusal or a
     * missing callback must not hold discovery hostage: after a bounded wait the
     * setup proceeds without the larger MTU, and `attPayload` stays 20.
     */
    private fun requestMtuOnce(connection: BluetoothGatt) {
        if (mtuRequested) return
        mtuRequested = true
        if (!connection.requestMtu(MTU_REQUEST_BYTES)) {
            runSetupActions(connection, setup.onMtuUnavailable())
            return
        }
        mtuTimeoutJob?.cancel()
        mtuTimeoutJob = scope.launch {
            delay(MTU_SETUP_TIMEOUT_MILLIS)
            if (setup.phase == GattSetup.Phase.AwaitingMtu) {
                runSetupActions(connection, setup.onMtuUnavailable())
            }
        }
    }

    /**
     * Ask for service discovery. The call itself can be refused while another
     * GATT request is still in flight, and a callback can be lost: both are
     * retried a bounded number of times instead of silently ending the pair.
     */
    private fun requestServicesDiscovery(connection: BluetoothGatt) {
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        if (setup.phase != GattSetup.Phase.Discovering) return
        if (!connection.discoverServices()) {
            onDiscoveryAttemptFailed(connection)
            return
        }
        discoveryTimeoutJob = scope.launch {
            delay(DISCOVERY_SETUP_TIMEOUT_MILLIS)
            if (setup.phase == GattSetup.Phase.Discovering) {
                onDiscoveryAttemptFailed(connection)
            }
        }
    }

    private fun onDiscoveryAttemptFailed(connection: BluetoothGatt) {
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        val retry = setup.onDiscoveryAttemptFailed()
        if (retry.isEmpty()) return
        discoveryRetryJob?.cancel()
        discoveryRetryJob = scope.launch {
            delay(DISCOVERY_RETRY_MILLIS)
            if (_state.value is LinkState.Lost || _state.value is LinkState.Closed) return@launch
            if (setup.phase != GattSetup.Phase.Discovering) return@launch
            runSetupActions(connection, retry)
        }
    }

    /** The connection is over: no setup timer may outlive it. */
    private fun cancelGattSetup() {
        mtuTimeoutJob?.cancel()
        mtuTimeoutJob = null
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        discoveryRetryJob?.cancel()
        discoveryRetryJob = null
        setup.onDisconnected()
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(connection: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    // The bond state is readable as soon as the link exists, and
                    // it decides "waiting for the primary" versus "bonded": the
                    // screen must not flash "the pair is lost" at a phone that
                    // was paired by hand in the Android settings (ADR-006).
                    events.record(LinkEvent(LinkEventKind.GATT_CONNECTED), clock.nowMillis())
                    _bond.value = bondOf(connection.device)
                    _peer.value = PairingPeer(
                        address = connection.device.address,
                        name = runCatching { connection.device.name }.getOrNull().orEmpty(),
                    )
                    // One GATT operation at a time: the MTU exchange first, then
                    // service discovery, then the connection priority. Issuing
                    // discovery beside an outstanding MTU request left the phones
                    // without services at all (bug 1.11, E01-REQ-61/62).
                    startGattSetup(connection)
                }

                BluetoothProfile.STATE_DISCONNECTED -> markLost(
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        LinkLossReason.PEER_CLOSED
                    } else {
                        LinkLossReason.LINK_ERROR
                    },
                    status,
                )
            }
        }

        override fun onServicesDiscovered(connection: BluetoothGatt, status: Int) {
            // A watchdog retry can produce a second callback for the same
            // connection; once services are known, a late duplicate must neither
            // re-apply them nor turn a late failure into a lost link.
            if (setup.phase == GattSetup.Phase.ServicesReady) return
            discoveryTimeoutJob?.cancel()
            discoveryTimeoutJob = null
            discoveryRetryJob?.cancel()
            discoveryRetryJob = null
            if (status != BluetoothGatt.GATT_SUCCESS) {
                setup.onServicesDiscovered(false)
                events.record(
                    LinkEvent(LinkEventKind.SERVICES_DISCOVERED, ok = false, code = status),
                    clock.nowMillis(),
                )
                markLost(LinkLossReason.CONNECTION_FAILED, status)
                return
            }
            val service = connection.getService(LinkUuids.SERVICE)
            val characteristic = service?.getCharacteristic(LinkUuids.FRAME)
            val descriptor = characteristic?.getDescriptor(LinkUuids.CLIENT_CONFIGURATION)
            if (characteristic == null || descriptor == null) {
                setup.onServicesDiscovered(false)
                events.record(
                    LinkEvent(LinkEventKind.SERVICES_DISCOVERED, ok = false, code = status),
                    clock.nowMillis(),
                )
                markLost(LinkLossReason.CONNECTION_FAILED, status)
                return
            }
            events.record(LinkEvent(LinkEventKind.SERVICES_DISCOVERED), clock.nowMillis())
            frameCharacteristic = characteristic
            configurationDescriptor = descriptor
            announceCharacteristic = service.getCharacteristic(LinkUuids.ANNOUNCE)
            identityCharacteristic = service.getCharacteristic(LinkUuids.IDENTITY)
            // The services are usable now: the setup asks for the balanced
            // priority and the identity surface may be driven from here on.
            runSetupActions(connection, setup.onServicesDiscovered(true))
            if (announceCharacteristic == null || identityCharacteristic == null) {
                // An older build has no identity surface: an explicit state, not
                // a timeout that would look like a silent peer (ADR-005).
                identityResultChannel.trySend(IdentityOpResult.Unsupported)
                return
            }
            // The bond may already exist — made by hand in the Android settings,
            // or kept from the previous session. Then the order is simply
            // GATT → announce → read `IDENTITY`, with no second pairing.
            val bond = bondOf(connection.device)
            _bond.value = bond
            if (bond == PeerBond.BONDED) {
                applyBond(bond)
            } else {
                startAnnouncing()
            }
        }

        /**
         * The negotiated ATT payload: `mtu - 3` (E01-REQ-61, ADR-004). Until the
         * callback the transport stays at the MTU 23 default of 20 bytes.
         */
        override fun onMtuChanged(connection: BluetoothGatt, mtu: Int, status: Int) {
            mtuTimeoutJob?.cancel()
            mtuTimeoutJob = null
            val ok = status == BluetoothGatt.GATT_SUCCESS && mtu > ATT_MTU_OVERHEAD
            if (ok) {
                attPayloadBytes = (mtu - ATT_MTU_OVERHEAD).coerceAtLeast(ATT_PAYLOAD_BYTES)
                if (_state.value is LinkState.Live) _state.value = LinkState.Live(attPayloadBytes)
            }
            val actions = if (ok) setup.onMtuAnswered() else setup.onMtuUnavailable()
            runSetupActions(connection, actions)
        }

        override fun onDescriptorWrite(
            connection: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (descriptor.uuid != LinkUuids.CLIENT_CONFIGURATION) return
            // The coroutine that owns the operation applies the status after
            // releasing the GATT gate (bug 1.12). If that wait already timed out,
            // the callback still carries the only answer the stack will give, so
            // apply it here instead of dropping a subscription that did come up.
            val completion = descriptorCompletion
            descriptorCompletion = null
            if (completion != null) {
                completion.complete(status)
            } else {
                onSubscriptionWritten(connection, status)
            }
        }

        override fun onCharacteristicWrite(
            connection: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            when (characteristic.uuid) {
                LinkUuids.FRAME -> {
                    writeCompletion?.complete(status)
                    writeCompletion = null
                }

                LinkUuids.ANNOUNCE -> {
                    events.record(
                        LinkEvent(
                            LinkEventKind.ANNOUNCE_WRITE,
                            ok = status == GATT_SUCCESS,
                            code = status,
                        ),
                        clock.nowMillis(),
                    )
                    opWriteCompletion?.complete(status)
                    opWriteCompletion = null
                }

                else -> Unit
            }
        }

        /**
         * The answer to the `IDENTITY` read.
         *
         * The three-argument overload is the one every API level reaches: on 33+
         * the four-argument one delegates to it, and `characteristic.value`
         * carries the bytes either way.
         */
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            connection: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (characteristic.uuid != LinkUuids.IDENTITY) return
            events.record(
                LinkEvent(LinkEventKind.IDENTITY_READ, ok = status == GATT_SUCCESS, code = status),
                clock.nowMillis(),
            )
            readCompletion?.complete(status to characteristic.value)
            readCompletion = null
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
            val bond = when (state) {
                BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
                BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
                else -> PeerBond.NONE
            }
            updateBondState(bond)
        }
    }

    /**
     * Re-read the bond from the connected device itself (R43, bug 1.11).
     *
     * The broadcast is the normal source, but it can be missed or carry a
     * different address form on some stacks. Calling this from the identity
     * ticker makes the connection's own bond state the fallback that lets both
     * screens leave the confirmation state after the passkey.
     */
    fun refreshBond() {
        val connection = gatt ?: return
        if (_state.value is LinkState.Lost || _state.value is LinkState.Closed) return
        updateBondState(bondOf(connection.device))
    }

    @Synchronized
    private fun updateBondState(bond: PeerBond) {
        if (bond == _bond.value) return
        _bond.value = bond
        if (bond == PeerBond.BONDED) {
            events.record(LinkEvent(LinkEventKind.BOND), clock.nowMillis())
            stopAnnouncing()
            // The subscription the OS refused before the bond is written again
            // here, and the identity exchange is driven by the model from the
            // same event (ADR-006 step 4).
            applyBond(bond)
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
     * `announce` while the bond is missing: one write per second, name and
     * `deviceId`, nothing else (ADR-006, R41).
     *
     * The loop stops on the bond, on `Live` and on disconnect.
     */
    private fun startAnnouncing() {
        val characteristic = announceCharacteristic ?: return
        if (announceJob?.isActive == true) return
        announcingEnabled = true
        announceJob = scope.launch {
            while (isActive && announcingEnabled) {
                writeAnnounceName(characteristic)
                if (!announcingEnabled) break
                delay(LinkUuids.ANNOUNCE_MIN_INTERVAL_MILLIS)
            }
        }
    }

    /**
     * Stop the pre-bond loop without cancelling a name write that is already in
     * flight: that write may still hold the GATT gate until its callback, and
     * cancelling the wait would let the next operation overlap it on the stack.
     */
    private fun stopAnnouncing() {
        announcingEnabled = false
    }

    /** The link is gone: a name write in flight no longer matters, so cancel it. */
    private fun cancelAnnouncing() {
        announcingEnabled = false
        announceJob?.cancel()
        announceJob = null
    }

    /**
     * The pre-bond write: no response expected, only the facts of this phone.
     *
     * It still takes the GATT gate: a name write outstanding at the moment the
     * bond becomes ready must not collide with the descriptor or identity write
     * that follows it.
     */
    @Suppress("DEPRECATION")
    private suspend fun writeAnnounceName(characteristic: BluetoothGattCharacteristic) {
        val connection = gatt ?: return
        gattOperations.run(ANNOUNCE_NAME_TIMEOUT_MILLIS) {
            val completion = CompletableDeferred<Int>()
            opWriteCompletion = completion
            try {
                characteristic.value = announcePayload()
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                if (!connection.writeCharacteristic(characteristic)) {
                    completion.complete(BluetoothGatt.GATT_FAILURE)
                }
                completion.await()
            } finally {
                if (opWriteCompletion === completion) opWriteCompletion = null
            }
        }
    }

    /**
     * What this phone announces: its name, its `deviceId` and its schema major
     * (ADR-006). The name is display material; identity is the `deviceId`.
     */
    private fun announcePayload(): ByteArray {
        val model = runCatching { Build.MODEL }.getOrNull().orEmpty().ifBlank { ANNOUNCE_FALLBACK_NAME }
        return AnnouncePayload.encode(
            name = model,
            deviceId = localDeviceId,
            schemaMajor = IDENTITY_SCHEMA_MAJOR,
        )
    }

    /**
     * The bond is ready: write the frame `CCCD` — now, or after discovery when the
     * descriptor is not known yet (ADR-006 step 4).
     *
     * The subscription is what turns the link [LinkState.Live]. A bond that
     * arrives before service discovery is not a dead end: `onServicesDiscovered`
     * runs the same decision again, and the OS bond outlives that moment.
     */
    private fun applyBond(bond: PeerBond) {
        val decision = bondSubscription(
            bond = bond,
            servicesReady = frameCharacteristic != null && configurationDescriptor != null,
            alreadySubscribed = _subscribed.value,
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
     * The descriptor write is a GATT request like any other: it takes the gate
     * and keeps it until `onDescriptorWrite` answers. In 0.3.9 the call returned
     * before its callback and the identity announce issued in the same window,
     * so the phone refused the announce (bug 1.12). The status is applied after
     * the gate is released, and any failure releases the gate too, which keeps
     * identity independent of the subscription.
     *
     * [allowImmediateRetry] is `false` for the automatic post-identity schedule:
     * that schedule owns its attempt count, and a hidden extra call would break
     * the promised maximum of four.
     */
    private fun writeSubscription(allowImmediateRetry: Boolean = true) {
        val connection = gatt ?: return
        val characteristic = frameCharacteristic
        val descriptor = configurationDescriptor
        // Discovery is still running: its callback calls back into `applyBond`.
        if (characteristic == null || descriptor == null) return
        synchronized(subscriptionLock) {
            if (subscriptionWriteInFlight) return
            subscriptionWriteInFlight = true
        }
        @Suppress("DEPRECATION")
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        connection.setCharacteristicNotification(characteristic, true)
        subscriptionJob = scope.launch {
            var accepted = false
            val outcome = try {
                gattOperations.run(OP_TIMEOUT_MILLIS) {
                    val completion = CompletableDeferred<Int>()
                    descriptorCompletion = completion
                    try {
                        accepted = connection.writeDescriptor(descriptor)
                        if (accepted) completion.await() else BluetoothGatt.GATT_FAILURE
                    } finally {
                        if (descriptorCompletion === completion) descriptorCompletion = null
                    }
                }
            } catch (failure: Throwable) {
                // Cancellation or a stack exception must not leave the flag set
                // forever and silently block every later subscription write.
                synchronized(subscriptionLock) {
                    subscriptionWriteInFlight = false
                }
                throw failure
            }
            synchronized(subscriptionLock) {
                subscriptionWriteInFlight = false
            }
            when (outcome) {
                GattOperationGate.Outcome.TimedOut -> Unit
                is GattOperationGate.Outcome.Completed -> {
                    if (accepted) {
                        onSubscriptionWritten(connection, outcome.value)
                    } else {
                        retryRefusedSubscription(connection, allowImmediateRetry)
                    }
                }
            }
        }
    }

    /**
     * The `CCCD` write answered with [status]: apply the same facts the old
     * descriptor callback applied, after the gate has been released.
     */
    private fun onSubscriptionWritten(connection: BluetoothGatt, status: Int) {
        when (status) {
            GATT_SUCCESS -> {
                // A subscription means the link is already encrypted, so the
                // bond exists: nothing is announced any more.
                subscribeRetries = 0
                _subscriptionFailure.value = null
                _subscribed.value = true
                events.record(LinkEvent(LinkEventKind.SUBSCRIBE), clock.nowMillis())
                stopAnnouncing()
                _bond.value = PeerBond.BONDED
                _state.value = LinkState.Live(attPayloadBytes)
            }

            // Expected before the bond: the OS refuses the encrypted CCCD.
            // The rider pairs on the primary and the bond broadcast repeats
            // the subscription. A stack that reports both facts at once is
            // retried here instead of waiting a round.
            BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> {
                val bond = bondOf(connection.device)
                _bond.value = bond
                applyBond(bond)
            }

            // A refusal is a fact, not a lost link: the model turns it into
            // «связь есть, но данные не идут» with this code (INV-5).
            else -> {
                // The code is set before the flag: the graph reads both in
                // that order, and a flag emitted first would lose the reason.
                _subscriptionFailure.value = status
                _subscribed.value = false
                events.record(
                    LinkEvent(LinkEventKind.SUBSCRIBE, ok = false, code = status),
                    clock.nowMillis(),
                )
            }
        }
    }

    /** One bounded retry when the stack refuses the descriptor call itself. */
    private fun retryRefusedSubscription(connection: BluetoothGatt, allowImmediateRetry: Boolean) {
        if (!allowImmediateRetry) return
        synchronized(subscriptionLock) {
            if (subscribeRetries >= SUBSCRIBE_RETRY_LIMIT) return
            subscribeRetries++
        }
        scope.launch {
            delay(SUBSCRIBE_RETRY_MILLIS)
            if (gatt === connection && !_subscribed.value &&
                _state.value !is LinkState.Lost && _state.value !is LinkState.Closed
            ) {
                writeSubscription()
            }
        }
    }

    /**
     * One operation at a time: a GATT client may have only one outstanding request.
     *
     * The exchange may start before service discovery finishes — the peer is
     * reported on connection and discovery runs right after — so the loop waits
     * for the two characteristics inside the operation's own window instead of
     * failing the first write on a race that resolves in a few hundred ms.
     */
    private suspend fun identityLoop() {
        for (step in identityRequests) {
            if (!awaitServices()) {
                identityResultChannel.trySend(
                    when (step) {
                        IdentityStep.WriteAnnounce ->
                            IdentityOpResult.AnnounceWritten(BluetoothGatt.GATT_FAILURE)

                        IdentityStep.ReadIdentity ->
                            IdentityOpResult.IdentityRead(BluetoothGatt.GATT_FAILURE, null)
                    },
                )
                continue
            }
            when (step) {
                IdentityStep.WriteAnnounce -> {
                    identityResultChannel.trySend(IdentityOpResult.AnnounceWritten(writeAnnounceAwait()))
                }

                IdentityStep.ReadIdentity -> {
                    val (status, value) = readIdentityAwait()
                    identityResultChannel.trySend(IdentityOpResult.IdentityRead(status, value))
                }
            }
        }
    }

    /** Wait for the identity surface, bounded well inside one operation window. */
    private suspend fun awaitServices(): Boolean {
        repeat(SERVICES_WAIT_STEPS) {
            if (announceCharacteristic != null && identityCharacteristic != null) return true
            delay(SERVICES_WAIT_MILLIS)
        }
        return announceCharacteristic != null && identityCharacteristic != null
    }

    /**
     * Write our `deviceId` with a response, inside the transport's own window.
     *
     * The model owns the retry and the state; this window only guarantees the
     * loop cannot hang on a stack that never calls back. Two windows of the same
     * length is deliberate: whichever gives up first, the model sees a failure
     * and retries, so the pair of them cannot double-count a retry.
     */
    private suspend fun writeAnnounceAwait(): Int {
        val characteristic = announceCharacteristic ?: return BluetoothGatt.GATT_FAILURE
        val outcome = gattOperations.run(OP_TIMEOUT_MILLIS) {
            val completion = CompletableDeferred<Int>()
            opWriteCompletion = completion
            try {
                val connection = gatt
                if (connection == null) {
                    completion.complete(BluetoothGatt.GATT_FAILURE)
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = announcePayload()
                    characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    if (!connection.writeCharacteristic(characteristic)) {
                        completion.complete(BluetoothGatt.GATT_FAILURE)
                    }
                }
                completion.await()
            } finally {
                if (opWriteCompletion === completion) opWriteCompletion = null
            }
        }
        return when (outcome) {
            is GattOperationGate.Outcome.Completed -> outcome.value
            GattOperationGate.Outcome.TimedOut -> BluetoothGatt.GATT_FAILURE
        }
    }

    /**
     * Read the primary's `IDENTITY` inside the same window.
     *
     * `false` from `readCharacteristic` is a refusal of the call itself (another
     * operation in flight, link gone), which the model treats like any other
     * failure: one retry, then «Не отвечает».
     */
    private suspend fun readIdentityAwait(): Pair<Int, ByteArray?> {
        val characteristic = identityCharacteristic ?: return BluetoothGatt.GATT_FAILURE to null
        val outcome = gattOperations.run(OP_TIMEOUT_MILLIS) {
            val completion = CompletableDeferred<Pair<Int, ByteArray?>>()
            readCompletion = completion
            try {
                val connection = gatt
                if (connection == null) {
                    completion.complete(BluetoothGatt.GATT_FAILURE to null)
                } else if (!connection.readCharacteristic(characteristic)) {
                    completion.complete(BluetoothGatt.GATT_FAILURE to null)
                }
                completion.await()
            } finally {
                if (readCompletion === completion) readCompletion = null
            }
        }
        return when (outcome) {
            is GattOperationGate.Outcome.Completed -> outcome.value
            GattOperationGate.Outcome.TimedOut -> BluetoothGatt.GATT_FAILURE to null
        }
    }

    private fun acceptFrameBytes(bytes: ByteArray) {
        val decoded = FrameCodec.decode(bytes, counters)
        if (decoded !is DecodeResult.Decoded) {
            drops.afterDecode()
            return
        }
        val frame = decoded.frame
        val result = reassembleOrComplete(frame, reassembler, clock.nowMillis())
        drops.afterDecode()
        val complete = result as? ReassemblyResult.Complete ?: return
        incomingChannel.trySend(complete.frame)
    }

    private suspend fun writeLoop() {
        for (frame in outgoing) {
            val fragments = fragmentsFor(frame)
            for (fragment in fragments) {
                val status = try {
                    writeOne(FrameCodec.encode(fragment))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    // A dying Bluetooth process throws from writeCharacteristic;
                    // that is a lost link, not an uncaught coroutine failure (bug 17).
                    BluetoothGatt.GATT_FAILURE
                }
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    markLost(LinkLossReason.LINK_ERROR, status)
                    return
                }
            }
        }
    }

    private suspend fun writeOne(bytes: ByteArray): Int {
        val outcome = gattOperations.run(WRITE_TIMEOUT_MILLIS) {
            val completion = CompletableDeferred<Int>()
            writeCompletion = completion
            try {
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
                completion.await()
            } finally {
                if (writeCompletion === completion) writeCompletion = null
            }
        }
        return when (outcome) {
            is GattOperationGate.Outcome.Completed -> outcome.value
            GattOperationGate.Outcome.TimedOut -> BluetoothGatt.GATT_FAILURE
        }
    }

    private fun fragmentsFor(frame: Frame): List<Frame> {
        val total = FrameCodec.encode(frame).size
        if (!frame.type.isBulk || total <= attPayloadBytes) return listOf(frame)
        val id = messageId
        messageId = (messageId + 1) and 0xFF
        return BulkFragmenter.fragment(frame, attPayloadBytes, id)
    }

    private fun bondOf(device: BluetoothDevice): PeerBond = when (device.bondState) {
        BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
        BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
        else -> PeerBond.NONE
    }

    private fun markLost(reason: LinkLossReason, status: Int) {
        if (_state.value is LinkState.Closed) return
        events.record(LinkEvent(LinkEventKind.DISCONNECTED, code = status), clock.nowMillis())
        cancelGattSetup()
        cancelAnnouncing()
        subscriptionJob?.cancel()
        subscriptionJob = null
        synchronized(subscriptionLock) { subscriptionWriteInFlight = false }
        descriptorCompletion = null
        // The announced name lives for one connection: after the bond the name
        // and the address come from the record, and a stale name would lie.
        announceCharacteristic = null
        identityCharacteristic = null
        _subscribed.value = false
        subscribeRetries = 0
        _peer.value = null
        _bond.value = PeerBond.NONE
        attPayloadBytes = ATT_PAYLOAD_BYTES
        mtuRequested = false
        _state.value = LinkState.Lost(reason)
        try {
            gatt?.close()
        } catch (failure: Exception) {
            // The Bluetooth process may be dying; the lost state is the fact that
            // matters and the app must survive to let auto-connect retry (bug 17).
        }
        gatt = null
        unregisterBondReceiver()
        incomingChannel.close()
        identityResultChannel.close()
        identityRequests.close()
        outgoing.close()
        writerJob?.cancel()
        writerJob = null
        identityJob?.cancel()
        identityJob = null
    }

    private companion object {
        /** `attPayload` at MTU 23 (ADR-004); MTU negotiation starts at 247. */
        const val ATT_PAYLOAD_BYTES: Int = 20

        /** E01-REQ-61: MTU 247 requested once, `attPayload = mtu - 3`. */
        const val MTU_REQUEST_BYTES: Int = 247
        const val ATT_MTU_OVERHEAD: Int = 3

        /** The setup waits this long for the MTU answer before discovery anyway. */
        const val MTU_SETUP_TIMEOUT_MILLIS: Long = 1_000L

        /** One discovery attempt that gets no callback is retried after this. */
        const val DISCOVERY_SETUP_TIMEOUT_MILLIS: Long = 1_000L

        /** Delay between a refused/unanswered discovery and its retry. */
        const val DISCOVERY_RETRY_MILLIS: Long = 250L
        const val INCOMING_CAPACITY: Int = 32
        const val OUTGOING_CAPACITY: Int = 16
        const val IDENTITY_QUEUE_CAPACITY: Int = 8
        const val WRITE_TIMEOUT_MILLIS: Long = 2_000L

        /** The transport's own window for one identity operation: five seconds. */
        const val OP_TIMEOUT_MILLIS: Long = 5_000L

        /** How long the identity surface may take to appear: 40 × 50 ms = 2 s. */
        const val SERVICES_WAIT_STEPS: Int = 40
        const val SERVICES_WAIT_MILLIS: Long = 50L

        /** One short retry of a refused `CCCD` write; enough for the post-bond race. */
        const val SUBSCRIBE_RETRY_MILLIS: Long = 250L
        const val SUBSCRIBE_RETRY_LIMIT: Int = 2

        /** A pre-bond name write waits for its callback at most this long. */
        const val ANNOUNCE_NAME_TIMEOUT_MILLIS: Long = 1_000L

        /** Name used when the model is unreadable; fits the 20-byte cap. */
        const val ANNOUNCE_FALLBACK_NAME: String = "companion"
    }
}

/** The answer of one identity operation, as the model reads it. */
sealed interface IdentityOpResult {

    /** The `ANNOUNCE` write finished with this GATT [status]. */
    data class AnnounceWritten(val status: Int) : IdentityOpResult

    /** The `IDENTITY` read finished with this GATT [status] and [value]. */
    data class IdentityRead(val status: Int, val value: ByteArray?) : IdentityOpResult

    /** This primary has no identity characteristic: an older, incompatible build. */
    data object Unsupported : IdentityOpResult
}
