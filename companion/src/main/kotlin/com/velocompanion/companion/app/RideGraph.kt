package com.velocompanion.companion.app

import com.velocompanion.companion.platform.SystemMonotonicClock
import com.velocompanion.companion.ride.ResidentKind
import com.velocompanion.companion.ride.ResidentRequest
import com.velocompanion.companion.ride.ResidentSource
import com.velocompanion.companion.ride.RideActions
import com.velocompanion.companion.ride.RideFormat
import com.velocompanion.companion.ride.RideFrameSource
import com.velocompanion.companion.ride.RideSession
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
 * Источник приходит снаружи: пока `E01` s08 не принёс живые `telemetry` и
 * `position`, его регистрирует отладочная проводка (`DebugRideInitializer`), а в
 * release источника нет вовсе, и экран закрывается до нажатия. Сам `RideGraph`
 * про фейк ничего не знает — это и есть шов.
 *
 * @param demoCard только для проверки слота: через 2,6 с в сцену приходит
 *   полноразмерный жилец, чтобы эмулятор показал ступень B (E02-AS-2).
 * @param demoStrip только для проверки полосы плеера: экран просит полосу у сцены
 *   так же, как это будет делать `E05`, — тем же `setStripVisible`, без правок
 *   раскладки (E02-REQ-49).
 * @param highContrast только для проверки высокого контраста: тот же
 *   `setHighContrast`, который в s06 позовёт шторка настроек (E02-REQ-60).
 */
class RideGraph(
    frames: RideFrameSource,
    private val demoCard: Boolean = false,
    private val demoStrip: Boolean = false,
    private val highContrast: Boolean = false,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val session = RideSession(
        clock = SystemMonotonicClock,
        frames = frames,
        wallClock = ::wallClock,
    )

    private var demoJob: Job? = null

    /** Единственное состояние экрана: `RideUiState` на `StateFlow` (E02-REQ-01). */
    val state: StateFlow<RideUiState> = session.state

    /**
     * Действия райдера. Все они `null` до своих историй: шторка настроек — s06,
     * резервный приёмник — s07, чип и плеер — s02/s05. Поэтому на экране нет ни
     * одной цели, которая ничего не делает (E02-REQ-134).
     */
    val actions: RideActions = RideActions()

    fun start() {
        session.start(scope)
        if (demoStrip) {
            session.setStripVisible(true)
        }
        if (highContrast) {
            session.setHighContrast(true)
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
