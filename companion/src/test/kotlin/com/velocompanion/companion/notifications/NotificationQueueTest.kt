package com.velocompanion.companion.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The pure notification queue (E04-REQ-73, 79..89, 92): one visible card, five
 * waiting, oldest waiting dropped, updates in place, removals, FIFO next.
 */
class NotificationQueueTest {

    @Test
    fun `the first card is visible and a new card waits without replacing it`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        queue.onPosted(card(2))

        assertEquals(1, queue.visible?.notifId)
        assertEquals(listOf(2), queue.waitingCards.map { it.notifId })
        assertEquals(1, queue.waitingCount)
    }

    @Test
    fun `at most five cards wait and the oldest waiting card is dropped`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        (2..8).forEach { queue.onPosted(card(it)) }

        assertEquals(1, queue.visible?.notifId)
        assertEquals(5, queue.waitingCount)
        assertEquals(listOf(4, 5, 6, 7, 8), queue.waitingCards.map { it.notifId })
    }

    @Test
    fun `updated replaces the visible card and a waiting card in place`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        queue.onPosted(card(2))

        queue.onUpdated(card(1).copy(text = "new"))
        queue.onUpdated(card(2).copy(text = "newer"))

        assertEquals("new", queue.visible?.text)
        assertEquals("newer", queue.waitingCards.single().text)
        assertEquals(1, queue.waitingCount)
    }

    @Test
    fun `removed visible is reported and removed waiting is dropped silently`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        queue.onPosted(card(2))

        assertTrue(queue.remove(1), "visible removal must trigger the stage dismiss")
        assertNull(queue.visible)
        assertFalse(queue.remove(2), "waiting removal does not touch the stage")
        assertEquals(0, queue.waitingCount)
        assertFalse(queue.remove(99), "unknown id is ignored")
    }

    @Test
    fun `the next waiting card is taken only after the visible card is gone`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        queue.onPosted(card(2))
        queue.onPosted(card(3))

        assertNull(queue.takeNext(), "the visible card is still on stage")
        assertTrue(queue.dismissVisible())
        assertEquals(2, queue.takeNext()?.notifId)
        assertEquals(2, queue.visible?.notifId)
        assertEquals(listOf(3), queue.waitingCards.map { it.notifId })
    }

    @Test
    fun `a new card during the transition joins the waiting tail`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        queue.onPosted(card(2))
        assertTrue(queue.dismissVisible())

        queue.onPosted(card(3))
        assertNull(queue.visible, "no card may appear before the stage is free")
        assertEquals(listOf(2, 3), queue.waitingCards.map { it.notifId })
        assertEquals(2, queue.takeNext()?.notifId)
    }

    @Test
    fun `updated for an unknown id is treated as a new card`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))

        queue.onUpdated(card(2).copy(text = "late"))

        assertEquals(1, queue.visible?.notifId)
        assertEquals(listOf(2), queue.waitingCards.map { it.notifId })
        assertEquals("late", queue.waitingCards.single().text)
    }

    @Test
    fun `clear removes the visible and all waiting cards`() {
        val queue = NotificationQueue()
        queue.onPosted(card(1))
        queue.onPosted(card(2))

        queue.clear()

        assertNull(queue.visible)
        assertEquals(0, queue.waitingCount)
    }

    private fun card(id: Int): NotificationCard = NotificationCard(
        notifId = id,
        iconId = id,
        sender = "s$id",
        text = "t$id",
    )
}
