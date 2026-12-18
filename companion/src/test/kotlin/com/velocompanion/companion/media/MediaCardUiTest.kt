package com.velocompanion.companion.media

import com.velocompanion.protocol.Utf8
import com.velocompanion.protocol.payload.MediaCommand
import com.velocompanion.protocol.payload.MediaMetadataPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * JVM proof of the companion media model and copy (E05-REQ-13, 16..22, 26,
 * 30, 31, 40): unknown track, play/pause state, ellipsis on a truncated field,
 * no-active-player and pending states, and the four wire command values.
 */
class MediaCardUiTest {

    @Test
    fun `active metadata shows title artist player and the playing state`() {
        val card = MediaCardUi.from(
            MediaMetadata(
                playback = MediaPlayback.PLAYING,
                player = "Spotify",
                title = "Плот",
                artist = "Земфира",
                truncated = false,
            ),
            pending = false,
        )

        assertEquals("Плот", card.title)
        assertEquals("Земфира", card.artist)
        assertEquals("Spotify", card.player)
        assertTrue(card.playing)
        assertTrue(card.buttonsEnabled)
        assertFalse(card.pending)
        assertFalse(card.noActivePlayer)
        assertNull(card.pendingLabel)
    }

    @Test
    fun `paused session keeps the card and shows the play state`() {
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PAUSED, "Spotify", "Плот", "Земфира", truncated = false),
            pending = false,
        )

        assertFalse(card.playing, "E05-REQ-19: paused shows the play icon")
        assertTrue(card.buttonsEnabled)
        assertEquals("Плот", card.title, "E05-REQ-47: an active session keeps the card")
    }

    @Test
    fun `playing session shows the pause state`() {
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", "Плот", "Земфира", truncated = false),
            pending = false,
        )
        assertTrue(card.playing, "E05-REQ-20: playing shows the pause icon")
    }

    @Test
    fun `empty title is unknown track with active transport buttons`() {
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Плеер", "", "", truncated = false),
            pending = false,
        )

        assertEquals(MediaCardUi.UNKNOWN_TRACK, card.title)
        assertEquals("Неизвестный трек", card.title)
        assertEquals("Плеер", card.player)
        assertEquals("", card.artist)
        assertTrue(card.buttonsEnabled, "E05-REQ-18: buttons stay active for the unknown track")
        assertFalse(card.noActivePlayer)
    }

    @Test
    fun `a truncated field near its byte limit gets the ellipsis`() {
        val title = "ж".repeat(24) // 48 bytes: exactly the title limit
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", title, "Земфира", truncated = true),
            pending = false,
        )

        assertEquals("$title…", card.title)
        assertEquals("Земфира", card.artist, "a short field was not truncated")
        assertEquals("Spotify", card.player)
    }

    @Test
    fun `ellipsis is added for the artist and player limits too`() {
        val artist = "a".repeat(MediaMetadataPayload.ARTIST_LIMIT_BYTES)
        val player = "p".repeat(MediaMetadataPayload.PLAYER_LIMIT_BYTES)
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, player, "Трек", artist, truncated = true),
            pending = false,
        )

        assertTrue(card.artist.endsWith("…"))
        assertTrue(card.player.endsWith("…"))
        assertEquals("Трек", card.title)
    }

    @Test
    fun `a field far below its limit gets no ellipsis even when the frame is marked`() {
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", "Плот", "Земфира", truncated = true),
            pending = false,
        )

        assertEquals("Плот", card.title)
        assertEquals("Земфира", card.artist)
        assertEquals("Spotify", card.player)
    }

    @Test
    fun `without the truncated bit a full-length field has no ellipsis`() {
        val title = "ж".repeat(24)
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", title, "Земфира", truncated = false),
            pending = false,
        )
        assertEquals(title, card.title)
    }

    @Test
    fun `no-active-player card has the two copy lines and disabled buttons`() {
        val card = MediaCardUi.noActivePlayer()

        assertEquals("Нет активного плеера", card.title)
        assertEquals("Запусти музыку на основном телефоне", card.artist)
        assertEquals("", card.player)
        assertTrue(card.noActivePlayer)
        assertFalse(card.buttonsEnabled, "E05-REQ-22: transport buttons are disabled")
        assertNull(card.pendingLabel)
        assertFalse(card.playing)
    }

    @Test
    fun `pending command shows the applying label and disables the buttons`() {
        val card = MediaCardUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", "Плот", "Земфира", truncated = false),
            pending = true,
        )

        assertTrue(card.pending)
        assertEquals("Применяется", card.pendingLabel)
        assertFalse(card.buttonsEnabled, "E05-REQ-30: the tapped button is blocked")
    }

    @Test
    fun `the strip shows track artist and the playing glyph`() {
        val strip = MediaStripUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", "Плот", "Земфира", truncated = false),
            pending = false,
        )

        assertEquals("Плот", strip.title, "E05-REQ-55: strip track")
        assertEquals("Земфира", strip.artist, "E05-REQ-55: strip artist")
        assertTrue(strip.playing)
        assertTrue(strip.buttonsEnabled, "E05-REQ-96..98: all three strip controls are enabled")
        assertFalse(strip.pending)
        assertNull(strip.pendingLabel)
    }

    @Test
    fun `a paused strip shows the play state`() {
        val strip = MediaStripUi.from(
            MediaMetadata(MediaPlayback.PAUSED, "Spotify", "Плот", "Земфира", truncated = false),
            pending = false,
        )
        assertFalse(strip.playing, "E05-REQ-62: pause changes only the glyph")
        assertEquals("Плот", strip.title)
    }

    @Test
    fun `the strip uses the unknown-track fallback and the ellipsis`() {
        val unknown = MediaStripUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Плеер", "", "", truncated = false),
            pending = false,
        )
        assertEquals(MediaCardUi.UNKNOWN_TRACK, unknown.title)
        assertEquals("", unknown.artist)

        val title = "ж".repeat(24)
        val truncated = MediaStripUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", title, "Земфира", truncated = true),
            pending = false,
        )
        assertEquals("$title…", truncated.title)
    }

    @Test
    fun `a pending strip command shows the applying label and blocks the button`() {
        val strip = MediaStripUi.from(
            MediaMetadata(MediaPlayback.PLAYING, "Spotify", "Плот", "Земфира", truncated = false),
            pending = true,
        )
        assertTrue(strip.pending)
        assertEquals("Применяется", strip.pendingLabel)
        assertFalse(strip.buttonsEnabled, "E05-REQ-101: all three strip controls are blocked while pending")
    }

    @Test
    fun `only the four protocol command values exist`() {
        assertEquals(1, MediaRemoteCommand.PLAY.wireValue)
        assertEquals(2, MediaRemoteCommand.PAUSE.wireValue)
        assertEquals(3, MediaRemoteCommand.NEXT.wireValue)
        assertEquals(4, MediaRemoteCommand.PREVIOUS.wireValue)
        assertEquals(4, MediaRemoteCommand.entries.size)
        assertEquals(MediaCommand.PLAY, MediaRemoteCommand.PLAY.wireValue)
        assertEquals(MediaCommand.PAUSE, MediaRemoteCommand.PAUSE.wireValue)
        assertEquals(MediaCommand.NEXT, MediaRemoteCommand.NEXT.wireValue)
        assertEquals(MediaCommand.PREVIOUS, MediaRemoteCommand.PREVIOUS.wireValue)
    }

    @Test
    fun `a full-length truncated metadata frame decodes to fit the card limits`() {
        val payload = MediaMetadataPayload(
            state = 1,
            player = "p".repeat(MediaMetadataPayload.PLAYER_LIMIT_BYTES),
            title = "t".repeat(MediaMetadataPayload.TITLE_LIMIT_BYTES),
            artist = "a".repeat(MediaMetadataPayload.ARTIST_LIMIT_BYTES),
        )
        assertEquals(MediaMetadataPayload.MAX_FRAME_BYTES, 136)
        assertEquals(48, Utf8.byteLength(payload.playerOnWire))
        assertEquals(48, Utf8.byteLength(payload.titleOnWire))
        assertEquals(32, Utf8.byteLength(payload.artistOnWire))
    }
}
