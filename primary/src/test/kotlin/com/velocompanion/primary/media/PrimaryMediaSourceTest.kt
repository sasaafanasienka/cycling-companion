package com.velocompanion.primary.media

import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Source audit of the primary media boundary (E05-REQ-02, 05, 06, 09, 36;
 * INV-17, ADR-008). The runtime bridge is JVM-tested with fakes; this test
 * proves the real framework edge stays where the architecture puts it.
 */
class PrimaryMediaSourceTest {

    private val primaryMain: List<File> by lazy {
        projectFile("primary/src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
    }

    @Test
    fun `getActiveSessions appears only in primary media SessionBinder`() {
        val hits = primaryMain
            .filter { it.extension == "kt" && it.readText().contains("getActiveSessions") }
            .map { it.name }
            .toSet()
        assertEquals(setOf("SessionBinder.kt"), hits, "E05-REQ-06: the resolver is the only call site")
    }

    @Test
    fun `the resolver keeps only the notification package's controller`() {
        val source = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/media/SessionBinder.kt",
        ).readText()

        assertTrue(source.contains("controllerForToken"))
        assertTrue(source.contains("controllerForPackage"))
        assertTrue(source.contains("getActiveSessions(listenerComponent)"))
        assertTrue(
            source.contains("sessions.firstOrNull { it.packageName == packageName }"),
            "E05-REQ-03/05: same-package filter, at most one controller",
        )
        assertFalse(source.contains("List<MediaController>"), "the resolver exposes no session list")
        assertFalse(source.contains("sessions.forEach"), "E05-REQ-06: the list never becomes a picker")
    }

    @Test
    fun `the listener reads the session token through platform and hands media facts to the bridge`() {
        val platform = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/platform/NotificationListenerAccess.kt",
        ).readText()
        val routing = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationRouting.kt",
        ).readText()
        val listener = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt",
        ).readText()

        assertTrue(platform.contains("Notification.EXTRA_MEDIA_SESSION"), "E05-REQ-02: token source")
        assertTrue(platform.contains("MediaSession.Token"), "the token type is the platform's")
        assertTrue(
            routing.contains("CATEGORY_TRANSPORT"),
            "E05-REQ-83: media notification classification",
        )
        assertTrue(
            platform.contains("NotificationRouting.isMedia("),
            "the Android predicate delegates to the pure classifier",
        )
        assertTrue(listener.contains("notification.mediaSessionToken()"))
        assertTrue(listener.contains("notification.isMediaNotification()"))
        assertTrue(listener.contains("sink.onMediaPosted"))
        assertTrue(listener.contains("sink.onMediaRemoved"))
        assertTrue(listener.contains("replayActiveMediaNotifications"), "already-active media is replayed")
    }

    @Test
    fun `media classification travels with the E04 event and the pipeline refuses media`() {
        val listener = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt",
        ).readText()
        val pipeline = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationPipeline.kt",
        ).readText()
        val graph = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt",
        ).readText()

        assertTrue(
            listener.contains("val isMedia = notification.isMediaNotification()"),
            "E05-REQ-83: the listener classifies each posted notification once",
        )
        assertTrue(listener.contains("isMedia = isMedia"), "the flag goes to the E04 sink")
        assertTrue(
            listener.contains("removed.notification?.isMediaNotification() == true"),
            "E05-REQ-88: removals are classified the same way",
        )
        assertTrue(
            pipeline.contains("if (isMedia || call.category == NotificationRouting.CATEGORY_TRANSPORT) return"),
            "E05-REQ-85..87: media stops before the filter and id allocation",
        )
        assertTrue(
            pipeline.contains("if (isMedia) return"),
            "E05-REQ-88: a media removal never becomes an E04 frame",
        )
        assertTrue(
            graph.contains("notificationPipeline.onPosted(key, packageName, sender, text, icon, call, isMedia)"),
            "the graph forwards the E05 flag to the E04 pipeline",
        )
        assertTrue(
            graph.contains("notificationPipeline.onRemoved(key, packageName, isMedia)"),
            "the graph forwards the removal classification",
        )
    }

    @Test
    fun `the listener replay uses the distinct replay signal and the graph forwards it to the bridge`() {
        val listener = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt",
        ).readText()
        val replayStart = listener.indexOf("private fun replayActiveMediaNotifications()")
        assertTrue(replayStart >= 0, "the replay helper exists")
        val replayBody = listener.substring(replayStart)
        assertTrue(
            replayBody.contains("sink.onMediaReplay("),
            "BUG-01..04: an active-media replay is not an ordinary duplicate post",
        )
        assertFalse(
            replayBody.contains("sink.onMediaPosted("),
            "the replay path must not use the duplicate-post signal",
        )

        val graph = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt",
        ).readText()
        assertTrue(graph.contains("override fun onMediaReplay("), "the graph sink implements replay")
        assertTrue(
            graph.contains("mediaBridge()?.onMediaReplay(key, packageName, token, isMedia)"),
            "the graph forwards replay to the media bridge",
        )
        assertTrue(
            graph.contains("mediaBridge()?.onMediaNotification(key, packageName, token, isMedia)"),
            "ordinary posts still go through the post path",
        )

        val bridge = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/media/PrimaryMediaBridge.kt",
        ).readText()
        assertTrue(bridge.contains("fun onMediaReplay("), "the bridge owns the replay behavior")
    }

    @Test
    fun `the media bridge is constructed only while listener access is enabled`() {
        val graph = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt",
        ).readText()
        val start = graph.indexOf("private fun mediaBridge()")
        val end = graph.indexOf("private fun dropMediaBridge()")
        assertTrue(start >= 0 && end > start)
        val body = graph.substring(start, end)

        assertTrue(body.contains("if (!listenerAccess.isEnabled()) return null"))
        assertTrue(
            body.indexOf("listenerAccess.isEnabled()") < body.indexOf("PrimaryMediaBridge("),
            "E05-REQ-09: no media bridge is created without access",
        )
        assertTrue(graph.contains("handleMediaCommand(frame)"), "incoming media_command is handled")
        assertTrue(graph.contains("activeMediaBridge?.onLinkLive()"), "E05-REQ-11: live-link resend")
        assertTrue(
            graph.contains("send = { frame -> enqueue(listOf(frame)) }"),
            "metadata uses the existing outbound channel",
        )
    }

    @Test
    fun `a media command is answered even when no media bridge exists`() {
        val graph = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt",
        ).readText()
        val start = graph.indexOf("private fun handleMediaCommand(frame: Frame)")
        val end = graph.indexOf("private val rideSession", start)
        assertTrue(start >= 0 && end > start)
        val body = graph.substring(start, end)

        assertTrue(body.contains("PrimaryMediaBridge.handleIncomingCommand"))
        assertTrue(body.contains("bridge = activeMediaBridge"))
        assertTrue(body.contains("enqueue(listOf(ack))"))
        assertFalse(body.contains("mediaBridge()"), "E05-REQ-09/33: no bridge is created to answer a command")

        val bridge = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/media/PrimaryMediaBridge.kt",
        ).readText()
        assertTrue(bridge.contains("fun handleIncomingCommand"))
        assertTrue(bridge.contains("AckPayload("))
        assertTrue(bridge.contains("AckStatus.REJECTED_BY_STATE"))
    }

    @Test
    fun `no androidx media dependency or list UI exists on primary`() {
        val forbidden = listOf("androidx.media", "MediaBrowser")
        forbidden.forEach { token ->
            assertTrue(
                primaryMain.none { it.readText().contains(token) },
                "primary main must not mention $token",
            )
            assertTrue(
                !projectFile("primary/build.gradle.kts").readText().contains(token),
                "primary build must not declare $token",
            )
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
