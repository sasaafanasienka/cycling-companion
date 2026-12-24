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
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.velocompanion.primary.ble.FrameTransport
import com.velocompanion.primary.ble.LinkLossReason
import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.ble.TransportError
import com.velocompanion.primary.ble.TransportResult
import com.velocompanion.primary.journal.DecodeDropWatcher
import com.velocompanion.primary.journal.DropKind
import com.velocompanion.primary.pairing.AnnouncePayload
import com.velocompanion.primary.pairing.IDENTITY_SCHEMA_MAJOR
import com.velocompanion.primary.pairing.IdentityPayload
import com.velocompanion.primary.pairing.IdentityStatus
import com.velocompanion.primary.pairing.IdentityValue
import com.velocompanion.primary.pairing.PairingPeer
import com.velocompanion.primary.pairing.PeerAnnouncement
import com.velocompanion.primary.pairing.PeerBond
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.PermissionGateway
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.BulkReassembler
import com.velocompanion.protocol.DecodeCounters
import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.reassembleOrComplete
import com.velocompanion.protocol.ReassemblyResult
import kotlinx.coroutines.CancellationException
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
 * `FrameTransport` on top of the GATT server of `primary` (INV-1, INV-12, AD-6).
 *
 * The seam (s03) is unchanged from the outside: the same `state`/`incoming`/
 * `send`/`close`, and inside a server, advertising and four characteristics.
 * Frames travel only over the frame characteristic, declared with
 * `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`: before
 * encryption the OS refuses access and the app cannot work around it (INV-12).
 *
 * The order is **GATT first, bond second** (ADR-006): the companion may connect
 * unencrypted, in which case the server sees a peer and reports it through
 * [peer], while `CCCD` and frame writes are refused by the OS — that is expected
 * and not a connection error. The rider then pairs the found device from the
 * `primary` screen ([requestBond]), the system passkey dialog appears on both
 * phones, and only after `BOND_BONDED` does the subscription succeed and
 * [state] become [LinkState.Live].
 *
 * Identity is served, not pushed: the peer **writes** its `deviceId` into
 * `ANNOUNCE`, [identityAuthority] turns that into a verdict, and the verdict is
 * stored as the value of `IDENTITY` for the peer to **read**. A read has a
 * callback and a status; a notification that is never delivered says nothing at
 * all, which is exactly the 0.3.4 failure (ADR-006).
 *
 * MTU is not negotiated here: `attPayload` stays 20 bytes, so bulk frames are
 * fragmented by `:protocol` (ADR-004).
 */
@SuppressLint("MissingPermission")
class BlePrimaryTransport(
    context: Context,
    private val capabilities: PlatformCapabilities,
    private val permissions: PermissionGateway,
    private val clock: MonotonicClock,
    /** This phone's `deviceId`, served as the first half of `IDENTITY` (ADR-006). */
    private val localDeviceId: ByteArray,
    /** The link journal: every fact of this connection, for the screen (INV-5). */
    private val events: LinkEventLog = LinkEventLog(),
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

    private val incomingChannel = Channel<Frame>(capacity = INCOMING_CAPACITY)
    override val incoming: Flow<Frame> = incomingChannel.receiveAsFlow()

    private val _peer = MutableStateFlow<PairingPeer?>(null)

    /**
     * The connected phone on the bars: its BLE identity address (the only fact
     * the OS gives us) and the name it announced, if it did.
     *
     * `null` while nothing is connected. The announced name is display material
     * only and is dropped on disconnect.
     */
    val peer: StateFlow<PairingPeer?> = _peer.asStateFlow()

    private val _bond = MutableStateFlow(PeerBond.NONE)

    /** Bond state of the connected peer, as the OS broadcasts it. */
    val bond: StateFlow<PeerBond> = _bond.asStateFlow()

    private val _subscribed = MutableStateFlow(false)

    /** `true` while the peer's frame `CCCD` is in place: frames can travel. */
    val subscribed: StateFlow<Boolean> = _subscribed.asStateFlow()

    private val _subscriptionFailure = MutableStateFlow<Int?>(null)

    /** Last GATT status of a refused peer subscription, or `null` while none. */
    val subscriptionFailure: StateFlow<Int?> = _subscriptionFailure.asStateFlow()

    private val outgoing = Channel<Frame>(capacity = OUTGOING_CAPACITY)
    private val notifyLock = Mutex()

    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var frameCharacteristic: BluetoothGattCharacteristic? = null
    private var identityCharacteristic: BluetoothGattCharacteristic? = null
    private var central: BluetoothDevice? = null
    private var announcedName: String = ""
    private var lastAnnounceAtMillis: Long = 0L
    private var messageId: Int = 0
    private var writerJob: Job? = null
    private var receiverRegistered: Boolean = false
    private var attPayloadBytes: Int = ATT_PAYLOAD_BYTES

    /**
     * Turns a written `ANNOUNCE` into the answer of `IDENTITY`.
     *
     * Installed by the graph and called **synchronously** from the GATT callback:
     * a read that follows the write must already see the verdict, and a coroutine
     * hop would leave the first read with a stale `PENDING`.
     */
    var identityAuthority: IdentityAuthority? = null

    private val _startFailure = MutableStateFlow<LinkStartResult.Refused?>(null)

    /**
     * Почему реклама не пошла, если система отказала уже после запуска.
     *
     * `start()` проверяет только то, что видно сразу; `onStartFailure(code)`
     * приходит позже, и без этого потока экран продолжал бы показывать поиск
     * при выключенной рекламе. Код платформы едет вместе с причиной: по нему
     * диагностика отличает «слишком много реклам» от внутренней ошибки.
     */
    val startFailure: StateFlow<LinkStartResult.Refused?> = _startFailure.asStateFlow()

    /**
     * The system bond changes arrive as a broadcast, not as a GATT callback: the
     * rider accepts the passkey outside our process, and the OS is the only
     * source of truth for `BOND_BONDED`.
     */
    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            val device = IntentCompat.getParcelableExtra(
                intent,
                BluetoothDevice.EXTRA_DEVICE,
                BluetoothDevice::class.java,
            ) ?: return
            val current = central ?: return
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
     * Re-read the bond from the connected peer itself (R43, bug 1.11).
     *
     * The broadcast is the normal source, but it can be missed or carry a
     * different address form on some stacks. Calling this from the identity
     * ticker makes the connection's own bond state the fallback that lets the
     * primary leave «Подтвердите сопряжение…» after the passkey.
     */
    fun refreshBond() {
        val device = central ?: return
        updateBondState(bondOf(device))
    }

    @Synchronized
    private fun updateBondState(bond: PeerBond) {
        if (bond == _bond.value) return
        _bond.value = bond
        if (bond == PeerBond.BONDED) {
            events.record(LinkEvent(LinkEventKind.BOND), clock.nowMillis())
        }
        // The bond re-evaluates the announcement that may have arrived before
        // it: a name-only pre-bond write becomes a real verdict here.
        serveIdentity(identityAuthority?.onBond(bond == PeerBond.BONDED, clock.nowMillis()))
    }

    /**
     * Open the GATT server and start advertising. A transport lives for one link
     * session: after [close] another instance advertises again.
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

        val gattServer = try {
            manager.openGattServer(appContext, gattCallback)
        } catch (failure: Exception) {
            // The Bluetooth process can be mid-restart after a reset: a refused
            // start must be a value, not a crash in the state receiver (bug 17).
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        } ?: return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        val added = try {
            gattServer.addService(buildService())
        } catch (failure: Exception) {
            false
        }
        if (!added) {
            try {
                gattServer.close()
            } catch (failure: Exception) {
                // Already gone; the refusal value below is the result.
            }
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        server = gattServer
        advertiser = leAdvertiser
        _startFailure.value = null
        try {
            leAdvertiser.startAdvertising(advertiseSettings(), advertiseData(), scanResponse(), advertiseCallback)
        } catch (failure: Exception) {
            try {
                gattServer.close()
            } catch (closeFailure: Exception) {
                // Already gone; the refusal value below is the result.
            }
            server = null
            advertiser = null
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        registerBondReceiver()
        writerJob = scope.launch { writeLoop() }
        // The door is open: `Connecting` is the state of "advertising and waiting
        // for the phone on the bars" on this side. Without it the state machine
        // stayed `Idle` while the radio was already up, and the diagnostics line
        // said «реклама не идёт» right under «Ищем руль…».
        _state.value = LinkState.Connecting
        return LinkStartResult.Started
    }

    /**
     * Ask the OS to bond the connected peer (R42). The system passkey dialog is
     * shown on both phones; `companion` is not the one who starts it.
     */
    fun requestBond(): Boolean {
        val device = central ?: return false
        if (device.bondState == BluetoothDevice.BOND_BONDED) return true
        return device.createBond()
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

    /**
     * The graph's sender could not hand a frame to this transport in its send
     * window: the GATT writer is stuck inside the Bluetooth stack while the
     * link still claims live (bug 17). Report the loss so the graph releases
     * this link and re-advertises; the stuck writer is cancelled and its
     * eventual stack exception is swallowed by [writeLoop].
     */
    fun reportDeliveryStalled() {
        if (_state.value !is LinkState.Live) return
        markLost(LinkLossReason.LINK_ERROR, BluetoothGatt.GATT_FAILURE)
    }

    /** Stop advertising and the server; no frames are accepted any more. */
    fun stop() {
        if (_state.value is LinkState.Closed) return
        // Bluetooth process death can make every stack call throw
        // DeadSystemRuntimeException; teardown is best-effort so the app stays
        // alive and the Bluetooth-state receiver can advertise again (bug 17).
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (failure: Exception) {
            // The Bluetooth process is already gone: nothing left to stop.
        }
        advertiser = null
        try {
            server?.close()
        } catch (failure: Exception) {
            // Same: best-effort teardown.
        }
        server = null
        central = null
        announcedName = ""
        attPayloadBytes = ATT_PAYLOAD_BYTES
        _peer.value = null
        _bond.value = PeerBond.NONE
        _subscribed.value = false
        _subscriptionFailure.value = null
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
        // The public version string: read-only, unencrypted, constants only.
        val discovery = BluetoothGattCharacteristic(
            LinkUuids.DISCOVERY,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        discovery.value = LinkUuids.DISCOVERY_VALUE.toByteArray(Charsets.UTF_8)
        // What the peer says about itself: written unencrypted so it also works
        // before the bond, with the name as display material and the `deviceId`
        // as the identity fact (ADR-006).
        val announce = BluetoothGattCharacteristic(
            LinkUuids.ANNOUNCE,
            BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        // The answer: read-only and encrypted, because identity only exists after
        // the bond (INV-12). Its value is updated by every announce and bond.
        val identity = BluetoothGattCharacteristic(
            LinkUuids.IDENTITY,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED_MITM,
        )
        identity.value = IdentityPayload.encode(
            deviceId = localDeviceId,
            status = IdentityStatus.PENDING,
            schemaMajor = IDENTITY_SCHEMA_MAJOR,
        )
        service.addCharacteristic(frames)
        service.addCharacteristic(discovery)
        service.addCharacteristic(announce)
        service.addCharacteristic(identity)
        frameCharacteristic = frames
        identityCharacteristic = identity
        return service
    }

    /** Store the answer the peer will read; the value is the whole protocol here. */
    @Suppress("DEPRECATION")
    private fun serveIdentity(value: IdentityValue?) {
        if (value == null) return
        _identity = IdentityPayload.encode(value.deviceId, value.status, value.schemaMajor)
        identityCharacteristic?.value = _identity
    }

    /** The bytes served from `IDENTITY` right now. */
    private var _identity: ByteArray = IdentityPayload.encode(
        deviceId = localDeviceId,
        status = IdentityStatus.PENDING,
        schemaMajor = IDENTITY_SCHEMA_MAJOR,
    )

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
            // Код — это и есть причина: без него «слишком много реклам в
            // системе», «система не смогла включить рекламу» и «пакет не влез»
            // сливались в одно «не удалось». Значение уходит на экран и в
            // диагностику, а не в logcat (R41, R42, INV-5).
            _startFailure.value = LinkStartResult.Refused(advertiseFailure(errorCode), errorCode)
            markLost(LinkLossReason.CONNECTION_FAILED, errorCode)
        }
    }

    private val gattCallback = object : BluetoothGattServerCallback() {

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    // A second central while one is live gets no link: identity is
                    // bound to one connection, and swapping `central` would open a
                    // stream without an identity check (A-2).
                    val current = central
                    if (current != null && current != device) {
                        server?.cancelConnection(device)
                        return
                    }
                    events.record(LinkEvent(LinkEventKind.GATT_CONNECTED), clock.nowMillis())
                    central = device
                    announcedName = ""
                    lastAnnounceAtMillis = 0L
                    _bond.value = bondOf(device)
                    _subscribed.value = false
                    _subscriptionFailure.value = null
                    serveIdentity(
                        IdentityValue(
                            deviceId = localDeviceId.copyOf(),
                            status = IdentityStatus.PENDING,
                            schemaMajor = IDENTITY_SCHEMA_MAJOR,
                        ),
                    )
                    _peer.value = PairingPeer(address = device.address, name = device.name.orEmpty())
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
                            status,
                        )
                    }
                }
            }
        }

        /**
         * The client's MTU request changed the shared ATT payload (E01-REQ-61).
         * The server does not request MTU itself; it follows the client.
         */
        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            if (mtu <= ATT_MTU_OVERHEAD) return
            attPayloadBytes = (mtu - ATT_MTU_OVERHEAD).coerceAtLeast(ATT_PAYLOAD_BYTES)
            if (_state.value is LinkState.Live) _state.value = LinkState.Live(attPayloadBytes)
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            // The public version string and the identity answer are readable; the
            // frame characteristic is write/notify and announce is write-only.
            val readable = characteristic.uuid == LinkUuids.DISCOVERY ||
                characteristic.uuid == LinkUuids.IDENTITY
            val value = when (characteristic.uuid) {
                LinkUuids.DISCOVERY -> LinkUuids.DISCOVERY_VALUE.toByteArray(Charsets.UTF_8)
                LinkUuids.IDENTITY -> _identity
                else -> ByteArray(0)
            }
            val status = if (readable) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE
            if (characteristic.uuid == LinkUuids.IDENTITY && readable) {
                events.record(LinkEvent(LinkEventKind.IDENTITY_READ), clock.nowMillis())
                identityAuthority?.onServed()
            }
            server?.sendResponse(device, requestId, status, offset, value)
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
            if (!preparedWrite && offset == 0) {
                status = when (characteristic.uuid) {
                    LinkUuids.FRAME -> acceptFrameBytes(value)
                    LinkUuids.ANNOUNCE -> acceptAnnounce(device, value)
                    else -> BluetoothGatt.GATT_FAILURE
                }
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
                // Only a write that ENABLES notifications is a subscription: a
                // descriptor write that disables them must not make the link live,
                // or `hello` would leave for a peer that cannot receive it.
                val enables = cccdSubscription(value) == CccdSubscription.Subscribed
                _subscribed.value = enables
                _subscriptionFailure.value = if (enables) null else BluetoothGatt.GATT_FAILURE
                events.record(
                    LinkEvent(LinkEventKind.SUBSCRIBE, ok = enables),
                    clock.nowMillis(),
                )
                if (enables) {
                    // A subscription means the link is already encrypted (the CCCD
                    // permissions are the same ENCRYPTED_MITM), so the link is live.
                    _state.value = LinkState.Live(attPayloadBytes)
                }
            } else if (descriptor.uuid == LinkUuids.CLIENT_CONFIGURATION) {
                _subscribed.value = false
                _subscriptionFailure.value = BluetoothGatt.GATT_FAILURE
                events.record(
                    LinkEvent(LinkEventKind.SUBSCRIBE, ok = false, code = BluetoothGatt.GATT_FAILURE),
                    clock.nowMillis(),
                )
            }
            if (responseNeeded) {
                server?.sendResponse(device, requestId, status, offset, null)
            }
        }
    }

    /**
     * `announce`: `[len:u8][name][deviceId:8][schemaMajor:u8]` (ADR-006).
     *
     * The name is display material; the `deviceId` is the identity the verdict is
     * computed from, and the verdict is served from `IDENTITY` right after this
     * write returns — a read that follows it must not see a stale answer.
     *
     * The one-write-per-second rule stays for a peer that is **not** bonded: it
     * exists to stop a name spam before the pair. A bonded peer writes its
     * identity once, and refusing that write because a name write happened a
     * moment earlier would be exactly the kind of self-inflicted stall this
     * hotfix removes.
     */
    private fun acceptAnnounce(device: BluetoothDevice, value: ByteArray): Int {
        if (device.address != central?.address) return BluetoothGatt.GATT_FAILURE
        val bonded = device.bondState == BluetoothDevice.BOND_BONDED
        val now = clock.nowMillis()
        if (!bonded && lastAnnounceAtMillis != 0L &&
            now - lastAnnounceAtMillis < LinkUuids.ANNOUNCE_MIN_INTERVAL_MILLIS
        ) {
            events.record(
                LinkEvent(LinkEventKind.ANNOUNCE_WRITE, ok = false, code = BluetoothGatt.GATT_FAILURE),
                now,
            )
            return BluetoothGatt.GATT_FAILURE
        }
        val announcement = AnnouncePayload.decode(value)
        if (announcement == null) {
            // A build that announces only a name cannot be the pair: answer with
            // version-mismatch instead of guessing who it is (ADR-005).
            events.record(LinkEvent(LinkEventKind.ANNOUNCE_WRITE, code = BluetoothGatt.GATT_FAILURE), now)
            serveIdentity(
                IdentityValue(
                    deviceId = localDeviceId.copyOf(),
                    status = IdentityStatus.VERSION_MISMATCH,
                    schemaMajor = IDENTITY_SCHEMA_MAJOR,
                ),
            )
            return BluetoothGatt.GATT_SUCCESS
        }
        lastAnnounceAtMillis = now
        announcedName = announcement.name
        _peer.value = PairingPeer(address = device.address, name = announcement.name)
        events.record(LinkEvent(LinkEventKind.ANNOUNCE_WRITE), now)
        val authority = identityAuthority ?: return BluetoothGatt.GATT_SUCCESS
        serveIdentity(authority.onAnnounce(announcement, device.address, bonded, now))
        return BluetoothGatt.GATT_SUCCESS
    }

    private fun bondOf(device: BluetoothDevice): PeerBond = when (device.bondState) {
        BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
        BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
        else -> PeerBond.NONE
    }

    private fun acceptFrameBytes(bytes: ByteArray): Int {
        val decoded = FrameCodec.decode(bytes, counters)
        if (decoded !is DecodeResult.Decoded) {
            drops.afterDecode()
            return BluetoothGatt.GATT_FAILURE
        }
        val frame = decoded.frame
        val result = reassembleOrComplete(frame, reassembler, clock.nowMillis())
        drops.afterDecode()
        val complete = result as? ReassemblyResult.Complete
            ?: return BluetoothGatt.GATT_SUCCESS
        incomingChannel.trySend(complete.frame)
        return BluetoothGatt.GATT_SUCCESS
    }

    private suspend fun writeLoop() {
        try {
            for (frame in outgoing) {
                val device = central ?: continue
                val gattServer = server ?: continue
                val characteristic = frameCharacteristic ?: continue
                val fragments = fragmentsFor(frame)
                var accepted = true
                for (fragment in fragments) {
                    val sent = try {
                        notifyLock.withLock {
                            notifyFrame(gattServer, device, characteristic, FrameCodec.encode(fragment))
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        // A dying Bluetooth process throws DeadSystemRuntimeException
                        // from notifyCharacteristicChanged. It is a lost link, not an
                        // uncaught coroutine failure that would kill the primary app
                        // and with it the automatic advertisement (bug 17).
                        false
                    }
                    if (!sent) {
                        accepted = false
                        break
                    }
                }
                if (!accepted) {
                    if (_state.value is LinkState.Live) {
                        markLost(LinkLossReason.LINK_ERROR, BluetoothGatt.GATT_FAILURE)
                    }
                    return
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Any other stack failure in the writer has the same meaning: this
            // link can no longer deliver frames. Report it, keep the process alive.
            if (_state.value is LinkState.Live) {
                markLost(LinkLossReason.LINK_ERROR, BluetoothGatt.GATT_FAILURE)
            }
        }
    }

    private fun fragmentsFor(frame: Frame): List<Frame> {
        val total = FrameCodec.encode(frame).size
        if (!frame.type.isBulk || total <= attPayloadBytes) return listOf(frame)
        val id = messageId
        messageId = (messageId + 1) and 0xFF
        return BulkFragmenter.fragment(frame, attPayloadBytes, id)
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

    private fun markLost(reason: LinkLossReason, status: Int) {
        if (_state.value is LinkState.Closed) return
        events.record(LinkEvent(LinkEventKind.DISCONNECTED, code = status), clock.nowMillis())
        central = null
        announcedName = ""
        attPayloadBytes = ATT_PAYLOAD_BYTES
        _peer.value = null
        _subscribed.value = false
        _subscriptionFailure.value = null
        _state.value = LinkState.Lost(reason)
        // Seam contract: `incoming` completes on Lost, so the transport is not
        // reused; the graph opens a fresh one and advertises again.
        incomingChannel.close()
        outgoing.close()
        writerJob?.cancel()
        writerJob = null
    }

    private companion object {
        /** `attPayload` at MTU 23 (ADR-004); negotiation follows the client. */
        const val ATT_PAYLOAD_BYTES: Int = 20
        const val ATT_MTU_OVERHEAD: Int = 3
        const val INCOMING_CAPACITY: Int = 32
        const val OUTGOING_CAPACITY: Int = 16
    }
}

/**
 * What `primary` does with the peer's identity facts.
 *
 * Installed by the graph so the GATT layer stays free of the record: one call in,
 * one [IdentityValue] out, synchronously, because the read that follows the write
 * must see the answer.
 */
interface IdentityAuthority {

    /** The peer wrote its `deviceId`: compute and return the answer to serve. */
    fun onAnnounce(
        announcement: PeerAnnouncement,
        address: String,
        bonded: Boolean,
        nowMillis: Long,
    ): IdentityValue

    /** The OS bond changed: re-evaluate the last announcement. */
    fun onBond(bonded: Boolean, nowMillis: Long): IdentityValue

    /** The peer read the answer: the diagnostics row counts the reads. */
    fun onServed()
}
