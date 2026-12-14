package com.velocompanion.primary.pairing

import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.HelloRateLimiter
import com.velocompanion.protocol.NegotiationResult
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.VersionNegotiation
import com.velocompanion.protocol.VersionRange
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pairing machine of `primary` (AD-6, R37..R52, INV-20).
 *
 * One deterministic class with no Android and no clock: time comes in as an
 * argument, so the search window and the advertising interval are testable on
 * the JVM without `sleep` and without two phones. Everything it does outwards is
 * returning frames to send and moving [state]; GATT, the bond and preferences
 * arrive as interfaces ([PairingRecordStore]) or as calls from the link layer.
 *
 * The order is the one ADR-006 fixed — **GATT first, bond second**:
 *
 * 1. `primary` advertises; the `companion` connects over GATT unencrypted.
 * 2. [onPeerConnected] puts the found phone on the screen with its name and
 *    address (R41); the rider taps "Pair" and the graph calls `createBond()`
 *    (R42) — [onBondRequested] is that tap.
 * 3. The system passkey dialog appears on both phones; `companion` shows the
 *    waiting state (R43).
 * 4. After `BOND_BONDED` the companion subscribes and sends `hello`; the OS
 *    refuses `CCCD` and frame writes before that, which is expected.
 * 5. [onFrame] checks identity: the BLE address from the link and
 *    `hello.deviceId` against the record. A mismatch sends
 *    `ack(5 peer-identity-mismatch)` and never creates or overwrites the record.
 * 6. Only after `ack(ok)` do data frames pass [allowsOutbound] — the data gate of
 *    ADR-006, moved here from the removed `pair_proof` check.
 *
 * The class is deliberately not thread-safe: on the device one link thread owns
 * it, and the tests need reproducibility rather than a mutex.
 */
class PairingCoordinator(
    private val localDeviceId: ByteArray,
    private val store: PairingRecordStore,
    private val limits: PairingLimits = PairingLimits(),
    private val seq: SeqCounter = SeqCounter(),
    /** The protocol's `hello` limiter: state lives with the app, not the module (ADR-005). */
    private val hellos: HelloRateLimiter = HelloRateLimiter(),
) {

    init {
        require(localDeviceId.size == PairingRecord.DEVICE_ID_BYTES) {
            "deviceId must be ${PairingRecord.DEVICE_ID_BYTES} bytes: ${localDeviceId.size}"
        }
    }

    private val _state = MutableStateFlow<PairingState>(PairingState.Idle)
    private val _degradation = MutableStateFlow<PairingDegradation?>(null)

    /** What the rider sees: waiting, found, bonding, connected or refused. */
    val state: StateFlow<PairingState> = _state.asStateFlow()

    /** Why pairing is impossible right now (INV-5); `null` when nothing blocks it. */
    val degradation: StateFlow<PairingDegradation?> = _degradation.asStateFlow()

    private var peer: PairingPeer? = null
    private var peerBonded: Boolean = false
    private var identityConfirmed: Boolean = false
    private var advertisingStartedAtMillis: Long? = null

    /** When our `hello` went out on the live link, in monotonic milliseconds. */
    private var helloSentAtMillis: Long? = null

    /** When this handshake began: the deadline counts from here, never from the repeat. */
    private var handshakeStartedAtMillis: Long? = null

    /** The one repeat of `hello` already went out: no third try (INV-5). */
    private var helloRepeated: Boolean = false

    /** The peer's `hello` is still expected; `false` once it arrived or the deadline passed. */
    private var awaitingHello: Boolean = false

    /** The connected peer, or `null` when there is no link. */
    val connectedPeer: PairingPeer? get() = peer

    /** `true` only after the identity check passed; it is what opens the stream. */
    val isIdentityConfirmed: Boolean get() = identityConfirmed

    /** The current pair record, if the phones were paired before. */
    fun pairRecord(): PairingRecord? = store.load()

    /**
     * Platform limits: permissions and the adapter (INV-5).
     *
     * A rider-facing search that is already running is not cancelled: the rider
     * turns Bluetooth on and continues from the same screen.
     */
    fun onPlatformStatus(permissions: PermissionState, bluetooth: BluetoothStatus) {
        _degradation.value = when {
            bluetooth == BluetoothStatus.NO_ADAPTER -> PairingDegradation.BluetoothUnavailable
            bluetooth == BluetoothStatus.OFF -> PairingDegradation.BluetoothOff
            permissions is PermissionState.Denied ->
                PairingDegradation.PermissionDenied(permissions.missing, permissions.reason)

            permissions is PermissionState.Unavailable -> PairingDegradation.BluetoothUnavailable
            else -> null
        }
    }

    /**
     * The rider connected: start waiting for the handlebar phone (R39, R40).
     *
     * Returns `false` when the platform does not allow it; nothing starts
     * silently, the screen shows [degradation] instead.
     */
    fun startSearch(nowMillis: Long): Boolean {
        if (_degradation.value != null) return false
        _state.value = PairingState.Searching(nowMillis)
        return true
    }

    /**
     * The rider tapped Retry after an empty result (R50): the search window
     * restarts from now, the radio keeps advertising as it already was.
     */
    fun retry(nowMillis: Long): Boolean = startSearch(nowMillis)

    /** `true` when the rider-facing search has produced nothing for too long (R49). */
    fun searchTimedOut(nowMillis: Long): Boolean {
        val current = _state.value as? PairingState.Searching ?: return false
        return nowMillis - current.startedAtMillis >= limits.searchTimeoutMillis
    }

    /**
     * Advertising may start now: always while the service is alive and no link
     * exists, but not more than once per [PairingLimits.advertisingRestartMillis]
     * (AD-10). A lost link therefore never turns into an advertise/stop storm.
     */
    fun mayStartAdvertising(nowMillis: Long): Boolean = millisUntilAdvertisingAllowed(nowMillis) == 0L

    /** Milliseconds to wait before the next advertising start; `0` means now. */
    fun millisUntilAdvertisingAllowed(nowMillis: Long): Long {
        val startedAt = advertisingStartedAtMillis ?: return 0L
        val elapsed = nowMillis - startedAt
        return (limits.advertisingRestartMillis - elapsed).coerceAtLeast(0L)
    }

    /** The radio is advertising from [nowMillis]; it counts towards the interval. */
    fun onAdvertisingStarted(nowMillis: Long) {
        advertisingStartedAtMillis = nowMillis
    }

    /**
     * The OS refused to advertise (R41, AD-10).
     *
     * A refused attempt is an attempt: it starts the same restart interval as a
     * successful one. Without it the graph would re-advertise on the next tick,
     * so a single «слишком много реклам» would turn into a storm until the count
     * dropped — and the rider would see the state flicker instead of a reason.
     */
    fun onAdvertisingFailed(nowMillis: Long) {
        advertisingStartedAtMillis = nowMillis
    }

    /**
     * A phone on the bars connected over GATT (R41).
     *
     * The address is the only fact the OS gives us. A record with another
     * address is a mismatch before any bond: this is another phone, and the
     * record stays untouched. With no record the rider still has to tap Pair.
     */
    fun onPeerConnected(peer: PairingPeer, bonded: Boolean, nowMillis: Long) {
        this.peer = peer
        peerBonded = bonded
        identityConfirmed = false
        val record = store.load()
        _state.value = when {
            record != null && !record.matchesAddress(peer.address) -> PairingState.IdentityMismatch(peer)
            bonded -> PairingState.Bonded(peer)
            else -> PairingState.Found(peer)
        }
    }

    /** The rider tapped "Pair": the graph calls `createBond()` right after (R42). */
    fun onBondRequested(): Boolean {
        val current = peer ?: return false
        if (identityConfirmed) return false
        // Another phone is never bonded over an existing record: the record has
        // to be forgotten first, or the pair could be replaced by a stranger.
        if (_state.value is PairingState.IdentityMismatch) return false
        _state.value = PairingState.Bonding(current)
        return true
    }

    /** What the OS reports about the bond of the connected peer. */
    fun onBondChanged(peerAddress: String, bond: PeerBond) {
        val current = peer ?: return
        if (!current.address.equals(peerAddress, ignoreCase = true)) return
        peerBonded = bond == PeerBond.BONDED
        _state.value = when (bond) {
            PeerBond.BONDED -> PairingState.Bonded(current)
            PeerBond.BONDING -> PairingState.Bonding(current)
            PeerBond.NONE ->
                if (_state.value is PairingState.Bonding || _state.value is PairingState.Bonded) {
                    PairingState.BondFailed(current)
                } else {
                    PairingState.Found(current)
                }
        }
    }

    /** `hello` of `primary`: role, schema version and `deviceId` (ADR-005). */
    fun helloFrame(): Frame = Frame(
        seq = seq.next(),
        payload = HelloPayload(
            protoMin = Version.V2_0,
            protoMax = Version.V2_0,
            role = Role.PRIMARY,
            caps = CAPABILITIES,
            deviceId = localDeviceId.copyOf(),
            appVersion = APP_VERSION,
        ),
    )

    /** The link is live and encrypted: `primary` introduces itself first (R43). */
    fun onLinkLive(nowMillis: Long): List<Frame> = startHandshake(nowMillis)

    /**
     * The handshake clock (R43). The graph calls it while a link is live.
     *
     * Before [PairingLimits.handshakeRepeatMillis] nothing happens; then our
     * `hello` is repeated once, and only if the protocol's hello limiter allows
     * it (ADR-005: at most one `hello` per peer per five seconds). At
     * [PairingLimits.handshakeTimeoutMillis] a still-silent peer becomes
     * [PairingState.NoResponse], so the screen offers an action instead of
     * "checking your phone…" forever.
     */
    fun onTick(nowMillis: Long): List<Frame> {
        if (!awaitingHello) return emptyList()
        val sentAt = helloSentAtMillis ?: return emptyList()
        val elapsed = nowMillis - sentAt
        val handshakeElapsed = nowMillis - (handshakeStartedAtMillis ?: sentAt)
        if (handshakeElapsed >= limits.handshakeTimeoutMillis) {
            awaitingHello = false
            val current = peer
            if (current != null && !identityConfirmed) {
                _state.value = PairingState.NoResponse(current)
            }
            return emptyList()
        }
        if (!helloRepeated && elapsed >= limits.handshakeRepeatMillis) {
            helloRepeated = true
            if (!hellos.allow(nowMillis)) return emptyList()
            helloSentAtMillis = nowMillis
            return listOf(helloFrame())
        }
        return emptyList()
    }

    /** Fresh `hello` and a fresh deadline: on `Live` and after "forget pair". */
    private fun startHandshake(nowMillis: Long): List<Frame> {
        helloSentAtMillis = nowMillis
        handshakeStartedAtMillis = nowMillis
        helloRepeated = false
        awaitingHello = true
        // The first hello of a link is always sent: a reconnect may follow a
        // drop inside five seconds, and a gate that stays shut is worse than the
        // limiter. The limiter then decides whether the repeat is allowed.
        hellos.allow(nowMillis)
        return listOf(helloFrame())
    }

    /** The link dropped: the gate closes and nothing is initiated by us (AD-10). */
    fun onPeerDisconnected(nowMillis: Long) {
        peer = null
        peerBonded = false
        identityConfirmed = false
        helloSentAtMillis = null
        handshakeStartedAtMillis = null
        helloRepeated = false
        awaitingHello = false
        if (_state.value != PairingState.Idle) {
            _state.value = PairingState.Searching(nowMillis)
        }
    }

    /**
     * A frame from the peer. Returns the answers to send; anything unrecognised
     * yields an empty list, because unknown frames are dropped before business
     * logic (ADR-005).
     */
    fun onFrame(frame: Frame, nowMillis: Long): List<Frame> = when (val payload = frame.payload) {
        is HelloPayload -> onPeerHello(frame, payload, nowMillis)
        else -> emptyList()
    }

    /**
     * May this frame go out (the data gate of ADR-006)?
     *
     * Before identity is confirmed nothing that carries data leaves the app:
     * `telemetry`, `position`, `notification`, `icon`, `media_metadata`. Control
     * frames — `hello`, `ack`, `time_sync`, `ride_control`, `media_command` —
     * always pass, otherwise the gate could never be opened.
     */
    fun allowsOutbound(frame: Frame): Boolean =
        !frame.type.carriesData() || identityConfirmed

    /**
     * Forget the pair so the next phone may be recorded instead (ADR-006). The
     * data gate closes immediately: the peer has to prove identity again.
     *
     * On a live link the handshake starts over right away — both sides forget,
     * and without a fresh `hello` the pair would come back only after a restart
     * on the handlebar phone. Returns the frames to send, empty without a link.
     */
    fun forgetPair(nowMillis: Long): List<Frame> {
        store.clear()
        identityConfirmed = false
        val current = peer
        if (current == null) {
            _state.value = PairingState.Idle
            return emptyList()
        }
        _state.value = if (peerBonded) PairingState.Bonded(current) else PairingState.Found(current)
        return startHandshake(nowMillis)
    }

    private fun onPeerHello(frame: Frame, payload: HelloPayload, nowMillis: Long): List<Frame> {
        if (payload.role != Role.COMPANION) return emptyList()
        val current = peer ?: return emptyList()
        // The schema range decides before identity does: a build that cannot be
        // understood must not become a pair (ADR-005).
        if (!speaksOurSchema(payload)) {
            awaitingHello = false
            _state.value = PairingState.VersionMismatch(current)
            return listOf(ack(frame, AckStatus.VERSION_MISMATCH))
        }
        if (identityConfirmed) return emptyList()
        awaitingHello = false
        val record = store.load()
        val addressMatches = record == null || record.matchesAddress(current.address)
        val deviceIdMatches = record == null || record.matchesCompanionDeviceId(payload.deviceId)
        if (record != null && (!addressMatches || !deviceIdMatches)) {
            // Another phone: ack(5), no record written, gate stays closed.
            _state.value = PairingState.IdentityMismatch(current)
            return listOf(ack(frame, AckStatus.PEER_IDENTITY_MISMATCH))
        }
        if (record == null) {
            // The record is created from the current bonded peer, after the rider
            // confirmed the bond in the system dialog (ADR-006).
            if (!peerBonded) return emptyList()
            store.save(
                PairingRecord(
                    deviceIdPrimary = localDeviceId.copyOf(),
                    deviceIdCompanion = payload.deviceId.copyOf(),
                    peerAddress = current.address,
                    pairedAtMillis = nowMillis,
                ),
            )
        }
        identityConfirmed = true
        _state.value = PairingState.Connected(current)
        return listOf(ack(frame, AckStatus.OK))
    }

    /** Is the companion's `hello` range inside schema major 2 (ADR-005)? */
    private fun speaksOurSchema(payload: HelloPayload): Boolean {
        if (payload.protoMin.major != payload.protoMax.major) return false
        if (payload.protoMin.minor > payload.protoMax.minor) return false
        val remote = VersionRange(payload.protoMin, payload.protoMax)
        return VersionNegotiation.negotiate(LOCAL_RANGE, remote) is NegotiationResult.Compatible
    }

    private fun ack(hello: Frame, status: Int): Frame = Frame(
        seq = seq.next(),
        payload = AckPayload(ackedSeq = hello.seq, status = status),
    )

    private companion object {
        /** No optional capabilities are declared: `caps` is reserved (ADR-005). */
        const val CAPABILITIES: Int = 0

        /** Application version for `hello`; catalog versions do not belong here. */
        const val APP_VERSION: Int = 1

        /** The only schema this build speaks: major 2, minor 0. */
        val LOCAL_RANGE: VersionRange = VersionRange(Version.V2_0, Version.V2_0)
    }
}

/**
 * Which frames carry ride data and are therefore gated by identity.
 *
 * The list is the one ADR-006 gives: `telemetry`, `position`, `notification`,
 * `icon`, `media_metadata`. The icon is gated because it is part of a
 * notification: it reveals which app spoke and what is happening on the phone.
 * Everything else is control and must pass, or the handshake could not complete.
 */
private fun FrameType.carriesData(): Boolean = when (this) {
    FrameType.TELEMETRY,
    FrameType.POSITION,
    FrameType.NOTIFICATION,
    FrameType.ICON,
    FrameType.MEDIA_METADATA,
    -> true

    FrameType.ACK,
    FrameType.HELLO,
    FrameType.TIME_SYNC,
    FrameType.MEDIA_COMMAND,
    FrameType.RIDE_CONTROL,
    -> false
}
