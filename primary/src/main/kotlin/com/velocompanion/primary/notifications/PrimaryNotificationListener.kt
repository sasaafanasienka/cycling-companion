package com.velocompanion.primary.notifications

import android.app.Notification
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.velocompanion.primary.platform.isMediaNotification
import com.velocompanion.primary.platform.mediaSessionToken

/**
 * The primary's notification listener (E04-REQ-45..63, E04-REQ-94..100,
 * E05-REQ-01..09, AD-11).
 *
 * Declared in the manifest with `BIND_NOTIFICATION_LISTENER_SERVICE` and a
 * rider-visible label, so the system notification-access list has a real row
 * to toggle. Access is special access, never a runtime permission.
 *
 * This class is the Android edge only: it reads the OS key, package name,
 * title, text, the small icon and the public call facts (category,
 * `AudioManager.mode == MODE_RINGTONE`, `fullScreenIntent != null`), then hands
 * them to the live graph through [PrimaryNotificationBridge]. It also hands
 * the media notification's session token (or its absence) to the same bridge;
 * the token capability guard and media classification live in `platform/`, and
 * the media binding decisions live in the graph's media bridge. The stable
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
        // E05-REQ-83..89: classify once; the pure pipeline drops media even
        // before the filter, and the media bridge receives it separately.
        val isMedia = notification.isMediaNotification()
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
            isMedia = isMedia,
        )
        sink.onMediaPosted(
            key = sbn.key,
            packageName = sbn.packageName,
            token = notification.mediaSessionToken(),
            isMedia = isMedia,
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val removed = sbn ?: return
        val sink = PrimaryNotificationBridge.sink ?: return
        // Media removals belong only to the media bridge (E05-REQ-88); the
        // classification mirrors the posted callback.
        val isMedia = removed.notification?.isMediaNotification() == true
        sink.onRemoved(removed.key, removed.packageName, isMedia)
        sink.onMediaRemoved(removed.key, removed.packageName)
    }

    override fun onListenerConnected() {
        val replay = object : PrimaryNotificationBridge.MediaReplay {
            override fun replayActiveMedia() = replayActiveMediaNotifications()
        }
        PrimaryNotificationBridge.mediaReplay = replay
        PrimaryNotificationBridge.sink?.onListenerAccessChanged(true)
        replayActiveMediaNotifications()
    }

    override fun onListenerDisconnected() {
        PrimaryNotificationBridge.mediaReplay = null
        PrimaryNotificationBridge.sink?.onListenerAccessChanged(false)
    }

    override fun onDestroy() {
        PrimaryNotificationBridge.mediaReplay = null
        super.onDestroy()
    }

    /**
     * Bind media notifications that were already active when the listener
     * connected (for example after the rider granted access with a player
     * already running) or when the graph asks for a replay on return from the
     * access settings. Only media notifications are replayed; ordinary
     * notifications keep the E04 posted/updated/removed semantics. The replay
     * uses the distinct [PrimaryNotificationBridge.Sink.onMediaReplay] signal so
     * a session that is already bound is re-announced instead of being
     * swallowed as a duplicate post (BUG-01..04).
     */
    private fun replayActiveMediaNotifications() {
        val sink = PrimaryNotificationBridge.sink ?: return
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach { sbn ->
            val notification = sbn.notification
            if (!notification.isMediaNotification()) return@forEach
            sink.onMediaReplay(
                key = sbn.key,
                packageName = sbn.packageName,
                token = notification.mediaSessionToken(),
                isMedia = true,
            )
        }
    }
}
