package com.velocompanion.companion.ride.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ui.theme.VeloDimens
import kotlin.math.sin
import kotlin.math.tan

/**
 * Штриховка stale под значением метрики (DESIGN, `stale-mark`): 2dp-полоса,
 * диагональные линии 45° с шагом 8dp и закрашенной частью 4dp.
 *
 * Угол и шаг берутся из токенов [VeloDimens.STALE_HATCH_ANGLE_DEG] и
 * [VeloDimens.STALE_HATCH_PERIOD_DP], поэтому рисунок не расходится с
 * DESIGN.md. Рисуется в `drawWithContent` поверх текста значения, внутри его
 * строки, а не отдельным элементом раскладки: поэтому появление stale не
 * меняет высоту, позицию или кегль ни значения, ни строки метрик (E02-REQ-103,
 * 105, 107).
 */
internal fun DrawScope.drawStaleHatch(color: Color) {
    val rulePx = VeloDimens.STALE_HATCH_RULE_DP.dp.toPx()
    val periodPx = VeloDimens.STALE_HATCH_PERIOD_DP.dp.toPx()
    val paintedPx = VeloDimens.STALE_HATCH_PAINTED_DP.dp.toPx()
    if (size.width <= 0f || size.height <= 0f || rulePx <= 0f || periodPx <= 0f || paintedPx <= 0f) {
        return
    }

    val angleRadians = Math.toRadians(VeloDimens.STALE_HATCH_ANGLE_DEG.toDouble())
    val tanAngle = tan(angleRadians).toFloat()
    val sinAngle = sin(angleRadians).toFloat()
    if (tanAngle <= 0f || sinAngle <= 0f) return

    val stripTop = (size.height - rulePx).coerceAtLeast(0f)
    // Линии идут под углом `STALE_HATCH_ANGLE_DEG`; период задан по нормали к
    // линии, поэтому шаг по горизонтали равен period / sin(angle), а полный
    // горизонтальный ход линии на высоту строки — height / tan(angle).
    val runPx = size.height / tanAngle
    val stepX = periodPx / sinAngle
    clipRect(left = 0f, top = stripTop, right = size.width, bottom = size.height) {
        var startX = -runPx - stepX
        while (startX < size.width + stepX) {
            drawLine(
                color = color,
                start = Offset(startX, size.height),
                end = Offset(startX + runPx, 0f),
                strokeWidth = paintedPx,
            )
            startX += stepX
        }
    }
}
