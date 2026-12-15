package com.velocompanion.primary.pairing

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.TimeSyncPayload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** E01-REQ-59 on the primary side: echo `t0`, stamp the receive time as `t1`. */
class TimeSyncResponseTest {

    @Test
    fun `a time_sync request is answered with the echoed t0 and the primary clock`() {
        val fixture = PairingFixture()
        val request = Frame(
            seq = 7,
            payload = TimeSyncPayload(t0Millis = 0x01020304L, t1Millis = 0L),
        )

        val answers = fixture.coordinator.onFrame(request, nowMillis = 0x11121314L)

        val payload = assertIs<TimeSyncPayload>(answers.single().payload)
        assertEquals(0x01020304L, payload.t0Millis)
        assertEquals(0x11121314L, payload.t1Millis)
    }

    @Test
    fun `the primary clock is wrapped to the 32 bit wire field`() {
        val fixture = PairingFixture()
        val request = Frame(seq = 8, payload = TimeSyncPayload(t0Millis = 5L, t1Millis = 0L))

        val payload = assertIs<TimeSyncPayload>(
            fixture.coordinator.onFrame(request, nowMillis = 0x1_0000_0005L).single().payload,
        )

        assertEquals(5L, payload.t0Millis)
        assertEquals(5L, payload.t1Millis)
    }
}
