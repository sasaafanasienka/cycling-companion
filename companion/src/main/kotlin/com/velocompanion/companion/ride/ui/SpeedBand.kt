package com.velocompanion.companion.ride.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.RideCopy
import com.velocompanion.companion.ride.RideFormat
import com.velocompanion.companion.ride.SpeedPlan
import com.velocompanion.companion.ride.SpeedStage
import com.velocompanion.companion.ride.SpeedValue
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloTimings

/**
 * Полоса скорости: цифра и «км/ч», ничего больше (DESIGN, `speed-block`).
 *
 * Блок выключен по нижней кромке полосы: цифра стоит у её низа, единица — по той
 * же базовой линии. Пустого места под цифрами не остаётся, и объявленное
 * выравнивание совпадает с отрисовкой.
 *
 * Ступень меняется скачком за 120ms кроссфейдом непрозрачности, при reduce motion
 * — без движения (E02-REQ-17, 18). Цифра всегда в одну строку: `softWrap = false`
 * и `TextOverflow.Visible`, а не обрезка — подгонка уже подобрала кегль, поэтому
 * многоточие здесь появиться не может (E02-REQ-23, 158).
 *
 * По цифре нельзя нажать (E02-REQ-11): у полосы нет `clickable`.
 */
@Composable
fun SpeedBand(
    speed: SpeedValue,
    plan: SpeedPlan,
    reduceMotion: Boolean,
    stale: Boolean,
    digitStyle: TextStyle,
    unitStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val noData = speed is SpeedValue.NoData
    val digitColor = when {
        noData -> colors.textMuted
        stale -> colors.stale
        else -> colors.text
    }

    Crossfade(
        targetState = plan.stage,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else VeloTimings.STAGE_CROSSFADE_MS),
        label = "speed-stage",
        modifier = modifier,
    ) { stage ->
        val valueStyle = if (stage == plan.stage) digitStyle else nominalStyle(stage)
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = VeloDimens.SPACING_2_DP.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = when (speed) {
                        is SpeedValue.Digits -> RideFormat.speed(speed.kmh)
                        SpeedValue.NoData -> RideCopy.NO_DATA
                    },
                    style = if (noData) type.noDataSpeed else valueStyle,
                    color = digitColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                    modifier = Modifier
                        .alignByBaseline()
                        .semantics {
                            contentDescription = when (speed) {
                                is SpeedValue.Digits -> RideCopy.talkBackSpeed(speed.kmh)
                                SpeedValue.NoData -> RideCopy.TALKBACK_NO_DATA
                            }
                        },
                )
                Text(
                    text = RideCopy.SPEED_UNIT,
                    style = if (stage == plan.stage) unitStyle else nominalUnitStyle(stage),
                    color = colors.accent,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = VeloDimens.SPACING_2_DP.dp),
                )
            }
        }
    }
}

/** Номинальный кегль ступени: им рисуется уходящее значение во время кроссфейда. */
@Composable
private fun nominalStyle(stage: SpeedStage): TextStyle {
    val type = LocalVeloTypography.current
    return if (stage == SpeedStage.B) type.speedCompact else type.speedPrimary
}

@Composable
private fun nominalUnitStyle(stage: SpeedStage): TextStyle {
    val type = LocalVeloTypography.current
    return if (stage == SpeedStage.B) type.speedUnitCompact else type.speedUnit
}
