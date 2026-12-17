package com.velocompanion.companion.notifications

/**
 * Swipe dismissal threshold (E04-REQ-90, EXPERIENCE.md#notification-queue):
 * a left drag of at least 72dp or a leftward velocity of at least 700dp/s.
 * Left is negative in the Compose drag/velocity coordinates.
 */
object NotificationSwipeRule {

    const val DISTANCE_DP: Float = 72f
    const val VELOCITY_DP_PER_SECOND: Float = 700f

    fun dismisses(horizontalDragDp: Float, horizontalVelocityDpPerSecond: Float): Boolean =
        horizontalDragDp <= -DISTANCE_DP ||
            horizontalVelocityDpPerSecond <= -VELOCITY_DP_PER_SECOND
}
