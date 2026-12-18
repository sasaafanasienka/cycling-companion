package com.velocompanion.primary.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * JVM proof of the E05 media classification (E05-REQ-83, 84): media is the
 * transport category or the media-session extra; everything else belongs to
 * the E04 path.
 */
class PrimaryNotificationRoutingTest {

    @Test
    fun `transport category classifies a notification as media`() {
        assertTrue(NotificationRouting.isMedia(NotificationRouting.CATEGORY_TRANSPORT, false))
        assertEquals(
            NotificationRouting.Destination.MEDIA,
            NotificationRouting.destination(NotificationRouting.CATEGORY_TRANSPORT, false),
        )
    }

    @Test
    fun `the media-session extra classifies a notification as media without the category`() {
        assertTrue(NotificationRouting.isMedia(null, true))
        assertTrue(NotificationRouting.isMedia("msg", true), "the extra is enough on any category")
        assertEquals(
            NotificationRouting.Destination.MEDIA,
            NotificationRouting.destination("msg", true),
        )
    }

    @Test
    fun `ordinary messages calls and missed calls stay on the E04 path`() {
        assertFalse(NotificationRouting.isMedia(null, false))
        assertFalse(NotificationRouting.isMedia("msg", false))
        assertFalse(NotificationRouting.isMedia("call", false))
        assertFalse(NotificationRouting.isMedia("missed_call", false))
        assertEquals(
            NotificationRouting.Destination.E04,
            NotificationRouting.destination("call", false),
        )
        assertEquals(
            NotificationRouting.Destination.E04,
            NotificationRouting.destination(null, false),
        )
    }
}
