package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloTimings
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Арбитраж центральной сцены (V2): приоритеты 900/800/700/100, вытеснение
 * звонком за 120ms, последовательные 180 + 120ms и возврат прежнего жильца через
 * 600ms в его размере.
 *
 * Часы подставные: тест двигает их сам, поэтому «прошло 179ms» — это число, а не
 * ожидание. Утверждения наблюдаемые: кто именно виден в каждой фазе и что сцена
 * рисует в каждый момент (`StagePresentation`), а не счётчик, который не может
 * быть другим по построению.
 */
class CenterStageArbiterTest {

    private lateinit var clock: FakeMonotonicClock
    private lateinit var arbiter: CenterStageArbiter

    @Before
    fun setUp() {
        clock = FakeMonotonicClock()
        arbiter = CenterStageArbiter(clock)
    }

    @Test
    fun `metrics hold the stage by default with priority 100`() {
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind)
        assertEquals(ResidentKind.Metrics.priority, arbiter.visible.priority)
        assertEquals(SizeClass.Inline, arbiter.visible.sizeClass)
        assertEquals(StagePhase.Steady(Resident.Metrics), arbiter.snapshot.phase)
    }

    @Test
    fun `the loser stays painted for 180 ms and the winner enters for 120 ms`() {
        assertTrue(arbiter.request(notification()))

        // Фаза выхода: рисуется проигравший, а не победитель.
        assertTrue(arbiter.snapshot.phase is StagePhase.Exiting)
        assertEquals(ResidentKind.Metrics, StagePresentation.painted(arbiter.snapshot.phase, 0.5f).resident.kind)
        assertEquals(0.5f, StagePresentation.painted(arbiter.snapshot.phase, 0.5f).alpha, 0.001f)
        assertEquals(VeloTimings.CARD_EXIT_MS, StagePresentation.exitMillis(arbiter.snapshot.phase))

        clock.advanceBy(VeloTimings.CARD_EXIT_MS - 1)
        arbiter.advance()
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind)

        clock.advanceBy(1)
        arbiter.advance()
        val entering = arbiter.snapshot.phase
        assertTrue(entering is StagePhase.Entering)
        val painted = StagePresentation.painted(entering, 0.5f)
        assertEquals(ResidentKind.Notification, painted.resident.kind)
        assertTrue(painted.alpha > StagePresentation.ENTER_ALPHA_FLOOR)
        assertEquals(4f, painted.riseDp, 0.001f, "подъём 8dp к концу входа")
        assertEquals(
            VeloTimings.STAGE_ENTER_MS,
            StagePresentation.enterMillis(entering),
            "вход на смене жильца — 120ms: уходящий уже был",
        )

        clock.advanceBy(VeloTimings.STAGE_ENTER_MS - 1)
        arbiter.advance()
        assertTrue(arbiter.snapshot.phase is StagePhase.Entering)

        clock.advanceBy(1)
        arbiter.advance()
        assertTrue(arbiter.snapshot.phase is StagePhase.Steady)
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
        assertEquals(ResidentKind.Notification.priority, arbiter.visible.priority)
        assertEquals(SizeClass.FullSize, arbiter.visible.sizeClass)
        assertEquals(ResidentSource.NotificationPipeline, arbiter.visible.source)
    }

    @Test
    fun `an entry without a predecessor lasts the full 180 ms`() {
        show(ResidentKind.Media)
        show(ResidentKind.Notification)

        val dismissedAt = clock.now
        assertTrue(arbiter.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))
        clock.now = dismissedAt + VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS
        arbiter.advance()

        // Возврат прежнего жильца: перед входом выхода нет, поэтому вход — 180ms.
        clock.now = dismissedAt + VeloTimings.RETURN_DELAY_MS
        arbiter.advance()
        val entering = arbiter.snapshot.phase
        assertTrue(entering is StagePhase.Entering)
        assertEquals(ResidentKind.Media, entering.winner.kind)
        assertFalse(entering.fromExit, "перед возвратом никто не уходил")
        assertEquals(VeloTimings.CARD_ENTER_MS, StagePresentation.enterMillis(entering))

        clock.advanceBy(VeloTimings.CARD_ENTER_MS - 1L)
        arbiter.advance()
        assertTrue(arbiter.snapshot.phase is StagePhase.Entering, "вход ещё идёт")

        clock.advanceBy(1)
        arbiter.advance()
        assertTrue(arbiter.snapshot.phase is StagePhase.Steady)
    }

    @Test
    fun `the stage paints exactly one resident at every moment of a swap`() {
        assertTrue(arbiter.request(notification()))

        // Через оба перехода: выход 180ms, затем вход 120ms.
        val phases = mutableListOf<StagePhase>()
        repeat((VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS) / 10) {
            phases += arbiter.snapshot.phase
            clock.advanceBy(10)
            arbiter.advance()
        }
        phases += arbiter.snapshot.phase

        phases.distinct().forEach { phase ->
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { progress ->
                val painted = StagePresentation.painted(phase, progress)
                // Пока идёт выход — виден проигравший; после него — победитель.
                when (phase) {
                    is StagePhase.Exiting -> assertEquals(phase.loser.kind, painted.resident.kind)
                    is StagePhase.Entering -> assertEquals(phase.winner.kind, painted.resident.kind)
                    is StagePhase.Steady -> assertEquals(phase.resident.kind, painted.resident.kind)
                }
                assertTrue(painted.alpha in 0f..1f)
            }
        }
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
    }

    @Test
    fun `the stage is never fully transparent on the frame where the phases meet`() {
        assertTrue(arbiter.request(notification()))

        // Стык фаз: уходящий уже погас, входящий ещё не набрал полную
        // прозрачность. INV-18 не даёт им быть одновременно, поэтому вход
        // начинается не с нуля, а с ENTER_ALPHA_FLOOR.
        clock.advanceBy(VeloTimings.CARD_EXIT_MS.toLong())
        arbiter.advance()
        val meeting = arbiter.snapshot.phase
        assertTrue(meeting is StagePhase.Entering)

        assertEquals(
            StagePresentation.ENTER_ALPHA_FLOOR,
            StagePresentation.painted(meeting, 0f).alpha,
            0.001f,
        )
        assertTrue(StagePresentation.painted(meeting, 0f).alpha > 0f, "кадр стыка не пустой")
        assertEquals(1f, StagePresentation.painted(meeting, 1f).alpha, 0.001f)

        // И у выхода: к концу он гаснет, но кадр передаётся входящему.
        assertTrue(StagePresentation.painted(meeting, 0.5f).alpha > StagePresentation.ENTER_ALPHA_FLOOR)
    }

    @Test
    fun `a call replaces the current resident within 120 ms`() {
        show(ResidentKind.Notification)

        assertTrue(arbiter.request(call()))
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
        assertEquals(VeloTimings.CALL_PREEMPT_MS, StagePresentation.exitMillis(arbiter.snapshot.phase))

        clock.advanceBy(VeloTimings.CALL_PREEMPT_MS - 1)
        arbiter.advance()
        assertEquals(ResidentKind.Notification, arbiter.visible.kind, "до 120ms прежний жилец ещё на месте")

        clock.advanceBy(1)
        arbiter.advance()
        assertEquals(ResidentKind.Call, arbiter.visible.kind)
        assertEquals(ResidentKind.Call.priority, arbiter.visible.priority)
    }

    @Test
    fun `a notification hides the media card completely`() {
        show(ResidentKind.Media)
        assertEquals(SizeClass.FullSize, arbiter.visible.sizeClass)

        assertTrue(arbiter.request(notification()))
        assertEquals(ResidentKind.Media, StagePresentation.painted(arbiter.snapshot.phase, 0.5f).resident.kind)

        finishTransitions()
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
        assertEquals(SizeClass.FullSize, arbiter.visible.sizeClass)
    }

    @Test
    fun `the previous resident returns after 600 ms in its previous size`() {
        show(ResidentKind.Media)
        show(ResidentKind.Notification)

        val dismissedAt = clock.now
        assertTrue(arbiter.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))
        assertEquals(ResidentKind.Notification, arbiter.visible.kind, "уходящий ещё виден")

        clock.now = dismissedAt + VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS
        arbiter.advance()
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind, "пока идут 600ms, сцену держат метрики")
        assertEquals(SpeedStage.A, SpeedStageRule.stage(arbiter.visible))

        clock.now = dismissedAt + VeloTimings.RETURN_DELAY_MS - 1
        arbiter.advance()
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind)

        clock.now = dismissedAt + VeloTimings.RETURN_DELAY_MS
        arbiter.advance()
        assertEquals(ResidentKind.Media, arbiter.visible.kind)
        assertEquals(SizeClass.FullSize, arbiter.visible.sizeClass, "прежний размер, а не пересобранный жилец")
        assertEquals(DismissReason.TimerExpired, arbiter.snapshot.lastDismissal)
    }

    @Test
    fun `a displaced resident that its source removed never comes back`() {
        // Ровно сценарий из Notes истории: медиа вытеснено уведомлением, затем
        // источник снимает и медиа — возврата быть не должно.
        show(ResidentKind.Media)
        show(ResidentKind.Notification)

        assertTrue(arbiter.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))
        clock.now += VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS
        arbiter.advance()
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind)

        assertFalse(arbiter.dismiss(ResidentKind.Media, DismissReason.RemovedBySource))

        clock.now += VeloTimings.RETURN_DELAY_MS
        arbiter.advance()
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind, "медиа не вернулось: источник его снял")
    }

    @Test
    fun `a lower resident never displaces a higher one`() {
        show(ResidentKind.Notification)

        assertFalse(arbiter.request(media()))
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)

        assertFalse(arbiter.request(metricsRequest()))
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
        assertTrue(arbiter.snapshot.phase is StagePhase.Steady)
    }

    @Test
    fun `an unknown priority or a foreign size class is ignored and the resident stays`() {
        show(ResidentKind.Notification)

        assertFalse(
            arbiter.request(
                ResidentRequest(
                    kind = ResidentKind.Media,
                    priority = 850,
                    source = ResidentSource.MediaPipeline,
                ),
            ),
        )
        assertFalse(
            arbiter.request(
                ResidentRequest(
                    kind = ResidentKind.Media,
                    sizeClass = SizeClass.Inline,
                    source = ResidentSource.MediaPipeline,
                ),
            ),
        )
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
    }

    @Test
    fun `a second request during a transition replaces the pending winner, not the phase`() {
        assertTrue(arbiter.request(notification()))
        val first = arbiter.snapshot.phase
        assertTrue(first is StagePhase.Exiting)
        assertEquals(first.endsAt, arbiter.nextDeadlineMillis())

        // Звонок приходит посреди выхода: победитель заменяется внутри того же
        // перехода, второго параллельного перехода не появляется, а срок
        // переезжает на 120ms звонка — единственный дедлайн, не второй.
        assertTrue(arbiter.request(call()))
        val second = arbiter.snapshot.phase
        assertTrue(second is StagePhase.Exiting)
        assertEquals(ResidentKind.Call, second.winner.kind)
        assertEquals(ResidentKind.Metrics, second.loser.kind, "проигравший тот же")
        assertEquals(second.endsAt, arbiter.nextDeadlineMillis(), "дедлайн один")

        clock.advanceBy(VeloTimings.CALL_PREEMPT_MS)
        arbiter.advance()
        assertEquals(ResidentKind.Call, arbiter.visible.kind, "переход всё ещё один и он закончился")
    }

    @Test
    fun `dismissing a resident that does not hold the stage changes nothing`() {
        show(ResidentKind.Notification)

        assertFalse(arbiter.dismiss(ResidentKind.Media, DismissReason.TimerExpired))
        assertFalse(arbiter.dismiss(ResidentKind.Metrics, DismissReason.RemovedBySource))
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
        assertTrue(arbiter.snapshot.phase is StagePhase.Steady)
    }

    @Test
    fun `the stage is never empty across a long sequence of requests`() {
        val sequence = listOf(
            call(),
            notification(),
            media(),
            call(),
            metricsRequest(),
            notification(),
        )
        sequence.forEach { request ->
            arbiter.request(request)
            repeat(6) {
                clock.advanceBy(60)
                arbiter.advance()
                val phase = arbiter.snapshot.phase
                val painted = StagePresentation.painted(phase, 0.5f)
                // В середине любой фазы рисуется её жилец и рисуется видимым.
                val expected = when (phase) {
                    is StagePhase.Exiting -> phase.loser
                    is StagePhase.Entering -> phase.winner
                    is StagePhase.Steady -> phase.resident
                }
                assertEquals(expected.kind, painted.resident.kind)
                assertTrue(painted.alpha > 0f, "в середине фазы сцена всегда видна")
            }
        }
    }

    @Test
    fun `a kind the stage was never told about is ignored and the resident stays`() {
        show(ResidentKind.Notification)

        assertFalse(
            arbiter.request(
                ResidentRequest(
                    kind = ResidentKind("test_card", priority = 800, sizeClass = SizeClass.FullSize),
                    source = ResidentSource.NotificationPipeline,
                ),
            ),
        )
        assertEquals(ResidentKind.Notification, arbiter.visible.kind)
        assertTrue(arbiter.snapshot.phase is StagePhase.Steady, "переход не начался")
    }

    @Test
    fun `a declared third kind is drawn by its size class with no change to the stage`() {
        // Третий вид объявляет тест, а не сцена: арбитру его передают набором, и
        // ни одна строка арбитража от этого не меняется (E02-REQ-54).
        val card = ResidentKind("test_card", priority = 800, sizeClass = SizeClass.FullSize)
        val cardStage = CenterStageArbiter(clock, ResidentKind.CANONICAL + card)
        assertTrue(cardStage.request(ResidentRequest(card, source = ResidentSource.NotificationPipeline)))
        clock.advanceBy(VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS)
        cardStage.advance()
        assertEquals(card, cardStage.visible.kind)
        assertEquals(SizeClass.FullSize, cardStage.visible.sizeClass)
        assertEquals(SpeedStage.B, SpeedStageRule.stage(cardStage.visible), "класс решает ступень, а не вид")

        val inline = ResidentKind("test_inline", priority = 700, sizeClass = SizeClass.Inline)
        val inlineClock = FakeMonotonicClock()
        val inlineStage = CenterStageArbiter(inlineClock, ResidentKind.CANONICAL + inline)
        assertTrue(inlineStage.request(ResidentRequest(inline, source = ResidentSource.NotificationPipeline)))
        inlineClock.advanceBy(VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS)
        inlineStage.advance()
        assertEquals(inline, inlineStage.visible.kind)
        assertEquals(SpeedStage.A, SpeedStageRule.stage(inlineStage.visible), "компактный вид ступень не меняет")
    }

    @Test
    fun `a declared kind may not invent a priority outside the canonical ladder`() {
        val odd = ResidentKind("test_odd", priority = 750, sizeClass = SizeClass.FullSize)
        val stage = CenterStageArbiter(clock, ResidentKind.CANONICAL + odd)

        assertFalse(
            stage.request(ResidentRequest(odd, source = ResidentSource.NotificationPipeline)),
            "уровни сцены — 900/800/700/100, пятый не изобретается",
        )
        assertEquals(ResidentKind.Metrics, stage.visible.kind)
    }

    @Test
    fun `dismissing a displaced resident never brings it back`() {
        show(ResidentKind.Media)
        show(ResidentKind.Notification)

        // Плеер вытеснен и снят источником, пока карточка держит сцену.
        assertFalse(arbiter.dismiss(ResidentKind.Media, DismissReason.RemovedBySource))
        assertTrue(arbiter.dismiss(ResidentKind.Notification, DismissReason.TimerExpired))

        clock.advanceBy(VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS + VeloTimings.RETURN_DELAY_MS)
        arbiter.advance()
        assertEquals(ResidentKind.Metrics, arbiter.visible.kind, "вытесненного плеера больше нет")
    }

    /** Довести сцену до устойчивого состояния на текущем жильце. */
    private fun show(kind: ResidentKind) {
        arbiter.request(requestFor(kind))
        finishTransitions()
        assertEquals(kind, arbiter.visible.kind)
    }

    private fun finishTransitions() {
        clock.advanceBy(VeloTimings.CARD_EXIT_MS + VeloTimings.STAGE_ENTER_MS)
        arbiter.advance()
        assertTrue(arbiter.snapshot.phase is StagePhase.Steady)
    }

    private fun requestFor(kind: ResidentKind): ResidentRequest = when (kind) {
        ResidentKind.Call -> call()
        ResidentKind.Notification -> notification()
        ResidentKind.MissedCall -> ResidentRequest(ResidentKind.MissedCall, source = ResidentSource.NotificationPipeline)
        ResidentKind.Media -> media()
        ResidentKind.Metrics -> metricsRequest()
        // Вид, которого тест не объявлял, — не повод молча подставить метрики.
        else -> error("тест не объявлял вид $kind")
    }

    private fun call() = ResidentRequest(ResidentKind.Call, source = ResidentSource.CallPipeline)

    private fun notification() =
        ResidentRequest(ResidentKind.Notification, source = ResidentSource.NotificationPipeline)

    private fun media() = ResidentRequest(ResidentKind.Media, source = ResidentSource.MediaPipeline)

    private fun metricsRequest() =
        ResidentRequest(ResidentKind.Metrics, source = ResidentSource.Metrics)
}
