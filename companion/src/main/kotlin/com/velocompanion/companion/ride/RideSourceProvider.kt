package com.velocompanion.companion.ride

/**
 * Настройки источника кадров для проверочных прогонов на эмуляторе.
 *
 * В продуктовой сборке флаги не читает никто: живой источник — [CompanionRideFeed]
 * из линка. `demoStream` понимает только отладочная проводка: без него даже в
 * debug экран получает живые кадры, а не фейк (E01-REQ-68, INV-13).
 */
data class RideSourceOptions(
    val demoCard: Boolean = false,
    val demoStrip: Boolean = false,
    val versionIncompatible: Boolean = false,
    val noLink: Boolean = false,
    /**
     * Высокий контраст: раствор карты 24dp и линии 2dp (E02-REQ-60). В продуктовой
     * сборке флаг ставит настройка райдера из s06, а не интент.
     */
    val highContrast: Boolean = false,
    /** Только debug: включить демо-фейк вместо живого потока из линка. */
    val demoStream: Boolean = false,
    /** Только debug вместе с [demoStream]: стоячая поездка 0 км/ч для скриншота. */
    val stationary: Boolean = false,
    /**
     * Только debug вместе с [demoStream]: живой поток кадров, затем пауза
     * длиннее 3 с (stale) и возобновление потока (снятие меток).
     */
    val demoStale: Boolean = false,
    /**
     * Только debug вместе с [demoStream]: живой поток кадров, затем
     * `ride_control(end)` и остановка потока.
     */
    val demoEnd: Boolean = false,
    /**
     * Только debug вместе с [demoStream]: один кадр `notification` с
     * `verdict = 2`, чтобы строка фильтра в шторке показала значение из
     * `verdict` до `E04` (E02-REQ-124).
     */
    val demoFilter: Boolean = false,
    /**
     * Только debug вместе с [demoStream]: сценарий уведомлений для скриншотов
     * (`burst`, `updated`, `removed`, `long`, `swipe`). В продуктовой сборке
     * флаг не читает никто; кадры идут через реальный `:protocol` и
     * `CompanionRideFeed`, как и в других отладочных сценариях.
     */
    val demoNotification: String? = null,
    /**
     * Только debug вместе с [demoStream]: сценарий карточки плеера E05 s01
     * (`card`, `paused`, `unknown`, `none`, `long`, `preempt`, `pending`).
     * В продуктовой сборке флаг не читает никто; кадры идут через реальный
     * `:protocol` и `CompanionRideFeed`.
     */
    val demoMedia: String? = null,
    /**
     * Только debug вместе с [demoStream]: движущийся ряд `position` (puck и
     * линия поездки) для проверки карты E03 s02 на эмуляторе. В продуктовой
     * сборке флаг не читает никто.
     */
    val demoPosition: Boolean = false,
    /**
     * Только debug вместе с [demoStream]: ссылка потеряна, затем primary
     * возвращается с позицией дальше 300 м от показанной (E03 s03). В
     * продуктовой сборке флаг не читает никто.
     */
    val demoFallback: Boolean = false,
)

/**
 * Точка подключения источника кадров к экрану поездки.
 *
 * Живой путь — [CompanionRideRuntime.feed]: `CompanionPairingGraph` кладёт в
 * него принятые `telemetry` и `ride_control` из линка, поэтому и release, и
 * debug без флага показывают реальные данные (E01-REQ-68). Отладочная
 * проводка может зарегистрировать фейк, но только за флагом `demo_stream` и
 * только в `src/debug`; в release такого класса нет.
 */
object RideSourceProvider {

    @Volatile
    private var factory: ((RideSourceOptions) -> RideFrameSource)? = null

    /** Экран поездки доступен: живой источник есть всегда (s08). */
    val isAvailable: Boolean
        get() = true

    fun register(creator: (RideSourceOptions) -> RideFrameSource) {
        factory = creator
    }

    fun create(options: RideSourceOptions): RideFrameSource =
        factory?.invoke(options) ?: CompanionRideRuntime.feed
}
