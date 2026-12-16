package com.velocompanion.companion.journal

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
    fun `parse rejects malformed session and non-hex fields`() {
        assertNull(JournalFormat.parse("wall=x|mono=1|device=primary|session=7|event=ride_end"))
        assertNull(
            JournalFormat.parse("wall=x|mono=1|device=primary|session=000000000000000A|event=ride_end"),
        )
        assertNull(JournalFormat.parse("wall=x|mono=abc|device=primary|session=none|event=ride_end"))
        assertNull(JournalFormat.parse("mono=1|wall=x|device=primary|session=none|event=ride_end"))
    }
}
