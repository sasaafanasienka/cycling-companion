package com.velocompanion.companion.media

import com.velocompanion.companion.ui.theme.VeloTimings
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * JVM proof of the media micro-animation rule (E05-REQ-106, 107): every media
 * transition uses a short token no longer than 240 ms and is zero-duration
 * under reduce motion.
 */
class MediaMotionTest {

    @Test
    fun `reduce motion makes every media transition zero-duration`() {
        assertEquals(0, MediaMotion.durationMs(VeloTimings.MEDIA_STRIP_APPEAR_MS, reduceMotion = true))
        assertEquals(0, MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion = true))
        assertEquals(0, MediaMotion.durationMs(180, reduceMotion = true))
        assertEquals(0, MediaMotion.durationMs(600, reduceMotion = true))
    }

    @Test
    fun `media durations keep their token and never exceed 240 ms`() {
        assertEquals(
            120,
            MediaMotion.durationMs(VeloTimings.MEDIA_STRIP_APPEAR_MS, reduceMotion = false),
        )
        assertEquals(
            120,
            MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion = false),
        )
        assertEquals(240, MediaMotion.MAX_MICRO_ANIMATION_MS)
        assertEquals(240, MediaMotion.durationMs(999, reduceMotion = false))
        assertEquals(0, MediaMotion.durationMs(-5, reduceMotion = false))
        assertTrue(
            VeloTimings.MEDIA_STRIP_APPEAR_MS <= MediaMotion.MAX_MICRO_ANIMATION_MS,
            "E05-REQ-107: the strip appearance token is a micro-animation",
        )
        assertTrue(
            VeloTimings.MEDIA_CONTENT_FADE_MS <= MediaMotion.MAX_MICRO_ANIMATION_MS,
            "E05-REQ-107: in-place content changes are micro-animations",
        )
    }
}
