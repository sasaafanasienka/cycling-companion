package com.velocompanion.companion.map

/**
 * Источник стиля карты (E03-REQ-05..11, ADR-013).
 *
 * Стиль передаётся ссылкой, а не набором слоёв в коде: смена провайдера или
 * вида карты — это смена строки, а не переписывание экрана. Растровый стиль
 * проходит через тот же источник, кэш и состояния доступности, что и
 * векторный: URL для рендерера непрозрачен, флаг вида не хранится
 * (E03-REQ-52, 53).
 *
 * Ключ провайдера никогда не живёт здесь отдельным полем: prod-источник
 * получает готовый keyed URL из `BuildConfig`, собранного из `local.properties`
 * или окружения, и в репозиторий он не попадает (E03-REQ-10). Пустой URL в
 * prod — валидная конфигурация [requiresKey], которая даёт `NoKey`
 * (E03-REQ-11).
 */
data class MapStyleSource(
    val styleUrl: String?,
    val attribution: String,
    val requiresKey: Boolean,
    val cacheLimitMb: Long = MapStyleConfig.CACHE_LIMIT_MB,
) {

    /** URL стиля есть. В prod это означает, что keyed URL настроен. */
    val hasStyleUrl: Boolean get() = !styleUrl.isNullOrBlank()

    /** Prod-сборка без keyed URL: карта обязана показать `NoKey`. */
    val missingKey: Boolean get() = requiresKey && !hasStyleUrl

    /** Лимит дискового кэша в байтах (по умолчанию 200 МБ, E03-REQ-38). */
    val cacheLimitBytes: Long get() = cacheLimitMb * 1024L * 1024L
}

/**
 * Выбор источника стиля по сборке (E03-REQ-06..09, ADR-013): dev — публичный
 * keyless street-стиль OpenFreeMap Liberty (решение владельца 2026-12-27),
 * prod — keyed style URL из `BuildConfig`.
 *
 * `BuildConfig.MAP_STYLE_URL`/`MAP_ATTRIBUTION` заполняются из
 * `local.properties` или переменных окружения на машине сборки; значения по
 * умолчанию пустые, поэтому prod без ключа даёт `NoKey`, а ключ не может
 * оказаться в исходниках, ресурсах или git.
 */
object MapStyleConfig {

    /**
     * Публичный keyless street-стиль OpenFreeMap Liberty: без ключа и
     * регистрации (F-1, dev; решение владельца 2026-12-27).
     */
    const val DEV_STYLE_URL: String = "https://tiles.openfreemap.org/styles/liberty"

    /**
     * Атрибуция Liberty по данным стиля и OpenFreeMap: OpenMapTiles и
     * OpenStreetMap обязательны, OpenFreeMap назван как источник стиля.
     */
    const val DEV_ATTRIBUTION: String =
        "© OpenFreeMap © OpenMapTiles © OpenStreetMap contributors"

    /** Нейтральная подпись, пока prod-провайдер F-1 не назван. */
    const val PROD_FALLBACK_ATTRIBUTION: String = "© MapLibre"

    /** Лимит дискового кэша тайлов и глифов, МБ (E03-REQ-38). */
    const val CACHE_LIMIT_MB: Long = 200L

    /** Dev-сборка: публичный street-стиль OpenFreeMap Liberty, ключ не требуется. */
    fun dev(): MapStyleSource = MapStyleSource(
        styleUrl = DEV_STYLE_URL,
        attribution = DEV_ATTRIBUTION,
        requiresKey = false,
        cacheLimitMb = CACHE_LIMIT_MB,
    )

    /**
     * Prod-сборка: keyed style URL из конфигурации сборки.
     *
     * @param styleUrl keyed URL из `local.properties`/окружения; пусто — `NoKey`.
     * @param attribution подпись провайдера; пусто — нейтральная «© MapLibre».
     */
    fun prod(styleUrl: String?, attribution: String? = null): MapStyleSource = MapStyleSource(
        styleUrl = styleUrl?.trim()?.takeIf { it.isNotEmpty() },
        attribution = attribution?.trim()?.takeIf { it.isNotEmpty() } ?: PROD_FALLBACK_ATTRIBUTION,
        requiresKey = true,
        cacheLimitMb = CACHE_LIMIT_MB,
    )

    /** Источник по типу сборки: debug → dev, release → prod. */
    fun forBuild(
        isDebug: Boolean,
        prodStyleUrl: String?,
        prodAttribution: String? = null,
    ): MapStyleSource = if (isDebug) dev() else prod(prodStyleUrl, prodAttribution)
}
