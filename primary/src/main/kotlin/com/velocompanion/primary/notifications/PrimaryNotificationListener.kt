package com.velocompanion.primary.notifications

import android.service.notification.NotificationListenerService

/**
 * The primary's notification listener (E04-REQ-01..02, AD-11).
 *
 * Declared in the manifest with `BIND_NOTIFICATION_LISTENER_SERVICE` and a
 * rider-visible label, so the system notification-access list has a real row
 * to toggle. Access is special access, never a runtime permission.
 *
 * This story owns the declaration, the access read and the filter seam; the
 * posted/updated/removed event pipeline and its frames arrive with E04 s02/s03.
 */
class PrimaryNotificationListener : NotificationListenerService()
