package com.velocompanion.primary.platform

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.session.MediaSession
import android.os.Build
import android.provider.Settings
import com.velocompanion.primary.notifications.NotificationRouting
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

/**
 * Media-session facts of one notification (E05-REQ-02, 05; ADR-008).
 *
 * A media notification is either a transport-category notification or one that
 * carries the system's `EXTRA_MEDIA_SESSION` key. The token read is the only
 * selector; the capability guard for the typed `getParcelable` overload stays
 * inside `platform/` (AD-11, ADR-011).
 */
fun Notification.hasMediaSessionExtra(): Boolean =
    extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

fun Notification.isMediaNotification(): Boolean =
    NotificationRouting.isMedia(category, hasMediaSessionExtra())

fun Notification.mediaSessionToken(): MediaSession.Token? {
    val notificationExtras = extras ?: return null
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        notificationExtras.getParcelable(
            Notification.EXTRA_MEDIA_SESSION,
            MediaSession.Token::class.java,
        )
    } else {
        @Suppress("DEPRECATION")
        (notificationExtras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token)
    }
}
