package com.velocompanion.protocol

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * G2: двадцать три обязательных golden-вектора. Каждый кейс — фиксированный
 * вход и фиксированное ожидаемое значение; значения не вычисляются кодом под
 * тестом. Parameterized-runner печатает все 23 кейса в отчёте `:protocol:test`.
 */
@RunWith(Parameterized::class)
class GoldenVectorTest(private val vector: GoldenVector) {

    @Test
    fun `vector matches fixed expected value`() {
        assertTrue(vector.expected.isNotEmpty(), "${vector.id}: пустое ожидаемое значение")
        assertEquals(vector.expected, vector.actual(), "${vector.id} ${vector.name}")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun vectors(): List<GoldenVector> = GoldenVectors.all()
    }
}

/** Набор из ровно 23 векторов — сам по себе проверка полноты G2. */
class GoldenVectorSetTest {

    @Test
    fun `exactly twenty three mandatory vectors are declared`() {
        val vectors = GoldenVectors.all()
        assertEquals(GoldenVectors.EXPECTED_COUNT, vectors.size, "число golden-векторов G2")
        assertEquals(
            (1..GoldenVectors.EXPECTED_COUNT).map { "V%02d".format(it) },
            vectors.map { it.id },
            "нумерация векторов",
        )
        assertEquals(vectors.size, vectors.map { it.id }.distinct().size, "id векторов уникальны")
    }
}
