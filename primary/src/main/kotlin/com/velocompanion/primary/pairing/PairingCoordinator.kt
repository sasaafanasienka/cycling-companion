package com.velocompanion.primary.pairing

import com.velocompanion.primary.link.LinkEvent
import com.velocompanion.primary.link.LinkEventKind
import com.velocompanion.primary.link.LinkEventLog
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
import com.velocompanion.protocol.payload.TimeSyncPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pairing machine of `primary` (AD-6, R37..R52, INV-20).
 *
 * One deterministic class with no Android and no clock: time comes in as an
 * argument, so the search window and the identity window are testable on the JVM
 * without `sleep` and without two phones. Everything it does outwards is
 * returning frames to send and moving [state]; GATT, the bond and preferences
 * arrive as interfaces ([PairingRecordStore]) or as calls from the link layer.
 *
 * The order is the one ADR-006 fixed — **GATT first, bond second**, and identity
 * **over reads and writes, never over a notification**:
 *
 * 1. `primary` advertises; the `companion` connects over GATT unencrypted.
 * 2. [onPeerConnected] puts the found phone on the screen with its name and
 *    address (R41); the rider taps "Pair" and the graph calls `createBond()`
 *    (R42) — [onBondRequested] is that tap.
 * 3. The system passkey dialog appears on both phones; `companion` shows the
 *    waiting state (R43).
 * 4. After `BOND_BONDED` the peer **writes** its `deviceId` into `ANNOUNCE`.
 *    [onPeerAnnounce] checks it against the record, creates the record when there
 *    is none, and the value it returns is what the peer **reads** back from
 *    `IDENTITY` — a read has a callback and a status, a notification does not.
 * 5. [onFrame] still answers a valid `hello` with an `ack` that reflects the
 *    verdict, but the verdict itself came from the write, not from the frame.
 * 6. Only after `status 0` do data frames pass [allowsOutbound] — the data gate
 *    of ADR-006. The frame subscription is a separate fact: a peer that never
 *    subscribes is [PairingState.LinkUpNoData], not a failed identity check.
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
    /** The link journal the screen lists and copies (INV-5). */
    private val events: LinkEventLog = LinkEventLog(),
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

    private val _state = MutableStateFlow<PairingState>(PairingState.Idle)
    private val _degradation = MutableStateFlow<PairingDegradation?>(null)

    /** What the rider sees: waiting, found, bonding, checking, connected or refused. */
    val state: StateFlow<PairingState> = _state.asStateFlow()

    /** Why pairing is impossible right now (INV-5); `null` when nothing blocks it. */
    val degradation: StateFlow<PairingDegradation?> = _degradation.asStateFlow()

    private var peer: PairingPeer? = null
    private var peerBonded: Boolean = false
    private var identityConfirmed: Boolean = false
    private var advertisingStartedAtMillis: Long? = null

    /** `true` while the peer's frame subscription is in place: frames can travel. */
    private var linkLive: Boolean = false

    /** Effective schema version negotiated from the peer's `hello`, or `null` before it. */
    private var peerNegotiated: Version? = null

    /** `true` once the peer's `CCCD` write was accepted. */
    private var subscribed: Boolean = false

    /** Last GATT status of a refused frame subscription, or `null` while none. */
    private var subscriptionFailure: Int? = null

    /** The last announcement of the connected peer, or `null` before the first write. */
    private var lastAnnouncement: PeerAnnouncement? = null

    /** The identity answer served from `IDENTITY`: `status` is the verdict. */
    private var identityStatus: Int = IdentityStatus.PENDING

    /** When the identity window opened: the bond, or the connect when already bonded. */
    private var identityStartedAtMillis: Long? = null

    /** When the verdict became `Ok`: the subscription window counts from here. */
    private var identityCompletedAtMillis: Long? = null

    /** The peer's retries already ran out: no third window on this link. */
    private var identityExpired: Boolean = false

    /** `true` once this side's session `hello` went out for this link. */
    private var helloSentForLink: Boolean = false

    /** How many `hello` this app has actually put on a link, for the diagnostics row. */
    var helloSendCount: Int = 0
        private set

    /** How many times the peer read our `IDENTITY`, for the diagnostics row. */
    var identityReads: Int = 0
        private set

    /** `true` once the peer has announced itself at least once. */
    val announced: Boolean get() = lastAnnouncement != null

    /** The connected peer, or `null` when there is no link. */
    val connectedPeer: PairingPeer? get() = peer

    /** `true` only after the identity check passed; it is what opens the stream. */
    val isIdentityConfirmed: Boolean get() = identityConfirmed

    /** `true` while the peer's frame subscription is in place. */
    val isLinkLive: Boolean get() = linkLive

    /** `true` once the peer's `CCCD` write was accepted. */
    val isSubscribed: Boolean get() = subscribed

    /**
     * Effective schema version negotiated with the peer's `hello` (ADR-005,
     * ADR-015); `null` until a compatible companion `hello` arrived on this link.
     */
    val negotiatedVersion: Version? get() = peerNegotiated

    /** `true` when the negotiated range includes 2.1, so `ride_session` may be sent. */
    val peerSupportsRideSession: Boolean
        get() = peerNegotiated?.let { it.major == Version.CURRENT_MAJOR && it.minor >= 1 } == true

    /** The verdict this side serves, for the diagnostics row. */
    val verdict: IdentityVerdict
        get() = when (identityStatus) {
            IdentityStatus.OK -> IdentityVerdict.Ok
            IdentityStatus.PEER_IDENTITY_MISMATCH -> IdentityVerdict.PeerMismatch
            IdentityStatus.VERSION_MISMATCH -> IdentityVerdict.VersionMismatch
            else -> IdentityVerdict.Pending
        }

    /** The journal of the link: the last eight facts, for the screen and the copy button. */
    fun events(): List<String> = events.lines().map { it.display() }

    /** The same journal as one text, ready for the clipboard. */
    fun eventsText(): String = events.text()

    /**
     * Seconds since the identity window opened, or `null` when none is running.
     *
     * The screen draws its spinner and its «Проверяем связь… N с» line from this
     * value, so a wait that is really happening is visible and an error state has
     * no progress at all.
     */
    fun identitySeconds(nowMillis: Long): Long? {
        if (identityConfirmed) return null
        if (_state.value !is PairingState.CheckingIdentity) return null
        val startedAt = identityStartedAtMillis ?: return null
        return (nowMillis - startedAt).coerceAtLeast(0L) / 1_000L
    }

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
    fun onPeerConnected(peer: PairingPeer, bonded: Boolean, nowMillis: Long): List<Frame> {
        val existing = this.peer
        // The transport republishes the peer when its announced name arrives.
        // That is a name update of the same connection, not a new connection:
        // resetting identity here would wipe a verdict that was just served.
        if (existing != null && existing.address.equals(peer.address, ignoreCase = true)) {
            this.peer = peer
            if (bonded) peerBonded = true
            _state.value = withPeer(_state.value, peer)
            return emptyList()
        }
        this.peer = peer
        peerBonded = bonded
        resetIdentity()
        val record = store.load()
        if (record != null && !peerMatchesRecord(record, peer.address)) {
            _state.value = PairingState.IdentityMismatch(peer)
            return emptyList()
        }
        if (bonded) {
            _state.value = PairingState.CheckingIdentity(peer)
            armIdentity(nowMillis)
            return helloIfDue(nowMillis)
        }
        _state.value = PairingState.Found(peer)
        return emptyList()
    }

    /** Keep the displayed peer's new name without changing the identity state. */
    private fun withPeer(state: PairingState, peer: PairingPeer): PairingState = when (state) {
        is PairingState.Found -> state.copy(peer = peer)
        is PairingState.Bonding -> state.copy(peer = peer)
        is PairingState.CheckingIdentity -> state.copy(peer = peer)
        is PairingState.BondFailed -> state.copy(peer = peer)
        is PairingState.Connected -> state.copy(peer = peer)
        is PairingState.LinkUpNoData -> state.copy(peer = peer)
        is PairingState.IdentityMismatch -> state.copy(peer = peer)
        is PairingState.NoResponse -> state.copy(peer = peer)
        is PairingState.VersionMismatch -> state.copy(peer = peer)
        PairingState.Idle, is PairingState.Searching -> state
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
            PeerBond.BONDED -> if (identityConfirmed) _state.value else PairingState.CheckingIdentity(current)
            PeerBond.BONDING -> PairingState.Bonding(current)
            PeerBond.NONE ->
                if (_state.value is PairingState.Bonding || _state.value is PairingState.CheckingIdentity) {
                    PairingState.BondFailed(current)
                } else {
                    PairingState.Found(current)
                }
        }
    }

    /**
     * The OS reports `BOND_BONDED` for the connected phone (ADR-006 step 4).
     *
     * On this side the peer's subscription belongs to the peer, so a bond does not
     * make the link live by itself — but it opens the identity window and, when an
     * announcement already arrived before the bond, re-checks it with the bond in
     * place. The returned value is the new answer of `IDENTITY`.
     */
    @Synchronized
    fun onPeerBond(bonded: Boolean, nowMillis: Long): IdentityValue {
        peerBonded = bonded
        val current = peer
        if (current == null) return identityValue()
        if (!bonded) return identityValue()
        if (_state.value !is PairingState.IdentityMismatch) {
            if (!identityConfirmed) _state.value = PairingState.CheckingIdentity(current)
            armIdentity(nowMillis)
        }
        return evaluate(current.address, nowMillis)
    }

    /**
     * The peer wrote its `deviceId` into `ANNOUNCE` (ADR-006 step 4).
     *
     * This is the identity check itself: the `deviceId` and the address from the
     * link against the record, a new record when there is none and the bond is in
     * place, and the answer stored as the value of `IDENTITY`. The returned
     * [IdentityValue] is exactly what the next read of that characteristic serves.
     */
    @Synchronized
    fun onPeerAnnounce(
        announcement: PeerAnnouncement,
        address: String,
        nowMillis: Long,
        bonded: Boolean? = null,
    ): IdentityValue {
        val current = peer ?: PairingPeer(address = address)
        if (!current.address.equals(address, ignoreCase = true)) return identityValue()
        lastAnnouncement = announcement
        if (peer == null) peer = current
        // The GATT writer knows the OS bond state at the moment of the write.
        // Using it here closes the race where the write arrives before the bond
        // broadcast and the answer would otherwise stay PENDING.
        if (bonded != null) peerBonded = bonded
        return evaluate(address, nowMillis)
    }

    /** The answer `primary` serves from `IDENTITY` right now. */
    @Synchronized
    fun identityValue(): IdentityValue = IdentityValue(
        deviceId = localDeviceId.copyOf(),
        status = identityStatus,
        schemaMajor = IDENTITY_SCHEMA_MAJOR,
    )

    /** One read of `IDENTITY` was served; the diagnostics row counts them. */
    @Synchronized
    fun onIdentityServed() {
        identityReads++
    }

    /**
     * The peer's frame subscription changed (ADR-006).
     *
     * Identity does not depend on it: a subscription that never comes up after a
     * confirmed identity is [PairingState.LinkUpNoData], never a failed check.
     */
    @Synchronized
    fun onSubscriptionChanged(subscribed: Boolean, code: Int?) {
        this.subscribed = subscribed
        this.subscriptionFailure = code
        linkLive = subscribed
        val current = peer ?: return
        if (!identityConfirmed) return
        if (subscribed) {
            if (_state.value is PairingState.LinkUpNoData) _state.value = PairingState.Connected(current)
            return
        }
        if (code != null) _state.value = PairingState.LinkUpNoData(current, code)
    }

    /** The rider tapped «Повторить» in a diagnosis: a fresh identity window (R50). */
    @Synchronized
    fun restartIdentity(nowMillis: Long) {
        val current = peer ?: return
        if (identityConfirmed) return
        if (_state.value is PairingState.IdentityMismatch) return
        identityExpired = false
        // A fresh window: the old one may already have run out, and a retry that
        // kept the old start would report «Не отвечает» on the next tick.
        identityStartedAtMillis = nowMillis
        _state.value = PairingState.CheckingIdentity(current)
    }

    /**
     * The identity clock (R43). The graph calls it while a link exists.
     *
     * The window covers the peer's write and its retry: one op window per allowed
     * retry, then [PairingState.NoResponse]. Once identity is confirmed, the same
     * window decides whether the missing subscription becomes
     * [PairingState.LinkUpNoData] — the link is fine and only the frames are not.
     */
    @Synchronized
    fun onTick(nowMillis: Long) {
        val current = peer ?: return
        val startedAt = identityStartedAtMillis
        if (startedAt != null && !identityConfirmed && !identityExpired) {
            val window = limits.identityOpTimeoutMillis * (limits.identityOpRetries + 1)
            if (nowMillis - startedAt >= window) {
                identityExpired = true
                _state.value = PairingState.NoResponse(current)
                return
            }
        }
        val confirmedAt = identityCompletedAtMillis
        if (identityConfirmed && !subscribed && confirmedAt != null &&
            nowMillis - confirmedAt >= limits.identityOpTimeoutMillis
        ) {
            _state.value = PairingState.LinkUpNoData(current, subscriptionFailure)
        }
    }

    /**
     * Следующий номер кадра для того же счётчика, что у `hello`/`ack`.
     *
     * Поток `telemetry`/`position` и `ride_control` идут через тот же
     * отправитель, поэтому их `seq` обязан идти из одного счётчика стороны
     * (ADR-004): иначе два потока кадров с одним отправителем давали бы
     * совпадающие `seq` для разных типов.
     */
    fun nextSeq(): Int = seq.next()

    /**
     * `hello` of `primary`: role, schema range and `deviceId` (ADR-005).
     *
     * New builds advertise `2.0..2.1`, never `2.1..2.1`: a v2.0 peer must still
     * find a common major and negotiate effective 2.0 (ADR-015).
     */
    fun helloFrame(): Frame = Frame(
        seq = seq.next(),
        payload = HelloPayload(
            protoMin = Version.V2_0,
            protoMax = Version.V2_1,
            role = Role.PRIMARY,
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
     * The peer subscribed to the frame characteristic: the link is encrypted.
     *
     * It is deliberately not a trigger of anything identity-related — identity was
     * decided by the write. The session `hello` leaves here when the verdict is
     * already known; when the link went live first, [sessionHello] sends it on
     * the identity clock as soon as the verdict is in.
     */
    fun onLinkLive(nowMillis: Long): List<Frame> {
        linkLive = true
        return helloIfDue(nowMillis)
    }

    /** The link dropped: the gate closes and nothing is initiated by us (AD-10). */
    fun onPeerDisconnected(nowMillis: Long) {
        peer = null
        peerBonded = false
        resetIdentity()
        if (_state.value != PairingState.Idle) {
            _state.value = PairingState.Searching(nowMillis)
        }
    }

    /**
     * A frame from the peer. Returns the answers to send; anything unrecognised
     * yields an empty list, because unknown frames are dropped before business
     * logic (ADR-005).
     *
     * `hello` is answered with an `ack` that reflects the identity verdict; it
     * neither opens nor closes the link.
     */
    fun onFrame(frame: Frame, nowMillis: Long): List<Frame> = when (val payload = frame.payload) {
        is HelloPayload -> onPeerHello(frame, payload)
        is TimeSyncPayload -> onTimeSync(payload, nowMillis)
        else -> emptyList()
    }

    /**
     * E01-REQ-59: the companion asks; the primary echoes `t0` and stamps its own
     * receive time as `t1`. `time_sync` is CONTROL, so it is answered at once and
     * is not throttled by the EVENT cadence.
     */
    private fun onTimeSync(payload: TimeSyncPayload, nowMillis: Long): List<Frame> = listOf(
        Frame(
            seq = seq.next(),
            payload = TimeSyncPayload(
                t0Millis = payload.t0Millis,
                t1Millis = nowMillis and WIRE_TIME_MASK,
            ),
        ),
    )

    /**
     * May this frame go out (the data gate of ADR-006)?
     *
     * Before identity is confirmed nothing that carries data leaves the app:
     * `telemetry`, `position`, `notification`, `icon`, `media_metadata`.
     * `ride_session` is CONTROL too but carries the ride key, so it waits for
     * the verdict like a data frame. The other control frames — `hello`, `ack`,
     * `time_sync`, `ride_control`, `media_command` — always pass, otherwise the
     * gate could never be opened.
     */
    fun allowsOutbound(frame: Frame): Boolean =
        !frame.type.requiresConfirmedIdentity() || identityConfirmed

    /**
     * Forget the pair so the next phone may be recorded instead (ADR-006). The
     * data gate closes immediately: the peer has to prove identity again.
     *
     * This is a return to the start, not a retry: the record goes, every wait of
     * the current link is cancelled and the state is [PairingState.Idle], which
     * puts the screen back at the «Подключиться» step. Nothing is sent and
     * nothing restarts by itself — the next attempt begins only when the rider
     * taps Connect. The graph closes the link on this call, so a late `Live` or a
     * late bond broadcast cannot resurrect the attempt either.
     */
    @Synchronized
    fun forgetPair() {
        store.clear()
        peer = null
        peerBonded = false
        resetIdentity()
        _state.value = PairingState.Idle
    }

    /**
     * Does the linked address [address] belong to the pair record through the
     * recorded addresses or through the system-bond identity resolved for it?
     */
    private fun peerMatchesRecord(record: PairingRecord, address: String): Boolean {
        if (record.matchesAddress(address)) return true
        val resolved = resolveIdentityAddress(address) ?: return false
        return record.matchesAddress(resolved)
    }

    /**
     * Compute the answer for [address] from the last announcement and the record.
     *
     * A record is created only here and only from a bonded peer: the same rule the
     * hello-based check had, moved to the fact that actually arrives (ADR-006).
     */
    private fun evaluate(address: String, nowMillis: Long): IdentityValue {
        val current = peer
        val announcement = lastAnnouncement
        if (current == null || announcement == null) {
            return identityValue()
        }
        val record = store.load()
        val resolved = resolveIdentityAddress(address)
        val effectiveAddress = when {
            record == null -> address
            record.matchesAddress(address) -> address
            resolved != null && record.matchesAddress(resolved) -> resolved
            else -> address
        }
        val status = statusForAnnouncement(
            announcement = announcement,
            record = record,
            address = effectiveAddress,
            bonded = peerBonded,
        )
        if (status == IdentityStatus.OK && record == null && peerBonded) {
            store.save(
                PairingRecord(
                    deviceIdPrimary = localDeviceId.copyOf(),
                    deviceIdCompanion = announcement.deviceId.copyOf(),
                    peerAddress = address,
                    pairedAtMillis = nowMillis,
                    peerIdentityAddress = resolved?.takeIf { !it.equals(address, ignoreCase = true) },
                ),
            )
        }
        identityStatus = status
        when (status) {
            IdentityStatus.OK -> {
                identityConfirmed = true
                identityCompletedAtMillis = nowMillis
                identityStartedAtMillis = null
                identityExpired = false
                events.record(LinkEvent(LinkEventKind.IDENTITY, ok = true), nowMillis)
                _state.value = PairingState.Connected(current)
            }

            IdentityStatus.PEER_IDENTITY_MISMATCH -> {
                identityConfirmed = false
                identityCompletedAtMillis = null
                events.record(
                    LinkEvent(LinkEventKind.IDENTITY, ok = false, code = status),
                    nowMillis,
                )
                _state.value = PairingState.IdentityMismatch(current)
            }

            IdentityStatus.VERSION_MISMATCH -> {
                identityConfirmed = false
                identityCompletedAtMillis = null
                events.record(
                    LinkEvent(LinkEventKind.IDENTITY, ok = false, code = status),
                    nowMillis,
                )
                _state.value = PairingState.VersionMismatch(current)
            }

            // PENDING: no bond yet, or no announcement. The window keeps running.
            else -> Unit
        }
        return identityValue()
    }

    private fun armIdentity(nowMillis: Long) {
        if (identityStartedAtMillis == null) identityStartedAtMillis = nowMillis
    }

    private fun resetIdentity() {
        identityConfirmed = false
        linkLive = false
        subscribed = false
        subscriptionFailure = null
        lastAnnouncement = null
        identityStatus = IdentityStatus.PENDING
        identityStartedAtMillis = null
        identityCompletedAtMillis = null
        identityExpired = false
        helloSentForLink = false
        peerNegotiated = null
        hellos.reset()
        identityReads = 0
    }

    /** The session `hello`: one per link, sent only after the identity is confirmed. */
    private fun helloIfDue(nowMillis: Long): List<Frame> {
        if (!identityConfirmed || !linkLive || helloSentForLink) return emptyList()
        if (!hellos.allow(nowMillis)) return emptyList()
        helloSentForLink = true
        helloSendCount++
        return listOf(helloFrame())
    }

    private fun onPeerHello(frame: Frame, payload: HelloPayload): List<Frame> {
        if (payload.role != Role.COMPANION) return emptyList()
        if (peer == null) return emptyList()
        // The schema range decides before identity does: a build that cannot be
        // understood must not become a pair (ADR-005).
        val negotiated = negotiate(payload)
        if (negotiated == null) {
            peerNegotiated = null
            if (!identityConfirmed) {
                identityStatus = IdentityStatus.VERSION_MISMATCH
                peer?.let { _state.value = PairingState.VersionMismatch(it) }
            }
            return listOf(ack(frame, AckStatus.VERSION_MISMATCH))
        }
        peerNegotiated = negotiated
        // A `hello` is answered every time it is valid, including a repeat after
        // the peer's «Повторить» on an already open link: silence here would look
        // like a dead peer even though the write path works (R43).
        return listOf(ack(frame, ackStatus()))
    }

    /** The `ack` status that matches the verdict this side serves. */
    private fun ackStatus(): Int = when (identityStatus) {
        IdentityStatus.OK -> AckStatus.OK
        IdentityStatus.PEER_IDENTITY_MISMATCH -> AckStatus.PEER_IDENTITY_MISMATCH
        IdentityStatus.VERSION_MISMATCH -> AckStatus.VERSION_MISMATCH
        else -> AckStatus.NOT_READY
    }

    /** The effective version with the companion's range, or `null` if incompatible (ADR-005). */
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

        /** `t0`/`t1` are 32-bit wire milliseconds. */
        const val WIRE_TIME_MASK: Long = 0xFFFF_FFFFL
    }
}

/**
 * Which frames carry ride data and are therefore gated by identity.
 *
 * The list is the one ADR-006 gives: `telemetry`, `position`, `notification`,
 * `icon`, `media_metadata`. The icon is gated because it is part of a
 * notification: it reveals which app spoke and what is happening on the phone.
 * Everything else is control and must pass, or the gate could never be opened.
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
