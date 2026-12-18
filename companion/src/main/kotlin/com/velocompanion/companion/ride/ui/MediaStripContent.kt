package com.velocompanion.companion.ride.ui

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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.media.MediaStripUi
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens

/**
 * The content of the media strip (E05-REQ-55): the 18dp note, one line with
 * the track and the artist, and the 48dp play/pause button on the right.
 *
 * The strip is a separate non-resident band; its geometry (328×56dp, 12dp
 * above the map, 16dp radius) belongs to [MediaStripBand] and the E02 layout.
 * The play/pause button is its own target: the surrounding [MediaStripBand]
 * expands the full card, this button only sends the command (E05-REQ-53, 54).
 */
@Composable
fun MediaStripContent(
    strip: MediaStripUi,
    onCommand: (MediaRemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val secondaryText = strip.pendingLabel ?: strip.artist
    val secondaryColor = if (strip.pending) colors.accent else colors.textSecondary
    val titleSpan = SpanStyle(
        fontSize = type.stripTitle.fontSize,
        fontWeight = type.stripTitle.fontWeight,
        letterSpacing = type.stripTitle.letterSpacing,
        color = colors.text,
    )
    val artistSpan = SpanStyle(
        fontSize = type.stripArtist.fontSize,
        fontWeight = type.stripArtist.fontWeight,
        letterSpacing = type.stripArtist.letterSpacing,
        color = secondaryColor,
    )
    val label = buildAnnotatedString {
        withStyle(titleSpan) {
            append(strip.title)
        }
        if (secondaryText.isNotEmpty()) {
            withStyle(artistSpan) {
                append(" · ")
                append(secondaryText)
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = VeloDimens.SPACING_3_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "\u266A",
            color = colors.textSecondary,
            fontSize = VeloDimens.MEDIA_STRIP_NOTE_DP.sp,
            maxLines = 1,
            modifier = Modifier.testTag(MEDIA_STRIP_NOTE_TAG),
        )
        Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
        Text(
            text = label,
            style = type.stripTitle,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .testTag(MEDIA_STRIP_TEXT_TAG),
        )
        Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
        TransportButton(
            icon = if (strip.playing) TransportIcon.Pause else TransportIcon.Play,
            description = if (strip.playing) "Пауза" else "Воспроизведение",
            tag = MEDIA_STRIP_PLAY_PAUSE_TAG,
            enabled = strip.buttonEnabled,
            size = VeloDimens.ACTION_DP.dp,
            onClick = {
                onCommand(
                    if (strip.playing) MediaRemoteCommand.PAUSE else MediaRemoteCommand.PLAY,
                )
            },
        )
    }
}

/** Tags for the emulator dump of the strip content. */
internal const val MEDIA_STRIP_NOTE_TAG: String = "media-strip-note"
internal const val MEDIA_STRIP_TEXT_TAG: String = "media-strip-text"
internal const val MEDIA_STRIP_PLAY_PAUSE_TAG: String = "media-strip-play-pause"
