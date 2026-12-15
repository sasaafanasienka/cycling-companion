package com.velocompanion.companion.ride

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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Состояние экрана целиком: кадры, часы, жильцы и тикер (E02-REQ-83, 88, 100,
 * 135, E02-REQ-27..35).
 *
 * Время виртуальное: `TestCoroutineScheduler` двигает и задержки сессии, и
 * `MonotonicClock`, поэтому «прошло 3 с» стоит микросекунды теста.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RideSessionTest {

    @Test
    fun `before the first frame the screen shows dashes on stage A with the metrics`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        val state = session.state.value
        assertEquals(SpeedValue.NoData, state.speed)
        assertEquals(RideMetrics(), state.metrics)
        assertEquals(ResidentKind.Metrics, state.resident.kind)
        assertEquals(SpeedStage.A, state.stage)
        assertEquals(SizeClass.Inline, state.painted.resident.sizeClass, "центр держат метрики")
        assertEquals(LinkIndicator.Live, state.rail.link, "канал жив, кадров ещё нет — точка зелёная")
        assertEquals("14:32", state.rail.clock)
        assertFalse(state.stripVisible, "полоска плеера — история E05")
    }

    @Test
    fun `a frame brings the values and the batteries once`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emit(TelemetryFrame(speedKmh = 24, distanceMeters = 24_800.0, elapsedMillis = 4_320_000, sampledAtMillis = 0))
        runCurrent()

        val state = session.state.value
        assertEquals(SpeedValue.Digits(24), state.speed)
        assertEquals("1:12", RideFormat.elapsed(state.metrics.elapsedMillis ?: 0))
        assertEquals("24,8 км", RideFormat.distance(state.metrics.distanceMeters ?: 0.0))
        assertEquals("20,7 км/ч", RideFormat.average(state.metrics.averageKmh ?: 0.0))
        assertEquals("P 84", RideCopy.primaryBattery(state.rail.primaryBattery ?: 0))
        assertEquals("C 61", RideCopy.companionBattery(state.rail.companionBattery ?: 0))
        assertEquals("3D", StatusRailRules.gpsLabel(state.rail.gps))
    }

    @Test
    fun `values change only with a frame`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emit(TelemetryFrame(37, 1_000.0, 60_000, 0))
        runCurrent()
        assertEquals(SpeedValue.Digits(37), session.state.value.speed)
        val metrics = session.state.value.metrics
        assertEquals(60_000L, metrics.elapsedMillis)
        assertEquals(1_000.0, metrics.distanceMeters)

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(SpeedValue.Digits(37), session.state.value.speed, "без кадра скорость не меняется")
        assertEquals(metrics, session.state.value.metrics, "дистанция и время не пересчитываются на руле")
    }

    @Test
    fun `the frame age shows from three seconds and the dot turns amber`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emit(TelemetryFrame(24, 0.0, 1_000, 0))
        runCurrent()
        assertNull(session.state.value.rail.frameAgeSeconds)

        advanceTimeBy(3_000)
        runCurrent()

        val state = session.state.value
        assertEquals(3, state.rail.frameAgeSeconds)
        assertEquals(LinkIndicator.Stale, state.rail.link)
        assertEquals(32, state.rail.heightDp, "чип не меняет высоту строки")
        assertEquals(RailChip.Stale(3), state.rail.chip, "stale — не только цвет: точка и слово")
    }

    @Test
    fun `a lost link opens the expanded rail and keeps the map at thirty percent`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        val state = session.state.value
        assertEquals(LinkIndicator.NoLink, state.rail.link)
        assertTrue(state.rail.expanded)
        assertEquals(72, state.rail.heightDp)
        assertEquals(234, BandLayout.bands(780, SpeedGeometry.A, railExpanded = state.rail.expanded).mapDp)
        assertEquals("Связи нет · 0 с", RideCopy.linkDown(state.rail.frameAgeSeconds ?: 0L))
    }

    @Test
    fun `incompatible versions reach the rail as words and the screen stays`() = runTest {
        val frames = TestFrameSource(versionIncompatible = true)
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        val state = session.state.value
        assertEquals("Версии несовместимы", state.rail.versionText)
        assertTrue(state.rail.versionIncompatible)
        assertEquals(ResidentKind.Metrics, state.resident.kind, "сцена остаётся жилецкой")
    }

    @Test
    fun `a full-size resident takes the stage B and hides the metrics`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(24, 0.0, 1_000, 0))
        runCurrent()
        assertEquals(SpeedStage.A, session.state.value.stage)

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )

        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertEquals(SpeedStage.B, session.state.value.stage)
        assertEquals(
            SizeClass.FullSize,
            session.state.value.painted.resident.sizeClass,
            "метрики скрыты целиком: сцену заняла карточка",
        )
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)

        advanceTimeBy(VeloTimings.STAGE_ENTER_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady)
    }

    @Test
    fun `the previous resident comes back through the seam 600 ms after the card leaves`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        requestAndFinish(session, ResidentKind.Media)
        assertEquals(SpeedStage.B, session.state.value.stage)

        requestAndFinish(session, ResidentKind.Notification)
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))

        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        assertEquals(SpeedStage.A, session.state.value.stage)

        advanceTimeBy((VeloTimings.RETURN_DELAY_MS - VeloTimings.CARD_EXIT_MS - VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Media, session.state.value.resident.kind)
        assertEquals(SpeedStage.B, session.state.value.stage, "плеер вернулся полноразмерным")
    }

    @Test
    fun `a resident its source removed does not return sixty hundred ms later`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        requestAndFinish(session, ResidentKind.Media)
        requestAndFinish(session, ResidentKind.Notification)
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))

        // Источник снял и плеер: возврата в сцену быть не должно.
        assertFalse(session.dismiss(ResidentKind.Media, DismissReason.RemovedBySource))

        advanceTimeBy((VeloTimings.RETURN_DELAY_MS + 200L))
        runCurrent()
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
    }

    @Test
    fun `the strip comes from its owner and the bands reserve 68 dp for it`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        session.setStripVisible(true)
        runCurrent()

        val state = session.state.value
        assertTrue(state.stripVisible, "полоска — просьба её владельца, а не жильца сцены")
        val bands = BandLayout.bands(
            contentHeightDp = 780,
            geometry = SpeedGeometry.A,
            railExpanded = state.rail.expanded,
            stripVisible = state.stripVisible,
        )
        assertEquals(68, bands.stripDp, "56dp полосы и 12dp до карты")
        assertEquals(174, bands.stageDp, "центр отдаёт полоске 68dp")
        assertEquals(234, bands.mapDp, "карта остаётся на 30%")
        assertEquals(780, bands.totalDp, "полосы сходятся с высотой контента")
        assertEquals(
            780 - 234 - 12 - 68,
            BandLayout.metricsBottomFromTopDp(780, stripVisible = state.stripVisible),
            "метрики поднимаются на 68dp и остаются видимыми",
        )
        assertEquals(ResidentKind.Metrics, state.resident.kind, "полоска центр не занимает")
        assertEquals(SpeedStage.A, state.stage, "полоска ступень не меняет")
    }

    @Test
    fun `a full-size card hides the strip while the owner's request stays in force`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        session.setStripVisible(true)
        runCurrent()
        assertTrue(session.state.value.stripVisible)
        assertTrue(session.state.value.stripRequested, "намерение владельца записано")

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )
        // Ни одного тика не прошло: полоска исчезла тем же кадром, что и вход
        // карточки, то есть заведомо раньше 120ms (E02-REQ-51).
        assertFalse(session.state.value.stripVisible, "полноразмерная карточка прячет полоску сразу")
        assertTrue(
            session.state.value.stripRequested,
            "сцена не затирает намерение: E05 увидит, что просьба в силе",
        )
        assertTrue(session.transitioning(), "сцена уже перестраивается под карточку")

        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)
        assertFalse(session.state.value.stripVisible, "пока карточка на сцене, полоски нет")
        assertTrue(session.state.value.stripRequested)

        // Карточка ушла: полоска возвращается вместе с метриками, потому что
        // просьба так и не была снята, — вторым вызовом E05 её не покупает.
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertTrue(session.state.value.stripVisible, "полоска вернулась сама")
        assertTrue(session.state.value.stripRequested)

        // Сессия закончилась — владелец снимает намерение, и полоска уходит.
        session.setStripVisible(false)
        runCurrent()
        assertFalse(session.state.value.stripVisible)
        assertFalse(session.state.value.stripRequested)
    }

    @Test
    fun `without a renderer the band is an explicit placeholder in every state`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        val down = session.state.value.map
        assertEquals(MapBandContent.Placeholder, down.content, "нет рендерера — честная заглушка (E02-REQ-62)")
        assertEquals("Нет карты", down.title)
        assertTrue(down.placeholder)

        frames.emit(TelemetryFrame(speedKmh = 24, distanceMeters = 24_800.0, elapsedMillis = 4_320_000, sampledAtMillis = 0))
        runCurrent()
        assertEquals(down, session.state.value.map, "кадр телеметрии — не кадр карты: полоса не меняется")

        advanceTimeBy(VeloTimings.STALE_AFTER_MS)
        runCurrent()
        assertEquals(down, session.state.value.map, "разрыв не заменяет полосу заглушкой и не двигает её (E02-REQ-67)")
    }

    @Test
    fun `incompatible versions do not touch the band`() = runTest {
        val plain = newSession(TestFrameSource())
        plain.start(backgroundScope)
        runCurrent()

        val incompatible = newSession(TestFrameSource(versionIncompatible = true))
        incompatible.start(backgroundScope)
        runCurrent()

        assertTrue(incompatible.state.value.rail.versionIncompatible, "строке статуса есть что сказать")
        assertEquals(plain.state.value.map, incompatible.state.value.map, "полоса от версий не зависит (E02-REQ-100)")
    }

    @Test
    fun `high contrast switches the band to the short fade`() = runTest {
        val session = newSession(TestFrameSource())
        session.start(backgroundScope)
        runCurrent()

        assertFalse(session.state.value.highContrast)
        assertEquals(48, MapBand.fadeHeightDp(session.state.value.highContrast))

        session.setHighContrast(true)
        runCurrent()
        assertTrue(session.state.value.highContrast)
        assertEquals(24, MapBand.fadeHeightDp(session.state.value.highContrast), "раствор 24dp (E02-REQ-60)")
        assertEquals(MapBandContent.Placeholder, session.state.value.map.content, "контраст не включает карту")

        session.setHighContrast(false)
        runCurrent()
        assertEquals(48, MapBand.fadeHeightDp(session.state.value.highContrast))
    }

    private fun TestScope.newSession(frames: TestFrameSource): RideSession =
        RideSession(
            clock = VirtualClock(testScheduler),
            frames = frames,
            wallClock = { "14:32" },
        )

    private suspend fun TestScope.requestAndFinish(
        session: RideSession,
        kind: ResidentKind,
    ) {
        assertTrue(
            session.request(
                ResidentRequest(
                    kind = kind,
                    source = when (kind) {
                        ResidentKind.Media -> ResidentSource.MediaPipeline
                        ResidentKind.Call -> ResidentSource.CallPipeline
                        else -> ResidentSource.NotificationPipeline
                    },
                ),
            ),
        )
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
    }

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {

        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class TestFrameSource(
        hasLink: Boolean = true,
        versionIncompatible: Boolean = false,
    ) : RideFrameSource {

        private val _link = MutableStateFlow(
            LinkSnapshot(
                hasLink = hasLink,
                primaryBattery = 84,
                companionBattery = 61,
                gps = GpsState.ThreeD,
                versionIncompatible = versionIncompatible,
            ),
        )

        override val link: StateFlow<LinkSnapshot> = _link

        private val _telemetry = MutableSharedFlow<TelemetryFrame>(extraBufferCapacity = 32)

        override val telemetry: Flow<TelemetryFrame> = _telemetry

        fun emit(frame: TelemetryFrame) {
            _telemetry.tryEmit(frame)
        }
    }
}
