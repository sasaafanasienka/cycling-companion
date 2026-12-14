package com.velocompanion.primary.link

/**
 * Коды `AdvertiseCallback` как значения — без радио, чтобы отказ рекламы
 * проверялся на JVM (R41, R42).
 *
 * `onStartFailure(code)` — единственное место, где система говорит, почему
 * реклама не пошла. Выброшенный код означает один текст «не удалось» на три
 * разные причины, и райдер не понимает, что делать: закрыть чужие приложения с
 * Bluetooth, обновить приложение или просто повторить.
 */

/** Значения `android.bluetooth.le.AdvertiseCallback`; числами, чтобы не тянуть платформу в JVM-тест. */
object AdvertiseCode {

    /** `ADVERTISE_FAILED_DATA_TOO_LARGE`: пакет рекламы не влез. */
    const val DATA_TOO_LARGE: Int = 1

    /** `ADVERTISE_FAILED_TOO_MANY_ADVERTISERS`: в системе уже максимум реклам. */
    const val TOO_MANY_ADVERTISERS: Int = 2

    /** `ADVERTISE_FAILED_ALREADY_STARTED`: на этом колбэке реклама уже идёт. */
    const val ALREADY_STARTED: Int = 3

    /** `ADVERTISE_FAILED_INTERNAL_ERROR`: стек не смог включить рекламу. */
    const val INTERNAL_ERROR: Int = 4

    /** `ADVERTISE_FAILED_FEATURE_UNSUPPORTED`: адаптер не умеет рекламу. */
    const val FEATURE_UNSUPPORTED: Int = 5
}

/**
 * Причина отказа рекламы по коду `onStartFailure`.
 *
 * Три исхода, три разных ответа: «слишком много реклам — закройте другие
 * приложения с Bluetooth», «система не смогла включить рекламу, повторите» и
 * неподдерживаемая реклама, которая не лечится повтором. Код при этом
 * сохраняется рядом — в [LinkStartResult.Refused.code] — для диагностики.
 */
fun advertiseFailure(code: Int): LinkStartFailure = when (code) {
    AdvertiseCode.TOO_MANY_ADVERTISERS -> LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS
    AdvertiseCode.DATA_TOO_LARGE -> LinkStartFailure.ADVERTISE_DATA_TOO_LARGE
    AdvertiseCode.FEATURE_UNSUPPORTED -> LinkStartFailure.NO_LE_ADVERTISER
    AdvertiseCode.ALREADY_STARTED, AdvertiseCode.INTERNAL_ERROR -> LinkStartFailure.ADVERTISE_INTERNAL_ERROR
    else -> LinkStartFailure.START_FAILED
}
