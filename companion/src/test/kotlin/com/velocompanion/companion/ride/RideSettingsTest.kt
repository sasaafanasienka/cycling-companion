package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.FakeSharedPreferences
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Настройки райдера и их строки в шторке (E02-REQ-112..125).
 *
 * Проверяется то, что можно доказать на JVM: умолчания и диапазоны, хранение
 * в schema-versioned prefs через новый экземпляр репозитория (перезапуск
 * процесса), безопасная загрузка мусора, отсутствие профилей и микрокопия
 * строк только для чтения.
 */
class RideSettingsTest {

    @Test
    fun `defaults are dark map normal contrast and seventy five percent`() {
        val defaults = RideSettings()

        assertEquals(MapTone.Dark, defaults.mapTone)
        assertFalse(defaults.highContrast)
        assertEquals(75, defaults.brightnessPercent)
        assertEquals(20, RideSettings.BRIGHTNESS_MIN_PERCENT)
        assertEquals(100, RideSettings.BRIGHTNESS_MAX_PERCENT)
        assertEquals(75, RideSettings.BRIGHTNESS_DEFAULT_PERCENT)
    }

    @Test
    fun `map tone has exactly dark and light and starts dark`() {
        assertEquals(listOf(MapTone.Dark, MapTone.Light), MapTone.entries)
        assertEquals(MapTone.Dark, RideSettings().mapTone)
        assertEquals("Тёмная", RideSettingsCopy.mapToneLabel(MapTone.Dark))
        assertEquals("Светлая", RideSettingsCopy.mapToneLabel(MapTone.Light))
    }

    @Test
    fun `brightness is clamped to twenty through one hundred percent`() {
        val repository = RideSettingsRepository(SharedPreferencesRideSettingsStore(FakeSharedPreferences()))

        repository.setBrightnessPercent(5)
        assertEquals(20, repository.settings.value.brightnessPercent)

        repository.setBrightnessPercent(20)
        assertEquals(20, repository.settings.value.brightnessPercent)

        repository.setBrightnessPercent(75)
        assertEquals(75, repository.settings.value.brightnessPercent)

        repository.setBrightnessPercent(100)
        assertEquals(100, repository.settings.value.brightnessPercent)

        repository.setBrightnessPercent(500)
        assertEquals(100, repository.settings.value.brightnessPercent)
        assertEquals("100%", RideSettingsCopy.brightnessLabel(500))
        assertEquals("20%", RideSettingsCopy.brightnessLabel(-10))
    }

    @Test
    fun `all three settings survive a process restart over the same prefs`() {
        val prefs = FakeSharedPreferences()
        val firstProcess = RideSettingsRepository(SharedPreferencesRideSettingsStore(prefs))

        firstProcess.setMapTone(MapTone.Light)
        firstProcess.setHighContrast(true)
        firstProcess.setBrightnessPercent(40)

        // A new store and repository over the same persisted prefs is the
        // process-restart seam: no in-memory state is carried over.
        val secondProcess = RideSettingsRepository(SharedPreferencesRideSettingsStore(prefs))
        assertEquals(
            RideSettings(
                mapTone = MapTone.Light,
                highContrast = true,
                brightnessPercent = 40,
            ),
            secondProcess.settings.value,
        )
    }

    @Test
    fun `applying a complete snapshot persists it for the next process`() {
        val prefs = FakeSharedPreferences()
        val repository = RideSettingsRepository(SharedPreferencesRideSettingsStore(prefs))

        repository.apply(RideSettings(mapTone = MapTone.Light, highContrast = true, brightnessPercent = 40))

        assertEquals(
            RideSettings(mapTone = MapTone.Light, highContrast = true, brightnessPercent = 40),
            SharedPreferencesRideSettingsStore(prefs).load(),
        )
    }

    @Test
    fun `an unknown schema or malformed value loads safe settings`() {
        val prefs = FakeSharedPreferences()

        // No schema yet: every key is ignored, defaults are honest.
        prefs.edit()
            .putString("map_tone", "neon")
            .putBoolean("high_contrast", true)
            .putInt("brightness_percent", 500)
            .apply()
        assertEquals(RideSettings(), SharedPreferencesRideSettingsStore(prefs).load())

        // A valid schema with a garbage tone and out-of-range brightness still
        // cannot crash the launch or leave the 20–100% range.
        val store = SharedPreferencesRideSettingsStore(prefs)
        store.save(RideSettings(mapTone = MapTone.Light, highContrast = true, brightnessPercent = 60))
        prefs.edit()
            .putString("map_tone", "neon")
            .putInt("brightness_percent", 500)
            .apply()
        assertEquals(
            RideSettings(mapTone = MapTone.Dark, highContrast = true, brightnessPercent = 100),
            store.load(),
        )
    }

    @Test
    fun `the sheet has three settings and two read-only rows and no profile row`() {
        val rows = SettingsSheetModel.ROWS

        assertEquals(
            listOf(
                SettingsRowId.MapTone,
                SettingsRowId.HighContrast,
                SettingsRowId.Brightness,
                SettingsRowId.Filter,
                SettingsRowId.Link,
            ),
            rows.map { it.id },
        )
        assertEquals(listOf(false, false, false, true, true), rows.map { it.readOnly })
        assertEquals(listOf("Карта", "Высокий контраст", "Яркость экрана", "Фильтр", "Связь"), rows.map { it.label })
        assertTrue(rows.none { it.label.contains("профил", ignoreCase = true) }, "E02-REQ-123: профилей нет")
        assertFalse(RideSettings::class.java.declaredFields.any { it.name.contains("profile", ignoreCase = true) })
    }

    @Test
    fun `the filter row mirrors the last verdict or stays honest`() {
        assertEquals("как на основном телефоне", RideSettingsCopy.filterLabel(null))
        assertEquals("Все приложения", RideSettingsCopy.filterLabel(1))
        assertEquals("Только звонки", RideSettingsCopy.filterLabel(2))
        assertEquals("Избранные", RideSettingsCopy.filterLabel(3))
        assertEquals("как на основном телефоне", RideSettingsCopy.filterLabel(0))
        assertEquals("как на основном телефоне", RideSettingsCopy.filterLabel(99))
        assertEquals("меняется на основном телефоне", RideSettingsCopy.FILTER_HINT)
    }

    @Test
    fun `the link row shows state and whole frame seconds without a frame it shows a dash`() {
        assertEquals("Есть связь · 0 с", RideSettingsCopy.linkLine(LinkIndicator.Live, 0))
        assertEquals("Есть связь · 1 с", RideSettingsCopy.linkLine(LinkIndicator.Live, 1))
        assertEquals("Устарела · 4 с", RideSettingsCopy.linkLine(LinkIndicator.Stale, 4))
        assertEquals("Связи нет · 12 с", RideSettingsCopy.linkLine(LinkIndicator.NoLink, 12))
        assertEquals("Связи нет · —", RideSettingsCopy.linkLine(LinkIndicator.NoLink, null))
    }

    @Test
    fun `high contrast has an explicit on and off label`() {
        assertEquals("Вкл", RideSettingsCopy.HIGH_CONTRAST_ON)
        assertEquals("Выкл", RideSettingsCopy.HIGH_CONTRAST_OFF)
    }
}
