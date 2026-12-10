package com.velocompanion.protocol

import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Детерминированный фаззинг декодера: тысячи массивов случайной длины и
 * содержимого с фиксированным seed. Проверяется два свойства: `decode` никогда
 * не бросает (возвращает значение `DecodeResult`) и двигает ровно один счётчик
 * на каждый отброс, ни одного — на успешный разбор.
 */
class DecoderFuzzTest {

    private companion object {
        const val SEED: Int = 20261210
        const val ITERATIONS: Int = 5_000
        const val MAX_LENGTH: Int = 200
        const val SEQUENCE_LENGTH: Int = 200
    }

    @Test
    fun `decode always returns a result and counts exactly one failure reason`() {
        val random = Random(SEED)
        repeat(ITERATIONS) { iteration ->
            val bytes = ByteArray(random.nextInt(MAX_LENGTH + 1)) { random.nextInt(256).toByte() }
            val counters = DecodeCounters()
            val result = FrameCodec.decode(bytes, counters)
            val bumped = counters.totals().values.sum()
            val context = "итерация $iteration, длина ${bytes.size}"
            if (result is DecodeResult.Decoded) {
                assertEquals(0, bumped, "успешный разбор не двигает счётчики: $context")
            } else {
                assertTrue(result is DecodeResult.UnknownType ||
                    result is DecodeResult.UnsupportedVersion ||
                    result is DecodeResult.Malformed ||
                    result is DecodeResult.Oversize, "неизвестный исход: $context")
                assertEquals(1, bumped, "ровно один счётчик на отброс: $context ${counters.totals()}")
            }
        }
    }

    @Test
    fun `same seed produces the same decode sequence`() {
        val first = decodeSequence()
        val second = decodeSequence()
        assertEquals(SEQUENCE_LENGTH, first.size)
        assertEquals(first, second, "seed ${SEED} должен давать одну последовательность результатов")
    }

    /** Детерминированная серия результатов: хешируется кодек, а не генератор. */
    private fun decodeSequence(): List<String> {
        val random = Random(SEED)
        return List(SEQUENCE_LENGTH) {
            val bytes = ByteArray(random.nextInt(MAX_LENGTH + 1)) { random.nextInt(256).toByte() }
            describe(FrameCodec.decode(bytes))
        }
    }

    private fun describe(result: DecodeResult): String = when (result) {
        is DecodeResult.Decoded -> "decoded:${Hex.encode(FrameCodec.encode(result.frame))}"
        DecodeResult.UnknownType -> "unknown_type"
        DecodeResult.UnsupportedVersion -> "unsupported_version"
        DecodeResult.Malformed -> "malformed"
        DecodeResult.Oversize -> "oversize"
    }
}
