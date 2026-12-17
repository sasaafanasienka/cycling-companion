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

    private fun projectFile(relative: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }
}
