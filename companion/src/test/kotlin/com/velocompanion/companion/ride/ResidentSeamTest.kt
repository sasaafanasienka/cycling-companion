package com.velocompanion.companion.ride

import com.velocompanion.companion.notifications.NotificationResidentReader
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.ui.theme.VeloTimings
import com.velocompanion.protocol.payload.NotificationEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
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
 * Шов центральной сцены как контракт (E02-INV-5, E02-REQ-47, 48, 52, 53, 54, 55).
 *
 * Проверяется поведение, а не структура: каждый жилец входит одним
 * `ResidentRequest`, сцена рисует его по классу размера и не знает ни источника,
 * ни идентификатора вида, а вид, которого ей не объявляли, она игнорирует.
 * Тестовый третий вид — фикстура, а не продуктовый вид (Notes истории).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ResidentSeamTest {

    @Test
    fun `every canonical kind enters through one request and the stage draws it`() = runTest {
        val kinds = listOf(
            ResidentKind.Notification to ResidentSource.NotificationPipeline,
            ResidentKind.MissedCall to ResidentSource.NotificationPipeline,
            ResidentKind.Media to ResidentSource.MediaPipeline,
            ResidentKind.Call to ResidentSource.CallPipeline,
        )

        kinds.forEach { (kind, source) ->
            val session = newSession()
            session.start(backgroundScope)
            runCurrent()

            assertTrue(
                session.request(ResidentRequest(kind, source = source)),
                "${kind.id}: запрос принят через единственный вход сцены",
            )
            settle(session)

            val state = session.state.value
            assertEquals(kind, state.resident.kind)
            assertEquals(kind.priority, state.resident.priority)
            assertEquals(kind.sizeClass, state.resident.sizeClass)
            assertEquals(source, state.resident.source, "источник доехал до состояния, но не решает вид")
        }
    }

    @Test
    fun `a third kind declared by its source needs no change to the stage`() = runTest {
        // Объявление вида и набор принятых — вот и всё расширение: арбитраж,
        // отрисовка и ступень не меняются (E02-REQ-54).
        val card = ResidentKind("test_card", priority = 800, sizeClass = SizeClass.FullSize)
        val session = newSession(acceptedKinds = ResidentKind.CANONICAL + card)
        session.start(backgroundScope)
        runCurrent()

        assertTrue(session.request(ResidentRequest(card, source = ResidentSource.NotificationPipeline)))
        settle(session)

        val state = session.state.value
        assertEquals(card, state.resident.kind)
        assertEquals(SizeClass.FullSize, state.painted.resident.sizeClass)
        assertEquals(SpeedStage.B, state.stage)
        assertEquals(800, state.resident.priority, "уровень взят из объявления вида")

        val inline = ResidentKind("test_inline", priority = 700, sizeClass = SizeClass.Inline)
        val inlineSession = newSession(acceptedKinds = ResidentKind.CANONICAL + inline)
        inlineSession.start(backgroundScope)
        runCurrent()
        assertTrue(inlineSession.request(ResidentRequest(inline, source = ResidentSource.MediaPipeline)))
        settle(inlineSession)

        assertEquals(inline, inlineSession.state.value.resident.kind)
        assertEquals(SpeedStage.A, inlineSession.state.value.stage, "компактный вид ступень не трогает")
    }

    @Test
    fun `an unknown kind is ignored and the current resident stays`() = runTest {
        val session = newSession()
        session.start(backgroundScope)
        runCurrent()
        assertTrue(session.request(notification()))
        settle(session)

        assertFalse(
            session.request(
                ResidentRequest(
                    kind = ResidentKind("test_card", priority = 800, sizeClass = SizeClass.FullSize),
                    source = ResidentSource.NotificationPipeline,
                ),
            ),
            "вид, которого сцена не знает, отбрасывается",
        )
        assertEquals(ResidentKind.Notification, session.state.value.resident.kind)
        assertFalse(session.transitioning(), "переход не начался")
    }

    @Test
    fun `the stage follows the size class and never the kind`() {
        val fixtures = listOf(
            ResidentKind("test_card", priority = 800, sizeClass = SizeClass.FullSize),
            ResidentKind("test_inline", priority = 700, sizeClass = SizeClass.Inline),
        )

        (ResidentKind.CANONICAL + fixtures).forEach { kind ->
            val resident = Resident(kind, kind.priority, kind.sizeClass, ResidentSource.NotificationPipeline)
            val expected = if (kind.sizeClass == SizeClass.FullSize) SpeedStage.B else SpeedStage.A
            val plan = SpeedStageRule.plan(expected, availableWidthDp = 1_000f) { _, _ -> 0f }

            assertEquals(expected, SpeedStageRule.stage(resident), "${kind.id}: ступень из класса размера")
            assertEquals(
                if (expected == SpeedStage.B) 60f else 148f,
                plan.valueSp,
                "${kind.id}: кегль ступени",
            )
        }
    }

    @Test
    fun `the metrics are the resident at 100 with no source pipeline`() {
        assertEquals(100, Resident.Metrics.priority)
        assertEquals(ResidentKind.Metrics, Resident.Metrics.kind)
        assertEquals(SizeClass.Inline, Resident.Metrics.sizeClass)
        assertEquals(ResidentSource.Metrics, Resident.Metrics.source)
        assertEquals(SpeedStage.A, SpeedStageRule.stage(Resident.Metrics))
    }

    @Test
    fun `a request during a transition keeps one transition and the higher resident wins`() = runTest {
        val session = newSession()
        session.start(backgroundScope)
        runCurrent()

        assertTrue(session.request(notification()))
        // Середина выхода метрик: сцена уже в переходе.
        advanceTimeBy(VeloTimings.CARD_EXIT_MS / 2L)
        runCurrent()
        assertTrue(session.transitioning())

        assertTrue(session.request(call()), "звонок принимается посреди перехода")
        advanceTimeBy(VeloTimings.CALL_PREEMPT_MS.toLong())
        runCurrent()
        assertEquals(ResidentKind.Call, session.state.value.resident.kind)
        assertEquals(SpeedStage.B, session.state.value.stage)

        advanceTimeBy(VeloTimings.STAGE_ENTER_MS.toLong())
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady, "переход закончился, второй не появился")
    }

    @Test
    fun `a call frame off the wire takes the stage at 900`() = runTest {
        val session = newSession()
        session.start(backgroundScope)
        runCurrent()

        val request = assertNotNull(NotificationResidentReader().read(NotificationEvent.CALL))
        assertTrue(session.request(request))
        settle(session)

        val state = session.state.value
        assertEquals(ResidentKind.Call, state.resident.kind)
        assertEquals(900, state.resident.priority)
        assertEquals(SpeedStage.B, state.stage, "звонок — полноразмерный жилец")
        assertEquals(SizeClass.FullSize, state.painted.resident.sizeClass)
    }

    private fun notification(): ResidentRequest =
        ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline)

    private fun call(): ResidentRequest =
        ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline)

    /** Довести текущий переход до устойчивого состояния: выход 180ms, вход 120ms. */
    private suspend fun TestScope.settle(session: RideSession) {
        advanceTimeBy((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS).toLong())
        runCurrent()
        assertTrue(session.state.value.phase is StagePhase.Steady, "переход доигран")
    }

    private fun TestScope.newSession(
        acceptedKinds: Set<ResidentKind> = ResidentKind.CANONICAL,
    ): RideSession = RideSession(
        clock = SeamClock(testScheduler),
        frames = NoFrames,
        wallClock = { "14:32" },
        acceptedKinds = acceptedKinds,
    )

    private class SeamClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {

        override fun nowMillis(): Long = scheduler.currentTime
    }

    /** Кадров нет: этой истории нужен только шов сцены, а не значения поездки. */
    private object NoFrames : RideFrameSource {

        override val telemetry: Flow<TelemetryFrame> = emptyFlow()

        override val link: StateFlow<LinkSnapshot> = MutableStateFlow(LinkSnapshot(hasLink = true))

        override val rideEnded: Flow<Unit> = emptyFlow()

        override val filterVerdict: StateFlow<Int?> = MutableStateFlow(null)
    }
}
