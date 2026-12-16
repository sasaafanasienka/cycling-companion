package com.velocompanion.companion.ride

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Тональность карты — настройка райдера, независимая от темы интерфейса
 * (E02-REQ-116). Тема интерфейса всегда тёмная; светлой бывает только карта.
 */
enum class MapTone {
    Dark,
    Light,
}

/**
 * Три настройки райдера: тональность карты, высокий контраст и яркость
 * (E02-REQ-114, 115, 119, 120, 122).
 *
 * Значения по умолчанию — тёмная карта, обычный контраст и 75 % яркости.
 * Диапазон яркости — 20–100 % (E02-REQ-120); [sanitizeBrightness] — одна
 * функция приведения для загрузки из хранилища и для слайдера.
 */
data class RideSettings(
    val mapTone: MapTone = MapTone.Dark,
    val highContrast: Boolean = false,
    val brightnessPercent: Int = BRIGHTNESS_DEFAULT_PERCENT,
) {

    init {
        require(brightnessPercent in BRIGHTNESS_MIN_PERCENT..BRIGHTNESS_MAX_PERCENT) {
            "яркость вне диапазона 20–100 %: $brightnessPercent"
        }
    }

    companion object {

        const val BRIGHTNESS_MIN_PERCENT: Int = 20
        const val BRIGHTNESS_MAX_PERCENT: Int = 100
        const val BRIGHTNESS_DEFAULT_PERCENT: Int = 75

        fun sanitizeBrightness(percent: Int): Int =
            percent.coerceIn(BRIGHTNESS_MIN_PERCENT, BRIGHTNESS_MAX_PERCENT)
    }
}

/** Хранилище настроек райдера; JVM-тест подставляет свою реализацию. */
interface RideSettingsStore {

    fun load(): RideSettings

    fun save(settings: RideSettings)
}

/**
 * Хранение настроек в `SharedPreferences` с версией схемы (E02-AS-8).
 *
 * DataStore-семантика (переживание перезапуска и версия схемы) сохранена, но
 * новой зависимости нет: `companion` уже хранит запись пары в schema-versioned
 * `SharedPreferences` (`AndroidPairingRecordStore`). Неизвестная схема,
 * отсутствующие ключи и мусор в значениях дают безопасные умолчания, а не
 * падение.
 */
class SharedPreferencesRideSettingsStore(
    private val prefs: SharedPreferences,
) : RideSettingsStore {

    override fun load(): RideSettings {
        if (prefs.getInt(KEY_SCHEMA, 0) != SCHEMA_VERSION) return RideSettings()
        val tone = when (prefs.getString(KEY_TONE, null)) {
            TONE_DARK -> MapTone.Dark
            TONE_LIGHT -> MapTone.Light
            else -> MapTone.Dark
        }
        val highContrast = prefs.getBoolean(KEY_HIGH_CONTRAST, false)
        val brightness = RideSettings.sanitizeBrightness(
            prefs.getInt(KEY_BRIGHTNESS, RideSettings.BRIGHTNESS_DEFAULT_PERCENT),
        )
        return RideSettings(
            mapTone = tone,
            highContrast = highContrast,
            brightnessPercent = brightness,
        )
    }

    override fun save(settings: RideSettings) {
        prefs.edit {
            putInt(KEY_SCHEMA, SCHEMA_VERSION)
            putString(KEY_TONE, if (settings.mapTone == MapTone.Light) TONE_LIGHT else TONE_DARK)
            putBoolean(KEY_HIGH_CONTRAST, settings.highContrast)
            putInt(KEY_BRIGHTNESS, RideSettings.sanitizeBrightness(settings.brightnessPercent))
        }
    }

    companion object {

        /** Имя файла настроек райдера в `SharedPreferences`. */
        const val PREFS_NAME: String = "velocompanion.settings"

        const val SCHEMA_VERSION: Int = 1
        const val KEY_SCHEMA: String = "schema_version"
        const val KEY_TONE: String = "map_tone"
        const val KEY_HIGH_CONTRAST: String = "high_contrast"
        const val KEY_BRIGHTNESS: String = "brightness_percent"
        const val TONE_DARK: String = "dark"
        const val TONE_LIGHT: String = "light"
    }
}

/**
 * Единственный владелец настроек в процессе: отдаёт `StateFlow` и пишет каждое
 * изменение в [store]. Перезапуск процесса — это новый экземпляр над тем же
 * хранилищем, поэтому значения возвращаются (E02-REQ-122).
 */
class RideSettingsRepository(
    private val store: RideSettingsStore,
) {

    private val _settings = MutableStateFlow(store.load())

    val settings: StateFlow<RideSettings> = _settings.asStateFlow()

    fun setMapTone(tone: MapTone) {
        update { it.copy(mapTone = tone) }
    }

    fun setHighContrast(enabled: Boolean) {
        update { it.copy(highContrast = enabled) }
    }

    fun setBrightnessPercent(percent: Int) {
        update { it.copy(brightnessPercent = RideSettings.sanitizeBrightness(percent)) }
    }

    /** Применить готовый набор настроек (колбэк из [RideSession]); значение сохраняется один раз. */
    fun apply(settings: RideSettings) {
        update { settings }
    }

    private fun update(transform: (RideSettings) -> RideSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        store.save(next)
    }
}
