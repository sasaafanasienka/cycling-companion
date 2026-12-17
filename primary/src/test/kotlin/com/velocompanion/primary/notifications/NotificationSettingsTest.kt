package com.velocompanion.primary.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Local settings of the primary notification section (E04-REQ-12..17):
 * default filter, persistence across a process restart, add/remove of local
 * favourites and safe fallback from unknown or corrupt storage.
 */
class NotificationSettingsTest {

    @Test
    fun `first run defaults to all apps and an empty local favourites list`() {
        val prefs = FakeSharedPreferences()
        val repository = NotificationSettingsRepository(
            SharedPreferencesNotificationSettingsStore(prefs),
        )

        assertEquals(NotificationSettings(NotificationFilter.ALL_APPS, emptyList()), repository.settings.value)
    }

    @Test
    fun `the selected filter survives a process restart`() {
        val prefs = FakeSharedPreferences()
        NotificationFilter.entries.forEach { filter ->
            val first = NotificationSettingsRepository(SharedPreferencesNotificationSettingsStore(prefs))
            first.setFilter(filter)
            val restarted = NotificationSettingsRepository(SharedPreferencesNotificationSettingsStore(prefs))
            assertEquals(filter, restarted.settings.value.filter)
        }
    }

    @Test
    fun `favourites are trimmed non-empty strings added and removed locally and persisted`() {
        val prefs = FakeSharedPreferences()
        val repository = NotificationSettingsRepository(SharedPreferencesNotificationSettingsStore(prefs))

        assertTrue(repository.addFavourite("  Мама  "))
        assertFalse(repository.addFavourite(""))
        assertFalse(repository.addFavourite("   "))
        assertFalse(repository.addFavourite("мама"), "case-insensitive duplicate is ignored")
        assertTrue(repository.addFavourite("Работа"))

        assertEquals(listOf("Мама", "Работа"), repository.settings.value.favourites)

        val restarted = NotificationSettingsRepository(SharedPreferencesNotificationSettingsStore(prefs))
        assertEquals(listOf("Мама", "Работа"), restarted.settings.value.favourites)

        restarted.removeFavourite(" мама ")
        assertEquals(listOf("Работа"), restarted.settings.value.favourites)

        val again = NotificationSettingsRepository(SharedPreferencesNotificationSettingsStore(prefs))
        assertEquals(listOf("Работа"), again.settings.value.favourites)
    }

    @Test
    fun `unknown schema or filter and blank stored entries fall back safely`() {
        val prefs = FakeSharedPreferences()
        prefs.values["schema_version"] = 99
        prefs.values["filter"] = "favourites"
        prefs.values["favourites"] = mutableSetOf("Мама")
        assertEquals(
            NotificationSettings(),
            SharedPreferencesNotificationSettingsStore(prefs).load(),
            "unknown schema ignores every key",
        )

        prefs.values["schema_version"] = SharedPreferencesNotificationSettingsStore.SCHEMA_VERSION
        prefs.values["filter"] = "neon"
        prefs.values["favourites"] = mutableSetOf("Мама", "", "  ", "мама")
        val loaded = SharedPreferencesNotificationSettingsStore(prefs).load()
        assertEquals(NotificationFilter.ALL_APPS, loaded.filter)
        assertEquals(listOf("Мама"), loaded.favourites)
    }

    @Test
    fun `stored keys are only the schema filter and favourites, never notification content`() {
        val prefs = FakeSharedPreferences()
        val repository = NotificationSettingsRepository(SharedPreferencesNotificationSettingsStore(prefs))
        repository.setFilter(NotificationFilter.FAVOURITES)
        repository.addFavourite("Мама")

        assertEquals(
            setOf(
                SharedPreferencesNotificationSettingsStore.KEY_SCHEMA,
                SharedPreferencesNotificationSettingsStore.KEY_FILTER,
                SharedPreferencesNotificationSettingsStore.KEY_FAVOURITES,
            ),
            prefs.values.keys,
        )
        assertFalse(prefs.values.values.any { it.toString().contains("Текст уведомления") })
    }
}
