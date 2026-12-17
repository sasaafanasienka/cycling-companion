package com.velocompanion.companion.notifications

import com.velocompanion.companion.ride.RideSettingsCopy
import com.velocompanion.companion.ride.SettingsRowId
import com.velocompanion.companion.ride.SettingsSheetModel
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Companion side of E04 s01 (E04-REQ-10, 39..42): no notification-access
 * denied card/chip, no filter toggle and the read-only verdict row stays in
 * the settings sheet.
 */
class CompanionNotificationAccessTest {

    @Test
    fun `companion sources and strings have no notification access denied card or chip`() {
        val root = projectFile("companion/src/main")
        val sources = root.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
        val forbidden = listOf(
            "Нет доступа к уведомлениям",
            "notification-access-denied",
            "notification_access_denied",
            "access-denied",
        )
        sources.forEach { file ->
            val text = file.readText()
            forbidden.forEach { token ->
                assertFalse(
                    text.contains(token),
                    "companion must not render the access-denied state: $token in ${file.name}",
                )
            }
        }
    }

    @Test
    fun `the filter row is read-only from the last verdict with no toggle`() {
        val filterRow = SettingsSheetModel.ROWS.single { it.id == SettingsRowId.Filter }
        assertEquals("Фильтр", filterRow.label)
        assertTrue(filterRow.readOnly)
        assertEquals("как на основном телефоне", RideSettingsCopy.filterLabel(null))
        assertEquals("Все приложения", RideSettingsCopy.filterLabel(1))
        assertEquals("Только звонки", RideSettingsCopy.filterLabel(2))
        assertEquals("Избранные", RideSettingsCopy.filterLabel(3))
        assertEquals("меняется на основном телефоне", RideSettingsCopy.FILTER_HINT)
    }

    @Test
    fun `the companion never re-filters or reads sender and text to decide`() {
        val feed = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt",
        ).readText()
        listOf("matchesFavourite", "allowsPosted", "NotificationFilter", "payload.sender", "payload.text")
            .forEach { token ->
                assertFalse(
                    feed.contains(token),
                    "E04-REQ-42: companion must not re-filter or re-decide ($token)",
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
