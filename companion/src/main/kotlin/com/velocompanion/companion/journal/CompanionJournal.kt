package com.velocompanion.companion.journal

import com.velocompanion.companion.platform.MonotonicClock

/**
 * Journal lifecycle of `companion` (`docs/journal-format-v1.md`): adopt the id
 * from `ride_session` and never derive one (E01-REQ-109), write `first_frame`
 * at most once per session per process, close on `ride_control(end)` or on a
 * different id, and journal `time_sync`, link state and drop counters.
 *
 * With no adopted id (v2.0 primary or telemetry before `ride_session`) ride
 * lines are not written at all.
 */
class CompanionJournal(
    private val journal: SessionJournal,
    private val clock: MonotonicClock,
) {

    /** Ids ever adopted in this process: a repeated `ride_session` is a no-op. */
    private val seenSessionIds: MutableSet<ULong> = mutableSetOf()
    private val firstFrameSessions: MutableSet<ULong> = mutableSetOf()
    private val firstDrawSessions: MutableSet<ULong> = mutableSetOf()
    private val sessionDropCounts: MutableMap<String, Int> = mutableMapOf()
    private val outsideDropCounts: MutableMap<String, Int> = mutableMapOf()

    private var currentSessionId: ULong? = null
    private var sessionOpenedMono: Long? = null
    private var lastOffsetMillis: Long? = null
    private var lastRttMillis: Long? = null

    /** The open journal session, or `null` when no id is adopted. */
    val sessionId: ULong?
        @Synchronized get() = currentSessionId

    /**
     * `ride_session` arrived. The same id (or an id already adopted in this
     * process) is a no-op; a different new id closes the open session with
     * `ride_end` and opens the new one.
     */
    @Synchronized
    fun onRideSession(id: ULong, monoMillis: Long = clock.nowMillis()) {
        if (id in seenSessionIds) return
        seenSessionIds += id
        currentSessionId?.let { old ->
            journal.record(
                session = old,
                event = JournalEvent.RIDE_END,
                metrics = sinceStart(monoMillis),
                monoMillis = monoMillis,
            )
        }
        currentSessionId = id
        sessionOpenedMono = monoMillis
        sessionDropCounts.clear()
        // If a time_sync exchange already completed on this link before the id
        // arrived, carry that valid offset under the new session so OKR-4 is
        // measurable even when the ride is shorter than the 30 s cadence.
        val offset = lastOffsetMillis
        val rtt = lastRttMillis
        if (offset != null && rtt != null) {
            journal.record(
                session = id,
                event = JournalEvent.TIME_SYNC,
                metrics = listOf(
                    JournalMetric("offset", offset.toString()),
                    JournalMetric("rtt", rtt.toString()),
                ),
                monoMillis = monoMillis,
            )
        }
    }

    /** First `telemetry` applied for the open session: one `first_frame` per process. */
    @Synchronized
    fun onTelemetry(monoMillis: Long = clock.nowMillis()) {
        val id = currentSessionId ?: return
        if (!firstFrameSessions.add(id)) return
        val metrics = buildList {
            addAll(sinceStart(monoMillis))
            lastRttMillis?.let { add(JournalMetric("rtt", it.toString())) }
        }
        journal.record(
            session = id,
            event = JournalEvent.FIRST_FRAME,
            metrics = metrics,
            monoMillis = monoMillis,
        )
    }

    /**
     * A frame's new values were drawn on the ride screen at [drawAtMillis]
     * (companion monotonic clock); [sampledAtMillis] is the primary's
     * `sampledAt`. The primary sample is converted to the companion clock with
     * the latest completed `time_sync` offset (offset `0` before the first
     * exchange) and one `draw` line is written per applied frame. The first
     * draw of a session also writes `first_draw` immediately before it.
     */
    @Synchronized
    fun onDraw(sampledAtMillis: Long, drawAtMillis: Long) {
        val id = currentSessionId ?: return
        val offset = lastOffsetMillis ?: 0L
        val sampleAt = (sampledAtMillis - offset).coerceAtLeast(0L)
        val latency = (drawAtMillis - sampleAt).coerceAtLeast(0L)
        if (firstDrawSessions.add(id)) {
            journal.record(
                session = id,
                event = JournalEvent.FIRST_DRAW,
                metrics = buildList {
                    addAll(sinceStart(drawAtMillis))
                    add(JournalMetric("latencyMs", latency.toString()))
                },
                monoMillis = drawAtMillis,
            )
        }
        journal.record(
            session = id,
            event = JournalEvent.DRAW,
            metrics = listOf(
                JournalMetric("sampleAt", sampleAt.toString()),
                JournalMetric("drawAt", drawAtMillis.toString()),
                JournalMetric("latencyMs", latency.toString()),
            ),
            monoMillis = drawAtMillis,
        )
    }

    /**
     * One accepted `position` frame was drawn on the map at [drawAtMillis]
     * (companion monotonic clock); [sampledAtMillis] is the primary's
     * `sampledAt`. The primary sample is converted to the companion clock with
     * the latest completed `time_sync` offset (offset `0` before the first
     * exchange), exactly like `draw`. One additive `position_draw` line is
     * written per drawn frame; only the timestamps enter the line, never a
     * coordinate or a metric derived from position (E03-REQ-72..76).
     */
    @Synchronized
    fun onPositionDraw(sampledAtMillis: Long, drawAtMillis: Long) {
        val id = currentSessionId ?: return
        val offset = lastOffsetMillis ?: 0L
        val sampleAt = (sampledAtMillis - offset).coerceAtLeast(0L)
        val latency = (drawAtMillis - sampleAt).coerceAtLeast(0L)
        journal.record(
            session = id,
            event = JournalEvent.POSITION_DRAW,
            metrics = listOf(
                JournalMetric("sampleAt", sampleAt.toString()),
                JournalMetric("drawAt", drawAtMillis.toString()),
                JournalMetric("latencyMs", latency.toString()),
            ),
            monoMillis = drawAtMillis,
        )
    }

    /** One speed-stage change; [resident] is the kind id drawn at the change. */
    @Synchronized
    fun onStage(
        from: String,
        to: String,
        resident: String,
        monoMillis: Long = clock.nowMillis(),
    ) {
        val id = currentSessionId ?: return
        journal.record(
            session = id,
            event = JournalEvent.STAGE,
            metrics = listOf(
                JournalMetric("from", from),
                JournalMetric("to", to),
                JournalMetric("resident", resident),
            ),
            monoMillis = monoMillis,
        )
    }

    /** One rider setting change; `value` is a fixed token or an integer. */
    @Synchronized
    fun onSettings(
        key: String,
        value: String,
        monoMillis: Long = clock.nowMillis(),
    ) {
        val id = currentSessionId ?: return
        journal.record(
            session = id,
            event = JournalEvent.SETTINGS,
            metrics = listOf(
                JournalMetric("key", key),
                JournalMetric("value", value),
            ),
            monoMillis = monoMillis,
        )
    }

    /** One resting card-overlap measurement, in dp from the content top. */
    @Synchronized
    fun onOverlap(
        cardBottomDp: Int,
        navTopDp: Int,
        bandHeightDp: Int,
        monoMillis: Long = clock.nowMillis(),
    ) {
        val id = currentSessionId ?: return
        val overlap = (cardBottomDp - navTopDp).coerceAtLeast(0)
        journal.record(
            session = id,
            event = JournalEvent.OVERLAP,
            metrics = listOf(
                JournalMetric("cardBottom", cardBottomDp.coerceAtLeast(0).toString()),
                JournalMetric("navTop", navTopDp.coerceAtLeast(0).toString()),
                JournalMetric("ratio", ratioToken(overlap, bandHeightDp)),
            ),
            monoMillis = monoMillis,
        )
    }

    /** `ratio` as a four-decimal fixed token, floored to basis points. */
    internal fun ratioToken(overlapDp: Int, bandHeightDp: Int): String {
        if (bandHeightDp <= 0) return "0.0000"
        val basisPoints = (overlapDp.coerceAtLeast(0).toLong() * 10_000L / bandHeightDp.toLong())
            .coerceIn(0L, 10_000L)
        return "${basisPoints / 10_000L}.${(basisPoints % 10_000L).toString().padStart(4, '0')}"
    }

    /** `ride_control(end)` arrived: close the open journal session with the same id. */
    @Synchronized
    fun onRideControlEnd(monoMillis: Long = clock.nowMillis()) {
        val id = currentSessionId ?: return
        journal.record(
            session = id,
            event = JournalEvent.RIDE_END,
            metrics = sinceStart(monoMillis),
            monoMillis = monoMillis,
        )
        currentSessionId = null
        sessionOpenedMono = null
    }

    /** One completed `time_sync` exchange; ride-scoped when a session is open. */
    @Synchronized
    fun onTimeSync(
        offsetMillis: Long,
        rttMillis: Long,
        monoMillis: Long = clock.nowMillis(),
    ) {
        lastOffsetMillis = offsetMillis
        lastRttMillis = rttMillis
        journal.record(
            session = currentSessionId,
            event = JournalEvent.TIME_SYNC,
            metrics = listOf(
                JournalMetric("offset", offsetMillis.toString()),
                JournalMetric("rtt", rttMillis.toString()),
            ),
            monoMillis = monoMillis,
        )
    }

    /**
     * One network state/preferred-transport change (E06-REQ-26..28, OKR-3).
     *
     * Device-level fact: inside an open ride the line carries that session id,
     * outside it `session=none`, like the link lines. Only the fixed state and
     * transport tokens are accepted (the pair is validated); the line carries
     * exactly those two metrics and no SSID, address or free text. The probe
     * calls this once per state/transport change, never on a timer.
     */
    @Synchronized
    fun onNetwork(
        state: String,
        transport: String,
        monoMillis: Long = clock.nowMillis(),
    ) {
        if (!NetworkJournalTokens.validPair(state, transport) || monoMillis < 0L) return
        journal.record(
            session = currentSessionId,
            event = JournalEvent.NETWORK,
            metrics = listOf(
                JournalMetric("state", state),
                JournalMetric("transport", transport),
            ),
            monoMillis = monoMillis,
        )
    }

    /** A link-state transition; ride-scoped when a journal session is open. */
    @Synchronized
    fun onLinkState(state: String, reason: String? = null, monoMillis: Long = clock.nowMillis()) {
        val metrics = buildList {
            add(JournalMetric("state", state))
            if (reason != null) add(JournalMetric("reason", reason))
        }
        journal.record(
            session = currentSessionId,
            event = JournalEvent.LINK_STATE,
            metrics = metrics,
            monoMillis = monoMillis,
        )
    }

    /** A dropped frame/fragment; `count` is cumulative for the scope. */
    @Synchronized
    fun onDrop(kind: DropKind, monoMillis: Long = clock.nowMillis()) {
        val event = kind.event
        val counts = if (currentSessionId != null) sessionDropCounts else outsideDropCounts
        val count = (counts[event.wire] ?: 0) + 1
        counts[event.wire] = count
        journal.record(
            session = currentSessionId,
            event = event,
            metrics = listOf(JournalMetric("count", count.toString())),
            monoMillis = monoMillis,
        )
    }

    /**
     * A card of the center stage reached full opacity (E04-REQ-122, 127).
     *
     * Ride-scoped only: no adopted session id, no line. [kind] is the fixed
     * wire-event token `posted` (ordinary notification card), `call` or
     * `missed_call`; [shownAtMillis] is the companion monotonic moment (also
     * the line's `mono`). No sender, text or other content is passed here.
     */
    @Synchronized
    fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long = clock.nowMillis()) {
        val id = currentSessionId ?: return
        if (kind !in NotificationJournalTokens.KINDS) return
        if (notifId !in 0..0xFFFF || shownAtMillis < 0L) return
        journal.record(
            session = id,
            event = JournalEvent.NOTIFICATION_SHOWN,
            metrics = listOf(
                JournalMetric("kind", kind),
                JournalMetric("notifId", notifId.toString()),
                JournalMetric("shownAt", shownAtMillis.toString()),
            ),
            monoMillis = shownAtMillis,
        )
    }

    /**
     * A card that had reached full opacity hid (E04-REQ-123, 127).
     *
     * Ride-scoped only. [reason] is one of the fixed tokens `timer`, `swipe`,
     * `removed` or `preempted`; [shownAtMillis] is the last shown moment of
     * that visibility episode and [hiddenAtMillis] is the hide moment (also
     * the line's `mono`). No notification content can enter this line.
     */
    @Synchronized
    fun onNotificationHidden(
        notifId: Int,
        shownAtMillis: Long,
        hiddenAtMillis: Long = clock.nowMillis(),
        reason: String,
    ) {
        val id = currentSessionId ?: return
        if (notifId !in 0..0xFFFF) return
        if (reason !in NotificationJournalTokens.HIDDEN_REASONS) return
        if (shownAtMillis < 0L || hiddenAtMillis < shownAtMillis) return
        journal.record(
            session = id,
            event = JournalEvent.NOTIFICATION_HIDDEN,
            metrics = listOf(
                JournalMetric("notifId", notifId.toString()),
                JournalMetric("shownAt", shownAtMillis.toString()),
                JournalMetric("hiddenAt", hiddenAtMillis.toString()),
                JournalMetric("reason", reason),
            ),
            monoMillis = hiddenAtMillis,
        )
    }

    /**
     * The rider sent a transport command and the outbound queue accepted it
     * (E05-REQ-73, 82).
     *
     * Ride-scoped only: no adopted session id, no line; after `ride_end` the
     * session is closed and nothing is written. [cmdId] is the protocol
     * `commandId` byte of the `media_command` (0..255); [tappedAtMillis] is the
     * companion monotonic moment of the accepted send (the line's `mono`). No
     * title, artist, player name or free text is accepted here.
     */
    @Synchronized
    fun onMediaTap(cmdId: Int, tappedAtMillis: Long = clock.nowMillis()) {
        val id = currentSessionId ?: return
        if (!MediaJournalTokens.validCmdId(cmdId) || tappedAtMillis < 0L) return
        journal.record(
            session = id,
            event = JournalEvent.TAP,
            metrics = listOf(JournalMetric("cmdId", cmdId.toString())),
            monoMillis = tappedAtMillis,
        )
    }

    private fun sinceStart(monoMillis: Long): List<JournalMetric> {
        val start = sessionOpenedMono ?: return emptyList()
        return listOf(JournalMetric("sinceStart", (monoMillis - start).coerceAtLeast(0L).toString()))
    }
}
