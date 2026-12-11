package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.MapBand
import com.velocompanion.companion.ride.MapBandState
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens

/**
 * Полоса карты до `E03`: честная заглушка вместо пустоты и вместо спиннера.
 *
 * Подложка `surface-sunken`, диагональная штриховка на 4 % площади, «Нет карты»
 * 24sp и «Тетеринг на основном телефоне» 16sp вторичным (E02-REQ-62, 63). Верхние
 * 48dp растворяются в фоне линейным градиентом — в высоком контрасте 24dp
 * (E02-REQ-59, 60). Спиннера нет вовсе: полоса либо показывает явное состояние,
 * либо карту (E02-REQ-66).
 *
 * Зоны точки положения и атрибуции зарезервированы и посчитаны [MapBand.geometry]:
 * текст заглушки уходит выше круга радиусом 56dp, чтобы не занимать его, а
 * атрибуция отсчитывается от верха навигационной полосы, а не от низа экрана
 * (E02-REQ-64, 65, 71).
 */
@Composable
fun MapBandPlaceholder(
    state: MapBandState,
    bandHeightDp: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val density = LocalDensity.current
    val geometry = MapBand.geometry(bandHeightDp)
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier.background(colors.surfaceSunken),
    ) {
        Hatch()

        // Растворение кверху: красится в цвет фона, поэтому работает и на тёмной,
        // и на светлой карте. Рисуется до текста, чтобы он не выцветал.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(geometry.fadeHeightDp.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.background, Color.Transparent),
                    ),
                ),
        )

        if (state.placeholder) {
            // Низ текстового блока не заходит в зарезервированную зону точки.
            val textTopDp = with(density) {
                (geometry.puckTopDp - VeloDimens.MAP_TITLE_BLOCK_DP - VeloDimens.SPACING_2_DP)
                    .coerceAtLeast(VeloDimens.SPACING_2_DP.toFloat())
                    .dp
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(
                        start = VeloDimens.SCREEN_EDGE_DP.dp,
                        end = VeloDimens.SCREEN_EDGE_DP.dp,
                        top = textTopDp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = state.title,
                    style = type.mapTitle,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(VeloDimens.SPACING_2_DP.dp))
                Text(
                    text = state.hint,
                    style = type.mapHint,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Зарезервированная зона атрибуции: правый нижний угол над жестовой
        // полосой. Текст приходит вместе с картой в E03.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = geometry.attributionInsetDp.dp,
                    bottom = navBarInset + geometry.attributionInsetDp.dp,
                )
                .width(ATTRIBUTION_WIDTH_DP.dp)
                .height(ATTRIBUTION_HEIGHT_DP.dp),
        )
    }
}

/**
 * Штриховка 4 % площади: линия 1dp через шаг, посчитанный от доли площади, а не
 * «на глаз». Шаг задаёт [MapBand.hatchStepDp], поэтому токен управляет
 * рисованием, и тест проверяет ту же арифметику.
 */
@Composable
private fun Hatch() {
    val colors = LocalVeloColors.current
    Canvas(modifier = Modifier.fillMaxSize()) {
        val step = MapBand.hatchStepDp().dp.toPx()
        val stroke = VeloDimens.MAP_HATCH_STROKE_DP.dp.toPx()
        if (step <= 0f) return@Canvas
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(
                color = colors.hairline,
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = stroke,
            )
            x += step
        }
    }
}

private const val ATTRIBUTION_WIDTH_DP = 96
private const val ATTRIBUTION_HEIGHT_DP = 14
