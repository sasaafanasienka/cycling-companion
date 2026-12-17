package com.velocompanion.primary.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The primary icon mask and digest (E04-REQ-59..61): 16×16, 1bpp, 32 bytes,
 * row-major MSB-first, alpha threshold and a stable 16-bit package digest.
 */
class NotificationIconMaskTest {

    @Test
    fun `a 16x16 argb image becomes a 32 byte row-major msb-first mask`() {
        val pixels = IntArray(16 * 16)
        pixels[0] = 0x80112233.toInt() // x=0, y=0, alpha 0x80 -> set
        pixels[15] = 0x7F112233 // x=15, y=0, alpha 0x7F -> clear
        pixels[16] = 0xFF000000.toInt() // x=0, y=1 -> set
        pixels[16 + 8] = 0xFF000000.toInt() // x=8, y=1 -> set
        pixels[15 * 16 + 15] = 0xFFFFFFFF.toInt() // x=15, y=15 -> set

        val mask = NotificationIconMask.fromArgb(pixels)

        assertEquals(32, mask.size)
        assertEquals(0x80.toByte(), mask[0], "row 0, x=0 is bit 7 of the first byte")
        assertEquals(0x00.toByte(), mask[1], "x=15 with alpha 0x7F is below the threshold")
        assertEquals(0x80.toByte(), mask[2], "row 1, x=0 starts the third byte")
        assertEquals(0x80.toByte(), mask[3], "row 1, x=8 is bit 7 of the fourth byte")
        assertEquals(0x01.toByte(), mask[31], "row 15, x=15 is bit 0 of the last byte")
    }

    @Test
    fun `transparent pixels produce an empty mask and full alpha a full one`() {
        assertTrue(NotificationIconMask.fromArgb(IntArray(256)).all { it == 0.toByte() })
        val full = NotificationIconMask.fromArgb(IntArray(256) { 0xFFFFFFFF.toInt() })
        assertTrue(full.all { it == 0xFF.toByte() })
    }

    @Test
    fun `the package digest is a stable 16-bit sha-256 prefix`() {
        assertEquals(0x65D0, NotificationIconMask.digest("com.example.chat"))
        assertEquals(0x65D0, NotificationIconMask.digest("com.example.chat"))
        assertNotEquals(
            NotificationIconMask.digest("com.example.chat"),
            NotificationIconMask.digest("com.example.other"),
        )
        val digest = NotificationIconMask.digest("com.example.chat")
        assertTrue(digest in 0..0xFFFF)
    }
}
