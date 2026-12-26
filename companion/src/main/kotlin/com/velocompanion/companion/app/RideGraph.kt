package com.velocompanion.companion.app

import com.velocompanion.companion.platform.SystemMonotonicClock
import com.velocompanion.companion.ride.FallbackPowerPort
import com.velocompanion.companion.ride.NoOwnFixSource
import com.velocompanion.companion.ride.OwnFixSource
import com.velocompanion.companion.ride.ResidentKind
import com.velocompanion.companion.ride.ResidentRequest
import com.velocompanion.companion.ride.ResidentSource
import com.velocompanion.companion.ride.RideAccessSnapshot
import com.velocompanion.companion.ride.RideAccessSource
import com.velocompanion.companion.ride.RideActions
import com.velocompanion.companion.ride.RideFormat
import com.velocompanion.companion.ride.RideFrameSource
import com.velocompanion.companion.ride.RideSession
import com.velocompanion.companion.ride.RideSettings
import com.velocompanion.companion.ride.RideSettingsRepository
import com.velocompanion.companion.ride.RideUiState
import com.velocompanion.companion.ui.theme.VeloTimings
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Ручной контейнер экрана поездки (ADR-014): часы, источник кадров и сессия в
 * одном месте, без аннотационных процессоров.
 *
 * Источник приходит снаружи: в рабочем пути это живой поток из линка
 * (`CompanionRideRuntime.feed`), в debug за флагом — отладочная заглушка
 * (`DebugRideInitializer`). Сам `RideGraph` про источник ничего не знает —
 * это и есть шов.
 *
 * @param demoCard только для проверки слота: через 2,6 с в сцену приходит
 *   полноразмерный жилец, чтобы эмулятор показал ступень B (E02-AS-2).
 * @param demoStrip только для проверки полосы плеера: экран просит полосу у сцены
 *   так же, как это будет делать `E05`, — тем же `setStripVisible`, без правок
 *   раскладки (E02-REQ-49).
 * @param highContrast только для проверки высокого контраста: тот же
 *   `setHighContrast`, который в s06 зовёт шторка настроек (E02-REQ-60). В
 *   отличие от шторки отладочный флаг не сохраняется в хранилище: он действует
 *   только на этот запуск.
 * @param settingsRepository единственный владелец трёх настроек райдера;
 *   `null` — умолчания без записи (удобно в тестах и предпросмотре).
 * @param accessSource чтение отказов и недоступных возможностей у платформенного
 *   фасада; по умолчанию всё выдано, поэтому JVM-предпросмотр не зависит от ОС.
 * @param onOpenAppSettings действие строки деградации; `null` оставляет кнопку
 *   не нарисованной, чтобы на экране не было мёртвой цели (E02-REQ-134).
 * @param demoHoldZeros только для скриншота эмулятора: держит нули до первого
 *   кадра дольше 1 с (E02-REQ-135); в продуктовом запуске всегда `false`.
 */
class RideGraph(
    frames: RideFrameSource,
    private val demoCard: Boolean = false,
    private val demoStrip: Boolean = false,
    private val highContrast: Boolean = false,
    private val settingsRepository: RideSettingsRepository? = null,
    accessSource: RideAccessSource = RideAccessSource { RideAccessSnapshot() },
    private val onOpenAppSettings: (() -> Unit)? = null,
    private val demoHoldZeros: Boolean = false,
    /** E03 s03: own GNSS behind the rider's fallback toggle; none in previews/tests. */
    ownFixSource: OwnFixSource = NoOwnFixSource,
    /** E03-REQ-86/87: guarded FGS `location` type driven from the session's own-fix state. */
    private val fallbackPower: FallbackPowerPort = FallbackPowerPort { },
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initialSettings: RideSettings = settingsRepository?.settings?.value ?: RideSettings()
    private val session = RideSession(
        clock = SystemMonotonicClock,
        frames = frames,
        wallClock = ::wallClock,
        initialSettings = if (highContrast) {
            initialSettings.copy(highContrast = true)
        } else {
            initialSettings
        },
        onSettingsChanged = { settingsRepository?.apply(it) },
        accessSource = accessSource,
        awaitingDataDelayMs = if (demoHoldZeros) Long.MAX_VALUE else VeloTimings.AWAITING_DATA_MS,
        sendMediaCommand = { command, commandId -> frames.sendMediaCommand(command, commandId) },
        ownFixSource = ownFixSource,
        onOwnFixActiveChanged = fallbackPower::setLocationFallback,
    )

    private var demoJob: Job? = null

    /** Единственное состояние экрана: `RideUiState` на `StateFlow` (E02-REQ-01). */
    val state: StateFlow<RideUiState> = session.state

    /**
     * Действия райдера. Часы открывают единственную шторку настроек (E02-REQ-112),
     * её строки меняют три настройки и закрывают шторку; кнопка резерва — то
     * единственное нажатие, которое переключает `minimal-fallback` (E02-INV-4,
     * E02-REQ-139), строка деградации ведёт в настройки приложения. На экране
     * нет ни одной цели, которая ничего не делает (E02-REQ-134).
     */
    val actions: RideActions = RideActions(
        onClockClick = { session.openSettings() },
        // E05 s02: with an active session the player button toggles the media
        // form (full ↔ strip); without one it keeps the 3 s no-player card.
        onPlayerClick = { session.onPlayerClick() },
        onMediaCommand = { command -> session.onMediaCommand(command) },
        onMediaCardTap = { session.onMediaCardTap() },
        onMediaStripTap = { session.onMediaStripTap() },
        // E04-REQ-113: the missed-call chip reopens the last missed card for 8s
        // through the same missed path the frame uses. The E02 rail only makes
        // the chip a target while it is actually the missed chip.
        onChipClick = { session.openLastMissedCall() },
        onFallbackClick = { session.toggleFallback() },
        onDegradationAction = onOpenAppSettings?.let { open -> { open() } },
        onCloseSettings = { session.closeSettings() },
        onMapToneSelected = { tone -> session.setMapTone(tone) },
        onHighContrastChange = { enabled -> session.setHighContrast(enabled) },
        onBrightnessChange = { percent -> session.setBrightnessPercent(percent) },
    )

    /** Перечитать доступ у фасада при возврате из системных настроек. */
    fun refreshAccess() {
        session.refreshAccess()
    }

    /** Local swipe of the visible notification card; never tells the primary. */
    fun dismissNotificationBySwipe(): Boolean = session.swipeDismissNotification()

    /** Кадр состояния дорисован Compose: журнал получает `draw`/`first_draw`. */
    fun onDrawn() {
        session.onDrawn()
    }

    /** Экран видим/погашен: пока погашен, состояние не публикуется и карта не перерисовывается. */
    fun onScreenOn(on: Boolean) {
        session.setScreenOn(on)
    }

    /** Покой карточки в координатах контента — для строки журнала `overlap`. */
    fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) {
        session.onOverlap(cardBottomDp, navTopDp, bandHeightDp)
    }

    fun start() {
        session.start(scope)
        if (demoStrip) {
            session.setStripVisible(true)
        }
        if (demoCard && demoJob == null) {
            demoJob = scope.launch {
                delay(DEMO_CARD_DELAY_MS)
                session.request(
                    ResidentRequest(
                        kind = ResidentKind.Notification,
                        source = ResidentSource.NotificationPipeline,
                    ),
                )
            }
        }
    }

    fun stop() {
        demoJob?.cancel()
        demoJob = null
        session.stop()
        scope.cancel()
    }

    private companion object {

        const val DEMO_CARD_DELAY_MS: Long = 2_600L
    }

    /** Часы в 24-часовом виде; локаль прибита в [RideFormat], а не в системе. */
    private fun wallClock(): String {
        val now = LocalTime.now()
        return RideFormat.clock(now.hour, now.minute)
    }
}
