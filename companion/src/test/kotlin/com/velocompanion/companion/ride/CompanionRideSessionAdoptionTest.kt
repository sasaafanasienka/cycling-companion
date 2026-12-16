package com.velocompanion.companion.ride

import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.RideSessionPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Companion adoption point for the primary's `sessionId` (E01-REQ-108,
 * ADR-015): the id comes only from `ride_session`, the same value repeated is
 * a no-op, a different value replaces it, and a v2.0 primary leaves it absent
 * while the ride keeps displaying. Journal writers are story 1.9.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CompanionRideSessionAdoptionTest {

    @Test
    fun `ride_session is decoded and exposes the primary id`() {
        val feed = CompanionRideFeed()
        val wire = FrameCodec.encode(rideSession(id = 0x0123_4567_89AB_CDEFuL))
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(wire))

        assertNull(feed.adoptedSessionId.value)
        feed.onFrame(decoded.frame)

        assertEquals(0x0123_4567_89AB_CDEFuL, feed.adoptedSessionId.value)
        assertEquals(CompanionSessionState.None, feed.sessionState.value, "ride_session alone opens no ride")
        assertEquals(12, wire.size)
        assertEquals(0x21, wire[0].toInt() and 0xFF)
    }

    @Test
    fun `a repeated id is a no-op and a different id replaces it`() = runTest {
        val feed = CompanionRideFeed()
        val seen = mutableListOf<ULong?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            feed.adoptedSessionId.collect { seen += it }
        }
        runCurrent()
        seen.clear()

        feed.onFrame(rideSession(id = 7uL))
        runCurrent()
        assertEquals(listOf<ULong?>(7uL), seen)

        feed.onFrame(rideSession(id = 7uL))
        runCurrent()
        assertEquals(listOf<ULong?>(7uL), seen, "the same value emits no new state")

        feed.onFrame(rideSession(id = 8uL))
        runCurrent()
        assertEquals(listOf<ULong?>(7uL, 8uL), seen)
        assertEquals(8uL, feed.adoptedSessionId.value)
    }

    @Test
    fun `a v2 0 primary sends no id and the ride still displays without one`() = runTest {
        val feed = CompanionRideFeed()
        val received = mutableListOf<TelemetryFrame>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            feed.telemetry.collect { received += it }
        }

        feed.onFrame(telemetry(seq = 1))
        runCurrent()

        assertNull(feed.adoptedSessionId.value, "the companion never invents an id")
        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
        assertEquals(1, received.size, "the screen still gets the ride")
        assertEquals(36, received.single().speedKmh)
    }

    @Test
    fun `a cold started companion adopts the same id on the next live link`() {
        val firstProcess = CompanionRideFeed()
        firstProcess.onFrame(rideSession(id = 4242uL))
        assertEquals(4242uL, firstProcess.adoptedSessionId.value)

        val coldProcess = CompanionRideFeed()
        assertNull(coldProcess.adoptedSessionId.value, "nothing survives in the process")
        coldProcess.onFrame(rideSession(id = 4242uL))
        assertEquals(4242uL, coldProcess.adoptedSessionId.value)
        assertEquals(firstProcess.adoptedSessionId.value, coldProcess.adoptedSessionId.value)
    }

    private fun rideSession(id: ULong, seq: Int = 1): Frame = Frame(
        version = Version.V2_1,
        seq = seq,
        payload = RideSessionPayload(sessionId = id),
    )

    private fun telemetry(seq: Int): Frame = Frame(
        seq = seq,
        payload = TelemetryPayload(
            speedCentimetersPerSecond = 1_000,
            distanceMeters = 1_000,
            elapsedSeconds = 60,
            sampledAtMillis = 60_000,
            batteryPercent = 84,
            gpsFix = TelemetryPayload.GPS_FIX_3D,
            gpsStale = false,
            rideRunning = true,
        ),
    )
}
