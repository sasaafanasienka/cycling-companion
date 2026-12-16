package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import com.velocompanion.companion.ui.theme.VeloType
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
        railRowCount: Int = if (railExpanded) 1 else 0,
        railHasDegradation: Boolean = false,
    ): RideBands {
        val rows = railRowCount.coerceAtLeast(0)
        val rowHeight = if (rows > 1 || railHasDegradation) {
            VeloDimens.ACTION_DP
        } else {
            VeloDimens.RAIL_ACTION_ROW_DP
        }
        val rail = VeloDimens.STATUS_RAIL_DP + rows * rowHeight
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
 * Прямоугольная зона в координатах полосы карты: отсчёт от её левого верхнего
 * угла, единицы — dp.
 *
 * Одна форма на все зарезервированные места полосы, чтобы «зона точки не
 * пересекается с зоной атрибуции и с текстом заглушки» было арифметикой, а не
 * обещанием (E02-REQ-64, 65; INV-19).
 */
data class BandZone(
    val leftDp: Float,
    val topDp: Float,
    val rightDp: Float,
    val bottomDp: Float,
) {
    val widthDp: Float get() = rightDp - leftDp
    val heightDp: Float get() = bottomDp - topDp

    /** Пересекаются ли зоны: касание краями пересечением не считается. */
    fun intersects(other: BandZone): Boolean =
        leftDp < other.rightDp && other.leftDp < rightDp &&
            topDp < other.bottomDp && other.topDp < bottomDp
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
    val hatchStrokeDp: Float,
    val puckCenterFromTopDp: Float,
    val puckRadiusDp: Int,
    val puckTopDp: Float,
    val attributionInsetDp: Int,
    val attributionWidthDp: Int,
    val attributionHeightDp: Int,
)

object MapBand {

    fun geometry(
        bandHeightDp: Int,
        highContrast: Boolean = false,
    ): MapBandGeometry {
        val center = bandHeightDp * VeloDimens.PUCK_ZONE_CENTER_FRACTION
        return MapBandGeometry(
            bandHeightDp = bandHeightDp,
            fadeHeightDp = fadeHeightDp(highContrast),
            hatchStrokeDp = hatchStrokeDp(highContrast),
            puckCenterFromTopDp = center,
            puckRadiusDp = VeloDimens.PUCK_ZONE_RADIUS_DP,
            puckTopDp = puckTopDp(bandHeightDp),
            attributionInsetDp = VeloDimens.MAP_ATTRIBUTION_INSET_DP,
            attributionWidthDp = VeloDimens.MAP_ATTRIBUTION_WIDTH_DP,
            attributionHeightDp = VeloDimens.MAP_ATTRIBUTION_HEIGHT_DP,
        )
    }

    /**
     * Верх зоны точки: одна формула на геометрию, зону и текст заглушки, иначе
     * три места разошлись бы на dp и круг перестал бы быть кругом
     * (E02-REQ-65).
     */
    fun puckTopDp(bandHeightDp: Int): Float =
        bandHeightDp * VeloDimens.PUCK_ZONE_CENTER_FRACTION - VeloDimens.PUCK_ZONE_RADIUS_DP

    /** Раствор кверху: 48dp, в высоком контрасте 24dp (E02-REQ-59, 60). */
    fun fadeHeightDp(highContrast: Boolean): Int = if (highContrast) {
        VeloDimens.MAP_FADE_HIGH_CONTRAST_DP
    } else {
        VeloDimens.MAP_FADE_DP
    }

    /** Толщина линии штриховки: 1dp, в высоком контрасте 2dp (E02-REQ-60). */
    fun hatchStrokeDp(highContrast: Boolean): Float = if (highContrast) {
        VeloDimens.MAP_HATCH_STROKE_HIGH_CONTRAST_DP.toFloat()
    } else {
        VeloDimens.MAP_HATCH_STROKE_DP.toFloat()
    }

    /**
     * Шаг диагональной штриховки по x для заданной доли площади.
     *
     * Авторитетное утверждение одно: штриховка закрывает [area] площади, и это
     * 4 %. Линия толщиной `stroke` идёт под 45°, поэтому перпендикулярный шаг —
     * `stroke / area`, а шаг по x — он же, умноженный на `√2`. Для 1dp и 4 % это
     * ≈35.4dp по x (2dp в высоком контрасте дают вдвое больший шаг при тех же
     * 4 %); «шаг 24dp» дал бы 5.9 % и не является этой формулой.
     */
    fun hatchStepDp(
        strokeDp: Float = VeloDimens.MAP_HATCH_STROKE_DP.toFloat(),
        area: Float = VeloOpacity.MAP_HATCH_AREA,
    ): Float = if (area <= 0f) 0f else strokeDp / area * sqrt(2f)

    /**
     * Высота блока заглушки при текущем системном масштабе шрифта: две строки
     * (`nav`-кегли из токенов) плюс зазор 8dp между ними.
     *
     * Считается от масштабированного текста, а не от константы 56dp: при 1.3×
     * блок — 70.4dp, и резерв в 56dp оставил бы 1.5dp зазора до зоны точки при
     * полосе 234dp и 0.4dp при 192dp, то есть круг оказался бы занят текстом
     * (E02-REQ-63, 65).
     */
    fun placeholderBlockDp(fontScale: Float): Float =
        (VeloType.MAP_TITLE_LINE_SP + VeloType.MAP_HINT_LINE_SP) * fontScale +
            VeloDimens.SPACING_2_DP

    /** Сколько места есть над зоной точки под текст, за вычетом зазора 8dp. */
    fun placeholderAvailableDp(bandHeightDp: Int): Float =
        (puckTopDp(bandHeightDp) - VeloDimens.SPACING_2_DP).coerceAtLeast(0f)

    /**
     * Во сколько раз ужать блок, чтобы он целиком поместился выше зоны точки.
     *
     * На эталоне и на 640dp при обычном шрифте блок влезает целиком (scale 1);
     * при 1.3× на низком экране места меньше, чем нужно тексту, и блок ужимается
     * целиком, как цифра скорости ужимается до 60sp вместо обрезки (E02-REQ-25,
     * 65): лучше меньший текст, чем текст в зарезервированном круге.
     */
    fun placeholderScale(blockHeightDp: Float, bandHeightDp: Int): Float {
        val available = placeholderAvailableDp(bandHeightDp)
        if (blockHeightDp <= 0f || blockHeightDp <= available) return 1f
        return available / blockHeightDp
    }

    /**
     * Верх текстового блока заглушки: он заканчивается выше зоны точки, чтобы
     * круг радиусом 56dp остался свободным (E02-REQ-65).
     *
     * Блок прижат к зоне точки снизу вверх и не опускается ниже нуля полосы.
     */
    fun placeholderTextTopDp(
        bandHeightDp: Int,
        blockHeightDp: Float = VeloDimens.MAP_TITLE_BLOCK_DP.toFloat(),
    ): Float = (
        puckTopDp(bandHeightDp) -
            VeloDimens.SPACING_2_DP -
            blockHeightDp
        ).coerceAtLeast(0f)

    /** Зона точки положения: круг 56dp вокруг центра на 62% высоты полосы. */
    fun puckZone(bandWidthDp: Float, bandHeightDp: Int): BandZone {
        val centreX = bandWidthDp / 2f
        val radius = VeloDimens.PUCK_ZONE_RADIUS_DP.toFloat()
        val top = puckTopDp(bandHeightDp)
        return BandZone(
            leftDp = centreX - radius,
            topDp = top,
            rightDp = centreX + radius,
            bottomDp = top + radius * 2f,
        )
    }

    /** Зона раствора: верхние 48dp (24dp в высоком контрасте) во всю ширину. */
    fun fadeZone(bandWidthDp: Float, bandHeightDp: Int, highContrast: Boolean): BandZone =
        BandZone(
            leftDp = 0f,
            topDp = 0f,
            rightDp = bandWidthDp,
            bottomDp = fadeHeightDp(highContrast).toFloat(),
        )

    /**
     * Верх зоны атрибуции, dp от верха полосы: `band − navigationBars − 8dp − 14dp`.
     *
     * Одна формула на зону и на запрет налезания ([com.velocompanion.companion.ride.CardOverlap]):
     * иначе карточка могла бы остановиться на dp ниже, чем начинается атрибуция,
     * и зона оказалась бы закрыта (E02-REQ-72).
     */
    fun attributionTopDp(bandHeightDp: Int, navBarInsetDp: Float): Float =
        bandHeightDp - navBarInsetDp -
            VeloDimens.MAP_ATTRIBUTION_INSET_DP -
            VeloDimens.MAP_ATTRIBUTION_HEIGHT_DP

    /**
     * Зона атрибуции: правый нижний угол, 8dp от края и 8dp над навигационной
     * полосой (E02-REQ-64). Текст приходит вместе с картой в `E03`; здесь место.
     */
    fun attributionZone(
        bandWidthDp: Float,
        bandHeightDp: Int,
        navBarInsetDp: Float,
    ): BandZone {
        val inset = VeloDimens.MAP_ATTRIBUTION_INSET_DP.toFloat()
        val top = attributionTopDp(bandHeightDp, navBarInsetDp)
        return BandZone(
            leftDp = bandWidthDp - inset - VeloDimens.MAP_ATTRIBUTION_WIDTH_DP,
            topDp = top,
            rightDp = bandWidthDp - inset,
            bottomDp = top + VeloDimens.MAP_ATTRIBUTION_HEIGHT_DP,
        )
    }

    /** Зона текста заглушки: по центру, с полями 16dp и выше зоны точки. */
    fun placeholderZone(
        bandWidthDp: Float,
        bandHeightDp: Int,
        blockHeightDp: Float = VeloDimens.MAP_TITLE_BLOCK_DP.toFloat(),
    ): BandZone {
        val edge = VeloDimens.SCREEN_EDGE_DP.toFloat()
        val top = placeholderTextTopDp(bandHeightDp, blockHeightDp)
        return BandZone(
            leftDp = edge,
            topDp = top,
            rightDp = bandWidthDp - edge,
            bottomDp = top + blockHeightDp,
        )
    }
}

/**
 * Геометрия полноразмерной карточки (E02-REQ-38..43).
 *
 * Центр карточки — на 48dp ниже центра экрана; высота идёт по содержимому, но не
 * выше 360dp и не выше того, что оставляет свободным предел налезания
 * ([CardOverlap]). Поэтому карточка не съезжает вверх под длинный текст и не
 * растягивается вниз в зону точки: она упирается в бюджет высоты, а лишнее
 * содержимое обрезается внутри неё (E02-REQ-69, 70, 74).
 *
 * Бюджет (центр, предел высоты, предел налезания) живёт в
 * [CardOverlap.budget]; здесь — размещение карточки известной высоты.
 *
 * Проценты связывающие, 64dp — справочное значение эталона, а не второй предел:
 * предел считается только в [CardOverlap] (E02-REQ-70).
 */
object CardPlacement {

    data class Placement(
        val topDp: Int,
        val heightDp: Int,
        val widthDp: Int,
        val centreDp: Int,
        val bottomDp: Int,
        /** Фактическое налезание: сколько полосы карта закрывает в этом размещении. */
        val overlapDp: Int,
        /** Предел для этой полосы: `floor(0.27 × band)`. */
        val limitDp: Int,
        /** `true`, если содержимое хотело больше бюджета и было обрезано. */
        val clamped: Boolean,
    )

    /**
     * Разместить карточку известной высоты: её бюджет — из [CardOverlap], здесь
     * только выбор высоты и верха.
     *
     * Слот этот путь не использует: он измеряет содержимое и ставит его по
     * [CardOverlap.CardBudget]. `place` остаётся правилом для карточки, чья
     * высота известна заранее (например, четыре строки текста), и тем, чем
     * проверяется бюджет (E02-REQ-69, 74).
     */
    fun place(
        contentHeightDp: Int,
        cardHeightDp: Int,
        mapHeightDp: Int = BandLayout.mapHeightDp(contentHeightDp),
        navBarInsetDp: Float = 0f,
    ): Placement {
        val budget = CardOverlap.budget(contentHeightDp, mapHeightDp, navBarInsetDp)
        val wanted = cardHeightDp.coerceAtLeast(0)
        val height = minOf(wanted, budget.maxHeightDp)
        val top = CardOverlap.topDp(contentHeightDp, height)
        return Placement(
            topDp = top,
            heightDp = height,
            widthDp = VeloDimens.CARD_WIDTH_DP,
            centreDp = budget.centreDp,
            bottomDp = top + height,
            overlapDp = CardOverlap.overlapDp(contentHeightDp, height, mapHeightDp),
            limitDp = budget.limitDp,
            clamped = height < wanted,
        )
    }
}
