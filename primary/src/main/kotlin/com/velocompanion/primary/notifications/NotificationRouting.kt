package com.velocompanion.primary.notifications

/**
 * Pure media/notification routing of the listener (E05-REQ-83..89, ADR-008).
 *
 * One notification is media when its category is `CATEGORY_TRANSPORT` or it
 * carries `EXTRA_MEDIA_SESSION`. Media notifications belong only to the E05
 * media bridge; every other notification keeps the E04 path. The Android
 * predicate lives in `platform/` and delegates here, so the classification and
 * its routing decision are JVM-testable without the framework.
 */
object NotificationRouting {

    /** `Notification.CATEGORY_TRANSPORT` value on the public Android API. */
    const val CATEGORY_TRANSPORT: String = "transport"

    /** Where one notification event belongs. */
    enum class Destination {
        MEDIA,
        E04,
    }

    /** E05-REQ-83: the two public signals, either one is enough. */
    fun isMedia(category: String?, carriesMediaSession: Boolean): Boolean =
        category == CATEGORY_TRANSPORT || carriesMediaSession

    /** E05-REQ-84: a media notification goes only to the media bridge. */
    fun destination(category: String?, carriesMediaSession: Boolean): Destination =
        if (isMedia(category, carriesMediaSession)) Destination.MEDIA else Destination.E04
}
