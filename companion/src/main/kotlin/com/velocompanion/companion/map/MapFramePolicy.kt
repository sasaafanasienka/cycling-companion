package com.velocompanion.companion.map

/**
 * Кадр карты, определяющий частоту перерисовки (E03-REQ-49..51, AD-10, OKR-3).
 *
 * Политика чистая и проверяется на JVM: в движении карта рисуется не реже
 * 15 fps, стоя — не чаще 5 fps, а при выключенном экране не перерисовывается
 * вовсе. Само применение к `MapView` живёт в [MapFramePolicy]; аппаратный
 * замер AS-6 остаётся стенду S4 и здесь не заявляется.
 */
object MapFramePolicy {

    const val MOVING_MAX_FPS: Int = 15
    const val STATIONARY_MAX_FPS: Int = 5
    const val SCREEN_OFF_FPS: Int = 0

    /** Верхняя граница частоты кадров карты по факту движения и экрана. */
    fun maxFps(moving: Boolean, screenOn: Boolean): Int = when {
        !screenOn -> SCREEN_OFF_FPS
        moving -> MOVING_MAX_FPS
        else -> STATIONARY_MAX_FPS
    }
}
