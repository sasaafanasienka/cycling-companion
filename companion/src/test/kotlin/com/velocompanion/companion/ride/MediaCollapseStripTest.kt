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
 * JVM proof of E05 s02 (E05-REQ-50..72) on the fake clock: the 8 s full-card
 * dwell starts at full opacity, collapses to the non-resident strip, resets
 * on any card tap, expands on a strip tap/player button, stays on pause, hides
 * both forms under a notification/call and returns after 600 ms in the form it
 * had, and leaves permanently only on `state = none`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaCollapseStripTest {

    @Test
    fun `the 8 s dwell starts only at full opacity and collapses to the strip`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        source.emitMedia(MediaSignal.Metadata(mediaMetadata()))
        runCurrent()

        // The card is still entering: it is not at full opacity yet, so the
        // collapse timer must not start here (E05-REQ-51).
        assertNull(session.state.value.media)
        advanceTimeBy((VeloTimings.CARD_EXIT_MS - 1).toLong())
        runCurrent()
        assertNull(session.state.value.media)
        advanceTimeBy(1)
        runCurrent()
        assertNotNull(session.state.value.media)
        assertTrue(session.state.value.phase is StagePhase.Entering)
        advanceTimeBy(VeloTimings.STAGE_ENTER_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady)
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)

        // 8 s after full opacity (not 8 s after the frame arrived) it is still
        // full; the timer would already have fired if it had started at 180 ms.
        advanceTimeBy(7_999)
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-50: still full just before 8 s")
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripRequested, "E05-REQ-50: the collapse began")
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertNull(session.state.value.media, "E05-REQ-50: the full card is gone")
        assertTrue(session.state.value.stripVisible, "E05-REQ-50: the strip is visible")
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind, "E05-REQ-56: strip is not a resident")
        assertEquals(SpeedStage.A, session.state.value.stage, "E05-REQ-60: strip keeps stage A")
        val strip = assertNotNull(session.state.value.mediaStrip)
        assertEquals("Плот", strip.title, "E05-REQ-55: strip track")
        assertEquals("Земфира", strip.artist, "E05-REQ-55: strip artist")
        assertTrue(strip.playing)
        assertTrue(strip.buttonsEnabled)
    }

    @Test
    fun `any tap on the full card restarts its 8 seconds`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)

        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(session.onMediaCardTap(), "E05-REQ-52: a card body tap resets the dwell")
        runCurrent()
        advanceTimeBy(3_000)
        runCurrent()
        assertNotNull(session.state.value.media, "the original 8 s deadline was reset")
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        advanceTimeBy(4_999)
        runCurrent()
        assertNotNull(session.state.value.media, "still full just before the new 8 s")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripRequested)
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.stripVisible)
    }

    @Test
    fun `a transport tap on the full card also restarts the dwell`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(session.onMediaCommand(MediaRemoteCommand.NEXT))
        runCurrent()
        assertEquals(1, source.sentCommands.size)
        advanceTimeBy(3_000)
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-52: a transport tap resets the dwell")
        advanceTimeBy(4_999)
        runCurrent()
        assertNotNull(session.state.value.media)
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripRequested)
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.stripVisible)
    }

    @Test
    fun `a strip tap expands the full card for a fresh 8 seconds`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        assertTrue(session.state.value.stripVisible)
        assertNull(session.state.value.media)

        assertTrue(session.onMediaStripTap(), "E05-REQ-53: tapping the strip expands it")
        runCurrent()
        assertFalse(session.state.value.stripVisible)
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        assertNotNull(session.state.value.media)
        assertEquals(SpeedStage.B, session.state.value.stage, "full card returns the stage B")
        assertNull(session.state.value.mediaStrip)

        advanceTimeBy(7_999)
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-53: the expanded card gets a fresh 8 s")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripRequested)
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.stripVisible)
    }

    @Test
    fun `the strip play pause button sends the command without expanding`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        source.sentCommands.clear()

        assertTrue(session.onMediaCommand(MediaRemoteCommand.PAUSE), "E05-REQ-54")
        runCurrent()
        assertEquals(1, source.sentCommands.size)
        assertEquals(MediaRemoteCommand.PAUSE.wireValue, source.sentCommands.single().first)
        val strip = assertNotNull(session.state.value.mediaStrip)
        assertTrue(strip.pending)
        assertEquals("Применяется", strip.pendingLabel)
        assertFalse(strip.buttonsEnabled, "E05-REQ-101: all three strip buttons are blocked while pending")
        assertTrue(session.state.value.stripVisible, "E05-REQ-54: the button does not expand")
        assertNull(session.state.value.media)

        advanceTimeBy(500)
        runCurrent()
        assertTrue(session.state.value.stripVisible, "the strip stays while the ack is pending")
        source.emitMedia(MediaSignal.Ack(commandId = source.sentCommands.single().second, status = 0))
        runCurrent()
        assertFalse(assertNotNull(session.state.value.mediaStrip).pending)
        assertTrue(session.state.value.stripVisible)
    }

    @Test
    fun `every strip transport command is sent without expanding and the strip stays`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        source.sentCommands.clear()

        // E05-REQ-96, 99, 101: previous, play, next and pause all leave the
        // strip in place, and each pending command blocks all three controls.
        listOf(
            MediaRemoteCommand.PREVIOUS,
            MediaRemoteCommand.PLAY,
            MediaRemoteCommand.NEXT,
            MediaRemoteCommand.PAUSE,
        ).forEach { command ->
            assertTrue(session.onMediaCommand(command), "$command is accepted in the strip")
            runCurrent()
            val sent = source.sentCommands.last()
            assertEquals(command.wireValue, sent.first)
            assertTrue(session.state.value.stripVisible, "$command does not expand the strip")
            assertNull(session.state.value.media)
            val pendingStrip = assertNotNull(session.state.value.mediaStrip)
            assertFalse(pendingStrip.buttonsEnabled, "E05-REQ-101: pending blocks the strip")
            source.emitMedia(MediaSignal.Ack(commandId = sent.second, status = 0))
            runCurrent()
            assertTrue(assertNotNull(session.state.value.mediaStrip).buttonsEnabled)
        }
        assertEquals(4, source.sentCommands.size)
    }

    @Test
    fun `a metadata update keeps the full card and its form in place`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        val startedAt = testScheduler.currentTime

        advanceTimeBy(2_000)
        runCurrent()
        source.emitMedia(
            MediaSignal.Metadata(
                mediaMetadata(
                    title = "Второй трек",
                    artist = "Другой исполнитель",
                    player = "Яндекс Музыка",
                ),
            ),
        )
        runCurrent()
        val card = assertNotNull(session.state.value.media)
        assertEquals("Второй трек", card.title, "E05-REQ-91: title updates in place")
        assertEquals("Другой исполнитель", card.artist, "E05-REQ-91: artist updates in place")
        assertEquals("Яндекс Музыка", card.player, "E05-REQ-91: player updates in place")
        assertTrue(card.playing)
        assertEquals(ResidentKind.Media, session.state.value.resident.kind, "E05-REQ-92: same form")
        assertFalse(session.state.value.stripVisible)
        assertNull(session.state.value.mediaStrip)

        // The update was not a new session and did not restart the 8 s dwell.
        advanceTimeBy(startedAt + 8_000 - testScheduler.currentTime - 1)
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-92: metadata does not reset the dwell")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripRequested)
    }

    @Test
    fun `a metadata update in the strip keeps the strip and updates it in place`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)

        source.emitMedia(
            MediaSignal.Metadata(
                mediaMetadata(
                    title = "Второй трек",
                    artist = "Другой исполнитель",
                    player = "Яндекс Музыка",
                ),
            ),
        )
        runCurrent()
        val strip = assertNotNull(session.state.value.mediaStrip)
        assertEquals("Второй трек", strip.title, "E05-REQ-91: the strip title updates in place")
        assertEquals("Другой исполнитель", strip.artist)
        assertTrue(strip.playing)
        assertTrue(strip.buttonsEnabled)
        assertTrue(session.state.value.stripVisible, "E05-REQ-92: the strip is not expanded or hidden")
        assertNull(session.state.value.media, "E05-REQ-92: no full card is created")
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `a pause does not restart or shorten the full card's 8 seconds`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        val startedAt = testScheduler.currentTime

        advanceTimeBy(3_000)
        runCurrent()
        source.emitMedia(
            MediaSignal.Metadata(MediaMetadata(MediaPlayback.PAUSED, "Spotify", "Плот", "Земфира", false)),
        )
        runCurrent()
        assertFalse(assertNotNull(session.state.value.media).playing, "E05-REQ-62: only the glyph changes")
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)

        val untilOriginalDeadline = startedAt + 8_000 - testScheduler.currentTime - 1
        advanceTimeBy(untilOriginalDeadline)
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-62: pause does not restart the timer")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripRequested, "E05-REQ-62: the card keeps its own 8 s")
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.stripVisible)
        assertFalse(assertNotNull(session.state.value.mediaStrip).playing)
    }

    @Test
    fun `a pause in the strip keeps the strip`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        assertTrue(session.state.value.stripVisible)

        source.emitMedia(
            MediaSignal.Metadata(MediaMetadata(MediaPlayback.PAUSED, "Spotify", "Плот", "Земфира", false)),
        )
        runCurrent()
        assertTrue(session.state.value.stripVisible, "E05-REQ-62: strip remains a strip")
        assertNull(session.state.value.media)
        assertFalse(assertNotNull(session.state.value.mediaStrip).playing)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(session.state.value.stripVisible, "E05-REQ-62: pause never hides the strip")
    }

    @Test
    fun `a notification hides the strip immediately and returns it after 600 ms`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        source.sentCommands.clear()

        source.emitNotification(notificationPosted(1, "Аня", "Привет"))
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-64: both forms yield to a notification")
        assertFalse(session.state.value.stripRequested)
        assertNull(session.state.value.mediaStrip)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-65: hiding never pauses the primary")

        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)
        assertFalse(session.state.value.stripVisible)

        val dismissedAt = testScheduler.currentTime
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource))
        advanceTimeBy((VeloTimings.RETURN_DELAY_MS - 1).toLong())
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-66: not before 600 ms")
        val remaining = dismissedAt + VeloTimings.RETURN_DELAY_MS - testScheduler.currentTime
        advanceTimeBy(remaining)
        runCurrent()
        assertTrue(session.state.value.stripVisible, "E05-REQ-66: strip returns after 600 ms")
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind, "E05-REQ-56: still not a resident")
        assertNotNull(session.state.value.mediaStrip)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-65: still no pause command")
    }

    @Test
    fun `a queued notification keeps the strip hidden until the last card has gone`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)

        source.emitNotification(notificationPosted(1, "Аня", "Привет"))
        source.emitNotification(notificationPosted(2, "Работа", "Совещание"))
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)

        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource))
        runCurrent()
        advanceTimeBy(599)
        runCurrent()
        assertFalse(session.state.value.stripVisible, "the second card cancels the strip restore")
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind, "second notification is up")
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource))
        runCurrent()
        advanceTimeBy((VeloTimings.RETURN_DELAY_MS - 1).toLong())
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-66: the last card's 600 ms are not over")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripVisible, "E05-REQ-66: strip returns after the last card")
    }

    @Test
    fun `a notification yields the full card and the arbiter restores it after 600 ms with fresh 8 s`() =
        runTest {
            val source = MediaTestSource()
            val session = newSession(source)
            activateMedia(session, source)
            source.sentCommands.clear()

            advanceTimeBy(2_000)
            runCurrent()
            source.emitNotification(notificationPosted(1, "Аня", "Привет"))
            runCurrent()
            advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
            runCurrent()
            assertEquals(ResidentKind.Notification, session.state.value.resident.kind)
            assertNull(session.state.value.media, "E05-REQ-64: full card yields")
            assertFalse(session.state.value.stripVisible, "E05-REQ-64: strip is not shown under the card")
            assertTrue(source.sentCommands.isEmpty(), "E05-REQ-65")

            val dismissedAt = testScheduler.currentTime
            assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource))
            advanceTimeBy((VeloTimings.RETURN_DELAY_MS - 1).toLong())
            runCurrent()
            assertNull(session.state.value.media, "E05-REQ-66: not before 600 ms")
            assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
            advanceTimeBy(dismissedAt + VeloTimings.RETURN_DELAY_MS - testScheduler.currentTime)
            runCurrent()
            assertNotNull(session.state.value.media, "E05-REQ-66: full card returns after 600 ms")
            assertTrue(session.state.value.phase is StagePhase.Entering, "E02's return entry is intact")
            assertEquals(ResidentKind.Media, session.state.value.resident.kind)

            advanceTimeBy(VeloTimings.CARD_ENTER_MS.toLong())
            runCurrent()
            assertTrue(session.state.value.phase is StagePhase.Steady)
            advanceTimeBy(7_999)
            runCurrent()
            assertNotNull(session.state.value.media, "E05-REQ-67: the restored full card gets a fresh 8 s")
            advanceTimeBy(1)
            runCurrent()
            assertTrue(session.state.value.stripRequested)
            advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
            runCurrent()
            assertTrue(session.state.value.stripVisible)
            assertTrue(source.sentCommands.isEmpty(), "E05-REQ-65: the session was never paused")
        }

    @Test
    fun `a call hides the full card within 120 ms and restores it after 600 ms`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        source.emitNotification(callEvent(5, "Мама"))
        runCurrent()
        advanceTimeBy((VeloTimings.CALL_PREEMPT_MS - 1).toLong())
        runCurrent()
        assertNotNull(session.state.value.media, "the losing card is still painted during its exit")
        advanceTimeBy(1)
        runCurrent()
        assertNull(session.state.value.media, "E05-REQ-64: the call hides the full card within 120 ms")
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        assertFalse(session.state.value.stripVisible)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-65")

        advanceTimeBy(VeloTimings.STAGE_ENTER_MS.toLong())
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        source.emitNotification(removed(5))
        runCurrent()
        advanceTimeBy((VeloTimings.RETURN_DELAY_MS - 1).toLong())
        runCurrent()
        assertNull(session.state.value.media, "E05-REQ-66: not before 600 ms")
        advanceTimeBy(1)
        runCurrent()
        assertNotNull(session.state.value.media, "E05-REQ-66: full card returns after 600 ms")
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-65: the call never paused the session")
    }

    @Test
    fun `a call hides the strip and returns it after 600 ms`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)

        source.emitNotification(callEvent(6, "Мама"))
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-64: the strip hides for the call")
        assertFalse(session.state.value.stripRequested)
        advanceTimeBy((VeloTimings.CALL_PREEMPT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        assertNull(session.state.value.media)
        source.emitNotification(removed(6))
        runCurrent()
        advanceTimeBy((VeloTimings.RETURN_DELAY_MS - 1).toLong())
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-66: not before 600 ms")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.stripVisible, "E05-REQ-66: the strip returns in its own form")
        assertNull(session.state.value.media)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `state none hides the strip for good`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        assertTrue(session.state.value.stripVisible)

        source.emitMedia(
            MediaSignal.Metadata(MediaMetadata(MediaPlayback.NONE, "", "", "", false)),
        )
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-68: the strip hides on session end")
        assertFalse(session.state.value.stripRequested)
        assertNull(session.state.value.mediaStrip)
        assertNull(session.state.value.media)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        advanceTimeBy(10_000)
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-69: no strip without an active session")
        assertNull(session.state.value.mediaStrip)
    }

    @Test
    fun `state none while a notification hides the strip cancels the restore`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        collapseToStrip(session)
        source.emitNotification(notificationPosted(1, "Аня", "Привет"))
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)

        source.emitMedia(
            MediaSignal.Metadata(MediaMetadata(MediaPlayback.NONE, "", "", "", false)),
        )
        runCurrent()
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource))
        advanceTimeBy(1_000)
        runCurrent()
        assertFalse(session.state.value.stripVisible, "E05-REQ-69: no stale strip return")
        assertNull(session.state.value.mediaStrip)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `the player button toggles the form without touching playback`() = runTest {
        val source = MediaTestSource()
        val session = newSession(source)
        activateMedia(session, source)
        source.sentCommands.clear()

        assertTrue(session.onPlayerClick(), "E05-REQ-70: full → strip")
        runCurrent()
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.stripVisible)
        assertNull(session.state.value.media)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-72: no command")

        assertTrue(session.onPlayerClick(), "E05-REQ-71: strip → full")
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        val card = assertNotNull(session.state.value.media)
        assertTrue(card.playing, "E05-REQ-72: the playback state is unchanged")
        assertFalse(session.state.value.stripVisible)
        assertTrue(source.sentCommands.isEmpty(), "E05-REQ-72: still no command")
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
        playback: MediaPlayback = MediaPlayback.PLAYING,
    ) {
        source.emitMedia(MediaSignal.Metadata(mediaMetadata(playback = playback)))
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
    }

    /** Let the 8 s dwell expire and wait through E02's exit and the metrics entry. */
    private fun TestScope.collapseToStrip(session: RideSession) {
        advanceTimeBy(8_000)
        runCurrent()
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
    }

    private fun mediaMetadata(
        playback: MediaPlayback = MediaPlayback.PLAYING,
        title: String = "Плот",
        artist: String = "Земфира",
        player: String = "Spotify",
    ): MediaMetadata = MediaMetadata(
        playback = playback,
        player = player,
        title = title,
        artist = artist,
        truncated = false,
    )

    private fun notificationPosted(notifId: Int, sender: String, text: String): NotificationSignal.Event =
        NotificationSignal.Event(
            kind = NotificationSignalKind.Posted,
            notifId = notifId,
            iconId = 0,
            sender = sender,
            text = text,
            resident = ResidentRequest(
                kind = ResidentKind.Notification,
                source = ResidentSource.NotificationPipeline,
            ),
        )

    private fun callEvent(notifId: Int, sender: String): NotificationSignal.Event =
        NotificationSignal.Event(
            kind = NotificationSignalKind.Call,
            notifId = notifId,
            iconId = 0,
            sender = sender,
            text = "",
            resident = ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline),
        )

    private fun removed(notifId: Int): NotificationSignal.Event =
        NotificationSignal.Event(
            kind = NotificationSignalKind.Removed,
            notifId = notifId,
            iconId = 0,
            sender = "",
            text = "",
            resident = null,
        )

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class MediaTestSource : RideFrameSource {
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
            return true
        }
    }
}
