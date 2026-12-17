package com.velocompanion.primary.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Structural energy-envelope checks for `primary` (E01-REQ-82/84/85/86):
 * one manifest service of the required type, a bounded partial wake lock and
 * no restricted battery permission.
 */
class EnergyEnvelopeManifestTest {

    private val manifest: String by lazy { projectFile("primary/src/main/AndroidManifest.xml").readText() }
    private val document by lazy {
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(projectFile("primary/src/main/AndroidManifest.xml"))
    }
    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"

    @Test
    fun `the manifest declares exactly one ride foreground service with both types`() {
        val services = document.getElementsByTagName("service")
        val foreground = (0 until services.length)
            .map { services.item(it) as Element }
            .filter { it.hasAttributeNS(androidNamespace, "foregroundServiceType") }
        assertEquals(1, foreground.size, "primary runs exactly one foreground service (E01-REQ-82)")
        val service = foreground.single()
        assertEquals(".app.RideSessionService", service.getAttributeNS(androidNamespace, "name"))
        assertEquals("false", service.getAttributeNS(androidNamespace, "exported"))
        assertEquals(
            "connectedDevice|location",
            service.getAttributeNS(androidNamespace, "foregroundServiceType"),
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
            assertFalse(manifest.contains(token), "disallowed FGS type '$token' in primary manifest")
        }
    }

    @Test
    fun `foreground permissions are declared without the restricted battery permission`() {
        val permissions = permissionNames()
        assertTrue("android.permission.FOREGROUND_SERVICE" in permissions)
        assertTrue("android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" in permissions)
        assertTrue("android.permission.FOREGROUND_SERVICE_LOCATION" in permissions)
        assertTrue("android.permission.WAKE_LOCK" in permissions)
        assertFalse(permissions.contains("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
        assertFalse(manifest.contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
        assertFalse(manifest.contains("ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
    }

    @Test
    fun `primary takes only a partial timed wake lock and never a screen bright one`() {
        val root = projectFile("primary/src/main")
        val sources = root.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
        val all = sources.joinToString("\n") { it.readText() }
        assertTrue(all.contains("PARTIAL_WAKE_LOCK"), "E01-REQ-85 needs a PARTIAL wake lock")
        assertTrue(all.contains("acquire(timeoutMillis)"), "the wake lock must carry a timeout")
        assertFalse(all.contains("SCREEN_BRIGHT_WAKE_LOCK"), "screen stays on by FLAG_KEEP_SCREEN_ON only")
        val unbounded = Regex("""\.acquire\(\s*\)""").findAll(all).map { it.value }.toList()
        assertEquals(emptyList(), unbounded, "no wake lock may be acquired without a timeout")
        assertFalse(all.contains("ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
        assertFalse(all.contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
    }

    @Test
    fun `the battery step promises only the system settings action`() {
        val screen = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/pairing/PrimaryPairingScreen.kt",
        ).readText()
        assertTrue(
            screen.contains(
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
