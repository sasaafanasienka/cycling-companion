package com.velocompanion.companion.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The swipe rule of E04-REQ-90: left past 72dp or 700dp/s; right never.
 */
class NotificationSwipeRuleTest {

    @Test
    fun `a left drag of at least 72dp dismisses`() {
        assertTrue(NotificationSwipeRule.dismisses(-72f, 0f))
        assertTrue(NotificationSwipeRule.dismisses(-80f, 0f))
        assertFalse(NotificationSwipeRule.dismisses(-71.9f, 0f))
    }

    @Test
    fun `a left velocity of at least 700dp per second dismisses`() {
        assertTrue(NotificationSwipeRule.dismisses(-10f, -700f))
        assertTrue(NotificationSwipeRule.dismisses(0f, -900f))
        assertFalse(NotificationSwipeRule.dismisses(-10f, -699f))
    }

    @Test
    fun `a rightward drag or velocity never dismisses`() {
        assertFalse(NotificationSwipeRule.dismisses(200f, 2_000f))
        assertFalse(NotificationSwipeRule.dismisses(0f, 0f))
        assertEquals(72f, NotificationSwipeRule.DISTANCE_DP)
        assertEquals(700f, NotificationSwipeRule.VELOCITY_DP_PER_SECOND)
    }
}
