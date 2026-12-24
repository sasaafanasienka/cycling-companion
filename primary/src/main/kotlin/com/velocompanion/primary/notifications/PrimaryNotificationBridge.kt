package com.velocompanion.primary.notifications

/**
 * The one process-level door between the Android notification listener and the
 * live primary graph (E04-REQ-45..63, E05-REQ-01..09).
 *
 * The listener is created by the system and has no reference to the graph; the
 * graph sets this sink while its link is alive and clears it on stop. Without a
 * graph there is no link and no filter owner, so the listener's events are
 * dropped. The sink is the graph's pure [PrimaryNotificationPipeline] and, for
 * media notifications, the graph's [com.velocompanion.primary.media.PrimaryMediaBridge].
 */
object PrimaryNotificationBridge {

    interface Sink {
        fun onPosted(
            key: String,
            packageName: String,
            sender: String,
            text: String,
            icon: () -> ByteArray?,
            call: CallSignalFacts,
            /**
             * E05-REQ-83: true when the listener classified this notification
             * as media (`CATEGORY_TRANSPORT` or `EXTRA_MEDIA_SESSION`). The
             * E04 pipeline ignores it; the media bridge receives it through
             * [onMediaPosted].
             */
            isMedia: Boolean,
        )

        fun onRemoved(key: String, packageName: String, isMedia: Boolean)

        /**
         * A notification that may be a media notification. The listener already
         * extracted the token (or `null` when `EXTRA_MEDIA_SESSION` is absent);
         * a non-media notification is ignored by the graph's media bridge.
         */
        fun onMediaPosted(key: String, packageName: String, token: Any?, isMedia: Boolean) {}

        /**
         * The listener re-read its active media notifications after access was
         * granted or re-granted, after it connected, or when the rider returned
         * from the system access settings (BUG-01..04). The payload is the same
         * notification/session a post would carry, but this is an explicit
         * request to send the current media state again: the graph's media
         * bridge must not treat it as a duplicate post of the bound session.
         */
        fun onMediaReplay(key: String, packageName: String, token: Any?, isMedia: Boolean)

        fun onMediaRemoved(key: String, packageName: String) {}

        /** Listener access appeared or disappeared; the graph releases or re-gates its media bridge. */
        fun onListenerAccessChanged(enabled: Boolean) {}
    }

    /**
     * The connected listener's active-media replay (E05-REQ-01). When the
     * listener connects before the graph has installed its sink, the graph asks
     * for this replay after installing the sink; when it connects later, it
     * replays itself. Only active media notifications are replayed.
     */
    interface MediaReplay {
        fun replayActiveMedia()
    }

    @Volatile
    var sink: Sink? = null

    @Volatile
    var mediaReplay: MediaReplay? = null

    /** Ask the connected listener (if any) to hand over its active media notifications. */
    fun replayActiveMediaIfConnected() {
        mediaReplay?.replayActiveMedia()
    }
}
