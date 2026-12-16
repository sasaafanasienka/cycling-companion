package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.ui.theme.VeloTimings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
 * таймер ровно один и он 1 Гц (E02-REQ-143); смена stale — одиночная задержка
 * на 3 с от последнего применённого кадра, отменяемая следующим кадром или
 * концом поездки. Переходы сцены доигрываются одиночными задержками на их
 * собственные 120/180/600ms — это анимация и срок события, а не опрос.
 *
 * @param acceptedKinds виды, которые принимает сцена; по умолчанию канонические
 *   (`E02-REQ-52`, `E02-REQ-54`).
 */
class RideSession(
    private val clock: MonotonicClock,
    private val frames: RideFrameSource,
    private val wallClock: () -> String,
    acceptedKinds: Set<ResidentKind> = ResidentKind.CANONICAL,
    initialSettings: RideSettings = RideSettings(),
    private val onSettingsChanged: (RideSettings) -> Unit = {},
) {

    private val arbiter = CenterStageArbiter(clock, acceptedKinds)
    private var settings: RideSettings = initialSettings
    private var settingsVisible: Boolean = false

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<RideUiState> = _state.asStateFlow()

    private var latest: TelemetryFrame? = null
    private var lastFrameAtMillis: Long? = null
    private var staleJob: Job? = null
    private var ended: Boolean = false
    private var scope: CoroutineScope? = null
    private var started: Boolean = false
    private var stripRequested: Boolean = false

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
            frames.rideEnded.collect { onRideEnded() }
        }
        scope.launch {
            frames.filterVerdict.collect { publish() }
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
        ended = false
        lastFrameAtMillis = clock.nowMillis()
        scheduleStaleDeadline()
        publish()
    }

    /**
     * Точный срок stale — 3 с от применённого кадра (E02-AS-1). 1 Гц тикер
     * публикует возраст, но кадр может прийти между его тиками; одиночная
     * задержка на остаток до `lastFrameAt + 3 с` снимает расхождение фазы и
     * отменяется следующим кадром или концом поездки (E02-REQ-101, INV-8).
     */
    private fun scheduleStaleDeadline() {
        staleJob?.cancel()
        val frameAt = lastFrameAtMillis ?: return
        val currentScope = scope ?: return
        val remaining = (frameAt + VeloTimings.STALE_AFTER_MS - clock.nowMillis()).coerceAtLeast(0L)
        staleJob = currentScope.launch {
            delay(remaining)
            publish()
        }
    }

    /**
     * Конец поездки: источник получил `ride_control(end)` (E02-REQ-109..111).
     *
     * Значения очищаются до нулей, сцена сразу возвращается к метрикам
     * (ступень A), а отметка последнего кадра снимается — поэтому после конца
     * stale не появляется даже у поездки, закончившейся внутри 3-секундного
     * окна. Новый кадр после `ride_control(start)` снова делает состояние живым.
     */
    private fun onRideEnded() {
        ended = true
        latest = null
        lastFrameAtMillis = null
        staleJob?.cancel()
        staleJob = null
        arbiter.reset()
        publish()
    }

    /**
     * Высокий контраст: раствор карты 24dp, линии 2dp и α карточки 0.98
     * (E02-REQ-60, 119, 127..129). Настройка райдера из s06; отладочная
     * проводка зовёт этот же метод.
     */
    fun setHighContrast(enabled: Boolean) {
        updateSettings(settings.copy(highContrast = enabled))
    }

    /** Тональность карты: тёмная по умолчанию, светлая — выбор райдера (E02-REQ-114..116). */
    fun setMapTone(tone: MapTone) {
        updateSettings(settings.copy(mapTone = tone))
    }

    /** Яркость окна 20–100 %; значение вне диапазона приводится к границе (E02-REQ-120). */
    fun setBrightnessPercent(percent: Int) {
        updateSettings(settings.copy(brightnessPercent = RideSettings.sanitizeBrightness(percent)))
    }

    /**
     * Единственная шторка открывается только из часов (E02-REQ-112). Пока в
     * сцене звонок — он держатель или видимый жилец, — шторка не открывается
     * (E02-REQ-45); уже открытая остаётся как есть, закрытие — свайп или скрим
     * (E02-REQ-113). Возвращает `true`, если шторка открыта после вызова.
     */
    fun openSettings(): Boolean {
        if (settingsVisible) return true
        if (callShown()) return false
        settingsVisible = true
        publish()
        return true
    }

    /** Закрытие шторки свайпом вниз или тапом по скриму (E02-REQ-113). */
    fun closeSettings() {
        if (!settingsVisible) return
        settingsVisible = false
        publish()
    }

    private fun callShown(): Boolean =
        arbiter.holder.kind == ResidentKind.Call || arbiter.visible.kind == ResidentKind.Call

    /**
     * Одно место изменения настроек: значение меняется, сразу сохраняется
     * (колбэк ведёт в хранилище) и публикуется. Арбитр, полосы и карточка не
     * трогаются — смена тональности не пересоздаёт карточку и не двигает полосы
     * (E02-REQ-118).
     */
    private fun updateSettings(next: RideSettings) {
        if (next == settings) return
        settings = next
        onSettingsChanged(next)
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
        val stale = StatusRailRules.valuesStale(ageMillis)
        val rawFrameAgeSeconds = ageMillis?.let { (it.coerceAtLeast(0L)) / 1_000L }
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
            // Chip is driven by value staleness, independent of the dot: a dropped
            // link still marks stale values with the word after 3 s (E02-REQ-104,
            // 105); the dot keeps its link precedence (red for no link).
            chip = StatusRailRules.chip(
                staleSeconds = if (stale) ageSeconds else null,
                missedCallPending = false,
            ),
            playerButtonVisible = false,
            versionIncompatible = link.versionIncompatible,
        )

        _state.value = RideUiState(
            speed = when {
                frame != null -> SpeedValue.Digits(frame.speedKmh)
                ended -> SpeedValue.Digits(0)
                else -> SpeedValue.NoData
            },
            stage = SpeedStageRule.stage(visible),
            rail = rail,
            metrics = when {
                frame != null -> RideMetrics(elapsedMillis = frame.elapsedMillis, distanceMeters = frame.distanceMeters)
                ended -> RideMetrics(elapsedMillis = 0L, distanceMeters = 0.0)
                else -> RideMetrics()
            },
            stale = stale,
            resident = visible,
            phase = snapshot.phase,
            // До E03 рендерера нет: полоса показывает явную заглушку, а не карту.
            // `E03` передаст сюда свой рендерер и последний кадр, и то же правило
            // отдаст `LastFrame` — экран при этом не меняется (E02-REQ-62, 67).
            map = MapBandRule.stateFor(),
            stripRequested = stripRequested,
            stripVisible = stripVisible,
            highContrast = settings.highContrast,
            mapTone = settings.mapTone,
            brightnessPercent = settings.brightnessPercent,
            settingsVisible = settingsVisible,
            filterVerdict = frames.filterVerdict.value,
            frameAgeSeconds = rawFrameAgeSeconds,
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
        speed = SpeedValue.NoData,
        stage = SpeedStage.A,
        rail = StatusRailState(
            link = LinkIndicator.NoLink,
            frameAgeSeconds = null,
            clock = wallClock(),
        ),
        metrics = RideMetrics(),
        resident = Resident.Metrics,
        phase = StagePhase.Steady(Resident.Metrics),
        map = MapBandRule.stateFor(),
        highContrast = settings.highContrast,
        mapTone = settings.mapTone,
        brightnessPercent = settings.brightnessPercent,
        settingsVisible = false,
        filterVerdict = frames.filterVerdict.value,
    )

    /** Для тестов: идёт ли сейчас переход. Их не бывает больше одного. */
    internal fun transitioning(): Boolean = arbiter.snapshot.phase !is StagePhase.Steady
}
