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
    fun `network lines are additive and leave every existing measurement unchanged`() {
        val session = 0x8f14e45fceea167aUL
        val primary = lineText(
            listOf(
                primaryLine(1000, session, JournalEvent.SESSION_START),
                primaryLine(5000, session, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "4000"))),
            ),
        )
        val companionBase = listOf(
            companionLine(
                100,
                session,
                JournalEvent.TIME_SYNC,
                listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "20")),
            ),
            companionLine(400, session, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "300"))),
        )
        val networkOutside = companionLine(
            50,
            null,
            JournalEvent.NETWORK,
            listOf(JournalMetric("state", "off"), JournalMetric("transport", "none")),
        )
        val networkInRide = companionLine(
            300,
            session,
            JournalEvent.NETWORK,
            listOf(JournalMetric("state", "up"), JournalMetric("transport", "bluetooth")),
        )
        val base = JournalMeasure.measure(primary, lineText(companionBase))
        val extended = JournalMeasure.measure(
            primary,
            lineText(listOf(networkOutside) + companionBase + networkInRide),
        )

        assertEquals(base.okr1, extended.okr1)
        assertEquals(base.okr2, extended.okr2)
        assertEquals(base.okr4, extended.okr4)
        assertEquals(base.firstDraw, extended.firstDraw)
        assertEquals(base.okr5, extended.okr5)
        assertEquals(base.okr6, extended.okr6)
        assertEquals(base.okr7, extended.okr7)
        assertEquals(0, extended.merged.malformedLineCount)
        assertTrue(extended.merged.linkLines.any { it.event == "network" && it.metric("state") == "off" })
        val ride = assertNotNull(extended.merged.sessions[JournalFormat.hex16(session)])
        assertEquals(
            listOf("time_sync", "network", "first_frame", "session_start", "ride_end"),
            ride.events.map { it.event },
        )
        val network = ride.events.first { it.event == "network" }
        assertEquals(mapOf("state" to "up", "transport" to "bluetooth"), network.metrics)
    }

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
    fun `okr2 includes position_draw latencies and reports the position-only view`() {
        val session = 1uL
        val positionLatencies = (1..20).map { it * 100L } // 100..2000; rank 19 is 1900
        val drawLatencies = (1..10).map { it * 100L }
        val companion = lineText(
            buildList {
                positionLatencies.forEach { latency ->
                    add(
                        companionLine(
                            1_000,
                            session,
                            JournalEvent.POSITION_DRAW,
                            listOf(
                                JournalMetric("sampleAt", "1000"),
                                JournalMetric("drawAt", (1_000 + latency).toString()),
                                JournalMetric("latencyMs", latency.toString()),
                            ),
                        ),
                    )
                }
                drawLatencies.forEach { latency ->
                    add(
                        companionLine(
                            1_000,
                            session,
                            JournalEvent.DRAW,
                            listOf(
                                JournalMetric("sampleAt", "1000"),
                                JournalMetric("drawAt", (1_000 + latency).toString()),
                                JournalMetric("latencyMs", latency.toString()),
                            ),
                        ),
                    )
                }
            },
        )

        val result = JournalMeasure.measure("", companion)
        val all = (positionLatencies + drawLatencies).sorted()
        // nearest-rank p95 for n=30 is rank ceil(0.95*30)=29 -> index 28.
        assertEquals(28, (95 * all.size + 99) / 100 - 1)
        assertEquals(all[28], result.okr2.p95Millis)
        assertEquals(30, result.okr2.samples)
        assertTrue(result.okr2.passable)

        assertEquals(20, result.positionDraw.samples)
        assertEquals(1_900L, result.positionDraw.p95Millis)
        assertTrue(result.positionDraw.passable, "a p95 of 1900 ms is within the 2000 ms E03 REQ-77 limit")
        assertEquals(2_000L, result.positionDraw.passableLimitMillis)

        val over = JournalMeasure.measure(
            "",
            lineText(
                listOf(
                    companionLine(
                        1_000,
                        session,
                        JournalEvent.POSITION_DRAW,
                        listOf(
                            JournalMetric("sampleAt", "1000"),
                            JournalMetric("drawAt", "3001"),
                            JournalMetric("latencyMs", "2001"),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(2_001L, over.positionDraw.p95Millis)
        assertEquals(2_001L, over.okr2.p95Millis)
        assertFalse(over.positionDraw.passable)
        assertFalse(over.okr2.passable)
    }

    @Test
    fun `okr2 position p95 boundary is 2000 ms and a draw-only sample stays valid`() {
        val session = 1uL
        fun positionText(latency: Long): String = lineText(
            listOf(
                companionLine(
                    1_000,
                    session,
                    JournalEvent.POSITION_DRAW,
                    listOf(
                        JournalMetric("sampleAt", "1000"),
                        JournalMetric("drawAt", (1_000 + latency).toString()),
                        JournalMetric("latencyMs", latency.toString()),
                    ),
                ),
            ),
        )
        val atLimit = JournalMeasure.measure("", positionText(2_000L))
        assertEquals(2_000L, atLimit.positionDraw.p95Millis)
        assertTrue(atLimit.positionDraw.passable)
        assertFalse(JournalMeasure.measure("", positionText(2_001L)).positionDraw.passable)
        assertFalse(JournalMeasure.measure("", "").positionDraw.passable)

        val drawOnly = JournalMeasure.measure(
            "",
            lineText(
                listOf(
                    companionLine(
                        1_000,
                        session,
                        JournalEvent.DRAW,
                        listOf(
                            JournalMetric("sampleAt", "1000"),
                            JournalMetric("drawAt", "2000"),
                            JournalMetric("latencyMs", "1000"),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(1, drawOnly.okr2.samples)
        assertEquals(0, drawOnly.positionDraw.samples)
        assertTrue(drawOnly.okr2.passable)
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

    @Test
    fun `okr6 merges by session notifId and kind with the lowest rtt offset and nearest rank p95`() {
        val sessionA = 1uL
        val sessionB = 2uL
        val primary = mutableListOf<String>()
        val companion = mutableListOf<String>()
        primary += primaryLine(1_000, sessionA, JournalEvent.SESSION_START)
        primary += primaryLine(1_000, sessionB, JournalEvent.SESSION_START)
        companion += companionLine(
            100, sessionA, JournalEvent.TIME_SYNC,
            listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "30")),
        )
        companion += companionLine(
            200, sessionA, JournalEvent.TIME_SYNC,
            listOf(JournalMetric("offset", "700"), JournalMetric("rtt", "5")),
        )
        companion += companionLine(
            300, sessionB, JournalEvent.TIME_SYNC,
            listOf(JournalMetric("offset", "-200"), JournalMetric("rtt", "8")),
        )

        val expectedGaps = mutableListOf<Long>()
        (1..10).forEach { i ->
            val postedAt = 10_000L + i * 1_000L
            val gap = 1_000L + (i - 1) * 100L
            val shownAt = postedAt - 700L + gap
            expectedGaps += gap
            primary += primaryLine(
                postedAt, sessionA, JournalEvent.NOTIFICATION_POSTED,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", i.toString()),
                    JournalMetric("postedAt", postedAt.toString()),
                ),
            )
            companion += companionLine(
                shownAt, sessionA, JournalEvent.NOTIFICATION_SHOWN,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", i.toString()),
                    JournalMetric("shownAt", shownAt.toString()),
                ),
            )
        }
        // A second shown line for the same (session, kind, notifId) is not a
        // second sample: the earliest shownAt wins.
        companion += companionLine(
            30_000, sessionA, JournalEvent.NOTIFICATION_SHOWN,
            listOf(
                JournalMetric("kind", "posted"),
                JournalMetric("notifId", "1"),
                JournalMetric("shownAt", "30000"),
            ),
        )
        (1..10).forEach { i ->
            val postedAt = 50_000L + i * 1_000L
            val gap = 2_000L + (i - 1) * 50L
            val shownAt = postedAt + 200L + gap
            expectedGaps += gap
            primary += primaryLine(
                postedAt, sessionB, JournalEvent.NOTIFICATION_POSTED,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", i.toString()),
                    JournalMetric("postedAt", postedAt.toString()),
                ),
            )
            companion += companionLine(
                shownAt, sessionB, JournalEvent.NOTIFICATION_SHOWN,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", i.toString()),
                    JournalMetric("shownAt", shownAt.toString()),
                ),
            )
        }

        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
        assertEquals(20, result.okr6.samples)
        assertEquals(expectedGaps.sorted(), result.okr6.gapsMillis)
        // nearest-rank p95 for n=20 is rank 19 -> 2400 ms.
        assertEquals(2_400L, result.okr6.p95Millis)
        assertTrue(result.okr6.passable)
        assertEquals(700L, result.merged.offsets["0000000000000001"]?.offsetMillis)
        assertEquals(-200L, result.merged.offsets["0000000000000002"]?.offsetMillis)
        assertTrue(result.okr6.missingPosted.isEmpty())
        assertTrue(result.okr6.missingShown.isEmpty())
        assertTrue(result.okr6.missingOffsetSessions.isEmpty())
    }

    @Test
    fun `okr6 pairs by kind and reports missing posted shown and offset entries`() {
        val sessionA = 1uL
        val sessionB = 2uL
        val primary = listOf(
            primaryLine(1_000, sessionA, JournalEvent.SESSION_START),
            primaryLine(1_000, sessionB, JournalEvent.SESSION_START),
            primaryLine(
                1_000, sessionA, JournalEvent.NOTIFICATION_POSTED,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "1"),
                    JournalMetric("postedAt", "1000"),
                ),
            ),
            primaryLine(
                2_000, sessionA, JournalEvent.NOTIFICATION_POSTED,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "2"),
                    JournalMetric("postedAt", "2000"),
                ),
            ),
            primaryLine(
                4_000, sessionB, JournalEvent.NOTIFICATION_POSTED,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "4"),
                    JournalMetric("postedAt", "4000"),
                ),
            ),
        )
        val companion = listOf(
            companionLine(
                100, sessionA, JournalEvent.TIME_SYNC,
                listOf(JournalMetric("offset", "100"), JournalMetric("rtt", "5")),
            ),
            // The shown kind does not match the posted kind: no sample.
            companionLine(
                1_100, sessionA, JournalEvent.NOTIFICATION_SHOWN,
                listOf(
                    JournalMetric("kind", "missed_call"),
                    JournalMetric("notifId", "1"),
                    JournalMetric("shownAt", "1100"),
                ),
            ),
            companionLine(
                2_200, sessionA, JournalEvent.NOTIFICATION_SHOWN,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "2"),
                    JournalMetric("shownAt", "2200"),
                ),
            ),
            // Shown with no posted line.
            companionLine(
                3_000, sessionA, JournalEvent.NOTIFICATION_SHOWN,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "3"),
                    JournalMetric("shownAt", "3000"),
                ),
            ),
            // Session B has both sides but no time_sync offset.
            companionLine(
                4_500, sessionB, JournalEvent.NOTIFICATION_SHOWN,
                listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "4"),
                    JournalMetric("shownAt", "4500"),
                ),
            ),
        )

        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
        assertEquals(1, result.okr6.samples)
        assertEquals(listOf(300L), result.okr6.gapsMillis)
        assertEquals(300L, result.okr6.p95Millis)
        assertTrue(result.okr6.passable)
        assertEquals(
            listOf("0000000000000001:missed_call:1", "0000000000000001:posted:3"),
            result.okr6.missingPosted,
        )
        assertEquals(listOf("0000000000000001:posted:1"), result.okr6.missingShown)
        assertEquals(listOf("0000000000000002"), result.okr6.missingOffsetSessions)
    }

    @Test
    fun `okr6 band passes at 3000 ms fails above and needs a sample`() {
        val session = 1uL
        fun fixture(shownAt: Long): String {
            val primary = lineText(
                listOf(
                    primaryLine(1_000, session, JournalEvent.SESSION_START),
                    primaryLine(
                        1_000, session, JournalEvent.NOTIFICATION_POSTED,
                        listOf(
                            JournalMetric("kind", "posted"),
                            JournalMetric("notifId", "1"),
                            JournalMetric("postedAt", "1000"),
                        ),
                    ),
                ),
            )
            val companion = lineText(
                listOf(
                    companionLine(
                        100, session, JournalEvent.TIME_SYNC,
                        listOf(JournalMetric("offset", "0"), JournalMetric("rtt", "1")),
                    ),
                    companionLine(
                        shownAt, session, JournalEvent.NOTIFICATION_SHOWN,
                        listOf(
                            JournalMetric("kind", "posted"),
                            JournalMetric("notifId", "1"),
                            JournalMetric("shownAt", shownAt.toString()),
                        ),
                    ),
                ),
            )
            return JournalMeasure.measure(primary, companion).okr6.let {
                it.p95Millis!!.toString() + "|" + it.passable
            }
        }

        assertEquals("3000|true", fixture(4_000L))
        assertEquals("3001|false", fixture(4_001L))
        val empty = JournalMeasure.measure("", "").okr6
        assertEquals(0, empty.samples)
        assertEquals(null, empty.p95Millis)
        assertFalse(empty.passable)
    }

    @Test
    fun `okr7 counts rides with at least one companion tap`() {
        val rides = listOf(1uL, 2uL, 3uL, 4uL)
        val orphan = 5uL
        val primary = lineText(
            rides.map { id ->
                primaryLine(1_000, id, JournalEvent.SESSION_START)
            } + listOf(
                // A tap on the primary is not a command from the bars.
                primaryLine(2_000, 3uL, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))),
            ),
        )
        val companion = lineText(
            listOf(
                companionLine(2_000, 1uL, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))),
                companionLine(2_100, 1uL, JournalEvent.TAP, listOf(JournalMetric("cmdId", "2"))),
                companionLine(2_000, 4uL, JournalEvent.TAP, listOf(JournalMetric("cmdId", "3"))),
                // A companion tap without a primary session_start is not a ride.
                companionLine(2_000, orphan, JournalEvent.TAP, listOf(JournalMetric("cmdId", "4"))),
            ),
        )

        val result = JournalMeasure.measure(primary, companion).okr7
        assertEquals(4, result.rides)
        assertEquals(2, result.ridesWithBarCommand)
        assertEquals(50.0, result.sharePercent)
        assertTrue(result.passable, "Passable starts at 30%")
        assertTrue(result.good, "Good starts at 50%")
        assertFalse(result.excellent, "Excellent starts at 70%")
        assertEquals(30.0, result.passablePercent)
        assertEquals(50.0, result.goodPercent)
        assertEquals(70.0, result.excellentPercent)

        val empty = JournalMeasure.measure("", "").okr7
        assertEquals(0, empty.rides)
        assertEquals(0, empty.ridesWithBarCommand)
        assertEquals(0.0, empty.sharePercent)
        assertFalse(empty.passable)
    }

    @Test
    fun `okr5 pairs by cmdId with the lowest rtt offset and nearest rank p95`() {
        val sessionA = 1uL
        val sessionB = 2uL
        val primary = mutableListOf<String>()
        val companion = mutableListOf<String>()
        primary += primaryLine(1_000, sessionA, JournalEvent.SESSION_START)
        primary += primaryLine(1_000, sessionB, JournalEvent.SESSION_START)
        companion += companionLine(
            100, sessionA, JournalEvent.TIME_SYNC,
            listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "30")),
        )
        companion += companionLine(
            200, sessionA, JournalEvent.TIME_SYNC,
            listOf(JournalMetric("offset", "700"), JournalMetric("rtt", "5")),
        )
        companion += companionLine(
            300, sessionB, JournalEvent.TIME_SYNC,
            listOf(JournalMetric("offset", "-200"), JournalMetric("rtt", "8")),
        )

        val expectedGaps = mutableListOf<Long>()
        (1..10).forEach { i ->
            val appliedAt = 10_000L + i * 1_000L
            val gap = 1_000L + (i - 1) * 100L
            val tappedAt = appliedAt - 700L - gap
            expectedGaps += gap
            companion += companionLine(
                tappedAt, sessionA, JournalEvent.TAP,
                listOf(JournalMetric("cmdId", i.toString())),
            )
            primary += primaryLine(
                appliedAt, sessionA, JournalEvent.APPLIED,
                listOf(JournalMetric("cmdId", i.toString())),
            )
        }
        // A late duplicate of the same (session, cmdId) does not add a sample:
        // the earliest tap and the earliest applied win.
        companion += companionLine(
            40_000, sessionA, JournalEvent.TAP,
            listOf(JournalMetric("cmdId", "1")),
        )
        primary += primaryLine(
            90_000, sessionA, JournalEvent.APPLIED,
            listOf(JournalMetric("cmdId", "1")),
        )
        (1..10).forEach { i ->
            val appliedAt = 50_000L + i * 1_000L
            val gap = 2_000L + (i - 1) * 50L
            val tappedAt = appliedAt + 200L - gap
            expectedGaps += gap
            companion += companionLine(
                tappedAt, sessionB, JournalEvent.TAP,
                listOf(JournalMetric("cmdId", i.toString())),
            )
            primary += primaryLine(
                appliedAt, sessionB, JournalEvent.APPLIED,
                listOf(JournalMetric("cmdId", i.toString())),
            )
        }

        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
        assertEquals(20, result.okr5.samples)
        assertEquals(expectedGaps.sorted(), result.okr5.gapsMillis)
        // nearest-rank p95 for n=20 is rank 19 -> 2400 ms.
        assertEquals(2_400L, result.okr5.p95Millis)
        assertEquals(500L, result.okr5.passableLimitMillis)
        assertEquals(300L, result.okr5.goodLimitMillis)
        assertEquals(150L, result.okr5.excellentLimitMillis)
        assertTrue(result.okr5.missingTap.isEmpty())
        assertTrue(result.okr5.missingApplied.isEmpty())
        assertTrue(result.okr5.missingOffsetSessions.isEmpty())
    }

    @Test
    fun `okr5 pairs only the right devices and reports missing tap applied and offset`() {
        val sessionA = 1uL
        val sessionB = 2uL
        val primary = listOf(
            primaryLine(1_000, sessionA, JournalEvent.SESSION_START),
            primaryLine(1_000, sessionB, JournalEvent.SESSION_START),
            // A tap on the primary is not a command from the bars.
            primaryLine(999, sessionA, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))),
            primaryLine(1_000, sessionA, JournalEvent.APPLIED, listOf(JournalMetric("cmdId", "1"))),
            // No companion tap for cmd 2.
            primaryLine(2_000, sessionA, JournalEvent.APPLIED, listOf(JournalMetric("cmdId", "2"))),
            primaryLine(4_000, sessionB, JournalEvent.APPLIED, listOf(JournalMetric("cmdId", "4"))),
            primaryLine(100, null, JournalEvent.APPLIED, listOf(JournalMetric("cmdId", "1"))),
        )
        val companion = listOf(
            companionLine(
                100, sessionA, JournalEvent.TIME_SYNC,
                listOf(JournalMetric("offset", "100"), JournalMetric("rtt", "5")),
            ),
            companionLine(100, sessionA, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))),
            // No primary applied for cmd 3.
            companionLine(300, sessionA, JournalEvent.TAP, listOf(JournalMetric("cmdId", "3"))),
            // An applied line on the companion is ignored.
            companionLine(1_000, sessionA, JournalEvent.APPLIED, listOf(JournalMetric("cmdId", "5"))),
            // Session B has both sides but no time_sync offset.
            companionLine(4_500, sessionB, JournalEvent.TAP, listOf(JournalMetric("cmdId", "4"))),
            companionLine(100, null, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))),
        )

        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
        assertEquals(1, result.okr5.samples)
        assertEquals(listOf(800L), result.okr5.gapsMillis)
        assertEquals(800L, result.okr5.p95Millis)
        assertFalse(result.okr5.passable)
        assertFalse(result.okr5.good)
        assertFalse(result.okr5.excellent)
        assertEquals(listOf("0000000000000001:2"), result.okr5.missingTap)
        assertEquals(listOf("0000000000000001:3"), result.okr5.missingApplied)
        assertEquals(listOf("0000000000000002"), result.okr5.missingOffsetSessions)
    }

    @Test
    fun `okr5 bands pass at 500 300 and 150 ms and fail above and without a sample`() {
        fun fixture(gap: Long): String {
            val session = 1uL
            val primary = lineText(
                listOf(
                    primaryLine(1_000, session, JournalEvent.SESSION_START),
                    primaryLine(
                        100L + gap, session, JournalEvent.APPLIED,
                        listOf(JournalMetric("cmdId", "1")),
                    ),
                ),
            )
            val companion = lineText(
                listOf(
                    companionLine(
                        100, session, JournalEvent.TIME_SYNC,
                        listOf(JournalMetric("offset", "0"), JournalMetric("rtt", "1")),
                    ),
                    companionLine(100, session, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))),
                ),
            )
            return JournalMeasure.measure(primary, companion).okr5.let {
                "${it.p95Millis}|${it.passable}|${it.good}|${it.excellent}"
            }
        }

        assertEquals("150|true|true|true", fixture(150))
        assertEquals("151|true|true|false", fixture(151))
        assertEquals("300|true|true|false", fixture(300))
        assertEquals("301|true|false|false", fixture(301))
        assertEquals("500|true|false|false", fixture(500))
        assertEquals("501|false|false|false", fixture(501))

        val empty = JournalMeasure.measure("", "").okr5
        assertEquals(0, empty.samples)
        assertEquals(null, empty.p95Millis)
        assertFalse(empty.passable)
        assertFalse(empty.good)
        assertFalse(empty.excellent)
        val tapOnly = JournalMeasure.measure(
            lineText(listOf(primaryLine(1_000, 1uL, JournalEvent.SESSION_START))),
            lineText(listOf(companionLine(100, 1uL, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1"))))),
        ).okr5
        assertEquals(0, tapOnly.samples)
        assertEquals(listOf("0000000000000001:1"), tapOnly.missingApplied)
        assertFalse(tapOnly.passable)
    }
}
