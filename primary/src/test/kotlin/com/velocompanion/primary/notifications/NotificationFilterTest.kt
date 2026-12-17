package com.velocompanion.primary.notifications

import com.velocompanion.protocol.payload.NotificationEvent
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Filter rules of E04 (E04-REQ-12..28, E04-REQ-38): exactly three filters,
 * default all apps, calls/missed always passing, calls-only, favourites by
 * trimmed case-insensitive sender, and the empty-favourites rule.
 */
class NotificationFilterTest {

    @Test
    fun `exactly three filters with the rider labels and verdict values`() {
        assertEquals(
            listOf("Все приложения", "Только звонки", "Избранные"),
            NotificationFilter.entries.map { it.label },
        )
        assertEquals(listOf(1, 2, 3), NotificationFilter.entries.map { it.verdict })
        assertEquals(3, NotificationFilter.entries.size)
    }

    @Test
    fun `all apps is the default and an unknown stored value falls back to it`() {
        assertEquals(NotificationFilter.ALL_APPS, NotificationSettings().filter)
        assertEquals(NotificationFilter.ALL_APPS, NotificationFilter.fromWire(null))
        assertEquals(NotificationFilter.ALL_APPS, NotificationFilter.fromWire("bogus"))
        NotificationFilter.entries.forEach { filter ->
            assertEquals(filter, NotificationFilter.fromWire(filter.wire))
        }
    }

    @Test
    fun `calls and missed calls pass every filter even with an empty favourites list`() {
        NotificationFilter.entries.forEach { filter ->
            listOf(NotificationEvent.CALL, NotificationEvent.MISSED_CALL).forEach { event ->
                assertTrue(
                    NotificationFilterRules.allowsPosted(filter, event, sender = "", favourites = emptyList()),
                    "filter=$filter event=$event",
                )
            }
        }
    }

    @Test
    fun `all apps passes every message`() {
        assertTrue(
            NotificationFilterRules.allowsPosted(
                filter = NotificationFilter.ALL_APPS,
                event = NotificationEvent.POSTED,
                sender = "Магазин",
                favourites = emptyList(),
            ),
        )
    }

    @Test
    fun `calls only drops a message even when the sender is a favourite`() {
        assertFalse(
            NotificationFilterRules.allowsPosted(
                filter = NotificationFilter.CALLS_ONLY,
                event = NotificationEvent.POSTED,
                sender = "Мама",
                favourites = listOf("Мама"),
            ),
        )
        assertTrue(
            NotificationFilterRules.allowsPosted(
                filter = NotificationFilter.CALLS_ONLY,
                event = NotificationEvent.CALL,
                sender = "Мама",
                favourites = emptyList(),
            ),
        )
    }

    @Test
    fun `favourites pass a trimmed case-insensitive match and drop other senders`() {
        val favourites = listOf(" Мама ", "Работа")
        assertTrue(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.POSTED,
                "мама ",
                favourites,
            ),
        )
        assertTrue(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.POSTED,
                "  РАБОТА",
                favourites,
            ),
        )
        assertFalse(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.POSTED,
                "Магазин",
                favourites,
            ),
        )
    }

    @Test
    fun `a group chat matches by the conversation name carried in the sender`() {
        assertTrue(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.POSTED,
                sender = "Семья",
                favourites = listOf("семья"),
            ),
        )
        assertFalse(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.POSTED,
                sender = "Семья",
                favourites = listOf("Аня"),
            ),
        )
    }

    @Test
    fun `an empty favourites list passes only calls and missed calls`() {
        listOf(NotificationFilter.FAVOURITES).forEach { filter ->
            assertFalse(
                NotificationFilterRules.allowsPosted(
                    filter,
                    NotificationEvent.POSTED,
                    "Мама",
                    emptyList(),
                ),
            )
        }
        assertTrue(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.CALL,
                "Мама",
                emptyList(),
            ),
        )
        assertTrue(
            NotificationFilterRules.allowsPosted(
                NotificationFilter.FAVOURITES,
                NotificationEvent.MISSED_CALL,
                "Мама",
                emptyList(),
            ),
        )
    }

    @Test
    fun `blank sender or blank entries never match`() {
        assertFalse(NotificationFilterRules.matchesFavourite("", listOf("Мама")))
        assertFalse(NotificationFilterRules.matchesFavourite("   ", listOf("Мама")))
        assertFalse(NotificationFilterRules.matchesFavourite("Мама", listOf("", "   ")))
        assertTrue(NotificationFilterRules.matchesFavourite("Мама", listOf(" мама ")))
    }
}
