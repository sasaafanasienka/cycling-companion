package com.velocompanion.companion.ride

import com.velocompanion.companion.journal.NotificationJournalTokens
import com.velocompanion.companion.media.MediaCardUi
import com.velocompanion.companion.media.MediaMetadata
import com.velocompanion.companion.media.MediaPlayback
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.media.MediaSignal
import com.velocompanion.companion.media.MediaStripUi
import com.velocompanion.companion.notifications.CachedNotificationIcon
import com.velocompanion.companion.notifications.CallCardUi
import com.velocompanion.companion.notifications.MissedCallCardUi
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
    /**
     * Sends one `media_command` with its `commandId`. `false` means the
     * outbound queue refused it and the tap is not queued again (E05-REQ-25,
     * 26, 35). The graph wires the frame source; tests pass a recorder.
     */
    private val sendMediaCommand: (command: Int, commandId: Int) -> Boolean = { _, _ -> false },
    /**
     * Own GNSS behind the rider's `minimal-fallback` (E03-REQ-78..95). It is
     * started only while the mode is active, the BLE link is down and location
     * is granted; its frames never enter the primary tracker, metrics or journal.
     */
    private val ownFixSource: OwnFixSource = NoOwnFixSource,
    /**
     * Guarded FGS power seam (E03-REQ-86/87): `true` while the one connection
     * service must include the `location` foreground-service type.
     */
    private val onOwnFixActiveChanged: (Boolean) -> Unit = {},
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

    /** Active session metadata of E05 s01, or `null` when no session is active. */
    private var mediaMetadata: MediaMetadata? = null

    /**
     * The companion-local form of the media surface (E05-REQ-50..72, ADR-008).
     * `.FULL` is the center-stage Media resident; `.STRIP` is the non-resident
     * band. The frame carries no form, so this is the only owner.
     */
    private enum class MediaForm { FULL, STRIP }

    private var mediaForm: MediaForm = MediaForm.FULL

    /**
     * A notification or call owns (or is just leaving) the center stage, so
     * both media forms stay hidden until the 600 ms restore deadline. The
     * strip's own 600 ms deadline lives in [mediaRestoreJob].
     */
    private var mediaHiddenByHigher: Boolean = false

    /** The 8 s full-card dwell timer, started only at full opacity (E05-REQ-51). */
    private var mediaDwellJob: Job? = null

    /**
     * The strip's 600 ms return after the last higher card hid (E05-REQ-66).
     * A full card is restored by the E02 arbiter itself; this job also clears
     * [mediaHiddenByHigher] at the same deadline.
     */
    private var mediaRestoreJob: Job? = null

    /** The local 3 s «Нет активного плеера» card state (E05-REQ-21..23). */
    private var noPlayerVisible: Boolean = false
    private var noPlayerJob: Job? = null

    /** One pending transport command of E05 s01 (E05-REQ-25, 29..35). */
    private var pendingMediaCommandId: Int? = null
    private var mediaCommandJob: Job? = null
    private var nextMediaCommandId: Int = 1

    /** The card content kept while the Media resident is still painted (including its exit). */
    private var displayedMedia: MediaCardUi? = null

    /** Notification queue, icon cache and card timer of E04 s02 (E04-REQ-64..93). */
    private val notificationQueue = NotificationQueue()
    private val notificationIcons = NotificationIconCache()
    private var displayedNotification: NotificationCard? = null
    private var notificationTimerJob: Job? = null
    private var notificationTimerCard: NotificationCard? = null

    /**
     * The card that last reached full opacity and has not hidden yet
     * (E04-REQ-122, 123). One record serves the notification, call and
     * missed-call card because the center stage holds at most one at a time.
     */
    private data class ShownCard(
        val kind: ResidentKind,
        val notifId: Int,
        val shownAtMillis: Long,
    )

    private var shownCard: ShownCard? = null

    /**
     * A call/missed-call card owns the stage: the notification queue waits for
     * the arbiter's exit and return deadline before requesting anything, so the
     * notification queue never cuts a call card, a missed card or the 600ms
     * return of the interrupted card.
     */
    private var notificationPausedByHigherCard: Boolean = false

    /** Ringing call facts: active while the call card is held (E04-REQ-104..108). */
    private var activeCall: CallCardUi? = null

    /** What the stage paints while a call is visible, including its exit. */
    private var displayedCall: CallCardUi? = null

    /** Only the latest missed call is kept; there is no counter (E04-REQ-115). */
    private var lastMissed: MissedCallCardUi? = null

    /** What the stage paints while a missed card is visible, including its exit. */
    private var displayedMissed: MissedCallCardUi? = null

    /**
     * The missed call is in the chip state (E04-REQ-110, 111). A stale value
     * temporarily hides the chip through [StatusRailRules.chip]; this flag is
     * never cleared by staleness.
     */
    private var missedChipPending: Boolean = false

    /** A missed frame arrived while a call was still ringing (E04-REQ-99, 109). */
    private var missedAwaitingCallEnd: Boolean = false

    private var missedTimerJob: Job? = null
    private var missedTimerCard: MissedCallCardUi? = null

    /** Screen/host visibility: while off no ride state is published or drawn. */
    private var screenOn: Boolean = true
    private var frameSerial: Long = 0L
    private var latestFrameSerial: Long = 0L
    private var lastDrawnFrameSerial: Long = 0L
    private val pendingDraws: ArrayDeque<PendingDraw> = ArrayDeque()
    private var lastPublishedStage: SpeedStage = SpeedStage.A
    private var lastOverlap: Triple<Int, Int, Int>? = null

    /** In-memory map position of the current ride (E03-REQ-57..67); never persisted. */
    private val positionTracker = RidePositionTracker()
    private var positionSerial: Long = 0L
    private var latestPositionSerial: Long = 0L
    private var lastDrawnPositionSerial: Long = 0L
    private var latestPositionFrame: PositionFrame? = null
    private val pendingPositionDraws: ArrayDeque<PendingPositionDraw> = ArrayDeque()

    private data class PendingPositionDraw(
        val serial: Long,
        val frame: PositionFrame,
    )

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

    /** Own GNSS state: source running, latest own puck and the >300 m return marker. */
    private var ownFixRunning: Boolean = false
    private var ownFixPuck: MapPoint? = null
    private var showOwnFix: Boolean = false
    private var awaitingPrimaryReturn: Boolean = false
    private var positionUpdated: Boolean = false

    /** Запуск: кадры, состояние связи, доступ и единственный 1 Гц тикер возраста. */
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        this.scope = scope
        scope.launch {
            frames.telemetry.collect { frame -> onFrame(frame) }
        }
        scope.launch {
            frames.positions.collect { frame -> onPositionFrame(frame) }
        }
        scope.launch {
            ownFixSource.fixes.collect { frame -> onOwnFixFrame(frame) }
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
            frames.media.collect { signal -> onMediaSignal(signal) }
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
        // E04-REQ-123: a dismiss of the card that is currently at full opacity
        // is one of the fixed hide reasons.
        noteHidden(
            reason = when (reason) {
                DismissReason.TimerExpired -> NotificationJournalTokens.TIMER
                DismissReason.RemovedBySource -> NotificationJournalTokens.REMOVED
                is DismissReason.Preempted -> NotificationJournalTokens.PREEMPTED
            },
            hiddenAtMillis = clock.nowMillis(),
            kind = kind,
        )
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

    /**
     * E05 s01 media signals: `media_metadata` drives the full card and `ack`
     * clears the one pending command. The card form is local; s02 adds the
     * strip/timers, so this story only requests the existing Media resident at
     * priority 700.
     */
    private fun onMediaSignal(signal: MediaSignal) {
        when (signal) {
            is MediaSignal.Metadata -> onMediaMetadata(signal.metadata)
            is MediaSignal.Ack -> onMediaAck(signal)
        }
    }

    private fun onMediaMetadata(metadata: MediaMetadata) {
        if (metadata.playback == MediaPlayback.NONE) {
            clearMediaState()
            return
        }
        val newSession = mediaMetadata == null
        mediaMetadata = metadata
        clearNoPlayerTimer()
        noPlayerVisible = false
        if (newSession) {
            // A new active session starts as the full card (E05-REQ-47) and
            // cancels any leftover form/restore state from a previous one.
            mediaForm = MediaForm.FULL
            mediaHiddenByHigher = false
            clearMediaDwell()
            cancelMediaRestore()
        }
        publish()
    }

    /** Notification removal/session destruction: hide both forms and forget a displaced copy. */
    private fun clearMediaState() {
        val hadMedia = mediaMetadata != null || noPlayerVisible
        mediaMetadata = null
        mediaForm = MediaForm.FULL
        mediaHiddenByHigher = false
        clearMediaDwell()
        cancelMediaRestore()
        clearNoPlayerTimer()
        noPlayerVisible = false
        clearPendingMediaCommand()
        if (hadMedia) {
            stripRequested = false
            // Dismiss also removes a displaced Media copy while a higher card holds the stage.
            arbiter.dismiss(ResidentKind.Media, DismissReason.RemovedBySource)
        }
        publish()
    }

    /**
     * Any tap on the full card's body restarts its 8 s timer (E05-REQ-52).
     * Only a card that is steady on the stage can receive this tap.
     */
    fun onMediaCardTap(): Boolean {
        if (mediaMetadata == null || mediaForm != MediaForm.FULL || mediaHiddenByHigher) return false
        val phase = arbiter.snapshot.phase
        if (phase !is StagePhase.Steady || phase.resident.kind != ResidentKind.Media) return false
        scheduleMediaDwell()
        return true
    }

    /**
     * A tap on the strip expands the full card for a fresh 8 s (E05-REQ-53).
     * The strip itself must be the visible surface, so a hidden or collapsed
     * state cannot be expanded by a stale tap.
     */
    fun onMediaStripTap(): Boolean {
        if (mediaMetadata == null || mediaForm != MediaForm.STRIP) return false
        if (!_state.value.stripVisible) return false
        expandMediaFromStrip()
        return true
    }

    /** Full → strip: the card leaves through E02, the strip intent stays true. */
    private fun collapseMediaToStrip() {
        if (mediaForm == MediaForm.STRIP) return
        mediaForm = MediaForm.STRIP
        clearMediaDwell()
        // Also forgets a displaced Media copy, so a higher card cannot bring
        // the full form back after the rider chose the strip (E05-REQ-66).
        arbiter.dismiss(ResidentKind.Media, DismissReason.RemovedBySource)
        publish()
    }

    /** Strip → full: request the Media resident again; the 8 s starts at full opacity. */
    private fun expandMediaFromStrip() {
        if (mediaForm != MediaForm.STRIP) return
        mediaForm = MediaForm.FULL
        clearMediaDwell()
        publish()
    }

    /**
     * The status-rail player button. Without a session it opens the local
     * «Нет активного плеера» card for 3 s (E05-REQ-21..24). With an active
     * session it only changes the media form: full → strip, strip → full for
     * 8 s, never the playback state (E05-REQ-70..72).
     */
    fun onPlayerClick(): Boolean {
        if (mediaMetadata != null) {
            if (mediaForm == MediaForm.FULL) {
                collapseMediaToStrip()
            } else {
                expandMediaFromStrip()
            }
            return true
        }
        val snapshot = arbiter.snapshot
        if (snapshot.phase !is StagePhase.Steady) return false
        if (snapshot.visible.kind != ResidentKind.Media) {
            if (!arbiter.request(
                    ResidentRequest(kind = ResidentKind.Media, source = ResidentSource.MediaPipeline),
                )
            ) {
                return false
            }
        }
        noPlayerVisible = true
        scheduleNoPlayerTimer()
        publish()
        return true
    }

    private fun scheduleNoPlayerTimer() {
        noPlayerJob?.cancel()
        val currentScope = scope ?: return
        noPlayerJob = currentScope.launch {
            delay(VeloTimings.MEDIA_NO_PLAYER_MS)
            if (!noPlayerVisible) return@launch
            noPlayerVisible = false
            noPlayerJob = null
            arbiter.dismiss(ResidentKind.Media, DismissReason.TimerExpired)
            publish()
        }
    }

    private fun clearNoPlayerTimer() {
        noPlayerJob?.cancel()
        noPlayerJob = null
    }

    /**
     * One transport tap from the full card (E05-REQ-25..35). A rejected
     * outbound enqueue is final: the tap is not queued again. While a command
     * awaits its ack, no second command is sent.
     */
    fun onMediaCommand(command: MediaRemoteCommand): Boolean {
        if (mediaMetadata == null || pendingMediaCommandId != null) return false
        // Any tap on the full card — a transport button included — restarts
        // its 8 s timer (E05-REQ-52). The strip button does not expand it.
        if (mediaForm == MediaForm.FULL && !mediaHiddenByHigher) {
            val phase = arbiter.snapshot.phase
            if (phase is StagePhase.Steady && phase.resident.kind == ResidentKind.Media) {
                scheduleMediaDwell()
            }
        }
        val currentScope = scope ?: return false
        val commandId = allocateMediaCommandId()
        if (!sendMediaCommand(command.wireValue, commandId)) return false
        // E05-REQ-73: only an accepted outbound enqueue is a `tap`; the journal
        // gates it on an adopted open ride session and never writes after end.
        events.onMediaTap(commandId, clock.nowMillis())
        pendingMediaCommandId = commandId
        mediaCommandJob?.cancel()
        mediaCommandJob = currentScope.launch {
            delay(VeloTimings.MEDIA_COMMAND_TIMEOUT_MS)
            if (pendingMediaCommandId == commandId) {
                pendingMediaCommandId = null
                mediaCommandJob = null
                publish()
            }
        }
        publish()
        return true
    }

    private fun onMediaAck(signal: MediaSignal.Ack) {
        if (pendingMediaCommandId != signal.commandId) return
        clearPendingMediaCommand()
        publish()
    }

    private fun clearPendingMediaCommand() {
        mediaCommandJob?.cancel()
        mediaCommandJob = null
        pendingMediaCommandId = null
    }

    private fun allocateMediaCommandId(): Int {
        val id = nextMediaCommandId
        nextMediaCommandId = if (nextMediaCommandId == 0xFF) 1 else nextMediaCommandId + 1
        return id
    }

    /**
     * Request the existing Media resident only when the stage is steady and
     * nobody higher holds it. E02's arbiter owns the preemption/return order;
     * this method never rewrites it and never bypasses its 600 ms return
     * deadline (E05-REQ-66). A session in the strip form never requests the
     * full card (E05-REQ-61).
     */
    private fun syncMediaStage() {
        if (mediaMetadata == null && !noPlayerVisible) return
        if (mediaMetadata != null) {
            if (mediaForm != MediaForm.FULL) return
            if (mediaHiddenByHigher || mediaRestoreJob != null) return
        }
        val snapshot = arbiter.snapshot
        if (snapshot.phase !is StagePhase.Steady) return
        if (snapshot.visible.kind == ResidentKind.Media) return
        if (arbiter.holder.kind == ResidentKind.Media) return
        if (arbiter.holder.kind != ResidentKind.Metrics) return
        if (arbiter.nextDeadlineMillis() != null) return
        arbiter.request(
            ResidentRequest(kind = ResidentKind.Media, source = ResidentSource.MediaPipeline),
        )
    }

    /**
     * Keep the companion-local media form, the strip intent and the restore
     * deadline in step with the stage after E02 has advanced. Both media forms
     * yield to a higher card; the strip's return runs 600 ms from the moment
     * the last higher card starts leaving, and a new higher card cancels it.
     */
    private fun updateMediaVisibilityState(snapshot: StageSnapshot) {
        if (mediaMetadata == null) return
        val higherHolder = arbiter.holder.kind in HIGHER_KINDS
        val higherVisible = snapshot.visible.kind in HIGHER_KINDS
        val higherInvolved = higherHolder || higherVisible
        val phase = snapshot.phase
        val higherDismissed = !higherHolder &&
            phase is StagePhase.Exiting &&
            phase.loser.kind in HIGHER_KINDS &&
            phase.winner.kind == ResidentKind.Metrics

        if (higherInvolved) {
            mediaHiddenByHigher = true
            clearMediaDwell()
            if (higherDismissed) {
                if (mediaRestoreJob == null) scheduleMediaRestore()
            } else if (higherHolder) {
                cancelMediaRestore()
            }
        } else if (
            arbiter.holder.kind == ResidentKind.Media ||
            snapshot.visible.kind == ResidentKind.Media
        ) {
            // The full card is back on the stage (arbiter restored it or the
            // rider expanded it): it is no longer hidden by a higher card.
            mediaHiddenByHigher = false
            cancelMediaRestore()
        } else if (mediaHiddenByHigher && mediaRestoreJob == null) {
            // Defensive: the last higher card left but no deadline is armed.
            scheduleMediaRestore()
        }

        // E05 owns the strip intent while a session is active: the band itself
        // is still hidden by E02 whenever a full-size card is painted.
        stripRequested = mediaForm == MediaForm.STRIP && !mediaHiddenByHigher
    }

    /**
     * The 8 s dwell of the full card (E05-REQ-51). The timer exists only while
     * the card is steady at full opacity; a tap replaces it with a fresh one.
     */
    private fun updateMediaDwell(phase: StagePhase) {
        val steady = phase as? StagePhase.Steady
        val active = mediaMetadata != null &&
            mediaForm == MediaForm.FULL &&
            !mediaHiddenByHigher &&
            steady?.resident?.kind == ResidentKind.Media &&
            arbiter.holder.kind == ResidentKind.Media
        if (!active) {
            if (mediaDwellJob != null) clearMediaDwell()
            return
        }
        if (mediaDwellJob == null) scheduleMediaDwell()
    }

    private fun scheduleMediaDwell() {
        clearMediaDwell()
        val currentScope = scope ?: return
        mediaDwellJob = currentScope.launch {
            delay(MEDIA_FULL_DWELL_MS)
            onMediaDwellExpired()
        }
    }

    private fun clearMediaDwell() {
        mediaDwellJob?.cancel()
        mediaDwellJob = null
    }

    private fun onMediaDwellExpired() {
        mediaDwellJob = null
        if (mediaMetadata == null || mediaForm != MediaForm.FULL || mediaHiddenByHigher) return
        val phase = arbiter.snapshot.phase
        if (phase !is StagePhase.Steady || phase.resident.kind != ResidentKind.Media) return
        collapseMediaToStrip()
    }

    private fun scheduleMediaRestore() {
        mediaRestoreJob?.cancel()
        val currentScope = scope ?: return
        mediaRestoreJob = currentScope.launch {
            delay(VeloTimings.RETURN_DELAY_MS.toLong())
            onMediaRestoreDeadline()
        }
    }

    private fun cancelMediaRestore() {
        mediaRestoreJob?.cancel()
        mediaRestoreJob = null
    }

    private fun onMediaRestoreDeadline() {
        mediaRestoreJob = null
        if (mediaMetadata == null) return
        mediaHiddenByHigher = false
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
     * An accepted primary `position` frame (E03-REQ-57..66). Only the map
     * position/line state changes: speed, distance, elapsed and average stay
     * telemetry-only (E03-REQ-71, INV-13, INV-15). A frame while the link is
     * down or after the ride ended is ignored, so it cannot append a point or
     * write a `position_draw` line (E03-REQ-67, 70).
     */
    fun onPositionFrame(frame: PositionFrame) {
        if (ended) return
        if (!frames.link.value.hasLink) return
        val shown = shownPoint()
        if (!positionTracker.accept(frame)) return
        if (awaitingPrimaryReturn) {
            positionUpdated = OwnFixRule.returnJumpIsLarge(
                shown,
                MapPoint(frame.latitudeE7, frame.longitudeE7),
            )
            awaitingPrimaryReturn = false
        }
        if (showOwnFix) {
            showOwnFix = false
            ownFixPuck = null
        }
        positionSerial += 1L
        latestPositionSerial = positionSerial
        latestPositionFrame = frame
        if (screenOn) {
            pendingPositionDraws.addLast(PendingPositionDraw(positionSerial, frame))
            publish()
        }
    }

    /**
     * E03-REQ-78..92: an own GNSS sample while fallback is armed and the link
     * is down. It only changes the own-fix puck; it never feeds the primary
     * tracker, a ride metric, the ride line or the journal.
     */
    private fun onOwnFixFrame(frame: PositionFrame) {
        if (!frame.ownFix) return
        if (!OwnFixRule.shouldRun(fallbackActive, frames.link.value.hasLink, access.location)) return
        ownFixPuck = MapPoint(frame.latitudeE7, frame.longitudeE7)
        showOwnFix = true
        positionUpdated = false
        if (screenOn) publish()
    }

    /** What the map currently shows: the own-fix puck while it is active, else the primary puck. */
    private fun shownPoint(): MapPoint? {
        val own = ownFixPuck
        if (fallbackActive && showOwnFix && own != null) return own
        return positionTracker.state.puck
    }

    /**
     * E03-REQ-78, 86, 88: start/stop the own source and the guarded FGS
     * `location` type together. The mode flag itself is never touched here.
     */
    private fun syncOwnFixSource() {
        val shouldRun = OwnFixRule.shouldRun(fallbackActive, frames.link.value.hasLink, access.location)
        if (shouldRun == ownFixRunning) return
        ownFixRunning = shouldRun
        if (shouldRun) {
            ownFixSource.start()
        } else {
            ownFixSource.stop()
        }
        onOwnFixActiveChanged(shouldRun)
    }

    /** Explicit owner stop (screen graph teardown): no fallback source may outlive the ride screen. */
    fun stop() {
        if (!ownFixRunning) return
        ownFixRunning = false
        ownFixSource.stop()
        onOwnFixActiveChanged(false)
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
        when (signal.kind) {
            NotificationSignalKind.Call -> onCall(signal)
            NotificationSignalKind.MissedCall -> onMissedCall(signal)
            NotificationSignalKind.Removed -> onNotificationRemoved(signal)
            NotificationSignalKind.Posted, NotificationSignalKind.Updated -> onNotificationCard(signal)
        }
    }

    private fun onNotificationCard(signal: NotificationSignal.Event) {
        val resident = signal.resident
        if (resident == null || resident.kind != ResidentKind.Notification) return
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

    private fun onNotificationRemoved(signal: NotificationSignal.Event) {
        if (activeCall?.notifId == signal.notifId) {
            // E04-REQ-123: the call card hid because the source removed/ended it.
            noteHidden(
                NotificationJournalTokens.REMOVED,
                clock.nowMillis(),
                kind = ResidentKind.Call,
                notifId = signal.notifId,
            )
            activeCall = null
            arbiter.dismiss(ResidentKind.Call, DismissReason.RemovedBySource)
            if (missedAwaitingCallEnd) {
                missedAwaitingCallEnd = false
                // A miss that followed the ring takes the stage before the
                // interrupted notification comes back through the arbiter.
                lastMissed?.let { showMissedCard(it) }
            }
            publish()
            return
        }
        if (lastMissed?.notifId == signal.notifId) {
            // The missed card/chip is companion-local until a tap or a new call
            // (E04-REQ-114); a primary removal does not clear it.
            publish()
            return
        }
        val wasVisible = notificationQueue.visible?.notifId == signal.notifId
        notificationQueue.remove(signal.notifId)
        if (wasVisible) {
            // The stage owns the 180ms exit; the queue advances after it.
            // The arbiter also drops a displaced copy when a call is on top.
            noteHidden(
                NotificationJournalTokens.REMOVED,
                clock.nowMillis(),
                kind = ResidentKind.Notification,
                notifId = signal.notifId,
            )
            clearNotificationTimer()
            arbiter.dismiss(ResidentKind.Notification, DismissReason.RemovedBySource)
        }
        publish()
    }

    /**
     * A `call` frame: the same signal the E02 reader maps to the 900 resident.
     * It preempts the current card within 120ms, cancels the queue timer and
     * stays until the primary sends `removed` (E04-REQ-104..108, 116).
     */
    private fun onCall(signal: NotificationSignal.Event) {
        val call = CallCardUi(notifId = signal.notifId, sender = signal.sender)
        val current = activeCall
        if (current != null && current.notifId == call.notifId) {
            // Updates of the ringing notifId stay `call`; refresh the caller.
            activeCall = call
            displayedCall = call
            publish()
            return
        }
        // A new call hides the chip and supersedes an earlier missed call.
        // E04-REQ-123: any card at full opacity (notification, missed or an
        // older call) is hidden by this new call.
        val now = clock.nowMillis()
        if (shownCard != null) noteHidden(NotificationJournalTokens.PREEMPTED, now)
        clearMissedState()
        activeCall = call
        displayedCall = call
        if (arbiter.holder.kind != ResidentKind.Call) {
            arbiter.request(
                ResidentRequest(kind = ResidentKind.Call, source = ResidentSource.CallPipeline),
            )
        }
        // Purge a displaced missed card (if the missed card was on stage, the
        // call request just displaced it) so it cannot return after the call.
        arbiter.dismiss(ResidentKind.MissedCall, DismissReason.Preempted(ResidentKind.Call))
        publish()
    }

    /**
     * A `missed_call` frame. The latest missed call is stored; the card is
     * requested at 800 and timed 8s from full opacity (E04-REQ-109..110). If
     * the same `notifId` was ringing, the dialer transformed it in place: the
     * call ends and the missed card takes over. A missed frame for another id
     * waits for the ringing call's removal so the 900 card is never cut.
     */
    private fun onMissedCall(signal: NotificationSignal.Event) {
        val card = MissedCallCardUi(notifId = signal.notifId, sender = signal.sender)
        lastMissed = card
        missedChipPending = false
        val currentCall = activeCall
        if (currentCall != null && currentCall.notifId == signal.notifId) {
            // The dialer transformed the ringing notification in place: the
            // call card hides (source removed/ended) and the missed card takes
            // the stage.
            noteHidden(
                NotificationJournalTokens.REMOVED,
                clock.nowMillis(),
                kind = ResidentKind.Call,
                notifId = signal.notifId,
            )
            activeCall = null
            arbiter.dismiss(ResidentKind.Call, DismissReason.RemovedBySource)
            missedAwaitingCallEnd = false
            showMissedCard(card)
        } else if (currentCall != null) {
            missedAwaitingCallEnd = true
        } else {
            showMissedCard(card)
        }
        publish()
    }

    /**
     * Put the missed card on the center stage. E02 rejects an equal-priority
     * request, so a visible notification at 800 is released first and stays
     * at the head of its queue until the missed card has gone to the chip.
     */
    private fun showMissedCard(card: MissedCallCardUi) {
        if (activeCall != null) {
            missedAwaitingCallEnd = true
            return
        }
        val now = clock.nowMillis()
        val shown = shownCard
        if (shown != null && shown.kind == ResidentKind.MissedCall && shown.notifId != card.notifId) {
            // A new missed call replaces the stored/shown one (E04-REQ-116).
            noteHidden(NotificationJournalTokens.PREEMPTED, now)
        }
        if (arbiter.holder.kind == ResidentKind.Notification ||
            arbiter.visible.kind == ResidentKind.Notification
        ) {
            noteHidden(
                NotificationJournalTokens.PREEMPTED,
                now,
                kind = ResidentKind.Notification,
            )
            arbiter.dismiss(
                ResidentKind.Notification,
                DismissReason.Preempted(ResidentKind.MissedCall),
            )
        }
        displayedMissed = card
        clearMissedTimer()
        if (arbiter.holder.kind != ResidentKind.MissedCall) {
            arbiter.request(
                ResidentRequest(
                    kind = ResidentKind.MissedCall,
                    source = ResidentSource.NotificationPipeline,
                ),
            )
        }
    }

    private fun clearMissedState() {
        lastMissed = null
        missedChipPending = false
        missedAwaitingCallEnd = false
        clearMissedTimer()
    }

    /**
     * Chip tap (E04-REQ-113): hide the chip and reopen the last missed card for
     * a fresh 8 s; when it hides again the chip returns (E04-REQ-110, 114).
     * Only a chip that is actually pending can be opened.
     */
    fun openLastMissedCall(): Boolean {
        val card = lastMissed ?: return false
        if (activeCall != null || !missedChipPending) return false
        missedChipPending = false
        showMissedCard(card)
        publish()
        return true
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
        noteHidden(
            NotificationJournalTokens.TIMER,
            clock.nowMillis(),
            kind = ResidentKind.Notification,
            notifId = notifId,
        )
        notificationQueue.dismissVisible()
        arbiter.dismiss(ResidentKind.Notification, DismissReason.TimerExpired)
        publish()
    }

    /**
     * The 8 s missed-call timer starts only at full opacity, the same rule as
     * the 3 s notification card (E04-REQ-109, 110). A new missed call clears
     * and restarts it; an interrupted call clears the missed state entirely.
     */
    private fun updateMissedTimer(phase: StagePhase) {
        val steady = phase as? StagePhase.Steady
        val card = displayedMissed
        val active = steady != null &&
            steady.resident.kind == ResidentKind.MissedCall &&
            card != null &&
            lastMissed?.notifId == card.notifId
        if (!active) {
            clearMissedTimer()
            return
        }
        if (missedTimerCard == card) return
        clearMissedTimer()
        missedTimerCard = card
        val currentScope = scope ?: return
        missedTimerJob = currentScope.launch {
            delay(MISSED_CALL_DURATION_MS)
            onMissedTimer(card.notifId)
        }
    }

    private fun clearMissedTimer() {
        missedTimerJob?.cancel()
        missedTimerJob = null
        missedTimerCard = null
    }

    private fun onMissedTimer(notifId: Int) {
        missedTimerJob = null
        missedTimerCard = null
        if (displayedMissed?.notifId != notifId) return
        if (lastMissed?.notifId != notifId) return
        val phase = arbiter.snapshot.phase
        if (phase !is StagePhase.Steady || phase.resident.kind != ResidentKind.MissedCall) return
        // 8 s elapsed: the missed card hides and the chip takes over. The
        // notification queue resumes after the card's exit/return deadlines.
        noteHidden(
            NotificationJournalTokens.TIMER,
            clock.nowMillis(),
            kind = ResidentKind.MissedCall,
            notifId = notifId,
        )
        missedChipPending = true
        arbiter.dismiss(ResidentKind.MissedCall, DismissReason.TimerExpired)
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
        noteHidden(
            NotificationJournalTokens.SWIPE,
            clock.nowMillis(),
            kind = ResidentKind.Notification,
            notifId = card.notifId,
        )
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
        if (!screenOn || (pendingDraws.isEmpty() && pendingPositionDraws.isEmpty())) return
        val now = clock.nowMillis()
        while (pendingDraws.isNotEmpty()) {
            val pending = pendingDraws.removeFirst()
            if (pending.serial > lastDrawnFrameSerial) lastDrawnFrameSerial = pending.serial
            events.onDraw(pending.frame, pending.appliedAtMillis, now)
        }
        while (pendingPositionDraws.isNotEmpty()) {
            val pending = pendingPositionDraws.removeFirst()
            if (pending.serial > lastDrawnPositionSerial) lastDrawnPositionSerial = pending.serial
            events.onPositionDraw(pending.frame, now)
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
            pendingPositionDraws.clear()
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
        val position = latestPositionFrame
        if (position != null && latestPositionSerial > lastDrawnPositionSerial) {
            pendingPositionDraws.addLast(PendingPositionDraw(latestPositionSerial, position))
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
            // A fresh link loss starts a new fallback cycle; any earlier
            // "position updated" state from the previous return is stale.
            positionUpdated = false
        } else {
            val wasDown = linkDownSinceMillis != null
            if (wasDown && fallbackActive) awaitingPrimaryReturn = true
            linkDownSinceMillis = null
            fallbackOfferJob?.cancel()
            fallbackOfferJob = null
        }
        syncOwnFixSource()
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
        syncOwnFixSource()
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
            clearOwnFixState()
            syncOwnFixSource()
            publish()
            return true
        }
        if (!fallbackOffered() || access.location !is RideAccess.Granted) return false
        fallbackActive = true
        clearOwnFixState()
        syncOwnFixSource()
        publish()
        return true
    }

    /** Drop every own-fix display/return marker while keeping the primary tracker untouched. */
    private fun clearOwnFixState() {
        ownFixPuck = null
        showOwnFix = false
        awaitingPrimaryReturn = false
        positionUpdated = false
    }

    /**
     * The map state: the primary tracker owns the ride line; an active own fix
     * only replaces the puck and marks it `ownFix`. E03-REQ-92..95.
     */
    private fun mapPosition(): RideMapPosition {
        val primary = positionTracker.state
        val own = ownFixPuck
        return if (fallbackActive && showOwnFix && own != null) {
            RideMapPosition(
                puck = own,
                line = primary.line,
                ownFix = true,
                positionUpdated = positionUpdated,
            )
        } else {
            primary.copy(ownFix = false, positionUpdated = positionUpdated)
        }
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
        pendingPositionDraws.clear()
        latestPositionFrame = null
        latestPositionSerial = 0L
        lastDrawnPositionSerial = 0L
        positionSerial = 0L
        // E03-REQ-67: the line is cleared, the map and its last puck stay.
        positionTracker.clearLine()
        awaitingPrimaryReturn = false
        positionUpdated = false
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
        activeCall = null
        displayedCall = null
        lastMissed = null
        displayedMissed = null
        missedChipPending = false
        missedAwaitingCallEnd = false
        clearMissedTimer()
        mediaMetadata = null
        mediaForm = MediaForm.FULL
        mediaHiddenByHigher = false
        clearMediaDwell()
        cancelMediaRestore()
        stripRequested = false
        noPlayerVisible = false
        clearNoPlayerTimer()
        clearPendingMediaCommand()
        displayedMedia = null
        // The journal session is closed by ride_end before this reset, so a
        // ride-end card reset is not a `notification_hidden` reason; forget
        // the shown record without writing a line.
        shownCard = null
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

    private fun cardKindToken(kind: ResidentKind): String? = when (kind) {
        ResidentKind.Notification -> NotificationJournalTokens.POSTED
        ResidentKind.Call -> NotificationJournalTokens.CALL
        ResidentKind.MissedCall -> NotificationJournalTokens.MISSED_CALL
        else -> null
    }

    /**
     * Identity of the full card that is steady right now, or `null` while the
     * stage is moving, shows metrics, or has no notification-zone card model.
     */
    private fun steadyCardIdentity(phase: StagePhase): Pair<ResidentKind, Int>? {
        val steady = phase as? StagePhase.Steady ?: return null
        val kind = steady.resident.kind
        val notifId = when (kind) {
            ResidentKind.Notification -> displayedNotification?.notifId
            ResidentKind.Call -> (displayedCall ?: activeCall)?.notifId
            ResidentKind.MissedCall -> displayedMissed?.notifId
            else -> null
        } ?: return null
        return kind to notifId
    }

    /**
     * E04-REQ-122: one `notification_shown` line when a card reaches full
     * opacity (`StagePhase.Steady`). An update of the already steady card does
     * not write another seen line; a card that returns after preemption does.
     */
    private fun recordSteadyCard(phase: StagePhase) {
        val (kind, notifId) = steadyCardIdentity(phase) ?: return
        val token = cardKindToken(kind) ?: return
        val current = shownCard
        if (current != null && current.kind == kind && current.notifId == notifId) return
        val now = clock.nowMillis()
        if (current != null) {
            // The steady card identity changed without an explicit hide point
            // (for example a new call/missed replaced the old card in place):
            // the previous card is treated as preempted at this moment.
            noteHidden(NotificationJournalTokens.PREEMPTED, now)
        }
        events.onNotificationShown(token, notifId, now)
        shownCard = ShownCard(kind = kind, notifId = notifId, shownAtMillis = now)
    }

    /** E04-REQ-123: one hidden line for the shown card, then forget it. */
    private fun noteHidden(
        reason: String,
        hiddenAtMillis: Long = clock.nowMillis(),
        kind: ResidentKind? = null,
        notifId: Int? = null,
    ) {
        val shown = shownCard ?: return
        if (kind != null && shown.kind != kind) return
        if (notifId != null && shown.notifId != notifId) return
        if (hiddenAtMillis < shown.shownAtMillis) return
        events.onNotificationHidden(
            shown.notifId,
            shown.shownAtMillis,
            hiddenAtMillis,
            reason,
        )
        shownCard = null
    }

    private fun publish() {
        if (!screenOn) return
        arbiter.advance()
        syncNotificationStage()
        arbiter.advance()
        updateMediaVisibilityState(arbiter.snapshot)
        syncMediaStage()
        val snapshot = arbiter.snapshot
        updateMediaDwell(snapshot.phase)
        // Keep the card content while the resident is still painted (including
        // its exit), then drop it once the stage no longer shows that kind.
        if (snapshot.visible.kind != ResidentKind.Call && arbiter.holder.kind != ResidentKind.Call) {
            displayedCall = null
        }
        if (snapshot.visible.kind != ResidentKind.MissedCall &&
            arbiter.holder.kind != ResidentKind.MissedCall
        ) {
            displayedMissed = null
        }
        updateNotificationTimer(snapshot.phase)
        updateMissedTimer(snapshot.phase)
        recordSteadyCard(snapshot.phase)
        val notification = notificationUi(snapshot)
        val call = if (snapshot.visible.kind == ResidentKind.Call) displayedCall else null
        val missedCall =
            if (snapshot.visible.kind == ResidentKind.MissedCall) displayedMissed else null
        val freshMedia = if (snapshot.visible.kind == ResidentKind.Media) {
            mediaMetadata?.let { metadata ->
                MediaCardUi.from(metadata, pending = pendingMediaCommandId != null)
            } ?: if (noPlayerVisible) MediaCardUi.noActivePlayer() else null
        } else {
            null
        }
        if (freshMedia != null) displayedMedia = freshMedia
        val media = if (snapshot.visible.kind == ResidentKind.Media) {
            freshMedia ?: displayedMedia
        } else {
            null
        }
        if (snapshot.visible.kind != ResidentKind.Media && arbiter.holder.kind != ResidentKind.Media) {
            displayedMedia = null
        }
        // The strip content exists only for a live session in the strip form
        // that is not currently yielded to a higher card (E05-REQ-55, 61).
        val mediaStrip = mediaMetadata
            ?.takeIf { mediaForm == MediaForm.STRIP && !mediaHiddenByHigher }
            ?.let { metadata ->
                MediaStripUi.from(metadata, pending = pendingMediaCommandId != null)
            }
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
                missedCallPending = missedChipPending,
            ),
            playerButtonVisible = true,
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
            mapPosition = mapPosition(),
            stripRequested = stripRequested,
            stripVisible = stripVisible,
            highContrast = settings.highContrast,
            mapTone = settings.mapTone,
            brightnessPercent = settings.brightnessPercent,
            settingsVisible = settingsVisible,
            filterVerdict = frames.filterVerdict.value,
            notification = notification,
            call = call,
            missedCall = missedCall,
            media = media,
            mediaStrip = mediaStrip,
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

        /** E04-REQ-109..110: the missed-call card lives 8 s from full opacity. */
        const val MISSED_CALL_DURATION_MS: Long = 8_000L

        /** E05-REQ-50..53: the full media card lives 8 s from full opacity. */
        const val MEDIA_FULL_DWELL_MS: Long = 8_000L

        /** Cards that outrank Media (700) in the center stage (E02-REQ-28). */
        val HIGHER_KINDS: Set<ResidentKind> =
            setOf(ResidentKind.Call, ResidentKind.Notification, ResidentKind.MissedCall)
    }
}
