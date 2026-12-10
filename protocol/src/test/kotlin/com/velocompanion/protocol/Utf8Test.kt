package com.velocompanion.protocol

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Обрезка строк строго по границе code point (E01-REQ-33). */
class Utf8Test {

    @Test
    fun `cyrillic is cut between characters not inside one`() {
        val truncated = Utf8.truncate("Привет", maxBytes = 5)
        assertEquals("Пр", truncated)
        assertEquals(4, Utf8.byteLength(truncated))
        assertEquals(4, truncated.toByteArray(Charsets.UTF_8).size)
    }

    @Test
    fun `exact byte boundary keeps whole characters`() {
        assertEquals("При", Utf8.truncate("Привет", maxBytes = 6))
        assertEquals("Приве", Utf8.truncate("Привет", maxBytes = 10))
    }

    @Test
    fun `emoji is never split in half`() {
        val truncated = Utf8.truncate("🚴🏁", maxBytes = 5)
        assertEquals("🚴", truncated)
        assertEquals(4, Utf8.byteLength(truncated))
        assertTrue(truncated.toByteArray(Charsets.UTF_8).size == 4)
    }

    @Test
    fun `string shorter than the limit is returned unchanged`() {
        assertEquals("abc", Utf8.truncate("abc", maxBytes = 10))
        assertEquals("", Utf8.truncate("abc", maxBytes = 0))
    }

    @Test
    fun `byte length counts utf8 bytes not chars`() {
        assertEquals(6, Utf8.byteLength("Аня"))
        assertEquals(3, Utf8.byteLength("abc"))
        assertEquals(4, Utf8.byteLength("🚴"))
        assertEquals(0, Utf8.byteLength(""))
    }

    @Test
    fun `strict utf8 decode rejects broken bytes`() {
        assertEquals("Привет", Utf8.decodeStrict("Привет".toByteArray(Charsets.UTF_8)))
        assertNull(Utf8.decodeStrict(byteArrayOf(0xC3.toByte())))
        assertNull(Utf8.decodeStrict(byteArrayOf(0xC3.toByte(), 0x28)))
    }
}
