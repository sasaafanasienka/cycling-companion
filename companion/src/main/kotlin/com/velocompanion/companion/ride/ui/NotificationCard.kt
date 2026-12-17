package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.notifications.NotificationCardIcon
import com.velocompanion.companion.notifications.NotificationCardUi
import com.velocompanion.companion.notifications.NotificationSwipeRule
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import com.velocompanion.companion.ui.theme.VeloTypography

/**
 * The notification card of the center stage (E04-REQ-69..73, 90).
 *
 * It is content only: the E02 slot owns width, entry, exit and the 27% budget.
 * The card shows the cached 16×16 icon (or the sender's first code point, or a
 * bell), the sender on one 30sp line, the 28sp text up to four lines and
 * `+N ещё` when waiting cards exist. There is no app name, arrival time, button
 * or tap action. The swipe is local and applies only to this card; call and
 * missed-call cards never use this composable in s02/s03.
 */
@Composable
fun NotificationCard(
    card: NotificationCardUi,
    highContrast: Boolean,
    onSwipeDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val shape = RoundedCornerShape(VeloDimens.CARD_CORNER_DP.dp)
    val scrim = VeloOpacity.cardScrim(highContrast)
    val borderDp = if (highContrast) VeloDimens.LINE_HIGH_CONTRAST_DP else VeloDimens.CARD_BORDER_DP
    val density = LocalDensity.current
    var dragPx by remember { mutableFloatStateOf(0f) }
    val draggableState = rememberDraggableState { delta -> dragPx += delta }

    Box(
        modifier = modifier
            .width(VeloDimens.CARD_WIDTH_DP.dp)
            .graphicsLayer { translationX = dragPx }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                onDragStopped = { velocity ->
                    val dragDp = dragPx / density.density
                    val velocityDp = velocity / density.density
                    val dismiss = NotificationSwipeRule.dismisses(dragDp, velocityDp)
                    dragPx = 0f
                    if (dismiss) onSwipeDismiss()
                },
            )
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
                width = borderDp.dp,
                color = colors.hairline,
                shape = shape,
            )
            .padding(VeloDimens.CARD_PAD_DP.dp)
            .testTag(NOTIFICATION_CARD_TAG),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NotificationIcon(
                    icon = card.icon,
                    color = colors.text,
                    type = type,
                    modifier = Modifier.size(NOTIFICATION_ICON_DP.dp),
                )
                Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
                Text(
                    text = card.sender,
                    style = type.cardSender,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (card.waiting > 0) {
                    Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
                    Text(
                        text = "+${card.waiting} ещё",
                        style = type.cardMeta,
                        color = colors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.testTag(NOTIFICATION_META_TAG),
                    )
                }
            }
            Spacer(Modifier.height(VeloDimens.SPACING_2_DP.dp))
            Text(
                text = card.text,
                style = type.cardText,
                color = colors.text,
                maxLines = NOTIFICATION_TEXT_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NotificationIcon(
    icon: NotificationCardIcon,
    color: Color,
    type: VeloTypography,
    modifier: Modifier = Modifier,
) {
    when (icon) {
        is NotificationCardIcon.Mask -> Canvas(modifier) { drawMask(icon.bytes, color) }
        is NotificationCardIcon.Glyph -> Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                text = icon.letter,
                style = type.cardGlyph,
                color = color,
                maxLines = 1,
                softWrap = false,
            )
        }
        NotificationCardIcon.Bell -> Canvas(modifier) { drawBell(color) }
    }
}

private fun DrawScope.drawMask(bytes: List<Byte>, color: Color) {
    val cell = size.minDimension / NOTIFICATION_ICON_SIZE
    for (y in 0 until NOTIFICATION_ICON_SIZE) {
        for (x in 0 until NOTIFICATION_ICON_SIZE) {
            val index = y * 2 + x / 8
            val byte = bytes.getOrElse(index) { 0 }.toInt()
            val bit = (byte shr (7 - (x % 8))) and 1
            if (bit == 1) {
                drawRect(
                    color = color,
                    topLeft = Offset(x * cell, y * cell),
                    size = Size(cell, cell),
                )
            }
        }
    }
}

private fun DrawScope.drawBell(color: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.5f, h * 0.12f)
        cubicTo(w * 0.28f, h * 0.12f, w * 0.24f, h * 0.40f, w * 0.24f, h * 0.62f)
        lineTo(w * 0.12f, h * 0.76f)
        lineTo(w * 0.88f, h * 0.76f)
        lineTo(w * 0.76f, h * 0.62f)
        cubicTo(w * 0.76f, h * 0.40f, w * 0.72f, h * 0.12f, w * 0.5f, h * 0.12f)
        close()
    }
    drawPath(path, color)
    drawCircle(color = color, radius = w * 0.07f, center = Offset(w * 0.5f, h * 0.86f))
}

private const val NOTIFICATION_ICON_SIZE: Int = 16
private const val NOTIFICATION_ICON_DP: Int = 36
private const val NOTIFICATION_TEXT_LINES: Int = 4

/** Tags for the emulator bounds/text dumps; visible through `exposeTestTagsAsResourceIds`. */
internal const val NOTIFICATION_CARD_TAG: String = "notification-card"
internal const val NOTIFICATION_META_TAG: String = "notification-meta"
