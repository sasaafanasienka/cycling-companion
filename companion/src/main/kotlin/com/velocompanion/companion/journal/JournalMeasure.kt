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

data class JournalMeasurement(
    val merged: MergedJournal,
    val okr1: Okr1Result,
    val okr4: Okr4Result,
    val okr2: Okr2Result = Okr2Result(0, null, false, JournalMeasure.OKR2_LIMIT_MILLIS),
    val firstDraw: FirstDrawBudgetResult = FirstDrawBudgetResult(0, emptyList(), false, JournalMeasure.FIRST_DRAW_LIMIT_MILLIS),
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

    fun measure(primaryText: String, companionText: String): JournalMeasurement {
        val merged = merge(primaryText, companionText)
        return JournalMeasurement(
            merged = merged,
            okr1 = okr1(merged),
            okr4 = okr4(merged),
            okr2 = okr2(merged),
            firstDraw = firstDrawBudget(merged),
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
