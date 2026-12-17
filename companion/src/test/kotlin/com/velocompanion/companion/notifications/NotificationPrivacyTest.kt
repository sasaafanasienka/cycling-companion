package com.velocompanion.companion.notifications

import java.io.File
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Source audit for the companion side of E04 s02: the notification card is
 * only rendered through the E02 center-stage content hook, never as a dialog,
 * toast or snackbar, and the local swipe never calls a cancel command
 * (E04-REQ-74..76, 91, 93).
 */
class NotificationPrivacyTest {

    private val companionSources: List<File> by lazy {
        projectFile("companion/src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
    }

    @Test
    fun `no notification overlay and no cancel command exist in companion main`() {
        val forbidden = listOf(
            "cancelNotification",
            "AlertDialog",
            "Snackbar",
            "Toast.makeText",
            "android.app.Dialog",
        )
        forbidden.forEach { token ->
            assertTrue(
                companionSources.none { it.readText().contains(token) },
                "E04-REQ-74..76, 91: companion main must not use $token",
            )
        }
    }

    @Test
    fun `the notification card is wired only through the ride cardContent hook`() {
        val activity = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt",
        ).readText()
        val screen = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt",
        ).readText()

        assertTrue(activity.contains("resident.kind == ResidentKind.Notification"))
        assertTrue(activity.contains("NotificationCard("))
        assertTrue(screen.contains("cardContent = cardContent"), "the slot keeps its E02 hook")
        assertFalse(screen.contains("NotificationCard("), "no second notification surface in RideScreen")
    }

    @Test
    fun `the card model carries no app name arrival time or action`() {
        val card = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/NotificationCard.kt",
        ).readText()

        assertFalse(card.contains("packageName"))
        assertFalse(card.contains("postedAt"))
        assertFalse(card.contains("onClick"))
        assertTrue(card.contains("maxLines = NOTIFICATION_TEXT_LINES"))
        assertTrue(card.contains("+${'$'}{card.waiting} ещё"))
    }

    @Test
    fun `the call and missed cards are content only and wired through the ride hook`() {
        val card = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/CallCard.kt",
        ).readText()
        val activity = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt",
        ).readText()

        assertTrue(card.contains("RideCopy.CALL_LABEL"), "E04-REQ-101: call label")
        assertTrue(card.contains("RideCopy.CALL_ON_PRIMARY"), "E04-REQ-101: primary subline")
        assertTrue(card.contains("RideCopy.MISSED_CALL_LABEL"), "E04-REQ-102: missed label")
        assertTrue(card.contains("CALL_CARD_HEIGHT_DP"), "328×196dp call/missed card")
        assertTrue(card.contains("CALL_CARD_BORDER_DP"), "2dp danger border")
        listOf(
            "onClick",
            "clickable",
            "draggable",
            "answer",
            "reject",
            "callback",
            "duration",
            "TelecomManager",
        ).forEach { token ->
            assertFalse(card.contains(token), "E04-REQ-103, 120: call/missed card must not contain $token")
        }

        assertTrue(activity.contains("resident.kind == ResidentKind.Call"), "the call card uses the stage hook")
        assertTrue(activity.contains("resident.kind == ResidentKind.MissedCall"), "the missed card uses the stage hook")
        assertTrue(activity.contains("CallCard("))
        assertTrue(activity.contains("MissedCallCard("))
    }

    @Test
    fun `the missed chip is 28dp with a 44dp target left of the clock`() {
        val rail = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StatusRailBand.kt",
        ).readText()

        assertTrue(rail.contains(".size(VeloDimens.CHIP_VISUAL_DP.dp)"), "E04-REQ-112: 28dp visual chip")
        assertTrue(rail.contains(".width(VeloDimens.TOUCH_TARGET_DP.dp)"), "E04-REQ-112: 44dp target")
        assertTrue(rail.contains("MissedCallChip(onClick = actions.onChipClick)"), "the chip uses the rail action")
        val missedSlot = rail.indexOf("MissedCallChip(onClick = actions.onChipClick)")
        val clockSlot = rail.indexOf("state.clock")
        assertTrue(missedSlot in 0 until clockSlot, "E04-REQ-112: the chip is left of the clock")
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
