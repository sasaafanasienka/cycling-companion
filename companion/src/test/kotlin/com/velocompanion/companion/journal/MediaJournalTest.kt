package com.velocompanion.companion.journal

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import java.io.File
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * E05-REQ-73/82 on the companion writer: `tap` is written only inside an
 * adopted ride session, carries only the decimal `cmdId` and never appears
 * before `ride_session` or after `ride_end`. Title, artist, player name and
 * any free text never reach this writer's API or the line.
 */
class MediaJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private val session = 0x8f14e45fceea167aUL

    private fun newJournal(clock: FixedMono): Pair<SessionJournal, CompanionJournal> {
        val dir: File = Files.createTempDirectory("velo-companion-media-journal").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        return sessionJournal to CompanionJournal(sessionJournal, clock)
    }

    @Test
    fun `tap carries the fixed cmdId only inside the adopted session`() {
        val clock = FixedMono(1_000L)
        val (sessionJournal, journal) = newJournal(clock)
        // No adopted ride_session: nothing is written, no id is invented.
        journal.onMediaTap(cmdId = 7, tappedAtMillis = 1_100L)
        assertEquals("", sessionJournal.exportText())

        journal.onRideSession(session, monoMillis = 1_000L)
        clock.now = 1_500L
        journal.onMediaTap(cmdId = 42)
        clock.now = 1_600L
        journal.onMediaTap(cmdId = 0)
        clock.now = 1_700L
        journal.onMediaTap(cmdId = 255)
        // Invalid protocol bytes are skipped, never written as free text.
        journal.onMediaTap(cmdId = -1)
        journal.onMediaTap(cmdId = 256)
        clock.now = 2_000L
        journal.onRideControlEnd(monoMillis = 2_000L)
        clock.now = 2_100L
        journal.onMediaTap(cmdId = 9)

        val parsed = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(
            listOf("tap", "tap", "tap", "ride_end"),
            parsed.map { it.event },
        )
        val taps = parsed.subList(0, 3)
        assertEquals(listOf("42", "0", "255"), taps.map { it.metric("cmdId") })
        assertEquals(listOf(1_500L, 1_600L, 1_700L), taps.map { it.mono })
        taps.forEach { line ->
            assertEquals("companion", line.device)
            assertEquals("8f14e45fceea167a", line.session)
            assertEquals(listOf("cmdId"), line.metrics.map { it.key })
        }
        val text = sessionJournal.exportText()
        listOf("Плот", "Земфира", "Spotify", "title", "artist", "player").forEach { sentinel ->
            assertFalse(text.contains(sentinel), "journal leaked $sentinel")
        }
        assertTrue(taps.isNotEmpty())
    }

    @Test
    fun `session journal refuses tap and applied without a session`() {
        val clock = FixedMono(100L)
        val dir: File = Files.createTempDirectory("velo-companion-media-guard").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())

        sessionJournal.record(null, JournalEvent.TAP, listOf(JournalMetric("cmdId", "1")))
        sessionJournal.record(null, JournalEvent.APPLIED, listOf(JournalMetric("cmdId", "1")))
        sessionJournal.record(
            null,
            JournalEvent.LINK_STATE,
            listOf(JournalMetric("state", "idle")),
        )

        val parsed = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(listOf("link_state"), parsed.map { it.event })
        assertEquals(null, parsed.single().session)
    }
}
