package com.velocompanion.companion.media

import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Source audit of the companion media boundary and card wiring
 * (E05-REQ-07, 24, 37..40, 44..46; INV-3, INV-17):
 * no media-session API, no audio stack, no session list, no access UI, and the
 * card is drawn only through the existing center-stage content hook.
 */
class MediaSourceAuditTest {

    private val companionMain: List<File> by lazy {
        projectFile("companion/src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
    }

    @Test
    fun `companion main has no media controller, session list or audio stack`() {
        val forbidden = listOf(
            "androidx.media",
            "MediaController",
            "MediaSessionManager",
            "MediaSession",
            "MediaBrowser",
            "getActiveSessions",
            "requestAudioFocus",
            "AudioFocusRequest",
            "AudioManager",
            "AudioTrack",
            "AudioRecord",
            "MediaPlayer",
            "android.media.Audio",
        )
        forbidden.forEach { token ->
            assertTrue(
                companionMain.none { it.readText().contains(token) },
                "companion main must not mention $token",
            )
        }
    }

    @Test
    fun `companion build and main have no androidx media dependency`() {
        val build = projectFile("companion/build.gradle.kts").readText()
        assertFalse(build.contains("androidx.media"))
        assertFalse(build.contains("androidx.media3"))
        assertTrue(companionMain.none { it.readText().contains("androidx.media") })
    }

    @Test
    fun `the media card is wired only through the ride cardContent hook`() {
        val activity = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt",
        ).readText()
        val screen = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt",
        ).readText()

        assertTrue(activity.contains("resident.kind == ResidentKind.Media"))
        assertTrue(activity.contains("MediaCard("))
        assertTrue(screen.contains("cardContent = cardContent"), "the slot keeps its E02 hook")
        assertFalse(screen.contains("MediaCard("), "no second media surface in RideScreen")
    }

    @Test
    fun `the card keeps its geometry, three transport buttons, gap and haptic`() {
        val card = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaCard.kt",
        ).readText()

        assertTrue(card.contains("VeloDimens.CARD_WIDTH_DP.dp"), "328dp width")
        assertTrue(card.contains("VeloDimens.MEDIA_CARD_HEIGHT_DP.dp"), "196dp height")
        assertTrue(card.contains("VeloDimens.MEDIA_BUTTON_DP.dp"), "64dp buttons")
        assertTrue(card.contains("Arrangement.spacedBy(VeloDimens.MEDIA_BUTTON_GAP_DP.dp)"), "12dp gaps")
        assertTrue(card.contains("performHapticFeedback"), "E05-REQ-46: haptic on press")
        assertTrue(card.contains("MediaRemoteCommand.PREVIOUS"))
        assertTrue(card.contains("MediaRemoteCommand.PLAY"))
        assertTrue(card.contains("MediaRemoteCommand.PAUSE"))
        assertTrue(card.contains("MediaRemoteCommand.NEXT"))
        listOf("VOLUME", "SEEK", "COVER").forEach { token ->
            assertFalse(card.contains(token), "E05-REQ-40: only the four transport commands ($token)")
        }
        assertEquals(196, VeloDimensProbe.MEDIA_CARD_HEIGHT_DP)
        assertEquals(64, VeloDimensProbe.MEDIA_BUTTON_DP)
        assertEquals(12, VeloDimensProbe.MEDIA_BUTTON_GAP_DP)
        assertEquals(328, VeloDimensProbe.CARD_WIDTH_DP)
    }

    @Test
    fun `the strip is content on the existing band and never a second center surface`() {
        val stripContent = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripContent.kt",
        ).readText()
        val band = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripBand.kt",
        ).readText()
        val screen = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt",
        ).readText()
        val activity = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt",
        ).readText()
        val graph = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt",
        ).readText()

        assertTrue(stripContent.contains("VeloDimens.ACTION_DP"), "E05-REQ-97: 48dp strip targets")
        assertEquals(
            3,
            Regex("TransportButton\\(").findAll(stripContent).count(),
            "E05-REQ-96: previous, play/pause and next on the strip",
        )
        assertTrue(stripContent.contains("MediaRemoteCommand.PREVIOUS"))
        assertTrue(stripContent.contains("MediaRemoteCommand.PLAY"))
        assertTrue(stripContent.contains("MediaRemoteCommand.PAUSE"))
        assertTrue(stripContent.contains("MediaRemoteCommand.NEXT"))
        assertTrue(stripContent.contains("MEDIA_STRIP_PREVIOUS_TAG"))
        assertTrue(stripContent.contains("MEDIA_STRIP_NEXT_TAG"))
        assertTrue(stripContent.contains("MEDIA_STRIP_PLAY_PAUSE_TAG"))
        assertEquals(
            3,
            Regex("enabled = strip\\.buttonsEnabled").findAll(stripContent).count(),
            "E05-REQ-101: pending blocks all three strip buttons",
        )
        assertTrue(stripContent.contains("MEDIA_STRIP_TEXT_TAG"), "E05-REQ-100: track is shown")
        assertTrue(stripContent.contains("MEDIA_STRIP_ARTIST_TAG"), "E05-REQ-100: artist is shown")
        assertTrue(stripContent.contains("MEDIA_STRIP_PENDING_TAG"), "the pending label is visible")
        assertFalse(stripContent.contains("MEDIA_STRIP_NOTE_TAG"), "the note glyph made room for three buttons")
        assertTrue(stripContent.contains("Предыдущий трек"), "content description for previous")
        assertTrue(stripContent.contains("Следующий трек"), "content description for next")
        assertTrue(stripContent.contains("Пауза") && stripContent.contains("Воспроизведение"))
        assertTrue(band.contains("MEDIA_STRIP_TAG"))
        assertTrue(band.contains("onClick"), "E05-REQ-53: the whole strip expands the card")
        assertTrue(screen.contains("MediaStripContent("), "the strip content is drawn in the strip band")
        assertTrue(screen.contains("MediaStripBand("))
        assertFalse(screen.contains("MediaCard("), "E05-REQ-61: no second media surface in RideScreen")
        assertTrue(activity.contains("onTap = { ride.actions.onMediaCardTap?.invoke() }"))
        assertTrue(graph.contains("onMediaCardTap = { session.onMediaCardTap() }"))
        assertTrue(graph.contains("onMediaStripTap = { session.onMediaStripTap() }"))
    }

    @Test
    fun `media micro-animations use short tokens and respect reduce motion`() {
        val card = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaCard.kt",
        ).readText()
        val strip = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripContent.kt",
        ).readText()
        val screen = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt",
        ).readText()

        assertTrue(card.contains("rememberReduceMotion()"), "E05-REQ-106: card reads reduce motion")
        assertTrue(card.contains("MediaMotion.durationMs("), "E05-REQ-107: card uses the bounded rule")
        assertTrue(card.contains("Crossfade("), "E05-REQ-105: card content crossfades in place")
        assertTrue(card.contains("MediaFadeText("), "title/artist/player crossfade in place")
        assertTrue(card.contains("PendingLabel("), "E05-REQ-105: pending label crossfades in place")
        assertTrue(card.contains("AnimatedTransportGlyph("), "E05-REQ-105: play/pause glyph switches in place")

        assertTrue(strip.contains("rememberReduceMotion()"), "E05-REQ-106: strip reads reduce motion")
        assertTrue(strip.contains("MediaMotion.durationMs("), "E05-REQ-107: strip uses the bounded rule")
        assertTrue(strip.contains("Crossfade("), "E05-REQ-105: strip text crossfades in place")
        assertTrue(strip.contains("MediaStripUi"), "the strip consumes the shared model")
        assertFalse(strip.contains("VOLUME"), "E05-REQ-40: no volume control")

        assertTrue(screen.contains("animateFloatAsState("), "E05-REQ-102..104: the band animates")
        assertTrue(screen.contains("MediaMotion.durationMs("), "E05-REQ-107: the band uses the rule")
        assertTrue(screen.contains("VeloTimings.MEDIA_STRIP_APPEAR_MS"), "the strip token is used")
        assertTrue(screen.contains("reduceMotion"), "E05-REQ-106: the band respects reduce motion")
        assertTrue(screen.contains("clipToBounds()"), "the growing band never paints over the map")
        assertTrue(
            screen.contains("MediaStripLayout.stageHeightDp(") &&
                screen.contains("MediaStripLayout.stripHeightDp("),
            "E05-REQ-102..104: the band and stage use the shared pure height rule",
        )
    }

    @Test
    fun `the player button is visible in the rail and wired to the session`() {
        val rail = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StatusRailBand.kt",
        ).readText()
        val graph = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt",
        ).readText()
        val session = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt",
        ).readText()

        assertTrue(rail.contains("PLAYER_BUTTON_TAG"))
        assertTrue(rail.contains("testTag(PLAYER_BUTTON_TAG)"))
        assertTrue(graph.contains("onPlayerClick = { session.onPlayerClick() }"))
        assertTrue(graph.contains("onMediaCommand = { command -> session.onMediaCommand(command) }"))
        assertTrue(session.contains("playerButtonVisible = true"))
    }

    @Test
    fun `no access card or chip exists on the companion media path`() {
        val forbidden = listOf(
            "Нет доступа к уведомлениям",
            "notification-access-denied",
            "notification_access_denied",
            "access-denied",
        )
        companionMain.forEach { file ->
            val text = file.readText()
            forbidden.forEach { token ->
                assertFalse(text.contains(token), "companion must not render access state: $token")
            }
        }
    }

    private fun projectFile(relative: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }
}

/** Local token probe so this audit does not duplicate the theme test's package. */
private object VeloDimensProbe {
    val MEDIA_CARD_HEIGHT_DP: Int = com.velocompanion.companion.ui.theme.VeloDimens.MEDIA_CARD_HEIGHT_DP
    val MEDIA_BUTTON_DP: Int = com.velocompanion.companion.ui.theme.VeloDimens.MEDIA_BUTTON_DP
    val MEDIA_BUTTON_GAP_DP: Int = com.velocompanion.companion.ui.theme.VeloDimens.MEDIA_BUTTON_GAP_DP
    val CARD_WIDTH_DP: Int = com.velocompanion.companion.ui.theme.VeloDimens.CARD_WIDTH_DP
}
