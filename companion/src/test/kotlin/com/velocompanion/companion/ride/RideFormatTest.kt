package com.velocompanion.companion.ride

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Форматы строки метрик и скорости (E02-REQ-76..82, 92, 135).
 *
 * Числа — арабские, единицы — полностью, время — 24 часа: `1:12`, `24,8 км`,
 * `24,8 км/ч`, `0`, `14:32`.
 */
class RideFormatTest {

    @Test
    fun `elapsed time is H MM in 24 hour form`() {
        assertEquals("0:00", RideFormat.elapsed(0))
        assertEquals("0:00", RideFormat.elapsed(59_000))
        assertEquals("1:12", RideFormat.elapsed(minutes(72)))
        assertEquals("10:05", RideFormat.elapsed(hours(10) + minutes(5)))
        assertEquals("0:01", RideFormat.elapsed(60_000))
    }

    @Test
    fun `distance is kilometres with one decimal and full units`() {
        assertEquals("24,8 км", RideFormat.distance(24_800.0))
        assertEquals("0,0 км", RideFormat.distance(0.0))
        assertEquals("1,0 км", RideFormat.distance(1_000.0))
    }

    @Test
    fun `average is kilometres per hour with one decimal`() {
        assertEquals("20,7 км/ч", RideFormat.average(20.666))
        assertEquals("0,0 км/ч", RideFormat.average(0.0))
    }

    @Test
    fun `the average is distance over elapsed`() {
        assertEquals(24.8 / 1.2, RideFormat.averageFrom(24_800.0, minutes(72)), 0.001)
        assertEquals(0.0, RideFormat.averageFrom(0.0, 0), 0.0)
        assertEquals(0.0, RideFormat.averageFrom(null, minutes(1)), 0.0)
        assertEquals(0.0, RideFormat.averageFrom(1_000.0, null), 0.0)
    }

    @Test
    fun `average is marked as derived when the values exist`() {
        val metrics = RideMetrics(elapsedMillis = minutes(72), distanceMeters = 24_800.0)

        assertEquals(20.666, metrics.averageKmh ?: 0.0, 0.001)
        assertNull(RideMetrics().averageKmh, "без значений производной нет")
        assertTrue(RideCopy.TALKBACK_AVERAGE_DERIVED.contains("производная"))
    }

    @Test
    fun `speed has no leading zeros and three digits are not shortened`() {
        assertEquals("0", RideFormat.speed(0))
        assertEquals("7", RideFormat.speed(7))
        assertEquals("37", RideFormat.speed(37))
        assertEquals("104", RideFormat.speed(104))
    }

    @Test
    fun `the clock is 24 hour and pinned to a fixed locale`() {
        assertEquals("14:32", RideFormat.clock(14, 32))
        assertEquals("00:05", RideFormat.clock(0, 5))
        assertEquals("23:59", RideFormat.clock(23, 59))
    }

    @Test
    fun `columns are decided by the screen width, not by the content width`() {
        assertEquals(MetricColumns.Three, MetricColumns.forWidth(360f), "эталон 360dp — три колонки")
        assertEquals(MetricColumns.Three, MetricColumns.forWidth(340f))
        assertEquals(MetricColumns.Two, MetricColumns.forWidth(328f), "контент 328dp — это не экран")
        assertEquals(MetricColumns.Two, MetricColumns.forWidth(320f))
    }

    @Test
    fun `a large system font scale drops the third column`() {
        assertEquals(MetricColumns.Three, MetricColumns.forWidth(360f, fontScale = 1f))
        assertEquals(MetricColumns.Three, MetricColumns.forWidth(360f, fontScale = 1.15f))
        assertEquals(MetricColumns.Two, MetricColumns.forWidth(360f, fontScale = 1.3f))
    }

    @Test
    fun `the metrics labels are the three words of the contract`() {
        assertEquals("ВРЕМЯ", RideCopy.LABEL_TIME)
        assertEquals("ДИСТАНЦИЯ", RideCopy.LABEL_DISTANCE)
        assertEquals("СРЕДНЯЯ", RideCopy.LABEL_AVERAGE)
        assertEquals(12f, com.velocompanion.companion.ui.theme.VeloType.METRIC_LABEL_SP)
        assertEquals(26f, com.velocompanion.companion.ui.theme.VeloType.METRIC_VALUE_SP)
    }

    @Test
    fun `a rail chip never changes the speed stage or hides the metrics`() {
        val state = RideUiState(
            stage = SpeedStage.A,
            rail = StatusRailState(link = LinkIndicator.Live, chip = RailChip.MissedCall),
        )

        assertEquals(SpeedStage.A, state.stage)
        assertEquals(SizeClass.Inline, state.painted.resident.sizeClass, "сцену держат метрики")
    }

    @Test
    fun `before the first frame the metrics are zeros, not dashes`() {
        val zero = RideMetrics.ZERO

        assertEquals("0:00", RideFormat.elapsed(zero.elapsedMillis ?: 0))
        assertEquals("0,0 км", RideFormat.distance(zero.distanceMeters ?: 0.0))
        assertEquals(0.0, zero.averageKmh ?: -1.0, 0.0)
    }

    @Test
    fun `the no-data dash is a dash and not a zero`() {
        assertEquals("—", RideCopy.NO_DATA)
        assertFalse(RideCopy.NO_DATA == RideFormat.speed(0))
    }

    private fun minutes(value: Long): Long = value * 60_000L

    private fun hours(value: Long): Long = value * 3_600_000L
}
