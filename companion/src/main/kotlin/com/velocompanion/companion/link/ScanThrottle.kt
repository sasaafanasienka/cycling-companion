package com.velocompanion.companion.link

/**
 * Коды `ScanCallback` как значения и бюджет скана — без радио, чтобы отказ
 * поиска проверялся на JVM (R39, R47).
 *
 * Android отдаёт две формы отказа: `startScan(...)` возвращает `false`, когда
 * запуск не принят (в том числе при исчерпанном бюджете), а `onScanFailed(code)`
 * приходит, когда поиск уже был принят и упал. Обе обязаны стать явным
 * состоянием: без этого экран показывает «Ищем…», хотя искать уже нечего.
 */

/** Значения `android.bluetooth.le.ScanCallback`; записаны числами, чтобы не тянуть платформу в JVM-тест. */
object ScanCode {

    /** `SCAN_FAILED_ALREADY_STARTED`: этот колбэк уже ищет. */
    const val ALREADY_STARTED: Int = 1

    /** `SCAN_FAILED_APPLICATION_REGISTRATION_FAILED`: стек не смог зарегистрировать приложение. */
    const val APPLICATION_REGISTRATION_FAILED: Int = 2

    /** `SCAN_FAILED_INTERNAL_ERROR`. */
    const val INTERNAL_ERROR: Int = 3

    /** `SCAN_FAILED_FEATURE_UNSUPPORTED`: адаптер не умеет скан. */
    const val FEATURE_UNSUPPORTED: Int = 4

    /** `SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES` (API 34). */
    const val OUT_OF_HARDWARE_RESOURCES: Int = 5

    /**
     * `SCAN_FAILED_SCANNING_TOO_FREQUENTLY` (API 34): система троттлит скан.
     *
     * На 26–33 того же достигает лимит пять запусков в 30 секунд, но кода
     * система не отдаёт: тогда троттлинг считает [ScanThrottle] по своим же
     * запускам, а не угадывается.
     */
    const val SCANNING_TOO_FREQUENTLY: Int = 6
}

/**
 * Причина отказа скана по коду `onScanFailed`.
 *
 * Всё, что не «слишком часто», для райдера одно и то же: система не дала
 * искать. Разница между регистрацией и внутренней ошибкой — это диагностика, а
 * не текст на экране, и она остаётся в [LinkStartResult.Refused.code].
 */
fun scanFailure(code: Int): LinkStartFailure = when (code) {
    ScanCode.SCANNING_TOO_FREQUENTLY -> LinkStartFailure.SCAN_THROTTLED
    else -> LinkStartFailure.SCAN_REFUSED
}

/**
 * Сколько запусков скана уже израсходовано в текущем окне (R39, R47).
 *
 * Android разрешает приложению пять запусков скана за 30 секунд; шестой
 * `startScan` возвращает `false` без объяснений. Свой бюджет не заменяет
 * платформенный, а объясняет его: если `false` пришёл, когда мы сами уже
 * израсходовали окно, причина — троттлинг, и текст на экране просит полминуты,
 * а не «повторите» без срока.
 *
 * Время приходит аргументом: часы у приложения монотонные, перевод системного
 * времени не должен ни удлинять, ни укорачивать окно.
 */
class ScanThrottle(
    private val limit: Int = WINDOW_LIMIT,
    private val windowMillis: Long = WINDOW_MILLIS,
) {

    private val startedAtMillis = ArrayDeque<Long>()

    init {
        require(limit > 0) { "limit must be positive: $limit" }
        require(windowMillis > 0L) { "window must be positive: $windowMillis" }
    }

    /** Запомнить запуск в [nowMillis]; старые запуски вне окна забываются. */
    fun record(nowMillis: Long) {
        startedAtMillis.addLast(nowMillis)
        forgetOlderThan(nowMillis)
    }

    /**
     * Сколько миллисекунд ждать до следующего запуска; `0` — можно сразу.
     *
     * Ноль также значит «бюджет не исчерпан»: именно по этому признаку
     * [`false`][startScan] от платформы читается как троттлинг.
     */
    fun retryAfterMillis(nowMillis: Long): Long {
        forgetOlderThan(nowMillis)
        if (startedAtMillis.size < limit) return 0L
        val oldest = startedAtMillis.first()
        return (oldest + windowMillis - nowMillis).coerceAtLeast(0L)
    }

    /** Бюджет израсходован: следующий запуск система, скорее всего, отклонит. */
    fun exhausted(nowMillis: Long): Boolean = retryAfterMillis(nowMillis) > 0L

    /**
     * Можно ли просить у системы скан в [nowMillis]; `null` — можно.
     *
     * Единственный отказ, который виден **до** вызова: `BluetoothLeScanner`
     * в публичном SDK возвращает `void` (не `boolean`), поэтому «система не
     * приняла запуск» до коллбэка неоткуда взять, кроме собственного бюджета.
     * Пять запусков в 30 секунд — ровно платформенный лимит, так что шестой
     * запуск отклонится гарантированно, и просить его — только жечь окно.
     */
    fun startRefusal(nowMillis: Long): LinkStartResult.Refused? =
        if (retryAfterMillis(nowMillis) > 0L) {
            LinkStartResult.Refused(LinkStartFailure.SCAN_THROTTLED)
        } else {
            null
        }

    private fun forgetOlderThan(nowMillis: Long) {
        while (startedAtMillis.isNotEmpty() && startedAtMillis.first() + windowMillis <= nowMillis) {
            startedAtMillis.removeFirst()
        }
    }

    companion object {
        /** Столько запусков в окне разрешает платформа. */
        const val WINDOW_LIMIT: Int = 5

        /** Окно платформенного лимита: 30 секунд. */
        const val WINDOW_MILLIS: Long = 30_000L
    }
}
