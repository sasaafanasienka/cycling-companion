package com.velocompanion.primary.session

import com.velocompanion.primary.ble.loopbackPair
import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.payload.RideSessionPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Ride-session id and announcement ordering on the JVM (E01-REQ-108,
 * ADR-015): one id per ride, `ride_session` before the first telemetry and
 * before the reconnect duplicate, same id across reconnect and companion cold
 * start, new id on a new ride, and a refused CONTROL enqueue retried.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RideSessionControllerTest {

    @Test
    fun `a refused ride_session stays pending and retries on the next tick`() = runTest {
        val frames = mutableListOf<Frame>()
        var attempts = 0
        val harness = harness(
            enqueueAnnouncement = { frame ->
                attempts++
                if (attempts == 1) {
                    false
                } else {
                    frames += frame
                    true
                }
            },
            sendStream = { frame -> frames += frame },
        )
        val link = Any()

        assertEquals(
            RideSessionSync.Started,
            harness.controller.sync(0L, link, ready = true, peerSupportsRideSession = true),
        )
        runCurrent()
        assertTrue(harness.controller.hasPendingAnnouncement, "the first enqueue was refused")
        assertEquals(1, attempts)
        assertTrue(frames.any { it.type == FrameType.TELEMETRY })
        assertTrue(frames.none { it.type == FrameType.RIDE_SESSION })

        assertEquals(
            RideSessionSync.None,
            harness.controller.sync(100L, link, ready = true, peerSupportsRideSession = true),
        )
        runCurrent()
        assertFalse(harness.controller.hasPendingAnnouncement, "the tick retried and the queue accepted")
        assertEquals(2, attempts)
        val announcement = frames.single { it.type == FrameType.RIDE_SESSION }
        assertEquals(harness.generated.single(), (announcement.payload as RideSessionPayload).sessionId)
        assertEquals(12, FrameCodec.encode(announcement).size)

        // A repeated sync with nothing pending is a no-op: no second frame.
        assertEquals(
            RideSessionSync.None,
            harness.controller.sync(200L, link, ready = true, peerSupportsRideSession = true),
        )
        assertEquals(1, frames.count { it.type == FrameType.RIDE_SESSION })
        assertEquals(2, attempts)
    }

    @Test
    fun `a v2 0 peer gets the stream but no ride_session`() = runTest {
        val harness = harness()

        assertEquals(
            RideSessionSync.Started,
            harness.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = false),
        )
        runCurrent()

        assertTrue(harness.frames.none { it.type == FrameType.RIDE_SESSION })
        assertEquals(FrameType.TELEMETRY, harness.frames.first().type)
        assertEquals(1, harness.generated.size, "primary still creates its own id")
        assertEquals(harness.generated.single(), harness.controller.currentSessionId)
    }

    @Test
    fun `nothing starts before the allowed conditions are met`() = runTest {
        val harness = harness()
        val link = Any()

        assertEquals(
            RideSessionSync.None,
            harness.controller.sync(0L, link, ready = false, peerSupportsRideSession = true),
        )
        runCurrent()

        assertTrue(harness.frames.isEmpty())
        assertTrue(harness.generated.isEmpty(), "no id is created before the ride really starts")
        assertNull(harness.controller.currentSessionId)
    }

    @Test
    fun `an active start creates nothing and end closes the ride`() = runTest {
        val harness = harness()
        val link = Any()
        assertEquals(
            RideSessionSync.Started,
            harness.controller.sync(0L, link, ready = true, peerSupportsRideSession = true),
        )
        runCurrent()
        val firstId = harness.generated.single()

        harness.controller.onStartRequested()
        assertEquals(
            RideSessionSync.None,
            harness.controller.sync(100L, link, ready = true, peerSupportsRideSession = true),
        )
        assertEquals(1, harness.generated.size, "ride_control(start) while active creates no new id")
        assertEquals(firstId, harness.controller.currentSessionId)

        harness.controller.end(notifyPeer = false, nowMillis = 200L)
        assertFalse(harness.controller.isActive)
        assertNull(harness.controller.currentSessionId, "the ride is closed")
        assertEquals(
            RideSessionSync.None,
            harness.controller.sync(300L, link, ready = true, peerSupportsRideSession = true),
            "an ended ride does not restart by itself",
        )
        assertEquals(1, harness.generated.size)

        harness.controller.onStartRequested()
        harness.frames.clear()
        assertEquals(
            RideSessionSync.Started,
            harness.controller.sync(400L, link, ready = true, peerSupportsRideSession = true),
        )
        runCurrent()
        assertEquals(2, harness.generated.size)
        assertNotEquals(firstId, harness.generated.last())
        assertEquals(FrameType.RIDE_SESSION, harness.frames.first().type)
        assertEquals(harness.generated.last(), (harness.frames.first().payload as RideSessionPayload).sessionId)
    }

    @Test
    fun `a cold started controller has no old id and generates a new one`() = runTest {
        val ids = listOf(11uL, 22uL)
        val generated = mutableListOf<ULong>()
        val first = harness(ids = ids, generated = generated)
        assertEquals(
            RideSessionSync.Started,
            first.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
        )
        assertEquals(11uL, first.controller.currentSessionId)

        val cold = harness(ids = ids, generated = generated)
        assertNull(cold.controller.currentSessionId, "nothing is persisted across a process")
        assertEquals(
            RideSessionSync.Started,
            cold.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
        )
        assertEquals(22uL, cold.controller.currentSessionId)
        assertNotEquals(first.controller.currentSessionId, cold.controller.currentSessionId)
    }

    @Test
    fun `a new link is not streaming until sync has announced the session`() = runTest {
        val harness = harness()
        val link1 = Any()
        assertEquals(
            RideSessionSync.Started,
            harness.controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
        )
        assertTrue(harness.controller.isStreamingOn(link1))

        harness.controller.onLinkLost()
        assertFalse(harness.controller.isStreamingOn(link1), "the old link is no longer the stream target")
        val link2 = Any()
        assertFalse(harness.controller.isStreamingOn(link2), "ticks wait for the hello and sync")

        assertEquals(
            RideSessionSync.Duplicated,
            harness.controller.sync(0L, link2, ready = true, peerSupportsRideSession = true),
        )
        assertTrue(harness.controller.isStreamingOn(link2), "after the announcement/duplicate the link streams")
        assertFalse(harness.controller.isStreamingOn(link1))
    }

    @Test
    fun `loopback ride announces before telemetry and keeps the id across reconnect and companion cold start`() =
        runTest {
            val (primary, companion) = loopbackPair(random = Random(7))
            val received = mutableListOf<Frame>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                companion.incoming.collect { received += it }
            }
            val wire = Channel<Frame>(capacity = Channel.UNLIMITED)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                for (frame in wire) primary.send(frame)
            }
            val harness = harness(
                enqueueAnnouncement = { frame -> wire.trySend(frame).isSuccess },
                sendStream = { frame -> wire.trySend(frame) },
            )
            val link1 = Any()

            assertEquals(
                RideSessionSync.Started,
                harness.controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
            )
            runCurrent()
            assertEquals(
                listOf(FrameType.RIDE_SESSION, FrameType.TELEMETRY, FrameType.POSITION),
                received.take(3).map { it.type },
                "ride_session leaves before the first telemetry",
            )
            val firstBytes = FrameCodec.encode(received.first())
            assertEquals(0x21, firstBytes[0].toInt() and 0xFF, "the frame is schema v2.1")
            assertEquals(12, firstBytes.size, "ride_session is exactly 12 bytes")
            val id = (received.first().payload as RideSessionPayload).sessionId
            assertEquals(harness.generated.single(), id)
            assertEquals(1, harness.generated.size, "the id is created once")

            // ride_control(start) while active: no new id and no second announcement.
            harness.controller.onStartRequested()
            assertEquals(
                RideSessionSync.None,
                harness.controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
            )
            runCurrent()
            assertEquals(1, harness.generated.size)
            assertEquals(1, received.count { it.type == FrameType.RIDE_SESSION })

            // Mid-ride reconnect: same id, announcement before the duplicate pair.
            received.clear()
            harness.controller.onLinkLost()
            assertEquals(
                RideSessionSync.Duplicated,
                harness.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
            )
            runCurrent()
            assertEquals(
                listOf(FrameType.RIDE_SESSION, FrameType.TELEMETRY, FrameType.POSITION),
                received.take(3).map { it.type },
                "ride_session precedes the reconnect duplicate",
            )
            assertEquals(id, (received.first().payload as RideSessionPayload).sessionId)
            assertEquals(1, harness.generated.size)

            // Companion cold start mid-ride: the still-alive primary answers the
            // new live link with the same id before the duplicate.
            received.clear()
            harness.controller.onLinkLost()
            assertEquals(
                RideSessionSync.Duplicated,
                harness.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
            )
            runCurrent()
            assertEquals(id, (received.first().payload as RideSessionPayload).sessionId)
            assertEquals(1, harness.generated.size)

            // New ride on the same link: end, then start again -> a new id.
            harness.controller.end(notifyPeer = false, nowMillis = 0L)
            harness.controller.onStartRequested()
            received.clear()
            assertEquals(
                RideSessionSync.Started,
                harness.controller.sync(1_000L, Any(), ready = true, peerSupportsRideSession = true),
            )
            runCurrent()
            assertEquals(FrameType.RIDE_SESSION, received.first().type)
            val newId = (received.first().payload as RideSessionPayload).sessionId
            assertNotEquals(id, newId)
            assertEquals(harness.generated.last(), newId)
            assertEquals(2, harness.generated.size)
        }

    private fun TestScope.harness(
        ids: List<ULong> = listOf(101uL, 202uL, 303uL),
        generated: MutableList<ULong> = mutableListOf(),
        enqueueAnnouncement: ((Frame) -> Boolean)? = null,
        sendStream: ((Frame) -> Unit)? = null,
    ): Harness {
        val frames = mutableListOf<Frame>()
        val clock = VirtualClock(testScheduler)
        val metrics = RideMetricsEngine(
            clock = clock,
            positionSource = NoFixSource(),
            battery = BatterySource { 84 },
        )
        var seq = 0
        val enqueue = enqueueAnnouncement ?: { frame ->
            frames += frame
            true
        }
        val streamSink = sendStream ?: { frame -> frames += frame }
        val controller = RideSessionController(
            scope = backgroundScope,
            clock = clock,
            metrics = metrics,
            nextSeq = { seq++ },
            sendStream = streamSink,
            enqueueAnnouncement = enqueue,
            newSessionId = {
                val id = ids[generated.size]
                generated += id
                id
            },
        )
        return Harness(controller, frames, generated)
    }

    private data class Harness(
        val controller: RideSessionController,
        val frames: MutableList<Frame>,
        val generated: MutableList<ULong>,
    )

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class NoFixSource : PositionSource {
        override fun start(sink: (PositionFix) -> Unit) = Unit
        override fun stop() = Unit
    }
}
