package com.velocompanion.companion.ride

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow

/**
 * Фейковый источник кадров за швом [RideFrameSource] (`E02-AS-2`).
 *
 * **Только debug.** Класс живёт в `src/debug`, потому что в release приборная
 * панель не имеет права показывать выдуманные числа: там экран поездки
 * недоступен, пока `E01` s08 не принесёт живые кадры (INV-13, E02-INV-3).
 *
 * Кадры детерминированные: `0`, `24`, `37`, `104` км/ч по кругу с шагом
 * [stepMillis], первый кадр — через [firstFrameDelayMillis]. Задержка в 9 с
 * оставляет широкое окно «до первого кадра» для скриншота состояния `0 · 0:00 ·
 * 0,0 км`. Начало поездки взято из контракта — 1:12 и 24,8 км (E02-REQ-78, 79).
 *
 * @param noLink поднять экран без связи: развёрнутая строка «Связи нет · N с».
 * @param versionIncompatible показать «Версии несовместимы» в строке статуса.
 */
class FakeRideFrameSource(
    private val noLink: Boolean = false,
    private val versionIncompatible: Boolean = false,
    private val firstFrameDelayMillis: Long = FIRST_FRAME_DELAY_MS,
    private val stepMillis: Long = STEP_MS,
) : RideFrameSource {

    private val _link = MutableStateFlow(
        LinkSnapshot(
            hasLink = !noLink,
            primaryBattery = 84,
            companionBattery = 61,
            gps = GpsState.ThreeD,
            versionIncompatible = versionIncompatible,
        ),
    )

    override val link: StateFlow<LinkSnapshot> = _link.asStateFlow()

    /** Фейк кадров не шлёт `ride_control(end)`: конец проверяется на живом пути. */
    override val rideEnded: Flow<Unit> = emptyFlow()

    private val _filterVerdict = MutableStateFlow<Int?>(null)

    /** Фейк не шлёт `notification`: строку фильтра проверяет живой путь и `demo_filter`. */
    override val filterVerdict: StateFlow<Int?> = _filterVerdict.asStateFlow()

    override val telemetry: Flow<TelemetryFrame> = flow {
        delay(firstFrameDelayMillis)
        var elapsedMillis = START_ELAPSED_MILLIS
        var distanceMeters = START_DISTANCE_METERS
        var index = 0
        while (true) {
            val speed = SPEEDS_KMH[index % SPEEDS_KMH.size]
            elapsedMillis += stepMillis
            distanceMeters += speed / KILOMETRES_PER_HOUR_TO_METRES_PER_SECOND * (stepMillis / 1_000.0)
            emit(
                TelemetryFrame(
                    speedKmh = speed,
                    distanceMeters = distanceMeters,
                    elapsedMillis = elapsedMillis,
                    sampledAtMillis = elapsedMillis,
                ),
            )
            index += 1
            delay(stepMillis)
        }
    }

    private companion object {

        const val FIRST_FRAME_DELAY_MS: Long = 9_000L
        const val STEP_MS: Long = 4_000L
        const val KILOMETRES_PER_HOUR_TO_METRES_PER_SECOND: Double = 3.6

        /** 1:12 пути: метрики показывают `1:12` сразу после первого кадра. */
        const val START_ELAPSED_MILLIS: Long = 72L * 60L * 1_000L

        const val START_DISTANCE_METERS: Double = 24_800.0

        val SPEEDS_KMH: IntArray = intArrayOf(0, 24, 37, 104)
    }
}
