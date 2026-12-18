package com.velocompanion.companion.ride

import com.velocompanion.companion.media.MediaPlayback
import com.velocompanion.companion.media.MediaSignal
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * JVM proof of the companion wire path for E05 s01 (E05-REQ-10..16, 25,
 * 28..34): `CompanionRideFeed` forwards decoded `media_metadata` and `ack`
 * frames as domain signals, keeps the TRUNCATED bit and ignores media after
 * the ride ended.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CompanionRideFeedMediaTest {

    @Test
    fun `media metadata becomes a metadata signal with all fields`() = runTest {
        val feed = CompanionRideFeed()
        val signals = mutableListOf<MediaSignal>()
        backgroundScope.launch { feed.media.collect { signals += it } }
        runCurrent()

        feed.onFrame(
            Frame(
                seq = 1,
                payload = MediaMetadataPayload(
                    state = MediaPlaybackState.PLAYING,
                    player = "Spotify",
                    title = "Плот",
                    artist = "Земфира",
                ),
            ),
        )
        runCurrent()

        val metadata = assertIs<MediaSignal.Metadata>(signals.single()).metadata
        assertEquals(MediaPlayback.PLAYING, metadata.playback)
        assertEquals("Spotify", metadata.player)
        assertEquals("Плот", metadata.title)
        assertEquals("Земфира", metadata.artist)
        assertFalse(metadata.truncated)
    }

    @Test
    fun `the frame truncated flag and state values are forwarded`() = runTest {
        val feed = CompanionRideFeed()
        val signals = mutableListOf<MediaSignal>()
        backgroundScope.launch { feed.media.collect { signals += it } }
        runCurrent()

        feed.onFrame(
            Frame(
                seq = 1,
                flags = FrameFlags(FrameFlags.TRUNCATED),
                payload = MediaMetadataPayload(
                    state = MediaPlaybackState.PAUSED,
                    player = "p",
                    title = "t",
                    artist = "a",
                ),
            ),
        )
        runCurrent()
        feed.onFrame(
            Frame(
                seq = 2,
                payload = MediaMetadataPayload(
                    state = MediaPlaybackState.NONE,
                    player = "",
                    title = "",
                    artist = "",
                ),
            ),
        )
        runCurrent()

        val truncated = assertIs<MediaSignal.Metadata>(signals[0]).metadata
        assertEquals(MediaPlayback.PAUSED, truncated.playback)
        assertTrue(truncated.truncated, "E05-REQ-16: the TRUNCATED bit travels with the signal")
        val none = assertIs<MediaSignal.Metadata>(signals[1]).metadata
        assertEquals(MediaPlayback.NONE, none.playback)
    }

    @Test
    fun `current metadata is replayed to a screen opened later`() = runTest {
        val feed = CompanionRideFeed()
        feed.onFrame(
            Frame(
                seq = 1,
                payload = MediaMetadataPayload(
                    state = MediaPlaybackState.PLAYING,
                    player = "Spotify",
                    title = "Плот",
                    artist = "Земфира",
                ),
            ),
        )
        val signals = mutableListOf<MediaSignal>()
        backgroundScope.launch { feed.media.collect { signals += it } }
        runCurrent()

        val replay = assertIs<MediaSignal.Metadata>(signals.single()).metadata
        assertEquals("Плот", replay.title)
    }

    @Test
    fun `an ack becomes an ack signal with its command id and status`() = runTest {
        val feed = CompanionRideFeed()
        val signals = mutableListOf<MediaSignal>()
        backgroundScope.launch { feed.media.collect { signals += it } }
        runCurrent()

        feed.onFrame(Frame(seq = 1, payload = AckPayload(ackedSeq = 42, status = 3)))
        runCurrent()

        val ack = assertIs<MediaSignal.Ack>(signals.single())
        assertEquals(42, ack.commandId)
        assertEquals(3, ack.status)
    }

    @Test
    fun `an unknown state is ignored`() = runTest {
        val feed = CompanionRideFeed()
        val signals = mutableListOf<MediaSignal>()
        backgroundScope.launch { feed.media.collect { signals += it } }
        runCurrent()

        feed.onFrame(
            Frame(
                seq = 1,
                payload = MediaMetadataPayload(state = 0, player = "p", title = "t", artist = "a"),
            ),
        )
        runCurrent()

        assertTrue(signals.isEmpty())
    }

    @Test
    fun `media frames after the ride end are ignored`() = runTest {
        val feed = CompanionRideFeed()
        val signals = mutableListOf<MediaSignal>()
        backgroundScope.launch { feed.media.collect { signals += it } }
        runCurrent()

        feed.onFrame(Frame(seq = 1, payload = RideControlPayload(action = RideAction.END)))
        feed.onFrame(
            Frame(
                seq = 2,
                payload = MediaMetadataPayload(
                    state = MediaPlaybackState.PLAYING,
                    player = "Spotify",
                    title = "Плот",
                    artist = "Земфира",
                ),
            ),
        )
        feed.onFrame(Frame(seq = 3, payload = AckPayload(ackedSeq = 7, status = 0)))
        runCurrent()

        assertTrue(signals.isEmpty())
    }

    @Test
    fun `sendMediaCommand delegates to the installed sink and reports rejection`() {
        val feed = CompanionRideFeed()
        val sent = mutableListOf<Pair<Int, Int>>()
        assertFalse(feed.sendMediaCommand(command = 1, commandId = 5), "no link, no send")

        feed.mediaCommandSink = { command, commandId ->
            sent += command to commandId
            commandId != 6
        }

        assertTrue(feed.sendMediaCommand(command = 4, commandId = 5))
        assertFalse(feed.sendMediaCommand(command = 2, commandId = 6))
        assertEquals(listOf(4 to 5, 2 to 6), sent)
    }
}
