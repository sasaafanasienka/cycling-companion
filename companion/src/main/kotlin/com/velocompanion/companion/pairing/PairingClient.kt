package com.velocompanion.companion.pairing

import com.velocompanion.companion.link.LinkEvent
import com.velocompanion.companion.link.LinkEventKind
import com.velocompanion.companion.link.LinkEventLog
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
import com.velocompanion.protocol.payload.TimeSyncPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pairing machine of `companion`: the client half of ADR-006 (R39..R50, INV-20).
 *
 * It is the mirror image of `PairingCoordinator` on the primary phone, not a copy
 * of it: the two roles differ in who searches, who bonds and who opens the
 * stream, so their state machines live in separate files and are not mirrored.
 * What they share is the vocabulary — [PairingContract], [IdentityContract] and
 * [LinkEventLog].
 *
 * The order is the one ADR-006 fixed — **GATT first, bond second**, and identity
 * **over reads and writes, never over a notification**:
 *
 * 1. [startSearch] opens the rider-facing search with its 30 s window (R47,
 *    R49) and Retry (R50).
 * 2. [onPeerFound] takes the connected primary as the OS reports it. A recorded
 *    pair whose address differs is another phone before any bond (INV-20).
 * 3. The rider taps "Pair" on the **primary**; this side never calls
 *    `createBond()`, because the system dialog would then appear on the other
 *    phone without its rider acting (ADR-006).
 * 4. After the bond the identity exchange runs: [IdentityStep.WriteAnnounce],
 *    then [IdentityStep.ReadIdentity]. Each step has a 5 s window and one retry
 *    ([PairingLimits.identityOpTimeoutMillis]); a step that never answers ends
 *    in [CompanionPairingState.NoResponse], not in a screen that waits forever.
 * 5. [onIdentityRead] checks both halves of the answer — the status and the
 *    `deviceId` of the phone that claims to be the pair — and either opens the
 *    stream or says "это другой телефон" / "версии несовместимы".
 * 6. The frame subscription is independent: identity does not wait for it, and
 *    a missing subscription is [CompanionPairingState.LinkUpNoData], never a
 *    failed handshake.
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
    /** The link journal the screen lists and copies (INV-5). */
    private val events: LinkEventLog = LinkEventLog(),
    /** Journal hook: one completed `time_sync` exchange for the OKR-4 offset. */
    private val onTimeSyncSample: (TimeSyncSample) -> Unit = {},
    /**
     * Resolves the peer's stable public identity address from the system bond
     * list (bug 16). The default returns `null`: tests and platforms without a
     * bond list keep the recorded LE address alone.
     */
    private val resolveIdentityAddress: (String) -> String? = { null },
) {

    init {
        require(localDeviceId.size == PairingRecord.DEVICE_ID_BYTES) {
            "deviceId must be ${PairingRecord.DEVICE_ID_BYTES} bytes: ${localDeviceId.size}"
        }
    }

    private val _state = MutableStateFlow<CompanionPairingState>(CompanionPairingState.Idle)
    private val _degradation = MutableStateFlow<CompanionDegradation?>(null)

    /** What the rider sees: searching, waiting, checking, connected or refused. */
    val state: StateFlow<CompanionPairingState> = _state.asStateFlow()

    /** Why pairing is impossible right now (INV-5); `null` when nothing blocks it. */
    val degradation: StateFlow<CompanionDegradation?> = _degradation.asStateFlow()

    private var peer: PairingPeer? = null
    private var identityConfirmed: Boolean = false

    /** The step of the identity exchange in flight, or `null` when none is. */
    private var step: IdentityStep? = null

    /** When the step in flight began, in monotonic milliseconds. */
    private var stepStartedAtMillis: Long? = null

    /** How many times the step in flight was tried: `1` is the first attempt. */
    private var stepAttempts: Int = 0

    /** When the whole identity attempt began: the screen counts its seconds from here. */
    private var attemptStartedAtMillis: Long? = null

    /** When the verdict became `Ok`: the subscription deadline counts from here. */
    private var identityCompletedAtMillis: Long? = null

    /** `true` while the frame subscription is in place: only then can data flow. */
    private var linkLive: Boolean = false

    /** Effective schema version negotiated from the primary's `hello`, or `null` before it. */
    private var peerNegotiated: Version? = null

    /** `true` once the OS accepted the frame `CCCD`: data frames can travel. */
    private var subscribed: Boolean = false

    /** Last refusal code of the frame subscription, or `null` when it never refused. */
    private var subscriptionFailure: Int? = null

    /** `true` once the session `hello` went out for this link: it is not a gate. */
    private var helloSentForLink: Boolean = false

    /** E01-REQ-59/60: 30 s cadence, immediate after reconnect, offset from lowest RTT. */
    private val timeSync = TimeSyncExchange()

    /** The last verdict of the identity exchange, for the diagnostics row. */
    var lastVerdict: IdentityVerdict? = null
        private set

    /** How many `ANNOUNCE` writes this app issued, retries included. */
    var announceWrites: Int = 0
        private set

    /** How many `IDENTITY` reads ran to completion, retries included. */
    var identityReads: Int = 0
        private set

    /** The connected primary, or `null` when there is no link. */
    val connectedPeer: PairingPeer? get() = peer

    /** `true` only after the primary confirmed our identity; it is what opens the walkie-talkie. */
    val isIdentityConfirmed: Boolean get() = identityConfirmed

    /** `true` while the frame subscription is in place: the diagnostics row reads it. */
    val isLinkLive: Boolean get() = linkLive

    /** `true` once the OS accepted the frame `CCCD`. */
    val isSubscribed: Boolean get() = subscribed

    /**
     * The next shared frame sequence number. Media commands are built by the
     * graph on this same counter, so `hello`/`ack` and `media_command` never
     * share a sequence by accident (E01-REQ-20, E05-REQ-25).
     */
    fun nextSeq(): Int = seq.next()

    /**
     * Effective schema version negotiated with the primary's `hello` (ADR-005,
     * ADR-015); `null` until a compatible primary `hello` arrived on this link.
     */
    val negotiatedVersion: Version? get() = peerNegotiated

    /** `true` when the negotiated range includes 2.1, so `ride_session` may arrive. */
    val peerSupportsRideSession: Boolean
        get() = peerNegotiated?.let { it.major == Version.CURRENT_MAJOR && it.minor >= 1 } == true

    /** Offset adopted from the lowest-RTT `time_sync` exchange, or `null` before four. */
    val adoptedOffsetMillis: Long? get() = timeSync.adoptedOffsetMillis

    /** RTT of the last completed `time_sync` exchange, for diagnostics. */
    val timeSyncLastRttMillis: Long? get() = timeSync.lastRttMillis

    /** How many `time_sync` exchanges completed in this session. */
    val timeSyncExchanges: Int get() = timeSync.completedExchanges

    /** The journal of the link: the last eight facts, for the screen and the copy button. */
    fun events(): List<String> = events.lines().map { it.display() }

    /** The same journal as one text, ready for the clipboard. */
    fun eventsText(): String = events.text()

    /**
     * Seconds since this identity attempt began, or `null` when none is running.
     *
     * The screen draws its spinner and its «Проверяем связь… N с» line from this
     * value, so a wait that is really happening is visible and an error state has
     * no progress at all.
     */
    fun identitySeconds(nowMillis: Long): Long? {
        if (identityConfirmed) return null
        if (_state.value !is CompanionPairingState.CheckingIdentity) return null
        val startedAt = attemptStartedAtMillis ?: return null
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
     * (ADR-006). With a bond already in place the identity exchange starts here —
     * that is the "bond exists at start" path, and it needs no notification to
     * walk it.
     *
     * A new peer is a new attempt: every wait of the previous link is dropped.
     */
    fun onPeerFound(peer: PairingPeer, bonded: Boolean, nowMillis: Long): List<IdentityStep> {
        this.peer = peer
        resetIdentity()
        val record = store.load()
        if (record != null && !peerMatchesRecord(record, peer.address)) {
            _state.value = CompanionPairingState.IdentityMismatch(peer)
            return emptyList()
        }
        _state.value = when {
            bonded -> CompanionPairingState.CheckingIdentity(peer)
            record != null -> CompanionPairingState.BondMissing(peer)
            else -> CompanionPairingState.WaitingForBond(peer)
        }
        if (!bonded) return emptyList()
        return beginIdentity(nowMillis)
    }

    /** What the OS reports about the bond of the connected primary (R43). */
    fun onBondChanged(peerAddress: String, bond: PeerBond) {
        val current = peer ?: return
        if (!current.address.equals(peerAddress, ignoreCase = true)) return
        if (_state.value is CompanionPairingState.IdentityMismatch) return
        if (identityConfirmed) return
        val recorded = store.load() != null
        _state.value = when (bond) {
            PeerBond.BONDED -> CompanionPairingState.CheckingIdentity(current)
            PeerBond.BONDING -> CompanionPairingState.WaitingForBond(current)
            PeerBond.NONE ->
                if (recorded) {
                    CompanionPairingState.BondMissing(current)
                } else {
                    CompanionPairingState.WaitingForBond(current)
                }
        }
    }

    /**
     * The OS reports `BOND_BONDED` for the connected primary (ADR-006 step 4).
     *
     * This is the moment the pair is ready, so the identity exchange starts here:
     * write our `deviceId`, then read the primary's answer. The bond state is
     * re-reported by the OS more than once, and an attempt already in flight is
     * not restarted — a second write would cost a second op window for nothing.
     */
    fun onBondReady(nowMillis: Long): List<IdentityStep> {
        val current = peer ?: return emptyList()
        if (_state.value is CompanionPairingState.IdentityMismatch) return emptyList()
        if (identityConfirmed) return emptyList()
        if (_state.value !is CompanionPairingState.CheckingIdentity) {
            _state.value = CompanionPairingState.CheckingIdentity(current)
        }
        if (step != null) return emptyList()
        return beginIdentity(nowMillis)
    }

    /**
     * The stack answered the `ANNOUNCE` write with [status].
     *
     * Success moves to the read; a refusal costs one retry and then the explicit
     * [CompanionPairingState.NoResponse], so a write the stack cannot complete is
     * a state on the screen rather than a spinner.
     */
    fun onAnnounceWritten(status: Int, nowMillis: Long): List<IdentityStep> {
        if (step != IdentityStep.WriteAnnounce) return emptyList()
        if (status == GATT_SUCCESS) return readIdentity(nowMillis)
        return retryOrGiveUp(nowMillis)
    }

    /**
     * The stack answered the `IDENTITY` read with [value] and [status].
     *
     * The answer is judged by [verdictForIdentity], which checks the status and
     * our own record: a well-behaved stranger still does not open the pair. A
     * `Pending` answer keeps the attempt alive — the primary may not have our
     * announce yet — and the op window decides when that becomes «Не отвечает».
     */
    fun onIdentityRead(value: ByteArray?, status: Int, nowMillis: Long): List<IdentityStep> {
        if (step != IdentityStep.ReadIdentity) return emptyList()
        identityReads++
        if (status != GATT_SUCCESS) return retryOrGiveUp(nowMillis)
        val current = peer ?: return emptyList()
        val decoded = IdentityPayload.decode(value)
        val verdict = verdictForIdentity(decoded, store.load())
        lastVerdict = verdict
        return when (verdict) {
            IdentityVerdict.Ok -> {
                complete(current, decoded, nowMillis)
                emptyList()
            }

            IdentityVerdict.PeerMismatch -> {
                fail(
                    state = CompanionPairingState.IdentityMismatch(current),
                    status = IdentityStatus.PEER_IDENTITY_MISMATCH,
                    nowMillis = nowMillis,
                )
                emptyList()
            }

            IdentityVerdict.VersionMismatch -> {
                fail(
                    state = CompanionPairingState.VersionMismatch,
                    status = IdentityStatus.VERSION_MISMATCH,
                    nowMillis = nowMillis,
                )
                emptyList()
            }

            // No verdict yet: the primary has not processed our announce. The
            // window of this step keeps running and the tick retries it once.
            IdentityVerdict.Pending -> emptyList()
        }
    }

    /**
     * The connected primary has no `IDENTITY` characteristic: an older build
     * that cannot answer the exchange at all. An explicit state, not a timeout.
     */
    fun onIdentityUnsupported() {
        step = null
        identityConfirmed = false
        _state.value = CompanionPairingState.VersionMismatch
    }

    /**
     * `hello` of `companion`: role, schema range and `deviceId` (ADR-005).
     *
     * New builds advertise `2.0..2.1`, never `2.1..2.1`, so a v2.0 primary
     * still finds a common major and negotiates effective 2.0 (ADR-015).
     */
    fun helloFrame(): Frame = Frame(
        seq = seq.next(),
        payload = HelloPayload(
            protoMin = Version.V2_0,
            protoMax = Version.V2_1,
            role = Role.COMPANION,
            caps = CAPABILITIES,
            deviceId = localDeviceId.copyOf(),
            appVersion = APP_VERSION,
        ),
    )

    /**
     * The session `hello` due once the identity verdict and a live link have
     * both happened, in either order. The identity clock calls this so a link
     * that went live before the verdict still sends its one hello.
     */
    fun sessionHello(nowMillis: Long): List<Frame> = helloIfDue(nowMillis)

    /**
     * The frame subscription is up: the link is encrypted and data can travel.
     *
     * It is deliberately **not** a trigger of anything identity-related: a
     * subscription that never comes up is [CompanionPairingState.LinkUpNoData],
     * and identity has already been decided by the read. The session `hello`
     * leaves here when the verdict is already known; when the link went live
     * first, [sessionHello] sends it on the identity clock as soon as the
     * verdict is in.
     */
    fun onLinkLive(nowMillis: Long): List<Frame> {
        val firstForThisLink = !linkLive
        linkLive = true
        if (firstForThisLink) timeSync.onReconnect()
        return helloIfDue(nowMillis)
    }

    /**
     * The `time_sync` clock (E01-REQ-59). Called by the graph while a session is
     * live: asks every 30 s and immediately after each reconnect. The frame is
     * CONTROL and is not throttled; the graph puts it straight into its sender.
     */
    fun timeSyncTick(nowMillis: Long): List<Frame> {
        if (!identityConfirmed || !linkLive) return emptyList()
        val payload = timeSync.request(nowMillis) ?: return emptyList()
        return listOf(Frame(seq = seq.next(), payload = payload))
    }

    /**
     * The OS accepted or refused the frame `CCCD` (ADR-006).
     *
     * [failureCode] is the GATT status of a refused write, or `null` when the
     * subscription simply has not happened yet. A refusal after a confirmed
     * identity is the data state immediately; silence is the data state once the
     * op window runs out (see [onTick]).
     */
    fun onSubscriptionChanged(subscribed: Boolean, failureCode: Int?) {
        this.subscribed = subscribed
        this.subscriptionFailure = failureCode
        val current = peer ?: return
        if (!identityConfirmed) return
        if (subscribed) {
            if (_state.value is CompanionPairingState.LinkUpNoData) {
                _state.value = CompanionPairingState.Connected(current)
            }
            return
        }
        if (failureCode != null) {
            _state.value = CompanionPairingState.LinkUpNoData(current, failureCode)
        }
    }

    /** The rider tapped «Повторить подписку»: the graph writes the `CCCD` again. */
    fun onResubscribeRequested() {
        subscriptionFailure = null
    }

    /**
     * The identity clock. Called by the graph while a link exists.
     *
     * One rule: an operation that has not answered inside
     * [PairingLimits.identityOpTimeoutMillis] is retried once and then becomes
     * [CompanionPairingState.NoResponse]. A confirmed identity with no
     * subscription inside the same window becomes
     * [CompanionPairingState.LinkUpNoData] — a different sentence, because the
     * link is fine and only the frames are missing.
     */
    fun onTick(nowMillis: Long): List<IdentityStep> {
        val startedAt = stepStartedAtMillis
        if (step != null && startedAt != null && nowMillis - startedAt >= limits.identityOpTimeoutMillis) {
            return retryOrGiveUp(nowMillis)
        }
        val confirmedAt = identityCompletedAtMillis
        if (identityConfirmed && !subscribed && confirmedAt != null &&
            nowMillis - confirmedAt >= limits.identityOpTimeoutMillis
        ) {
            val current = peer ?: return emptyList()
            _state.value = CompanionPairingState.LinkUpNoData(current, subscriptionFailure)
        }
        return emptyList()
    }

    /**
     * A frame from the primary. Returns the answers to send; anything
     * unrecognised yields an empty list, because unknown frames are dropped
     * before business logic (ADR-005).
     *
     * `hello` is answered with an `ack` that reflects the identity verdict, but
     * it neither opens nor closes the link: identity was decided by the read.
     */
    fun onFrame(frame: Frame, nowMillis: Long): List<Frame> = when (val payload = frame.payload) {
        is HelloPayload -> onPeerHello(frame, payload)
        is TimeSyncPayload -> onTimeSync(payload, nowMillis)
        else -> emptyList()
    }

    /** The primary's answer: compute RTT/offset; a stale `t0` is ignored. */
    private fun onTimeSync(payload: TimeSyncPayload, nowMillis: Long): List<Frame> {
        val sample = timeSync.onResponse(payload, nowMillis)
        if (sample != null) onTimeSyncSample(sample)
        return emptyList()
    }

    /**
     * May this frame go out (the data gate of ADR-006)?
     *
     * The companion sends control frames only, but the rule is the same on both
     * ends: nothing that carries ride data leaves before the identity check
     * passed. Control frames pass, or the exchange could never finish.
     */
    fun allowsOutbound(frame: Frame): Boolean =
        !frame.type.requiresConfirmedIdentity() || identityConfirmed

    /**
     * The link dropped: the answers we were waiting for are gone (story 5 reconnects).
     *
     * The disconnect itself is journaled by the transport, which owns the GATT
     * status; this method only clears the identity state.
     */
    fun onLinkLost() {
        timeSync.onLinkLost()
        peer = null
        resetIdentity()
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
     * Forget the pair on this side, so another primary may be recorded (ADR-006).
     *
     * This is a return to the start, not a retry: the record goes, every wait of
     * the current link is cancelled and the state is [CompanionPairingState.Idle],
     * which puts the screen back at the «Подключиться» step. Nothing is sent and
     * nothing restarts by itself — the next attempt begins only when the rider
     * taps Connect. The graph closes the link on this call, so a late `Live` or
     * a late bond broadcast cannot resurrect the attempt either.
     */
    fun forgetPair() {
        store.clear()
        peer = null
        resetIdentity()
        _state.value = CompanionPairingState.Idle
    }

    private fun resetIdentity() {
        identityConfirmed = false
        step = null
        stepStartedAtMillis = null
        stepAttempts = 0
        attemptStartedAtMillis = null
        identityCompletedAtMillis = null
        linkLive = false
        subscribed = false
        subscriptionFailure = null
        helloSentForLink = false
        peerNegotiated = null
        hellos.reset()
        lastVerdict = null
    }

    /** Start a fresh attempt: one `ANNOUNCE` write, then the read. */
    private fun beginIdentity(nowMillis: Long): List<IdentityStep> {
        step = IdentityStep.WriteAnnounce
        stepStartedAtMillis = nowMillis
        stepAttempts = 1
        attemptStartedAtMillis = nowMillis
        announceWrites++
        return listOf(IdentityStep.WriteAnnounce)
    }

    private fun readIdentity(nowMillis: Long): List<IdentityStep> {
        step = IdentityStep.ReadIdentity
        stepStartedAtMillis = nowMillis
        stepAttempts = 1
        return listOf(IdentityStep.ReadIdentity)
    }

    /**
     * The operation failed or ran out of time: one more try, then «Не отвечает».
     *
     * The retry re-arms the same step's window; the journal already has the
     * refusal code, so the screen says exactly what did not answer.
     */
    private fun retryOrGiveUp(nowMillis: Long): List<IdentityStep> {
        val current = step ?: return emptyList()
        if (stepAttempts <= limits.identityOpRetries) {
            stepAttempts++
            stepStartedAtMillis = nowMillis
            if (current == IdentityStep.WriteAnnounce) announceWrites++
            return listOf(current)
        }
        step = null
        stepStartedAtMillis = null
        val peer = peer ?: return emptyList()
        _state.value = CompanionPairingState.NoResponse(peer)
        return emptyList()
    }

    /**
     * Does the linked address [address] belong to the pair record through the
     * recorded addresses or through the system-bond identity resolved for it?
     *
     * A resolver failure degrades to the plain recorded-address check; a raw new
     * RPA that the bond list maps to the recorded identity is the same peer.
     */
    private fun peerMatchesRecord(record: PairingRecord, address: String): Boolean {
        if (record.matchesAddress(address)) return true
        val resolved = resolveIdentityAddress(address) ?: return false
        return record.matchesAddress(resolved)
    }

    /**
     * The identity check passed: write the record if there is none, open the gate
     * and say so (ADR-006).
     *
     * A promise of "ok" never opens the gate for a stranger: with a record in
     * place the address from the link and the `deviceId` read back still have to
     * match it (INV-20), and that is exactly what [verdictForIdentity] checked.
     */
    private fun complete(current: PairingPeer, value: IdentityValue?, nowMillis: Long) {
        if (value == null) return
        step = null
        stepStartedAtMillis = null
        if (store.load() == null) {
            // The record is written from facts: the answer of the primary, the
            // address from the link and the stable public identity the system
            // bond exposes for that peer (bug 16). It is never replaced while
            // one exists.
            val identity = resolveIdentityAddress(current.address)
                ?.takeIf { !it.equals(current.address, ignoreCase = true) }
            store.save(
                PairingRecord(
                    deviceIdPrimary = value.deviceId.copyOf(),
                    deviceIdCompanion = localDeviceId.copyOf(),
                    peerAddress = current.address,
                    pairedAtMillis = nowMillis,
                    peerIdentityAddress = identity,
                ),
            )
        }
        identityConfirmed = true
        identityCompletedAtMillis = nowMillis
        events.record(LinkEvent(LinkEventKind.IDENTITY, ok = true), nowMillis)
        _state.value = CompanionPairingState.Connected(current)
    }

    private fun fail(state: CompanionPairingState, status: Int, nowMillis: Long) {
        step = null
        stepStartedAtMillis = null
        identityConfirmed = false
        events.record(LinkEvent(LinkEventKind.IDENTITY, ok = false, code = status), nowMillis)
        _state.value = state
    }

    /** The session `hello`: one per link, sent only after the identity is confirmed. */
    private fun helloIfDue(nowMillis: Long): List<Frame> {
        if (!identityConfirmed || !linkLive || helloSentForLink) return emptyList()
        if (!hellos.allow(nowMillis)) return emptyList()
        helloSentForLink = true
        return listOf(helloFrame())
    }

    private fun onPeerHello(frame: Frame, payload: HelloPayload): List<Frame> {
        if (payload.role != Role.PRIMARY) return emptyList()
        if (peer == null) return emptyList()
        val negotiated = negotiate(payload)
        if (negotiated == null) {
            peerNegotiated = null
            if (!identityConfirmed) _state.value = CompanionPairingState.VersionMismatch
            return listOf(ack(frame, AckStatus.VERSION_MISMATCH))
        }
        peerNegotiated = negotiated
        return listOf(ack(frame, identityAckStatus()))
    }

    /** The `ack` status that matches the identity verdict this side knows. */
    private fun identityAckStatus(): Int = when (lastVerdict) {
        IdentityVerdict.Ok -> AckStatus.OK
        IdentityVerdict.PeerMismatch -> AckStatus.PEER_IDENTITY_MISMATCH
        IdentityVerdict.VersionMismatch -> AckStatus.VERSION_MISMATCH
        IdentityVerdict.Pending, null -> AckStatus.NOT_READY
    }

    /** The effective version with the primary's range, or `null` if incompatible (ADR-005). */
    private fun negotiate(payload: HelloPayload): Version? {
        if (payload.protoMin.major != payload.protoMax.major) return null
        if (payload.protoMin.minor > payload.protoMax.minor) return null
        val remote = VersionRange(payload.protoMin, payload.protoMax)
        return (VersionNegotiation.negotiate(LOCAL_RANGE, remote) as? NegotiationResult.Compatible)?.effective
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

        /** Schema this build speaks: major 2, minors 0..1 (ADR-015). */
        val LOCAL_RANGE: VersionRange = VersionRange(Version.V2_0, Version.V2_1)
    }
}

/**
 * Which frames carry ride data and are therefore gated by identity.
 *
 * The list is the one ADR-006 gives: `telemetry`, `position`, `notification`,
 * `icon`, `media_metadata`. Everything else is control and must pass.
 */
private fun FrameType.requiresConfirmedIdentity(): Boolean = when (this) {
    FrameType.TELEMETRY,
    FrameType.POSITION,
    FrameType.NOTIFICATION,
    FrameType.ICON,
    FrameType.MEDIA_METADATA,
    FrameType.RIDE_SESSION,
    -> true

    FrameType.ACK,
    FrameType.HELLO,
    FrameType.TIME_SYNC,
    FrameType.MEDIA_COMMAND,
    FrameType.RIDE_CONTROL,
    -> false
}
