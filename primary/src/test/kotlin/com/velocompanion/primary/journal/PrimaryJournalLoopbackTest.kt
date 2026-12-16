package com.velocompanion.primary.journal

import com.velocompanion.primary.ble.loopbackPair
import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.primary.platform.WallClock
import com.velocompanion.primary.session.BatterySource
import com.velocompanion.primary.session.RideMetricsEngine
import com.velocompanion.primary.session.RideSessionController
import com.velocompanion.primary.session.RideSessionSync
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.payload.RideSessionPayload
import java.nio.file.Files
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Loopback proof of the primary journal over the real session controller
 * (E01-REQ-93/94/103/109, ADR-015): one `session_start` per ride, the same id
 * across a mid-ride reconnect, one manual `reconnect`, `ride_end` on end, and
 * a new id on the next ride.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PrimaryJournalLoopbackTest {

    @Test
    fun `loopback ride writes session start reconnect ride end and a new id on the next ride`() = runTest {
        val dir = Files.createTempDirectory("velo-primary-loopback").toFile()
        val clock = VirtualClock(testScheduler)
        val wall = WallClock { 1_796_894_042_418L }
        val sessionJournal = SessionJournal(dir, JournalDevice.PRIMARY, clock, wall)
        val primaryJournal = PrimaryJournal(sessionJournal, clock)
        val generated = mutableListOf<ULong>()
        val ids = listOf(42uL, 43uL)
        var seq = 0

        val (primary, companion) = loopbackPair(random = Random(7))
        val received = mutableListOf<Frame>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            companion.incoming.collect { received += it }
        }
        val wire = Channel<Frame>(capacity = Channel.UNLIMITED)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            for (frame in wire) primary.send(frame)
        }
        val metrics = RideMetricsEngine(
            clock = clock,
            positionSource = object : PositionSource {
                override fun start(sink: (PositionFix) -> Unit) = Unit
                override fun stop() = Unit
            },
            battery = BatterySource { 80 },
        )
        val controller = RideSessionController(
            scope = backgroundScope,
            clock = clock,
            metrics = metrics,
            nextSeq = { seq++ },
            sendStream = { frame -> wire.trySend(frame) },
            enqueueAnnouncement = { frame -> wire.trySend(frame).isSuccess },
            newSessionId = {
                val id = ids[generated.size]
                generated += id
                id
            },
            onSessionStarted = { id, mono -> primaryJournal.onSessionStarted(id, mono) },
            onSessionEnded = { id, mono -> primaryJournal.onSessionEnded(id, mono) },
        )

        val link1 = Any()
        assertEquals(
            RideSessionSync.Started,
            controller.sync(nowMillis = 0L, link = link1, ready = true, peerSupportsRideSession = true),
        )
        runCurrent()
        assertEquals(42uL, (received.first().payload as RideSessionPayload).sessionId)
        assertTrue(received.first().type == FrameType.RIDE_SESSION)

        // Mid-ride reconnect: same id, no second session_start, one manual reconnect.
        controller.onLinkLost()
        assertEquals(
            RideSessionSync.Duplicated,
            controller.sync(nowMillis = 1_000L, link = Any(), ready = true, peerSupportsRideSession = true),
        )
        primaryJournal.onManualReconnect(1_200L)
        runCurrent()
        assertEquals(42uL, (received.last { it.type == FrameType.RIDE_SESSION }.payload as RideSessionPayload).sessionId)
        assertEquals(1, generated.size)

        // End ride then start a new one: new random id.
        controller.end(notifyPeer = true, nowMillis = 2_000L)
        assertTrue(received.any { it.type == FrameType.RIDE_CONTROL })
        controller.onStartRequested()
        assertEquals(
            RideSessionSync.Started,
            controller.sync(nowMillis = 3_000L, link = Any(), ready = true, peerSupportsRideSession = true),
        )
        runCurrent()

        val lines = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(
            listOf("session_start", "reconnect", "ride_end", "session_start"),
            lines.map { it.event },
        )
        assertEquals(
            listOf("000000000000002a", "000000000000002a", "000000000000002a", "000000000000002b"),
            lines.map { it.session },
        )
        assertEquals(1, lines.count { it.event == "reconnect" })
        assertEquals(43uL, (received.last { it.type == FrameType.RIDE_SESSION }.payload as RideSessionPayload).sessionId)
        assertEquals(2, generated.size)
    }

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }
}
