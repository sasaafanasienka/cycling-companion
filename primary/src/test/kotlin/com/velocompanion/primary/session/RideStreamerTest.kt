package com.velocompanion.primary.session

import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Потоковая часть `primary` на JVM и виртуальных часах (E01-REQ-63..69, 106).
 *
 * Проверяется то, что на телефоне видно только по журналу: ровно один тик в
 * секунду, немедленный дубль после реконнекта, `ride_control(end)` до остановки
 * и ни одного потокового кадра после неё, а также 20-байтные кадры без
 * фрагментации при MTU 23.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RideStreamerTest {

    @Test
    fun `a live session sends telemetry and position once per second`() = runTest {
        val harness = harness()
        harness.streamer.start(0L)
        assertEquals(2, harness.frames.size, "первая пара уходит сразу на старте")

        advanceTimeBy(3_000L)
        runCurrent()

        val telemetry = harness.frames.filter { it.type == FrameType.TELEMETRY }
        val position = harness.frames.filter { it.type == FrameType.POSITION }
        assertEquals(4, telemetry.size, "старт + 3 тика = 4 кадра за 3 секунды")
        assertEquals(4, position.size)
        assertEquals(
            listOf(0L, 1_000L, 2_000L, 3_000L),
            telemetry.map { (it.payload as TelemetryPayload).sampledAtMillis },
        )
        assertEquals(1L, (telemetry[1].payload as TelemetryPayload).elapsedSeconds)
    }

    @Test
    fun `the reconnect duplicate is sent before the next tick`() = runTest {
        val harness = harness()
        harness.streamer.start(0L)
        harness.frames.clear()

        harness.streamer.duplicateNow(500L, gapBefore = true)

        assertEquals(2, harness.frames.size, "дубль не ждёт следующего тика")
        assertEquals(
            listOf(FrameType.TELEMETRY, FrameType.POSITION),
            harness.frames.map { it.type },
        )
        val duplicate = harness.frames[1].payload as PositionPayload
        assertEquals(500L, duplicate.sampledAtMillis)
        assertTrue(duplicate.gapBefore, "позиция после разрыва помечена gapBefore")
    }

    @Test
    fun `end sends ride_control end and no stream frame follows`() = runTest {
        val harness = harness()
        harness.streamer.start(0L)
        harness.frames.clear()

        harness.streamer.end(notifyPeer = true, nowMillis = 100L)

        val endFrame = assertIs<Frame>(harness.frames.single())
        assertEquals(FrameType.RIDE_CONTROL, endFrame.type)
        assertEquals(RideAction.END, (endFrame.payload as RideControlPayload).action)
        assertFalse(harness.streamer.isActive)

        harness.frames.clear()
        advanceTimeBy(5_000L)
        runCurrent()
        assertTrue(harness.frames.isEmpty(), "после end поток молчит")
    }

    @Test
    fun `a received end stops the stream without echoing a control frame`() = runTest {
        val harness = harness()
        harness.streamer.start(0L)
        harness.frames.clear()

        harness.streamer.end(notifyPeer = false, nowMillis = 100L)
        advanceTimeBy(5_000L)
        runCurrent()

        assertTrue(harness.frames.isEmpty())
        assertFalse(harness.streamer.isActive)
    }

    @Test
    fun `telemetry and position are twenty bytes and never fragmented at MTU 23`() = runTest {
        val harness = harness()
        harness.streamer.start(0L)

        val streamFrames = harness.frames.filter {
            it.type == FrameType.TELEMETRY || it.type == FrameType.POSITION
        }
        assertEquals(2, streamFrames.size)
        streamFrames.forEach { frame ->
            assertFalse(frame.type.isBulk, "${frame.type} — не bulk-кадр")
            assertEquals(20, FrameCodec.encode(frame).size)
            assertFailsWith<IllegalArgumentException>("фрагментатор обязан отвергнуть ${frame.type}") {
                BulkFragmenter.fragment(frame, attPayload = 20, messageId = 1)
            }
        }
    }

    private fun TestScope.harness(): Harness {
        val frames = mutableListOf<Frame>()
        val clock = VirtualClock(testScheduler)
        val metrics = RideMetricsEngine(
            clock = clock,
            positionSource = NoFixSource(),
            battery = BatterySource { 84 },
        )
        var seq = 0
        val streamer = RideStreamer(
            scope = backgroundScope,
            clock = clock,
            metrics = metrics,
            nextSeq = { seq++ },
            send = { frame -> frames += frame },
        )
        return Harness(streamer, frames)
    }

    private data class Harness(
        val streamer: RideStreamer,
        val frames: MutableList<Frame>,
    )

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class NoFixSource : PositionSource {
        override fun start(sink: (PositionFix) -> Unit) = Unit
        override fun stop() = Unit
    }
}
