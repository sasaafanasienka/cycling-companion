package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.notifications.CallCardUi
import com.velocompanion.companion.notifications.MissedCallCardUi
import com.velocompanion.companion.ride.RideCopy
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity

/**
 * The call card of the center stage (E04-REQ-101, 103, 120, DESIGN.md
 * `call-card`): 328×196dp, 2dp danger border, «ЗВОНОК», the caller at 32sp and
 * «на основном телефоне» at 20sp secondary. It has no action controls, no
 * timing and takes no pointer gesture. The E02 slot owns its width,
 * entry, exit and the 27% budget.
 */
@Composable
fun CallCard(
    card: CallCardUi,
    highContrast: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    DangerCard(
        highContrast = highContrast,
        modifier = modifier.testTag(CALL_CARD_TAG),
    ) {
        Text(
            text = RideCopy.CALL_LABEL,
            style = type.cardMeta,
            color = colors.danger,
            maxLines = 1,
        )
        Spacer(Modifier.height(CALL_LABEL_GAP_DP.dp))
        Text(
            text = card.sender,
            style = type.caller,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(CALL_SUBLINE_GAP_DP.dp))
        Text(
            text = RideCopy.CALL_ON_PRIMARY,
            style = type.callSubline,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The missed-call card (E04-REQ-102, 103): the same 328×196dp and danger
 * border, the label «ПРОПУЩЕННЫЙ ЗВОНОК» and the sender. E04-REQ-102 lists only
 * those two texts, so the call subline is call-only. No action control, no
 * timing, no swipe.
 */
@Composable
fun MissedCallCard(
    card: MissedCallCardUi,
    highContrast: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    DangerCard(
        highContrast = highContrast,
        modifier = modifier.testTag(MISSED_CALL_CARD_TAG),
    ) {
        Text(
            text = RideCopy.MISSED_CALL_LABEL,
            style = type.cardMeta,
            color = colors.danger,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(CALL_LABEL_GAP_DP.dp))
        Text(
            text = card.sender,
            style = type.caller,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The shared danger card material: content only, no action modifier. */
@Composable
private fun DangerCard(
    highContrast: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalVeloColors.current
    val shape = RoundedCornerShape(VeloDimens.CARD_CORNER_DP.dp)
    val scrim = VeloOpacity.cardScrim(highContrast)
    Box(
        modifier = modifier
            .width(VeloDimens.CARD_WIDTH_DP.dp)
            .height(VeloDimens.CALL_CARD_HEIGHT_DP.dp)
            .shadow(
                elevation = VeloDimens.CARD_SHADOW_ELEVATION_DP.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
                spotColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
            )
            .background(
                color = colors.surfaceOverMap.copy(alpha = scrim),
                shape = shape,
            )
            .border(
                width = VeloDimens.CALL_CARD_BORDER_DP.dp,
                color = colors.danger,
                shape = shape,
            )
            .padding(VeloDimens.CARD_PAD_DP.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            content = content,
        )
    }
}

private const val CALL_LABEL_GAP_DP = 10
private const val CALL_SUBLINE_GAP_DP = 6

/** Tags for the emulator bounds/text dumps; visible through `exposeTestTagsAsResourceIds`. */
internal const val CALL_CARD_TAG: String = "call-card"
internal const val MISSED_CALL_CARD_TAG: String = "missed-call-card"
