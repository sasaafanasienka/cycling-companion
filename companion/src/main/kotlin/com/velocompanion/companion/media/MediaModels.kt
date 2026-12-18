package com.velocompanion.companion.media

import com.velocompanion.protocol.Utf8
import com.velocompanion.protocol.payload.MediaMetadataPayload

/** Playback state of the active session as the companion needs it. */
enum class MediaPlayback {
    PLAYING,
    PAUSED,
    NONE,
}

/** The only four transport commands of the remote (R20, OQ-7; E05-REQ-26, 40). */
enum class MediaRemoteCommand(val wireValue: Int) {
    PLAY(1),
    PAUSE(2),
    NEXT(3),
    PREVIOUS(4),
}

/** The metadata of the active session, including the frame-level truncation bit. */
data class MediaMetadata(
    val playback: MediaPlayback,
    val player: String,
    val title: String,
    val artist: String,
    val truncated: Boolean,
)

/**
 * Domain signals from the ride feed; keeps the ride session free of
 * `:protocol` types while preserving the wire values.
 */
sealed interface MediaSignal {

    data class Metadata(val metadata: MediaMetadata) : MediaSignal

    data class Ack(val commandId: Int, val status: Int) : MediaSignal
}

/**
 * What the collapsed media strip paints (E05-REQ-53, 54, 96..101): the track,
 * the artist and three 48dp transport buttons (previous, play/pause, next).
 * It is built from the same `media_metadata` as the card, only without the
 * player name; the form itself is companion-local (ADR-008).
 */
data class MediaStripUi(
    val title: String,
    val artist: String,
    val playing: Boolean,
    val pending: Boolean,
) {

    /**
     * E05-REQ-101: while a strip command awaits its ack, all three strip
     * transport buttons are blocked.
     */
    val buttonsEnabled: Boolean get() = !pending

    /** The visible pending label while a command awaits its ack. */
    val pendingLabel: String? get() = if (pending) MediaCardUi.APPLYING else null

    companion object {

        fun from(metadata: MediaMetadata, pending: Boolean): MediaStripUi {
            val card = MediaCardUi.from(metadata, pending)
            return MediaStripUi(
                title = card.title,
                artist = card.artist,
                playing = card.playing,
                pending = pending,
            )
        }
    }
}

/**
 * What the full media card paints (E05-REQ-17..22, 30, 31, 41).
 *
 * The card is companion-local: title/artist/player come only from
 * `media_metadata`; the no-player state and the pending/ack state are local.
 * The title falls back to «Неизвестный трек» when the session has an empty
 * title; buttons stay active. A transport is blocked while a command awaits its
 * ack and while the no-player card is shown.
 */
data class MediaCardUi(
    val title: String,
    val artist: String,
    val player: String,
    val playing: Boolean,
    val pending: Boolean,
    val noActivePlayer: Boolean = false,
) {

    /** Buttons are active for a real session and only while no command is pending. */
    val buttonsEnabled: Boolean get() = !noActivePlayer && !pending

    /** The visible pending label while a command awaits its ack. */
    val pendingLabel: String? get() = if (pending) APPLYING else null

    companion object {

        const val UNKNOWN_TRACK: String = "Неизвестный трек"
        const val NO_ACTIVE_PLAYER: String = "Нет активного плеера"
        const val NO_ACTIVE_PLAYER_HINT: String = "Запусти музыку на основном телефоне"
        const val APPLYING: String = "Применяется"

        /**
         * The global TRUNCATED bit cannot say which of the three fields was
         * cut. A field cut by [Utf8.truncate] ends within three UTF-8 bytes of
         * its limit (a code point is at most four bytes), so only such
         * non-empty fields get the ellipsis on the companion (E05-REQ-16).
         */
        private const val CODE_POINT_MAX_BYTES: Int = 4

        fun from(metadata: MediaMetadata, pending: Boolean): MediaCardUi {
            val title = if (metadata.title.isEmpty()) {
                UNKNOWN_TRACK
            } else {
                withEllipsis(
                    metadata.title,
                    MediaMetadataPayload.TITLE_LIMIT_BYTES,
                    metadata.truncated,
                )
            }
            return MediaCardUi(
                title = title,
                artist = withEllipsis(
                    metadata.artist,
                    MediaMetadataPayload.ARTIST_LIMIT_BYTES,
                    metadata.truncated,
                ),
                player = withEllipsis(
                    metadata.player,
                    MediaMetadataPayload.PLAYER_LIMIT_BYTES,
                    metadata.truncated,
                ),
                playing = metadata.playback == MediaPlayback.PLAYING,
                pending = pending,
            )
        }

        fun noActivePlayer(): MediaCardUi = MediaCardUi(
            title = NO_ACTIVE_PLAYER,
            artist = NO_ACTIVE_PLAYER_HINT,
            player = "",
            playing = false,
            pending = false,
            noActivePlayer = true,
        )

        private fun withEllipsis(value: String, limit: Int, truncated: Boolean): String {
            if (value.isEmpty() || !truncated) return value
            val bytes = Utf8.byteLength(value)
            val lowestPossibleTruncated = limit - (CODE_POINT_MAX_BYTES - 1)
            return if (bytes in lowestPossibleTruncated..limit) "$value\u2026" else value
        }
    }
}
