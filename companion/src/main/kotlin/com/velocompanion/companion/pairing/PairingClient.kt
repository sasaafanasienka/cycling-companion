package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PermissionState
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
 * Pairing machine of `companion`: the client half of ADR-006 (R39..R50, INV-20).
 *
 * It is the mirror image of `PairingCoordinator` on the primary phone, not a copy
 * of it: the two roles differ in who searches, who bonds and who opens the
 * stream, so their state machines live in separate files and are not mirrored.
 * What they share is the vocabulary in [PairingContract] — limits, the pair
 * record, the bond states and the `seq` counter.
 *
 * The order is the one ADR-006 fixed — **GATT first, bond second**:
 *
 * 1. [startSearch] opens the rider-facing search with its 30 s window (R47,
 *    R49) and Retry (R50).
 * 2. [onPeerFound] takes the connected primary as the OS reports it. A recorded
 *    pair whose address differs is another phone before any bond (INV-20).
 * 3. The rider taps "Pair" on the **primary**; this side never calls
 *    `createBond()`, because the system dialog would then appear on the other
 *    phone without its rider acting (ADR-006). Until `BOND_BONDED` the screen
 *    shows the waiting state (R43).
 * 4. After the bond the OS accepts the `CCCD` subscription and `hello` goes out.
 *    Both `Live` and `BOND_BONDED` trigger the handshake ([onLinkLive],
 *    [onBondReady]) because GATT is up before the bond on real phones: whichever
 *    of the two facts arrives last must be able to start the one `hello`.
 * 5. [onFrame] checks the primary's `hello` — the BLE address from the link plus
 *    `hello.deviceId` against the record — and answers `ack(5
 *    peer-identity-mismatch)` when it is another phone. An `ack(ok)` for our own
 *    `hello` opens the stream, an `ack(4)` or a foreign schema says "versions
 *    incompatible".
 *
 * The class is deliberately not thread-safe: on the device one link thread owns
 * it, and the JVM tests need reproducibility rather than a mutex.
 */
class PairingClient(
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

    private val _state = MutableStateFlow<CompanionPairingState>(CompanionPairingState.Idle)
    private val _degradation = MutableStateFlow<CompanionDegradation?>(null)

    /** What the rider sees: searching, waiting, connected or refused. */
    val state: StateFlow<CompanionPairingState> = _state.asStateFlow()

    /** Why pairing is impossible right now (INV-5); `null` when nothing blocks it. */
    val degradation: StateFlow<CompanionDegradation?> = _degradation.asStateFlow()

    private var peer: PairingPeer? = null
    private var peerDeviceId: ByteArray? = null
    private var identityConfirmed: Boolean = false

    /** `seq` of the `hello` this side sent; the answering `ack` must point at it. */
    private var helloSeq: Int? = null

    /** `true` between `Live` and the end of the link: only there does `hello` make sense. */
    private var linkLive: Boolean = false

    /** How many `hello` this app has actually put on a link, for the diagnostics row. */
    var helloSendCount: Int = 0
        private set

    /** When the current `hello` went out, in monotonic milliseconds (R43). */
    private var helloSentAtMillis: Long? = null

    /** When this handshake began: the deadline counts from here, never from the repeat. */
    private var handshakeStartedAtMillis: Long? = null

    /** The one repeat of `hello` already went out: no third try (INV-5). */
    private var helloRepeated: Boolean = false

    /** An answer is still expected; `false` once any of them arrived or the deadline passed. */
    private var awaitingAnswer: Boolean = false

    /** An `ack(ok)` that arrived before the primary's `hello`: completes when it does. */
    private var pendingOkAck: Boolean = false

    /** The connected primary, or `null` when there is no link. */
    val connectedPeer: PairingPeer? get() = peer

    /** `true` only after the primary confirmed our identity; it is what opens the walkie-talkie. */
    val isIdentityConfirmed: Boolean get() = identityConfirmed

    /**
     * `true` while the frame subscription is in place: the link is encrypted and
     * `hello` can travel. The diagnostics row reads it as «подписка на кадры».
     */
    val isLinkLive: Boolean get() = linkLive

    /**
     * Seconds since this handshake attempt began, or `null` when none is running.
     *
     * The screen draws its spinner and its «Проверяем связь… N с» line from this
     * value, so a wait that is really happening is visible and an error state has
     * no progress at all.
     */
    fun handshakeSeconds(nowMillis: Long): Long? {
        if (!awaitingAnswer || identityConfirmed) return null
        val startedAt = handshakeStartedAtMillis ?: return null
        return (nowMillis - startedAt).coerceAtLeast(0L) / 1_000L
    }

    /** The recorded pair, if the phones were paired before. */
    fun pairRecord(): PairingRecord? = store.load()

    /**
     * Platform limits: permissions and the adapter (INV-5).
     *
     * A search that is already running is not cancelled: the rider turns
     * Bluetooth on and continues from the same screen.
     */
    fun onPlatformStatus(permissions: PermissionState, bluetooth: BluetoothStatus) {
        _degradation.value = when {
            bluetooth == BluetoothStatus.NO_ADAPTER -> CompanionDegradation.BluetoothUnavailable
            bluetooth == BluetoothStatus.OFF -> CompanionDegradation.BluetoothOff
            permissions is PermissionState.Denied ->
                CompanionDegradation.PermissionDenied(permissions.missing, permissions.reason)

            permissions is PermissionState.Unavailable -> CompanionDegradation.BluetoothUnavailable
            else -> null
        }
    }

    /**
     * The rider tapped Connect (R39): start the search window.
     *
     * Returns `false` when the platform does not allow it; nothing starts
     * silently, the screen shows [degradation] instead.
     */
    fun startSearch(nowMillis: Long): Boolean {
        if (_degradation.value != null) return false
        _state.value = CompanionPairingState.Searching(nowMillis)
        return true
    }

    /** The rider tapped Retry after an empty result (R50). */
    fun retry(nowMillis: Long): Boolean = startSearch(nowMillis)

    /** `true` when the search has produced nothing for too long (R49). */
    fun searchTimedOut(nowMillis: Long): Boolean {
        val current = _state.value as? CompanionPairingState.Searching ?: return false
        return nowMillis - current.startedAtMillis >= limits.searchTimeoutMillis
    }

    /** Seconds the search has been running, or `null` when no search is running (R47). */
    fun searchingSeconds(nowMillis: Long): Long? {
        val current = _state.value as? CompanionPairingState.Searching ?: return null
        return (nowMillis - current.startedAtMillis).coerceAtLeast(0L) / 1_000L
    }

    /**
     * The GATT link to a primary is up, as the OS reports it (R39).
     *
     * [bonded] is the OS bond state at that moment: a pair made by hand in the
     * Android settings arrives as `true` and must work without a second pairing
     * (ADR-006). With no record the primary still has to bond, and the screen
     * shows the waiting state (R43).
     *
     * A new peer is a new attempt: every wait of the previous link is dropped.
     * The one exception is a `Live` that arrived before this call — the two link
     * facts are collected independently, so the handshake starts here instead of
     * being lost.
     */
    fun onPeerFound(peer: PairingPeer, bonded: Boolean, nowMillis: Long): List<Frame> {
        this.peer = peer
        peerDeviceId = null
        helloSeq = null
        identityConfirmed = false
        awaitingAnswer = false
        pendingOkAck = false
        helloSentAtMillis = null
        handshakeStartedAtMillis = null
        helloRepeated = false
        val record = store.load()
        _state.value = when {
            record != null && !record.matchesAddress(peer.address) -> CompanionPairingState.IdentityMismatch(peer)
            bonded -> CompanionPairingState.Bonded(peer)
            record != null -> CompanionPairingState.BondMissing(peer)
            else -> CompanionPairingState.WaitingForBond(peer)
        }
        // `Live` without a peer could not send anything (see [onLinkLive]): the
        // subscription is in place and the bond decides whether `hello` may go.
        if (linkLive && bonded && _state.value is CompanionPairingState.Bonded) {
            return startHandshake(nowMillis)
        }
        return emptyList()
    }

    /** What the OS reports about the bond of the connected primary (R43). */
    fun onBondChanged(peerAddress: String, bond: PeerBond) {
        val current = peer ?: return
        if (!current.address.equals(peerAddress, ignoreCase = true)) return
        if (_state.value is CompanionPairingState.IdentityMismatch) return
        val recorded = store.load() != null
        _state.value = when (bond) {
            PeerBond.BONDED -> CompanionPairingState.Bonded(current)
            PeerBond.BONDING -> CompanionPairingState.WaitingForBond(current)
            PeerBond.NONE ->
                if (recorded) {
                    CompanionPairingState.BondMissing(current)
                } else {
                    CompanionPairingState.WaitingForBond(current)
                }
        }
    }

    /** `hello` of `companion`: role, schema version and `deviceId` (ADR-005). */
    fun helloFrame(): Frame = Frame(
        seq = seq.next(),
        payload = HelloPayload(
            protoMin = Version.V2_0,
            protoMax = Version.V2_0,
            role = Role.COMPANION,
            caps = CAPABILITIES,
            deviceId = localDeviceId.copyOf(),
            appVersion = APP_VERSION,
        ),
    )

    /**
     * The link is live and encrypted — the subscription went through, so the
     * bond exists: `hello` is the first frame of the session (ADR-006 step 4).
     *
     * [nowMillis] starts the handshake deadline: an unanswered `hello` must end
     * in an explicit state, not in a screen that says "checking your phone"
     * forever (R43). A `hello` of the current attempt already on the wire is not
     * repeated here: `Live` and `BOND_BONDED` arrive in either order, and both
     * triggers must leave exactly one `hello` per attempt.
     */
    fun onLinkLive(nowMillis: Long): List<Frame> {
        linkLive = true
        identityConfirmed = false
        peerDeviceId = null
        pendingOkAck = false
        if (peer == null) return emptyList()
        // The peer's hello and its ack carry the identity. A `hello` of the
        // current attempt that is already on the wire is not sent twice: `Live`
        // and `BOND_BONDED` arrive in either order, and both triggers must leave
        // exactly one `hello` per attempt.
        if (helloSentAtMillis != null) return emptyList()
        return startHandshake(nowMillis)
    }

    /**
     * The OS reports `BOND_BONDED` for the connected primary (ADR-006 step 4).
     *
     * On both phones GATT is up **before** the bond, so this event — not `Live` —
     * is the moment the pair is actually ready: the encrypted `CCCD` becomes
     * writable and the handshake may begin. The attempt starts here. When the
     * subscription already went through, `hello` leaves now; when it is still on
     * its way, the following `Live` sends it. Either way the six-second deadline
     * is armed from now, so a bond that never becomes a live link ends in
     * [CompanionPairingState.NoResponse] instead of a silent wait.
     *
     * An attempt that is already in flight is not restarted: the bond state is
     * re-reported by the OS more than once, and a second `hello` would break the
     * protocol's one-per-five-seconds promise for nothing.
     */
    fun onBondReady(nowMillis: Long): List<Frame> {
        val current = peer ?: return emptyList()
        if (_state.value is CompanionPairingState.IdentityMismatch) return emptyList()
        if (identityConfirmed) return emptyList()
        // The bond is a fact, so the waiting state is over even when the caller
        // reached this method before the ordinary bond callback.
        if (_state.value is CompanionPairingState.WaitingForBond) {
            _state.value = CompanionPairingState.Bonded(current)
        }
        if (!awaitingAnswer) {
            handshakeStartedAtMillis = nowMillis
            helloSentAtMillis = null
            helloRepeated = false
            pendingOkAck = false
            awaitingAnswer = true
        }
        if (!linkLive || helloSentAtMillis != null) return emptyList()
        return startHandshake(nowMillis)
    }

    /** The link dropped: the answers we were waiting for are gone (story 5 reconnects). */
    fun onLinkLost() {
        peer = null
        peerDeviceId = null
        helloSeq = null
        identityConfirmed = false
        linkLive = false
        helloSentAtMillis = null
        handshakeStartedAtMillis = null
        helloRepeated = false
        pendingOkAck = false
        awaitingAnswer = false
        _state.value = when (_state.value) {
            // A diagnosis outlives the link: the rider has to read it, not watch
            // it blink away when the radio drops.
            is CompanionPairingState.IdentityMismatch,
            is CompanionPairingState.NoResponse,
            CompanionPairingState.VersionMismatch,
            -> _state.value

            else -> CompanionPairingState.Idle
        }
    }

    /**
     * The handshake clock (R43). Called by the graph while a link is live.
     *
     * Nothing happens before [PairingLimits.handshakeRepeatMillis]; then the
     * `hello` is repeated once, and only if the protocol's hello limiter allows
     * it — the schema promises at most one `hello` per peer per five seconds
     * (ADR-005). At [PairingLimits.handshakeTimeoutMillis] the state becomes
     * [CompanionPairingState.NoResponse] and the screen offers Retry and
     * "Forget pair" instead of waiting forever.
     *
     * The deadline counts from the start of the attempt, which is the actual send
     * when there is a live link and the bond when there is not: a bond whose
     * subscription never succeeds has to end in that explicit state too, or the
     * screen would claim progress that is not happening.
     */
    fun onTick(nowMillis: Long): List<Frame> {
        if (!awaitingAnswer) return emptyList()
        val startedAt = handshakeStartedAtMillis ?: return emptyList()
        if (nowMillis - startedAt >= limits.handshakeTimeoutMillis) {
            awaitingAnswer = false
            val current = peer
            _state.value = if (current != null) {
                CompanionPairingState.NoResponse(current)
            } else {
                CompanionPairingState.Idle
            }
            return emptyList()
        }
        // Armed at the bond, but nothing has been sent yet: there is no link to
        // repeat on, and the deadline above is the only clock that runs.
        val sentAt = helloSentAtMillis ?: return emptyList()
        if (!helloRepeated && nowMillis - sentAt >= limits.handshakeRepeatMillis) {
            helloRepeated = true
            if (!hellos.allow(nowMillis)) return emptyList()
            helloSentAtMillis = nowMillis
            helloSendCount++
            val repeat = helloFrame()
            helloSeq = repeat.seq
            return listOf(repeat)
        }
        return emptyList()
    }

    /**
     * A frame from the primary. Returns the answers to send; anything
     * unrecognised yields an empty list, because unknown frames are dropped
     * before business logic (ADR-005).
     */
    fun onFrame(frame: Frame, nowMillis: Long): List<Frame> = when (val payload = frame.payload) {
        is HelloPayload -> onPeerHello(frame, payload, nowMillis)
        is AckPayload -> onAck(payload, nowMillis)
        else -> emptyList()
    }

    /**
     * May this frame go out (the data gate of ADR-006)?
     *
     * The companion sends control frames only, but the rule is the same on both
     * ends: nothing that carries ride data leaves before the identity check
     * passed. Control frames pass, or the handshake could never open the gate.
     */
    fun allowsOutbound(frame: Frame): Boolean =
        !frame.type.carriesData() || identityConfirmed

    /**
     * Forget the pair on this side, so another primary may be recorded (ADR-006).
     *
     * This is a return to the start, not a retry: the record goes, every wait of
     * the current link is cancelled and the state is [CompanionPairingState.Idle],
     * which puts the screen back at the «Подключиться» step. Nothing is sent and
     * nothing restarts by itself — the next attempt begins only when the rider
     * taps Connect (or the primary opens a new handshake, which is answered in
     * [onPeerHello]). The graph closes the link on this call, so a late `Live` or
     * a late bond broadcast cannot resurrect the handshake either.
     */
    fun forgetPair() {
        store.clear()
        peer = null
        peerDeviceId = null
        helloSeq = null
        identityConfirmed = false
        linkLive = false
        helloSentAtMillis = null
        handshakeStartedAtMillis = null
        helloRepeated = false
        awaitingAnswer = false
        pendingOkAck = false
        _state.value = CompanionPairingState.Idle
    }

    private fun onPeerHello(frame: Frame, payload: HelloPayload, nowMillis: Long): List<Frame> {
        if (payload.role != Role.PRIMARY) return emptyList()
        val current = peer ?: return emptyList()
        if (!speaksOurSchema(payload)) {
            awaitingAnswer = false
            _state.value = CompanionPairingState.VersionMismatch
            return listOf(ack(frame, AckStatus.VERSION_MISMATCH))
        }
        peerDeviceId = payload.deviceId.copyOf()
        val record = store.load()
        if (record != null) {
            val sameAddress = record.matchesAddress(current.address)
            val sameDevice = record.deviceIdPrimary.contentEquals(payload.deviceId)
            if (!sameAddress || !sameDevice) {
                // Another phone: ack(5), no record written, gate stays closed.
                identityConfirmed = false
                awaitingAnswer = false
                _state.value = CompanionPairingState.IdentityMismatch(current)
                return listOf(ack(frame, AckStatus.PEER_IDENTITY_MISMATCH))
            }
        }
        // The two halves of the handshake may arrive in either order, and a lost
        // `hello` must not leave an already-accepted link waiting: an `ack(ok)`
        // that came first completes here, now that the primary's `deviceId` is
        // known.
        if (pendingOkAck && !identityConfirmed) {
            pendingOkAck = false
            openLink(current, nowMillis)
            return emptyList()
        }
        // The primary started a new handshake after "forget pair" on its side.
        // Our own handshake may already be over in a diagnosis, so waiting is a
        // dead end: answer in kind and the pair comes back without a restart.
        val diagnosed = _state.value is CompanionPairingState.NoResponse ||
            _state.value is CompanionPairingState.IdentityMismatch
        if (linkLive && !awaitingAnswer && !identityConfirmed && diagnosed) {
            return startHandshake(nowMillis)
        }
        return emptyList()
    }

    private fun onAck(payload: AckPayload, nowMillis: Long): List<Frame> {
        // `ack` belongs to a concrete `hello`: a stray one confirms nothing.
        if (payload.ackedSeq != helloSeq) return emptyList()
        val current = peer ?: return emptyList()
        when (payload.status) {
            AckStatus.OK -> {
                // The primary said "ok" but its own `hello` has not arrived yet:
                // without its `deviceId` no record may be written. The clock keeps
                // running and the `hello` completes the same handshake.
                if (peerDeviceId == null && store.load() == null) {
                    pendingOkAck = true
                    return emptyList()
                }
                awaitingAnswer = false
                openLink(current, nowMillis)
            }

            AckStatus.PEER_IDENTITY_MISMATCH -> {
                awaitingAnswer = false
                identityConfirmed = false
                _state.value = CompanionPairingState.IdentityMismatch(current)
            }

            AckStatus.VERSION_MISMATCH -> {
                awaitingAnswer = false
                identityConfirmed = false
                _state.value = CompanionPairingState.VersionMismatch
            }

            // Any other refusal is a value, not a state of its own: the gate stays
            // closed and the screen keeps saying that the identity is unconfirmed.
            else -> identityConfirmed = false
        }
        return emptyList()
    }

    /**
     * The handshake is complete on both halves: write the record if there is
     * none, open the gate and say so (ADR-006).
     *
     * A promise of "ok" never opens the gate for a stranger: with a record in
     * place the address from the link and the announced `deviceId` still have to
     * match it (INV-20).
     */
    private fun openLink(current: PairingPeer, nowMillis: Long) {
        awaitingAnswer = false
        pendingOkAck = false
        val record = store.load()
        if (record != null) {
            val sameAddress = record.matchesAddress(current.address)
            val sameDevice = peerDeviceId?.let { record.deviceIdPrimary.contentEquals(it) } ?: false
            if (!sameAddress || !sameDevice) {
                identityConfirmed = false
                _state.value = CompanionPairingState.IdentityMismatch(current)
                return
            }
        } else {
            val primaryId = peerDeviceId ?: return
            // The record is written from facts: the address from the link and the
            // `deviceId` the primary announced. It is never replaced while one
            // exists (ADR-006).
            store.save(
                PairingRecord(
                    deviceIdPrimary = primaryId.copyOf(),
                    deviceIdCompanion = localDeviceId.copyOf(),
                    peerAddress = current.address,
                    pairedAtMillis = nowMillis,
                ),
            )
        }
        identityConfirmed = true
        _state.value = CompanionPairingState.Connected(current)
    }

    /** Is the primary's `hello` range inside schema major 2 (ADR-005)? */
    private fun speaksOurSchema(payload: HelloPayload): Boolean {
        if (payload.protoMin.major != payload.protoMax.major) return false
        if (payload.protoMin.minor > payload.protoMax.minor) return false
        val remote = VersionRange(payload.protoMin, payload.protoMax)
        return VersionNegotiation.negotiate(LOCAL_RANGE, remote) is NegotiationResult.Compatible
    }

    /**
     * Fresh `hello` and a fresh deadline: the one place where a `hello` leaves,
     * so the count in the diagnostics row is the number of frames really sent.
     */
    private fun startHandshake(nowMillis: Long): List<Frame> {
        val hello = helloFrame()
        helloSeq = hello.seq
        helloSentAtMillis = nowMillis
        handshakeStartedAtMillis = nowMillis
        helloRepeated = false
        pendingOkAck = false
        awaitingAnswer = true
        helloSendCount++
        // The first hello of a link is always sent: a reconnect may follow a
        // drop inside five seconds, and a gate that stays shut is worse than the
        // limiter. The limiter then decides whether a repeat is allowed.
        hellos.allow(nowMillis)
        return listOf(hello)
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
 * `icon`, `media_metadata`. Everything else is control and must pass.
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
