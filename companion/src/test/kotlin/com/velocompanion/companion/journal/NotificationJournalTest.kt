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
 * E04-REQ-122/123/127 on the companion writer: shown/hidden lines are written
 * only inside an adopted ride session, carry the exact fixed metrics and tokens,
 * and can never contain notification content or free text.
 */
class NotificationJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private val session = 0x8f14e45fceea167aUL

    private fun newJournal(clock: FixedMono): Pair<SessionJournal, CompanionJournal> {
        val dir: File = Files.createTempDirectory("velo-companion-notification-journal").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        return sessionJournal to CompanionJournal(sessionJournal, clock)
    }

    @Test
    fun `shown and hidden lines carry the fixed metrics inside the open session`() {
        val clock = FixedMono(1_000L)
        val (sessionJournal, journal) = newJournal(clock)
        // No adopted session id: nothing is written, no invented session.
        journal.onNotificationShown("posted", 7, clock.now)
        journal.onNotificationHidden(7, shownAtMillis = 900L, hiddenAtMillis = 950L, reason = "timer")
        assertEquals("", sessionJournal.exportText())

        journal.onRideSession(session, clock.now)
        clock.now = 1_500L
        journal.onNotificationShown("posted", 7, clock.now)
        clock.now = 1_600L
        journal.onNotificationShown("call", 8, clock.now)
        clock.now = 1_700L
        journal.onNotificationShown("missed_call", 9, clock.now)
        clock.now = 4_600L
        journal.onNotificationHidden(7, shownAtMillis = 1_500L, hiddenAtMillis = 4_500L, reason = "timer")
        // Invalid tokens, ids and non-monotonic hide moments are skipped.
        journal.onNotificationShown("Аня", 10, 4_700L)
        journal.onNotificationShown("posted", -1, 4_700L)
        journal.onNotificationHidden(8, shownAtMillis = 1_600L, hiddenAtMillis = 1_500L, reason = "timer")
        journal.onNotificationHidden(8, shownAtMillis = 1_600L, hiddenAtMillis = 4_700L, reason = "free text")
        journal.onNotificationHidden(9, shownAtMillis = 1_700L, hiddenAtMillis = 4_700L, reason = "Аня")
        clock.now = 5_000L
        journal.onRideControlEnd(clock.now)
        clock.now = 5_100L
        journal.onNotificationShown("posted", 11, clock.now)
        journal.onNotificationHidden(11, shownAtMillis = 5_100L, hiddenAtMillis = 5_200L, reason = "removed")

        val parsed = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(
            listOf("notification_shown", "notification_shown", "notification_shown", "notification_hidden", "ride_end"),
            parsed.map { it.event },
        )
        val shown = parsed.subList(0, 3)
        assertEquals(listOf("posted", "call", "missed_call"), shown.map { it.metric("kind") })
        assertEquals(listOf("7", "8", "9"), shown.map { it.metric("notifId") })
        assertEquals(listOf("1500", "1600", "1700"), shown.map { it.metric("shownAt") })
        assertEquals(listOf(1_500L, 1_600L, 1_700L), shown.map { it.mono })
        shown.forEach { line ->
            assertEquals("companion", line.device)
            assertEquals("8f14e45fceea167a", line.session)
            assertEquals(listOf("kind", "notifId", "shownAt"), line.metrics.map { it.key })
        }
        val hidden = parsed[3]
        assertEquals("companion", hidden.device)
        assertEquals("8f14e45fceea167a", hidden.session)
        assertEquals(4_500L, hidden.mono)
        assertEquals(listOf("notifId", "shownAt", "hiddenAt", "reason"), hidden.metrics.map { it.key })
        assertEquals("7", hidden.metric("notifId"))
        assertEquals("1500", hidden.metric("shownAt"))
        assertEquals("4500", hidden.metric("hiddenAt"))
        assertEquals("timer", hidden.metric("reason"))
        val text = sessionJournal.exportText()
        listOf("Аня", "Secret").forEach { sentinel ->
            assertFalse(text.contains(sentinel, ignoreCase = true), "journal leaked $sentinel")
        }
    }

    @Test
    fun `every hidden reason token is accepted and hiddenAt is the line mono`() {
        val clock = FixedMono(1_000L)
        val (sessionJournal, journal) = newJournal(clock)
        journal.onRideSession(session, 1_000L)
        val reasons = listOf("timer", "swipe", "removed", "preempted")
        reasons.forEachIndexed { index, reason ->
            clock.now = 2_000L + index * 100L
            journal.onNotificationShown("posted", 20 + index, clock.now)
            clock.now = 2_050L + index * 100L
            journal.onNotificationHidden(20 + index, shownAtMillis = 2_000L + index * 100L, reason = reason)
        }
        val hidden = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
            .filter { it.event == "notification_hidden" }
        assertEquals(reasons, hidden.map { it.metric("reason") })
        reasons.forEachIndexed { index, _ ->
            assertEquals(2_050L + index * 100L, hidden[index].mono)
            assertEquals(hidden[index].mono.toString(), hidden[index].metric("hiddenAt"))
        }
    }
}
