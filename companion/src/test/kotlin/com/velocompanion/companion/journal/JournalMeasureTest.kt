package com.velocompanion.companion.journal

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Merge and OKR arithmetic of `docs/journal-format-v1.md` (E01-REQ-96/97,
 * E01-REQ-103): tests use small synthetic fixtures, not a stand sample.
 */
class JournalMeasureTest {

    private val wall = 1_796_894_042_418L

    private fun primaryLine(
        mono: Long,
        session: ULong?,
        event: JournalEvent,
        metrics: List<JournalMetric> = emptyList(),
    ): String = JournalFormat.render(wall, mono, JournalDevice.PRIMARY, session, event, metrics)

    private fun companionLine(
        mono: Long,
        session: ULong?,
        event: JournalEvent,
        metrics: List<JournalMetric> = emptyList(),
    ): String = JournalFormat.render(wall, mono, JournalDevice.COMPANION, session, event, metrics)

    private fun lineText(lines: List<String>): String = lines.joinToString("\n") + "\n"

    @Test
    fun `merge groups by session converts companion time with lowest rtt offset and skips none`() {
        val session = 0x8f14e45fceea167aUL
        val primary = lineText(
            listOf(
                primaryLine(1000, session, JournalEvent.SESSION_START),
                primaryLine(5000, session, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "4000"))),
                primaryLine(10, null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle"))),
            ),
        )
        val companion = lineText(
            listOf(
                companionLine(100, session, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "20"))),
                companionLine(250, session, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "700"), JournalMetric("rtt", "5"))),
                companionLine(400, session, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "300"))),
                companionLine(20, null, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "1"), JournalMetric("rtt", "1"))),
            ),
        )

        val merged = JournalMeasure.merge(primary, companion)
        val offset = JournalFormat.hex16(session)
        assertEquals(1, merged.sessions.size)
        assertEquals(2, merged.linkLines.size)
        assertEquals(0, merged.malformedLineCount)
        assertEquals(700L, merged.offsets[offset]?.offsetMillis, "offset with the lowest rtt wins")
        assertEquals(5L, merged.offsets[offset]?.rttMillis)

        val events = assertNotNull(merged.sessions[offset]).events
        assertEquals(
            listOf("time_sync", "time_sync", "session_start", "first_frame", "ride_end"),
            events.map { it.event },
        )
        assertEquals(listOf(800L, 950L, 1000L, 1100L, 5000L), events.map { it.primaryMonoMillis })
        assertEquals(1100L, events.first { it.event == "first_frame" }.primaryMonoMillis)
        assertEquals(listOf(10L), merged.linkLines.filter { it.device == "primary" }.map { it.mono })
        assertEquals(listOf(20L), merged.linkLines.filter { it.device == "companion" }.map { it.mono })
        assertEquals("8f14e45fceea167a", events.first().session)
    }

    @Test
    fun `okr1 and okr4 are computed from one 20 ride sample`() {
        val ids = (1..20).map { it.toULong() }
        val primary = ids.mapIndexed { index, id ->
            buildList {
                add(primaryLine(10_000, id, JournalEvent.SESSION_START))
                if (index < 4) add(primaryLine(11_000, id, JournalEvent.RECONNECT, listOf(JournalMetric("sinceStart", "1000"))))
                add(primaryLine(20_000, id, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "10000"))))
            }
        }.flatten()
        val companion = ids.mapIndexed { index, id ->
            val gap = 1_000L + index * 100L
            val offset = 2_000L
            buildList {
                add(companionLine(1_000, id, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", offset.toString()), JournalMetric("rtt", "10"))))
                // primary_time = companion.mono + offset; gap = primary_time - 10_000
                add(companionLine(10_000 - offset + gap, id, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "500"))))
            }
        }.flatten()

        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
        assertEquals(20, result.okr1.rides)
        assertEquals(16, result.okr1.ridesWithoutManualReconnect)
        assertEquals(80.0, result.okr1.sharePercent)
        assertTrue(result.okr1.passable)

        assertEquals(20, result.okr4.sessionsMeasured)
        assertEquals((1_000L..2_900L step 100L).toList(), result.okr4.gapsMillis)
        // nearest-rank p95 for n=20 is rank ceil(0.95*20)=19 -> index 18 = 2800 ms.
        assertEquals(2_800L, result.okr4.p95Millis)
        assertTrue(result.okr4.passable)
    }

    @Test
    fun `okr bands fail below 80 percent and above the 4s p95 bar`() {
        val ids = (1..20).map { it.toULong() }
        val primary = ids.mapIndexed { index, id ->
            buildList {
                add(primaryLine(10_000, id, JournalEvent.SESSION_START))
                if (index < 5) add(primaryLine(11_000, id, JournalEvent.RECONNECT, listOf(JournalMetric("sinceStart", "1000"))))
            }
        }.flatten()
        // 18 gaps at 1000 ms and 2 gaps at 5000 ms: rank 19 is 5000 > 4000.
        val companion = ids.mapIndexed { index, id ->
            val gap = if (index < 18) 1_000L else 5_000L
            buildList {
                add(companionLine(1_000, id, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "0"), JournalMetric("rtt", "3"))))
                add(companionLine(10_000 + gap, id, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "1"))))
            }
        }.flatten()

        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
        assertEquals(75.0, result.okr1.sharePercent)
        assertFalse(result.okr1.passable, "15 of 20 is below the Passable 80% band")
        assertEquals(5_000L, result.okr4.p95Millis)
        assertFalse(result.okr4.passable, "p95 above 4 s fails the Good minimum")
    }

    @Test
    fun `okr2 p95 uses nearest rank on draw latencies and the 2000 ms limit`() {
        val session = 1uL
        val latencies = (1..20).map { it * 100L } // 100..2000; rank 19 is 1900
        val companion = lineText(
            latencies.map { latency ->
                companionLine(
                    1_000,
                    session,
                    JournalEvent.DRAW,
                    listOf(
                        JournalMetric("sampleAt", "1000"),
                        JournalMetric("drawAt", (1_000 + latency).toString()),
                        JournalMetric("latencyMs", latency.toString()),
                    ),
                )
            },
        )
        val pass = JournalMeasure.measure("", companion)
        assertEquals(20, pass.okr2.samples)
        assertEquals(1_900L, pass.okr2.p95Millis)
        assertTrue(pass.okr2.passable)

        val over = JournalMeasure.measure(
            "",
            lineText(
                listOf(
                    companionLine(
                        1_000,
                        session,
                        JournalEvent.DRAW,
                        listOf(
                            JournalMetric("sampleAt", "1000"),
                            JournalMetric("drawAt", "3001"),
                            JournalMetric("latencyMs", "2001"),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(2_001L, over.okr2.p95Millis)
        assertFalse(over.okr2.passable)
        assertFalse(JournalMeasure.measure("", "").okr2.passable)
    }

    @Test
    fun `first draw budget passes at exactly 8000 ms and fails above`() {
        val session = 1uL
        fun text(sinceStart: Long): String = lineText(
            listOf(
                companionLine(
                    1_000,
                    session,
                    JournalEvent.FIRST_DRAW,
                    listOf(
                        JournalMetric("sinceStart", sinceStart.toString()),
                        JournalMetric("latencyMs", "16"),
                    ),
                ),
            ),
        )

        val atBudget = JournalMeasure.measure("", text(8_000L))
        assertEquals(listOf(8_000L), atBudget.firstDraw.sinceStartMillis)
        assertTrue(atBudget.firstDraw.passable)

        val above = JournalMeasure.measure("", text(8_001L))
        assertEquals(listOf(8_001L), above.firstDraw.sinceStartMillis)
        assertFalse(above.firstDraw.passable)
        assertFalse(JournalMeasure.measure("", "").firstDraw.passable)
    }

    @Test
    fun `okr4 uses the earliest first_frame after a cold start and reports missing data`() {
        val good = 1uL
        val missingFirst = 2uL
        val missingOffset = 3uL
        val primary = lineText(
            listOf(
                primaryLine(1_000, good, JournalEvent.SESSION_START),
                primaryLine(1_000, missingFirst, JournalEvent.SESSION_START),
                primaryLine(1_000, missingOffset, JournalEvent.SESSION_START),
            ),
        )
        val companion = lineText(
            listOf(
                companionLine(10, good, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "10"))),
                companionLine(1_000, good, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "100"))),
                companionLine(3_000, good, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "2100"))),
                companionLine(5_000, missingOffset, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "1"))),
            ),
        )

        val result = JournalMeasure.measure(primary, companion)
        assertEquals(1, result.okr4.sessionsMeasured)
        // earliest first_frame mono 1000 + offset 500 - session_start 1000 = 500
        assertEquals(listOf(500L), result.okr4.gapsMillis)
        assertEquals(listOf("0000000000000002"), result.okr4.missingFirstFrameSessions)
        assertEquals(listOf("0000000000000003"), result.okr4.missingOffsetSessions)
        assertFalse(result.okr4.passable, "fewer than 20 measured cold starts is not a passable sample")
    }
}
