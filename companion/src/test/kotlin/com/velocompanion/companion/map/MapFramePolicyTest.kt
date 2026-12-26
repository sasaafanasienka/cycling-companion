package com.velocompanion.companion.map

import org.junit.Test
import kotlin.test.assertEquals

/**
 * Политика перерисовки карты (E03-REQ-49..51, AD-10, OKR-3): 15 fps в
 * движении, не больше 5 fps стоя, ноль перерисовок при выключенном экране.
 * Аппаратный замер AS-6 остаётся стенду S4.
 */
class MapFramePolicyTest {

    @Test
    fun `moving redraws at fifteen frames per second`() {
        assertEquals(15, MapFramePolicy.maxFps(moving = true, screenOn = true))
        assertEquals(MapFramePolicy.MOVING_MAX_FPS, MapFramePolicy.maxFps(moving = true, screenOn = true))
    }

    @Test
    fun `stationary redraws at five frames per second or lower`() {
        assertEquals(5, MapFramePolicy.maxFps(moving = false, screenOn = true))
        assertEquals(MapFramePolicy.STATIONARY_MAX_FPS, MapFramePolicy.maxFps(moving = false, screenOn = true))
    }

    @Test
    fun `screen off stops map redraws regardless of motion`() {
        assertEquals(0, MapFramePolicy.maxFps(moving = true, screenOn = false))
        assertEquals(0, MapFramePolicy.maxFps(moving = false, screenOn = false))
    }
}
