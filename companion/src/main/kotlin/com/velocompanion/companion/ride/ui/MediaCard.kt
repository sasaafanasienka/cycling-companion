package com.velocompanion.companion.ride.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.media.MediaCardUi
import com.velocompanion.companion.media.MediaMotion
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import com.velocompanion.companion.ui.theme.VeloTimings

/**
 * Full media card of the center stage (E05-REQ-17..20, 22, 30, 31, 41..46).
 *
 * Content only: the E02 slot owns width, entry, exit and the 27% budget. The
 * card is 328×196dp, has the player name, one-line title and artist, and three
 * 64dp transport buttons with 12dp gaps. Previous/play-pause/next are the only
 * commands; the middle glyph reflects the session state and always stays active
 * for a real session (unknown track included). The no-player and pending states
 * disable the buttons and show «Применяется» while a command awaits its ack.
 */
@Composable
fun MediaCard(
    card: MediaCardUi,
    highContrast: Boolean,
    onCommand: (MediaRemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val shape = RoundedCornerShape(VeloDimens.CARD_CORNER_DP.dp)
    val scrim = VeloOpacity.cardScrim(highContrast)
    val borderDp = if (highContrast) VeloDimens.LINE_HIGH_CONTRAST_DP else VeloDimens.CARD_BORDER_DP
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(VeloDimens.CARD_WIDTH_DP.dp)
            .height(VeloDimens.MEDIA_CARD_HEIGHT_DP.dp)
            .shadow(
                elevation = VeloDimens.CARD_SHADOW_ELEVATION_DP.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
                spotColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
            )
            .background(color = colors.surfaceOverMap.copy(alpha = scrim), shape = shape)
            .border(width = borderDp.dp, color = colors.hairline, shape = shape)
            // Any tap on the card body restarts its 8 s dwell (E05-REQ-52);
            // the transport buttons are separate targets and reset it through
            // the command path.
            .clickable(
                enabled = onTap != null,
                interactionSource = cardInteraction,
                indication = null,
            ) { onTap?.invoke() }
            .padding(VeloDimens.CARD_PAD_DP.dp)
            .testTag(MEDIA_CARD_TAG),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MediaFadeText(
                    text = card.player,
                    style = type.trackPlayer,
                    color = colors.textSecondary,
                    maxLines = 1,
                    tag = MEDIA_PLAYER_TAG,
                    modifier = Modifier.weight(1f),
                )
                PendingLabel(card.pendingLabel)
            }
            Spacer(Modifier.height(2.dp))
            MediaFadeText(
                text = card.title,
                style = type.trackTitle,
                color = colors.text,
                maxLines = 1,
                tag = MEDIA_TITLE_TAG,
            )
            MediaFadeText(
                text = card.artist,
                style = if (card.noActivePlayer) type.status else type.trackArtist,
                color = colors.textSecondary,
                maxLines = if (card.noActivePlayer) 2 else 1,
                tag = MEDIA_ARTIST_TAG,
            )
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(VeloDimens.MEDIA_BUTTON_GAP_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportButton(
                    icon = TransportIcon.Previous,
                    description = "Предыдущий трек",
                    tag = MEDIA_PREVIOUS_TAG,
                    enabled = card.buttonsEnabled,
                    onClick = { onCommand(MediaRemoteCommand.PREVIOUS) },
                )
                TransportButton(
                    icon = if (card.playing) TransportIcon.Pause else TransportIcon.Play,
                    description = if (card.playing) "Пауза" else "Воспроизведение",
                    tag = MEDIA_PLAY_PAUSE_TAG,
                    enabled = card.buttonsEnabled,
                    onClick = {
                        onCommand(
                            if (card.playing) MediaRemoteCommand.PAUSE else MediaRemoteCommand.PLAY,
                        )
                    },
                )
                TransportButton(
                    icon = TransportIcon.Next,
                    description = "Следующий трек",
                    tag = MEDIA_NEXT_TAG,
                    enabled = card.buttonsEnabled,
                    onClick = { onCommand(MediaRemoteCommand.NEXT) },
                )
            }
        }
    }
}

/**
 * One in-place animated line of media text (E05-REQ-105): the old and the new
 * value crossfade inside the same composable, so the surface is never hidden
 * or recreated. The duration is the short media token, zero under reduce motion.
 */
@Composable
private fun MediaFadeText(
    text: String,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val fadeMs = MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion)
    Crossfade(
        targetState = text,
        animationSpec = tween(durationMillis = fadeMs),
        label = "media-$tag",
        modifier = modifier,
    ) { value ->
        Text(
            text = value,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(tag),
        )
    }
}

/** The in-place «Применяется» label next to the player name (E05-REQ-105). */
@Composable
private fun PendingLabel(label: String?) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val reduceMotion = rememberReduceMotion()
    val fadeMs = MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion)
    Crossfade(
        targetState = label,
        animationSpec = tween(durationMillis = fadeMs),
        label = "media-pending-label",
    ) { value ->
        if (value != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
                Text(
                    text = value,
                    style = type.chip,
                    color = colors.accent,
                    maxLines = 1,
                    modifier = Modifier.testTag(MEDIA_PENDING_TAG),
                )
            }
        }
    }
}

@Composable
internal fun TransportButton(
    icon: TransportIcon,
    description: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp = VeloDimens.MEDIA_BUTTON_DP.dp,
) {
    val colors = LocalVeloColors.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = rememberReduceMotion()
    val glyphFadeMs = MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion)
    val shape = RoundedCornerShape(VeloDimens.MEDIA_BUTTON_RADIUS_DP.dp)

    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(colors.surface, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .semantics {
                role = Role.Button
                contentDescription = description
                // Explicit for accessibility: pending/no-player must read as
                // disabled even when the glyph colour is the only visual cue.
                if (!enabled) disabled()
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        if (pressed) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(colors.accent.copy(alpha = VeloOpacity.PRESSED), shape),
            )
        }
        AnimatedTransportGlyph(
            icon = icon,
            color = if (enabled) colors.accent else colors.textMuted,
            reduceMotion = reduceMotion,
            modifier = Modifier.size(VeloDimens.MEDIA_GLYPH_DP.dp),
        )
    }
}

/**
 * In-place play/pause glyph switch (E05-REQ-105). A plain [Crossfade] inside
 * the button's merged semantics node hides the button's role and description
 * from accessibility, so the two glyphs are crossfaded manually on one canvas
 * box; the button semantics stay untouched.
 */
@Composable
private fun AnimatedTransportGlyph(
    icon: TransportIcon,
    color: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val fadeMs = MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion)
    var current by remember { mutableStateOf(icon) }
    var previous by remember { mutableStateOf(icon) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(icon) {
        if (icon != current) {
            previous = current
            current = icon
            if (fadeMs == 0) {
                progress.snapTo(1f)
            } else {
                progress.snapTo(0f)
                progress.animateTo(1f, tween(durationMillis = fadeMs, easing = LinearEasing))
            }
        }
    }
    Box(modifier) {
        val fraction = progress.value
        if (fraction < 1f) {
            TransportGlyph(
                icon = previous,
                color = color.copy(alpha = color.alpha * (1f - fraction)),
                modifier = Modifier.matchParentSize(),
            )
        }
        TransportGlyph(
            icon = current,
            color = color.copy(alpha = color.alpha * fraction),
            modifier = Modifier.matchParentSize(),
        )
    }
}

internal enum class TransportIcon {
    Previous,
    Play,
    Pause,
    Next,
}

@Composable
private fun TransportGlyph(
    icon: TransportIcon,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        when (icon) {
            TransportIcon.Play -> drawPlay(color)
            TransportIcon.Pause -> drawPause(color)
            TransportIcon.Previous -> drawPrevious(color)
            TransportIcon.Next -> drawNext(color)
        }
    }
}

private fun DrawScope.drawPlay(color: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.28f, size.height * 0.16f)
        lineTo(size.width * 0.84f, size.height * 0.5f)
        lineTo(size.width * 0.28f, size.height * 0.84f)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawPause(color: Color) {
    val barWidth = size.width * 0.16f
    drawRect(
        color = color,
        topLeft = Offset(size.width * 0.3f, size.height * 0.18f),
        size = Size(barWidth, size.height * 0.64f),
    )
    drawRect(
        color = color,
        topLeft = Offset(size.width * 0.54f, size.height * 0.18f),
        size = Size(barWidth, size.height * 0.64f),
    )
}

private fun DrawScope.drawPrevious(color: Color) {
    drawRect(
        color = color,
        topLeft = Offset(size.width * 0.18f, size.height * 0.18f),
        size = Size(size.width * 0.12f, size.height * 0.64f),
    )
    val path = Path().apply {
        moveTo(size.width * 0.82f, size.height * 0.16f)
        lineTo(size.width * 0.36f, size.height * 0.5f)
        lineTo(size.width * 0.82f, size.height * 0.84f)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawNext(color: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.18f, size.height * 0.16f)
        lineTo(size.width * 0.64f, size.height * 0.5f)
        lineTo(size.width * 0.18f, size.height * 0.84f)
        close()
    }
    drawPath(path, color)
    drawRect(
        color = color,
        topLeft = Offset(size.width * 0.7f, size.height * 0.18f),
        size = Size(size.width * 0.12f, size.height * 0.64f),
    )
}

/** Tags for emulator bounds/text dumps; visible through `exposeTestTagsAsResourceIds`. */
internal const val MEDIA_CARD_TAG: String = "media-card"
internal const val MEDIA_PLAYER_TAG: String = "media-player"
internal const val MEDIA_TITLE_TAG: String = "media-title"
internal const val MEDIA_ARTIST_TAG: String = "media-artist"
internal const val MEDIA_PREVIOUS_TAG: String = "media-previous"
internal const val MEDIA_PLAY_PAUSE_TAG: String = "media-play-pause"
internal const val MEDIA_NEXT_TAG: String = "media-next"
internal const val MEDIA_PENDING_TAG: String = "media-pending"
