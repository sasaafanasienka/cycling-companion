package com.velocompanion.primary.location

/**
 * Один принятый фикс позиции `primary` — уже нормализованный, без Android-типов.
 *
 * [speedMetersPerSecond] равен `null`, когда провайдер не сообщает скорость:
 * тогда движок метрик берёт медиану скоростей трёх последних принятых фиксов
 * по haversine (ADR-007). [accuracyMeters] — горизонтальная точность в метрах;
 * фиксы хуже 30 м движок не принимает. [sampledAtMillis] — монотонные часы
 * устройства (`Location.elapsedRealtimeNanos / 1_000_000`), те же, что в
 * `telemetry.sampledAt`.
 */
data class PositionFix(
    val latitude: Double,
    val longitude: Double,
    val speedMetersPerSecond: Double?,
    val accuracyMeters: Double,
    val sampledAtMillis: Long,
    val gpsFix: Int,
)

/**
 * Шов источника позиции `primary` (E01-REQ-63..69, ADR-007).
 *
 * В рабочем пути за ним стоит `LocationManager` в `platform/`, в тестах —
 * подставной источник. Наружу не выходит ни один `android.*`: движок метрик
 * проверяется на JVM без эмулятора и без разрешений.
 */
interface PositionSource {

    /** Начать принимать фиксы; [sink] вызывается на потоке платформы. */
    fun start(sink: (PositionFix) -> Unit)

    /** Остановить приём фиксов; повторный вызов безопасен. */
    fun stop()
}
