package com.velocompanion.companion.link

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Frame-flow watchdog of bug 17: a live link that has delivered frames and
 * then goes silent must be reported, while a quiet ended ride and a link
 * without any frame yet must not.
 */
class FrameFlowWatchdogTest {

    @Test
    fun `a live link that stops delivering frames is stalled after the window`() {
        val watchdog = FrameFlowWatchdog(stallMillis = 10_000L)
        watchdog.onLinkLive(1_000L)
        watchdog.onFrame(2_000L)

        assertFalse(watchdog.isStalled(11_999L))
        assertTrue(watchdog.isStalled(12_000L))
    }

    @Test
    fun `every frame resets the stall clock`() {
        val watchdog = FrameFlowWatchdog(stallMillis = 10_000L)
        watchdog.onLinkLive(0L)
        watchdog.onFrame(1_000L)
        watchdog.onFrame(9_000L)
        assertFalse(watchdog.isStalled(18_999L))
        watchdog.onFrame(19_000L)
        assertFalse(watchdog.isStalled(28_999L))
        assertTrue(watchdog.isStalled(29_000L))
    }

    @Test
    fun `a live link without any frame is not declared stalled`() {
        val watchdog = FrameFlowWatchdog(stallMillis = 10_000L)
        watchdog.onLinkLive(0L)

        assertFalse(watchdog.isStalled(100_000L))
    }

    @Test
    fun `a link down clears the clock and a new link needs a new frame`() {
        val watchdog = FrameFlowWatchdog(stallMillis = 10_000L)
        watchdog.onLinkLive(0L)
        watchdog.onFrame(1_000L)
        watchdog.onLinkDown()
        assertFalse(watchdog.isStalled(1_000_000L))

        watchdog.onLinkLive(2_000_000L)
        assertFalse(watchdog.isStalled(3_000_000L))
        watchdog.onFrame(2_000_001L)
        assertFalse(watchdog.isStalled(2_010_000L))
        assertTrue(watchdog.isStalled(2_010_001L))
    }

    @Test
    fun `a frame while the link is down is ignored`() {
        val watchdog = FrameFlowWatchdog(stallMillis = 10_000L)
        watchdog.onFrame(1_000L)
        watchdog.onLinkLive(2_000L)

        assertFalse(watchdog.isStalled(100_000L))
    }

    @Test
    fun `the stall window must be positive`() {
        assertFailsWith<IllegalArgumentException> { FrameFlowWatchdog(stallMillis = 0L) }
        assertEquals(10_000L, FrameFlowWatchdog.DEFAULT_STALL_MILLIS)
    }
}
