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

    private fun sinceStart(monoMillis: Long): List<JournalMetric> {
        val start = sessionOpenedMono ?: return emptyList()
        return listOf(JournalMetric("sinceStart", (monoMillis - start).coerceAtLeast(0L).toString()))
    }
}
