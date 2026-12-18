package com.velocompanion.primary.media

/** Playback state of the bound session as the protocol needs it (playing/paused). */
enum class MediaPlayback {
    PLAYING,
    PAUSED,
}

/** The two metadata strings the media card needs; absent values are empty. */
data class MediaMetadataFacts(
    val title: String = "",
    val artist: String = "",
)

/** The four transport calls of the remote; only these are ever invoked. */
interface MediaTransportControls {
    fun play(): Boolean
    fun pause(): Boolean
    fun skipToNext(): Boolean
    fun skipToPrevious(): Boolean
}

/** Callback surface of the bound controller; the Android adapter forwards framework callbacks. */
interface MediaSessionCallback {
    fun onMetadataChanged()
    fun onPlaybackStateChanged()
    fun onSessionDestroyed()
}

/**
 * One framework media controller, reduced to the facts the bridge reads.
 *
 * The bridge owns the package comparison and the lifecycle; the adapter owns
 * the framework binding and never returns a list of sessions.
 */
interface MediaSessionController {
    val packageName: String
    fun metadata(): MediaMetadataFacts
    fun playback(): MediaPlayback
    fun transportControls(): MediaTransportControls?
    fun registerCallback(callback: MediaSessionCallback)
    fun unregisterCallback(callback: MediaSessionCallback)
    fun release()
}

/**
 * The only two ways to obtain a controller: from the notification's session
 * token, or — when the token is absent — from the same-package resolver.
 *
 * The resolver returns at most one controller for the notification's package;
 * it has no list-shaped API and its result never reaches a frame, a screen or
 * a saved session list (INV-17, ADR-008).
 */
interface MediaSessionResolver {
    fun controllerForToken(token: Any): MediaSessionController?
    fun controllerForPackage(packageName: String): MediaSessionController?
}
