package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.ui.theme.VeloTimings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Сборка экрана поездки: кадры + часы + арбитр → один [RideUiState] на `StateFlow`
 * (AD-14).
 *
 * Здесь нет ни Compose, ни `android.*`, поэтому тайминги проверяются на
 * подставных часах: [clock] двигает тест, а не `SystemClock`. Периодический
 * таймер ровно один и он 1 Гц (E02-REQ-143); переходы сцены доигрываются
 * одиночными задержками на их собственные 120/180/600ms — это анимация, а не
 * опрос, и других таймеров у раскладки нет.
 *
 * @param acceptedKinds виды, которые принимает сцена; по умолчанию канонические
 *   (`E02-REQ-52`, `E02-REQ-54`).
 */
class RideSession(
    private val clock: MonotonicClock,
    private val frames: RideFrameSource,
    private val wallClock: () -> String,
    acceptedKinds: Set<ResidentKind> = ResidentKind.CANONICAL,
) {

    private val arbiter = CenterStageArbiter(clock, acceptedKinds)

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<RideUiState> = _state.asStateFlow()

    private var latest: TelemetryFrame? = null
    private var lastFrameAtMillis: Long? = null
    private var scope: CoroutineScope? = null
    private var started: Boolean = false
    private var stripRequested: Boolean = false
    private var highContrast: Boolean = false

    /** Запуск: кадры, состояние связи и единственный 1 Гц тикер возраста кадра. */
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        this.scope = scope
        scope.launch {
            frames.telemetry.collect { frame -> onFrame(frame) }
        }
        scope.launch {
            frames.link.collect { publish() }
        }
        scope.launch {
            while (isActive) {
                delay(VeloTimings.RIDE_TICK_MS)
                publish()
            }
        }
    }

    /**
     * Запрос жильца — тот самый шов, через который `E04` и `E05` придут в сцену:
     * новый вид — новый запрос, а не новый контейнер поверх экрана.
     */
    fun request(request: ResidentRequest): Boolean {
        val accepted = arbiter.request(request)
        if (accepted) publish()
        return accepted
    }

    fun dismiss(kind: ResidentKind, reason: DismissReason): Boolean {
        val accepted = arbiter.dismiss(kind, reason)
        // -1 clear: даже отклонённый dismiss мог снять вытесненного жильца.
        publish()
        return accepted
    }

    /**
     * Полоска плеера — не жилец сцены и не её таймер (E02-REQ-49, 50, 51).
     *
     * Здесь живёт **намерение** владельца: сессия активна — `true`, сессия
     * закончилась — `false`. Видимость сцена выводит сама: полноразмерный жилец
     * прячет полоску (E02-REQ-51), поэтому `stripVisible` в состоянии — это
     * `stripRequested` без полноразмерного жильца на сцене. Намерение при этом не
     * затирается: `E05` видит его в состоянии и не обязана угадывать, почему
     * полоска исчезла, — как и не платит за это вторым вызовом.
     */
    fun setStripVisible(visible: Boolean) {
        stripRequested = visible
        publish()
    }

    /** Кадр применён: значения меняются только здесь (E02-REQ-83). */
    fun onFrame(frame: TelemetryFrame) {
        latest = frame
        lastFrameAtMillis = clock.nowMillis()
        publish()
    }

    /**
     * Высокий контраст: раствор карты 24dp и линии 2dp вместо 48dp и 1dp
     * (E02-REQ-60). Флаг ставит шторка настроек (s06) и отладочная проводка;
     * полоса читает его из одного [RideUiState.highContrast], а не хранит копию.
     */
    fun setHighContrast(enabled: Boolean) {
        if (highContrast == enabled) return
        highContrast = enabled
        publish()
    }

    private fun publish() {
        arbiter.advance()
        val snapshot = arbiter.snapshot
        // Видимость полоски выводится из намерения и сцены: полноразмерный
        // победитель прячет её тем же кадром (E02-REQ-51), а пока полноразмерный
        // проигравший ещё гаснет — тоже нет, чтобы полоска не легла под карточку.
        // Намерение владельца при этом не трогается.
        val paintedResident = StagePresentation.painted(snapshot.phase, progress = 1f).resident
        val stageHasCard = arbiter.holder.sizeClass == SizeClass.FullSize ||
            paintedResident.sizeClass == SizeClass.FullSize
        val stripVisible = stripRequested && !stageHasCard
        val visible = snapshot.visible
        val link = frames.link.value
        val ageMillis = lastFrameAtMillis?.let { clock.nowMillis() - it }
        val indicator = StatusRailRules.linkIndicator(ageMillis, link.hasLink)
        val ageSeconds = StatusRailRules.frameAgeSeconds(ageMillis)
        val frame = latest

        val rail = StatusRailState(
            link = indicator,
            frameAgeSeconds = ageSeconds,
            primaryBattery = link.primaryBattery,
            companionBattery = link.companionBattery,
            gps = link.gps,
            clock = wallClock(),
            // Stale помечается точкой и чипом «УСТАРЕЛО · N с»: цвет без слова
            // нарушил бы «не только цветом» (E02-REQ-105). Цвет значения и
            // штриховка приходят в s05 вместе с порогом 3 с на значениях.
            chip = StatusRailRules.chip(
                staleSeconds = if (indicator == LinkIndicator.Stale) ageSeconds else null,
                missedCallPending = false,
            ),
            playerButtonVisible = false,
            versionIncompatible = link.versionIncompatible,
        )

        _state.value = RideUiState(
            speed = frame?.let { SpeedValue.Digits(it.speedKmh) } ?: SpeedValue.Digits(0),
            stage = SpeedStageRule.stage(visible),
            rail = rail,
            metrics = frame?.let {
                RideMetrics(elapsedMillis = it.elapsedMillis, distanceMeters = it.distanceMeters)
            } ?: RideMetrics.ZERO,
            resident = visible,
            phase = snapshot.phase,
            // До E03 рендерера нет: полоса показывает явную заглушку, а не карту.
            // `E03` передаст сюда свой рендерер и последний кадр, и то же правило
            // отдаст `LastFrame` — экран при этом не меняется (E02-REQ-62, 67).
            map = MapBandRule.stateFor(),
            stripRequested = stripRequested,
            stripVisible = stripVisible,
            highContrast = highContrast,
        )

        scheduleTransition()
    }

    /**
     * Доигрывает текущий переход по его собственному сроку. Одна задержка на
     * переход, не цикл: двух одновременных переходов не бывает по построению
     * арбитра (E02-REQ-31).
     */
    private fun scheduleTransition() {
        // Прошлый будильник не отменяется: он всё равно пересчитает состояние по
        // часам, а `advance` не двигает фазу раньше её срока.
        val deadline = arbiter.nextDeadlineMillis() ?: return
        val currentScope = scope ?: return
        val waitMillis = (deadline - clock.nowMillis()).coerceAtLeast(0L)
        currentScope.launch {
            delay(waitMillis)
            publish()
        }
    }

    private fun initialState(): RideUiState = RideUiState(
        speed = SpeedValue.Digits(0),
        stage = SpeedStage.A,
        rail = StatusRailState(
            link = LinkIndicator.NoLink,
            frameAgeSeconds = null,
            clock = wallClock(),
        ),
        metrics = RideMetrics.ZERO,
        resident = Resident.Metrics,
        phase = StagePhase.Steady(Resident.Metrics),
        map = MapBandRule.stateFor(),
    )

    /** Для тестов: идёт ли сейчас переход. Их не бывает больше одного. */
    internal fun transitioning(): Boolean = arbiter.snapshot.phase !is StagePhase.Steady
}
