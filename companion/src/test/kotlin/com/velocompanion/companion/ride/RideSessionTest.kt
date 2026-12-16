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

    @Test
    fun `values go stale at exactly three seconds and keep the last value`() = runTest {
        val frames = TestFrameSource()
        val clock = FakeMonotonicClock(0L)
        val session = newSession(frames, clock)
        session.start(backgroundScope)
        runCurrent()

        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        assertFalse(session.state.value.stale)
        assertNull(session.state.value.rail.chip)

        // 2.9 s: nothing is stale yet.
        clock.now = 2_900L
        advanceTimeBy(1_000L)
        runCurrent()
        var state = session.state.value
        assertFalse(state.stale, "at 2.9 s values are not stale")
        assertNull(state.rail.chip)
        assertEquals(LinkIndicator.Live, state.rail.link)
        assertEquals(SpeedValue.Digits(37), state.speed)

        // 3.0 s: every displayed value is stale, the last value stays in place.
        clock.now = 3_000L
        advanceTimeBy(1_000L)
        runCurrent()
        state = session.state.value
        assertTrue(state.stale, "at 3.0 s values are stale")
        assertEquals(LinkIndicator.Stale, state.rail.link)
        assertEquals(RailChip.Stale(3), state.rail.chip, "chip is the word, not colour only")
        assertEquals(3, state.rail.frameAgeSeconds)
        assertEquals(32, state.rail.heightDp, "the chip does not grow the rail")
        assertEquals(SpeedValue.Digits(37), state.speed, "last speed is kept")
        assertEquals(4_320_000L, state.metrics.elapsedMillis, "last time is kept")
        assertEquals(24_800.0, state.metrics.distanceMeters, "last distance is kept")
        assertEquals(SpeedStage.A, state.stage, "stale does not change the stage")
    }

    @Test
    fun `the first fresh frame clears every stale mark`() = runTest {
        val frames = TestFrameSource()
        val clock = FakeMonotonicClock(0L)
        val session = newSession(frames, clock)
        session.start(backgroundScope)
        runCurrent()

        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        clock.now = 3_000L
        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(session.state.value.stale)
        assertEquals(RailChip.Stale(3), session.state.value.rail.chip)

        clock.now = 3_500L
        frames.emit(TelemetryFrame(24, 25_000.0, 4_321_000, 0))
        runCurrent()
        val state = session.state.value
        assertFalse(state.stale, "fresh frame clears the stale mark")
        assertNull(state.rail.chip, "the chip is gone")
        assertEquals(LinkIndicator.Live, state.rail.link)
        assertNull(state.rail.frameAgeSeconds)
        assertEquals(SpeedValue.Digits(24), state.speed)
        assertEquals(SpeedStage.A, state.stage, "stage and value size do not change")
        assertEquals(4_321_000L, state.metrics.elapsedMillis)
        assertEquals(25_000.0, state.metrics.distanceMeters)
    }

    @Test
    fun `stale does not change the speed stage under a full-size card`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(SpeedStage.B, session.state.value.stage)
        assertFalse(session.state.value.stale)

        advanceTimeBy(3_000L)
        runCurrent()
        val state = session.state.value
        assertTrue(state.stale)
        assertEquals(SpeedStage.B, state.stage, "stale does not change the stage")
        assertEquals(SizeClass.FullSize, state.painted.resident.sizeClass)
        assertEquals(RailChip.Stale(3), state.rail.chip)
        assertEquals(32, state.rail.heightDp)
        assertEquals(37, (state.speed as SpeedValue.Digits).kmh)
    }

    @Test
    fun `a link drop keeps the layout interactive without a blocking state`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()

        frames.setLink(hasLink = false)
        runCurrent()
        var state = session.state.value
        assertEquals(LinkIndicator.NoLink, state.rail.link)
        assertTrue(state.rail.expanded, "the rail expands on a dropped link")
        assertFalse(state.stale)
        assertEquals(SpeedValue.Digits(37), state.speed, "drop keeps the displayed values")
        assertEquals(ResidentKind.Metrics, state.resident.kind)

        // The ride layout still accepts interactions while the link is down.
        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertEquals(SpeedStage.B, session.state.value.stage, "stage still reacts to a resident")
        assertTrue(session.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        state = session.state.value
        assertEquals(ResidentKind.Metrics, state.resident.kind)
        assertEquals(SpeedStage.A, state.stage)
        assertEquals(LinkIndicator.NoLink, state.rail.link)
    }

    @Test
    fun `values go stale while the link is down and the chip still shows`() = runTest {
        val frames = TestFrameSource()
        val clock = FakeMonotonicClock(0L)
        val session = newSession(frames, clock)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()

        frames.setLink(hasLink = false)
        runCurrent()
        assertFalse(session.state.value.stale)

        clock.now = 3_000L
        advanceTimeBy(1_000L)
        runCurrent()
        val state = session.state.value
        assertTrue(state.stale)
        assertEquals(LinkIndicator.NoLink, state.rail.link, "the dot stays red for no link")
        assertTrue(state.rail.expanded)
        assertEquals(72, state.rail.heightDp)
        assertEquals(RailChip.Stale(3), state.rail.chip, "values still carry the stale word")
        assertEquals(SpeedValue.Digits(37), state.speed)
        assertEquals(4_320_000L, state.metrics.elapsedMillis)
        assertEquals(24_800.0, state.metrics.distanceMeters)
    }

    @Test
    fun `values go stale exactly three seconds after a frame off the tick phase`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        // The frame lands halfway through the 1 Hz ticker's first second.
        advanceTimeBy(500L)
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        assertFalse(session.state.value.stale)

        // 2.9 s after the frame: the 1 Hz ticker has published, still live.
        advanceTimeBy(2_999L)
        runCurrent()
        assertFalse(session.state.value.stale, "at 2.999 s values are not stale")
        assertNull(session.state.value.rail.chip)

        // 3.0 s after the frame: the deadline fires even though no ticker tick lands here.
        advanceTimeBy(1L)
        runCurrent()
        val state = session.state.value
        assertTrue(state.stale, "at exactly 3.0 s the values are stale")
        assertEquals(RailChip.Stale(3), state.rail.chip)
        assertEquals(3, state.rail.frameAgeSeconds)
        assertEquals(SpeedValue.Digits(37), state.speed)
    }

    @Test
    fun `ride end clears every live value and keeps stage A and the metrics row`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertEquals(SpeedStage.B, session.state.value.stage)
        assertEquals(SizeClass.FullSize, session.state.value.painted.resident.sizeClass)

        frames.endRide()
        runCurrent()
        var state = session.state.value
        assertEquals(SpeedValue.Digits(0), state.speed)
        assertEquals("0", RideFormat.speed(0))
        assertEquals(0L, state.metrics.elapsedMillis)
        assertEquals("0:00", RideFormat.elapsed(state.metrics.elapsedMillis ?: -1L))
        assertEquals(0.0, state.metrics.distanceMeters)
        assertEquals("0,0 км", RideFormat.distance(state.metrics.distanceMeters ?: -1.0))
        assertEquals(0.0, state.metrics.averageKmh)
        assertEquals("0,0 км/ч", RideFormat.average(state.metrics.averageKmh ?: -1.0))
        assertEquals(SpeedStage.A, state.stage, "ride end keeps stage A")
        assertEquals(ResidentKind.Metrics, state.resident.kind, "previous ride is hidden")
        assertEquals(SizeClass.Inline, state.painted.resident.sizeClass, "the metrics row stays")
        assertFalse(state.stale)
        assertNull(state.rail.chip)
        assertNull(state.rail.frameAgeSeconds)
        assertEquals(LinkIndicator.Live, state.rail.link)
        assertEquals(32, state.rail.heightDp)

        advanceTimeBy(10_000L)
        runCurrent()
        state = session.state.value
        assertFalse(state.stale, "an ended ride is never marked stale afterwards")
        assertNull(state.rail.chip)
        assertEquals(SpeedValue.Digits(0), state.speed)
        assertEquals(0L, state.metrics.elapsedMillis)
        assertEquals(0.0, state.metrics.distanceMeters)
    }

    @Test
    fun `ride end inside the three second window stops stale marking`() = runTest {
        val frames = TestFrameSource()
        val clock = FakeMonotonicClock(0L)
        val session = newSession(frames, clock)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()

        clock.now = 1_000L
        assertFalse(session.state.value.stale)
        frames.endRide()
        runCurrent()
        assertEquals(SpeedValue.Digits(0), session.state.value.speed)
        assertFalse(session.state.value.stale)

        // Well past the 3 s window: still zeros, no stale marks.
        clock.now = 5_000L
        advanceTimeBy(1_000L)
        runCurrent()
        val state = session.state.value
        assertFalse(state.stale)
        assertNull(state.rail.chip)
        assertNull(state.rail.frameAgeSeconds)
        assertEquals(SpeedValue.Digits(0), state.speed)
        assertEquals(0L, state.metrics.elapsedMillis)
        assertEquals(0.0, state.metrics.distanceMeters)
    }

    @Test
    fun `before the first frame the dash never becomes stale`() = runTest {
        val frames = TestFrameSource()
        val clock = FakeMonotonicClock(0L)
        val session = newSession(frames, clock)
        session.start(backgroundScope)
        runCurrent()

        clock.now = 10_000L
        advanceTimeBy(3_000L)
        runCurrent()
        val state = session.state.value
        assertEquals(SpeedValue.NoData, state.speed)
        assertNull(state.metrics.elapsedMillis)
        assertNull(state.metrics.distanceMeters)
        assertFalse(state.stale, "a value that was never live cannot be stale")
        assertNull(state.rail.chip)
        assertEquals(LinkIndicator.Live, state.rail.link)
        assertNull(state.rail.frameAgeSeconds)
    }

    @Test
    fun `the clock opens one settings sheet and closing clears it`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        assertFalse(session.state.value.settingsVisible)
        assertTrue(session.openSettings())
        runCurrent()
        assertTrue(session.state.value.settingsVisible)
        assertTrue(session.openSettings(), "повторный вызов не открывает вторую шторку")
        assertTrue(session.state.value.settingsVisible)

        session.closeSettings()
        runCurrent()
        assertFalse(session.state.value.settingsVisible)
        session.closeSettings()
        runCurrent()
        assertFalse(session.state.value.settingsVisible, "закрытие идемпотентно")
    }

    @Test
    fun `a call shown blocks the settings sheet until the call leaves`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline),
            ),
        )
        runCurrent()
        assertFalse(session.openSettings(), "E02-REQ-45: поверх звонка шторка не открывается")
        assertFalse(session.state.value.settingsVisible)

        assertTrue(session.dismiss(ResidentKind.Call, DismissReason.RemovedBySource))
        advanceTimeBy(VeloTimings.CARD_EXIT_MS.toLong())
        runCurrent()
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        assertTrue(session.openSettings(), "после ухода звонка шторка снова открывается")
        runCurrent()
        assertTrue(session.state.value.settingsVisible)
    }

    @Test
    fun `settings changes publish and persist all three through one callback`() = runTest {
        val frames = TestFrameSource()
        val saved = mutableListOf<RideSettings>()
        val session = newSession(frames, onSettingsChanged = { saved += it })
        session.start(backgroundScope)
        runCurrent()

        session.setMapTone(MapTone.Light)
        session.setHighContrast(true)
        session.setBrightnessPercent(40)
        runCurrent()

        val state = session.state.value
        assertEquals(MapTone.Light, state.mapTone)
        assertTrue(state.highContrast)
        assertEquals(40, state.brightnessPercent)
        assertEquals(
            listOf(
                RideSettings(mapTone = MapTone.Light, highContrast = false, brightnessPercent = 75),
                RideSettings(mapTone = MapTone.Light, highContrast = true, brightnessPercent = 75),
                RideSettings(mapTone = MapTone.Light, highContrast = true, brightnessPercent = 40),
            ),
            saved,
        )

        session.setBrightnessPercent(500)
        runCurrent()
        assertEquals(100, session.state.value.brightnessPercent, "яркость клампится в 20–100 %")
        assertEquals(RideSettings(MapTone.Light, true, 100), saved.last())
    }

    @Test
    fun `changing the map tone keeps the center-stage card and bands unchanged`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline),
            ),
        )
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()

        val before = session.state.value
        assertEquals(SpeedStage.B, before.stage)
        assertEquals(SizeClass.FullSize, before.painted.resident.sizeClass)
        val bandsBefore = BandLayout.bands(
            contentHeightDp = 780,
            geometry = SpeedGeometry.B,
            railExpanded = before.rail.expanded,
            stripVisible = before.stripVisible,
        )

        session.setMapTone(MapTone.Light)
        runCurrent()
        val light = session.state.value
        assertEquals(MapTone.Light, light.mapTone)
        assertEquals(before.stage, light.stage, "тональность карты не меняет ступень")
        assertEquals(before.resident, light.resident, "жилец сцены не меняется")
        assertTrue(before.painted.resident === light.painted.resident, "карточка не пересоздана")
        assertEquals(before.phase, light.phase, "фаза перехода та же")
        assertEquals(before.speed, light.speed)
        assertEquals(before.metrics, light.metrics)
        assertEquals(
            bandsBefore,
            BandLayout.bands(
                contentHeightDp = 780,
                geometry = SpeedGeometry.B,
                railExpanded = light.rail.expanded,
                stripVisible = light.stripVisible,
            ),
            "полосы не двигаются",
        )

        session.setMapTone(MapTone.Dark)
        runCurrent()
        assertEquals(before.phase, session.state.value.phase)
        assertEquals(before.mapTone, session.state.value.mapTone)
    }

    @Test
    fun `initial settings are published on the first state`() = runTest {
        val initial = RideSettings(mapTone = MapTone.Light, highContrast = true, brightnessPercent = 20)
        val session = newSession(TestFrameSource(), initialSettings = initial)
        assertEquals(MapTone.Light, session.state.value.mapTone)
        assertTrue(session.state.value.highContrast)
        assertEquals(20, session.state.value.brightnessPercent)
        session.start(backgroundScope)
        runCurrent()
        assertEquals(initial, RideSettings(
            mapTone = session.state.value.mapTone,
            highContrast = session.state.value.highContrast,
            brightnessPercent = session.state.value.brightnessPercent,
        ))
    }

    @Test
    fun `the filter verdict reaches the sheet state`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        assertNull(session.state.value.filterVerdict)
        assertEquals("как на основном телефоне", RideSettingsCopy.filterLabel(session.state.value.filterVerdict))

        frames.setFilterVerdict(2)
        runCurrent()
        assertEquals(2, session.state.value.filterVerdict)
        assertEquals("Только звонки", RideSettingsCopy.filterLabel(session.state.value.filterVerdict))

        frames.setFilterVerdict(null)
        runCurrent()
        assertNull(session.state.value.filterVerdict)
    }

    @Test
    fun `the settings link row sees frame age before the rail stale threshold`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        assertNull(session.state.value.frameAgeSeconds, "без кадра возраста нет")
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        assertEquals(0L, session.state.value.frameAgeSeconds)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1L, session.state.value.frameAgeSeconds)
        assertNull(session.state.value.rail.frameAgeSeconds, "строка статуса показывает возраст только с 3 с")

        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(3L, session.state.value.frameAgeSeconds)
        assertEquals(3L, session.state.value.rail.frameAgeSeconds)
    }

    private fun TestScope.newSession(
        frames: TestFrameSource,
        clock: MonotonicClock = VirtualClock(testScheduler),
        initialSettings: RideSettings = RideSettings(),
        onSettingsChanged: (RideSettings) -> Unit = {},
    ): RideSession =
        RideSession(
            clock = clock,
            frames = frames,
            wallClock = { "14:32" },
            initialSettings = initialSettings,
            onSettingsChanged = onSettingsChanged,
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

        private val _rideEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        override val rideEnded: Flow<Unit> = _rideEnded

        private val _filterVerdict = MutableStateFlow<Int?>(null)

        override val filterVerdict: StateFlow<Int?> = _filterVerdict

        fun emit(frame: TelemetryFrame) {
            _telemetry.tryEmit(frame)
        }

        fun setFilterVerdict(verdict: Int?) {
            _filterVerdict.value = verdict
        }

        fun endRide() {
            _rideEnded.tryEmit(Unit)
        }

        fun setLink(hasLink: Boolean) {
            _link.value = _link.value.copy(hasLink = hasLink)
        }
    }
}
