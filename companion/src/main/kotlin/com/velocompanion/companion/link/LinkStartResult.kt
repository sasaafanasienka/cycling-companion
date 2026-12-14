package com.velocompanion.companion.link

/** Чем кончилась попытка поднять линк; значение, а не исключение (INV-5). */
sealed interface LinkStartResult {

    data object Started : LinkStartResult

    /**
     * Отказ с причиной и, когда он пришёл от платформы, её кодом.
     *
     * [code] — сырое значение `ScanCallback`/`AdvertiseCallback`: райдеру оно не
     * показывается текстом, но обязано попасть в состояние, иначе «система не
     * дала» и «слишком много реклам» неразличимы и в диагностике, и в журнале.
     * `null` — отказ, у которого кода нет (нет адаптера, нет разрешения).
     */
    data class Refused(val cause: LinkStartFailure, val code: Int? = null) : LinkStartResult
}

/** Почему линк не поднялся. */
enum class LinkStartFailure {

    PERMISSION_DENIED,
    BLUETOOTH_OFF,
    NO_ADAPTER,
    NO_LE_ADVERTISER,

    /** Отказ платформы без более точной причины (не удалось открыть сервер и т.п.). */
    START_FAILED,

    /** `leScanner.startScan(...)` вернул `false` — поиск не начался (R39). */
    SCAN_REFUSED,

    /** Система троттлит скан: пять запусков в 30 секунд или код `SCANNING_TOO_FREQUENTLY`. */
    SCAN_THROTTLED,

    /** `ADVERTISE_FAILED_TOO_MANY_ADVERTISERS`: в системе уже слишком много реклам. */
    ADVERTISE_TOO_MANY_ADVERTISERS,

    /** `ADVERTISE_FAILED_INTERNAL_ERROR`: стек не смог включить рекламу. */
    ADVERTISE_INTERNAL_ERROR,

    /** `ADVERTISE_FAILED_DATA_TOO_LARGE`: наша реклама не влезла в пакет. */
    ADVERTISE_DATA_TOO_LARGE,
}
