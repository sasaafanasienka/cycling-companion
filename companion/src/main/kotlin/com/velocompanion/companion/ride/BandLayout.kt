package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import kotlin.math.sqrt

/**
 * Высота полос. Карта — ровно `floor(0.30 × contentHeight)` в любом состоянии,
 * включая развёрнутую статус-строку; остальное делится между строкой статуса,
 * полосой скорости, зазором 12dp и центральной сценой (E02-INV-1, E02-REQ-56,
 * 98; E02-AS-3).
 */
data class RideBands(
    val railDp: Int,
    val speedDp: Int,
    val gapDp: Int,
    val stageDp: Int,
    val mapDp: Int,
    /** Высота полосы плеера вместе с её зазором; 0, пока полоски нет (E02-REQ-49). */
    val stripDp: Int = 0,
) {
    val totalDp: Int get() = railDp + speedDp + gapDp + stageDp + mapDp + stripDp
}

/**
 * Арифметика полос — единственное место, где считается высота карты.
 *
 * Эталон 360 × 780dp: 32 + 260 + 242 + 12 + 234 = 780dp, а с развёрнутой
 * строкой 72 + 260 + 202 + 12 + 234 = 780dp: лишние 40dp уходят из центральной
 * сцены, карта остаётся 234dp (E02-REQ-98, 99).
 *
 * Полоска плеера — отдельная полоса 56dp + 12dp над картой: она забирает 68dp у
 * центральной сцены (242 → 174dp), поэтому `E05` не пересчитывает подписи, а
 * только включает видимость (E02-REQ-49, 50).
 */
object BandLayout {

    /** Ширина строки метрик: экран минус поля; только для справки в тестах. */
    fun mapHeightDp(contentHeightDp: Int): Int = contentHeightDp * MAP_PERCENT / 100

    fun bands(
        contentHeightDp: Int,
        geometry: SpeedGeometry = SpeedGeometry.A,
        railExpanded: Boolean = false,
        stripVisible: Boolean = false,
    ): RideBands {
        val rail = if (railExpanded) VeloDimens.STATUS_RAIL_EXPANDED_DP else VeloDimens.STATUS_RAIL_DP
        val speed = SpeedStageRule.bandHeightDp(geometry)
        val map = mapHeightDp(contentHeightDp)
        val strip = if (stripVisible) VeloDimens.MEDIA_STRIP_DP + VeloDimens.MEDIA_STRIP_GAP_DP else 0
        val stage = contentHeightDp - rail - speed - VeloDimens.BAND_GAP_DP - map - strip
        return RideBands(
            railDp = rail,
            speedDp = speed,
            gapDp = VeloDimens.BAND_GAP_DP,
            stageDp = stage,
            mapDp = map,
            stripDp = strip,
        )
    }

    /**
     * Низ строки метрик: 12dp над картой, а с полоской плеера строка поднимается
     * ещё на 68dp и остаётся видимой (E02-REQ-50). Полоса сцены уже укорочена на
     * полоску, поэтому в композиции достаточно 12dp от её низа.
     */
    fun metricsBottomFromTopDp(
        contentHeightDp: Int,
        stripVisible: Boolean = false,
    ): Int {
        val mapTop = contentHeightDp - mapHeightDp(contentHeightDp)
        val raise = if (stripVisible) VeloDimens.METRICS_RAISE_WITH_STRIP_DP else 0
        return mapTop - VeloDimens.METRICS_GAP_ABOVE_MAP_DP - raise
    }

    private const val MAP_PERCENT = 30
}

/**
 * Зоны полосы карты, зарезервированные под точку положения и атрибуцию.
 *
 * Точка — круг радиусом 56dp с центром на 62% высоты полосы; её верх на 89dp
 * ниже `navTop` при 234dp, поэтому карточка с низом на `navTop + 27%` её не
 * задевает (E02-REQ-65, 71; EXPERIENCE, правило 4).
 */
data class MapBandGeometry(
    val bandHeightDp: Int,
    val fadeHeightDp: Int,
    val puckCenterFromTopDp: Float,
    val puckRadiusDp: Int,
    val puckTopDp: Float,
    val attributionInsetDp: Int,
)

object MapBand {

    fun geometry(
        bandHeightDp: Int,
        highContrast: Boolean = false,
    ): MapBandGeometry {
        val fade = if (highContrast) {
            VeloDimens.MAP_FADE_HIGH_CONTRAST_DP
        } else {
            VeloDimens.MAP_FADE_DP
        }
        val center = bandHeightDp * VeloDimens.PUCK_ZONE_CENTER_FRACTION
        return MapBandGeometry(
            bandHeightDp = bandHeightDp,
            fadeHeightDp = fade,
            puckCenterFromTopDp = center,
            puckRadiusDp = VeloDimens.PUCK_ZONE_RADIUS_DP,
            puckTopDp = center - VeloDimens.PUCK_ZONE_RADIUS_DP,
            attributionInsetDp = VeloDimens.MAP_ATTRIBUTION_INSET_DP,
        )
    }

    /**
     * Шаг диагональной штриховки по x для заданной доли площади: линия толщиной
     * `stroke` идёт под 45°, поэтому перпендикулярный шаг — это `stroke / area`,
     * а шаг по x — он же, умноженный на `√2`.
     *
     * Пример: 1dp и 4 % дают ≈17.7dp по x, то есть ровно 4 % заливки, а не
     * «шаг 24dp», который даёт 5.9 %.
     */
    fun hatchStepDp(
        strokeDp: Float = VeloDimens.MAP_HATCH_STROKE_DP.toFloat(),
        area: Float = VeloOpacity.MAP_HATCH_AREA,
    ): Float = if (area <= 0f) 0f else strokeDp / area * sqrt(2f)
}

/**
 * Геометрия полноразмерной карточки (E02-REQ-38..43).
 *
 * Центр карточки — на 48dp ниже центра экрана; низ не опускается ниже
 * `mapTop + floor(0.27 × band)` — проценты связывающие, 64dp остаётся справочным
 * значением эталона (E02-REQ-69, 70). Высота не больше 360dp.
 */
object CardPlacement {

    data class Placement(
        val topDp: Int,
        val heightDp: Int,
        val widthDp: Int,
        val overlapDp: Int,
        val clamped: Boolean,
    )

    fun place(
        contentHeightDp: Int,
        cardHeightDp: Int,
        mapHeightDp: Int = BandLayout.mapHeightDp(contentHeightDp),
    ): Placement {
        val height = cardHeightDp.coerceIn(0, VeloDimens.CARD_MAX_HEIGHT_DP)
        val centre = contentHeightDp / 2 + VeloDimens.CARD_CENTER_OFFSET_DP
        val desiredTop = centre - height / 2
        val overlap = mapHeightDp * VeloDimens.CARD_OVERLAP_PERCENT / 100
        val mapTop = contentHeightDp - mapHeightDp
        val lowestTop = mapTop + overlap - height
        val top = minOf(desiredTop, lowestTop)
        return Placement(
            topDp = top,
            heightDp = height,
            widthDp = VeloDimens.CARD_WIDTH_DP,
            overlapDp = overlap,
            clamped = top != desiredTop,
        )
    }
}
