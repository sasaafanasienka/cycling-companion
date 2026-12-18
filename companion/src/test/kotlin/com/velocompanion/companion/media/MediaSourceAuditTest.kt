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
