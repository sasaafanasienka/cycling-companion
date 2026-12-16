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
 * Ring writer of `docs/journal-format-v1.md` (E01-REQ-90/91/102): three 2 MB
 * files, generation order, rotation past the third file and a readable ordered
 * export.
 */
class SessionJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
        override fun nowEpochMillis(): Long = now
    }

    private fun tempDir(): File = Files.createTempDirectory("velo-journal-test").toFile()

    @Test
    fun `ring keeps three files and rotates past the third with ordered export`() {
        val dir = tempDir()
        val mono = FixedMono()
        val journal = SessionJournal(
            directory = dir,
            device = JournalDevice.PRIMARY,
            monoClock = mono,
            wallClock = FixedWall(),
            maxFileBytes = 200L,
            maxFiles = 3,
        )
        repeat(40) { index ->
            mono.now = index * 1_000L
            journal.record(
                session = null,
                event = JournalEvent.LINK_STATE,
                metrics = listOf(JournalMetric("state", "live")),
            )
        }

        val files = journal.files()
        assertEquals(3, files.size, "the ring keeps exactly three files after rotation")
        assertTrue(files.all { it.length() <= 200L }, "each file stays within its 2 MB cap")
        assertEquals(files.map { it.name }, files.map { it.name }.sorted(), "oldest to newest")
        val generations = files.map { it.name.removePrefix("journal-v1-").removeSuffix(".log").toLong() }
        assertEquals(generations.sorted(), generations)
        assertTrue(generations.last() > 3L, "rotation went past the third file")

        val exported = journal.exportText()
        val parsed = exported.lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(exported.count { it == '\n' }, parsed.size, "every line is newline-terminated")
        assertTrue(parsed.zipWithNext().all { (a, b) -> a.mono < b.mono }, "export is ordered oldest to newest")
        assertEquals(39_000L, parsed.last().mono)
        assertEquals("primary", parsed.last().device)
        assertTrue(parsed.all { it.session == null && it.event == "link_state" })

        // A new process (new writer on the same directory) appends to the ring
        // instead of truncating the newest generation.
        val mono2 = FixedMono(40_000L)
        val reopened = SessionJournal(
            directory = dir,
            device = JournalDevice.PRIMARY,
            monoClock = mono2,
            wallClock = FixedWall(),
            maxFileBytes = 200L,
            maxFiles = 3,
        )
        reopened.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "closed")))
        val after = reopened.exportText().lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(40_000L, after.last().mono)
        assertTrue(after.zipWithNext().all { (a, b) -> a.mono <= b.mono })
        assertEquals(3, reopened.files().size)
    }

    @Test
    fun `a second writer appends without losing the first lines`() {
        val dir = tempDir()
        val mono = FixedMono(100L)
        val first = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
        first.record(0x8f14e45fceea167aUL, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "0")))
        mono.now = 200L
        val second = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
        second.record(0x8f14e45fceea167aUL, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "100")))
        val lines = second.exportText().lines().filter { it.isNotBlank() }
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("event=first_frame"))
        assertTrue(lines[1].contains("event=ride_end"))
        assertEquals("companion", JournalFormat.parse(lines[0])?.device)
    }

    @Test
    fun `the explicit mono of a start mark is kept`() {
        val dir = tempDir()
        val journal = SessionJournal(dir, JournalDevice.PRIMARY, FixedMono(999L), FixedWall())
        journal.record(
            session = 0uL,
            event = JournalEvent.SESSION_START,
            monoMillis = 123L,
        )
        val line = assertNotNull(JournalFormat.parse(journal.exportText().trimEnd('\n')))
        assertEquals(123L, line.mono)
        assertEquals("0000000000000000", line.session)
        assertFalse(line.raw.contains("sinceStart"))
    }

    @Test
    fun `the export file writer produces the ordered text under cache`() {
        val dir = tempDir()
        val cache = File(dir, "cache")
        val journal = SessionJournal(File(dir, "journal"), JournalDevice.PRIMARY, FixedMono(10L), FixedWall())
        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
        val exported = assertNotNull(
            JournalExport.writeExport(cache, journal, JournalDevice.PRIMARY, FixedWall()),
        )
        assertTrue(exported.isFile)
        assertTrue(exported.parentFile?.name == JournalExport.EXPORT_DIR)
        assertTrue(exported.name.startsWith("velocompanion-journal-v1-primary-"))
        assertEquals(journal.exportText(), exported.readText(Charsets.UTF_8))
    }

    @Test
    fun `an unusable directory swallows the write`() {
        val dir = tempDir()
        val blocked = File(dir, "not-a-directory")
        blocked.writeText("x")
        val journal = SessionJournal(blocked, JournalDevice.PRIMARY, FixedMono(1L), FixedWall())
        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
        assertEquals("", journal.exportText())
    }

    @Test
    fun `file names use the v1 prefix and six digit generation`() {
        val dir = tempDir()
        val journal = SessionJournal(dir, JournalDevice.PRIMARY, FixedMono(1L), FixedWall())
        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
        assertEquals("journal-v1-000001.log", journal.files().single().name)
    }
}
