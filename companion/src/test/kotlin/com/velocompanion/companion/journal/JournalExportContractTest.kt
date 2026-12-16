package com.velocompanion.companion.journal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Structural checks for the manual export (E01-REQ-92, INV-6/INV-7) and for
 * the journal package staying free of payload/PII types and network access.
 */
class JournalExportContractTest {

    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"

    @Test
    fun `journal sources contain no payload types, pii fields or network access`() {
        val dir = projectFile("companion/src/main/kotlin/com/velocompanion/companion/journal")
        val sources = dir.listFiles().orEmpty().filter { it.extension == "kt" }
        assertTrue(sources.isNotEmpty())
        val forbidden = listOf(
            "NotificationPayload",
            "PositionPayload",
            "TelemetryPayload",
            "PairingRecord",
            "latitude",
            "longitude",
            "proof",
            "pairingKey",
            "deviceId",
            "java.net",
            "http://",
            "https://",
            "INTERNET",
        )
        sources.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.forEach { token ->
                assertFalse(
                    text.contains(token),
                    "journal source ${file.name} must not reference $token",
                )
            }
        }
    }

    @Test
    fun `manifest declares the local file provider and no internet permission`() {
        val manifestFile = projectFile("companion/src/main/AndroidManifest.xml")
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifestFile)
        val permissions = document.getElementsByTagName("uses-permission")
        val names = (0 until permissions.length).map {
            (permissions.item(it) as Element).getAttributeNS(androidNamespace, "name")
        }
        assertFalse(names.any { it.contains("INTERNET") }, "no upload/network permission is added")

        val providers = document.getElementsByTagName("provider")
        assertEquals(1, providers.length)
        val provider = providers.item(0) as Element
        assertEquals("androidx.core.content.FileProvider", provider.getAttributeNS(androidNamespace, "name"))
        assertEquals("false", provider.getAttributeNS(androidNamespace, "exported"))
        assertEquals("true", provider.getAttributeNS(androidNamespace, "grantUriPermissions"))
        assertTrue(provider.getAttributeNS(androidNamespace, "authorities").endsWith(".journalfiles"))

        val paths = projectFile("companion/src/main/res/xml/journal_file_paths.xml").readText(Charsets.UTF_8)
        assertTrue(paths.contains("journal-export/"), "the shared cache path is the export directory")
    }

    @Test
    fun `share uses ACTION_SEND with a local content URI`() {
        val source = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/journal/JournalExport.kt",
        ).readText(Charsets.UTF_8)
        listOf(
            "Intent.ACTION_SEND",
            "Intent.EXTRA_STREAM",
            "FileProvider.getUriForFile",
            "FLAG_GRANT_READ_URI_PERMISSION",
            "Intent.createChooser",
        ).forEach { token ->
            assertTrue(source.contains(token), "manual export must use $token")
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
