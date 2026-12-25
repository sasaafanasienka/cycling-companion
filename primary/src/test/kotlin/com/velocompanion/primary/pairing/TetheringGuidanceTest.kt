package com.velocompanion.primary.pairing

import android.provider.Settings
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The primary guidance of E06 s01 (E06-REQ-29..32, ADR-012): the card copy, the
 * tethering-settings action with its wireless fallback, and the pure navigation
 * rule. No Android runtime is needed for the decision; the Settings constants
 * are compile-time strings.
 */
class TetheringGuidanceTest {

    private fun projectFile(relative: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }

    @Test
    fun `the card names the primary and explains enabling Bluetooth tethering`() {
        assertEquals("Интернет для руля", TetheringGuidance.TITLE)
        assertTrue(TetheringGuidance.TEXT.contains("Bluetooth-тетеринг"), "the card names what to enable")
        assertTrue(TetheringGuidance.TEXT.contains("основного телефона"), "the card names the primary")
        assertTrue(TetheringGuidance.TEXT.contains("ничего не включает"), "the card promises navigation only")
        assertEquals("Открыть настройки тетеринга", TetheringGuidance.ACTION_LABEL)
    }

    @Test
    fun `the tethering settings action is preferred and wireless settings is the fallback`() {
        assertEquals("android.settings.TETHER_SETTINGS", TetheringGuidance.ACTION_TETHER_SETTINGS)
        assertEquals("android.settings.WIRELESS_SETTINGS", TetheringGuidance.ACTION_WIRELESS_SETTINGS)
        // The tether action is a hidden platform constant (no public Settings
        // field), so the literal above is the only way to name it; the wireless
        // fallback is public and checked against the SDK constant.
        assertEquals(Settings.ACTION_WIRELESS_SETTINGS, TetheringGuidance.ACTION_WIRELESS_SETTINGS)

        assertEquals(
            TetheringGuidance.ACTION_TETHER_SETTINGS,
            TetheringGuidance.openSettings { true },
            "with the tethering screen present the card opens it",
        )
        assertEquals(
            TetheringGuidance.ACTION_WIRELESS_SETTINGS,
            TetheringGuidance.openSettings { it == TetheringGuidance.ACTION_WIRELESS_SETTINGS },
            "without the tethering screen the card opens the wireless fallback",
        )
        assertNull(
            TetheringGuidance.openSettings { false },
            "a ROM without either screen leaves the card state and crashes nothing",
        )
    }

    @Test
    fun `the fallback is chosen after the tethering action was really tried`() {
        val tried = mutableListOf<String>()
        val chosen = TetheringGuidance.openSettings { action ->
            tried += action
            action == TetheringGuidance.ACTION_WIRELESS_SETTINGS
        }

        assertEquals(TetheringGuidance.ACTION_WIRELESS_SETTINGS, chosen)
        assertEquals(
            listOf(
                TetheringGuidance.ACTION_TETHER_SETTINGS,
                TetheringGuidance.ACTION_WIRELESS_SETTINGS,
            ),
            tried,
            "the tethering screen is tried first; the wireless fallback only after it was unavailable",
        )

        val accepted = mutableListOf<String>()
        assertEquals(
            TetheringGuidance.ACTION_TETHER_SETTINGS,
            TetheringGuidance.openSettings { action ->
                accepted += action
                true
            },
        )
        assertEquals(
            listOf(TetheringGuidance.ACTION_TETHER_SETTINGS),
            accepted,
            "when the tethering screen opens, the fallback is not launched",
        )
    }

    @Test
    fun `the onboarding screen draws the card and its action only navigates`() {
        val activity = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(activity.contains("TetheringCard(onOpenSettings = onOpenTetheringSettings)"))
        assertTrue(activity.contains("TetheringGuidance.openSettings(::launchSystemScreen)"))
        assertTrue(activity.contains("startActivity(Intent(action))"))
        assertTrue(activity.contains("private fun openTetheringSettings()"))

        val pairing = projectFile(
            "primary/src/main/kotlin/com/velocompanion/primary/pairing/PrimaryPairingScreen.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(pairing.contains("object TetheringGuidance"))

        val forbidden = listOf(
            "setWifiEnabled",
            "startSoftAp",
            "startLocalOnlyHotspot",
            "WifiManager",
            "Bluetooth" + "Pan",
            "Tethering" + "Manager",
            "BluetoothProfile." + "PAN",
            "getDeclared" + "Method",
            "bindProcessToNetwork",
        )
        val main = projectFile("primary/src/main")
        main.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.forEach { token ->
                assertFalse(text.contains(token), "primary/${file.name} must not contain `$token` (E06-REQ-32)")
            }
        }
    }
}
