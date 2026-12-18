package com.velocompanion.primary.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata as AndroidMediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import com.velocompanion.primary.notifications.PrimaryNotificationListener

/**
 * The one framework binding of E05 (E05-REQ-02..06, ADR-008).
 *
 * Two ways in: the token from `Notification.EXTRA_MEDIA_SESSION`, or — when the
 * media notification carries no token — the same-package resolver. The resolver
 * is the only call to `getActiveSessions` in the codebase; it filters the
 * framework's active sessions to the notification's package, returns at most
 * one controller, and never exposes or stores the list. A missing listener
 * access makes the framework call throw `SecurityException`; that is a `null`
 * here, not a crash.
 *
 * The class is the Android edge only. Package matching, the access gate, the
 * one-controller lifetime, metadata generation and command application live in
 * the pure [PrimaryMediaBridge].
 */
class AndroidMediaSessionBinder(private val context: Context) : MediaSessionResolver {

    private val manager: MediaSessionManager? =
        context.getSystemService(MediaSessionManager::class.java)

    private val listenerComponent: ComponentName =
        ComponentName(context, PrimaryNotificationListener::class.java)

    override fun controllerForToken(token: Any): MediaSessionController? {
        val sessionToken = token as? MediaSession.Token ?: return null
        return runCatching { MediaController(context, sessionToken) }
            .getOrNull()
            ?.let(::AndroidMediaSessionController)
    }

    override fun controllerForPackage(packageName: String): MediaSessionController? {
        val sessionManager = manager ?: return null
        val sessions = runCatching { sessionManager.getActiveSessions(listenerComponent) }
            .getOrNull()
            ?: return null
        val samePackage = sessions.firstOrNull { it.packageName == packageName } ?: return null
        return AndroidMediaSessionController(samePackage)
    }
}

/**
 * One framework controller behind the pure [MediaSessionController] port.
 * Framework callbacks are re-dispatched to the bridge callback on the main
 * looper; the package name is the framework's own value and is checked by the
 * bridge against the notification package.
 */
private class AndroidMediaSessionController(
    private val controller: MediaController,
) : MediaSessionController {

    private val callbacks: MutableMap<MediaSessionCallback, MediaController.Callback> = mutableMapOf()

    override val packageName: String get() = controller.packageName.orEmpty()

    override fun metadata(): MediaMetadataFacts {
        val metadata = controller.metadata ?: return MediaMetadataFacts()
        val description = metadata.description
        val title = metadata.getText(AndroidMediaMetadata.METADATA_KEY_TITLE)?.toString()
            ?: description.title?.toString()
            ?: ""
        val artist = metadata.getText(AndroidMediaMetadata.METADATA_KEY_ARTIST)?.toString()
            ?: description.subtitle?.toString()
            ?: ""
        return MediaMetadataFacts(title = title, artist = artist)
    }

    override fun playback(): MediaPlayback =
        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
            MediaPlayback.PLAYING
        } else {
            MediaPlayback.PAUSED
        }

    override fun transportControls(): MediaTransportControls =
        AndroidMediaTransportControls(controller.transportControls)

    override fun registerCallback(callback: MediaSessionCallback) {
        val frameworkCallback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: AndroidMediaMetadata?) {
                callback.onMetadataChanged()
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                callback.onPlaybackStateChanged()
            }

            override fun onSessionDestroyed() {
                callback.onSessionDestroyed()
            }
        }
        callbacks[callback] = frameworkCallback
        controller.registerCallback(frameworkCallback, Handler(Looper.getMainLooper()))
    }

    override fun unregisterCallback(callback: MediaSessionCallback) {
        val frameworkCallback = callbacks.remove(callback) ?: return
        controller.unregisterCallback(frameworkCallback)
    }

    override fun release() {
        callbacks.values.forEach { callback -> controller.unregisterCallback(callback) }
        callbacks.clear()
    }
}

/** The four transport calls, each a value rather than a throwing edge. */
private class AndroidMediaTransportControls(
    private val controls: MediaController.TransportControls,
) : MediaTransportControls {

    override fun play(): Boolean = runCatching { controls.play() }.isSuccess

    override fun pause(): Boolean = runCatching { controls.pause() }.isSuccess

    override fun skipToNext(): Boolean = runCatching { controls.skipToNext() }.isSuccess

    override fun skipToPrevious(): Boolean = runCatching { controls.skipToPrevious() }.isSuccess
}
