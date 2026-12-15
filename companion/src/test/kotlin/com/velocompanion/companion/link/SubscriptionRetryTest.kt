package com.velocompanion.companion.link

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The automatic frame-subscription retry after identity (INV-5).
 *
 * The Android transport cannot run on the JVM, so the schedule it follows is a
 * value: the four attempts at 500 ms, 1.5 s, 3.5 s and 6.5 s, the 8 s window and
 * the three stop conditions (a subscription, a lost link, a missing bond) are
 * checked here with a virtual clock.
 */
class SubscriptionRetryTest {

    @Test
    fun `four attempts follow the backoff and then stop inside the window`() {
        val retry = SubscriptionRetry()
        retry.start(nowMillis = 1_000)

        // 500 ms after the start: not yet.
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 1_499, live = true, bonded = true, subscribed = false),
        )
        assertEquals(0, retry.attempts)

        assertEquals(
            SubscriptionRetry.Step.Write,
            retry.step(nowMillis = 1_500, live = true, bonded = true, subscribed = false),
        )
        assertEquals(1, retry.attempts)

        // The next interval is 1 s: 2.5 s from the start.
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 2_499, live = true, bonded = true, subscribed = false),
        )
        assertEquals(
            SubscriptionRetry.Step.Write,
            retry.step(nowMillis = 2_500, live = true, bonded = true, subscribed = false),
        )
        assertEquals(2, retry.attempts)

        // 2 s after the second attempt: 4.5 s from the start.
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 4_499, live = true, bonded = true, subscribed = false),
        )
        assertEquals(
            SubscriptionRetry.Step.Write,
            retry.step(nowMillis = 4_500, live = true, bonded = true, subscribed = false),
        )
        assertEquals(3, retry.attempts)

        // 3 s after the third attempt: 7.5 s from the start.
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 7_499, live = true, bonded = true, subscribed = false),
        )
        assertEquals(
            SubscriptionRetry.Step.Write,
            retry.step(nowMillis = 7_500, live = true, bonded = true, subscribed = false),
        )
        assertEquals(4, retry.attempts)

        // No fifth write: the budget is spent.
        assertEquals(
            SubscriptionRetry.Step.Exhausted,
            retry.step(nowMillis = 7_600, live = true, bonded = true, subscribed = false),
        )
        assertTrue(retry.isExhausted)
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 9_000, live = true, bonded = true, subscribed = false),
        )
    }

    @Test
    fun `a subscription stops the schedule`() {
        val retry = SubscriptionRetry()
        retry.start(nowMillis = 0)
        assertEquals(
            SubscriptionRetry.Step.Write,
            retry.step(nowMillis = 500, live = true, bonded = true, subscribed = false),
        )

        retry.onSubscribed()

        assertTrue(retry.isFinished)
        assertFalse(retry.isActive)
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 1_500, live = true, bonded = true, subscribed = false),
        )
        assertEquals(1, retry.attempts)
    }

    @Test
    fun `a lost link stops the schedule`() {
        val retry = SubscriptionRetry()
        retry.start(nowMillis = 0)

        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 500, live = false, bonded = true, subscribed = false),
        )

        assertTrue(retry.isFinished)
        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 1_500, live = true, bonded = true, subscribed = false),
        )
        assertEquals(0, retry.attempts)
    }

    @Test
    fun `without a bond the schedule never writes`() {
        val retry = SubscriptionRetry()
        retry.start(nowMillis = 0)

        listOf(500L, 1_500L, 3_500L, 6_500L).forEach { now ->
            assertEquals(
                SubscriptionRetry.Step.Wait,
                retry.step(nowMillis = now, live = true, bonded = false, subscribed = false),
            )
        }

        assertEquals(0, retry.attempts)
        assertEquals(
            SubscriptionRetry.Step.Exhausted,
            retry.step(nowMillis = 8_000, live = true, bonded = false, subscribed = false),
        )
        assertTrue(retry.isExhausted)
    }

    @Test
    fun `a bond that arrives late still allows the first attempt`() {
        val retry = SubscriptionRetry()
        retry.start(nowMillis = 0)

        assertEquals(
            SubscriptionRetry.Step.Wait,
            retry.step(nowMillis = 500, live = true, bonded = false, subscribed = false),
        )
        assertEquals(0, retry.attempts, "a missing bond did not spend the attempt")

        assertEquals(
            SubscriptionRetry.Step.Write,
            retry.step(nowMillis = 600, live = true, bonded = true, subscribed = false),
        )
        assertEquals(1, retry.attempts)
    }
}
