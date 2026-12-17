package com.velocompanion.companion.ride

import com.velocompanion.companion.notifications.NotificationCardIcon
import com.velocompanion.companion.notifications.NotificationSignal
import com.velocompanion.companion.notifications.NotificationSignalKind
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
import kotlin.test.assertNotNull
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
    fun `before the first frame the screen shows zeros on stage A with the metrics`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        val state = session.state.value
        assertEquals(SpeedValue.Digits(0), state.speed)
        assertEquals(RideMetrics(elapsedMillis = 0L, distanceMeters = 0.0), state.metrics)
        assertEquals("0", RideFormat.speed(0))
        assertEquals("0:00", RideFormat.elapsed(state.metrics.elapsedMillis ?: -1L))
        assertEquals("0,0 км", RideFormat.distance(state.metrics.distanceMeters ?: -1.0))
        assertEquals("0,0 км/ч", RideFormat.average(state.metrics.averageKmh ?: -1.0))
        assertEquals(ResidentKind.Metrics, state.resident.kind)
        assertEquals(SpeedStage.A, state.stage)
        assertEquals(SizeClass.Inline, state.painted.resident.sizeClass, "центр держат метрики")
        assertEquals(LinkIndicator.Live, state.rail.link, "канал жив, кадров ещё нет — точка зелёная")
        assertEquals("14:32", state.rail.clock)
        assertFalse(state.stale)
        assertNull(state.rail.chip)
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
        assertEquals("Связи нет · 0 с", RideCopy.linkDown(state.rail.linkDownSeconds ?: 0L))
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

    @Test
    fun `after one second without a frame the values become muted dashes`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        session.state.value.let { state ->
            assertEquals(SpeedValue.Digits(0), state.speed)
            assertEquals(RideMetrics(elapsedMillis = 0L, distanceMeters = 0.0), state.metrics)
        }

        advanceTimeBy(999L)
        runCurrent()
        assertEquals(SpeedValue.Digits(0), session.state.value.speed, "at 999 ms the values are still zeros")

        advanceTimeBy(1L)
        runCurrent()
        val state = session.state.value
        assertEquals(SpeedValue.NoData, state.speed)
        assertNull(state.metrics.elapsedMillis)
        assertNull(state.metrics.distanceMeters)
        assertNull(state.metrics.averageKmh)
        assertEquals("—", RideCopy.NO_DATA)
        assertFalse(state.stale, "an awaiting-data dash is never stale")
        assertNull(state.rail.chip, "the dash carries no stale chip")
        assertEquals(LinkIndicator.Live, state.rail.link, "a live channel with no frames is still green")
    }

    @Test
    fun `a frame before one second cancels the awaiting dash`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        advanceTimeBy(500L)
        frames.emit(TelemetryFrame(24, 24_800.0, 4_320_000, 0))
        runCurrent()
        advanceTimeBy(1_000L)
        runCurrent()

        val state = session.state.value
        assertEquals(SpeedValue.Digits(24), state.speed)
        assertEquals(4_320_000L, state.metrics.elapsedMillis)
        assertEquals(24_800.0, state.metrics.distanceMeters)
        assertFalse(state.stale)
    }

    @Test
    fun `the dash never becomes stale and clears before a stale mark can appear`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        advanceTimeBy(4_000L)
        runCurrent()
        var state = session.state.value
        assertEquals(SpeedValue.NoData, state.speed)
        assertNull(state.metrics.elapsedMillis)
        assertFalse(state.stale, "a value that never was live cannot be stale")
        assertNull(state.rail.chip)

        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()
        state = session.state.value
        assertEquals(SpeedValue.Digits(37), state.speed)
        assertFalse(state.stale, "a fresh value is live before the 3 s threshold")
        assertEquals(4_320_000L, state.metrics.elapsedMillis)

        advanceTimeBy(3_000L)
        runCurrent()
        state = session.state.value
        assertTrue(state.stale)
        assertEquals(SpeedValue.Digits(37), state.speed, "stale keeps the value and is not a dash")
        assertEquals(4_320_000L, state.metrics.elapsedMillis)
        assertEquals(24_800.0, state.metrics.distanceMeters)
        assertEquals(RailChip.Stale(3), state.rail.chip)
        assertTrue(state.speed is SpeedValue.Digits, "a stale value is never awaiting data")
    }

    @Test
    fun `the fallback button is offered only after more than five seconds and never enables the mode`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        var state = session.state.value
        assertTrue(state.rail.expanded, "a link down at startup opens the expanded rail")
        assertEquals(72, state.rail.heightDp)
        assertEquals(1, state.rail.rowCount)
        assertFalse(state.rail.fallback.offered)
        assertFalse(state.rail.fallback.active)
        val bands = BandLayout.bands(
            contentHeightDp = 780,
            geometry = SpeedGeometry.A,
            railExpanded = state.rail.expanded,
            railRowCount = state.rail.rowCount,
        )
        assertEquals(234, bands.mapDp, "the map band stays at 30%")
        assertEquals(780, bands.totalDp, "the layout remains intact")

        advanceTimeBy(5_000L)
        runCurrent()
        assertFalse(session.state.value.rail.fallback.offered, "at exactly 5.0 s it is not offered yet")
        assertFalse(session.state.value.rail.fallback.active)

        advanceTimeBy(1L)
        runCurrent()
        state = session.state.value
        assertTrue(state.rail.fallback.offered, "after 5 s the button is offered")
        assertTrue(state.rail.fallback.enabled)
        assertFalse(state.rail.fallback.active, "being offered never enables the mode")
        assertEquals(72, state.rail.heightDp, "the offer keeps the expanded rail at 72 dp")
        assertEquals(5L, state.rail.linkDownSeconds, "the link-down line counts seconds without a link")
        advanceTimeBy(999L)
        runCurrent()
        assertEquals(6L, session.state.value.rail.linkDownSeconds)
    }

    @Test
    fun `a rider tap toggles minimal-fallback and the rail shows its state`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(session.state.value.rail.fallback.offered)
        assertFalse(session.state.value.rail.fallback.active)

        assertTrue(session.toggleFallback(), "the rider tap enables the mode")
        runCurrent()
        var state = session.state.value
        assertTrue(state.rail.fallback.active)
        assertTrue(state.rail.showsLinkDownRow)
        assertEquals(1, state.rail.rowCount)
        assertEquals(72, state.rail.heightDp)
        assertEquals("GPS телефона на руле", state.rail.fallback.positionLabel)
        assertTrue(RideCopy.FALLBACK_ACTIVE_LINE.contains("GPS телефона на руле"))

        // Link returns: the rider decision is not overwritten by the link state.
        frames.setLink(hasLink = true)
        runCurrent()
        state = session.state.value
        assertTrue(state.rail.fallback.active, "the link state never disables the mode")
        assertFalse(state.rail.showsLinkDownRow)
        assertTrue(state.rail.showsActiveFallbackRow)
        assertEquals(72, state.rail.heightDp)
        assertEquals(1, state.rail.rowCount)
        assertEquals(LinkIndicator.Live, state.rail.link)

        assertTrue(session.toggleFallback(), "the second tap disables the mode")
        runCurrent()
        state = session.state.value
        assertFalse(state.rail.fallback.active)
        assertFalse(state.rail.showsActiveFallbackRow)
        assertFalse(state.rail.expanded)
        assertEquals(32, state.rail.heightDp)
    }

    @Test
    fun `minimal-fallback keeps every live value stale and never computes values from the fallback fix`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        frames.emit(TelemetryFrame(37, 24_800.0, 4_320_000, 0))
        runCurrent()

        frames.setLink(hasLink = false)
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(session.state.value.rail.fallback.offered)
        assertTrue(session.toggleFallback())
        runCurrent()
        assertTrue(session.state.value.stale, "mode on keeps every ride value stale")

        // A live primary frame while the mode is on updates values from telemetry
        // only; the forced stale mark stays, and time adds nothing on the companion.
        frames.setLink(hasLink = true)
        runCurrent()
        frames.emit(TelemetryFrame(24, 25_000.0, 4_321_000, 0))
        runCurrent()
        var state = session.state.value
        assertTrue(state.stale, "values stay stale while the mode is on")
        assertEquals(SpeedValue.Digits(24), state.speed)
        assertEquals(4_321_000L, state.metrics.elapsedMillis)
        assertEquals(25_000.0, state.metrics.distanceMeters)
        assertEquals(RideFormat.averageFrom(25_000.0, 4_321_000L), state.metrics.averageKmh)
        val snapshot = state

        advanceTimeBy(2_000L)
        runCurrent()
        state = session.state.value
        assertEquals(snapshot.speed, state.speed, "no value is computed from the fallback fix")
        assertEquals(snapshot.metrics, state.metrics, "speed, distance and elapsed stay the primary values")
        assertEquals(RideFormat.averageFrom(25_000.0, 4_321_000L), state.metrics.averageKmh)
        assertTrue(state.stale)

        assertTrue(session.toggleFallback())
        runCurrent()
        assertFalse(session.state.value.stale, "leaving fallback clears the forced stale mark")
    }

    @Test
    fun `minimal-fallback never marks awaiting dashes stale`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals(SpeedValue.NoData, session.state.value.speed)
        assertTrue(session.toggleFallback())
        runCurrent()
        val state = session.state.value
        assertTrue(state.rail.fallback.active)
        assertEquals(SpeedValue.NoData, state.speed)
        assertNull(state.metrics.elapsedMillis)
        assertFalse(state.stale, "E02-REQ-159: a dash is never marked stale")
        assertNull(state.rail.chip)
    }

    @Test
    fun `denied location disables the fallback button with the reason`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val access = FakeAccessSource(
            RideAccessSnapshot(location = RideAccess.Denied("нет разрешения на геолокацию")),
        )
        val session = newSession(frames, accessSource = access)
        session.start(backgroundScope)
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()

        val state = session.state.value
        assertTrue(state.rail.fallback.offered)
        assertFalse(state.rail.fallback.enabled)
        assertEquals("нет разрешения на геолокацию", state.rail.fallback.disabledReason)
        assertEquals("GPS телефона на руле", state.rail.fallback.positionLabel)

        val notice = state.rail.degradation
        assertNotNull(notice, "denied location still names the loss")
        assertEquals(DegradationKind.Denied, notice.kind)
        assertTrue(notice.line.contains("GPS телефона на руле"))
        assertTrue(notice.reason.contains("нет разрешения на геолокацию"))
        assertEquals("Настройки", notice.actionLabel)

        assertEquals(2, state.rail.rowCount, "link-down row plus one denied row")
        assertEquals(128, state.rail.heightDp, "two rows of 48dp fit two 48dp buttons without overlap")
        val bands = BandLayout.bands(
            contentHeightDp = 780,
            geometry = SpeedGeometry.A,
            railExpanded = state.rail.expanded,
            railRowCount = state.rail.rowCount,
        )
        assertEquals(234, bands.mapDp)
        assertEquals(146, bands.stageDp)
        assertEquals(780, bands.totalDp)

        assertFalse(session.toggleFallback(), "a denied location cannot enable the mode")
        runCurrent()
        assertFalse(session.state.value.rail.fallback.active)

        val affordances = StatusRailRules.affordances(
            state.rail,
            RideActions(onFallbackClick = {}, onDegradationAction = {}),
        )
        assertTrue(affordances.fallback)
        assertTrue(affordances.degradation, "denied state offers its 48 dp action")
    }

    @Test
    fun `denied location and bluetooth name both losses with one action and keep the layout reachable`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val access = FakeAccessSource(
            RideAccessSnapshot(
                bluetooth = RideAccess.Denied("нет разрешения Bluetooth"),
                location = RideAccess.Denied("нет разрешения на геолокацию"),
            ),
        )
        val session = newSession(frames, accessSource = access)
        session.start(backgroundScope)
        runCurrent()

        val state = session.state.value
        val notice = state.rail.degradation
        assertNotNull(notice)
        assertEquals(DegradationKind.Denied, notice.kind)
        assertTrue(notice.line.contains("Нет доступа"))
        assertTrue(notice.line.contains("связь с основным телефоном"))
        assertTrue(notice.line.contains("GPS телефона на руле"))
        assertTrue(notice.reason.contains("нет разрешения Bluetooth"))
        assertTrue(notice.reason.contains("нет разрешения на геолокацию"))
        assertEquals("Настройки", notice.actionLabel)
        assertEquals(128, state.rail.heightDp, "link-down row plus the denied row")
        assertEquals(234, BandLayout.bands(
            contentHeightDp = 780,
            geometry = SpeedGeometry.A,
            railExpanded = state.rail.expanded,
            railRowCount = state.rail.rowCount,
        ).mapDp)

        assertTrue(session.openSettings(), "the ride layout stays reachable")
        runCurrent()
        assertTrue(session.state.value.settingsVisible)
    }

    @Test
    fun `an unavailable capability shows the platform reason instead of a dead control`() = runTest {
        val frames = TestFrameSource(hasLink = true)
        val access = FakeAccessSource(
            RideAccessSnapshot(
                bluetooth = RideAccess.Unavailable("Bluetooth недоступен на этом устройстве"),
            ),
        )
        val session = newSession(frames, accessSource = access)
        session.start(backgroundScope)
        runCurrent()

        val state = session.state.value
        val notice = state.rail.degradation
        assertNotNull(notice)
        assertEquals(DegradationKind.Unavailable, notice.kind)
        assertTrue(notice.line.contains("Недоступно"))
        assertTrue(notice.line.contains("связь с основным телефоном"))
        assertEquals("Bluetooth недоступен на этом устройстве", notice.reason)
        assertEquals("Настройки", notice.actionLabel)
        assertEquals(1, state.rail.rowCount)
        assertEquals(48, state.rail.rowHeightDp)
        assertEquals(80, state.rail.heightDp)
        val affordances = StatusRailRules.affordances(
            state.rail,
            RideActions(onDegradationAction = {}),
        )
        assertTrue(affordances.degradation)
        assertFalse(
            StatusRailRules.affordances(state.rail, RideActions()).degradation,
            "a notice without a wired action never draws a dead control",
        )
    }

    @Test
    fun `refreshing access updates the degradation and fallback state`() = runTest {
        val frames = TestFrameSource(hasLink = false)
        val access = FakeAccessSource()
        val session = newSession(frames, accessSource = access)
        session.start(backgroundScope)
        runCurrent()
        assertNull(session.state.value.rail.degradation)
        assertTrue(session.state.value.rail.fallback.enabled)

        access.snapshot = RideAccessSnapshot(
            location = RideAccess.Denied("нет разрешения на геолокацию"),
        )
        session.refreshAccess()
        runCurrent()
        assertNotNull(session.state.value.rail.degradation)
        assertFalse(session.state.value.rail.fallback.enabled)
        assertEquals("нет разрешения на геолокацию", session.state.value.rail.fallback.disabledReason)

        access.snapshot = RideAccessSnapshot()
        session.refreshAccess()
        runCurrent()
        assertNull(session.state.value.rail.degradation)
        assertTrue(session.state.value.rail.fallback.enabled)
    }

    @Test
    fun `the three second timer starts at full opacity not at arrival`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceTimeBy(299)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Entering,
            "E04-REQ-80: the card is not yet at full opacity",
        )
        advanceTimeBy(1)
        runCurrent()
        val steady = session.state.value.phase
        assertTrue(steady is StagePhase.Steady && steady.resident.kind == ResidentKind.Notification)

        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Steady,
            "E04-REQ-81: still visible before 3 s from full opacity",
        )
        advanceTimeBy(1)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Exiting,
            "the timer hides the card at 3 s from full opacity",
        )
    }

    @Test
    fun `a new notification waits behind the visible one and the meta counts waiting cards`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1, sender = "Аня"))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2, sender = "Боря"))
        frames.emitNotification(posted(3, sender = "Вера"))
        runCurrent()

        val card = session.state.value.notification
        assertNotNull(card)
        assertEquals(1, card.notifId)
        assertEquals(2, card.waiting, "E04-REQ-73: +N equals the waiting count")
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)
    }

    @Test
    fun `six waiting cards drop the oldest waiting and the next card is the third`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        (2..7).forEach { frames.emitNotification(posted(it)) }
        runCurrent()
        assertEquals(5, session.state.value.notification?.waiting, "E04-REQ-84")

        advanceTimeBy(3_000)
        runCurrent()
        advanceToSteadyNotification(session)
        assertEquals(3, session.state.value.notification?.notifId, "E04-REQ-85: the oldest waiting was dropped")
    }

    @Test
    fun `updated visible replaces content and restarts the timer`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        advanceTimeBy(1_000)
        runCurrent()
        frames.emitNotification(updated(1, text = "new"))
        runCurrent()
        assertEquals("new", session.state.value.notification?.text)

        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Steady,
            "E04-REQ-86: the old deadline does not hide the updated card",
        )
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Exiting)
    }

    @Test
    fun `updated visible with identical content still restarts the timer`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1, sender = "Аня", text = "same"))
        advanceToSteadyNotification(session)
        advanceTimeBy(1_000)
        runCurrent()
        frames.emitNotification(updated(1, sender = "Аня", text = "same"))
        runCurrent()

        assertEquals("same", session.state.value.notification?.text)
        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Steady,
            "E04-REQ-86: the old deadline at 3 s from the first show must not hide the card",
        )
        advanceTimeBy(1)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Exiting,
            "the identical update gets a fresh 3 s",
        )
    }

    @Test
    fun `an update before full opacity does not start the timer before Steady`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceTimeBy(100)
        runCurrent()
        frames.emitNotification(updated(1))
        runCurrent()

        advanceToSteadyNotification(session)
        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(
            session.state.value.phase is StagePhase.Steady,
            "E04-REQ-80: the timer runs from full opacity, not from the update",
        )
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Exiting)
    }

    @Test
    fun `updated waiting changes the card that later shows in place`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2, text = "old"))
        frames.emitNotification(updated(2, text = "new"))
        runCurrent()
        assertEquals(1, session.state.value.notification?.waiting)

        advanceTimeBy(3_000)
        runCurrent()
        advanceToSteadyNotification(session)
        assertEquals(2, session.state.value.notification?.notifId)
        assertEquals("new", session.state.value.notification?.text)
    }

    @Test
    fun `removed visible hides at once and the next waiting card follows`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2))
        runCurrent()
        frames.emitNotification(removed(1))
        runCurrent()

        assertTrue(session.state.value.phase is StagePhase.Exiting, "E04-REQ-88: no 3 s wait")
        advanceToSteadyNotification(session)
        assertEquals(2, session.state.value.notification?.notifId)
    }

    @Test
    fun `removed waiting is dropped without ever being shown`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2))
        frames.emitNotification(posted(3))
        runCurrent()
        frames.emitNotification(removed(2))
        runCurrent()
        assertEquals(1, session.state.value.notification?.waiting, "E04-REQ-89")

        advanceTimeBy(3_000)
        runCurrent()
        advanceToSteadyNotification(session)
        assertEquals(3, session.state.value.notification?.notifId)
    }

    @Test
    fun `swipe dismisses the local notification and shows the next waiting card`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2))
        runCurrent()

        assertTrue(session.swipeDismissNotification(), "E04-REQ-90")
        assertTrue(session.state.value.phase is StagePhase.Exiting)
        advanceToSteadyNotification(session)
        assertEquals(2, session.state.value.notification?.notifId, "E04-REQ-92")
    }

    @Test
    fun `swipe does not target a call resident`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        assertTrue(
            session.request(
                ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline),
            ),
        )
        advanceTimeBy(300)
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        assertFalse(session.swipeDismissNotification(), "E04-REQ-93")
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
    }

    @Test
    fun `a cached icon is used and a missing one falls back to the sender glyph or bell`() = runTest {
        val mask = List(32) { it.toByte() }
        val withIcon = TestFrameSource()
        val iconSession = newSession(withIcon)
        iconSession.start(backgroundScope)
        runCurrent()
        withIcon.emitNotification(iconSignal(iconId = 5, bitmap = mask))
        withIcon.emitNotification(posted(1, sender = "Аня", iconId = 5))
        advanceToSteadyNotification(iconSession)
        assertEquals(
            mask,
            (iconSession.state.value.notification?.icon as NotificationCardIcon.Mask).bytes,
        )

        val glyphSource = TestFrameSource()
        val glyphSession = newSession(glyphSource)
        glyphSession.start(backgroundScope)
        runCurrent()
        glyphSource.emitNotification(posted(2, sender = "Боря", iconId = 0))
        advanceToSteadyNotification(glyphSession)
        assertEquals(
            "Б",
            (glyphSession.state.value.notification?.icon as NotificationCardIcon.Glyph).letter,
        )

        val bellSource = TestFrameSource()
        val bellSession = newSession(bellSource)
        bellSession.start(backgroundScope)
        runCurrent()
        bellSource.emitNotification(posted(3, sender = "", iconId = 0))
        advanceToSteadyNotification(bellSession)
        assertTrue(bellSession.state.value.notification?.icon is NotificationCardIcon.Bell)
    }

    @Test
    fun `a call preempts the current card within 120 ms and holds until it ends`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1))
        advanceToSteadyNotification(session)
        frames.emitNotification(call(7, "Мама"))
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Exiting)

        advanceTimeBy(119)
        runCurrent()
        assertEquals(
            ResidentKind.Notification,
            session.state.value.resident.kind,
            "the old card is still painted just before 120 ms",
        )
        advanceTimeBy(1)
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind, "E04-REQ-104: preempted within 120 ms")
        assertEquals("Мама", session.state.value.call?.sender)
        assertEquals(SpeedStage.B, session.state.value.stage, "E02 stage follows the full-size call resident")

        advanceTimeBy(10_000)
        runCurrent()
        val phase = session.state.value.phase
        assertTrue(
            phase is StagePhase.Steady && phase.resident.kind == ResidentKind.Call,
            "E04-REQ-106: the call holds until it ends",
        )
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
    }

    @Test
    fun `the queue freezes under a call and the interrupted card returns first with a fresh three seconds`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1, sender = "Аня"))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2, sender = "Боря"))
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        frames.emitNotification(call(7))
        runCurrent()
        advanceToSteadyCall(session)
        advanceTimeBy(10_000)
        runCurrent()
        val held = session.state.value.phase
        assertTrue(
            held is StagePhase.Steady && held.resident.kind == ResidentKind.Call,
            "E04-REQ-105, 108: the queue timer is cancelled and never auto-advances under the call",
        )

        frames.emitNotification(removed(7))
        runCurrent()
        advanceToSteadyNotification(session)
        assertEquals(1, session.state.value.notification?.notifId, "E04-REQ-107: the interrupted card returns to the head")
        assertEquals(1, session.state.value.notification?.waiting, "the second card still waits")

        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady, "the returned card gets a fresh 3 s")
        advanceTimeBy(1)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Exiting, "the returned card hides after its fresh 3 s")
        advanceToSteadyNotification(session)
        assertEquals(2, session.state.value.notification?.notifId, "the queue continues after the returned card")
    }

    @Test
    fun `updates of the ringing notif id refresh the caller and keep the call card`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(call(7, "Мама"))
        runCurrent()
        advanceToSteadyCall(session)
        frames.emitNotification(call(7, "Мама Петровна"))
        runCurrent()

        assertEquals("Мама Петровна", session.state.value.call?.sender)
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind, "E04-REQ-106: updates do not end the call")
    }

    @Test
    fun `a missed call shows its card for eight seconds and then becomes the chip`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session)
        assertEquals(ResidentKind.MissedCall, session.state.value.resident.kind)
        assertEquals("Мама", session.state.value.missedCall?.sender)
        assertEquals(SpeedStage.B, session.state.value.stage)

        advanceTimeBy(7_999)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady, "E04-REQ-109: still the missed card before 8 s")
        assertNull(session.state.value.rail.chip, "the chip appears only when the 8 s card hides")
        advanceTimeBy(1)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip, "E04-REQ-110: 8 s -> chip")

        advanceTimeBy(1_000)
        runCurrent()
        assertNull(session.state.value.missedCall)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        assertEquals(SpeedStage.A, session.state.value.stage)

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(
            RailChip.MissedCall,
            session.state.value.rail.chip,
            "E04-REQ-111, 114: the chip stays until a tap or a new call",
        )
    }

    @Test
    fun `a missed call during a ringing call waits for the call to end and then the queue continues`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1, sender = "Аня"))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2, sender = "Боря"))
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        frames.emitNotification(call(7))
        runCurrent()
        advanceToSteadyCall(session)
        frames.emitNotification(missed(8, "Мама"))
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind, "the 900 call is not cut by a miss")
        assertNull(session.state.value.missedCall)
        assertNull(session.state.value.rail.chip)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)

        frames.emitNotification(removed(7))
        runCurrent()
        advanceToSteadyMissedCall(session, maxMillis = 5_000)
        assertEquals("Мама", session.state.value.missedCall?.sender)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)

        advanceToSteadyNotification(session, maxMillis = 5_000)
        assertEquals(1, session.state.value.notification?.notifId, "E04-REQ-107, 119: the interrupted card returns first")
        assertEquals(1, session.state.value.notification?.waiting)
        advanceTimeBy(3_000)
        runCurrent()
        advanceToSteadyNotification(session, maxMillis = 5_000)
        assertEquals(2, session.state.value.notification?.notifId, "the queue continues after the missed card")
    }

    @Test
    fun `a missed call with the ringing notif id ends the call and shows the missed card`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(call(7, "Мама"))
        runCurrent()
        advanceToSteadyCall(session)
        frames.emitNotification(missed(7, "Мама"))
        runCurrent()
        advanceToSteadyMissedCall(session)

        assertEquals(ResidentKind.MissedCall, session.state.value.resident.kind)
        assertEquals("Мама", session.state.value.missedCall?.sender)
        assertNull(session.state.value.call)
    }

    @Test
    fun `the chip tap reopens the last missed card for eight seconds and returns to the chip`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)

        assertTrue(session.openLastMissedCall(), "E04-REQ-113")
        runCurrent()
        assertNull(session.state.value.rail.chip, "the chip is hidden while the last missed card is reopened")
        advanceToSteadyMissedCall(session)
        assertEquals("Мама", session.state.value.missedCall?.sender)

        advanceTimeBy(7_999)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip, "the reopened card returns to the chip")
    }

    @Test
    fun `a new missed call replaces the stored one and only the latest is reopened`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8, "Мама"))
        runCurrent()
        advanceToSteadyMissedCall(session)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)

        frames.emitNotification(missed(9, "Боря"))
        runCurrent()
        assertNull(session.state.value.rail.chip, "the new missed call hides the old chip")
        advanceToSteadyMissedCall(session)
        assertEquals("Боря", session.state.value.missedCall?.sender)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)

        assertTrue(session.openLastMissedCall())
        advanceToSteadyMissedCall(session)
        assertEquals("Боря", session.state.value.missedCall?.sender, "E04-REQ-115: only the last missed call is stored")
    }

    @Test
    fun `a new missed call while the card is visible replaces it and restarts its eight seconds`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8, "Мама"))
        runCurrent()
        advanceToSteadyMissedCall(session)
        advanceTimeBy(3_000)
        runCurrent()

        frames.emitNotification(missed(9, "Боря"))
        runCurrent()
        assertEquals("Боря", session.state.value.missedCall?.sender, "E04-REQ-116: the new missed call replaces the card")
        assertTrue(session.state.value.phase is StagePhase.Steady)

        advanceTimeBy(7_999)
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady, "the replacement restarts the 8 s")
        assertNull(session.state.value.rail.chip)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)
    }

    @Test
    fun `a new call hides the chip and an answered call does not bring it back`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)

        frames.emitNotification(call(7))
        runCurrent()
        assertNull(session.state.value.rail.chip, "E04-REQ-116: a new call hides the missed chip")
        advanceToSteadyCall(session)
        assertEquals("Мама", session.state.value.call?.sender)
        frames.emitNotification(removed(7))
        runCurrent()
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        assertNull(session.state.value.missedCall)
        assertNull(session.state.value.rail.chip, "E04-REQ-114: the chip stays gone after an answered call")
    }

    @Test
    fun `the chip does not occupy the center stage or change the speed stage`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session)
        advanceTimeBy(8_000)
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)
        assertNull(session.state.value.missedCall)
        assertEquals(ResidentKind.Metrics, session.state.value.resident.kind)
        assertEquals(SpeedStage.A, session.state.value.stage, "E04-REQ-117: the chip is not a stage resident")
    }

    @Test
    fun `while values are stale the stale chip wins and the missed chip returns with the first fresh frame`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session)
        advanceTimeBy(8_000)
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        frames.emit(TelemetryFrame(37, 1_000.0, 60_000, 0))
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)
        assertFalse(session.state.value.stale)

        advanceTimeBy(3_000)
        runCurrent()
        assertTrue(session.state.value.stale)
        assertEquals(RailChip.Stale(3), session.state.value.rail.chip, "E04-REQ-118: stale temporarily wins")

        frames.emit(TelemetryFrame(24, 1_200.0, 62_000, 0))
        runCurrent()
        assertFalse(session.state.value.stale)
        assertEquals(
            RailChip.MissedCall,
            session.state.value.rail.chip,
            "the missed chip returns with the first fresh frame",
        )
    }

    @Test
    fun `a missed call arriving over a notification returns it to the queue head after the missed card`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(posted(1, sender = "Аня"))
        advanceToSteadyNotification(session)
        frames.emitNotification(posted(2, sender = "Боря"))
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session, maxMillis = 5_000)
        assertEquals("Мама", session.state.value.missedCall?.sender)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(RailChip.MissedCall, session.state.value.rail.chip)

        advanceToSteadyNotification(session, maxMillis = 5_000)
        assertEquals(1, session.state.value.notification?.notifId, "the interrupted notification returns first")
        assertEquals(1, session.state.value.notification?.waiting)
    }

    @Test
    fun `swipe does not target a missed-call resident`() = runTest {
        val frames = TestFrameSource()
        val session = newSession(frames)
        session.start(backgroundScope)
        runCurrent()

        frames.emitNotification(missed(8))
        runCurrent()
        advanceToSteadyMissedCall(session)

        assertFalse(session.swipeDismissNotification(), "E04-REQ-103, 120: no swipe on a missed card")
        assertEquals(ResidentKind.MissedCall, session.state.value.resident.kind)
    }

    private fun posted(
        id: Int,
        sender: String = "Аня",
        text: String = "Привет",
        iconId: Int = 0,
    ): NotificationSignal.Event = NotificationSignal.Event(
        kind = NotificationSignalKind.Posted,
        notifId = id,
        iconId = iconId,
        sender = sender,
        text = text,
        resident = ResidentRequest(
            kind = ResidentKind.Notification,
            source = ResidentSource.NotificationPipeline,
        ),
    )

    private fun updated(
        id: Int,
        sender: String = "Аня",
        text: String = "Привет",
        iconId: Int = 0,
    ): NotificationSignal.Event = posted(id, sender, text, iconId).copy(
        kind = NotificationSignalKind.Updated,
    )

    private fun removed(id: Int): NotificationSignal.Event = NotificationSignal.Event(
        kind = NotificationSignalKind.Removed,
        notifId = id,
        iconId = 0,
        sender = "",
        text = "",
        resident = null,
    )

    private fun call(id: Int, sender: String = "Мама"): NotificationSignal.Event = NotificationSignal.Event(
        kind = NotificationSignalKind.Call,
        notifId = id,
        iconId = 0,
        sender = sender,
        text = "",
        resident = ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline),
    )

    private fun missed(id: Int, sender: String = "Мама"): NotificationSignal.Event = NotificationSignal.Event(
        kind = NotificationSignalKind.MissedCall,
        notifId = id,
        iconId = 0,
        sender = sender,
        text = "",
        resident = ResidentRequest(ResidentKind.MissedCall, source = ResidentSource.NotificationPipeline),
    )

    private fun iconSignal(iconId: Int, bitmap: List<Byte>): NotificationSignal.Icon =
        NotificationSignal.Icon(
            iconId = iconId,
            packageDigest = 0x1234,
            format = 1,
            bitmap = bitmap,
        )

    private fun TestScope.advanceToSteadyNotification(
        session: RideSession,
        maxMillis: Long = 3_000,
    ) {
        var elapsed = 0L
        while (elapsed < maxMillis) {
            advanceTimeBy(1)
            runCurrent()
            elapsed += 1
            val phase = session.state.value.phase
            if (phase is StagePhase.Steady && phase.resident.kind == ResidentKind.Notification) return
        }
        error("no steady notification within $maxMillis ms")
    }

    private fun TestScope.advanceToSteadyCall(
        session: RideSession,
        maxMillis: Long = 3_000,
    ) {
        var elapsed = 0L
        while (elapsed < maxMillis) {
            advanceTimeBy(1)
            runCurrent()
            elapsed += 1
            val phase = session.state.value.phase
            if (phase is StagePhase.Steady && phase.resident.kind == ResidentKind.Call) return
        }
        error("no steady call within $maxMillis ms")
    }

    private fun TestScope.advanceToSteadyMissedCall(
        session: RideSession,
        maxMillis: Long = 3_000,
    ) {
        var elapsed = 0L
        while (elapsed < maxMillis) {
            advanceTimeBy(1)
            runCurrent()
            elapsed += 1
            val phase = session.state.value.phase
            if (phase is StagePhase.Steady && phase.resident.kind == ResidentKind.MissedCall) return
        }
        error("no steady missed call within $maxMillis ms")
    }

    private fun TestScope.newSession(
        frames: TestFrameSource,
        clock: MonotonicClock = VirtualClock(testScheduler),
        initialSettings: RideSettings = RideSettings(),
        onSettingsChanged: (RideSettings) -> Unit = {},
        accessSource: RideAccessSource = RideAccessSource { RideAccessSnapshot() },
    ): RideSession =
        RideSession(
            clock = clock,
            frames = frames,
            wallClock = { "14:32" },
            initialSettings = initialSettings,
            onSettingsChanged = onSettingsChanged,
            accessSource = accessSource,
        )

    private class FakeAccessSource(
        var snapshot: RideAccessSnapshot = RideAccessSnapshot(),
    ) : RideAccessSource {

        override fun read(): RideAccessSnapshot = snapshot
    }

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

        private val _notifications = MutableSharedFlow<NotificationSignal>(extraBufferCapacity = 32)

        override val notifications: Flow<NotificationSignal> = _notifications

        fun emitNotification(signal: NotificationSignal) {
            _notifications.tryEmit(signal)
        }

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
