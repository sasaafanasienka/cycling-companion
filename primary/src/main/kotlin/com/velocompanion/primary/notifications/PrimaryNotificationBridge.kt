package com.velocompanion.primary.notifications

/**
 * The one process-level door between the Android notification listener and the
 * live primary graph (E04-REQ-45..63).
 *
 * The listener is created by the system and has no reference to the graph; the
 * graph sets this sink while its link is alive and clears it on stop. Without a
 * graph there is no link and no filter owner, so the listener's events are
 * dropped. The sink is the graph's pure [PrimaryNotificationPipeline].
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
        )

        fun onRemoved(key: String, packageName: String)
    }

    @Volatile
    var sink: Sink? = null
}
