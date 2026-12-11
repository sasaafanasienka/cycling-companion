package com.velocompanion.companion.ui.theme

import kotlin.math.pow

/**
 * Контраст по WCAG 2.x — арифметика, которой INV-10 проверяется «не на глаз»
 * (DESIGN.md, «Проверка INV-10»): относительная яркость sRGB и отношение
 * `(L1 + 0.05) / (L2 + 0.05)`.
 *
 * Живёт в продуктовом коде, а не только в тесте, потому что дальше его читает
 * высокий контраст (s06): порог 7:1 должен считаться одной и той же формулой.
 */
object Contrast {

    /** Порог INV-10 для значений поездки и приглушённого прочерка. */
    const val RIDE_VALUE_FLOOR: Double = 7.0

    /** Порог атрибуции карты: она не является значением поездки (E02-REQ-131). */
    const val ATTRIBUTION_FLOOR: Double = 4.5

    fun relativeLuminance(argb: Long): Double {
        val red = channel(((argb shr 16) and 0xFF).toDouble() / 255.0)
        val green = channel(((argb shr 8) and 0xFF).toDouble() / 255.0)
        val blue = channel((argb and 0xFF).toDouble() / 255.0)
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    fun ratio(foreground: Long, background: Long): Double {
        val first = relativeLuminance(foreground)
        val second = relativeLuminance(background)
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun channel(value: Double): Double =
        if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
}
