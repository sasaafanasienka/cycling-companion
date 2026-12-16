package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.Contrast
import com.velocompanion.companion.ui.theme.VeloPalette
import com.velocompanion.companion.ui.theme.VeloTimings
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Стиль полосы карты по тональности (E02-REQ-114..118, 131).
 *
 * Шов `MapStyle` — то, что получит рендерер `E03`; в `E02` он применяется к
 * заглушке. Тёмная тональность остаётся на `surface-sunken`, светлая берёт
 * светлую подложку и тёмную подпись, а 240ms-кроссфейд (0 при reduce motion)
 * живёт в `MapToneRule`.
 */
class MapStyleTest {

    @Test
    fun `dark is the default and each tone selects its own tokens`() {
        assertEquals(MapTone.Dark, RideSettings().mapTone)
        val dark = MapStyles.forTone(MapTone.Dark)
        val light = MapStyles.forTone(MapTone.Light)

        assertEquals(MapStyles.Dark, dark)
        assertEquals(MapStyles.Light, light)
        assertEquals(VeloPalette.MAP_BG_DARK, dark.background)
        assertEquals(VeloPalette.MAP_BG_LIGHT, light.background)
        assertEquals(VeloPalette.MAP_LABEL_DARK, dark.label)
        assertEquals(VeloPalette.MAP_LABEL_LIGHT, light.label)
        assertEquals(VeloPalette.MAP_ROUTE_DARK, dark.route)
        assertEquals(VeloPalette.MAP_ROUTE_LIGHT, light.route)
        assertEquals(VeloPalette.MAP_PUCK_DARK, dark.puck)
        assertEquals(VeloPalette.MAP_PUCK_LIGHT, light.puck)
        assertNotEquals(dark.background, light.background)
    }

    @Test
    fun `the dark placeholder stays sunken and the light one shows the light map surface`() {
        val dark = MapStyles.Dark
        val light = MapStyles.Light

        assertEquals(VeloPalette.SURFACE_SUNKEN, dark.placeholderFill)
        assertEquals(VeloPalette.TEXT, dark.placeholderTitle)
        assertEquals(VeloPalette.TEXT_SECONDARY, dark.placeholderHint)
        assertEquals(VeloPalette.MAP_BG_LIGHT, light.placeholderFill)
        assertEquals(VeloPalette.MAP_LABEL_LIGHT, light.placeholderTitle)
        assertEquals(VeloPalette.MAP_LABEL_LIGHT, light.placeholderHint)
    }

    @Test
    fun `the placeholder copy stays readable on both placeholder fills`() {
        listOf(MapStyles.Dark, MapStyles.Light).forEach { style ->
            assertTrue(
                Contrast.ratio(style.placeholderTitle, style.placeholderFill) >= Contrast.RIDE_VALUE_FLOOR,
                "${style.tone}: заголовок заглушки ниже 7:1",
            )
            assertTrue(
                Contrast.ratio(style.placeholderHint, style.placeholderFill) >= Contrast.RIDE_VALUE_FLOOR,
                "${style.tone}: подсказка заглушки ниже 7:1",
            )
        }
    }

    @Test
    fun `attribution clears four and a half to one in both map tones`() {
        listOf(MapStyles.Dark, MapStyles.Light).forEach { style ->
            assertTrue(
                Contrast.ratio(style.label, style.background) >= Contrast.ATTRIBUTION_FLOOR,
                "${style.tone}: атрибуция ниже 4.5:1",
            )
            assertTrue(
                Contrast.ratio(style.route, style.background) >= Contrast.ATTRIBUTION_FLOOR,
                "${style.tone}: линия маршрута ниже 4.5:1",
            )
        }
    }

    @Test
    fun `the tone crossfade is 240 ms and instant under reduce motion`() {
        assertEquals(240, VeloTimings.MAP_TONE_SWAP_MS)
        assertEquals(240, MapToneRule.crossfadeMillis(reduceMotion = false))
        assertEquals(0, MapToneRule.crossfadeMillis(reduceMotion = true))
    }
}
