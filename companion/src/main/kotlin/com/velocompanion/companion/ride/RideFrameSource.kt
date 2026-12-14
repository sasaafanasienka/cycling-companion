package com.velocompanion.companion.ride

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Один принятый кадр телеметрии `primary` — уже разобранный, без собственных
 * вычислений: скорость, дистанция и время приходят готовыми (INV-13,
 * E02-REQ-83, E02-INV-3).
 */
data class TelemetryFrame(
    val speedKmh: Int,
    val distanceMeters: Double,
    val elapsedMillis: Long,
    /** Монотонная метка сэмпла `primary`; понадобится журналу `draw` в s08. */
    val sampledAtMillis: Long,
)

/** Состояние связи и то, что экран берёт из кадра, а не из своих датчиков. */
data class LinkSnapshot(
    val hasLink: Boolean = false,
    val primaryBattery: Int? = null,
    val companionBattery: Int? = null,
    val gps: GpsState = GpsState.NoFix,
    val versionIncompatible: Boolean = false,
)

/**
 * Шов данных экрана поездки.
 *
 * Реальные `telemetry`/`position` придут из `E01` (s08) по loopback-транспорту,
 * уведомления — из `E04`, медиа — из `E05`. Пока их нет, за швом стоит
 * [FakeRideFrameSource]: экран проверяется без BLE, и ни одна строка `ride/` не
 * знает про GATT. Замена фейка на живую связку — один аргумент `RideGraph`.
 */
interface RideFrameSource {

    val telemetry: Flow<TelemetryFrame>

    val link: StateFlow<LinkSnapshot>
}
