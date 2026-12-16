package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloPalette
import com.velocompanion.companion.ui.theme.VeloTimings

/**
 * Стиль полосы карты для выбранной тональности (E02-REQ-114, 116, 117).
 *
 * Это тот самый шов, который получит рендерер `E03`: тональность выбирает
 * подложку, подпись, линию маршрута и точку положения, а не тему интерфейса.
 * В `E02` рендерера нет, поэтому шов применяется к заглушке: в тёмной
 * тональности она остаётся на `surface-sunken` (E02-REQ-63), в светлой берёт
 * светлую подложку карты и тёмную подпись — иначе 240ms-кроссфейд стиля нечем
 * было бы показать до `E03`. Копия «Нет карты», 4% штриховка, раствор и
 * зарезервированные зоны при этом не меняются.
 */
data class MapStyle(
    val tone: MapTone,
    val background: Long,
    val label: Long,
    val route: Long,
    val puck: Long,
    val placeholderFill: Long,
    val placeholderTitle: Long,
    val placeholderHint: Long,
)

object MapStyles {

    val Dark: MapStyle = MapStyle(
        tone = MapTone.Dark,
        background = VeloPalette.MAP_BG_DARK,
        label = VeloPalette.MAP_LABEL_DARK,
        route = VeloPalette.MAP_ROUTE_DARK,
        puck = VeloPalette.MAP_PUCK_DARK,
        placeholderFill = VeloPalette.SURFACE_SUNKEN,
        placeholderTitle = VeloPalette.TEXT,
        placeholderHint = VeloPalette.TEXT_SECONDARY,
    )

    val Light: MapStyle = MapStyle(
        tone = MapTone.Light,
        background = VeloPalette.MAP_BG_LIGHT,
        label = VeloPalette.MAP_LABEL_LIGHT,
        route = VeloPalette.MAP_ROUTE_LIGHT,
        puck = VeloPalette.MAP_PUCK_LIGHT,
        placeholderFill = VeloPalette.MAP_BG_LIGHT,
        placeholderTitle = VeloPalette.MAP_LABEL_LIGHT,
        placeholderHint = VeloPalette.MAP_LABEL_LIGHT,
    )

    fun forTone(tone: MapTone): MapStyle = when (tone) {
        MapTone.Dark -> Dark
        MapTone.Light -> Light
    }
}

/** Тайминг смены тональности: 240ms, при reduce motion — мгновенно (E02-REQ-117). */
object MapToneRule {

    fun crossfadeMillis(reduceMotion: Boolean): Int =
        if (reduceMotion) 0 else VeloTimings.MAP_TONE_SWAP_MS
}
