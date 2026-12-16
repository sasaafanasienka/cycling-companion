package com.velocompanion.protocol

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * G2: the eighteen mandatory golden vectors of schema v2 (17 v2.0 + the v2.1
 * `ride_session`). Every case is a fixed input and a fixed expected value; the
 * expected values are not computed by the code under test. The parameterized
 * runner prints all eighteen cases in the `:protocol:test` report.
 */
@RunWith(Parameterized::class)
class GoldenVectorTest(private val vector: GoldenVector) {

    @Test
    fun `vector matches fixed expected value`() {
        assertTrue(vector.expected.isNotEmpty(), "${vector.id}: empty expected value")
        assertEquals(vector.expected, vector.actual(), "${vector.id} ${vector.name}")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun vectors(): List<GoldenVector> = GoldenVectors.all()
    }
}

/** The set of exactly eighteen vectors is itself the G2 completeness check. */
class GoldenVectorSetTest {

    @Test
    fun `exactly eighteen mandatory vectors are declared`() {
        val vectors = GoldenVectors.all()
        assertEquals(GoldenVectors.EXPECTED_COUNT, vectors.size, "number of G2 golden vectors")
        assertEquals(
            (1..GoldenVectors.EXPECTED_COUNT).map { "V%02d".format(it) },
            vectors.map { it.id },
            "vector numbering",
        )
        assertEquals(vectors.size, vectors.map { it.id }.distinct().size, "vector ids are unique")
    }
}
