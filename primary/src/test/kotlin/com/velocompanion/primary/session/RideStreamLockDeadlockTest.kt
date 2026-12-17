package com.velocompanion.primary.session

import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.payload.PositionPayload
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Test

/**
 * Bug 15 regression: a telemetry send must not hold the streamer lock while the
 * graph's gate (`RideSessionController.isStreamingOn`) runs.
 *
 * The test reproduces the production lock order: thread A is inside a stream
 * `send` and calls `isStreamingOn` like `PrimaryPairingGraph.onStreamFrame` does;
 * thread B calls `RideSessionController.sync` for a new link and reaches into the
 * streamer (`isActive` / `duplicateNow`). On the old streamer, thread A holds the
 * streamer lock while `send` waits for the controller lock held by thread B,
 * and thread B waits for the streamer lock: a permanent deadlock. The fixed
 * streamer builds frames under the lock and calls `send` after releasing it, so
 * both threads finish. All waits have explicit deadlines; the helper threads are
 * daemons, so a failure cannot hold the test JVM open.
 */
class RideStreamLockDeadlockTest {

    @Test
    fun `a telemetry send and a session sync on different threads do not deadlock`() {
        val link1 = Any()
        val link2 = Any()
        val currentLink = AtomicReference(link1)
        val delivered = CopyOnWriteArrayList<Frame>()
        val armed = AtomicBoolean(false)
        val blockedOnce = AtomicBoolean(false)
        val tickReachedSend = CountDownLatch(1)
        val releaseTick = CountDownLatch(1)
        val tickSendReturned = CountDownLatch(1)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val clock = object : MonotonicClock {
            override fun nowMillis(): Long = System.nanoTime() / 1_000_000L
        }
        var controllerRef: RideSessionController? = null

        // Mirrors PrimaryPairingGraph.onStreamFrame for the stream types: only a
        // frame accepted by rideSession.isStreamingOn(currentLink) reaches the wire.
        val sendStream: (Frame) -> Unit = { frame ->
            val streamFrame = frame.type == FrameType.TELEMETRY || frame.type == FrameType.POSITION
            if (!streamFrame) {
                // ride_control is queued by the graph independently of the stream gate.
                delivered.add(frame)
            } else if (armed.get() && blockedOnce.compareAndSet(false, true)) {
                tickReachedSend.countDown()
                try {
                    // Hold this send open while the other thread enters controller.sync.
                    releaseTick.await(5, TimeUnit.SECONDS)
                    val controller = controllerRef!!
                    if (controller.isStreamingOn(currentLink.get())) delivered.add(frame)
                } finally {
                    tickSendReturned.countDown()
                }
            } else {
                if (controllerRef!!.isStreamingOn(currentLink.get())) delivered.add(frame)
            }
        }

        val metrics = RideMetricsEngine(
            clock = clock,
            positionSource = object : PositionSource {
                override fun start(sink: (PositionFix) -> Unit) = Unit
                override fun stop() = Unit
            },
            battery = BatterySource { 80 },
        )
        var seq = 0
        val controller = RideSessionController(
            scope = scope,
            clock = clock,
            metrics = metrics,
            nextSeq = { seq++ },
            sendStream = sendStream,
            enqueueAnnouncement = { frame ->
                delivered.add(frame)
                true
            },
            newSessionId = { 0x15uL },
            tickMillis = 20L,
        )
        controllerRef = controller

        try {
            assertEquals(
                RideSessionSync.Started,
                controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
            )
            armed.set(true)
            assertTrue(
                tickReachedSend.await(2, TimeUnit.SECONDS),
                "the ticker did not reach the stream send within 2 s",
            )

            val syncDone = CountDownLatch(1)
            val syncThread = Thread(
                {
                    currentLink.set(link2)
                    try {
                        controller.sync(1_000L, link2, ready = true, peerSupportsRideSession = true)
                    } finally {
                        syncDone.countDown()
                    }
                },
                "bug15-session-sync",
            ).apply { isDaemon = true }
            syncThread.start()

            // Wait until sync has either finished (fixed streamer) or taken the
            // controller lock and blocked on the streamer lock (old streamer).
            val waitForSync = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
            while (syncDone.count > 0L && System.nanoTime() < waitForSync) {
                if (syncThread.state == Thread.State.BLOCKED) break
                Thread.sleep(1)
            }

            releaseTick.countDown()

            assertTrue(
                syncDone.await(1, TimeUnit.SECONDS),
                "session sync did not finish: a telemetry send and sync deadlocked",
            )
            syncThread.join(1_000)
            assertTrue(
                tickSendReturned.await(1, TimeUnit.SECONDS),
                "the stream send never returned after sync",
            )

            // The reconnect duplicate must still reach the graph's gate.
            val duplicateDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (System.nanoTime() < duplicateDeadline) {
                val duplicateSeen = delivered.any {
                    it.type == FrameType.POSITION && (it.payload as PositionPayload).gapBefore
                }
                if (duplicateSeen) break
                Thread.sleep(2)
            }
            assertTrue(
                delivered.any {
                    it.type == FrameType.POSITION && (it.payload as PositionPayload).gapBefore
                },
                "the reconnect duplicate (gapBefore=true) was not sent",
            )
        } finally {
            armed.set(false)
            releaseTick.countDown()
            scope.cancel()
        }
    }
}
