package com.velocompanion.primary.notifications

import com.velocompanion.primary.journal.JournalDevice
import com.velocompanion.primary.journal.JournalFormat
import com.velocompanion.primary.journal.ParsedJournalLine
import com.velocompanion.primary.journal.PrimaryJournal
import com.velocompanion.primary.journal.SessionJournal
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.WallClock
import com.velocompanion.protocol.payload.NotificationEvent
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Filter-before-send seam of the primary (E04-REQ-25..36, E04-REQ-38, AD-9):
 * calls pass every filter, rejection is never sent and writes one cumulative
 * `filtered` line, filter changes are not retroactive and the decision sticks
 * for updates and removals of the same `notifId`.
 */
class NotificationFilterEngineTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private fun newJournal(): Triple<SessionJournal, PrimaryJournal, FixedMono> {
        val dir = Files.createTempDirectory("velo-filter").toFile()
        val mono = FixedMono()
        val session = SessionJournal(dir, JournalDevice.PRIMARY, mono, FixedWall())
        return Triple(session, PrimaryJournal(session, mono), mono)
    }

    private fun lines(session: SessionJournal): List<ParsedJournalLine> =
        session.exportText().lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }

    @Test
    fun `calls and missed calls pass every filter and carry the active verdict`() {
        val (session, journal, _) = newJournal()
        journal.onSessionStarted(1uL, 1L)
        var settings = NotificationSettings()
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        NotificationFilter.entries.forEachIndexed { index, filter ->
            settings = NotificationSettings(filter)
            assertEquals(
                NotificationFilterResult.Send(filter.verdict),
                engine.onNotification(NotificationEvent.CALL, 100 + index, ""),
                "call under $filter",
            )
            assertEquals(
                NotificationFilterResult.Send(filter.verdict),
                engine.onNotification(NotificationEvent.MISSED_CALL, 200 + index, ""),
                "missed call under $filter",
            )
        }
        assertTrue(lines(session).none { it.event == "filtered" })
    }

    @Test
    fun `all apps sends a message with verdict one`() {
        val (_, journal, _) = newJournal()
        journal.onSessionStarted(1uL, 1L)
        val engine = NotificationFilterEngine({ NotificationSettings() }, { journal.onFiltered(10L) })

        assertEquals(
            NotificationFilterResult.Send(1),
            engine.onNotification(NotificationEvent.POSTED, 10, "Магазин"),
        )
    }

    @Test
    fun `calls only rejects a message and writes one cumulative filtered line without content`() {
        val (session, journal, _) = newJournal()
        val id = 0x8f14e45fceea167aUL
        journal.onSessionStarted(id, 1L)
        var settings = NotificationSettings(NotificationFilter.CALLS_ONLY)
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        assertEquals(
            NotificationFilterResult.Filtered,
            engine.onNotification(NotificationEvent.POSTED, 10, "Мама"),
        )
        assertEquals(
            NotificationFilterResult.Filtered,
            engine.onNotification(NotificationEvent.POSTED, 11, "Работа"),
        )

        val filtered = lines(session).filter { it.event == "filtered" }
        assertEquals(2, filtered.size)
        assertEquals(listOf("1", "2"), filtered.map { it.metric("count") })
        assertTrue(filtered.all { it.session == "8f14e45fceea167a" })
        assertTrue(
            filtered.all { line -> line.metrics.map { it.key } == listOf("count") },
            "the filtered line carries only the cumulative count",
        )
        assertTrue(filtered.none { it.raw.contains("Мама") || it.raw.contains("Работа") })
    }

    @Test
    fun `favourites pass trimmed case-insensitive senders and reject others`() {
        val (session, journal, _) = newJournal()
        journal.onSessionStarted(1uL, 1L)
        var settings = NotificationSettings(
            filter = NotificationFilter.FAVOURITES,
            favourites = listOf(" Мама ", "Семья"),
        )
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        assertEquals(
            NotificationFilterResult.Send(3),
            engine.onNotification(NotificationEvent.POSTED, 1, "мама "),
        )
        assertEquals(
            NotificationFilterResult.Send(3),
            engine.onNotification(NotificationEvent.POSTED, 2, "  СЕМЬЯ  "),
        )
        assertEquals(
            NotificationFilterResult.Filtered,
            engine.onNotification(NotificationEvent.POSTED, 3, "Магазин"),
        )
        val filtered = lines(session).filter { it.event == "filtered" }
        assertEquals(listOf("1"), filtered.map { it.metric("count") })
    }

    @Test
    fun `a filter change applies only to later notifications and never re-decides prior ids`() {
        val (session, journal, _) = newJournal()
        journal.onSessionStarted(1uL, 1L)
        var settings = NotificationSettings(NotificationFilter.ALL_APPS)
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        assertEquals(NotificationFilterResult.Send(1), engine.onNotification(NotificationEvent.POSTED, 1, "Аня"))

        settings = settings.copy(filter = NotificationFilter.CALLS_ONLY)
        assertEquals(NotificationFilterResult.Filtered, engine.onNotification(NotificationEvent.POSTED, 2, "Аня"))

        // The already sent notification keeps its posted allow decision and its
        // later update/removal still go out, carrying the new active verdict so
        // the companion row shows the new value on the next frame; the filtered
        // one never sends update/removal.
        assertEquals(NotificationFilterResult.Send(2), engine.onNotification(NotificationEvent.UPDATED, 1, "Аня"))
        assertEquals(NotificationFilterResult.Ignored, engine.onNotification(NotificationEvent.UPDATED, 2, "Аня"))
        assertEquals(NotificationFilterResult.Send(2), engine.onNotification(NotificationEvent.REMOVED, 1, "Аня"))
        assertEquals(NotificationFilterResult.Ignored, engine.onNotification(NotificationEvent.REMOVED, 2, "Аня"))

        val filtered = lines(session).filter { it.event == "filtered" }
        assertEquals(listOf("1"), filtered.map { it.metric("count") })
    }

    @Test
    fun `a rejected notification counts once even when updates and removals arrive`() {
        val (session, journal, _) = newJournal()
        journal.onSessionStarted(1uL, 1L)
        var settings = NotificationSettings(NotificationFilter.CALLS_ONLY)
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        assertEquals(NotificationFilterResult.Filtered, engine.onNotification(NotificationEvent.POSTED, 5, "Аня"))
        assertEquals(NotificationFilterResult.Ignored, engine.onNotification(NotificationEvent.UPDATED, 5, "Аня"))
        assertEquals(NotificationFilterResult.Ignored, engine.onNotification(NotificationEvent.REMOVED, 5, "Аня"))

        val filtered = lines(session).filter { it.event == "filtered" }
        assertEquals(listOf("1"), filtered.map { it.metric("count") })
    }

    @Test
    fun `removed for an unknown notifId carries the current verdict without a filtered count`() {
        val (session, journal, _) = newJournal()
        journal.onSessionStarted(1uL, 1L)
        var settings = NotificationSettings(NotificationFilter.CALLS_ONLY)
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        assertEquals(NotificationFilterResult.Send(2), engine.onNotification(NotificationEvent.REMOVED, 99, ""))
        assertTrue(lines(session).none { it.event == "filtered" })
    }

    @Test
    fun `filtered count resets with a new ride session and outside a ride carries session none`() {
        val (session, journal, _) = newJournal()
        var settings = NotificationSettings(NotificationFilter.CALLS_ONLY)
        val engine = NotificationFilterEngine({ settings }, { journal.onFiltered(10L) })

        assertEquals(NotificationFilterResult.Filtered, engine.onNotification(NotificationEvent.POSTED, 1, "Аня"))
        val outside = lines(session).single()
        assertEquals("filtered", outside.event)
        assertEquals(null, outside.session)
        assertEquals("1", outside.metric("count"))

        journal.onSessionStarted(0x8f14e45fceea167aUL, 1L)
        assertEquals(NotificationFilterResult.Filtered, engine.onNotification(NotificationEvent.POSTED, 2, "Аня"))
        journal.onSessionEnded(0x8f14e45fceea167aUL, 2L)
        journal.onSessionStarted(0x0000000000000002UL, 3L)
        assertEquals(NotificationFilterResult.Filtered, engine.onNotification(NotificationEvent.POSTED, 3, "Аня"))

        val filtered = lines(session).filter { it.event == "filtered" }
        assertEquals(listOf("1", "1", "1"), filtered.map { it.metric("count") })
        assertEquals(
            listOf(null, "8f14e45fceea167a", "0000000000000002"),
            filtered.map { it.session },
        )
    }
}
