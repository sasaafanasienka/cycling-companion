package com.velocompanion.companion.ride

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Оконный порт (E02-REQ-120, 121, 126): проценты яркости доходят до атрибутов
 * окна как 0.20–1.00, а экран держится флагом `FLAG_KEEP_SCREEN_ON`, без
 * wakelock'а — у порта нет такого метода вовсе.
 */
class RideWindowTest {

    @Test
    fun `twenty seventy five and one hundred percent reach the window attributes`() {
        val port = FakeWindowPort()

        RideWindowRule.apply(port, layoutVisible = true, brightnessPercent = 20)
        assertEquals(0.20f, port.brightness.last(), 0.0001f)
        assertTrue(port.keepScreenOn.last())

        RideWindowRule.apply(port, layoutVisible = true, brightnessPercent = 75)
        assertEquals(0.75f, port.brightness.last(), 0.0001f)

        RideWindowRule.apply(port, layoutVisible = true, brightnessPercent = 100)
        assertEquals(1.00f, port.brightness.last(), 0.0001f)
        assertTrue(port.keepScreenOn.all { it }, "экран поездки держится флагом на каждом применении")
    }

    @Test
    fun `values outside twenty to one hundred percent are clamped before the window`() {
        val port = FakeWindowPort()

        RideWindowRule.applyBrightness(port, 5)
        assertEquals(0.20f, port.brightness.last(), 0.0001f)

        RideWindowRule.applyBrightness(port, 500)
        assertEquals(1.00f, port.brightness.last(), 0.0001f)

        assertTrue(port.keepScreenOn.isEmpty(), "смена яркости не трогает флаг экрана")
    }

    @Test
    fun `the screen flag is cleared when the ride layout is no longer visible`() {
        val port = FakeWindowPort()

        RideWindowRule.apply(port, layoutVisible = false, brightnessPercent = 75)
        assertFalse(port.keepScreenOn.last())
        assertEquals(0.75f, port.brightness.last(), 0.0001f)
        assertTrue(port.keepScreenOn.none { it })
    }

    @Test
    fun `the android window implementation uses the keep-screen-on flag and brightness attributes`() {
        val source = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt",
        ).readText()

        assertTrue(source.contains("class AndroidRideWindow"))
        assertTrue(source.contains("FLAG_KEEP_SCREEN_ON"))
        assertTrue(source.contains("screenBrightness"))
        assertTrue(source.contains("window.attributes"))
        assertFalse(source.contains("PowerManager"))
        assertFalse(source.contains("newWakeLock"))
    }

    private class FakeWindowPort : RideWindowPort {

        val keepScreenOn: MutableList<Boolean> = mutableListOf()
        val brightness: MutableList<Float> = mutableListOf()

        override fun setKeepScreenOn(enabled: Boolean) {
            keepScreenOn += enabled
        }

        override fun setScreenBrightness(value: Float) {
            brightness += value
        }
    }

    private fun projectFile(relative: String): java.io.File {
        var dir = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = java.io.File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }
}
