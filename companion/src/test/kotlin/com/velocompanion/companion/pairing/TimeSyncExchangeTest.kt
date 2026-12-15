package com.velocompanion.companion.pairing

import com.velocompanion.protocol.payload.TimeSyncPayload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `time_sync` cadence and offset choice on a virtual clock (E01-REQ-59/60). */
class TimeSyncExchangeTest {

    @Test
    fun `a request is due immediately and then every thirty seconds`() {
        val exchange = TimeSyncExchange()

        assertTrue(exchange.isDue(0))
        val first = requireNotNull(exchange.request(0))
        assertEquals(0L, first.t0Millis)
        assertEquals(0L, first.t1Millis, "a request carries no primary timestamp")
        assertFalse(exchange.isDue(29_999))
        assertTrue(exchange.isDue(30_000))
        assertNull(exchange.request(29_999))
        assertEquals(30_000L, requireNotNull(exchange.request(30_000)).t0Millis)
    }

    @Test
    fun `a reconnect forces the next request before the thirty second cadence`() {
        val exchange = TimeSyncExchange()
        exchange.request(0)

        assertFalse(exchange.isDue(10_000))
        exchange.onReconnect()
        assertTrue(exchange.isDue(10_000))
        assertEquals(10_000L, requireNotNull(exchange.request(10_000)).t0Millis)
    }

    @Test
    fun `a response computes rtt and offset and a stale t0 is ignored`() {
        val exchange = TimeSyncExchange()
        exchange.request(0)

        assertNull(exchange.onResponse(TimeSyncPayload(t0Millis = 0, t1Millis = 0), nowMillis = 20))
        val stale = exchange.onResponse(TimeSyncPayload(t0Millis = 9, t1Millis = 100), nowMillis = 20)
        assertNull(stale)

        val sample = requireNotNull(
            exchange.onResponse(TimeSyncPayload(t0Millis = 0, t1Millis = 100), nowMillis = 40),
        )
        assertEquals(40L, sample.rttMillis)
        assertEquals(80L, sample.offsetMillis)
        assertNull(exchange.adoptedOffsetMillis, "one exchange is not four")
        assertEquals(1, exchange.completedExchanges)
        assertEquals(40L, exchange.lastRttMillis)
    }

    @Test
    fun `after four exchanges the offset comes from the lowest rtt`() {
        val exchange = TimeSyncExchange(intervalMillis = 1_000)
        val responses = listOf(
            Triple(0L, 10L, 100L), // rtt 10, offset 95
            Triple(1_000L, 1_050L, 1_100L), // rtt 50, offset 75
            Triple(2_000L, 2_004L, 2_100L), // rtt 4, offset 98
            Triple(3_000L, 3_020L, 3_200L), // rtt 20, offset 190
        )
        responses.forEachIndexed { index, (sent, received, primary) ->
            assertEquals(sent, requireNotNull(exchange.request(sent)).t0Millis)
            exchange.onResponse(
                TimeSyncPayload(t0Millis = sent, t1Millis = primary),
                nowMillis = received,
            )
            if (index < 3) assertNull(exchange.adoptedOffsetMillis)
        }

        assertEquals(4, exchange.completedExchanges)
        assertEquals(98L, exchange.adoptedOffsetMillis, "the 4 ms RTT exchange wins")
        assertEquals(4, exchange.completedSamples.size)
    }

    @Test
    fun `seventy second session with a forced reconnect asks at zero thirty forty-five and after`() {
        val exchange = TimeSyncExchange()
        val sentAt = mutableListOf<Long>()

        fun exchangeAt(now: Long) {
            exchange.request(now)?.let { sentAt += now }
            exchange.onResponse(
                TimeSyncPayload(t0Millis = now, t1Millis = now + 50),
                nowMillis = now + 20,
            )
        }

        exchangeAt(0)
        exchangeAt(30_000)
        exchange.onReconnect()
        exchangeAt(45_000)
        exchangeAt(74_999)

        assertEquals(listOf(0L, 30_000L, 45_000L), sentAt)
    }
}
