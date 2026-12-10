package com.velocompanion.protocol

/**
 * Ограничитель `hello`: не более одного кадра в 5 секунд при неизвестном major
 * (E01-REQ-28, AD-5).
 *
 * Времени внутри контракта нет — вызывающий передаёт `nowMillis` своих
 * монотонных часов. Состояние живёт у приложения, не у модуля.
 */
class HelloRateLimiter(private val windowMillis: Long = MIN_INTERVAL_MILLIS) {

    init {
        require(windowMillis > 0) { "окно hello должно быть положительным: $windowMillis" }
    }

    private var lastAllowedMillis: Long? = null

    /** `true`, если `hello` можно отправить сейчас; отметка ставится только на `true`. */
    fun allow(nowMillis: Long): Boolean {
        val last = lastAllowedMillis
        if (last != null && nowMillis - last < windowMillis) return false
        lastAllowedMillis = nowMillis
        return true
    }

    companion object {
        /** Не чаще одного `hello` в 5 с. */
        const val MIN_INTERVAL_MILLIS: Long = 5_000L
    }
}
