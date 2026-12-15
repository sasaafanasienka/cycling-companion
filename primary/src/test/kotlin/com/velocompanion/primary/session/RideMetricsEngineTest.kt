package com.velocompanion.primary.session

import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.payload.TelemetryPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Движок метрик `primary` на JVM (ADR-007, E01-REQ-63..69).
 *
 * Проверяются правила, которые нельзя увидеть без двух телефонов: нет фикса —
 * скорость 0 и дистанция стоит; плохая точность и телепорт не попадают в
 * метры; мёртвая зона стоянки не накапливает дрейф; elapsed идёт по монотонным
 * часам. Время и позиция инъектированы, Android в тесте нет.
 */
class RideMetricsEngineTest {

    @Test
    fun `without a GPS fix speed stays zero and distance does not grow`() {
        val source = FakePositionSource()
        val engine = engine(source)
        engine.start(0L)

        val first = engine.onTick(1_000L)
        val second = engine.onTick(2_000L)
        val third = engine.onTick(3_000L)

        assertEquals(0.0, first.speedMetersPerSecond)
        assertEquals(0.0, second.speedMetersPerSecond)
        assertEquals(0.0, third.speedMetersPerSecond)
        assertEquals(0L, first.distanceMeters)
        assertEquals(0L, second.distanceMeters)
        assertEquals(0L, third.distanceMeters)
        assertEquals(TelemetryPayload.GPS_FIX_NONE, third.gpsFix)
        assertFalse(third.hasPosition)
        // Время сессии идёт, даже пока фикса нет.
        assertEquals(3L, third.elapsedSeconds)
        assertEquals(1, source.started)
    }

    @Test
    fun `a fix with speed brings speed and distance from the primary`() {
        val source = FakePositionSource()
        val engine = engine(source)
        engine.start(0L)

        source.emit(fix(lat = 55.7500, lon = 37.6100, speed = 5.0, sampledAt = 1_000L))
        val first = engine.onTick(1_000L)
        assertEquals(5.0, first.speedMetersPerSecond)
        assertEquals(0L, first.distanceMeters)
        assertEquals(TelemetryPayload.GPS_FIX_3D, first.gpsFix)
        assertTrue(first.hasPosition)

        source.emit(fix(lat = 55.7501, lon = 37.6100, speed = 5.0, sampledAt = 2_000L))
        val second = engine.onTick(2_000L)
        assertEquals(5.0, second.speedMetersPerSecond)
        assertEquals(11L, second.distanceMeters)
    }

    @Test
    fun `a fix more accurate than thirty metres is ignored`() {
        val source = FakePositionSource()
        val engine = engine(source)
        engine.start(0L)

        source.emit(
            fix(
                lat = 55.7500,
                lon = 37.6100,
                speed = 8.0,
                sampledAt = 1_000L,
                accuracy = 31.0,
            ),
        )
        val snapshot = engine.onTick(1_000L)

        assertEquals(0.0, snapshot.speedMetersPerSecond)
        assertEquals(0L, snapshot.distanceMeters)
        assertEquals(TelemetryPayload.GPS_FIX_NONE, snapshot.gpsFix)
    }

    @Test
    fun `a five kilometre teleport is rejected`() {
        val source = FakePositionSource()
        val engine = engine(source)
        engine.start(0L)

        source.emit(fix(lat = 55.7500, lon = 37.6100, speed = 5.0, sampledAt = 1_000L))
        engine.onTick(1_000L)
        source.emit(fix(lat = 55.7950, lon = 37.6100, speed = 5.0, sampledAt = 2_000L))
        val snapshot = engine.onTick(2_000L)

        assertEquals(0L, snapshot.distanceMeters, "телепорт не должен становиться километрами")
    }

    @Test
    fun `drifting below one kilometre per hour for more than five seconds adds no distance`() {
        val source = FakePositionSource()
        val engine = engine(source)
        engine.start(0L)

        // ~1.1 m на 0.00001° широты; фиксы каждую секунду, скорость 0.2 м/с.
        var lat = 55.7500
        source.emit(fix(lat = lat, lon = 37.6100, speed = 0.2, sampledAt = 1_000L))
        engine.onTick(1_000L)
        for (second in 2..6) {
            lat += 0.00001
            source.emit(fix(lat = lat, lon = 37.6100, speed = 0.2, sampledAt = second * 1_000L))
            engine.onTick(second * 1_000L)
        }
        val frozen = engine.onTick(6_000L).distanceMeters

        for (second in 7..12) {
            lat += 0.00001
            source.emit(fix(lat = lat, lon = 37.6100, speed = 0.2, sampledAt = second * 1_000L))
            engine.onTick(second * 1_000L)
        }

        val snapshot = engine.onTick(12_000L)
        assertEquals(
            frozen,
            snapshot.distanceMeters,
            "дрейф на стоянке после пяти секунд не накапливается",
        )
    }

    @Test
    fun `a stale fix zeroes speed and clears the gps state but keeps distance`() {
        val source = FakePositionSource()
        val engine = engine(source)
        engine.start(0L)

        source.emit(fix(lat = 55.7500, lon = 37.6100, speed = 5.0, sampledAt = 1_000L))
        engine.onTick(1_000L)
        source.emit(fix(lat = 55.7501, lon = 37.6100, speed = 5.0, sampledAt = 2_000L))
        val fresh = engine.onTick(2_000L)
        assertEquals(11L, fresh.distanceMeters)

        val stale = engine.onTick(6_000L)
        assertEquals(0.0, stale.speedMetersPerSecond)
        assertEquals(TelemetryPayload.GPS_FIX_NONE, stale.gpsFix)
        assertTrue(stale.gpsStale)
        assertFalse(stale.hasPosition)
        assertEquals(11L, stale.distanceMeters)
    }

    private fun engine(source: FakePositionSource): RideMetricsEngine =
        RideMetricsEngine(
            clock = MonotonicClock { 0L },
            positionSource = source,
            battery = BatterySource { 84 },
        )

    private fun fix(
        lat: Double,
        lon: Double,
        speed: Double?,
        sampledAt: Long,
        accuracy: Double = 5.0,
    ): PositionFix = PositionFix(
        latitude = lat,
        longitude = lon,
        speedMetersPerSecond = speed,
        accuracyMeters = accuracy,
        sampledAtMillis = sampledAt,
        gpsFix = TelemetryPayload.GPS_FIX_3D,
    )

    private class FakePositionSource : PositionSource {

        var started: Int = 0
        private var sink: ((PositionFix) -> Unit)? = null

        override fun start(sink: (PositionFix) -> Unit) {
            started++
            this.sink = sink
        }

        override fun stop() {
            sink = null
        }

        fun emit(fix: PositionFix) {
            sink?.invoke(fix)
        }
    }
}
