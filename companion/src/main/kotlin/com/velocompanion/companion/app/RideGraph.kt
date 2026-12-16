package com.velocompanion.companion.app

import com.velocompanion.companion.platform.SystemMonotonicClock
import com.velocompanion.companion.ride.ResidentKind
import com.velocompanion.companion.ride.ResidentRequest
import com.velocompanion.companion.ride.ResidentSource
import com.velocompanion.companion.ride.RideActions
import com.velocompanion.companion.ride.RideFormat
import com.velocompanion.companion.ride.RideFrameSource
import com.velocompanion.companion.ride.RideSession
import com.velocompanion.companion.ride.RideSettings
import com.velocompanion.companion.ride.RideSettingsRepository
import com.velocompanion.companion.ride.RideUiState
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
 */
class RideGraph(
    frames: RideFrameSource,
    private val demoCard: Boolean = false,
    private val demoStrip: Boolean = false,
    private val highContrast: Boolean = false,
    private val settingsRepository: RideSettingsRepository? = null,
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
    )

    private var demoJob: Job? = null

    /** Единственное состояние экрана: `RideUiState` на `StateFlow` (E02-REQ-01). */
    val state: StateFlow<RideUiState> = session.state

    /**
     * Действия райдера. Часы открывают единственную шторку настроек (E02-REQ-112),
     * её строки меняют три настройки и закрывают шторку; резервный приёмник —
     * s07, чип и плеер — s02/s05. На экране нет ни одной цели, которая ничего не
     * делает (E02-REQ-134).
     */
    val actions: RideActions = RideActions(
        onClockClick = { session.openSettings() },
        onCloseSettings = { session.closeSettings() },
        onMapToneSelected = { tone -> session.setMapTone(tone) },
        onHighContrastChange = { enabled -> session.setHighContrast(enabled) },
        onBrightnessChange = { percent -> session.setBrightnessPercent(percent) },
    )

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
