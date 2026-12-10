package com.velocompanion.protocol

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Длины строк в кадрах — в байтах UTF-8, а не в символах, и обрезка идёт по
 * границе символа (E01-REQ-33): половина кириллической буквы или эмодзи в
 * кадр не попадает никогда.
 */
object Utf8 {

    /** Длина строки в байтах UTF-8 без промежуточного массива. */
    fun byteLength(value: String): Int {
        var total = 0
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            total += encodedLength(codePoint)
            index += Character.charCount(codePoint)
        }
        return total
    }

    /**
     * Обрезает строку до [maxBytes] байт UTF-8, не разрывая code point.
     * Если строка уже помещается — возвращается она сама.
     */
    fun truncate(value: String, maxBytes: Int): String {
        require(maxBytes >= 0) { "maxBytes < 0: $maxBytes" }
        if (byteLength(value) <= maxBytes) return value
        val builder = StringBuilder(value.length)
        var used = 0
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            val length = encodedLength(codePoint)
            if (used + length > maxBytes) break
            builder.appendCodePoint(codePoint)
            used += length
            index += Character.charCount(codePoint)
        }
        return builder.toString()
    }

    /**
     * Строгий UTF-8: битые байты — это `null`, а не молчаливая замена на U+FFFD.
     * Кодек превращает такой `null` в `Malformed` (E01-REQ-31).
     */
    fun decodeStrict(bytes: ByteArray): String? =
        try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            null
        }

    private fun encodedLength(codePoint: Int): Int = when {
        codePoint <= 0x7F -> 1
        codePoint <= 0x7FF -> 2
        codePoint <= 0xFFFF -> 3
        else -> 4
    }
}
