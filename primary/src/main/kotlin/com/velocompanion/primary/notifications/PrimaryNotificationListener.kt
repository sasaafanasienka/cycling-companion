package com.velocompanion.primary.notifications

import android.app.Notification
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * The primary's notification listener (E04-REQ-45..63, E04-REQ-94..100, AD-11).
 *
 * Declared in the manifest with `BIND_NOTIFICATION_LISTENER_SERVICE` and a
 * rider-visible label, so the system notification-access list has a real row
 * to toggle. Access is special access, never a runtime permission.
 *
 * This class is the Android edge only: it reads the OS key, package name,
 * title, text, the small icon and the public call facts (category,
 * `AudioManager.mode == MODE_RINGTONE`, `fullScreenIntent != null`), then hands
 * them to the live graph through [PrimaryNotificationBridge]. The stable
 * `notifId`, the filter call, the truncation and the frames all live in the
 * pure [PrimaryNotificationPipeline]; no call-log, phone-state, telephony-manager
 * or dialer API is touched here.
 */
class PrimaryNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val sink = PrimaryNotificationBridge.sink ?: return
        val extras = notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val icon = notification.smallIcon
        val context = applicationContext
        val audioManager = getSystemService(AudioManager::class.java)
        sink.onPosted(
            key = sbn.key,
            packageName = sbn.packageName,
            sender = sender,
            text = text,
            icon = { AndroidNotificationIconRenderer.render(context, icon) },
            call = CallSignalFacts(
                category = notification.category,
                modeRingtone = audioManager?.mode == AudioManager.MODE_RINGTONE,
                hasFullScreenIntent = notification.fullScreenIntent != null,
            ),
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        PrimaryNotificationBridge.sink?.onRemoved(key, sbn.packageName)
    }
}
