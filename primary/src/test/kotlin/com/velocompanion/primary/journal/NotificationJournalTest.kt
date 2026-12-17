package com.velocompanion.primary.journal

import com.velocompanion.primary.notifications.CallSignalFacts
import com.velocompanion.primary.notifications.NotificationFilter
import com.velocompanion.primary.notifications.NotificationFilterEngine
import com.velocompanion.primary.notifications.NotificationSettings
import com.velocompanion.primary.notifications.PrimaryNotificationPipeline
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.WallClock
import java.io.File
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

/**
 * E04-REQ-121/127 end to end on the primary writer: the real notification
 * pipeline hands the fixed kind token and local notifId to `PrimaryJournal`;
 * the line carries `kind`, `notifId` and `postedAt` only. Notification text and
 * sender never reach the line.
 */
class NotificationJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    @Test
    fun `pipeline writes notification_posted with fixed metadata and no notification content`() {
        val dir: File = Files.createTempDirectory("velo-primary-notification-journal").toFile()
        val clock = FixedMono(1_000L)
        val sessionJournal = SessionJournal(dir, JournalDevice.PRIMARY, clock, FixedWall())
        val journal = PrimaryJournal(sessionJournal, clock)
        val session = 0x8f14e45fceea167aUL
        journal.onSessionStarted(session, monoMillis = 1_000L)
        var filtered = 0
        val engine = NotificationFilterEngine(
            settings = { NotificationSettings(NotificationFilter.ALL_APPS, emptyList()) },
            onFiltered = { filtered++ },
        )
        val pipeline = PrimaryNotificationPipeline(
            filter = engine::onNotification,
            nextSeq = { 0 },
            send = { },
            packageDigest = { 0 },
            onNotificationPosted = { kind, notifId -> journal.onNotificationPosted(kind, notifId) },
        )

        clock.now = 1_500L
        pipeline.onPosted("k", "com.example.chat", "SecretContact", "Meet at 55.7558N", { null })
        clock.now = 1_600L
        // An update of the same key sends `updated`: no notification_posted line.
        pipeline.onPosted("k", "com.example.chat", "SecretContact", "Updated secret", { null })
        clock.now = 1_700L
        pipeline.onPosted(
            "call",
            "com.example.dialer",
            "SecretContact",
            "",
            { null },
            CallSignalFacts(category = "call", modeRingtone = true),
        )
        clock.now = 1_800L
        pipeline.onPosted(
            "missed",
            "com.example.dialer",
            "SecretContact",
            "",
            { null },
            CallSignalFacts(category = "missed_call"),
        )
        pipeline.onRemoved("k")
        journal.onSessionEnded(session, 2_000L)

        val text = sessionJournal.exportText()
        val parsed = text.lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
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
        assertEquals(listOf("1", "2", "3"), notifications.map { it.metric("notifId") })
        assertEquals(listOf("1500", "1700", "1800"), notifications.map { it.metric("postedAt") })
        assertEquals(listOf(1_500L, 1_700L, 1_800L), notifications.map { it.mono })
        notifications.forEach { line ->
            assertEquals("8f14e45fceea167a", line.session)
            assertEquals(listOf("kind", "notifId", "postedAt"), line.metrics.map { it.key })
        }
        assertEquals(0, filtered)
        listOf("SecretContact", "Meet at", "55.7558", "Updated secret", "com.example.chat").forEach { sentinel ->
            assertFalse(text.contains(sentinel, ignoreCase = true), "journal leaked $sentinel")
        }
    }

    @Test
    fun `notification_posted is not written without an open ride session`() {
        val dir: File = Files.createTempDirectory("velo-primary-notification-outside").toFile()
        val clock = FixedMono(100L)
        val sessionJournal = SessionJournal(dir, JournalDevice.PRIMARY, clock, FixedWall())
        val journal = PrimaryJournal(sessionJournal, clock)
        val engine = NotificationFilterEngine(
            settings = { NotificationSettings() },
            onFiltered = { },
        )
        val pipeline = PrimaryNotificationPipeline(
            filter = engine::onNotification,
            nextSeq = { 0 },
            send = { },
            packageDigest = { 0 },
            onNotificationPosted = { kind, notifId -> journal.onNotificationPosted(kind, notifId) },
        )

        pipeline.onPosted("k", "pkg", "Аня", "Привет", { null })

        assertEquals("", sessionJournal.exportText())
    }
}
