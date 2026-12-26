package com.velocompanion.companion.ride

import com.velocompanion.companion.ble.TestFrames
import com.velocompanion.companion.ble.TransportResult
import com.velocompanion.companion.ble.loopbackPair
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * E03 s02 JVM behaviour of the ride screen seam: position frames move the puck
 * and the camera plan, build the in-memory line, keep `gapBefore` dashed, hold
 * the last frame on a link drop / no new frame, clear the line on ride end and
 * never change a ride metric. The stand/OKR-2 measurement stays open S4.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PositionRideTest {

    private class RecordingSink : RideEventSink {
        val positionDraws = mutableListOf<Pair<PositionFrame, Long>>()

        override fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long) = Unit
        override fun onPositionDraw(frame: PositionFrame, drawAtMillis: Long) {
            positionDraws += frame to drawAtMillis
        }
        override fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind) = Unit
        override fun onSettings(key: String, value: String) = Unit
        override fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) = Unit
        override fun onMediaTap(cmdId: Int, tappedAtMillis: Long) = Unit
        override fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long) = Unit
        override fun onNotificationHidden(notifId: Int, shownAtMillis: Long, hiddenAtMillis: Long, reason: String) = Unit
    }

    private class PositionSource(
        hasLink: Boolean = true,
        override val eventSink: RideEventSink = RideEventSink.None,
    ) : RideFrameSource {
        private val _link = MutableStateFlow(LinkSnapshot(hasLink = hasLink))
        override val link: StateFlow<LinkSnapshot> = _link
        override val telemetry: Flow<TelemetryFrame> = emptyFlow()
        private val _positions = MutableSharedFlow<PositionFrame>(extraBufferCapacity = 64)
        override val positions: Flow<PositionFrame> = _positions
        private val _rideEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val rideEnded: Flow<Unit> = _rideEnded
        override val filterVerdict: StateFlow<Int?> = MutableStateFlow(null)

        fun emit(frame: PositionFrame) {
            _positions.tryEmit(frame)
        }

        fun setLink(hasLink: Boolean) {
            _link.value = _link.value.copy(hasLink = hasLink)
        }

        fun endRide() {
            _rideEnded.tryEmit(Unit)
        }
    }

    private fun position(
        lat: Int,
        lon: Int,
        sampledAt: Long,
        gapBefore: Boolean = false,
        ownFix: Boolean = false,
    ) = PositionFrame(lat, lon, sampledAt, gapBefore, ownFix)

    private fun p1() = position(539_006_000, 275_590_000, 1_000)
    private fun p2() = position(539_006_500, 275_591_200, 2_000)
    private fun p3(gap: Boolean = false) = position(539_020_000, 275_610_000, 3_000, gapBefore = gap)
    private fun p4() = position(539_020_500, 275_611_200, 4_000)

    @Test
    fun `accepted position frames move the puck and camera plan and journal one draw per drawn frame`() =
        runTest {
            val clock = FakeMonotonicClock(1_000)
            val sink = RecordingSink()
            val source = PositionSource(eventSink = sink)
            val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
            session.start(backgroundScope)
            runCurrent()

            assertNull(session.state.value.mapPosition.puck)
            source.emit(p1())
            runCurrent()
            assertEquals(MapPoint(539_006_000, 275_590_000), session.state.value.mapPosition.puck)
            val plan1 = MapPositionRule.plan(session.state.value.mapPosition, MapTone.Dark)
            assertEquals(MapPoint(539_006_000, 275_590_000), plan1.cameraTarget)
            assertTrue(session.state.value.mapPosition.line.isEmpty())
            assertTrue(sink.positionDraws.isEmpty(), "nothing is journaled before the screen draws")

            clock.now = 1_100
            session.onDrawn()
            assertEquals(1, sink.positionDraws.size)
            assertEquals(p1(), sink.positionDraws.single().first)
            assertEquals(1_100L, sink.positionDraws.single().second)
            session.onDrawn()
            assertEquals(1, sink.positionDraws.size, "one draw per accepted frame, no duplicates")

            clock.now = 2_000
            source.emit(p2())
            runCurrent()
            val state = session.state.value
            assertEquals(MapPoint(539_006_500, 275_591_200), state.mapPosition.puck)
            val plan2 = MapPositionRule.plan(state.mapPosition, state.mapTone)
            assertEquals(MapPoint(539_006_500, 275_591_200), plan2.cameraTarget, "the camera target moves")
            assertEquals(1, state.mapPosition.line.size)
            assertFalse(state.mapPosition.line.single().dashed)
            assertEquals(listOf(mapPoint(p1()), mapPoint(p2())), state.mapPosition.line.single().points)

            clock.now = 2_050
            session.onDrawn()
            assertEquals(2, sink.positionDraws.size)
            assertEquals(p2(), sink.positionDraws.last().first)
            assertEquals(2_050L, sink.positionDraws.last().second)
        }

    @Test
    fun `gapBefore builds a dashed segment and later points continue a solid line`() = runTest {
        val source = PositionSource()
        val session = RideSession(clock = FakeMonotonicClock(1_000), frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        source.emit(p1())
        source.emit(p2())
        source.emit(p3(gap = true))
        source.emit(p4())
        runCurrent()

        val line = session.state.value.mapPosition.line
        assertEquals(3, line.size)
        assertFalse(line[0].dashed)
        assertTrue(line[1].dashed)
        assertEquals(listOf(mapPoint(p2()), mapPoint(p3())), line[1].points)
        assertFalse(line[2].dashed)
        assertEquals(listOf(mapPoint(p3()), mapPoint(p4())), line[2].points)
        assertTrue(session.state.value.mapPosition.puck == mapPoint(p4()))
    }

    @Test
    fun `duplicate out of order and ownFix frames add no point and no draw`() = runTest {
        val clock = FakeMonotonicClock(1_000)
        val sink = RecordingSink()
        val source = PositionSource(eventSink = sink)
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        source.emit(p1())
        source.emit(p2())
        runCurrent()
        session.onDrawn()
        val before = session.state.value.mapPosition
        val drawsBefore = sink.positionDraws.size

        source.emit(p2()) // exact duplicate
        source.emit(position(539_006_600, 275_591_300, 2_000)) // same timestamp, not newer
        source.emit(position(539_006_700, 275_591_400, 1_500)) // stale/out-of-order
        source.emit(position(540_000_000, 280_000_000, 4_000, ownFix = true))
        runCurrent()
        session.onDrawn()

        assertEquals(before, session.state.value.mapPosition)
        assertEquals(drawsBefore, sink.positionDraws.size)
        assertEquals(2, session.state.value.mapPosition.line.single().points.size)
    }

    @Test
    fun `position frames never change speed distance elapsed or average`() = runTest {
        val source = PositionSource()
        val session = RideSession(clock = FakeMonotonicClock(1_000), frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        session.onFrame(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        val before = session.state.value
        assertEquals(SpeedValue.Digits(37), before.speed)
        assertEquals(4_320_000L, before.metrics.elapsedMillis)
        assertEquals(24_800.0, before.metrics.distanceMeters)
        val averageBefore = before.metrics.averageKmh

        source.emit(p1())
        source.emit(p2())
        source.emit(position(540_000_000, 280_000_000, 9_000))
        runCurrent()
        val after = session.state.value
        assertEquals(SpeedValue.Digits(37), after.speed, "position does not derive speed")
        assertEquals(before.metrics, after.metrics, "position does not derive distance, time or average")
        assertEquals(1, after.mapPosition.line.size, "a no-gap jump stays one direct segment")
        assertEquals(3, after.mapPosition.line.single().points.size, "no intermediate point is invented")
        assertEquals(averageBefore, after.metrics.averageKmh)
        assertEquals(MapPoint(540_000_000, 280_000_000), after.mapPosition.puck)
    }

    @Test
    fun `a link drop keeps the last puck and line and appends no points while down`() = runTest {
        val clock = FakeMonotonicClock(1_000)
        val sink = RecordingSink()
        val source = PositionSource(eventSink = sink)
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        source.emit(p1())
        source.emit(p2())
        runCurrent()
        session.onDrawn()
        val held = session.state.value.mapPosition
        val drawsBefore = sink.positionDraws.size

        source.setLink(false)
        runCurrent()
        assertEquals(LinkIndicator.NoLink, session.state.value.rail.link)
        source.emit(p3(gap = true))
        runCurrent()
        session.onDrawn()
        assertEquals(held, session.state.value.mapPosition, "link drop keeps the last rendered puck and line")
        assertEquals(drawsBefore, sink.positionDraws.size, "no position is drawn or journaled while down")

        source.setLink(true)
        runCurrent()
        source.emit(p4())
        runCurrent()
        assertEquals(LinkIndicator.Live, session.state.value.rail.link)
        val line = session.state.value.mapPosition.line
        assertEquals(
            listOf(
                RideLineSegment(
                    listOf(mapPoint(p1()), mapPoint(p2()), mapPoint(p4())),
                    dashed = false,
                ),
            ),
            line,
            "the held solid line continues from the previous accepted point; the dropped frame is not backfilled",
        )
        assertEquals(MapPoint(539_020_500, 275_611_200), session.state.value.mapPosition.puck)
    }

    @Test
    fun `ride end clears the line and pending position draws and keeps the map and puck`() = runTest {
        val clock = FakeMonotonicClock(1_000)
        val sink = RecordingSink()
        val source = PositionSource(eventSink = sink)
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        source.emit(p1())
        source.emit(p2())
        runCurrent()
        session.onDrawn()
        assertEquals(2, sink.positionDraws.size)

        source.emit(p3())
        runCurrent()
        source.endRide()
        runCurrent()

        val ended = session.state.value
        assertTrue(ended.mapPosition.line.isEmpty(), "ride end clears the ride line")
        assertEquals(mapPoint(p3()), ended.mapPosition.puck, "the map and last known puck stay")
        assertEquals(2, sink.positionDraws.size, "a pending position draw is dropped at ride end")
        session.onDrawn()
        assertEquals(2, sink.positionDraws.size)

        source.emit(p4())
        runCurrent()
        session.onDrawn()
        assertEquals(ended.mapPosition, session.state.value.mapPosition, "late positions are ignored")
        assertEquals(2, sink.positionDraws.size)
    }

    @Test
    fun `screen off does not publish or journal positions and resume draws the latest once`() = runTest {
        val clock = FakeMonotonicClock(1_000)
        val sink = RecordingSink()
        val source = PositionSource(eventSink = sink)
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        source.emit(p1())
        runCurrent()
        session.onDrawn()
        assertEquals(1, sink.positionDraws.size)

        session.setScreenOn(false)
        runCurrent()
        source.emit(p2())
        source.emit(p3())
        source.emit(p4())
        runCurrent()
        session.onDrawn()
        assertEquals(mapPoint(p1()), session.state.value.mapPosition.puck, "nothing is published while off")
        assertTrue(session.state.value.mapPosition.line.isEmpty())
        assertEquals(1, sink.positionDraws.size, "nothing is journaled while off")

        clock.now = 2_500
        session.setScreenOn(true)
        runCurrent()
        assertEquals(mapPoint(p4()), session.state.value.mapPosition.puck)
        assertEquals(1, session.state.value.mapPosition.line.size)
        session.onDrawn()
        assertEquals(2, sink.positionDraws.size)
        assertEquals(p4(), sink.positionDraws.last().first, "resume draws and journals the latest frame once")
        assertEquals(2_500L, sink.positionDraws.last().second)
        session.onDrawn()
        assertEquals(2, sink.positionDraws.size)
    }

    @Test
    fun `a position frame through the loopback transport reaches the feed and moves the puck`() = runTest {
        val (primary, companion) = loopbackPair()
        val feed = CompanionRideFeed()
        feed.onLinkUp()
        val received = mutableListOf<PositionFrame>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            feed.positions.collect { received += it }
        }
        runCurrent()

        val incoming = async { companion.incoming.first() }
        assertEquals(TransportResult.Accepted, primary.send(TestFrames.position(seq = 2)))
        feed.onFrame(incoming.await())
        runCurrent()

        assertEquals(1, received.size)
        val frame = assertNotNull(received.single())
        assertEquals(53_900_000, frame.latitudeE7)
        assertEquals(27_566_667, frame.longitudeE7)
        assertEquals(123_456_790L, frame.sampledAtMillis)
        assertFalse(frame.gapBefore)
        assertFalse(frame.ownFix)
        val fields = PositionFrame::class.java.declaredFields.map { it.name }.toSet()
        assertFalse(
            fields.any {
                it.contains("speed", ignoreCase = true) ||
                    it.contains("distance", ignoreCase = true) ||
                    it.contains("accuracy", ignoreCase = true) ||
                    it.contains("metric", ignoreCase = true)
            },
            "PositionFrame carries geometry, time and flags only: $fields",
        )
    }

    private fun mapPoint(frame: PositionFrame) = MapPoint(frame.latitudeE7, frame.longitudeE7)
}
