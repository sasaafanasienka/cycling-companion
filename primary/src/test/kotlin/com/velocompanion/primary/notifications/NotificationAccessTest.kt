package com.velocompanion.primary.notifications

import com.velocompanion.primary.pairing.PairingStep
import com.velocompanion.primary.pairing.primaryRequiredPermissions
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.RuntimePermissions
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Structural checks for special access on the primary (E04-REQ-01..11,
 * E04-REQ-20..24): listener declaration and label, special-access settings
 * action, re-read on resume, no requestPermissions and no contacts/people/new
 * permission/onboarding row.
 */
class NotificationAccessTest {

    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"
    private val manifestFile: File by lazy { projectFile("primary/src/main/AndroidManifest.xml") }
    private val manifest: String by lazy { manifestFile.readText() }
    private val document by lazy {
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifestFile)
    }

    @Test
    fun `the manifest declares the listener with bind permission label and listener intent filter`() {
        val services = document.getElementsByTagName("service")
        val listener = (0 until services.length)
            .map { services.item(it) as Element }
            .firstOrNull {
                it.getAttributeNS(androidNamespace, "name") == ".notifications.PrimaryNotificationListener"
            }
        assertNotNull(listener, "E04-REQ-01: listener service is declared")
        assertEquals(
            "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
            listener.getAttributeNS(androidNamespace, "permission"),
        )
        assertEquals("true", listener.getAttributeNS(androidNamespace, "exported"))
        assertEquals("@string/notification_listener_label", listener.getAttributeNS(androidNamespace, "label"))
        val actions = listener.getElementsByTagName("action")
        assertEquals(1, actions.length)
        assertEquals(
            "android.service.notification.NotificationListenerService",
            (actions.item(0) as Element).getAttributeNS(androidNamespace, "name"),
        )
    }

    @Test
    fun `the listener label is a non-empty rider-visible string`() {
        val stringsFile = projectFile("primary/src/main/res/values/strings.xml")
        val stringsDoc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsFile)
        val entries = stringsDoc.getElementsByTagName("string")
        val label = (0 until entries.length)
            .map { entries.item(it) as Element }
            .firstOrNull { it.getAttribute("name") == "notification_listener_label" }
        assertNotNull(label, "E04-REQ-02: notification_listener_label exists")
        assertTrue(label.textContent.isNotBlank(), "E04-REQ-02: the label is visible to the rider")
    }

    @Test
    fun `no contacts permission or people extras exist in the primary source`() {
        val sources = projectFile("primary/src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()

        assertTrue(
            sources.none { it.readText().contains("READ_CONTACTS") },
            "E04-REQ-20: no contacts permission anywhere in primary",
        )
        assertTrue(
            sources.none { it.readText().contains("EXTRA_PEOPLE") },
            "E04-REQ-21: no EXTRA_PEOPLE in primary",
        )
        assertTrue(
            sources.none { it.readText().contains("android.app.Person") },
            "E04-REQ-21: no android.app.Person in primary",
        )
        val permissions = permissionNames()
        assertFalse(permissions.any { it.contains("READ_CONTACTS") })
        assertFalse(permissions.any { it.contains("INTERNET") })
    }

    @Test
    fun `listener access is not a runtime permission and no new onboarding row is added`() {
        val capabilities = FakeCapabilities()
        val required = primaryRequiredPermissions(capabilities)

        assertFalse(required.any { it.contains("NOTIFICATION_LISTENER") })
        assertTrue(RuntimePermissions.POST_NOTIFICATIONS in required)
        assertEquals(
            RuntimePermissions.forBle(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT), capabilities) +
                RuntimePermissions.forNotifications(capabilities) +
                listOf(RuntimePermissions.ACCESS_FINE_LOCATION, RuntimePermissions.ACCESS_COARSE_LOCATION),
            required,
            "E04-REQ-22..23: no new runtime permission and no new onboarding permission row",
        )
        assertEquals(7, PairingStep.entries.size, "the onboarding step list is not extended by the filter UI")
    }

    @Test
    fun `access is re-read on resume and opens the system listener settings without requestPermissions`() {
        val activity = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt",
        ).readText()
        assertTrue(activity.contains("override fun onResume()"))
        assertTrue(activity.contains("notificationListenerEnabled = graph.notificationListenerEnabled()"))
        assertTrue(activity.contains("Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        assertTrue(activity.contains("NotificationsSection("))
        assertFalse(activity.contains("requestPermissions("), "E04-REQ-07: never requestPermissions")
        assertFalse(activity.contains("READ_CONTACTS"))

        val activities = document.getElementsByTagName("activity")
        assertEquals(1, activities.length, "E04-REQ-24: the section lives on the existing screen")
        assertEquals(
            ".ui.PrimaryActivity",
            (activities.item(0) as Element).getAttributeNS(androidNamespace, "name"),
        )
        assertFalse(manifest.contains("requestPermissions"))
    }

    private fun permissionNames(): List<String> {
        val nodes = document.getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { index ->
            (nodes.item(index) as Element).getAttributeNS(androidNamespace, "name")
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

    private data class FakeCapabilities(
        override val requiresBleRuntimePermissions: Boolean = true,
        override val requiresLocationForScan: Boolean = false,
        override val supportsLeAdvertising: Boolean = true,
        override val requiresNotificationPermission: Boolean = true,
        override val meetsApiFloor: Boolean = true,
        override val androidVersion: String = "Android 14 (API 34)",
    ) : PlatformCapabilities
}
