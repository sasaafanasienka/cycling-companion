package com.velocompanion.companion.journal

/** The chosen `time_sync` offset for one session (smallest RTT). */
data class OffsetChoice(val offsetMillis: Long, val rttMillis: Long)

/** One session's events ordered on the primary clock. */
data class MergedSession(val session: String, val events: List<MergedJournalEvent>)

/** One merged event; `primaryMono` is `null` when no offset is known. */
data class MergedJournalEvent(
    val session: String,
    val device: String,
    val event: String,
    val monoMillis: Long,
    val primaryMonoMillis: Long?,
    val wall: String,
    val metrics: Map<String, String>,
)

/** The two files merged by `session`; `session=none` lines stay in [linkLines]. */
data class MergedJournal(
    val sessions: Map<String, MergedSession>,
    val linkLines: List<ParsedJournalLine>,
    val malformedLineCount: Int,
    val offsets: Map<String, OffsetChoice>,
)

data class Okr1Result(
    val rides: Int,
    val ridesWithoutManualReconnect: Int,
    val sharePercent: Double,
    val passable: Boolean,
    val requiredRides: Int,
    val passablePercent: Double,
)

data class Okr4Result(
    val gapsMillis: List<Long>,
    val p95Millis: Long?,
    val sessionsMeasured: Int,
    val missingFirstFrameSessions: List<String>,
    val missingOffsetSessions: List<String>,
    val passable: Boolean,
    val requiredSamples: Int,
    val goodLimitMillis: Long,
    val passableLimitMillis: Long,
)

/** OKR-6: nearest-rank p95 of the notification appearance-to-show gap. */
data class Okr6Result(
    val gapsMillis: List<Long>,
    val p95Millis: Long?,
    val samples: Int,
    val missingPosted: List<String>,
    val missingShown: List<String>,
    val missingOffsetSessions: List<String>,
    val passable: Boolean,
    val passableLimitMillis: Long,
    val goodLimitMillis: Long,
    val excellentLimitMillis: Long,
)

/** OKR-7: share of rides with at least one command from the bars. */
data class Okr7Result(
    val rides: Int,
    val ridesWithBarCommand: Int,
    val sharePercent: Double,
    val passable: Boolean,
    val good: Boolean,
    val excellent: Boolean,
    val passablePercent: Double,
    val goodPercent: Double,
    val excellentPercent: Double,
)

data class JournalMeasurement(
    val merged: MergedJournal,
    val okr1: Okr1Result,
    val okr4: Okr4Result,
    val okr2: Okr2Result = Okr2Result(0, null, false, JournalMeasure.OKR2_LIMIT_MILLIS),
    val firstDraw: FirstDrawBudgetResult = FirstDrawBudgetResult(0, emptyList(), false, JournalMeasure.FIRST_DRAW_LIMIT_MILLIS),
    val okr6: Okr6Result = Okr6Result(
        emptyList(),
        null,
        0,
        emptyList(),
        emptyList(),
        emptyList(),
        false,
        JournalMeasure.OKR6_LIMIT_MILLIS,
        JournalMeasure.OKR6_GOOD_MILLIS,
        JournalMeasure.OKR6_EXCELLENT_MILLIS,
    ),
    val okr7: Okr7Result = Okr7Result(
        0,
        0,
        0.0,
        false,
        false,
        false,
        JournalMeasure.OKR7_PASSABLE_PERCENT,
        JournalMeasure.OKR7_GOOD_PERCENT,
        JournalMeasure.OKR7_EXCELLENT_PERCENT,
    ),
)

/** OKR-2: p95 of companion `draw.latencyMs` values (sample to draw). */
data class Okr2Result(
    val samples: Int,
    val p95Millis: Long?,
    val passable: Boolean,
    val passableLimitMillis: Long,
)

/** `first_draw.sinceStart` budget: every first drawn value within 8 s. */
data class FirstDrawBudgetResult(
    val samples: Int,
    val sinceStartMillis: List<Long>,
    val passable: Boolean,
    val passableLimitMillis: Long,
)

/**
 * Pure merge and OKR arithmetic of `docs/journal-format-v1.md`.
 *
 * Merge groups lines by the 16-hex `session` (skipping `session=none`), orders
 * events after converting companion `mono` to the primary clock with the
 * lowest-RTT `time_sync` offset of that session, and computes the OKR-1 share
 * and the OKR-4 nearest-rank p95. No file access, no clocks, no protocol.
 */
object JournalMeasure {

    const val REQUIRED_RIDES: Int = 20
    const val PASSABLE_PERCENT: Double = 80.0
    const val REQUIRED_SAMPLES: Int = 20
    const val GOOD_LIMIT_MILLIS: Long = 4_000L
    const val PASSABLE_LIMIT_MILLIS: Long = 8_000L
    const val OKR2_LIMIT_MILLIS: Long = 2_000L
    const val FIRST_DRAW_LIMIT_MILLIS: Long = 8_000L
    const val OKR6_LIMIT_MILLIS: Long = 3_000L
    const val OKR6_GOOD_MILLIS: Long = 2_000L
    const val OKR6_EXCELLENT_MILLIS: Long = 1_000L
    const val OKR7_PASSABLE_PERCENT: Double = 30.0
    const val OKR7_GOOD_PERCENT: Double = 50.0
    const val OKR7_EXCELLENT_PERCENT: Double = 70.0

    fun measure(primaryText: String, companionText: String): JournalMeasurement {
        val merged = merge(primaryText, companionText)
        return JournalMeasurement(
            merged = merged,
            okr1 = okr1(merged),
            okr4 = okr4(merged),
            okr2 = okr2(merged),
            firstDraw = firstDrawBudget(merged),
            okr6 = okr6(merged),
            okr7 = okr7(merged),
        )
    }

    /** Merge two exported journal texts by `session`. */
    fun merge(primaryText: String, companionText: String): MergedJournal {
        val primaryLines = parseText(primaryText)
        val companionLines = parseText(companionText)
        val malformed = primaryLines.malformed + companionLines.malformed
        val all = primaryLines.lines + companionLines.lines
        val linkLines = all.filter { it.session == null }

        val offsets = optimalOffsets(companionLines.lines)
        val grouped = linkedMapOf<String, MutableList<Pair<ParsedJournalLine, Int>>>()
        all.filter { it.session != null }.forEachIndexed { index, line ->
            grouped.getOrPut(checkNotNull(line.session)) { mutableListOf() } += line to index
        }
        val sessions = linkedMapOf<String, MergedSession>()
        grouped.forEach { (session, entries) ->
            val offset = offsets[session]?.offsetMillis
            val events = entries.map { (line, index) ->
                val primaryMono = when (line.device) {
                    JournalDevice.PRIMARY.wire -> line.mono
                    else -> offset?.let { line.mono + it }
                }
                MergedJournalEvent(
                    session = session,
                    device = line.device,
                    event = line.event,
                    monoMillis = line.mono,
                    primaryMonoMillis = primaryMono,
                    wall = line.wall,
                    metrics = line.metrics.associate { it.key to it.value },
                ) to index
            }.sortedWith(
                compareBy<Pair<MergedJournalEvent, Int>> { it.first.primaryMonoMillis ?: Long.MAX_VALUE }
                    .thenBy { it.second },
            ).map { it.first }
            sessions[session] = MergedSession(session, events)
        }
        return MergedJournal(
            sessions = sessions,
            linkLines = linkLines,
            malformedLineCount = malformed,
            offsets = offsets,
        )
    }

    /** OKR-1: share of rides (primary `session_start`) without a `reconnect`. */
    fun okr1(merged: MergedJournal): Okr1Result {
        val rideSessions = rideSessions(merged)
        var withoutReconnect = 0
        rideSessions.forEach { session ->
            val hasReconnect = merged.sessions[session]?.events?.any {
                it.device == JournalDevice.PRIMARY.wire && it.event == JournalEvent.RECONNECT.wire
            } == true
            if (!hasReconnect) withoutReconnect++
        }
        val share = if (rideSessions.isEmpty()) 0.0 else {
            withoutReconnect.toDouble() / rideSessions.size.toDouble() * 100.0
        }
        return Okr1Result(
            rides = rideSessions.size,
            ridesWithoutManualReconnect = withoutReconnect,
            sharePercent = share,
            passable = rideSessions.size >= REQUIRED_RIDES && share >= PASSABLE_PERCENT,
            requiredRides = REQUIRED_RIDES,
            passablePercent = PASSABLE_PERCENT,
        )
    }

    /**
     * OKR-4: `gap = (first_frame.mono + offset) - session_start.mono` using the
     * earliest `first_frame` per session and the session's lowest-RTT offset.
     */
    fun okr4(merged: MergedJournal): Okr4Result {
        val gaps = mutableListOf<Long>()
        val missingFirstFrame = mutableListOf<String>()
        val missingOffset = mutableListOf<String>()
        rideSessions(merged).forEach { session ->
            val events = merged.sessions[session]?.events.orEmpty()
            val start = events.firstOrNull {
                it.device == JournalDevice.PRIMARY.wire && it.event == JournalEvent.SESSION_START.wire
            } ?: return@forEach
            val firstFrame = events.filter {
                it.device == JournalDevice.COMPANION.wire && it.event == JournalEvent.FIRST_FRAME.wire
            }.minByOrNull { it.monoMillis }
            if (firstFrame == null) {
                missingFirstFrame += session
                return@forEach
            }
            val offset = merged.offsets[session]?.offsetMillis
            if (offset == null) {
                missingOffset += session
                return@forEach
            }
            gaps += (firstFrame.monoMillis + offset) - start.monoMillis
        }
        val sorted = gaps.sorted()
        val p95 = if (sorted.isEmpty()) {
            null
        } else {
            val rank = (95 * sorted.size + 99) / 100 // nearest-rank ceil(0.95 * n), 1-based
            sorted[rank - 1]
        }
        return Okr4Result(
            gapsMillis = sorted,
            p95Millis = p95,
            sessionsMeasured = sorted.size,
            missingFirstFrameSessions = missingFirstFrame.sorted(),
            missingOffsetSessions = missingOffset.sorted(),
            passable = sorted.size >= REQUIRED_SAMPLES && p95 != null && p95 <= GOOD_LIMIT_MILLIS,
            requiredSamples = REQUIRED_SAMPLES,
            goodLimitMillis = GOOD_LIMIT_MILLIS,
            passableLimitMillis = PASSABLE_LIMIT_MILLIS,
        )
    }

    /**
     * OKR-2: nearest-rank p95 of `draw.latencyMs` on the companion clock.
     * Presented as 20 minutes of injected frames, not a stand sample.
     */
    fun okr2(merged: MergedJournal): Okr2Result {
        val latencies = mutableListOf<Long>()
        merged.sessions.values.forEach { session ->
            session.events.forEach { event ->
                if (event.device != JournalDevice.COMPANION.wire) return@forEach
                if (event.event != JournalEvent.DRAW.wire) return@forEach
                event.metrics["latencyMs"]?.toLongOrNull()?.let { latencies += it }
            }
        }
        val sorted = latencies.sorted()
        val p95 = nearestRankP95(sorted)
        return Okr2Result(
            samples = sorted.size,
            p95Millis = p95,
            passable = sorted.isNotEmpty() && p95 != null && p95 <= OKR2_LIMIT_MILLIS,
            passableLimitMillis = OKR2_LIMIT_MILLIS,
        )
    }

    /** Every companion `first_draw.sinceStart` must stay within the 8 s budget. */
    fun firstDrawBudget(merged: MergedJournal): FirstDrawBudgetResult {
        val sinceStarts = mutableListOf<Long>()
        merged.sessions.values.forEach { session ->
            session.events.forEach { event ->
                if (event.device != JournalDevice.COMPANION.wire) return@forEach
                if (event.event != JournalEvent.FIRST_DRAW.wire) return@forEach
                event.metrics["sinceStart"]?.toLongOrNull()?.let { sinceStarts += it }
            }
        }
        return FirstDrawBudgetResult(
            samples = sinceStarts.size,
            sinceStartMillis = sinceStarts,
            passable = sinceStarts.isNotEmpty() && sinceStarts.all { it <= FIRST_DRAW_LIMIT_MILLIS },
            passableLimitMillis = FIRST_DRAW_LIMIT_MILLIS,
        )
    }

    private data class Okr6Key(val session: String, val kind: String, val notifId: Int)

    /**
     * OKR-6: p95 of `(shownAt + offset) - postedAt` merged by session, notifId
     * and kind (E04-REQ-124, 132).
     *
     * For each `(session, kind, notifId)` the earliest primary `postedAt` and
     * the earliest companion `shownAt` are used, so repeated call updates or a
     * re-show after preemption do not multiply samples. The companion time is
     * converted with the session's lowest-RTT `time_sync` offset. Missing
     * posted/shown/offset entries are reported, never invented. The JVM
     * fixture proves the arithmetic; the real G6 sample needs two phones.
     */
    fun okr6(merged: MergedJournal): Okr6Result {
        val posted = mutableMapOf<Okr6Key, Long>()
        val shown = mutableMapOf<Okr6Key, Long>()
        merged.sessions.values.forEach { session ->
            session.events.forEach eventLoop@{ event ->
                when {
                    event.device == JournalDevice.PRIMARY.wire &&
                        event.event == JournalEvent.NOTIFICATION_POSTED.wire -> {
                        val kind = event.metrics["kind"] ?: return@eventLoop
                        val notifId = event.metrics["notifId"]?.toIntOrNull() ?: return@eventLoop
                        val at = event.metrics["postedAt"]?.toLongOrNull() ?: return@eventLoop
                        val key = Okr6Key(session.session, kind, notifId)
                        val current = posted[key]
                        if (current == null || at < current) posted[key] = at
                    }

                    event.device == JournalDevice.COMPANION.wire &&
                        event.event == JournalEvent.NOTIFICATION_SHOWN.wire -> {
                        val kind = event.metrics["kind"] ?: return@eventLoop
                        val notifId = event.metrics["notifId"]?.toIntOrNull() ?: return@eventLoop
                        val at = event.metrics["shownAt"]?.toLongOrNull() ?: return@eventLoop
                        val key = Okr6Key(session.session, kind, notifId)
                        val current = shown[key]
                        if (current == null || at < current) shown[key] = at
                    }
                }
            }
        }
        val keys = (posted.keys + shown.keys)
            .sortedWith(compareBy({ it.session }, { it.kind }, { it.notifId }))
        val gaps = mutableListOf<Long>()
        val missingPosted = mutableListOf<String>()
        val missingShown = mutableListOf<String>()
        val missingOffset = sortedSetOf<String>()
        keys.forEach { key ->
            val label = "${key.session}:${key.kind}:${key.notifId}"
            val postedAt = posted[key]
            val shownAt = shown[key]
            if (postedAt == null) {
                missingPosted += label
                return@forEach
            }
            if (shownAt == null) {
                missingShown += label
                return@forEach
            }
            val offset = merged.offsets[key.session]?.offsetMillis
            if (offset == null) {
                missingOffset += key.session
                return@forEach
            }
            gaps += (shownAt + offset) - postedAt
        }
        val sorted = gaps.sorted()
        val p95 = nearestRankP95(sorted)
        return Okr6Result(
            gapsMillis = sorted,
            p95Millis = p95,
            samples = sorted.size,
            missingPosted = missingPosted,
            missingShown = missingShown,
            missingOffsetSessions = missingOffset.toList(),
            passable = sorted.isNotEmpty() && p95 != null && p95 <= OKR6_LIMIT_MILLIS,
            passableLimitMillis = OKR6_LIMIT_MILLIS,
            goodLimitMillis = OKR6_GOOD_MILLIS,
            excellentLimitMillis = OKR6_EXCELLENT_MILLIS,
        )
    }

    /**
     * OKR-7: share of rides (a session with a primary `session_start`) that
     * have at least one companion `tap` line (E04-REQ-125..126).
     *
     * The bar-command writer is E05; until it exists there are no `tap` lines
     * and this is 0/not measured. The pilot itself (5–8 riders, 4 weeks) is a
     * stand procedure, not something a fixture can prove.
     */
    fun okr7(merged: MergedJournal): Okr7Result {
        val rides = rideSessions(merged)
        var withBarCommand = 0
        rides.forEach { session ->
            val hasTap = merged.sessions[session]?.events?.any {
                it.device == JournalDevice.COMPANION.wire && it.event == JournalEvent.TAP.wire
            } == true
            if (hasTap) withBarCommand++
        }
        val share = if (rides.isEmpty()) 0.0 else {
            withBarCommand.toDouble() / rides.size.toDouble() * 100.0
        }
        return Okr7Result(
            rides = rides.size,
            ridesWithBarCommand = withBarCommand,
            sharePercent = share,
            passable = rides.isNotEmpty() && share >= OKR7_PASSABLE_PERCENT,
            good = rides.isNotEmpty() && share >= OKR7_GOOD_PERCENT,
            excellent = rides.isNotEmpty() && share >= OKR7_EXCELLENT_PERCENT,
            passablePercent = OKR7_PASSABLE_PERCENT,
            goodPercent = OKR7_GOOD_PERCENT,
            excellentPercent = OKR7_EXCELLENT_PERCENT,
        )
    }

    private fun nearestRankP95(sorted: List<Long>): Long? {
        if (sorted.isEmpty()) return null
        val rank = (95 * sorted.size + 99) / 100 // nearest-rank ceil(0.95 * n), 1-based
        return sorted[rank - 1]
    }

    private fun rideSessions(merged: MergedJournal): List<String> =
        merged.sessions.values
            .filter { session ->
                session.events.any {
                    it.device == JournalDevice.PRIMARY.wire &&
                        it.event == JournalEvent.SESSION_START.wire
                }
            }
            .map { it.session }

    private fun optimalOffsets(companionLines: List<ParsedJournalLine>): Map<String, OffsetChoice> {
        val result = linkedMapOf<String, OffsetChoice>()
        companionLines.forEach { line ->
            val session = line.session ?: return@forEach
            if (line.device != JournalDevice.COMPANION.wire) return@forEach
            if (line.event != JournalEvent.TIME_SYNC.wire) return@forEach
            val offset = line.metric("offset")?.toLongOrNull() ?: return@forEach
            val rtt = line.metric("rtt")?.toLongOrNull() ?: return@forEach
            val current = result[session]
            if (current == null || rtt < current.rttMillis) {
                result[session] = OffsetChoice(offset, rtt)
            }
        }
        return result
    }

    private data class ParsedText(val lines: List<ParsedJournalLine>, val malformed: Int)

    private fun parseText(text: String): ParsedText {
        val lines = mutableListOf<ParsedJournalLine>()
        var malformed = 0
        text.lineSequence().forEach { raw ->
            val line = raw.trimEnd('\r')
            if (line.isBlank()) return@forEach
            val parsed = JournalFormat.parse(line)
            if (parsed == null) malformed++ else lines += parsed
        }
        return ParsedText(lines, malformed)
    }
}
