package com.velocompanion.primary.media

import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.Utf8
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.MediaCommand
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * JVM proof of the primary media remote (E05-REQ-01..15, 27, 28, 33, 36):
 * a fake media manager/resolver and fake controllers replace the framework;
 * the producer runs the same pure bridge the listener feeds on a device.
 */
class PrimaryMediaBridgeTest {

    @Test
    fun `token binds the same-package controller and sends metadata on binding`() {
        val harness = Harness()
        val controller = FakeController("com.spotify", title = "Плот", artist = "Земфира")
        harness.resolver.tokenControllers["token-1"] = controller

        harness.bridge.onMediaNotification("key-1", "com.spotify", "token-1", isMedia = true)

        assertEquals(1, harness.resolver.tokenCalls)
        assertEquals(0, harness.resolver.packageCalls)
        assertEquals(1, controller.callbacks.size)
        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.PLAYING, payload.state)
        assertEquals("Player com.spotify", payload.player)
        assertEquals("Плот", payload.title)
        assertEquals("Земфира", payload.artist)
    }

    @Test
    fun `a controller from a different package is rejected and released`() {
        val harness = Harness()
        val foreign = FakeController("com.other")
        harness.resolver.tokenControllers["token-foreign"] = foreign

        harness.bridge.onMediaNotification("key-1", "com.spotify", "token-foreign", isMedia = true)

        assertTrue(foreign.released)
        assertTrue(foreign.callbacks.isEmpty())
        assertTrue(harness.frames.isEmpty(), "E05-REQ-03: no frame from a foreign controller")
    }

    @Test
    fun `missing token uses the same-package resolver and a present token does not`() {
        val harness = Harness()
        val byPackage = FakeController("com.spotify")
        harness.resolver.packageControllers["com.spotify"] = byPackage

        harness.bridge.onMediaNotification("key-1", "com.spotify", null, isMedia = true)

        assertEquals(0, harness.resolver.tokenCalls)
        assertEquals(1, harness.resolver.packageCalls)
        assertEquals(1, byPackage.callbacks.size)
        assertEquals(1, harness.frames.size)

        val second = Harness()
        val byToken = FakeController("com.spotify")
        second.resolver.tokenControllers["t"] = byToken
        second.resolver.packageControllers["com.spotify"] = FakeController("com.spotify")
        second.bridge.onMediaNotification("key-2", "com.spotify", "t", isMedia = true)
        assertEquals(1, second.resolver.tokenCalls)
        assertEquals(0, second.resolver.packageCalls, "E05-REQ-05: resolver only without a token")
    }

    @Test
    fun `a token without a controller resolves nothing and sends nothing`() {
        val harness = Harness()
        harness.bridge.onMediaNotification("key-1", "com.spotify", "missing", isMedia = true)
        assertTrue(harness.frames.isEmpty())
        assertEquals(0, harness.resolver.packageCalls)
    }

    @Test
    fun `a same-key same-token update keeps one controller and does not resend`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller

        harness.bridge.onMediaNotification("key-1", "com.spotify", "t", isMedia = true)
        harness.bridge.onMediaNotification("key-1", "com.spotify", "t", isMedia = true)

        assertEquals(1, harness.resolver.tokenCalls)
        assertEquals(1, controller.callbacks.size)
        assertEquals(1, harness.frames.size, "an update of the same media notification keeps the binding")
    }

    @Test
    fun `a new media notification replaces the old controller and old removal cannot clear it`() {
        val harness = Harness()
        val first = FakeController("com.spotify")
        val second = FakeController("com.other", title = "Другой трек")
        harness.resolver.tokenControllers["first"] = first
        harness.resolver.tokenControllers["second"] = second

        harness.bridge.onMediaNotification("key-1", "com.spotify", "first", isMedia = true)
        harness.bridge.onMediaNotification("key-2", "com.other", "second", isMedia = true)
        harness.frames.clear()

        assertTrue(first.released)
        assertFalse(second.released)
        harness.bridge.onNotificationRemoved("key-1", "com.spotify")
        assertFalse(second.released, "E05-REQ-04: one open controller, keyed to the active notification")
        assertTrue(harness.frames.isEmpty())
    }

    @Test
    fun `metadata and playback callbacks each send media_metadata`() {
        val harness = Harness()
        val controller = FakeController("com.spotify", title = "Первый", artist = "Автор")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        controller.title = "Второй"
        controller.artist = "Другой автор"
        controller.metadataChanged()
        val first = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals("Второй", first.title)
        assertEquals("Другой автор", first.artist)
        assertEquals(MediaPlaybackState.PLAYING, first.state)

        harness.frames.clear()
        controller.playback = MediaPlayback.PAUSED
        controller.playbackChanged()
        val paused = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.PAUSED, paused.state, "E05-REQ-13: paused is 2")
    }

    @Test
    fun `a replay of the already bound session resends metadata without a new notification`() {
        val harness = Harness()
        val controller = FakeController("com.spotify", title = "Плот", artist = "Земфира")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        // BUG-01/BUG-04: access re-grant or settings return replays the same
        // active media notification (same key, package and token).
        harness.bridge.onMediaReplay("key", "com.spotify", "t", isMedia = true)

        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.PLAYING, payload.state)
        assertEquals("Плот", payload.title)
        assertEquals("Земфира", payload.artist)
        assertEquals(1, harness.resolver.tokenCalls, "the bound controller is reused, not re-resolved")
        assertEquals(1, controller.callbacks.size, "one controller and one callback stay open")
        assertFalse(controller.released)

        // BUG-05: an ordinary duplicate post after the replay is still a no-op.
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        assertEquals(1, harness.frames.size, "no duplicate frame for an unchanged post")
    }

    @Test
    fun `a replay with no bound session binds and sends the active notification`() {
        val harness = Harness()
        val controller = FakeController("com.spotify", title = "Плот", artist = "Земфира")
        harness.resolver.tokenControllers["t"] = controller

        // BUG-03: the listener connects after the process restarted and replays
        // the already-active notification before any post arrived.
        harness.bridge.onMediaReplay("key", "com.spotify", "t", isMedia = true)

        assertEquals(1, controller.callbacks.size)
        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals("Плот", payload.title)
        assertEquals("Земфира", payload.artist)
    }

    @Test
    fun `a replay without listener access sends nothing and releases the binding`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.access = false
        harness.bridge.onMediaReplay("key", "com.spotify", "t", isMedia = true)

        assertTrue(harness.frames.isEmpty(), "E05-REQ-09: no media frame without listener access")
        assertTrue(controller.released)
    }

    @Test
    fun `a replay of another active player replaces the bound session in place`() {
        val harness = Harness()
        val yandex = FakeController("com.yandex.music", title = "Яндекс")
        val spotify = FakeController("com.spotify", title = "Spotify", artist = "Артист")
        harness.resolver.tokenControllers["yandex-token"] = yandex
        harness.resolver.tokenControllers["spotify-token"] = spotify
        harness.bridge.onMediaNotification("yandex-key", "com.yandex.music", "yandex-token", isMedia = true)
        harness.frames.clear()

        // BUG-01: the replayed active list now names Spotify, not Yandex Music.
        harness.bridge.onMediaReplay("spotify-key", "com.spotify", "spotify-token", isMedia = true)

        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals("Spotify", payload.title)
        assertEquals("Артист", payload.artist)
        assertTrue(yandex.released)
        assertFalse(spotify.released)
    }

    @Test
    fun `a replay during the removal grace cancels it and resends the bound session`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        assertNotNull(harness.timer.pending)
        harness.bridge.onMediaReplay("key", "com.spotify", "t", isMedia = true)

        assertNull(harness.timer.pending, "the replay proves the notification is present again")
        assertFalse(controller.released)
        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.PLAYING, payload.state)

        harness.timer.fire()
        assertEquals(1, harness.frames.size, "the cancelled grace cannot send state none later")
    }

    @Test
    fun `a replay with a missing token keeps the bound controller and resends`() {
        val harness = Harness()
        val controller = FakeController("com.spotify", title = "Плот")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onMediaReplay("key", "com.spotify", null, isMedia = true)

        assertEquals(1, harness.frames.size, "the same key/package proves the same bound session")
        assertEquals(0, harness.resolver.packageCalls)
        assertEquals(1, controller.callbacks.size)
    }

    @Test
    fun `a new live link resends the current metadata and no access sends nothing`() {
        val harness = Harness()
        val controller = FakeController("com.spotify", title = "Плот", artist = "Земфира")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onLinkLive()
        assertEquals(1, harness.frames.size)
        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals("Плот", payload.title)

        harness.frames.clear()
        harness.access = false
        harness.bridge.onLinkLive()
        assertTrue(harness.frames.isEmpty(), "E05-REQ-09/11: no metadata without listener access")
    }

    @Test
    fun `final notification removal sends state none once after the replacement grace`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("another-key", "com.spotify")
        assertTrue(harness.frames.isEmpty())
        assertFalse(controller.released)

        // E05-REQ-93..95: a removal first arms the short replacement grace; the
        // binding stays alive so a track-change re-post cannot be an end.
        harness.bridge.onNotificationRemoved("key", "com.spotify")
        assertTrue(harness.frames.isEmpty(), "no state none before the grace elapses")
        assertFalse(controller.released, "the controller stays bound during the grace")
        assertEquals(PrimaryMediaBridge.REMOVAL_GRACE_MS, harness.timer.pendingDelayMs)

        harness.timer.fire()
        val none = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.NONE, none.state, "E05-REQ-08: state none is 3")
        assertTrue(controller.released)

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        harness.timer.fire()
        assertEquals(1, harness.frames.size, "the end frame is sent once")
    }

    @Test
    fun `a re-posted media notification inside the grace cancels none and keeps the binding`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        assertEquals(1, harness.timer.scheduledCount)
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)

        assertNull(harness.timer.pending, "E05-REQ-93: the re-post cancels the grace")
        assertTrue(harness.frames.isEmpty(), "no state none for a re-posted notification")
        assertFalse(controller.released)
        assertEquals(1, controller.callbacks.size, "the same controller stays bound")

        harness.timer.fire()
        assertTrue(harness.frames.isEmpty(), "a cancelled timer cannot send none later")
    }

    @Test
    fun `a replacement notification with a new token updates in place without state none`() {
        val harness = Harness()
        val first = FakeController("com.spotify", title = "Первый")
        val second = FakeController("com.spotify", title = "Второй", artist = "Другой")
        harness.resolver.tokenControllers["t1"] = first
        harness.resolver.tokenControllers["t2"] = second
        harness.bridge.onMediaNotification("key", "com.spotify", "t1", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        harness.bridge.onMediaNotification("key", "com.spotify", "t2", isMedia = true)

        assertEquals(1, harness.frames.size, "a replacement is one metadata update")
        val payload = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals("Второй", payload.title)
        assertEquals("Другой", payload.artist)
        assertEquals(MediaPlaybackState.PLAYING, payload.state)
        assertTrue(first.released)
        assertFalse(second.released)
        assertNull(harness.timer.pending, "E05-REQ-93: no state none for a replacement")

        harness.timer.fire()
        assertEquals(1, harness.frames.size, "the cancelled grace never sends none")
    }

    @Test
    fun `a replacement notification with a new key cancels the old removal grace`() {
        val harness = Harness()
        val first = FakeController("com.spotify", title = "Первый")
        val second = FakeController("com.spotify", title = "Второй")
        harness.resolver.tokenControllers["t1"] = first
        harness.resolver.tokenControllers["t2"] = second
        harness.bridge.onMediaNotification("key-1", "com.spotify", "t1", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key-1", "com.spotify")
        harness.bridge.onMediaNotification("key-2", "com.spotify", "t2", isMedia = true)

        assertEquals(1, harness.frames.size, "one metadata update, no state none")
        assertEquals("Второй", assertIs<MediaMetadataPayload>(harness.frames.single().payload).title)
        assertTrue(first.released)
        assertFalse(second.released)
        assertNull(harness.timer.pending, "the old-key grace is cancelled")

        harness.bridge.onNotificationRemoved("key-1", "com.spotify")
        harness.timer.fire()
        assertEquals(1, harness.frames.size, "the old key's removal cannot clear the new binding")
    }

    @Test
    fun `session destruction during the grace sends none once and cancels the timer`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        controller.destroyed()

        val none = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.NONE, none.state, "E05-REQ-95: session end hides at once")
        assertTrue(controller.released)
        assertNull(harness.timer.pending, "the grace is cancelled by the destroy")

        harness.timer.fire()
        assertEquals(1, harness.frames.size, "the end frame is sent once")
    }

    @Test
    fun `a failed replacement resolution leaves the removal grace to finish`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        // A media post whose token resolves to nothing is not a replacement.
        harness.bridge.onMediaNotification("other", "com.other", "missing", isMedia = true)
        assertNotNull(harness.timer.pending, "the old binding's grace is untouched")

        harness.timer.fire()
        val none = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.NONE, none.state)
        assertTrue(controller.released)
    }

    @Test
    fun `a non-media notification does not cancel a pending media removal`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        harness.bridge.onMediaNotification("chat", "com.spotify", null, isMedia = false)
        assertNotNull(harness.timer.pending, "E05-REQ-89: a non-media event is not a media replacement")

        harness.timer.fire()
        val none = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.NONE, none.state)
    }

    @Test
    fun `session destruction sends state none and releases the controller`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        controller.destroyed()

        assertTrue(controller.released)
        val none = assertIs<MediaMetadataPayload>(harness.frames.single().payload)
        assertEquals(MediaPlaybackState.NONE, none.state)

        harness.bridge.onNotificationRemoved("key", "com.spotify")
        assertEquals(1, harness.frames.size, "removal after destroy does not repeat the end frame")
    }

    @Test
    fun `without access no controller is resolved and no frame is sent`() {
        val harness = Harness(access = false)
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller

        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)

        assertEquals(0, harness.resolver.tokenCalls)
        assertTrue(harness.frames.isEmpty())
        assertFalse(controller.released)
    }

    @Test
    fun `revoked access releases without a media frame and blocks further changes`() {
        val harness = Harness()
        val controller = FakeController("com.spotify")
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.access = false
        controller.title = "Поздний трек"
        controller.metadataChanged()

        assertTrue(harness.frames.isEmpty(), "E05-REQ-09: revoked access sends no media frame")
        assertTrue(controller.released)
    }

    @Test
    fun `own package and non-media notifications are ignored before any resolution`() {
        val harness = Harness(ownPackage = "com.velocompanion.primary")
        harness.resolver.tokenControllers["t"] = FakeController("com.velocompanion.primary")
        harness.resolver.packageControllers["com.spotify"] = FakeController("com.spotify")

        harness.bridge.onMediaNotification("own", "com.velocompanion.primary", "t", isMedia = true)
        harness.bridge.onMediaNotification("chat", "com.spotify", "t", isMedia = false)

        assertEquals(0, harness.resolver.tokenCalls)
        assertEquals(0, harness.resolver.packageCalls)
        assertTrue(harness.frames.isEmpty())
    }

    @Test
    fun `oversized fields are truncated on code-point boundaries and the frame is 136 bytes`() {
        val harness = Harness()
        val title = "ж".repeat(100)
        val artist = "a".repeat(100)
        val player = "p".repeat(100)
        val controller = FakeController("com.spotify", title = title, artist = artist)
        harness.playerName = { player }
        harness.resolver.tokenControllers["t"] = controller

        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        val frame = harness.frames.single()
        val payload = assertIs<MediaMetadataPayload>(frame.payload)
        assertTrue(payload.wasTruncated, "E05-REQ-15: the producer knows the payload was cut")

        val bytes = FrameCodec.encode(frame)
        assertEquals(MediaMetadataPayload.MAX_FRAME_BYTES, bytes.size)
        assertEquals(136, bytes.size)
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes)).frame
        assertTrue(decoded.flags.has(FrameFlags.TRUNCATED))
        val wire = assertIs<MediaMetadataPayload>(decoded.payload)
        assertEquals(48, Utf8.byteLength(wire.title))
        assertEquals("ж".repeat(24), wire.title, "truncation never splits a code point")
        assertEquals(32, Utf8.byteLength(wire.artist))
        assertEquals(48, Utf8.byteLength(wire.player))
    }

    @Test
    fun `each of the four commands is applied and acked with its commandId`() {
        val expected = mapOf(
            MediaCommand.PLAY to "play",
            MediaCommand.PAUSE to "pause",
            MediaCommand.NEXT to "next",
            MediaCommand.PREVIOUS to "previous",
        )
        expected.forEach { (command, transportCall) ->
            val harness = Harness()
            val controls = FakeTransportControls()
            val controller = FakeController("com.spotify", controls = controls)
            harness.resolver.tokenControllers["t"] = controller
            harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
            harness.frames.clear()

            harness.bridge.onCommand(command, commandId = 42)

            assertEquals(listOf(transportCall), controls.calls, "E05-REQ-27: command $command")
            val ack = assertIs<AckPayload>(harness.frames.single().payload)
            assertEquals(AckStatus.OK, ack.status)
            assertEquals(42, ack.ackedSeq, "E05-REQ-28: ack answers the command's commandId")
            assertEquals(listOf(42), harness.applied, "E05-REQ-74: the applied seam gets the same cmdId")
        }
    }

    @Test
    fun `the applied callback fires only for an OK apply of a bound command`() {
        val harness = Harness()
        val controls = FakeTransportControls()
        val controller = FakeController("com.spotify", controls = controls)
        // The controller exists but no media notification owns it.
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onCommand(MediaCommand.PLAY, commandId = 1)
        assertTrue(harness.applied.isEmpty(), "E05-REQ-36/74: no binding, no applied line")

        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()
        harness.bridge.onCommand(99, commandId = 2)
        assertTrue(harness.applied.isEmpty(), "unknown command is never applied")

        controls.result = false
        harness.bridge.onCommand(MediaCommand.PLAY, commandId = 3)
        assertTrue(harness.applied.isEmpty(), "a refused transport call is not applied")

        controls.result = true
        harness.bridge.onCommand(MediaCommand.NEXT, commandId = 4)
        assertEquals(listOf(4), harness.applied)

        val foreign = Harness()
        foreign.resolver.tokenControllers["token-foreign"] = FakeController("com.other")
        foreign.bridge.onMediaNotification("key", "com.spotify", "token-foreign", isMedia = true)
        foreign.bridge.onCommand(MediaCommand.PLAY, commandId = 6)
        assertTrue(foreign.applied.isEmpty(), "a foreign-package controller is never bound or applied")

        val noAccess = Harness(access = false)
        noAccess.bridge.onCommand(MediaCommand.PLAY, commandId = 5)
        assertTrue(noAccess.applied.isEmpty(), "no access: no applied line")
    }

    @Test
    fun `a command without a bound notification-owned controller is not applied and gets a non-ok ack`() {
        val harness = Harness()
        val controls = FakeTransportControls()
        val unbound = FakeController("com.spotify", controls = controls)
        // The controller exists in the resolver but no media notification owns it.
        harness.resolver.tokenControllers["t"] = unbound

        harness.bridge.onCommand(MediaCommand.PLAY, commandId = 7)

        assertTrue(controls.calls.isEmpty(), "E05-REQ-36: no control without an active media notification")
        val ack = assertIs<AckPayload>(harness.frames.single().payload)
        assertEquals(7, ack.ackedSeq)
        assertTrue(ack.status != AckStatus.OK)
    }

    @Test
    fun `an unknown command and a refused transport call both get a non-ok ack`() {
        val harness = Harness()
        val controls = FakeTransportControls()
        val controller = FakeController("com.spotify", controls = controls)
        harness.resolver.tokenControllers["t"] = controller
        harness.bridge.onMediaNotification("key", "com.spotify", "t", isMedia = true)
        harness.frames.clear()

        harness.bridge.onCommand(99, commandId = 8)
        val unknown = assertIs<AckPayload>(harness.frames.single().payload)
        assertEquals(AckStatus.UNKNOWN_COMMAND, unknown.status)
        assertTrue(controls.calls.isEmpty())

        harness.frames.clear()
        controls.result = false
        harness.bridge.onCommand(MediaCommand.PLAY, commandId = 9)
        val refused = assertIs<AckPayload>(harness.frames.single().payload)
        assertEquals(AckStatus.REJECTED_BY_STATE, refused.status)
        assertEquals(9, refused.ackedSeq)
    }

    @Test
    fun `a command without listener access gets a non-ok ack and no media metadata`() {
        val harness = Harness(access = false)
        harness.bridge.onCommand(MediaCommand.PLAY, commandId = 3)

        val ack = assertIs<AckPayload>(harness.frames.single().payload)
        assertEquals(3, ack.ackedSeq)
        assertTrue(ack.status != AckStatus.OK, "E05-REQ-33: unapplied command is answered non-ok")
        assertTrue(
            harness.frames.none { it.payload is MediaMetadataPayload },
            "E05-REQ-09: access loss sends no media metadata",
        )
    }

    @Test
    fun `a command with no bridge gets a non-ok ack without creating media metadata`() {
        val frames = mutableListOf<Frame>()
        var seq = 0
        PrimaryMediaBridge.handleIncomingCommand(
            command = MediaCommand.PLAY,
            commandId = 17,
            bridge = null,
            nextSeq = { seq++ },
            send = { frame -> frames += frame },
        )

        val ack = assertIs<AckPayload>(frames.single().payload)
        assertEquals(17, ack.ackedSeq)
        assertTrue(ack.status != AckStatus.OK, "E05-REQ-33: no bridge still answers")
        assertTrue(frames.none { it.payload is MediaMetadataPayload })
    }

    @Test
    fun `an unknown command with no bridge gets the unknown-command ack`() {
        val frames = mutableListOf<Frame>()
        PrimaryMediaBridge.handleIncomingCommand(
            command = 99,
            commandId = 18,
            bridge = null,
            nextSeq = { 0 },
            send = { frame -> frames += frame },
        )

        val ack = assertIs<AckPayload>(frames.single().payload)
        assertEquals(18, ack.ackedSeq)
        assertEquals(AckStatus.UNKNOWN_COMMAND, ack.status)
    }

    private class FakeRemovalTimer : RemovalTimer {
        var pendingDelayMs: Long? = null
        var pending: (() -> Unit)? = null
        var scheduledCount: Int = 0
        var cancelledCount: Int = 0

        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            scheduledCount += 1
            pendingDelayMs = delayMs
            pending = action
            var cancelled = false
            return {
                if (!cancelled) {
                    cancelled = true
                    cancelledCount += 1
                    pending = null
                }
            }
        }

        /** Fires the one-shot task as a delayed coroutine would. */
        fun fire() {
            val action = pending ?: return
            pending = null
            action()
        }
    }

    private class Harness(
        access: Boolean = true,
        ownPackage: String = "",
    ) {
        val resolver = FakeResolver()
        val frames = mutableListOf<Frame>()
        val applied = mutableListOf<Int>()
        val timer = FakeRemovalTimer()
        var access: Boolean = access
        var playerName: (String) -> String = { "Player $it" }
        private var seq: Int = 0

        val bridge = PrimaryMediaBridge(
            resolver = resolver,
            nextSeq = { seq++ },
            send = { frame -> frames += frame },
            playerName = { packageName -> playerName(packageName) },
            hasAccess = { this.access },
            ownPackage = ownPackage,
            removalTimer = timer,
            onApplied = { commandId -> applied += commandId },
        )
    }

    private class FakeResolver : MediaSessionResolver {
        val tokenControllers = mutableMapOf<Any, MediaSessionController>()
        val packageControllers = mutableMapOf<String, MediaSessionController>()
        var tokenCalls: Int = 0
        var packageCalls: Int = 0

        override fun controllerForToken(token: Any): MediaSessionController? {
            tokenCalls += 1
            return tokenControllers[token]
        }

        override fun controllerForPackage(packageName: String): MediaSessionController? {
            packageCalls += 1
            return packageControllers[packageName]
        }
    }

    private class FakeTransportControls(
        var result: Boolean = true,
    ) : MediaTransportControls {
        val calls: MutableList<String> = mutableListOf()

        override fun play(): Boolean {
            calls += "play"
            return result
        }

        override fun pause(): Boolean {
            calls += "pause"
            return result
        }

        override fun skipToNext(): Boolean {
            calls += "next"
            return result
        }

        override fun skipToPrevious(): Boolean {
            calls += "previous"
            return result
        }
    }

    private class FakeController(
        override val packageName: String,
        var title: String = "",
        var artist: String = "",
        var playback: MediaPlayback = MediaPlayback.PLAYING,
        var controls: MediaTransportControls? = FakeTransportControls(),
    ) : MediaSessionController {
        val callbacks: MutableList<MediaSessionCallback> = mutableListOf()
        var released: Boolean = false

        override fun metadata(): MediaMetadataFacts = MediaMetadataFacts(title = title, artist = artist)

        override fun playback(): MediaPlayback = playback

        override fun transportControls(): MediaTransportControls? = controls

        override fun registerCallback(callback: MediaSessionCallback) {
            callbacks += callback
        }

        override fun unregisterCallback(callback: MediaSessionCallback) {
            callbacks -= callback
        }

        override fun release() {
            released = true
            callbacks.clear()
        }

        fun metadataChanged() {
            callbacks.toList().forEach { it.onMetadataChanged() }
        }

        fun playbackChanged() {
            callbacks.toList().forEach { it.onPlaybackStateChanged() }
        }

        fun destroyed() {
            callbacks.toList().forEach { it.onSessionDestroyed() }
        }
    }
}
