package com.velocompanion.companion.ride

import com.velocompanion.companion.media.MediaMetadata
import com.velocompanion.companion.media.MediaPlayback
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.media.MediaSignal
import com.velocompanion.companion.notifications.NotificationSignal
import com.velocompanion.companion.notifications.NotificationSignalKind
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.ui.theme.VeloTimings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * JVM proof of the companion media card and command lifecycle of E05 s01
 * (E05-REQ-17..35, 41, 44..49): the existing center-stage arbiter at priority
 * 700, the 3 s no-player state, one pending command, ack/timeout/rejection
 * handling, and the absence of s02 collapse/return timers.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaRideSessionTest {

    @Test
    fun `initially the rail has the player button and no media card`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)

        assertTrue(session.state.value.rail.playerButtonVisible, "E05-REQ-24: player button in the rail")
        assertNull(session.state.value.media)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `active metadata becomes the full card at priority 700`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)

        val state = session.state.value
        assertEquals(ResidentKind.Media, state.resident.kind)
        assertEquals(700, state.resident.priority, "E05-REQ-41: media card at priority 700")
        assertEquals(SpeedStage.B, state.stage)
        val card = assertNotNull(state.media)
        assertEquals("Плот", card.title)
        assertEquals("Земфира", card.artist)
        assertEquals("Spotify", card.player)
        assertTrue(card.playing)
        assertTrue(card.buttonsEnabled)
    }

    @Test
    fun `empty title is unknown track with active buttons`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source, title = "", artist = "")

        val card = assertNotNull(session.state.value.media)
        assertEquals("Неизвестный трек", card.title)
        assertEquals("", card.artist)
        assertTrue(card.buttonsEnabled, "E05-REQ-18: buttons stay active")
    }

    @Test
    fun `paused media stays full until the 8 s dwell and keeps the play state`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source, playback = MediaPlayback.PAUSED)

        assertFalse(assertNotNull(session.state.value.media).playing)
        assertTrue(assertNotNull(session.state.value.media).buttonsEnabled)
        advanceTimeBy(7_999)
        runCurrent()
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        assertNotNull(session.state.value.media, "E05-REQ-62: pausing does not collapse the card")
        assertEquals(StagePhase.Steady(session.state.value.resident), session.state.value.phase)

        advanceTimeBy(1)
        runCurrent()
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertNull(session.state.value.media, "E05-REQ-50: the full card collapses after 8 s")
        assertTrue(session.state.value.stripVisible, "E05-REQ-62: the paused session keeps a surface")
        assertNotNull(session.state.value.mediaStrip)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `no-player card appears only after the player tap and lasts three seconds`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        assertNull(session.state.value.media, "E05-REQ-23: no card before the tap")

        assertTrue(session.onPlayerClick())
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()

        val card = assertNotNull(session.state.value.media)
        assertEquals("Нет активного плеера", card.title)
        assertEquals("Запусти музыку на основном телефоне", card.artist)
        assertTrue(card.noActivePlayer)
        assertFalse(card.buttonsEnabled, "E05-REQ-22: transport buttons are disabled")

        // The tap started the 3 s clock; 2 999 ms after it the card is still there.
        advanceTimeBy((VeloTimings.MEDIA_NO_PLAYER_MS - VeloTimings.CARD_EXIT_MS - VeloTimings.STAGE_ENTER_MS - 1).toLong())
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-21: still visible just before 3 s")

        advanceTimeBy(1)
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertNull(session.state.value.media, "E05-REQ-21: the no-player card is gone after 3 s")
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `an active session player button collapses the full card and expands the strip`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        assertTrue(session.onPlayerClick(), "E05-REQ-70: full → strip")
        runCurrent()
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertNull(session.state.value.media)
        assertTrue(session.state.value.stripVisible, "E05-REQ-70: the strip is the collapsed form")
        assertNotNull(session.state.value.mediaStrip)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-72: the player button never sends a command")

        assertTrue(session.onPlayerClick(), "E05-REQ-71: strip → full")
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        assertNotNull(session.state.value.media)
        assertFalse(session.state.value.stripVisible)
        assertTrue(source.sentCommands.isEmpty())
    }

    @Test
    fun `a transport tap sends the wire value and commandId and blocks the second tap`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        assertTrue(session.onMediaCommand(MediaRemoteCommand.PAUSE))
        runCurrent()

        assertEquals(1, source.sentCommands.size)
        assertEquals(MediaRemoteCommand.PAUSE.wireValue, source.sentCommands.single().first)
        val commandId = source.sentCommands.single().second
        assertTrue(commandId in 1..255)
        val pending = assertNotNull(session.state.value.media)
        assertTrue(pending.pending)
        assertEquals("Применяется", pending.pendingLabel, "E05-REQ-31: pending label")
        assertFalse(pending.buttonsEnabled, "E05-REQ-30: the tapped button is blocked")

        assertFalse(session.onMediaCommand(MediaRemoteCommand.NEXT), "E05-REQ-29: no second command")
        assertEquals(1, source.sentCommands.size)

        source.emitMedia(MediaSignal.Ack(commandId = commandId, status = 0))
        runCurrent()
        val afterAck = assertNotNull(session.state.value.media)
        assertFalse(afterAck.pending)
        assertTrue(afterAck.buttonsEnabled)
        assertEquals(1, source.sentCommands.size, "ack never resends")
    }

    @Test
    fun `a non-ok ack unblocks without resending`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        assertTrue(session.onMediaCommand(MediaRemoteCommand.PLAY))
        runCurrent()
        val commandId = source.sentCommands.single().second
        assertTrue(assertNotNull(session.state.value.media).pending)

        source.emitMedia(MediaSignal.Ack(commandId = commandId, status = 3))
        runCurrent()

        assertFalse(assertNotNull(session.state.value.media).pending, "E05-REQ-34: non-ok ack unblocks")
        assertEquals(1, source.sentCommands.size)
    }

    @Test
    fun `no ack for 1_5 seconds unblocks without resending`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        assertTrue(session.onMediaCommand(MediaRemoteCommand.PREVIOUS))
        runCurrent()
        advanceTimeBy(VeloTimings.MEDIA_COMMAND_TIMEOUT_MS - 1)
        runCurrent()
        assertTrue(assertNotNull(session.state.value.media).pending)

        advanceTimeBy(1)
        runCurrent()
        assertFalse(assertNotNull(session.state.value.media).pending, "E05-REQ-32: timeout unblocks")
        assertEquals(1, source.sentCommands.size, "E05-REQ-32: no resend after timeout")
    }

    @Test
    fun `a rejected outbound enqueue is not retried and never becomes pending`() = runTest {
        val source = MediaTestSource(acceptCommands = false)
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        assertFalse(session.onMediaCommand(MediaRemoteCommand.NEXT))
        runCurrent()

        assertEquals(1, source.sentCommands.size)
        assertFalse(assertNotNull(session.state.value.media).pending)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(1, source.sentCommands.size, "E05-REQ-35: a rejected command is not resent")
    }

    @Test
    fun `a notification preempts the media card and the existing arbiter returns it`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.emitNotification(notificationPosted(1, "Аня", "Привет"))
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()

        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)
        assertNull(session.state.value.media, "E05-REQ-48: media is not painted while a notification holds the niche")

        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource))
        advanceTimeBy(
            (VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS + VeloTimings.RETURN_DELAY_MS).toLong(),
        )
        runCurrent()
        advanceTimeBy(VeloTimings.STAGE_ENTER_MS.toLong())
        runCurrent()

        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        assertNotNull(session.state.value.media, "the media card returns through the E02 arbiter")
    }

    @Test
    fun `a call preempts the media card`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.emitNotification(
            NotificationSignal.Event(
                kind = NotificationSignalKind.Call,
                notifId = 2,
                iconId = 0,
                sender = "Мама",
                text = "",
                resident = ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline),
            ),
        )
        runCurrent()
        advanceTimeBy((VeloTimings.CALL_PREEMPT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()

        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        assertEquals(900, session.state.value.resident.priority)
        assertNull(session.state.value.media)
    }

    @Test
    fun `state none hides the card after an active session`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)

        source.emitMedia(MediaSignal.Metadata(MediaMetadata(MediaPlayback.NONE, "", "", "", false)))
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()

        assertNull(session.state.value.media, "E05-REQ-49: state none hides the full card")
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `state none while a notification holds the stage removes the displaced media card`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.emitNotification(notificationPosted(1, "Аня", "Привет"))
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)

        source.emitMedia(MediaSignal.Metadata(MediaMetadata(MediaPlayback.NONE, "", "", "", false)))
        runCurrent()
        session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource)
        advanceTimeBy(1_000)
        runCurrent()

        assertNull(session.state.value.media, "E05-REQ-49: no stale media return")
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    private fun TestScope.newSession(source: MediaTestSource): RideSession {
        val session = RideSession(
            clock = VirtualClock(testScheduler),
            frames = source,
            wallClock = { "14:32" },
            sendMediaCommand = source::sendMediaCommand,
        )
        session.start(backgroundScope)
        runCurrent()
        return session
    }

    private fun TestScope.activateMedia(
        session: RideSession,
        source: MediaTestSource,
        title: String = "Плот",
        artist: String = "Земфира",
        playback: MediaPlayback = MediaPlayback.PLAYING,
    ) {
        source.emitMedia(
            MediaSignal.Metadata(
                MediaMetadata(
                    playback = playback,
                    player = "Spotify",
                    title = title,
                    artist = artist,
                    truncated = false,
                ),
            ),
        )
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
    }

    private fun notificationPosted(
        notifId: Int,
        sender: String,
        text: String,
    ): NotificationSignal.Event = NotificationSignal.Event(
        kind = NotificationSignalKind.Posted,
        notifId = notifId,
        iconId = 0,
        sender = sender,
        text = text,
        resident = ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
    )

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class MediaTestSource(
        private val acceptCommands: Boolean = true,
    ) : RideFrameSource {

        private val _link = MutableStateFlow(
            LinkSnapshot(
                hasLink = true,
                primaryBattery = 84,
                companionBattery = 61,
                gps = GpsState.ThreeD,
            ),
        )
        override val link: StateFlow<LinkSnapshot> = _link

        private val _telemetry = MutableSharedFlow<TelemetryFrame>(extraBufferCapacity = 16)
        override val telemetry: Flow<TelemetryFrame> = _telemetry

        private val _rideEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val rideEnded: Flow<Unit> = _rideEnded

        private val _filterVerdict = MutableStateFlow<Int?>(null)
        override val filterVerdict: StateFlow<Int?> = _filterVerdict

        private val _notifications = MutableSharedFlow<NotificationSignal>(extraBufferCapacity = 16)
        override val notifications: Flow<NotificationSignal> = _notifications

        private val _media = MutableSharedFlow<MediaSignal>(extraBufferCapacity = 16)
        override val media: Flow<MediaSignal> = _media

        val sentCommands: MutableList<Pair<Int, Int>> = mutableListOf()

        fun emitMedia(signal: MediaSignal) {
            _media.tryEmit(signal)
        }

        fun emitNotification(signal: NotificationSignal) {
            _notifications.tryEmit(signal)
        }

        override fun sendMediaCommand(command: Int, commandId: Int): Boolean {
            sentCommands += command to commandId
            return acceptCommands
        }
    }
}
