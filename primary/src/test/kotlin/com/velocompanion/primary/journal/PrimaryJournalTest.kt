package com.velocompanion.primary.journal

import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.WallClock
import java.io.File
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Primary-side journal lifecycle (E01-REQ-93/94/95/103, ADR-015): one
 * `session_start` per new id, one `ride_end`, manual `reconnect`, drop counts,
 * and link-level lines with `session=none`.
 */
class PrimaryJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
        override fun nowEpochMillis(): Long = now
    }

    private fun newJournal(): Pair<SessionJournal, PrimaryJournal> {
        val dir: File = Files.createTempDirectory("velo-primary-journal").toFile()
        val mono = FixedMono()
        val journal = SessionJournal(dir, JournalDevice.PRIMARY, mono, FixedWall())
        return journal to PrimaryJournal(journal, mono)
    }

    private fun lines(journal: SessionJournal): List<ParsedJournalLine> =
        journal.exportText().lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }

    @Test
    fun `session start reconnect counters and ride end share the primary id`() {
        val (session, journal) = newJournal()
        val id = 0x8f14e45fceea167aUL

        journal.onSessionStarted(id, monoMillis = 1_000L)
        journal.onSessionStarted(id, monoMillis = 1_001L) // duplicate start is a no-op
        journal.onManualReconnect(1_500L)
        journal.onDrop(DropKind.UNKNOWN_TYPE, 1_600L)
        journal.onDrop(DropKind.UNKNOWN_TYPE, 1_601L)
        journal.onLinkState("lost", "link_error", 1_700L)
        journal.onSessionEnded(id, 2_000L)
        journal.onSessionEnded(id, 2_100L) // already closed

        val parsed = lines(session)
        assertEquals(6, parsed.size)
        assertEquals("session_start", parsed[0].event)
        assertEquals("8f14e45fceea167a", parsed[0].session)
        assertEquals(1_000L, parsed[0].mono)
        assertTrue(parsed[0].metrics.isEmpty())
        assertEquals("reconnect", parsed[1].event)
        assertEquals("500", parsed[1].metric("sinceStart"))
        assertEquals("8f14e45fceea167a", parsed[1].session)
        assertEquals(listOf("unknown_type", "unknown_type"), parsed.subList(2, 4).map { it.event })
        assertEquals(listOf("1", "2"), parsed.subList(2, 4).map { it.metric("count") })
        assertEquals("link_state", parsed[4].event)
        assertEquals("lost", parsed[4].metric("state"))
        assertEquals("link_error", parsed[4].metric("reason"))
        assertEquals("ride_end", parsed[5].event)
        assertEquals("8f14e45fceea167a", parsed[5].session)
        assertEquals("1000", parsed[5].metric("sinceStart"))
        assertTrue(parsed.all { it.device == "primary" })
    }

    @Test
    fun `outside a ride lines carry session none and manual reconnect writes nothing`() {
        val (session, journal) = newJournal()
        journal.onLinkState("idle", monoMillis = 10L)
        journal.onDrop(DropKind.BAD_VERSION, 20L)
        journal.onDrop(DropKind.BAD_VERSION, 21L)
        journal.onManualReconnect(30L)
        val parsed = lines(session)
        assertEquals(3, parsed.size)
        assertTrue(parsed.all { it.session == null })
        assertEquals(listOf("1", "2"), parsed.filter { it.event == "bad_version" }.map { it.metric("count") })
        assertNull(journal.sessionId)
    }

    @Test
    fun `notification posted is session scoped and keeps only fixed tokens`() {
        val (session, journal) = newJournal()
        // Outside any open ride no notification line is written.
        journal.onNotificationPosted("posted", 7, 900L)
        assertTrue(lines(session).isEmpty())

        val id = 0x8f14e45fceea167aUL
        journal.onSessionStarted(id, 1_000L)
        journal.onNotificationPosted("posted", 7, 1_500L)
        journal.onNotificationPosted("call", 8, 1_600L)
        journal.onNotificationPosted("missed_call", 9, 1_700L)
        // E04-REQ-121 names only posted/missed_call/call; updates and free
        // text are rejected before a line is built.
        journal.onNotificationPosted("updated", 10, 1_800L)
        journal.onNotificationPosted("Аня", 11, 1_900L)
        journal.onNotificationPosted("posted", -1, 2_000L)
        journal.onNotificationPosted("posted", 12, -5L)
        journal.onSessionEnded(id, 3_000L)
        journal.onNotificationPosted("posted", 13, 3_100L)

        val parsed = lines(session)
        assertEquals(
            listOf(
                "session_start",
                "notification_posted",
                "notification_posted",
                "notification_posted",
                "ride_end",
            ),
            parsed.map { it.event },
        )
        val notifications = parsed.subList(1, 4)
        assertEquals(listOf("posted", "call", "missed_call"), notifications.map { it.metric("kind") })
        assertEquals(listOf("7", "8", "9"), notifications.map { it.metric("notifId") })
        assertEquals(listOf("1500", "1600", "1700"), notifications.map { it.metric("postedAt") })
        assertEquals(listOf(1_500L, 1_600L, 1_700L), notifications.map { it.mono })
        notifications.forEach { line ->
            assertEquals("primary", line.device)
            assertEquals("8f14e45fceea167a", line.session)
            assertEquals(listOf("kind", "notifId", "postedAt"), line.metrics.map { it.key })
        }
    }

    @Test
    fun `primary journal merges with the companion file by the same session id`() {
        val (session, journal) = newJournal()
        val id = 0x8f14e45fceea167aUL
        journal.onSessionStarted(id, 1_000L)
        journal.onManualReconnect(1_500L)
        journal.onSessionEnded(id, 5_000L)

        val companionText = listOf(
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 800L,
                device = JournalDevice.COMPANION,
                session = id,
                event = JournalEvent.TIME_SYNC,
                metrics = listOf(JournalMetric("offset", "300"), JournalMetric("rtt", "9")),
            ),
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 900L,
                device = JournalDevice.COMPANION,
                session = id,
                event = JournalEvent.FIRST_FRAME,
                metrics = listOf(JournalMetric("sinceStart", "800")),
            ),
        ).joinToString("\n") + "\n"

        val result = JournalMeasure.measure(session.exportText(), companionText)
        assertEquals(1, result.okr1.rides)
        assertEquals(0, result.okr1.ridesWithoutManualReconnect)
        assertEquals(1, result.okr4.sessionsMeasured)
        // (900 + 300) - 1000 = 200 ms
        assertEquals(listOf(200L), result.okr4.gapsMillis)
        assertEquals("8f14e45fceea167a", result.merged.offsets.keys.single())
    }

    @Test
    fun `a new session resets the drop count and opens only with its own id`() {
        val (session, journal) = newJournal()
        journal.onSessionStarted(1uL, 0L)
        journal.onDrop(DropKind.FRAGMENT_TIMEOUT, 1L)
        journal.onSessionEnded(1uL, 2L)
        journal.onSessionStarted(2uL, 10L)
        journal.onDrop(DropKind.FRAGMENT_TIMEOUT, 11L)
        journal.onSessionEnded(2uL, 12L)

        val parsed = lines(session)
        assertEquals(
            listOf("session_start", "fragment_timeout", "ride_end", "session_start", "fragment_timeout", "ride_end"),
            parsed.map { it.event },
        )
        assertEquals(
            listOf(
                "0000000000000001",
                "0000000000000001",
                "0000000000000001",
                "0000000000000002",
                "0000000000000002",
                "0000000000000002",
            ),
            parsed.map { it.session },
        )
        val drops = parsed.filter { it.event == "fragment_timeout" }
        assertEquals(listOf("1", "1"), drops.map { it.metric("count") })
    }
}
