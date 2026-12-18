package com.velocompanion.primary.notifications

import java.io.File
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Source audit for the privacy boundary of E04 s02 (E04-REQ-55..58, 62):
 * the primary never reads the forbidden notification extras and never builds a
 * cancel command; the listener only reads title, text and the small icon and
 * hands them to the bridge whose pipeline runs the s01 filter first.
 */
class NotificationPrivacyTest {

    private val primarySources: List<File> by lazy {
        projectFile("primary/src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
    }

    @Test
    fun `no forbidden notification fields or cancel command exist in primary main`() {
        val forbidden = listOf(
            "EXTRA_MESSAGES",
            "EXTRA_TEMPLATE",
            "contentIntent",
            "largeIcon",
            "bigPicture",
            "EXTRA_PEOPLE",
            "android.app.Person",
            "cancelNotification",
        )
        forbidden.forEach { token ->
            assertTrue(
                primarySources.none { it.readText().contains(token) },
                "E04-REQ-55..58: primary main must not mention $token",
            )
        }
    }

    @Test
    fun `the listener reads only title text the small icon and the public call facts`() {
        val source = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt",
        ).readText()

        assertTrue(source.contains("Notification.EXTRA_TITLE"), "E04-REQ-50: sender source")
        assertTrue(source.contains("Notification.EXTRA_TEXT"), "E04-REQ-51: text source")
        assertTrue(source.contains("notification.smallIcon"), "E04-REQ-60: icon source")
        assertTrue(source.contains("PrimaryNotificationBridge"), "the listener goes to the live graph")
        assertTrue(source.contains("notification.category"), "E04-REQ-94: the call category")
        assertTrue(source.contains("AudioManager.MODE_RINGTONE"), "E04-REQ-94: the mode confirmation")
        assertTrue(source.contains("notification.fullScreenIntent"), "E04-REQ-94: the full-screen confirmation")
        assertFalse(source.contains("sbn.notification.toString"))
    }

    @Test
    fun `the primary classifies calls without call-log phone-state telecom or dialer access`() {
        val forbidden = listOf(
            "READ_CALL_LOG",
            "READ_PHONE_STATE",
            "TelecomManager",
            "CallLog",
            "ROLE_DIALER",
            "RoleManager",
            "MODE_IN_CALL",
            "MODE_IN_COMMUNICATION",
        )
        forbidden.forEach { token ->
            assertTrue(
                primarySources.none { it.readText().contains(token) },
                "E04-REQ-100: primary main must not use $token",
            )
        }
    }

    @Test
    fun `the primary pipeline applies the s01 filter before it sends frames`() {
        val graph = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt",
        ).readText()

        assertTrue(graph.contains("notificationFilter.onNotification"), "E04-REQ-29: filter before send")
        assertTrue(graph.contains("PrimaryNotificationPipeline"))
        assertTrue(graph.contains("send = { frames -> enqueue(frames) }"))
    }

    @Test
    fun `the listener and graph exclude the primary's own package before the pipeline`() {
        val listener = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt",
        ).readText()
        val graph = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt",
        ).readText()

        assertTrue(graph.contains("ownPackage = appContext.packageName"))
        assertTrue(listener.contains("onRemoved(removed.key, removed.packageName, isMedia)"))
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
