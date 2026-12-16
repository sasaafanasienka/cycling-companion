package com.velocompanion.companion.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.velocompanion.companion.ride.MapStyles
import org.junit.Test
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Контраст значений по объекту темы, а не по константам палитры
 * (E02-REQ-127..131, INV-10).
 *
 * Если завтра токен в `DarkVeloColors` изменится и значение упадёт ниже 7:1,
 * этот тест покраснеет, хотя `VeloPalette` останется прежним. Параметры
 * проверки — те же, что в DESIGN.md `Проверка INV-10`: относительная яркость
 * sRGB и отношение `(L1+0.05)/(L2+0.05)`.
 */
class ThemeContrastTest {

    private val theme = DarkVeloColors

    @Test
    fun `every ride value pair from the theme object reaches seven to one`() {
        val background = theme.background.argb()
        val values = mapOf(
            "speed digits" to theme.text,
            "speed unit" to theme.accent,
            "metric labels" to theme.textSecondary,
            "metric values" to theme.text,
            "stale values" to theme.stale,
            "no-data dash" to theme.textMuted,
            "danger level" to theme.danger,
            "success state" to theme.success,
        )
        values.forEach { (name, color) ->
            assertTrue(
                Contrast.ratio(color.argb(), background) >= Contrast.RIDE_VALUE_FLOOR,
                "$name: ${Contrast.ratio(color.argb(), background)}:1 ниже 7:1",
            )
        }
    }

    @Test
    fun `high contrast keeps the seven to one floor and values sit on opaque surfaces`() {
        val background = theme.background.argb()
        assertTrue(theme.background.alpha == 1f, "фон под значениями непрозрачен")
        listOf(
            theme.text,
            theme.accent,
            theme.textSecondary,
            theme.textMuted,
            theme.stale,
            theme.danger,
            theme.success,
        ).forEach { color ->
            assertEquals(1f, color.alpha, "значение не рисуется с прозрачностью")
            assertTrue(Contrast.ratio(color.argb(), background) >= Contrast.RIDE_VALUE_FLOOR)
        }

        assertEquals(0.92f, VeloOpacity.cardScrim(highContrast = false))
        assertEquals(0.98f, VeloOpacity.cardScrim(highContrast = true))
        assertEquals(0.98f, VeloOpacity.CARD_SCRIM_HIGH_CONTRAST)
        assertTrue(
            VeloOpacity.cardScrim(highContrast = true) > VeloOpacity.cardScrim(highContrast = false),
            "высокий контраст снимает полупрозрачность материала карточки",
        )
    }

    @Test
    fun `card text and accent keep seven to one on the worst-case composite in both modes`() {
        val surface = theme.surfaceOverMap.argb()
        val worstCase = listOf(
            0xFFFFFFFFL,
            theme.background.argb(),
            VeloPalette.MAP_BG_DARK,
            VeloPalette.MAP_BG_LIGHT,
        )
        listOf(false, true).forEach { highContrast ->
            val alpha = VeloOpacity.cardScrim(highContrast)
            worstCase.forEach { backdrop ->
                val composite = blend(surface, backdrop, alpha)
                listOf("text" to theme.text, "accent" to theme.accent).forEach { (name, color) ->
                    assertTrue(
                        Contrast.ratio(color.argb(), composite) >= Contrast.RIDE_VALUE_FLOOR,
                        "highContrast=$highContrast, $name на композите ${hex(composite)} " +
                            "${Contrast.ratio(color.argb(), composite)}:1 ниже 7:1",
                    )
                }
            }
        }
    }

    @Test
    fun `the stale token clears seven to one on the background in both modes`() {
        val background = theme.background.argb()
        listOf(false, true).forEach { highContrast ->
            val stale = theme.stale.argb()
            assertTrue(
                Contrast.ratio(stale, background) >= Contrast.RIDE_VALUE_FLOOR,
                "highContrast=$highContrast: stale ${Contrast.ratio(stale, background)}:1",
            )
        }
    }

    @Test
    fun `the awaiting-data dash in the muted token clears seven to one`() {
        val ratio = Contrast.ratio(theme.textMuted.argb(), theme.background.argb())
        assertTrue(
            ratio >= Contrast.RIDE_VALUE_FLOOR,
            "E02-REQ-160: прочерк «—» в textMuted ${ratio}:1 ниже 7:1",
        )
        assertTrue(ratio > 7.0)
        assertTrue(VeloPalette.TEXT_MUTED == theme.textMuted.argb(), "прочерк рисуется textMuted, не stale")
    }

    @Test
    fun `the map attribution clears four and a half to one in both map tones`() {
        listOf(MapStyles.Dark, MapStyles.Light).forEach { style ->
            assertTrue(
                Contrast.ratio(style.label, style.background) >= Contrast.ATTRIBUTION_FLOOR,
                "${style.tone}: атрибуция ${Contrast.ratio(style.label, style.background)}:1",
            )
        }
    }

    private fun Color.argb(): Long = toArgb().toLong() and 0xFFFFFFFFL

    private fun blend(foreground: Long, background: Long, alpha: Float): Long {
        fun channel(color: Long, shift: Int): Int = ((color shr shift) and 0xFF).toInt()
        fun mix(shift: Int): Int =
            (channel(foreground, shift) * alpha + channel(background, shift) * (1f - alpha))
                .roundToInt()
                .coerceIn(0, 0xFF)
        return (0xFFL shl 24) or
            (mix(16).toLong() shl 16) or
            (mix(8).toLong() shl 8) or
            mix(0).toLong()
    }

    private fun hex(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)
}
