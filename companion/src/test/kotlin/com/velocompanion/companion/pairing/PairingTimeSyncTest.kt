package com.velocompanion.companion.pairing

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.TimeSyncPayload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** E01-REQ-59/60 through the session model: fifty-eight bytes in, offset out. */
class PairingTimeSyncTest {

    @Test
    fun `time_sync asks immediately on a live link and every thirty seconds after`() {
        val fixture = PairingClientFixture().bondAndConnect(nowMillis = 0)
        fixture.live(nowMillis = 0)

        val first = fixture.client.timeSyncTick(0).single()
        assertEquals(0L, assertIs<TimeSyncPayload>(first.payload).t0Millis)
        assertTrue(fixture.client.timeSyncTick(29_999).isEmpty())
        val second = fixture.client.timeSyncTick(30_000).single()
        assertEquals(30_000L, assertIs<TimeSyncPayload>(second.payload).t0Millis)
    }

    @Test
    fun `time_sync waits for the identity gate and the live link`() {
        val fixture = PairingClientFixture().searching().found(bonded = true, nowMillis = 0)
        // The link is not live and the identity exchange is still running.
        assertTrue(fixture.client.timeSyncTick(0).isEmpty())
    }

    @Test
    fun `four responses adopt the offset of the lowest round trip`() {
        val fixture = PairingClientFixture().bondAndConnect(nowMillis = 0)
        fixture.live(nowMillis = 0)
        val asks = listOf(0L, 30_000L, 60_000L, 90_000L)
        val responses = listOf(
            Triple(10L, 100L, 10L), // rtt 10, offset 95
            Triple(30_050L, 30_100L, 50L), // rtt 50, offset 75
            Triple(60_004L, 60_100L, 4L), // rtt 4, offset 98
            Triple(90_020L, 90_190L, 20L), // rtt 20, offset 180
        )
        asks.forEachIndexed { index, askedAt ->
            fixture.client.timeSyncTick(askedAt)
            val (receivedAt, primaryTime, _) = responses[index]
            fixture.client.onFrame(
                Frame(
                    seq = index + 1,
                    payload = TimeSyncPayload(t0Millis = askedAt, t1Millis = primaryTime),
                ),
                nowMillis = receivedAt,
            )
            if (index < 3) assertNull(fixture.client.adoptedOffsetMillis)
        }

        assertEquals(4, fixture.client.timeSyncExchanges)
        assertEquals(20L, fixture.client.timeSyncLastRttMillis)
        assertEquals(98L, fixture.client.adoptedOffsetMillis)
    }
}
