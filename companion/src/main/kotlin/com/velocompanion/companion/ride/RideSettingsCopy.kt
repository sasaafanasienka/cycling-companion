package com.velocompanion.companion.ride

/** Микрокопия шторки настроек и её строк (E02-REQ-114..125). */
object RideSettingsCopy {

    const val MAP_TONE_LABEL = "Карта"
    const val MAP_TONE_DARK = "Тёмная"
    const val MAP_TONE_LIGHT = "Светлая"

    const val HIGH_CONTRAST_LABEL = "Высокий контраст"
    const val HIGH_CONTRAST_ON = "Вкл"
    const val HIGH_CONTRAST_OFF = "Выкл"

    const val BRIGHTNESS_LABEL = "Яркость экрана"

    const val FILTER_LABEL = "Фильтр"
    const val FILTER_HINT = "меняется на основном телефоне"
    const val FILTER_FALLBACK = "как на основном телефоне"
    const val FILTER_ALL_APPS = "Все приложения"
    const val FILTER_CALLS_ONLY = "Только звонки"
    const val FILTER_FAVOURITES = "Избранные"

    const val LINK_LABEL = "Связь"
    const val LINK_LIVE = "Есть связь"
    const val LINK_STALE = "Устарела"
    const val LINK_NO_LINK = "Связи нет"
    const val LINK_NO_FRAME = "—"

    /**
     * Байт `verdict` последнего кадра `notification` — единственный источник
     * строки «Фильтр: …» (ADR-009, R17). Значения 1/2/3 — порядок списка R17
     * («все приложения → только звонки → избранные»); всё остальное, включая
     * отсутствие кадра, честно говорит «как на основном телефоне», а не
     * угадывает. E04 владеет продюсером фильтра и может выровнять эти
     * константы в одном месте, не трогая шторку.
     */
    const val VERDICT_ALL_APPS: Int = 1
    const val VERDICT_CALLS_ONLY: Int = 2
    const val VERDICT_FAVOURITES: Int = 3

    fun mapToneLabel(tone: MapTone): String = when (tone) {
        MapTone.Dark -> MAP_TONE_DARK
        MapTone.Light -> MAP_TONE_LIGHT
    }

    fun brightnessLabel(percent: Int): String = "${RideSettings.sanitizeBrightness(percent)}%"

    fun filterLabel(verdict: Int?): String = when (verdict) {
        VERDICT_ALL_APPS -> FILTER_ALL_APPS
        VERDICT_CALLS_ONLY -> FILTER_CALLS_ONLY
        VERDICT_FAVOURITES -> FILTER_FAVOURITES
        else -> FILTER_FALLBACK
    }

    fun linkStateLabel(link: LinkIndicator): String = when (link) {
        LinkIndicator.Live -> LINK_LIVE
        LinkIndicator.Stale -> LINK_STALE
        LinkIndicator.NoLink -> LINK_NO_LINK
    }

    /**
     * Состояние связи и возраст кадра: «Есть связь · 1 с», «Связи нет · 4 с».
     * Возраст — целые секунды; без применённого кадра честный прочерк «—».
     */
    fun linkLine(link: LinkIndicator, frameAgeSeconds: Long?): String {
        val age = frameAgeSeconds?.let { "$it с" } ?: LINK_NO_FRAME
        return "${linkStateLabel(link)} · $age"
    }
}

/** Строки шторки и признак «только чтение» (E02-REQ-123..125). */
enum class SettingsRowId {
    MapTone,
    HighContrast,
    Brightness,
    Filter,
    Link,
}

data class SettingsRowSpec(
    val id: SettingsRowId,
    val label: String,
    val readOnly: Boolean,
)

/**
 * Единственный список строк шторки: три настройки и две строки только для
 * чтения. Профиля экрана или переключателя профилей здесь нет и быть не может
 * (E02-REQ-123): набор строк — это и есть весь состав шторки.
 */
object SettingsSheetModel {

    val ROWS: List<SettingsRowSpec> = listOf(
        SettingsRowSpec(SettingsRowId.MapTone, RideSettingsCopy.MAP_TONE_LABEL, readOnly = false),
        SettingsRowSpec(
            SettingsRowId.HighContrast,
            RideSettingsCopy.HIGH_CONTRAST_LABEL,
            readOnly = false,
        ),
        SettingsRowSpec(
            SettingsRowId.Brightness,
            RideSettingsCopy.BRIGHTNESS_LABEL,
            readOnly = false,
        ),
        SettingsRowSpec(SettingsRowId.Filter, RideSettingsCopy.FILTER_LABEL, readOnly = true),
        SettingsRowSpec(SettingsRowId.Link, RideSettingsCopy.LINK_LABEL, readOnly = true),
    )
}
