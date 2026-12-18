package com.velocompanion.primary.journal

import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.WallClock
import java.io.File
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * E05-REQ-74/82 on the primary writer: `applied` is written only inside an
 * open ride, carries only the decimal `cmdId` and never appears after
 * `ride_end` or without a session. The media metadata (title, artist, player)
 * never reaches this writer's API or the line.
 */
class MediaJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private val session = 0x8f14e45fceea167aUL

    private fun newJournal(clock: FixedMono): Pair<SessionJournal, PrimaryJournal> {
        val dir: File = Files.createTempDirectory("velo-primary-media-journal").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.PRIMARY, clock, FixedWall())
        return sessionJournal to PrimaryJournal(sessionJournal, clock)
    }

    @Test
    fun `applied carries the same cmdId only inside the open session`() {
        val clock = FixedMono(1_000L)
        val (sessionJournal, journal) = newJournal(clock)
        // No open session: nothing is written and no session id is invented.
        journal.onMediaApplied(cmdId = 7, monoMillis = 1_100L)
        assertEquals("", sessionJournal.exportText())

        journal.onSessionStarted(session, monoMillis = 1_000L)
        clock.now = 1_500L
        journal.onMediaApplied(cmdId = 42)
        clock.now = 1_600L
        journal.onMediaApplied(cmdId = 0)
        clock.now = 1_700L
        journal.onMediaApplied(cmdId = 255)
        // Invalid protocol bytes are skipped, never written as free text.
        journal.onMediaApplied(cmdId = -1)
        journal.onMediaApplied(cmdId = 256)
        clock.now = 2_000L
        journal.onSessionEnded(session, monoMillis = 2_000L)
        clock.now = 2_100L
        journal.onMediaApplied(cmdId = 9)

        val parsed = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(
            listOf("session_start", "applied", "applied", "applied", "ride_end"),
            parsed.map { it.event },
        )
        val applied = parsed.subList(1, 4)
        assertEquals(listOf("42", "0", "255"), applied.map { it.metric("cmdId") })
        assertEquals(listOf(1_500L, 1_600L, 1_700L), applied.map { it.mono })
        applied.forEach { line ->
            assertEquals("primary", line.device)
            assertEquals("8f14e45fceea167a", line.session)
            assertEquals(listOf("cmdId"), line.metrics.map { it.key })
        }
        val text = sessionJournal.exportText()
        listOf("Плот", "Земфира", "Spotify", "title", "artist", "player").forEach { sentinel ->
            assertEquals(false, text.contains(sentinel), "journal leaked $sentinel")
        }
    }

    @Test
    fun `session journal refuses tap and applied without a session`() {
        val clock = FixedMono(100L)
        val dir: File = Files.createTempDirectory("velo-primary-media-guard").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.PRIMARY, clock, FixedWall())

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
