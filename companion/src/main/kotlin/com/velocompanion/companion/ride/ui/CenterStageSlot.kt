package com.velocompanion.companion.ride.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.MetricColumns
import com.velocompanion.companion.ride.Resident
import com.velocompanion.companion.ride.RideUiState
import com.velocompanion.companion.ride.StageContent
import com.velocompanion.companion.ride.StagePhase
import com.velocompanion.companion.ride.StagePresentation
import com.velocompanion.companion.ride.StageSlotRule
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity

/**
 * Центральная сцена — слот с одним жильцом (INV-18, E02-REQ-27, 37).
 *
 * Рисуется от [StagePhase], а не от флагов: пока идёт выход, виден проигравший и
 * он гаснет свои 180ms (120ms у звонка); после выхода входит победитель за
 * 120ms с подъёмом 8dp. Поэтому смена жильца — это последовательный кроссфейд
 * 180 + 120ms, а не мгновенная подмена: сцена ни одного кадра не остаётся без
 * жильца (E02-REQ-33, 34, 37).
 *
 * Метрики стоят внизу сцены, в 12dp над полосой карты; карточка центрируется на
 * 48dp ниже центра экрана и может налезать на карту не глубже 27% её высоты —
 * её верх уже посчитан `CardPlacement`, здесь только смещение внутри полосы.
 *
 * Слот владеет размером, входом, выходом и возвратом, но не содержимым карточки:
 * его приносит вид через [cardContent], поэтому `E04` и `E05` добавляют карточку,
 * не трогая ни эту функцию, ни геометрию (E02-REQ-47, 48, 54). По умолчанию
 * рисуется каркас `E02-AS-2`, чтобы слот оставался проверяемым сам по себе.
 */
@Composable
fun CenterStageSlot(
    state: RideUiState,
    cardTopOffsetDp: Int,
    screenWidthDp: Float,
    fontScale: Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    cardContent: @Composable (Resident) -> Unit = { CenterCardStub() },
) {
    val phase = state.phase
    val progress = remember { Animatable(1f) }

    LaunchedEffect(phase) {
        when (phase) {
            is StagePhase.Exiting -> {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) 0 else StagePresentation.exitMillis(phase),
                        easing = LinearEasing,
                    ),
                )
            }

            is StagePhase.Entering -> {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) 0 else StagePresentation.enterMillis(phase),
                        easing = LinearEasing,
                    ),
                )
            }

            is StagePhase.Steady -> progress.snapTo(1f)
        }
    }

    val painted = StagePresentation.painted(phase, progress.value)

    Box(modifier = modifier.alpha(painted.alpha)) {
        when (StageSlotRule.content(painted.resident)) {
            StageContent.Metrics -> MetricsRow(
                metrics = state.metrics,
                columns = MetricColumns.forWidth(screenWidthDp, fontScale),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp)
                    .padding(bottom = VeloDimens.METRICS_GAP_ABOVE_MAP_DP.dp),
            )

            // Размещение и подъём — забота слота, содержимое — забота вида.
            StageContent.Card -> Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (cardTopOffsetDp + painted.riseDp).dp),
            ) {
                cardContent(painted.resident)
            }
        }
    }
}

/**
 * Каркас полноразмерной карточки — только для проверки слота (E02-AS-2): 328dp,
 * радиус 28dp, `surface-over-map` α 0.92, рамка 1dp hairline, тень 0 8dp 24dp
 * 45 % чёрного (E02-REQ-38..43).
 *
 * Содержимое карточек приходит в `E04` и `E05` через тот же запрос жильца; здесь
 * карточка пустая намеренно — она доказывает геометрию и материал, а не текст,
 * которого в этой истории нет. Вход и подъём ведёт сцена, поэтому у карточки нет
 * своей анимации: одно движение, один набор чисел.
 */
@Composable
fun CenterCardStub(
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val shape = RoundedCornerShape(VeloDimens.CARD_CORNER_DP.dp)

    Box(
        modifier = modifier
            .width(VeloDimens.CARD_WIDTH_DP.dp)
            .height(VeloDimens.CARD_STUB_HEIGHT_DP.dp)
            .shadow(
                elevation = VeloDimens.CARD_SHADOW_ELEVATION_DP.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
                spotColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
            )
            .background(
                color = colors.surfaceOverMap.copy(alpha = VeloOpacity.CARD_SCRIM),
                shape = shape,
            )
            .border(
                width = VeloDimens.CARD_BORDER_DP.dp,
                color = colors.hairline,
                shape = shape,
            )
            .padding(VeloDimens.CARD_PAD_DP.dp)
            .semantics { contentDescription = CARD_STUB_DESCRIPTION },
    )
}

private const val CARD_STUB_DESCRIPTION = "Тестовая карточка центральной сцены"
