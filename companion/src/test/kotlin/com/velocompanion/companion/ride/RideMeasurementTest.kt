package com.velocompanion.companion.ride

import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.journal.JournalDevice
import com.velocompanion.companion.journal.JournalFormat
import com.velocompanion.companion.journal.JournalMeasure
import com.velocompanion.companion.journal.SessionJournal
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import com.velocompanion.companion.ui.theme.VeloTimings
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Energy envelope and ride measurement (E02-REQ-143..151): the 1 Hz layout
 * budget, no publication while the screen is off, the 32 ms apply-to-draw
 * step, one draw line per applied frame over 20 injected minutes, `first_draw`,
 * stage/settings/overlap lines and their v1 format.
 *
 * Everything runs on injected clocks and a local app-private journal fixture;
 * the two-phone stand measurements stay open (E02-AS-5).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RideMeasurementTest {

    private class RecordingSink : RideEventSink {
        data class Draw(val frame: TelemetryFrame, val appliedAtMillis: Long, val drawAtMillis: Long)
        data class Stage(val from: SpeedStage, val to: SpeedStage, val resident: ResidentKind)

        val draws = mutableListOf<Draw>()
        val stages = mutableListOf<Stage>()
        val settings = mutableListOf<Pair<String, String>>()
        val overlaps = mutableListOf<Triple<Int, Int, Int>>()
        val taps = mutableListOf<Pair<Int, Long>>()
        val shown = mutableListOf<Triple<String, Int, Long>>()
        val hidden = mutableListOf<Hidden>()

        data class Hidden(val notifId: Int, val shownAt: Long, val hiddenAt: Long, val reason: String)

        override fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long) {
            draws += Draw(frame, appliedAtMillis, drawAtMillis)
        }

        override fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind) {
            stages += Stage(from, to, resident)
        }

        override fun onSettings(key: String, value: String) {
            settings += key to value
        }

        override fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) {
            overlaps += Triple(cardBottomDp, navTopDp, bandHeightDp)
        }

        override fun onMediaTap(cmdId: Int, tappedAtMillis: Long) {
            taps += cmdId to tappedAtMillis
        }

        override fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long) {
            shown += Triple(kind, notifId, shownAtMillis)
        }

        override fun onNotificationHidden(
            notifId: Int,
            shownAtMillis: Long,
            hiddenAtMillis: Long,
            reason: String,
        ) {
            hidden += Hidden(notifId, shownAtMillis, hiddenAtMillis, reason)
        }
    }

    private class MeasurementSource(
        override val eventSink: RideEventSink = RideEventSink.None,
    ) : RideFrameSource {
        private val _link = MutableStateFlow(LinkSnapshot(hasLink = true))
        override val link: StateFlow<LinkSnapshot> = _link
        private val _telemetry = MutableSharedFlow<TelemetryFrame>(extraBufferCapacity = 64)
        override val telemetry: Flow<TelemetryFrame> = _telemetry
        private val _rideEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val rideEnded: Flow<Unit> = _rideEnded
        override val filterVerdict: StateFlow<Int?> = MutableStateFlow(null)

        fun emit(frame: TelemetryFrame) {
            _telemetry.tryEmit(frame)
        }
    }

    private class JournalSink(private val journal: CompanionJournal) : RideEventSink {
        override fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long) {
            journal.onDraw(frame.sampledAtMillis, drawAtMillis)
        }

        override fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind) {
            journal.onStage(from.name, to.name, resident.id)
        }

        override fun onSettings(key: String, value: String) {
            journal.onSettings(key, value)
        }

        override fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) {
            journal.onOverlap(cardBottomDp, navTopDp, bandHeightDp)
        }

        override fun onMediaTap(cmdId: Int, tappedAtMillis: Long) {
            journal.onMediaTap(cmdId, tappedAtMillis)
        }

        override fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long) {
            journal.onNotificationShown(kind, notifId, shownAtMillis)
        }

        override fun onNotificationHidden(
            notifId: Int,
            shownAtMillis: Long,
            hiddenAtMillis: Long,
            reason: String,
        ) {
            journal.onNotificationHidden(notifId, shownAtMillis, hiddenAtMillis, reason)
        }
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private fun newJournal(clock: MonotonicClock): Pair<SessionJournal, CompanionJournal> {
        val dir: File = Files.createTempDirectory("velo-ride-measure").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        return sessionJournal to CompanionJournal(sessionJournal, clock)
    }

    private fun journalLines(sessionJournal: SessionJournal) =
        sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }

    @Test
    fun `no ride layout timer runs faster than once per second`() = runTest {
        val source = MeasurementSource()
        val session = RideSession(
            clock = VirtualClock(testScheduler),
            frames = source,
            wallClock = { "14:32" },
        )
        session.start(backgroundScope)
        runCurrent()
        source.emit(TelemetryFrame(24, 0.0, 1_000L, 0L))
        runCurrent()

        var previous = session.state.value
        val changeTimes = mutableListOf<Long>()
        repeat(100) {
            advanceTimeBy(100L)
            runCurrent()
            val current = session.state.value
            if (current != previous) {
                changeTimes += testScheduler.currentTime
                previous = current
            }
        }

        assertTrue(changeTimes.isNotEmpty(), "the 1 Hz age ticker actually publishes")
        assertTrue(changeTimes.first() >= 1_000L, "no change before the first second: $changeTimes")
        changeTimes.zipWithNext().forEach { (first, second) ->
            assertTrue(second - first >= 1_000L, "layout timer changed state at $first and $second")
        }
        assertTrue(VeloTimings.RIDE_TICK_MS >= 1_000L, "the only periodic layout ticker is 1 Hz")
    }

    @Test
    fun `the map band is not published while the screen is off`() = runTest {
        val sink = RecordingSink()
        val source = MeasurementSource(sink)
        val session = RideSession(
            clock = VirtualClock(testScheduler),
            frames = source,
            wallClock = { "14:32" },
        )
        session.start(backgroundScope)
        runCurrent()
        source.emit(TelemetryFrame(24, 100.0, 1_000L, 0L))
        runCurrent()
        val before = session.state.value

        session.setScreenOn(false)
        runCurrent()
        var changes = 0
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.state.collect { state -> if (state != before) changes++ }
        }
        runCurrent()
        source.emit(TelemetryFrame(37, 200.0, 2_000L, 0L))
        advanceTimeBy(5_000L)
        runCurrent()
        session.onDrawn()

        assertEquals(before, session.state.value, "nothing is published while the screen is off")
        assertEquals(0, changes, "the map band receives no new state to redraw")
        assertTrue(sink.draws.isEmpty(), "a frame received while off is not drawn or journaled")
        collector.cancel()

        session.setScreenOn(true)
        runCurrent()
        assertEquals(SpeedValue.Digits(37), session.state.value.speed, "resume shows the latest frame")
        assertEquals(before.map, session.state.value.map, "the map band state was not touched while off")
        session.onDrawn()
        session.onDrawn()
        assertEquals(1, sink.draws.size, "the latest frame is drawn once on resume")
        assertEquals(37, sink.draws.single().frame.speedKmh)
    }

    @Test
    fun `a frame is drawn within the 32 ms step budget and a draw is journaled once`() {
        val clock = FakeMonotonicClock(1_000L)
        val sink = RecordingSink()
        val session = RideSession(
            clock = clock,
            frames = MeasurementSource(sink),
            wallClock = { "14:32" },
        )

        session.onFrame(TelemetryFrame(24, 1_000.0, 60_000L, sampledAtMillis = 5_000L))
        assertEquals(SpeedValue.Digits(24), session.state.value.speed, "values are visible after apply")
        clock.now = 1_016L
        session.onDrawn()
        clock.now = 1_500L
        session.onDrawn()

        clock.now = 2_000L
        session.onFrame(TelemetryFrame(37, 1_100.0, 61_000L, sampledAtMillis = 6_000L))
        clock.now = 2_032L
        session.onDrawn()
        clock.now = 3_000L
        session.onDrawn()

        assertEquals(2, sink.draws.size, "one draw per applied frame, no duplicates")
        assertEquals(1_000L, sink.draws[0].appliedAtMillis)
        assertEquals(1_016L, sink.draws[0].drawAtMillis)
        assertEquals(2_000L, sink.draws[1].appliedAtMillis)
        assertEquals(2_032L, sink.draws[1].drawAtMillis)
        sink.draws.forEach { draw ->
            assertTrue(draw.drawAtMillis - draw.appliedAtMillis <= DRAW_IN_STEP_MS)
        }
    }

    @Test
    fun `twenty minutes of injected frames journal one draw per frame with p95 and first draw in budget`() {
        val clock = FakeMonotonicClock(0L)
        val (sessionJournal, journal) = newJournal(clock)
        val source = MeasurementSource(JournalSink(journal))
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        val sessionId = 0x8f14e45fceea167aUL
        val offset = 12_345L
        val frames = 1_200

        journal.onTimeSync(offsetMillis = offset, rttMillis = 10L, monoMillis = 0L)
        clock.now = 1_000L
        journal.onRideSession(sessionId, monoMillis = 1_000L)

        for (index in 0 until frames) {
            val sampleCompanion = 2_000L + index * 1_000L
            val latency = when (index % 5) {
                0 -> 16L
                1 -> 26L
                2 -> 36L
                3 -> 46L
                else -> 56L
            }
            clock.now = sampleCompanion
            session.onFrame(
                TelemetryFrame(
                    speedKmh = index % 120,
                    distanceMeters = index * 10.0,
                    elapsedMillis = index * 1_000L,
                    sampledAtMillis = sampleCompanion + offset,
                ),
            )
            clock.now = sampleCompanion + latency
            session.onDrawn()
        }

        val text = sessionJournal.exportText()
        val lines = journalLines(sessionJournal)
        val id = JournalFormat.hex16(sessionId)
        val rideLines = lines.filter { it.session == id }
        assertEquals(rideLines.size, lines.count { it.session != null }, "only link-level lines may be session=none")
        val draws = rideLines.filter { it.event == "draw" }
        assertEquals(frames, draws.size, "one draw line per applied frame")
        assertEquals(1, rideLines.count { it.event == "first_draw" })
        draws.forEachIndexed { index, line ->
            val sampleAt = line.metric("sampleAt")?.toLongOrNull()
            val drawAt = line.metric("drawAt")?.toLongOrNull()
            val latency = line.metric("latencyMs")?.toLongOrNull()
            assertNotNull(sampleAt)
            assertNotNull(drawAt)
            assertNotNull(latency)
            assertEquals(2_000L + index * 1_000L, sampleAt, "sampleAt is on the companion clock")
            assertEquals(sampleAt + latency, drawAt)
            assertEquals(line.mono, drawAt, "the line's mono is the draw moment")
            assertTrue(latency <= 2_000L)
        }
        val firstDraw = rideLines.first { it.event == "first_draw" }
        assertEquals("1016", firstDraw.metric("sinceStart"), "first draw is 1016 ms after adopting the id")
        assertEquals("16", firstDraw.metric("latencyMs"))

        val replay = JournalMeasure.measure("", text)
        assertEquals(frames, replay.okr2.samples)
        val p95 = replay.okr2.p95Millis
        assertNotNull(p95)
        assertTrue(p95 <= 2_000L, "replayed p95 is $p95")
        assertTrue(replay.okr2.passable)
        assertEquals(1, replay.firstDraw.samples)
        assertTrue(replay.firstDraw.sinceStartMillis.single() <= 8_000L)
        assertTrue(replay.firstDraw.passable)
    }

    @Test
    fun `a stage change journals one line with the resident kind`() = runTest {
        val clock = VirtualClock(testScheduler)
        val (sessionJournal, journal) = newJournal(clock)
        val source = MeasurementSource(JournalSink(journal))
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()
        journal.onRideSession(0x8f14e45fceea167aUL, monoMillis = 0L)

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(SpeedStage.B, session.state.value.stage)

        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertEquals(SpeedStage.A, session.state.value.stage)

        val stages = journalLines(sessionJournal).filter { it.event == "stage" }
        assertEquals(2, stages.size)
        assertEquals("A", stages[0].metric("from"))
        assertEquals("B", stages[0].metric("to"))
        assertEquals("notification", stages[0].metric("resident"))
        assertEquals("B", stages[1].metric("from"))
        assertEquals("A", stages[1].metric("to"))
        assertEquals("metrics", stages[1].metric("resident"))
    }

    @Test
    fun `settings and overlap are journaled once per real change`() {
        val clock = FakeMonotonicClock(1_000L)
        val (sessionJournal, journal) = newJournal(clock)
        val source = MeasurementSource(JournalSink(journal))
        val session = RideSession(clock = clock, frames = source, wallClock = { "14:32" })
        journal.onRideSession(0x8f14e45fceea167aUL, monoMillis = 1_000L)

        session.setMapTone(MapTone.Light)
        session.setHighContrast(true)
        session.setBrightnessPercent(40)
        session.setBrightnessPercent(40)
        session.setMapTone(MapTone.Dark)

        session.onOverlap(cardBottomDp = 609, navTopDp = 546, bandHeightDp = 234)
        session.onOverlap(cardBottomDp = 609, navTopDp = 546, bandHeightDp = 234)

        val lines = journalLines(sessionJournal)
        val settings = lines.filter { it.event == "settings" }
        assertEquals(
            listOf("mapTone" to "light", "highContrast" to "on", "brightness" to "40", "mapTone" to "dark"),
            settings.map { it.metric("key") to it.metric("value") },
        )
        val overlap = lines.single { it.event == "overlap" }
        assertEquals("609", overlap.metric("cardBottom"))
        assertEquals("546", overlap.metric("navTop"))
        assertEquals("0.2692", overlap.metric("ratio"), "63 / 234 floored to four decimals is at most 0.27")
    }

    @Test
    fun `ride measurement events are not written without an adopted session id`() {
        val clock = FakeMonotonicClock(1_000L)
        val (sessionJournal, journal) = newJournal(clock)

        journal.onDraw(sampledAtMillis = 5_000L, drawAtMillis = 6_000L)
        journal.onStage("A", "B", "notification")
        journal.onSettings("brightness", "40")
        journal.onOverlap(609, 546, 234)

        assertEquals("", sessionJournal.exportText(), "no ride-scoped line without ride_session")
    }
}
