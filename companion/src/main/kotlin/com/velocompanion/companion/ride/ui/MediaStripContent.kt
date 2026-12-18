package com.velocompanion.companion.ride.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.media.MediaMotion
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.media.MediaStripUi
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloTimings

/**
 * The content of the media strip (E05-REQ-55, 96..101, 105): the track and
 * artist on two lines and the three 48dp transport buttons (previous,
 * play/pause, next) on the right.
 *
 * The strip is a separate non-resident band; its geometry (328×56dp, 12dp
 * above the map, 16dp radius) belongs to [MediaStripBand] and the E02 layout.
 * Each button is its own target: the surrounding [MediaStripBand] expands the
 * full card, these buttons only send the command (E05-REQ-53, 54, 99). While a
 * command awaits its ack all three buttons are disabled and the artist line is
 * replaced by the accent «Применяется» (E05-REQ-101). Title, artist and pending
 * text crossfade in place (E05-REQ-105), zero-duration under reduce motion.
 */
@Composable
fun MediaStripContent(
    strip: MediaStripUi,
    onCommand: (MediaRemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val reduceMotion = rememberReduceMotion()
    val fadeMs = MediaMotion.durationMs(VeloTimings.MEDIA_CONTENT_FADE_MS, reduceMotion)
    val secondary = StripSecondary(
        text = strip.pendingLabel ?: strip.artist,
        pending = strip.pending,
    )

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = VeloDimens.SPACING_2_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Crossfade(
                targetState = strip.title,
                animationSpec = tween(durationMillis = fadeMs),
                label = "media-strip-title",
            ) { title ->
                Text(
                    text = title,
                    style = type.stripTitle,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(MEDIA_STRIP_TEXT_TAG),
                )
            }
            Crossfade(
                targetState = secondary,
                animationSpec = tween(durationMillis = fadeMs),
                label = "media-strip-artist",
            ) { line ->
                Text(
                    text = line.text,
                    style = type.stripArtist,
                    color = if (line.pending) colors.accent else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(
                        if (line.pending) MEDIA_STRIP_PENDING_TAG else MEDIA_STRIP_ARTIST_TAG,
                    ),
                )
            }
        }
        Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransportButton(
                icon = TransportIcon.Previous,
                description = "Предыдущий трек",
                tag = MEDIA_STRIP_PREVIOUS_TAG,
                enabled = strip.buttonsEnabled,
                onClick = { onCommand(MediaRemoteCommand.PREVIOUS) },
                size = VeloDimens.ACTION_DP.dp,
            )
            TransportButton(
                icon = if (strip.playing) TransportIcon.Pause else TransportIcon.Play,
                description = if (strip.playing) "Пауза" else "Воспроизведение",
                tag = MEDIA_STRIP_PLAY_PAUSE_TAG,
                enabled = strip.buttonsEnabled,
                onClick = {
                    onCommand(
                        if (strip.playing) MediaRemoteCommand.PAUSE else MediaRemoteCommand.PLAY,
                    )
                },
                size = VeloDimens.ACTION_DP.dp,
            )
            TransportButton(
                icon = TransportIcon.Next,
                description = "Следующий трек",
                tag = MEDIA_STRIP_NEXT_TAG,
                enabled = strip.buttonsEnabled,
                onClick = { onCommand(MediaRemoteCommand.NEXT) },
                size = VeloDimens.ACTION_DP.dp,
            )
        }
    }
}

/** One line of the secondary strip text; the pending label is the accent variant. */
private data class StripSecondary(
    val text: String,
    val pending: Boolean,
)

/** Tags for the emulator dump of the strip content. */
internal const val MEDIA_STRIP_TEXT_TAG: String = "media-strip-text"
internal const val MEDIA_STRIP_ARTIST_TAG: String = "media-strip-artist"
internal const val MEDIA_STRIP_PENDING_TAG: String = "media-strip-pending"
internal const val MEDIA_STRIP_PREVIOUS_TAG: String = "media-strip-previous"
internal const val MEDIA_STRIP_PLAY_PAUSE_TAG: String = "media-strip-play-pause"
internal const val MEDIA_STRIP_NEXT_TAG: String = "media-strip-next"
