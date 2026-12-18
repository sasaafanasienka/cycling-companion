package com.velocompanion.companion.ride

import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.journal.JournalDevice
import com.velocompanion.companion.journal.JournalEvent
import com.velocompanion.companion.journal.JournalFormat
import com.velocompanion.companion.journal.JournalMeasure
import com.velocompanion.companion.journal.JournalMetric
import com.velocompanion.companion.journal.ParsedJournalLine
import com.velocompanion.companion.journal.SessionJournal
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * E05-REQ-73/76/82 through the real companion path: `CompanionRideFeed` ->
 * `RideSession` -> `RideEventSink` -> local `CompanionJournal`. The tests use
 * virtual time and a temp file; no phone, BLE or telemetry is involved.
 *
 * The `tap` line is written only after an accepted outbound enqueue in an open
 * session adopted from `ride_session`; rejected/blocked commands, a session
 * without `ride_session` and lines after `ride_end` write nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaJournalRideTest {

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private class Harness(private val scope: TestScope) {
        val scheduler: TestCoroutineScheduler = scope.testScheduler
        val clock = VirtualClock(scheduler)
        val dir: File = Files.createTempDirectory("velo-media-ride").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        val journal = CompanionJournal(sessionJournal, clock)
        val sentCommands: MutableList<Pair<Int, Int>> = mutableListOf()
        var accept: Boolean = true
        val feed = CompanionRideFeed().apply {
            attachJournal(journal)
            mediaCommandSink = { command, commandId ->
                sentCommands += command to commandId
                accept
            }
        }
        val session = RideSession(
            clock = clock,
            frames = feed,
            wallClock = { "14:32" },
            sendMediaCommand = feed::sendMediaCommand,
        )
        val id = 0x8f14e45fceea167aUL
        private var seq = 0

        fun start(adopt: Boolean = true) {
            session.start(scope.backgroundScope)
            scope.runCurrent()
            if (adopt) {
                feed.onFrame(rideSessionFrame())
                scope.runCurrent()
            }
        }

        fun adopt() {
            feed.onFrame(rideSessionFrame())
            scope.runCurrent()
        }

        fun emitMedia() {
            feed.onFrame(
                Frame(
                    seq = seq++,
                    version = Version.V2_1,
                    payload = MediaMetadataPayload(
                        state = MediaPlaybackState.PLAYING,
                        player = "Spotify",
                        title = "Плот",
                        artist = "Земфира",
                    ),
                ),
            )
            scope.runCurrent()
        }

        fun ack(commandId: Int) {
            feed.onFrame(
                Frame(
                    seq = seq++,
                    version = Version.V2_1,
                    payload = AckPayload(ackedSeq = commandId, status = 0),
                ),
            )
            scope.runCurrent()
        }

        fun endRide() {
            feed.onFrame(
                Frame(
                    seq = seq++,
                    version = Version.V2_1,
                    payload = RideControlPayload(action = RideAction.END),
                ),
            )
            scope.runCurrent()
        }

        private fun rideSessionFrame(): Frame = Frame(
            seq = seq++,
            version = Version.V2_1,
            payload = RideSessionPayload(sessionId = id),
        )

        fun lines(): List<ParsedJournalLine> =
            sessionJournal.exportText().lines().filter { it.isNotBlank() }
                .map { assertNotNull(JournalFormat.parse(it)) }

        fun taps(): List<ParsedJournalLine> = lines().filter { it.event == "tap" }
    }

    @Test
    fun `an accepted command writes one tap with the same cmdId and no track text`() = runTest {
        val h = Harness(this)
        h.start()
        advanceTimeBy(100)
        runCurrent()
        h.emitMedia()

        assertTrue(h.session.onMediaCommand(MediaRemoteCommand.PAUSE))
        runCurrent()
        assertEquals(listOf(2 to 1), h.sentCommands, "the wire carries the command and its commandId")
        var taps = h.taps()
        assertEquals(1, taps.size)
        assertEquals("tap", taps.single().event)
        assertEquals("8f14e45fceea167a", taps.single().session)
        assertEquals("companion", taps.single().device)
        assertEquals("1", taps.single().metric("cmdId"))
        assertEquals(100L, taps.single().mono)
        assertEquals(listOf("cmdId"), taps.single().metrics.map { it.key })

        h.ack(commandId = 1)
        advanceTimeBy(50)
        runCurrent()
        assertTrue(h.session.onMediaCommand(MediaRemoteCommand.NEXT))
        runCurrent()
        taps = h.taps()
        assertEquals(2, taps.size)
        assertEquals(listOf("1", "2"), taps.map { it.metric("cmdId") })
        assertEquals(listOf(100L, 150L), taps.map { it.mono })

        val text = h.sessionJournal.exportText()
        listOf("Плот", "Земфира", "Spotify").forEach { sentinel ->
            assertFalse(text.contains(sentinel), "journal leaked $sentinel")
        }
    }

    @Test
    fun `a rejected enqueue and a blocked second tap write no tap`() = runTest {
        val h = Harness(this)
        h.start()
        advanceTimeBy(100)
        runCurrent()
        h.emitMedia()

        h.accept = false
        assertFalse(h.session.onMediaCommand(MediaRemoteCommand.PAUSE))
        runCurrent()
        assertEquals(1, h.sentCommands.size, "the rejected send was attempted once")
        assertTrue(h.taps().isEmpty(), "a rejected enqueue writes no tap")

        h.accept = true
        assertTrue(h.session.onMediaCommand(MediaRemoteCommand.PAUSE))
        runCurrent()
        assertEquals(1, h.taps().size)
        assertFalse(h.session.onMediaCommand(MediaRemoteCommand.NEXT), "pending command blocks the second tap")
        runCurrent()
        assertEquals(1, h.taps().size, "the blocked second tap writes no line")
        assertEquals(2, h.sentCommands.size)
    }

    @Test
    fun `no command without metadata and no tap before ride_session or after ride_end`() = runTest {
        val h = Harness(this)
        h.start(adopt = false)
        advanceTimeBy(100)
        runCurrent()
        assertFalse(h.session.onMediaCommand(MediaRemoteCommand.PLAY), "no metadata: no command")
        assertTrue(h.sentCommands.isEmpty())
        assertTrue(h.taps().isEmpty())

        h.emitMedia()
        assertTrue(h.session.onMediaCommand(MediaRemoteCommand.PAUSE), "the command itself can still be sent")
        runCurrent()
        assertEquals(1, h.sentCommands.size)
        assertTrue(h.taps().isEmpty(), "no adopted ride_session: no ride-scoped tap")
        h.ack(commandId = 1)

        h.adopt()
        advanceTimeBy(50)
        runCurrent()
        assertTrue(h.session.onMediaCommand(MediaRemoteCommand.NEXT))
        runCurrent()
        assertEquals(1, h.taps().size)
        assertEquals("8f14e45fceea167a", h.taps().single().session)
        assertEquals("2", h.taps().single().metric("cmdId"))

        h.endRide()
        assertFalse(h.session.onMediaCommand(MediaRemoteCommand.PLAY), "ride end clears media")
        runCurrent()
        assertEquals(1, h.taps().size, "no tap after ride_end")
    }

    @Test
    fun `real companion tap merged with a synthetic primary applied gives the OKR-5 gap`() = runTest {
        val h = Harness(this)
        h.start()
        h.journal.onTimeSync(offsetMillis = 0L, rttMillis = 5L, monoMillis = 0L)
        advanceTimeBy(100)
        runCurrent()
        h.emitMedia()
        assertTrue(h.session.onMediaCommand(MediaRemoteCommand.PAUSE))
        runCurrent()
        val commandId = h.sentCommands.single().second

        val primaryText = listOf(
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 0L,
                device = JournalDevice.PRIMARY,
                session = h.id,
                event = JournalEvent.SESSION_START,
            ),
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 300L,
                device = JournalDevice.PRIMARY,
                session = h.id,
                event = JournalEvent.APPLIED,
                metrics = listOf(JournalMetric("cmdId", commandId.toString())),
            ),
        ).joinToString("\n") + "\n"

        val result = JournalMeasure.measure(primaryText, h.sessionJournal.exportText())
        assertEquals(1, result.okr5.samples)
        assertEquals(listOf(200L), result.okr5.gapsMillis)
        assertEquals(200L, result.okr5.p95Millis)
        assertTrue(result.okr5.passable)
        assertTrue(result.okr5.good)
        assertFalse(result.okr5.excellent)
        assertTrue(result.okr5.missingTap.isEmpty())
        assertTrue(result.okr5.missingApplied.isEmpty())
        assertEquals(1, result.okr7.rides)
        assertEquals(1, result.okr7.ridesWithBarCommand, "OKR-7 counts the same companion tap")
    }
}
