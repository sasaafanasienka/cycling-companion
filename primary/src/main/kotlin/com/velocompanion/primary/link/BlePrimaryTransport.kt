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
import com.velocompanion.primary.pairing.PairingPeer
import com.velocompanion.primary.pairing.PeerBond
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
import com.velocompanion.protocol.ReassemblyResult
import com.velocompanion.protocol.Utf8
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
 * `send`/`close`, and inside a server, advertising and three characteristics.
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
 * MTU is not negotiated here: `attPayload` stays 20 bytes, so bulk frames are
 * fragmented by `:protocol` (ADR-004).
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

    private val outgoing = Channel<Frame>(capacity = OUTGOING_CAPACITY)
    private val notifyLock = Mutex()

    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var frameCharacteristic: BluetoothGattCharacteristic? = null
    private var central: BluetoothDevice? = null
    private var announcedName: String = ""
    private var lastAnnounceAtMillis: Long = 0L
    private var messageId: Int = 0
    private var writerJob: Job? = null
    private var receiverRegistered: Boolean = false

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
            _bond.value = when (state) {
                BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
                BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
                else -> PeerBond.NONE
            }
        }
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

        val gattServer = manager.openGattServer(appContext, gattCallback)
            ?: return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        if (!gattServer.addService(buildService())) {
            gattServer.close()
            return LinkStartResult.Refused(LinkStartFailure.START_FAILED)
        }
        server = gattServer
        advertiser = leAdvertiser
        _startFailure.value = null
        leAdvertiser.startAdvertising(advertiseSettings(), advertiseData(), scanResponse(), advertiseCallback)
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

    /** Stop advertising and the server; no frames are accepted any more. */
    fun stop() {
        if (_state.value is LinkState.Closed) return
        advertiser?.stopAdvertising(advertiseCallback)
        advertiser = null
        server?.close()
        server = null
        central = null
        announcedName = ""
        _peer.value = null
        _bond.value = PeerBond.NONE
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
        // The pre-bond name: write-without-response, name only.
        val announce = BluetoothGattCharacteristic(
            LinkUuids.ANNOUNCE,
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        service.addCharacteristic(frames)
        service.addCharacteristic(discovery)
        service.addCharacteristic(announce)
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
            // Код — это и есть причина: без него «слишком много реклам в
            // системе», «система не смогла включить рекламу» и «пакет не влез»
            // сливались в одно «не удалось». Значение уходит на экран и в
            // диагностику, а не в logcat (R41, R42, INV-5).
            _startFailure.value = LinkStartResult.Refused(advertiseFailure(errorCode), errorCode)
            markLost(LinkLossReason.CONNECTION_FAILED)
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
                    central = device
                    announcedName = ""
                    _bond.value = bondOf(device)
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
            // Only the public version string is readable; the frame
            // characteristic is write/notify and announce is write-only.
            val value = if (characteristic.uuid == LinkUuids.DISCOVERY) {
                LinkUuids.DISCOVERY_VALUE.toByteArray(Charsets.UTF_8)
            } else {
                ByteArray(0)
            }
            val status = if (characteristic.uuid == LinkUuids.DISCOVERY) {
                BluetoothGatt.GATT_SUCCESS
            } else {
                BluetoothGatt.GATT_FAILURE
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
                if (enablesNotifications(value)) {
                    // A subscription means the link is already encrypted (the CCCD
                    // permissions are the same ENCRYPTED_MITM), so the link is live.
                    _state.value = LinkState.Live(ATT_PAYLOAD_BYTES)
                }
            }
            if (responseNeeded) {
                server?.sendResponse(device, requestId, status, offset, null)
            }
        }
    }

    /**
     * `true` when a `CCCD` write turns notifications on.
     *
     * The descriptor carries either `0x0001` (notify) or `0x0002` (indicate); the
     * value `0x0000` disables both and is not a subscription.
     */
    private fun enablesNotifications(value: ByteArray): Boolean =
        value.isNotEmpty() && value.any { byte -> byte.toInt() != 0 }

    /**
     * `announce`: `[len:u8][name:UTF-8 ≤ 20]`, at most one accepted write per
     * second. The name is display material only; identity never uses it.
     */
    private fun acceptAnnounce(device: BluetoothDevice, value: ByteArray): Int {
        if (device.address != central?.address) return BluetoothGatt.GATT_FAILURE
        if (value.isEmpty()) return BluetoothGatt.GATT_FAILURE
        val now = clock.nowMillis()
        if (lastAnnounceAtMillis != 0L && now - lastAnnounceAtMillis < LinkUuids.ANNOUNCE_MIN_INTERVAL_MILLIS) {
            return BluetoothGatt.GATT_FAILURE
        }
        val declared = value[0].toInt() and 0xFF
        if (declared <= 0 || declared > LinkUuids.ANNOUNCE_NAME_MAX_BYTES) return BluetoothGatt.GATT_FAILURE
        if (value.size < declared + 1) return BluetoothGatt.GATT_FAILURE
        val name = Utf8.decodeStrict(value.copyOfRange(1, declared + 1)) ?: return BluetoothGatt.GATT_FAILURE
        if (name.isBlank()) return BluetoothGatt.GATT_FAILURE
        lastAnnounceAtMillis = now
        announcedName = name
        _peer.value = PairingPeer(address = device.address, name = name)
        return BluetoothGatt.GATT_SUCCESS
    }

    private fun bondOf(device: BluetoothDevice): PeerBond = when (device.bondState) {
        BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
        BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
        else -> PeerBond.NONE
    }

    private fun acceptFrameBytes(bytes: ByteArray): Int {
        val decoded = FrameCodec.decode(bytes)
        if (decoded !is DecodeResult.Decoded) return BluetoothGatt.GATT_FAILURE
        val acceptance = reassembler.accept(decoded.frame, clock.nowMillis())
        val complete = acceptance.result as? ReassemblyResult.Complete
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
        announcedName = ""
        _peer.value = null
        _state.value = LinkState.Lost(reason)
        // Seam contract: `incoming` completes on Lost, so the transport is not
        // reused; the graph opens a fresh one and advertises again.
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
    }
}
