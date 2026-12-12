package com.velocompanion.companion.ride

/**
 * Настройки источника кадров для проверочных прогонов на эмуляторе.
 *
 * В продуктовой сборке источник подключается к живому шву `E01` s08 и эти флаги
 * не читает никто; их понимает только отладочная проводка.
 */
data class RideSourceOptions(
    val demoCard: Boolean = false,
    val demoStrip: Boolean = false,
    val versionIncompatible: Boolean = false,
    val noLink: Boolean = false,
)

/**
 * Точка подключения источника кадров к экрану поездки.
 *
 * Пока `E01` s08 не принёс живые `telemetry` и `position`, источник регистрирует
 * только отладочная проводка в `src/debug`. В release ничего не регистрируется,
 * поэтому [create] возвращает `null`, кнопка «Экран поездки» не рисуется, а сама
 * активность закрывается: приборная панель не показывает выдуманные числа
 * (INV-13, E02-INV-3).
 */
object RideSourceProvider {

    @Volatile
    private var factory: ((RideSourceOptions) -> RideFrameSource)? = null

    /** Доступен ли экран поездки: есть ли зарегистрированный источник кадров. */
    val isAvailable: Boolean
        get() = factory != null

    fun register(creator: (RideSourceOptions) -> RideFrameSource) {
        factory = creator
    }

    fun create(options: RideSourceOptions): RideFrameSource? = factory?.invoke(options)
}
