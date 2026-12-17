package com.velocompanion.primary.platform

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.velocompanion.primary.notifications.PrimaryNotificationListener

/**
 * Special access of the primary notification listener (E04-REQ-05..07,
 * E04-REQ-11, AD-11, INV-5).
 *
 * Notification-listener access is not a runtime permission: it lives in the
 * system settings screen `ACTION_NOTIFICATION_LISTENER_SETTINGS`, and the app
 * re-reads the enabled listener list when the rider returns. The Android
 * implementation stays inside `platform/`.
 */
interface NotificationListenerAccess {
    /** `true` when this app's listener is in the system's enabled listener list. */
    fun isEnabled(): Boolean
}

class AndroidNotificationListenerAccess(private val context: Context) : NotificationListenerAccess {

    override fun isEnabled(): Boolean {
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, ENABLED_NOTIFICATION_LISTENERS)
        }.getOrNull() ?: return false
        if (enabled.isBlank()) return false
        val own = ComponentName(context, PrimaryNotificationListener::class.java)
        return enabled.split(':').any { flattened ->
            flattened.isNotBlank() &&
                runCatching { ComponentName.unflattenFromString(flattened) == own }
                    .getOrDefault(false)
        }
    }

    private companion object {
        /** System secure setting whose colon-separated value lists enabled listeners. */
        const val ENABLED_NOTIFICATION_LISTENERS: String = "enabled_notification_listeners"
    }
}
