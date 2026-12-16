package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.LinkIndicator
import com.velocompanion.companion.ride.RailAffordances
import com.velocompanion.companion.ride.RailChip
import com.velocompanion.companion.ride.RailTapTarget
import com.velocompanion.companion.ride.RideActions
import com.velocompanion.companion.ride.RideCopy
import com.velocompanion.companion.ride.StatusRailRules
import com.velocompanion.companion.ride.StatusRailState
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity

/**
 * Полоса статуса: связь и возраст кадра, заряды обоих телефонов, GPS, часы и
 * зарезервированные слоты чипов (E02-REQ-86..100).
 *
 * 32dp в обычном состоянии и 72dp при потере связи: верхний ряд всегда 32dp, под
 * ним 40dp под строку «Связи нет · N с» и кнопку «Минимальный + свой GPS» —
 * кнопка 48dp перекрывает ряд на 4dp сверху и снизу, поэтому часы и чипы не
 * сжимаются (E02-REQ-86, 97).
 *
 * Несовместимые версии объясняются словами вместо зарядов и GPS: в этом
 * состоянии цифры недостоверны (E02-REQ-100).
 *
 * Нажатия принимает одна точка на всю строку, а что именно нажали — решает
 * `StatusRailRules.tapTarget` с учётом зазоров 8dp: только часы, кнопка плеера и
 * чип (E02-REQ-96). Цели, для которых нет обработчика, не рисуются и не
 * принимают нажатий — мёртвых кнопок нет (E02-REQ-134).
 */
@Composable
fun StatusRailBand(
    state: StatusRailState,
    actions: RideActions,
    modifier: Modifier = Modifier,
    highContrast: Boolean = false,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val affordances = StatusRailRules.affordances(state, actions)

    Column(modifier.padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp)) {
        RailRow(
            state = state,
            actions = actions,
            affordances = affordances,
            rowHeightDp = VeloDimens.STATUS_RAIL_DP,
            highContrast = highContrast,
        )
        if (state.expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(VeloDimens.RAIL_ACTION_ROW_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = RideCopy.linkDown(state.frameAgeSeconds ?: 0L),
                    style = type.status,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.weight(1f))
                if (affordances.fallback) {
                    FallbackAction(onClick = actions.onFallbackClick ?: {})
                }
            }
        }
    }
}

@Composable
private fun RailRow(
    state: StatusRailState,
    actions: RideActions,
    affordances: RailAffordances,
    rowHeightDp: Int,
    highContrast: Boolean,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val density = LocalDensity.current
    var rowWidthDp by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeightDp.dp)
            .onSizeChanged { size -> rowWidthDp = with(density) { size.width.toDp().value } }
            .pointerInput(affordances, rowWidthDp) {
                detectTapGestures { offset ->
                    val x = with(density) { offset.x.toDp().value }
                    when (StatusRailRules.tapTarget(affordances, x = x, width = rowWidthDp)) {
                        RailTapTarget.CLOCK -> actions.onClockClick?.invoke()
                        RailTapTarget.PLAYER -> actions.onPlayerClick?.invoke()
                        RailTapTarget.CHIP -> actions.onChipClick?.invoke()
                        RailTapTarget.NONE -> Unit
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp),
    ) {
        LinkDot(state.link)

        // Чип stale стоит рядом с точкой связи; чип пропущенного звонка живёт
        // только в своём слоте слева от часов (E02-REQ-94).
        (state.chip as? RailChip.Stale)?.let { StaleChip(it.seconds, highContrast) }

        Spacer(Modifier.weight(1f))

        val versionText = state.versionText
        if (versionText != null) {
            Text(text = versionText, style = type.status, color = colors.danger)
        } else {
            state.primaryBattery?.let { BatteryLabel(RideCopy.primaryBattery(it), it) }
            state.companionBattery?.let { BatteryLabel(RideCopy.companionBattery(it), it) }
            Text(
                text = "GPS ${StatusRailRules.gpsLabel(state.gps)}",
                style = type.status,
                color = colors.textSecondary,
            )
        }

        // Кнопка плеера 44dp не рисуется, пока нет медиа-конвейера (E02-REQ-93).
        if (affordances.player) {
            PlayerButton(onClick = actions.onPlayerClick ?: {})
        }

        // Слот чипа пропущенного звонка: цель 44dp слева от часов, визуал 28dp и
        // только когда звонок действительно пропущен (E02-REQ-94, 95).
        Box(
            modifier = Modifier
                .width(VeloDimens.TOUCH_TARGET_DP.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            if (state.chip is RailChip.MissedCall) {
                MissedCallChip(onClick = actions.onChipClick)
            }
        }

        Box(
            modifier = Modifier
                .width(VeloDimens.CLOCK_TARGET_DP.dp)
                .fillMaxHeight()
                .semantics {
                    if (affordances.clock) {
                        role = Role.Button
                        onClick(label = RideCopy.TALKBACK_OPEN_SETTINGS) {
                            actions.onClockClick?.invoke()
                            true
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(text = state.clock, style = type.status, color = colors.textSecondary)
        }
    }
}

/** Кнопка резерва: 48dp, перекрывает ряд действия на 4dp сверху и снизу. */
@Composable
private fun FallbackAction(onClick: () -> Unit) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Box(
        modifier = Modifier
            .requiredHeight(VeloDimens.ACTION_DP.dp)
            .width(FALLBACK_BUTTON_WIDTH_DP.dp)
            .clip(RoundedCornerShape(VeloDimens.SPACING_4_DP.dp))
            .border(
                width = VeloDimens.CARD_BORDER_DP.dp,
                color = colors.hairline,
                shape = RoundedCornerShape(VeloDimens.SPACING_4_DP.dp),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = RideCopy.FALLBACK_ACTION,
            style = type.chip,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Точка связи 8dp: зелёная, янтарная или красная (E02-REQ-87). */
@Composable
private fun LinkDot(link: LinkIndicator) {
    val color = Color(StatusRailRules.dotColor(link))
    Box(
        modifier = Modifier
            .size(VeloDimens.LINK_DOT_DP.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/** Чип stale 24dp: рамка stale 45 %, текст 12sp (DESIGN, `stale-chip`). */
@Composable
private fun StaleChip(seconds: Long, highContrast: Boolean) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val shape = RoundedCornerShape(VeloDimens.STALE_CHIP_DP.dp)
    val borderDp = if (highContrast) VeloDimens.LINE_HIGH_CONTRAST_DP else VeloDimens.CARD_BORDER_DP
    Row(
        modifier = Modifier
            .height(VeloDimens.STALE_CHIP_DP.dp)
            .clip(shape)
            .border(
                width = borderDp.dp,
                color = colors.stale.copy(alpha = VeloOpacity.CHIP_BORDER),
                shape = shape,
            )
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = RideCopy.staleChip(seconds),
            style = type.chip,
            color = colors.stale,
        )
    }
}

/** Чип пропущенного звонка: 28dp, рамка 2dp danger, заливка danger 12 % (DESIGN). */
@Composable
private fun MissedCallChip(onClick: (() -> Unit)?) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Box(
        modifier = Modifier
            .size(VeloDimens.CHIP_VISUAL_DP.dp)
            .clip(CircleShape)
            .background(colors.danger.copy(alpha = VeloOpacity.PRESSED))
            .border(
                width = MISSED_CHIP_BORDER_DP.dp,
                color = colors.danger,
                shape = CircleShape,
            )
            .semantics {
                if (onClick != null) {
                    role = Role.Button
                    onClick(label = RideCopy.TALKBACK_MISSED_CALL) {
                        onClick()
                        true
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "!", style = type.status, color = colors.danger)
    }
}

/** Заряд: `P 84`; ниже 15 % — токеном danger (E02-REQ-89, 90). */
@Composable
private fun BatteryLabel(text: String, percent: Int) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Text(
        text = text,
        style = type.status,
        color = if (StatusRailRules.batteryIsDanger(percent)) colors.danger else colors.textSecondary,
    )
}

/** Кнопка плеера 44dp; в этой истории не рисуется (E02-REQ-93). */
@Composable
private fun PlayerButton(onClick: () -> Unit) {
    val colors = LocalVeloColors.current
    Box(
        modifier = Modifier
            .width(VeloDimens.PLAYER_BUTTON_DP.dp)
            .fillMaxHeight()
            .semantics {
                role = Role.Button
                onClick(label = RideCopy.TALKBACK_PLAYER) {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(VeloDimens.LINK_DOT_DP.dp)
                .clip(CircleShape)
                .background(colors.accent),
        )
    }
}

private const val FALLBACK_BUTTON_WIDTH_DP = 208
private const val MISSED_CHIP_BORDER_DP = 2
