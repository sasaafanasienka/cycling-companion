package com.velocompanion.companion.journal

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The byte-identical golden line of `docs/journal-format-v1.md` (E01-REQ-90/91/
 * 102, ADR-014): the same literal is asserted in the primary and companion
 * modules, so the two writers cannot drift apart without a red test.
 */
class JournalGoldenLineTest {

    private val goldenLine =
        "wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|" +
            "event=first_frame|sinceStart=1840|rtt=42"

    @Test
    fun `golden v1 line is byte-identical`() {
        val line = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = 813_442L,
            device = JournalDevice.COMPANION,
            session = 0x8f14e45fceea167aUL,
            event = JournalEvent.FIRST_FRAME,
            metrics = listOf(
                JournalMetric("sinceStart", "1840"),
                JournalMetric("rtt", "42"),
            ),
        )
        assertEquals(goldenLine, line)
        assertEquals(goldenLine, JournalFormat.parse(goldenLine)?.raw)
    }

    @Test
    fun `session is 16 lowercase hex with leading zeros`() {
        assertEquals("0000000000000000", JournalFormat.hex16(0uL))
        assertEquals("0000000000000007", JournalFormat.hex16(7uL))
        assertEquals("ffffffffffffffff", JournalFormat.hex16(ULong.MAX_VALUE))
        assertEquals("8f14e45fceea167a", JournalFormat.hex16(0x8f14e45fceea167aUL))
        assertEquals("none", JournalFormat.sessionValue(null))
        assertEquals("000000000000000a", JournalFormat.sessionValue(10uL))
    }

    @Test
    fun `a link-level line outside a ride carries session none`() {
        val line = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = 12L,
            device = JournalDevice.PRIMARY,
            session = null,
            event = JournalEvent.LINK_STATE,
            metrics = listOf(JournalMetric("state", "idle")),
        )
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=12|device=primary|session=none|event=link_state|state=idle",
            line,
        )
    }

    @Test
    fun `notification journal events keep the v1 line layout`() {
        val session = 0x8f14e45fceea167aUL
        fun line(
            device: JournalDevice,
            mono: Long,
            event: JournalEvent,
            metrics: List<JournalMetric>,
        ) = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = mono,
            device = device,
            session = session,
            event = event,
            metrics = metrics,
        )

        val posted = line(
            JournalDevice.PRIMARY,
            815_000L,
            JournalEvent.NOTIFICATION_POSTED,
            listOf(
                JournalMetric("kind", "posted"),
                JournalMetric("notifId", "7"),
                JournalMetric("postedAt", "815000"),
            ),
        )
        val shown = line(
            JournalDevice.COMPANION,
            816_000L,
            JournalEvent.NOTIFICATION_SHOWN,
            listOf(
                JournalMetric("kind", "posted"),
                JournalMetric("notifId", "7"),
                JournalMetric("shownAt", "816000"),
            ),
        )
        val hidden = line(
            JournalDevice.COMPANION,
            819_000L,
            JournalEvent.NOTIFICATION_HIDDEN,
            listOf(
                JournalMetric("notifId", "7"),
                JournalMetric("shownAt", "816000"),
                JournalMetric("hiddenAt", "819000"),
                JournalMetric("reason", "timer"),
            ),
        )
        val golden = mapOf(
            posted to
                "wall=2026-12-10T09:14:02.418Z|mono=815000|device=primary|session=8f14e45fceea167a|" +
                "event=notification_posted|kind=posted|notifId=7|postedAt=815000",
            shown to
                "wall=2026-12-10T09:14:02.418Z|mono=816000|device=companion|session=8f14e45fceea167a|" +
                "event=notification_shown|kind=posted|notifId=7|shownAt=816000",
            hidden to
                "wall=2026-12-10T09:14:02.418Z|mono=819000|device=companion|session=8f14e45fceea167a|" +
                "event=notification_hidden|notifId=7|shownAt=816000|hiddenAt=819000|reason=timer",
        )
        golden.forEach { (rendered, expected) ->
            assertEquals(expected, rendered)
            val parsed = JournalFormat.parse(rendered)
            assertEquals(expected, parsed?.raw)
            assertEquals(expected.split('|').first { it.startsWith("event=") }.substringAfter('='), parsed?.event)
        }
        assertEquals(listOf("kind", "notifId", "postedAt"), JournalFormat.parse(posted)?.metrics?.map { it.key })
        assertEquals(listOf("kind", "notifId", "shownAt"), JournalFormat.parse(shown)?.metrics?.map { it.key })
        assertEquals(
            listOf("notifId", "shownAt", "hiddenAt", "reason"),
            JournalFormat.parse(hidden)?.metrics?.map { it.key },
        )
    }

    @Test
    fun `position_draw extends v1 additively with timestamps only`() {
        val session = 0x8f14e45fceea167aUL
        val line = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = 815_000L,
            device = JournalDevice.COMPANION,
            session = session,
            event = JournalEvent.POSITION_DRAW,
            metrics = listOf(
                JournalMetric("sampleAt", "813000"),
                JournalMetric("drawAt", "815000"),
                JournalMetric("latencyMs", "2000"),
            ),
        )
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=815000|device=companion|session=8f14e45fceea167a|" +
                "event=position_draw|sampleAt=813000|drawAt=815000|latencyMs=2000",
            line,
        )
        val parsed = assertNotNull(JournalFormat.parse(line))
        assertEquals(line, parsed.raw)
        assertEquals("position_draw", parsed.event)
        assertEquals(listOf("sampleAt", "drawAt", "latencyMs"), parsed.metrics.map { it.key })
        assertEquals("8f14e45fceea167a", parsed.session)
    }

    @Test
    fun `media command journal events keep the v1 line layout`() {
        val session = 0x8f14e45fceea167aUL
        fun line(
            device: JournalDevice,
            mono: Long,
            event: JournalEvent,
            metrics: List<JournalMetric>,
        ) = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = mono,
            device = device,
            session = session,
            event = event,
            metrics = metrics,
        )

        val tap = line(
            JournalDevice.COMPANION,
            814_000L,
            JournalEvent.TAP,
            listOf(JournalMetric("cmdId", "42")),
        )
        val applied = line(
            JournalDevice.PRIMARY,
            815_000L,
            JournalEvent.APPLIED,
            listOf(JournalMetric("cmdId", "42")),
        )
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=814000|device=companion|session=8f14e45fceea167a|" +
                "event=tap|cmdId=42",
            tap,
        )
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=815000|device=primary|session=8f14e45fceea167a|" +
                "event=applied|cmdId=42",
            applied,
        )
        listOf(tap to "tap", applied to "applied").forEach { (rendered, event) ->
            val parsed = assertNotNull(JournalFormat.parse(rendered))
            assertEquals(rendered, parsed.raw)
            assertEquals(event, parsed.event)
            assertEquals(listOf("cmdId"), parsed.metrics.map { it.key })
        }
    }

    @Test
    fun `new measurement events keep the v1 line layout`() {
        val session = 0x8f14e45fceea167aUL
        fun line(event: JournalEvent, mono: Long, metrics: List<JournalMetric>) = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = mono,
            device = JournalDevice.COMPANION,
            session = session,
            event = event,
            metrics = metrics,
        )
        val golden = mapOf(
            JournalEvent.FIRST_DRAW to
                "wall=2026-12-10T09:14:02.418Z|mono=815000|device=companion|session=8f14e45fceea167a|event=first_draw|sinceStart=1840|latencyMs=2000",
            JournalEvent.DRAW to
                "wall=2026-12-10T09:14:02.418Z|mono=815000|device=companion|session=8f14e45fceea167a|event=draw|sampleAt=813000|drawAt=815000|latencyMs=2000",
            JournalEvent.STAGE to
                "wall=2026-12-10T09:14:02.418Z|mono=816000|device=companion|session=8f14e45fceea167a|event=stage|from=A|to=B|resident=notification",
            JournalEvent.SETTINGS to
                "wall=2026-12-10T09:14:02.418Z|mono=817000|device=companion|session=8f14e45fceea167a|event=settings|key=brightness|value=40",
            JournalEvent.OVERLAP to
                "wall=2026-12-10T09:14:02.418Z|mono=818000|device=companion|session=8f14e45fceea167a|event=overlap|cardBottom=609|navTop=546|ratio=0.2692",
        )
        val metrics = listOf(
            JournalEvent.FIRST_DRAW to listOf(JournalMetric("sinceStart", "1840"), JournalMetric("latencyMs", "2000")),
            JournalEvent.DRAW to listOf(
                JournalMetric("sampleAt", "813000"),
                JournalMetric("drawAt", "815000"),
                JournalMetric("latencyMs", "2000"),
            ),
            JournalEvent.STAGE to listOf(
                JournalMetric("from", "A"),
                JournalMetric("to", "B"),
                JournalMetric("resident", "notification"),
            ),
            JournalEvent.SETTINGS to listOf(JournalMetric("key", "brightness"), JournalMetric("value", "40")),
            JournalEvent.OVERLAP to listOf(
                JournalMetric("cardBottom", "609"),
                JournalMetric("navTop", "546"),
                JournalMetric("ratio", "0.2692"),
            ),
        )
        val mono = mapOf(
            JournalEvent.FIRST_DRAW to 815_000L,
            JournalEvent.DRAW to 815_000L,
            JournalEvent.STAGE to 816_000L,
            JournalEvent.SETTINGS to 817_000L,
            JournalEvent.OVERLAP to 818_000L,
        )
        metrics.forEach { (event, eventMetrics) ->
            val rendered = line(event, mono.getValue(event), eventMetrics)
            assertEquals(golden.getValue(event), rendered)
            val parsed = JournalFormat.parse(rendered)
            assertEquals(rendered, parsed?.raw)
            assertEquals(event.wire, parsed?.event)
            assertEquals(eventMetrics, parsed?.metrics)
        }
    }

    @Test
    fun `network journal line is additive and carries state and transport only`() {
        val session = 0x8f14e45fceea167aUL
        val line = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = 820_000L,
            device = JournalDevice.COMPANION,
            session = session,
            event = JournalEvent.NETWORK,
            metrics = listOf(
                JournalMetric("state", "up"),
                JournalMetric("transport", "bluetooth"),
            ),
        )
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=820000|device=companion|session=8f14e45fceea167a|" +
                "event=network|state=up|transport=bluetooth",
            line,
        )
        val parsed = assertNotNull(JournalFormat.parse(line))
        assertEquals("network", parsed.event)
        assertEquals(listOf("state", "transport"), parsed.metrics.map { it.key })
        assertEquals(listOf("up", "bluetooth"), parsed.metrics.map { it.value })

        val outsideRide = JournalFormat.render(
            wallEpochMillis = 1_796_894_042_418L,
            monoMillis = 821_000L,
            device = JournalDevice.COMPANION,
            session = null,
            event = JournalEvent.NETWORK,
            metrics = listOf(
                JournalMetric("state", "dropped"),
                JournalMetric("transport", "none"),
            ),
        )
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=821000|device=companion|session=none|" +
                "event=network|state=dropped|transport=none",
            outsideRide,
        )
        assertEquals(JournalEvent.NETWORK.wire, "network")
        assertTrue(NetworkJournalTokens.validPair("up", "bluetooth"))
        assertTrue(NetworkJournalTokens.validPair("up", "wifi"))
        assertFalse(NetworkJournalTokens.validPair("up", "none"))
        assertFalse(NetworkJournalTokens.validPair("off", "wifi"))
    }

    @Test
    fun `parse rejects malformed session and non-hex fields`() {
        assertNull(JournalFormat.parse("wall=x|mono=1|device=primary|session=7|event=ride_end"))
        assertNull(
            JournalFormat.parse("wall=x|mono=1|device=primary|session=000000000000000A|event=ride_end"),
        )
        assertNull(JournalFormat.parse("wall=x|mono=abc|device=primary|session=none|event=ride_end"))
        assertNull(JournalFormat.parse("mono=1|wall=x|device=primary|session=none|event=ride_end"))
    }
}
