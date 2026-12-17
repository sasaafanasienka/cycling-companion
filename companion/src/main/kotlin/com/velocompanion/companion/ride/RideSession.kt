package com.velocompanion.companion.ride

import com.velocompanion.companion.notifications.CachedNotificationIcon
import com.velocompanion.companion.notifications.NotificationCard
import com.velocompanion.companion.notifications.NotificationCardUi
import com.velocompanion.companion.notifications.NotificationIconCache
import com.velocompanion.companion.notifications.NotificationIconResolver
import com.velocompanion.companion.notifications.NotificationQueue
import com.velocompanion.companion.notifications.NotificationSignal
import com.velocompanion.companion.notifications.NotificationSignalKind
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
    private val accessSource: RideAccessSource = RideAccessSource { RideAccessSnapshot() },
    private val awaitingDataDelayMs: Long = VeloTimings.AWAITING_DATA_MS,
    private val events: RideEventSink = frames.eventSink,
) {

    private val arbiter = CenterStageArbiter(clock, acceptedKinds)
    private var settings: RideSettings = initialSettings
    private var settingsVisible: Boolean = false
    private var access: RideAccessSnapshot = RideAccessSnapshot()

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<RideUiState> = _state.asStateFlow()

    private var latest: TelemetryFrame? = null
    private var lastFrameAtMillis: Long? = null
    private var staleJob: Job? = null
    private var ended: Boolean = false
    private var scope: CoroutineScope? = null
    private var started: Boolean = false
    private var stripRequested: Boolean = false

    /** Notification queue, icon cache and card timer of E04 s02 (E04-REQ-64..93). */
    private val notificationQueue = NotificationQueue()
    private val notificationIcons = NotificationIconCache()
    private var displayedNotification: NotificationCard? = null
    private var notificationTimerJob: Job? = null
    private var notificationTimerCard: NotificationCard? = null

    /**
     * A call/missed-call card owns the stage: the notification queue waits for
     * the arbiter's exit and return deadline before requesting anything, so s02
     * never cuts the s03 card or the 600ms return of the interrupted card.
     */
    private var notificationPausedByHigherCard: Boolean = false

    /** Screen/host visibility: while off no ride state is published or drawn. */
    private var screenOn: Boolean = true
    private var frameSerial: Long = 0L
    private var latestFrameSerial: Long = 0L
    private var lastDrawnFrameSerial: Long = 0L
    private val pendingDraws: ArrayDeque<PendingDraw> = ArrayDeque()
    private var lastPublishedStage: SpeedStage = SpeedStage.A
    private var lastOverlap: Triple<Int, Int, Int>? = null

    private data class PendingDraw(
        val serial: Long,
        val frame: TelemetryFrame,
        val appliedAtMillis: Long,
    )

    private var awaitingData: Boolean = false
    private var awaitingJob: Job? = null
    private var linkDownSinceMillis: Long? = null
    private var fallbackOfferJob: Job? = null
    private var fallbackActive: Boolean = false

    /** Запуск: кадры, состояние связи, доступ и единственный 1 Гц тикер возраста. */
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        this.scope = scope
        scope.launch {
            frames.telemetry.collect { frame -> onFrame(frame) }
        }
        scope.launch {
            frames.link.collect { link -> onLinkChanged(link.hasLink) }
        }
        scope.launch {
            frames.rideEnded.collect { onRideEnded() }
        }
        scope.launch {
            frames.filterVerdict.collect { publish() }
        }
        scope.launch {
            frames.notifications.collect { signal -> onNotificationSignal(signal) }
        }
        scope.launch {
            while (isActive) {
                delay(VeloTimings.RIDE_TICK_MS)
                publish()
            }
        }
        scheduleAwaitingDeadline()
        onLinkChanged(frames.link.value.hasLink)
        refreshAccess()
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
        // Dismissing a notification through the E02 seam also consumes the
        // visible queue entry; otherwise the queue would request it again.
        if (kind == ResidentKind.Notification && notificationQueue.visible != null) {
            notificationQueue.dismissVisible()
            clearNotificationTimer()
        }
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
        frameSerial += 1L
        latestFrameSerial = frameSerial
        ended = false
        awaitingData = false
        awaitingJob?.cancel()
        awaitingJob = null
        val now = clock.nowMillis()
        lastFrameAtMillis = now
        scheduleStaleDeadline()
        if (screenOn) {
            pendingDraws.addLast(PendingDraw(serial = frameSerial, frame = frame, appliedAtMillis = now))
            publish()
        }
    }

    /**
     * E04 s02: icon frames feed the cache; notification frames feed the queue.
     * Both arrive as domain signals, so the stage stays free of `:protocol`.
     */
    private fun onNotificationSignal(signal: NotificationSignal) {
        when (signal) {
            is NotificationSignal.Icon -> {
                notificationIcons.put(
                    CachedNotificationIcon(
                        iconId = signal.iconId,
                        packageDigest = signal.packageDigest,
                        format = signal.format,
                        bitmap = signal.bitmap,
                    ),
                )
                publish()
            }

            is NotificationSignal.Event -> onNotificationEvent(signal)
        }
    }

    private fun onNotificationEvent(signal: NotificationSignal.Event) {
        val resident = signal.resident
        if (resident == null || signal.kind == NotificationSignalKind.Removed) {
            val wasVisible = notificationQueue.visible?.notifId == signal.notifId
            notificationQueue.remove(signal.notifId)
            if (wasVisible) {
                // The stage owns the 180ms exit; the queue advances after it.
                // The arbiter also drops a displaced copy when a call is on top.
                arbiter.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource)
            }
            publish()
            return
        }
        if (resident.kind != ResidentKind.Notification) {
            // call / missed_call are values here; their card, chip and timings are s03.
            return
        }
        val card = NotificationCard(
            notifId = signal.notifId,
            iconId = signal.iconId,
            sender = signal.sender,
            text = signal.text,
        )
        if (signal.kind == NotificationSignalKind.Updated) {
            notificationQueue.onUpdated(card)
        } else {
            notificationQueue.onPosted(card)
        }
        if (notificationQueue.visible?.notifId == card.notifId) {
            displayedNotification = card
            if (signal.kind == NotificationSignalKind.Updated) {
                // Every update of the visible card restarts its 3 s timer, even
                // when the new content equals the old content (E04-REQ-86).
                // The timer still starts only at Steady(Notification): publish()
                // sees no active timer until the card is at full opacity.
                clearNotificationTimer()
            }
        }
        publish()
    }

    /**
     * Keep the stage and the queue in step. The next card is requested only
     * after the previous notification is no longer painted, so the E02
     * exit/enter sequence is never replaced by a second resident.
     */
    private fun syncNotificationStage() {
        // Call and missed-call cards belong to s03; the notification queue must
        // not cut their exit/return sequence while they own the stage.
        if (arbiter.holder.kind == ResidentKind.Call ||
            arbiter.visible.kind == ResidentKind.Call ||
            arbiter.holder.kind == ResidentKind.MissedCall ||
            arbiter.visible.kind == ResidentKind.MissedCall
        ) {
            notificationPausedByHigherCard = true
            return
        }
        if (notificationPausedByHigherCard) {
            // Wait through the stage transition and the arbiter's 600ms return
            // deadline; only then may the queue request the next card again.
            if (arbiter.nextDeadlineMillis() != null) return
            if (arbiter.snapshot.phase !is StagePhase.Steady) return
            notificationPausedByHigherCard = false
        }
        val showsNotification = arbiter.holder.kind == ResidentKind.Notification ||
            arbiter.visible.kind == ResidentKind.Notification
        val wanted = notificationQueue.visible
        if (wanted != null) {
            if (!showsNotification) {
                if (arbiter.request(notificationRequest())) {
                    displayedNotification = wanted
                }
            } else if (displayedNotification?.notifId == wanted.notifId) {
                displayedNotification = wanted
            }
            return
        }
        if (showsNotification) return
        displayedNotification = null
        val next = notificationQueue.takeNext() ?: return
        if (arbiter.request(notificationRequest())) {
            displayedNotification = next
        }
    }

    private fun notificationRequest(): ResidentRequest = ResidentRequest(
        kind = ResidentKind.Notification,
        source = ResidentSource.NotificationPipeline,
    )

    /**
     * The 3 s timer starts only when the card is at full opacity: the E02
     * transition owns the entry, and its Steady phase is that moment. An update
     * changes the displayed card, which restarts the timer (E04-REQ-80, 81, 86).
     */
    private fun updateNotificationTimer(phase: StagePhase) {
        val steady = phase as? StagePhase.Steady
        val card = displayedNotification
        val active = steady != null &&
            steady.resident.kind == ResidentKind.Notification &&
            card != null &&
            notificationQueue.visible?.notifId == card.notifId
        if (!active) {
            clearNotificationTimer()
            return
        }
        if (notificationTimerCard == card) return
        clearNotificationTimer()
        notificationTimerCard = card
        val currentScope = scope ?: return
        notificationTimerJob = currentScope.launch {
            delay(NOTIFICATION_DURATION_MS)
            onNotificationTimer(card.notifId)
        }
    }

    private fun clearNotificationTimer() {
        notificationTimerJob?.cancel()
        notificationTimerJob = null
        notificationTimerCard = null
    }

    private fun onNotificationTimer(notifId: Int) {
        notificationTimerJob = null
        notificationTimerCard = null
        if (notificationQueue.visible?.notifId != notifId) return
        if (displayedNotification?.notifId != notifId) return
        val phase = arbiter.snapshot.phase
        if (phase !is StagePhase.Steady || phase.resident.kind != ResidentKind.Notification) return
        notificationQueue.dismissVisible()
        arbiter.dismiss(ResidentKind.Notification, DismissReason.TimerExpired)
        publish()
    }

    /**
     * Local swipe (E04-REQ-90..93). Only a steady notification card can be
     * swiped; the primary is never told and no cancel command exists. E02 has
     * no swipe reason, so the stage's source-removed transition is used.
     */
    fun swipeDismissNotification(): Boolean {
        val phase = arbiter.snapshot.phase as? StagePhase.Steady ?: return false
        if (phase.resident.kind != ResidentKind.Notification) return false
        val card = notificationQueue.visible ?: return false
        if (displayedNotification?.notifId != card.notifId) return false
        notificationQueue.dismissVisible()
        clearNotificationTimer()
        arbiter.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource)
        publish()
        return true
    }

    private fun notificationUi(snapshot: StageSnapshot): NotificationCardUi? {
        if (snapshot.visible.kind != ResidentKind.Notification) return null
        val card = displayedNotification ?: return null
        return NotificationCardUi(
            notifId = card.notifId,
            iconId = card.iconId,
            sender = card.sender,
            text = card.text,
            waiting = notificationQueue.waitingCount,
            icon = NotificationIconResolver.resolve(notificationIcons.lookup(card.iconId), card.sender),
        )
    }

    /**
     * The running screen finished drawing the applied state (E02-REQ-145..149).
     * Every frame applied since the previous draw gets exactly one `draw` fact;
     * the first such fact of a session also becomes `first_draw` in the journal.
     */
    fun onDrawn() {
        if (!screenOn || pendingDraws.isEmpty()) return
        val now = clock.nowMillis()
        while (pendingDraws.isNotEmpty()) {
            val pending = pendingDraws.removeFirst()
            if (pending.serial > lastDrawnFrameSerial) lastDrawnFrameSerial = pending.serial
            events.onDraw(pending.frame, pending.appliedAtMillis, now)
        }
    }

    /**
     * Host visibility/screen state (E02-REQ-144). While off, `publish()` is a
     * no-op, so no state is emitted and the map band cannot be redrawn; pending
     * draws are dropped and the latest received frame is queued once on resume.
     */
    fun setScreenOn(on: Boolean) {
        if (on == screenOn) return
        screenOn = on
        if (!on) {
            pendingDraws.clear()
            return
        }
        publish()
        val frame = latest
        if (frame != null && latestFrameSerial > lastDrawnFrameSerial) {
            pendingDraws.addLast(
                PendingDraw(
                    serial = latestFrameSerial,
                    frame = frame,
                    appliedAtMillis = clock.nowMillis(),
                ),
            )
        }
    }

    /**
     * Resting card placement reported by the layout (E02-REQ-151, INV-19).
     * Only a changed geometry is journaled; no journal line is written without
     * an adopted ride session.
     */
    fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) {
        if (!screenOn || bandHeightDp <= 0) return
        val measurement = Triple(cardBottomDp, navTopDp, bandHeightDp)
        if (measurement == lastOverlap) return
        lastOverlap = measurement
        events.onOverlap(cardBottomDp, navTopDp, bandHeightDp)
    }

    /**
     * До первого кадра значения — нули (E02-REQ-135). Если за 1 с кадра так и
     * не пришло, одноразовая задержка включает `awaitingData`, и публикация
     * рисует «—» вместо нулей (E02-REQ-136). Первый кадр или конец поездки
     * снимают эту задержку.
     */
    private fun scheduleAwaitingDeadline() {
        awaitingJob?.cancel()
        val currentScope = scope ?: return
        awaitingJob = currentScope.launch {
            delay(awaitingDataDelayMs)
            if (latest == null && !ended) {
                awaitingData = true
                publish()
            }
        }
    }

    /**
     * Связь пропала или вернулась. Связь только запускает/снимает предложение
     * резерва (E02-REQ-137, 138): режим она не включает и не выключает
     * (E02-INV-4, ADR-007).
     */
    private fun onLinkChanged(hasLink: Boolean) {
        if (!hasLink) {
            if (linkDownSinceMillis == null) {
                linkDownSinceMillis = clock.nowMillis()
                scheduleFallbackOfferDeadline()
            }
        } else {
            linkDownSinceMillis = null
            fallbackOfferJob?.cancel()
            fallbackOfferJob = null
        }
        publish()
    }

    /**
     * Кнопка резерва предлагается, когда связи нет дольше 5 с (E02-REQ-138).
     * Точный срок — одноразовая задержка; она ничего не включает, только
     * публикует предложение.
     */
    private fun scheduleFallbackOfferDeadline() {
        fallbackOfferJob?.cancel()
        val currentScope = scope ?: return
        fallbackOfferJob = currentScope.launch {
            delay(VeloTimings.FALLBACK_OFFER_AFTER_MS + 1L)
            publish()
        }
    }

    private fun fallbackOffered(): Boolean {
        if (frames.link.value.hasLink) return false
        val since = linkDownSinceMillis ?: return false
        return clock.nowMillis() - since > VeloTimings.FALLBACK_OFFER_AFTER_MS
    }

    /**
     * Перечитать доступ у платформенного фасада. Вызывается при старте экрана
     * и при возврате из системных настроек; запросов разрешений не делает.
     */
    fun refreshAccess() {
        access = accessSource.read()
        publish()
    }

    /**
     * Единственная точка переключения `minimal-fallback` — нажатие райдера на
     * кнопку в статус-строке (E02-INV-4, E02-REQ-139). Включение возможно
     * только когда кнопка предложена дольше 5 с и локация выдана; выключение
     * возможно всегда, пока режим включён, в том числе после возврата связи.
     */
    fun toggleFallback(): Boolean {
        if (fallbackActive) {
            fallbackActive = false
            publish()
            return true
        }
        if (!fallbackOffered() || access.location !is RideAccess.Granted) return false
        fallbackActive = true
        publish()
        return true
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
        pendingDraws.clear()
        awaitingData = false
        awaitingJob?.cancel()
        awaitingJob = null
        lastFrameAtMillis = null
        staleJob?.cancel()
        staleJob = null
        notificationQueue.clear()
        displayedNotification = null
        notificationPausedByHigherCard = false
        clearNotificationTimer()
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
        val previous = settings
        settings = next
        if (previous.mapTone != next.mapTone) {
            events.onSettings("mapTone", if (next.mapTone == MapTone.Light) "light" else "dark")
        }
        if (previous.highContrast != next.highContrast) {
            events.onSettings("highContrast", if (next.highContrast) "on" else "off")
        }
        if (previous.brightnessPercent != next.brightnessPercent) {
            events.onSettings("brightness", next.brightnessPercent.toString())
        }
        onSettingsChanged(next)
        publish()
    }

    private fun publish() {
        if (!screenOn) return
        arbiter.advance()
        syncNotificationStage()
        arbiter.advance()
        val snapshot = arbiter.snapshot
        updateNotificationTimer(snapshot.phase)
        val notification = notificationUi(snapshot)
        // Видимость полоски выводится из намерения и сцены: полноразмерный
        // победитель прячет её тем же кадром (E02-REQ-51), а пока полноразмерный
        // проигравший ещё гаснет — тоже нет, чтобы полоска не легла под карточку.
        // Намерение владельца при этом не трогается.
        val paintedResident = StagePresentation.painted(snapshot.phase, progress = 1f).resident
        val stageHasCard = arbiter.holder.sizeClass == SizeClass.FullSize ||
            paintedResident.sizeClass == SizeClass.FullSize
        val stripVisible = stripRequested && !stageHasCard
        val visible = snapshot.visible
        val stage = SpeedStageRule.stage(visible)
        if (stage != lastPublishedStage) {
            events.onStage(lastPublishedStage, stage, visible.kind)
            lastPublishedStage = stage
            lastOverlap = null
        }
        val link = frames.link.value
        val frame = latest
        val ageMillis = lastFrameAtMillis?.let { clock.nowMillis() - it }
        val awaiting = awaitingData && frame == null && !ended
        val stale = !ended && frame != null &&
            (StatusRailRules.valuesStale(ageMillis) || fallbackActive)
        val rawFrameAgeSeconds = ageMillis?.let { (it.coerceAtLeast(0L)) / 1_000L }
        val indicator = when {
            !link.hasLink -> LinkIndicator.NoLink
            stale -> LinkIndicator.Stale
            else -> LinkIndicator.Live
        }
        val ageSeconds = StatusRailRules.frameAgeSeconds(ageMillis)
        val linkDownSeconds = linkDownSinceMillis?.let {
            ((clock.nowMillis() - it).coerceAtLeast(0L)) / 1_000L
        }
        val staleSeconds = if (stale) ageSeconds ?: rawFrameAgeSeconds ?: 0L else null
        val degradation = DegradationRules.notice(access)
        val fallback = FallbackState(
            offered = fallbackOffered(),
            active = fallbackActive,
            location = access.location,
        )

        val rail = StatusRailState(
            link = indicator,
            frameAgeSeconds = ageSeconds,
            linkDownSeconds = linkDownSeconds,
            primaryBattery = link.primaryBattery,
            companionBattery = link.companionBattery,
            gps = link.gps,
            clock = wallClock(),
            // Chip is driven by value staleness, independent of the dot: a dropped
            // link still marks stale values with the word after 3 s (E02-REQ-104,
            // 105); the dot keeps its link precedence (red for no link). When the
            // fallback mode forces stale, the word still accompanies colour+hatch.
            chip = StatusRailRules.chip(
                staleSeconds = staleSeconds,
                missedCallPending = false,
            ),
            playerButtonVisible = false,
            versionIncompatible = link.versionIncompatible,
            fallback = fallback,
            degradation = degradation,
        )

        _state.value = RideUiState(
            speed = when {
                frame != null -> SpeedValue.Digits(frame.speedKmh)
                ended -> SpeedValue.Digits(0)
                awaiting -> SpeedValue.NoData
                else -> SpeedValue.Digits(0)
            },
            stage = stage,
            rail = rail,
            metrics = when {
                frame != null -> RideMetrics(elapsedMillis = frame.elapsedMillis, distanceMeters = frame.distanceMeters)
                ended -> RideMetrics(elapsedMillis = 0L, distanceMeters = 0.0)
                awaiting -> RideMetrics()
                else -> RideMetrics(elapsedMillis = 0L, distanceMeters = 0.0)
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
            notification = notification,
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
        speed = SpeedValue.Digits(0),
        stage = SpeedStage.A,
        rail = StatusRailState(
            link = LinkIndicator.NoLink,
            frameAgeSeconds = null,
            linkDownSeconds = 0L,
            clock = wallClock(),
        ),
        metrics = RideMetrics(elapsedMillis = 0L, distanceMeters = 0.0),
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

    private companion object {

        /** E04-REQ-80..81: the notification card lives 3 s from full opacity. */
        const val NOTIFICATION_DURATION_MS: Long = 3_000L
    }
}
