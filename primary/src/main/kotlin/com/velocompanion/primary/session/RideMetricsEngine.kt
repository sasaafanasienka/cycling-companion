package com.velocompanion.primary.session

import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.payload.TelemetryPayload
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** Источник заряда `primary`; `null` — платформа не сообщает процент. */
fun interface BatterySource {
    fun percent(): Int?
}

/**
 * Значения одного тика метрик `primary` (ADR-007, ADR-004).
 *
 * Скорость, дистанция и время считаются **только здесь**, на `primary`
 * (INV-13, E01-REQ-68). Позиция отдаётся отдельно, вместе с признаком
 * свежести: без фикса скорость равна нулю, а дистанция не растёт.
 */
data class RideMetricsSnapshot(
    val speedMetersPerSecond: Double,
    val distanceMeters: Long,
    val elapsedSeconds: Long,
    val sampledAtMillis: Long,
    val batteryPercent: Int,
    val gpsFix: Int,
    val gpsStale: Boolean,
    val rideRunning: Boolean,
    val latitudeE7: Int,
    val longitudeE7: Int,
    val accuracyDecimeters: Int,
    val hasPosition: Boolean,
)

/**
 * Движок метрик поездки `primary` (ADR-007, E01-REQ-63..69).
 *
 * Правила из ADR-007:
 * - `speed` — `Location.getSpeed()` при `hasSpeed` и `accuracy <= 30 м`, иначе
 *   медиана скоростей трёх последних принятых фиксов по haversine;
 * - `distance` — сумма haversine по принятым фиксам; фикс принимается при
 *   `accuracy <= 30 м`, сегмент 2…200 м (защита от телепорта); при скорости
 *   ниже 1 км/ч дольше 5 с дрейф на стоянке не накапливается;
 * - `elapsed` — монотонное время в состоянии `running`, пауза не считается;
 * - нет фикса (или последний старше 3 с) — скорость 0, `gpsFix = none`,
 *   дистанция замирает, `elapsed` продолжает идти, пока сессия жива.
 *
 * Время приходит аргументом или из инъектированных часов; Android и
 * `SystemClock` здесь нет, поэтому движок проверяется на JVM с виртуальными
 * часами. Методы синхронизированы: фиксы приходят с потока платформы, тик —
 * из корутины потока стрима.
 */
class RideMetricsEngine(
    private val clock: MonotonicClock,
    private val positionSource: PositionSource,
    private val battery: BatterySource = BatterySource { null },
    private val gpsStaleAfterMillis: Long = GPS_STALE_AFTER_MILLIS,
) {

    private var started: Boolean = false
    private var running: Boolean = false
    private var lastTickMillis: Long = 0L
    private var elapsedMillis: Long = 0L
    private var distanceMeters: Double = 0.0
    private var currentSpeedMetersPerSecond: Double = 0.0
    private var lastAcceptedFix: PositionFix? = null
    private var lastPositionFix: PositionFix? = null
    private var lastFixAtMillis: Long? = null
    private var lastGpsFix: Int = TelemetryPayload.GPS_FIX_NONE
    private var slowSinceMillis: Long? = null
    private val recentSegmentSpeeds = ArrayDeque<Double>()

    private val fixSink: (PositionFix) -> Unit = { fix -> onFix(fix) }

    /** Начать сессию и подписаться на источник позиции. */
    @Synchronized
    fun start(nowMillis: Long = clock.nowMillis()) {
        if (started) return
        started = true
        running = true
        lastTickMillis = nowMillis
        elapsedMillis = 0L
        distanceMeters = 0.0
        currentSpeedMetersPerSecond = 0.0
        lastAcceptedFix = null
        lastPositionFix = null
        lastFixAtMillis = null
        lastGpsFix = TelemetryPayload.GPS_FIX_NONE
        slowSinceMillis = null
        recentSegmentSpeeds.clear()
        positionSource.start(fixSink)
    }

    /** Конец сессии: поток больше не тикает, источник позиции отпущен. */
    @Synchronized
    fun stop() {
        if (!started) {
            running = false
            return
        }
        val now = clock.nowMillis()
        if (running) {
            elapsedMillis += (now - lastTickMillis).coerceAtLeast(0L)
            lastTickMillis = now
        }
        running = false
        started = false
        positionSource.stop()
    }

    /** Один принятый фикс позиции. Неточные и «пустые» фиксы отбрасываются. */
    @Synchronized
    fun onFix(fix: PositionFix) {
        if (!running) return
        if (fix.gpsFix == TelemetryPayload.GPS_FIX_NONE) return
        if (!fix.accuracyMeters.isFinite() || fix.accuracyMeters < 0.0 ||
            fix.accuracyMeters > MAX_ACCURACY_METERS
        ) {
            return
        }
        if (!fix.latitude.isFinite() || !fix.longitude.isFinite()) return

        val now = fix.sampledAtMillis
        val previous = lastAcceptedFix
        val segmentMeters = previous?.let { distanceMetersBetween(it, fix) }
        val deltaMillis = previous?.let { now - it.sampledAtMillis } ?: 0L
        val segmentSpeed = if (previous != null && segmentMeters != null && deltaMillis > 0L) {
            segmentMeters / (deltaMillis / 1_000.0)
        } else {
            null
        }
        if (segmentSpeed != null && segmentSpeed.isFinite() && segmentSpeed >= 0.0) {
            recentSegmentSpeeds.addLast(segmentSpeed)
            while (recentSegmentSpeeds.size > SPEED_WINDOW) recentSegmentSpeeds.removeFirst()
        }

        val providedSpeed = fix.speedMetersPerSecond
        val speed = if (providedSpeed != null && providedSpeed.isFinite() && providedSpeed >= 0.0) {
            providedSpeed
        } else {
            median(recentSegmentSpeeds)
        }

        currentSpeedMetersPerSecond = speed
        lastPositionFix = fix
        lastFixAtMillis = now
        lastGpsFix = fix.gpsFix

        if (speed < SLOW_SPEED_METERS_PER_SECOND) {
            if (slowSinceMillis == null) slowSinceMillis = now
        } else {
            slowSinceMillis = null
        }
        val slowForLongEnough = slowSinceMillis?.let { now - it > SLOW_AFTER_MILLIS } == true

        if (previous == null) {
            lastAcceptedFix = fix
            return
        }
        val segment = segmentMeters ?: 0.0
        when {
            // Телепорт: сегмент больше 200 м не накапливается, опорная точка
            // сбрасывается на новый фикс, иначе следующая точка снова даст
            // огромный сегмент.
            segment > MAX_SEGMENT_METERS -> lastAcceptedFix = fix

            // Мёртвая зона дрейфа: стоя на месте, дистанция не растёт; позицию
            // для карты всё равно обновляем, а опорную точку ведём за фиксом.
            slowForLongEnough -> lastAcceptedFix = fix

            segment >= MIN_SEGMENT_METERS -> {
                distanceMeters += segment
                lastAcceptedFix = fix
            }

            // Сегмент меньше 2 м: копить нечего, опорная точка остаётся старой,
            // чтобы следующие мелкие шаги могли собраться в осмысленный сегмент.
            else -> Unit
        }
    }

    /** Тик 1 Гц: двигает `elapsed` и возвращает снимок для кадра. */
    @Synchronized
    fun onTick(nowMillis: Long): RideMetricsSnapshot {
        if (started && running) {
            elapsedMillis += (nowMillis - lastTickMillis).coerceAtLeast(0L)
            lastTickMillis = nowMillis
        }
        return snapshotLocked(nowMillis)
    }

    /** Чтение без побочных эффектов; удобно для тестов и диагностики. */
    @Synchronized
    fun snapshot(nowMillis: Long = clock.nowMillis()): RideMetricsSnapshot = snapshotLocked(nowMillis)

    private fun snapshotLocked(nowMillis: Long): RideMetricsSnapshot {
        val lastFixAt = lastFixAtMillis
        val fixAge = lastFixAt?.let { (nowMillis - it).coerceAtLeast(0L) }
        val stale = fixAge != null && fixAge > gpsStaleAfterMillis
        val gpsFix = if (stale) TelemetryPayload.GPS_FIX_NONE else lastGpsFix
        val speed = if (lastFixAt == null || stale) 0.0 else currentSpeedMetersPerSecond
        val elapsedNow = elapsedMillis +
            if (started && running) (nowMillis - lastTickMillis).coerceAtLeast(0L) else 0L
        val batteryNow = battery.percent()?.coerceIn(0, 100) ?: UNKNOWN_BATTERY
        val position = if (stale) null else lastPositionFix

        return RideMetricsSnapshot(
            speedMetersPerSecond = speed,
            distanceMeters = distanceMeters.roundToLong().coerceAtLeast(0L),
            elapsedSeconds = elapsedNow / 1_000L,
            sampledAtMillis = nowMillis and WIRE_TIME_MASK,
            batteryPercent = batteryNow,
            gpsFix = gpsFix,
            gpsStale = stale,
            rideRunning = running,
            latitudeE7 = position?.let { (it.latitude * E7).roundToLong().toInt() } ?: 0,
            longitudeE7 = position?.let { (it.longitude * E7).roundToLong().toInt() } ?: 0,
            accuracyDecimeters = position?.let {
                (it.accuracyMeters * DECIMETERS_PER_METER).roundToLong().toInt().coerceIn(0, 255)
            } ?: 0,
            hasPosition = position != null,
        )
    }

    private fun median(values: Collection<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        }
    }

    private fun distanceMetersBetween(first: PositionFix, second: PositionFix): Double {
        val lat1 = Math.toRadians(first.latitude)
        val lat2 = Math.toRadians(second.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(second.longitude - first.longitude)
        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val h = (sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon)
            .coerceIn(0.0, 1.0)
        return 2.0 * EARTH_RADIUS_METERS * asin(sqrt(h))
    }

    private companion object {
        const val MAX_ACCURACY_METERS: Double = 30.0
        const val MIN_SEGMENT_METERS: Double = 2.0
        const val MAX_SEGMENT_METERS: Double = 200.0
        const val SLOW_SPEED_METERS_PER_SECOND: Double = 1_000.0 / 3_600.0
        const val SLOW_AFTER_MILLIS: Long = 5_000L
        const val GPS_STALE_AFTER_MILLIS: Long = 3_000L
        const val SPEED_WINDOW: Int = 3
        const val EARTH_RADIUS_METERS: Double = 6_371_000.0
        const val E7: Double = 10_000_000.0
        const val DECIMETERS_PER_METER: Double = 10.0
        const val WIRE_TIME_MASK: Long = 0xFFFF_FFFFL
        const val UNKNOWN_BATTERY: Int = 255
    }
}
