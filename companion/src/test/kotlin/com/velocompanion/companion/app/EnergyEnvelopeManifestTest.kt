package com.velocompanion.companion.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Structural energy-envelope checks for `companion` (E01-REQ-83/84/86/88):
 * manifest declarations, no restricted battery permission and no wake lock.
 */
class EnergyEnvelopeManifestTest {

    private val manifest: String by lazy { projectFile("companion/src/main/AndroidManifest.xml").readText() }
    private val document by lazy {
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(projectFile("companion/src/main/AndroidManifest.xml"))
    }
    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"

    @Test
    fun `the manifest declares exactly one foreground service with its guarded location type`() {
        val services = document.getElementsByTagName("service")
        assertEquals(1, services.length, "companion runs exactly one foreground service (E01-REQ-83)")
        val service = services.item(0) as Element
        assertEquals(".app.CompanionLinkService", service.getAttributeNS(androidNamespace, "name"))
        assertEquals("false", service.getAttributeNS(androidNamespace, "exported"))
        assertEquals(
            "connectedDevice|location",
            service.getAttributeNS(androidNamespace, "foregroundServiceType"),
            "E03-REQ-87: the own fallback adds the guarded location type to the one service",
        )
    }

    @Test
    fun `no disallowed foreground service type is declared`() {
        val forbidden = listOf(
            "dataSync",
            "mediaProcessing",
            "camera",
            "microphone",
            "phoneCall",
            "mediaProjection",
        )
        val declared = document.getElementsByTagName("service")
        (0 until declared.length).map { declared.item(it) as Element }.forEach { service ->
            val type = service.getAttributeNS(androidNamespace, "foregroundServiceType")
            forbidden.forEach { token ->
                assertFalse(type.contains(token), "disallowed FGS type '$token' in $type (E01-REQ-84)")
            }
        }
        forbidden.forEach { token ->
            assertFalse(manifest.contains(token), "disallowed FGS type '$token' in companion manifest")
        }
    }

    @Test
    fun `foreground service and notification permissions are declared without battery restrictions`() {
        val permissions = permissionNames()
        assertTrue("android.permission.FOREGROUND_SERVICE" in permissions)
        assertTrue("android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" in permissions)
        assertTrue("android.permission.FOREGROUND_SERVICE_LOCATION" in permissions)
        assertTrue("android.permission.ACCESS_FINE_LOCATION" in permissions)
        assertTrue("android.permission.ACCESS_COARSE_LOCATION" in permissions)
        assertTrue("android.permission.POST_NOTIFICATIONS" in permissions)
        assertFalse(permissions.contains("android.permission.WAKE_LOCK"))
        assertFalse(permissions.contains("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
        assertTrue(!manifest.contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
        assertTrue(!manifest.contains("ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
    }

    @Test
    fun `no production source takes a wake lock`() {
        val root = projectFile("companion/src/main")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("PowerManager") ||
                    text.contains("newWakeLock") ||
                    text.contains("PARTIAL_WAKE_LOCK") ||
                    text.contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS") ||
                    text.contains("ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")
            }
            .toList()
        assertEquals(emptyList(), hits, "companion must not take a wake lock or request battery bypass (E01-REQ-86/INV-4)")
    }

    @Test
    fun `the ride window keeps the screen on by flag and puts brightness on window attributes`() {
        val window = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt",
        ).readText()
        assertTrue(window.contains("class AndroidRideWindow"))
        assertTrue(window.contains("FLAG_KEEP_SCREEN_ON"))
        assertTrue(window.contains("screenBrightness"))
        assertTrue(window.contains("window.attributes"))
        assertTrue(!window.contains("PowerManager"))
        assertTrue(!window.contains("newWakeLock"))

        val activity = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt",
        ).readText()
        assertTrue(activity.contains("AndroidRideWindow"))
        assertTrue(activity.contains("RideWindowRule"))
        assertTrue(!activity.contains("PowerManager"))
    }

    @Test
    fun `the battery step promises only the system settings action`() {
        val onboarding = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt",
        ).readText()
        assertTrue(
            onboarding.contains(
                "BatteryOptimization(\"android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS\")",
            ),
        )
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
}
