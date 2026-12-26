package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.MonotonicClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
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
 * E03 s03 JVM behaviour of the rider-owned fallback: GNSS only after the tap
 * and only while the link is down, the link never toggles the mode, the own fix
 * is labelled and never enters metrics/line/journal, the >300 m return centers
 * instantly, and mode off with the link down keeps the last primary puck.
 * G9 on two phones and the hardware >300 m evidence remain S4/HITL.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MinimalFallbackRideTest {

    private class RecordingSink : RideEventSink by RideEventSink.None {
        val positionDraws = mutableListOf<Pair<PositionFrame, Long>>()

        override fun onPositionDraw(frame: PositionFrame, drawAtMillis: Long) {
            positionDraws += frame to drawAtMillis
        }
    }

    private class Frames(
        hasLink: Boolean = false,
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

        fun emitPosition(frame: PositionFrame) {
            _positions.tryEmit(frame)
        }

        fun setLink(hasLink: Boolean) {
            _link.value = _link.value.copy(hasLink = hasLink)
        }
    }

    private class FakeOwnFixSource : OwnFixSource {
        private val _fixes = MutableSharedFlow<PositionFrame>(extraBufferCapacity = 64)
        override val fixes: Flow<PositionFrame> = _fixes
        var startCount: Int = 0
            private set
        var stopCount: Int = 0
            private set
        var running: Boolean = false
            private set

        override fun start() {
            startCount += 1
            running = true
        }

        override fun stop() {
            stopCount += 1
            running = false
        }

        fun emit(frame: PositionFrame) {
            _fixes.tryEmit(frame)
        }
    }

    private class FakeAccessSource(
        var snapshot: RideAccessSnapshot = RideAccessSnapshot(),
    ) : RideAccessSource {
        override fun read(): RideAccessSnapshot = snapshot
    }

    private fun TestScope.session(
        frames: Frames,
        own: FakeOwnFixSource = FakeOwnFixSource(),
        access: FakeAccessSource = FakeAccessSource(),
        power: MutableList<Boolean> = mutableListOf(),
    ): RideSession = RideSession(
        clock = MonotonicClock { testScheduler.currentTime },
        frames = frames,
        wallClock = { "14:32" },
        accessSource = access,
        ownFixSource = own,
        onOwnFixActiveChanged = { active -> power += active },
    )

    private fun TestScope.armFallback(
        session: RideSession,
        frames: Frames,
    ) {
        frames.setLink(false)
        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(session.state.value.rail.fallback.offered, "the button is offered after >5 s")
        assertFalse(session.state.value.rail.fallback.active, "the offer never enables the mode")
        assertTrue(session.toggleFallback(), "only the rider's tap enables the mode")
        runCurrent()
    }

    private fun primary(lat: Int, lon: Int, sampledAt: Long, ownFix: Boolean = false) =
        PositionFrame(lat, lon, sampledAt, gapBefore = false, ownFix = ownFix)

    private fun own(lat: Int, lon: Int, sampledAt: Long) =
        PositionFrame(lat, lon, sampledAt, gapBefore = false, ownFix = true)

    private fun mapPoint(lat: Int, lon: Int) = MapPoint(lat, lon)

    @Test
    fun `own gnss and the guarded location fgs start only after the tap while the link is down`() = runTest {
        val frames = Frames(hasLink = false)
        val own = FakeOwnFixSource()
        val power = mutableListOf<Boolean>()
        val session = session(frames, own, power = power)
        session.start(backgroundScope)
        runCurrent()

        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(session.state.value.rail.fallback.offered)
        assertFalse(session.state.value.rail.fallback.active)
        assertEquals(0, own.startCount, "no GNSS before the rider's tap")
        assertTrue(power.isEmpty(), "no location FGS type before the rider's tap")

        assertTrue(session.toggleFallback())
        runCurrent()
        assertTrue(session.state.value.rail.fallback.active)
        assertEquals(1, own.startCount)
        assertTrue(own.running)
        assertEquals(listOf(true), power)

        // Link returns: the source and the location FGS type stop, the mode stays.
        frames.setLink(true)
        runCurrent()
        assertTrue(session.state.value.rail.fallback.active, "the link never turns the mode off")
        assertFalse(session.state.value.rail.showsLinkDownRow)
        assertTrue(session.state.value.rail.showsActiveFallbackRow)
        assertEquals(1, own.stopCount)
        assertFalse(own.running)
        assertEquals(listOf(true, false), power)

        // Link drops again while the mode is still on: the source starts immediately.
        frames.setLink(false)
        runCurrent()
        assertEquals(2, own.startCount)
        assertEquals(listOf(true, false, true), power)

        // The second rider tap turns the mode off and stops the source.
        assertTrue(session.toggleFallback())
        runCurrent()
        assertFalse(session.state.value.rail.fallback.active)
        assertEquals(2, own.stopCount)
        assertEquals(listOf(true, false, true, false), power)

        frames.setLink(true)
        runCurrent()
        assertFalse(session.state.value.rail.fallback.active, "the link never enables the mode")
    }

    @Test
    fun `link return stops the own fix while the mode stays and the newer primary becomes the puck`() = runTest {
        val frames = Frames(hasLink = false)
        val own = FakeOwnFixSource()
        val power = mutableListOf<Boolean>()
        val session = session(frames, own, power = power)
        session.start(backgroundScope)
        runCurrent()
        armFallback(session, frames)

        val ownPoint = mapPoint(BASE_LAT, BASE_LON)
        own.emit(own(BASE_LAT, BASE_LON, 1_000))
        runCurrent()
        var state = session.state.value
        assertTrue(state.mapPosition.ownFix)
        assertEquals(ownPoint, state.mapPosition.puck)
        assertTrue(state.mapPosition.line.isEmpty())
        assertEquals("GPS телефона на руле", state.rail.fallback.positionLabel)
        assertTrue(state.rail.showsLinkDownRow)

        frames.setLink(true)
        runCurrent()
        assertTrue(session.state.value.rail.fallback.active, "the mode stays on")
        assertEquals(1, own.stopCount)
        assertTrue(session.state.value.mapPosition.ownFix, "the last own fix stays until primary arrives")

        own.emit(own(BASE_LAT + 500_000, BASE_LON, 2_000))
        runCurrent()
        assertEquals(ownPoint, session.state.value.mapPosition.puck, "own fixes after link return are ignored")

        frames.emitPosition(primary(BASE_LAT + 5_000, BASE_LON, 3_000))
        runCurrent()
        state = session.state.value
        assertFalse(state.mapPosition.ownFix)
        assertEquals(mapPoint(BASE_LAT + 5_000, BASE_LON), state.mapPosition.puck)
        assertFalse(state.mapPosition.positionUpdated)
        assertTrue(state.rail.fallback.active)

        own.emit(own(BASE_LAT + 900_000, BASE_LON, 4_000))
        runCurrent()
        assertFalse(session.state.value.mapPosition.ownFix, "no own fix outside link down")
        assertEquals(mapPoint(BASE_LAT + 5_000, BASE_LON), session.state.value.mapPosition.puck)
    }

    @Test
    fun `first primary more than 300 m away sets the position updated state and centers on the primary`() =
        runTest {
            val frames = Frames(hasLink = false)
            val own = FakeOwnFixSource()
            val session = session(frames, own)
            session.start(backgroundScope)
            runCurrent()
            armFallback(session, frames)

            own.emit(own(BASE_LAT, BASE_LON, 1_000))
            runCurrent()
            frames.setLink(true)
            runCurrent()

            val farLat = BASE_LAT + 40_000 // ~445 m north
            frames.emitPosition(primary(farLat, BASE_LON, 2_000))
            runCurrent()
            val state = session.state.value
            assertTrue(state.mapPosition.positionUpdated)
            assertEquals("позиция обновлена", RideCopy.POSITION_UPDATED)
            assertFalse(state.mapPosition.ownFix)
            assertEquals(mapPoint(farLat, BASE_LON), state.mapPosition.puck)
            assertTrue(state.mapPosition.line.isEmpty(), "own fix is never a line point")
            val plan = MapPositionRule.plan(state.mapPosition, state.mapTone)
            assertEquals(mapPoint(farLat, BASE_LON), plan.cameraTarget, "camera targets the primary instantly")
            assertTrue(
                OwnFixRule.distanceMeters(mapPoint(BASE_LAT, BASE_LON), mapPoint(farLat, BASE_LON)) >
                    OwnFixRule.RETURN_JUMP_METERS,
            )

            // The second tap still turns the rider-owned mode off.
            assertTrue(session.toggleFallback())
            runCurrent()
            assertFalse(session.state.value.rail.fallback.active)
        }

    @Test
    fun `first primary at 300 m or less does not show the position updated state`() = runTest {
        val frames = Frames(hasLink = false)
        val own = FakeOwnFixSource()
        val session = session(frames, own)
        session.start(backgroundScope)
        runCurrent()
        armFallback(session, frames)

        own.emit(own(BASE_LAT, BASE_LON, 1_000))
        runCurrent()
        frames.setLink(true)
        runCurrent()

        val nearLat = BASE_LAT + 20_000 // ~222 m north
        frames.emitPosition(primary(nearLat, BASE_LON, 2_000))
        runCurrent()
        assertFalse(session.state.value.mapPosition.positionUpdated)
        assertFalse(session.state.value.mapPosition.ownFix)
        assertEquals(mapPoint(nearLat, BASE_LON), session.state.value.mapPosition.puck)
    }

    @Test
    fun `mode off with the link down keeps the last primary puck and stops the own fix`() = runTest {
        val frames = Frames(hasLink = true)
        val own = FakeOwnFixSource()
        val power = mutableListOf<Boolean>()
        val session = session(frames, own, power = power)
        session.start(backgroundScope)
        runCurrent()

        frames.emitPosition(primary(BASE_LAT, BASE_LON, 1_000))
        frames.emitPosition(primary(BASE_LAT + 5_000, BASE_LON, 2_000))
        runCurrent()
        val primaryPuck = mapPoint(BASE_LAT + 5_000, BASE_LON)
        val primaryLine = session.state.value.mapPosition.line
        assertEquals(1, primaryLine.size)

        frames.setLink(false)
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(session.toggleFallback())
        runCurrent()
        own.emit(own(BASE_LAT + 900_000, BASE_LON, 3_000))
        runCurrent()
        assertTrue(session.state.value.mapPosition.ownFix)
        assertEquals(mapPoint(BASE_LAT + 900_000, BASE_LON), session.state.value.mapPosition.puck)

        assertTrue(session.toggleFallback())
        runCurrent()
        val state = session.state.value
        assertFalse(state.rail.fallback.active)
        assertFalse(state.mapPosition.ownFix)
        assertEquals(primaryPuck, state.mapPosition.puck, "E03-REQ-95: the last primary puck stays")
        assertEquals(primaryLine, state.mapPosition.line, "own fix is not in the ride line")
        assertFalse(own.running)
        assertEquals(false, power.last())
    }

    @Test
    fun `own fix never enters metrics the ride line or the journal and the high-risk return stays primary`() =
        runTest {
            val sink = RecordingSink()
            val frames = Frames(hasLink = true, eventSink = sink)
            val own = FakeOwnFixSource()
            val session = session(frames, own)
            session.start(backgroundScope)
            runCurrent()

            session.onFrame(TelemetryFrame(37, 24_800.0, 4_320_000, 1_000))
            frames.emitPosition(primary(BASE_LAT, BASE_LON, 1_000))
            frames.emitPosition(primary(BASE_LAT + 5_000, BASE_LON, 2_000))
            runCurrent()
            session.onDrawn()
            val speedBefore = session.state.value.speed
            val metricsBefore = session.state.value.metrics
            val lineBefore = session.state.value.mapPosition.line
            val drawsBefore = sink.positionDraws.size
            assertEquals(2, drawsBefore)

            frames.setLink(false)
            runCurrent()
            advanceTimeBy(6_000L)
            runCurrent()
            assertTrue(session.toggleFallback())
            runCurrent()

            own.emit(own(BASE_LAT + 900_000, BASE_LON, 3_000))
            runCurrent()
            session.onDrawn()
            var state = session.state.value
            assertEquals(speedBefore, state.speed, "own fix derives no speed")
            assertEquals(metricsBefore, state.metrics, "own fix derives no distance, time or average")
            assertEquals(lineBefore, state.mapPosition.line, "own fix is not appended to the ride line")
            assertTrue(state.stale, "fallback keeps the primary values stale")
            assertEquals(drawsBefore, sink.positionDraws.size, "own fix is never journaled")

            // The high-risk check: link alive, mode still on, fresh primary and
            // a different own fix → primary wins, own fix is not drawn, no metric/line change.
            frames.setLink(true)
            runCurrent()
            frames.emitPosition(primary(BASE_LAT + 10_000, BASE_LON, 4_000))
            runCurrent()
            val stable = session.state.value
            own.emit(own(BASE_LAT + 1_200_000, BASE_LON, 5_000))
            runCurrent()
            session.onDrawn()
            state = session.state.value
            assertEquals(stable, state, "a different own fix while link is up changes nothing")
            assertFalse(state.mapPosition.ownFix)
            assertEquals(mapPoint(BASE_LAT + 10_000, BASE_LON), state.mapPosition.puck)
            assertEquals(speedBefore, state.speed)
            assertEquals(metricsBefore, state.metrics)
            assertEquals(3, sink.positionDraws.size, "only the accepted primary frame was journaled")

            // The line continues from the last primary, never from the own fix.
            val line = state.mapPosition.line
            assertEquals(1, line.size)
            assertEquals(3, line.single().points.size)
            assertEquals(mapPoint(BASE_LAT + 5_000, BASE_LON), line.single().points[1])
            assertEquals(mapPoint(BASE_LAT + 10_000, BASE_LON), line.single().points[2])
        }

    @Test
    fun `denied location disables the button with reason and never starts the own gnss`() = runTest {
        val frames = Frames(hasLink = false)
        val own = FakeOwnFixSource()
        val power = mutableListOf<Boolean>()
        val access = FakeAccessSource(
            RideAccessSnapshot(location = RideAccess.Denied("нет разрешения на геолокацию")),
        )
        val session = session(frames, own, access, power)
        session.start(backgroundScope)
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()

        val state = session.state.value
        assertTrue(state.rail.fallback.offered)
        assertFalse(state.rail.fallback.enabled)
        assertEquals("нет разрешения на геолокацию", state.rail.fallback.disabledReason)
        assertEquals("GPS телефона на руле", state.rail.fallback.positionLabel)
        assertNotNull(state.rail.degradation, "the denied state names the loss")
        assertFalse(session.toggleFallback(), "denied location cannot enable fallback")
        runCurrent()
        assertFalse(session.state.value.rail.fallback.active)
        assertEquals(0, own.startCount)
        assertTrue(power.isEmpty())
        assertTrue(session.openSettings(), "the ride screen stays reachable")
    }

    @Test
    fun `revoking location while fallback runs stops the own gnss and granting restarts it`() = runTest {
        val frames = Frames(hasLink = false)
        val own = FakeOwnFixSource()
        val power = mutableListOf<Boolean>()
        val access = FakeAccessSource()
        val session = session(frames, own, access, power)
        session.start(backgroundScope)
        runCurrent()
        armFallback(session, frames)
        assertEquals(1, own.startCount)
        assertEquals(listOf(true), power)

        access.snapshot = RideAccessSnapshot(
            location = RideAccess.Denied("нет разрешения на геолокацию"),
        )
        session.refreshAccess()
        runCurrent()
        assertTrue(session.state.value.rail.fallback.active, "the rider's mode is not rewound")
        assertEquals(1, own.stopCount)
        assertFalse(own.running)
        assertEquals(listOf(true, false), power)

        access.snapshot = RideAccessSnapshot()
        session.refreshAccess()
        runCurrent()
        assertEquals(2, own.startCount)
        assertEquals(listOf(true, false, true), power)

        session.stop()
        assertFalse(own.running)
        assertEquals(false, power.last(), "graph teardown drops the FGS location type")
    }

    private companion object {
        const val BASE_LAT: Int = 539_006_000
        const val BASE_LON: Int = 275_590_000
    }
}
