package com.velocompanion.companion.media

/**
 * Timing decision for the E05 media micro-animations (E05-REQ-106, 107).
 *
 * The UI passes one of the short media tokens; with reduce motion every media
 * transition is zero-duration, and no media transition may exceed 240 ms.
 * Pure so the JVM can prove the rule without Compose or a device.
 */
object MediaMotion {

    /** E05-REQ-107: media micro-animations complete within 240 ms. */
    const val MAX_MICRO_ANIMATION_MS: Int = 240

    fun durationMs(baseMs: Int, reduceMotion: Boolean): Int =
        if (reduceMotion) 0 else baseMs.coerceIn(0, MAX_MICRO_ANIMATION_MS)
}
