package com.velocompanion.companion.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The numeric retry series of ADR-010, proved without a radio. */
class ReconnectScheduleTest {

    private val config = AutoConnectPolicyConfig(jitterFraction = 0.20)

    @Test
    fun `the series is one two four eight fifteen and then stays at fifteen`() {
        val schedule = ReconnectSchedule(config) { 0.0 }

        assertEquals(
            listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 15_000L, 15_000L),
            List(7) { schedule.consumeDelayMillis() },
        )
    }

    @Test
    fun `peek and consume use the same jitter draw and the step advances only on consume`() {
        var draws = 0
        val schedule = ReconnectSchedule(config) {
            draws++
            -0.2
        }

        val peeked = schedule.peekDelayMillis()
        val consumed = schedule.consumeDelayMillis()

        assertEquals(peeked, consumed)
        assertEquals(1, draws, "one draw per step, not one per peek")
        assertEquals(800L, consumed)
        assertEquals(1_600L, schedule.peekDelayMillis())
    }

    @Test
    fun `every step is within plus or minus twenty percent and the ceiling is fifteen seconds`() {
        val low = ReconnectSchedule(config) { -0.2 }
        val high = ReconnectSchedule(config) { 0.2 }

        assertEquals(
            listOf(800L, 1_600L, 3_200L, 6_400L, 12_000L),
            List(5) { low.consumeDelayMillis() },
        )
        assertEquals(
            listOf(1_200L, 2_400L, 4_800L, 9_600L, 15_000L),
            List(5) { high.consumeDelayMillis() },
        )
        assertTrue(high.consumeDelayMillis() <= 15_000L, "the 15 s ceiling is never crossed")
    }

    @Test
    fun `the default random jitter stays inside the bounds`() {
        val schedule = ReconnectSchedule(config)
        val bases = listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L)
        repeat(20) {
            schedule.reset()
            bases.forEach { base ->
                val delay = schedule.consumeDelayMillis()
                val lower = (base * 0.8).toLong()
                val upper = minOf((base * 1.2).toLong(), 15_000L)
                assertTrue(delay in lower..upper, "$delay outside $lower..$upper for base $base")
            }
        }
    }

    @Test
    fun `reset starts the series at one second again`() {
        val schedule = ReconnectSchedule(config) { 0.0 }
        repeat(3) { schedule.consumeDelayMillis() }

        schedule.reset()

        assertEquals(1_000L, schedule.consumeDelayMillis())
    }
}
