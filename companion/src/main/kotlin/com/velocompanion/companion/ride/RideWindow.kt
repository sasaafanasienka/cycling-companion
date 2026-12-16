package com.velocompanion.companion.ride

/**
 * Окно экрана поездки: единственные два свойства, которые нужны настройкам
 * (E02-REQ-121, 126; AD-10).
 *
 * Шов намеренно без `android.*`: JVM-тест подставляет фейковый порт и видит,
 * что яркость 20/75/100 % доходит до атрибутов окна, а экран держится флагом
 * `FLAG_KEEP_SCREEN_ON`. Wakelock сюда не входит и не может войти — у порта нет
 * такого метода.
 */
interface RideWindowPort {

    fun setKeepScreenOn(enabled: Boolean)

    fun setScreenBrightness(value: Float)
}

/** Правило окна: проценты яркости → 0.20–1.00 и флаг экрана. */
object RideWindowRule {

    fun brightnessValue(percent: Int): Float =
        RideSettings.sanitizeBrightness(percent) / 100f

    /**
     * Экран поездки виден → `FLAG_KEEP_SCREEN_ON`; яркость всегда из настроек.
     * Один вызов применяет оба факта к окну, поэтому экран не может остаться
     * без флага, пока раскладка видна (E02-REQ-126).
     */
    fun apply(port: RideWindowPort, layoutVisible: Boolean, brightnessPercent: Int) {
        port.setKeepScreenOn(layoutVisible)
        port.setScreenBrightness(brightnessValue(brightnessPercent))
    }

    /** Смена яркости на открытом экране: флаг экрана уже стоит. */
    fun applyBrightness(port: RideWindowPort, brightnessPercent: Int) {
        port.setScreenBrightness(brightnessValue(brightnessPercent))
    }
}
