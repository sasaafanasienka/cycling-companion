package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Живой фид руля на JVM (E01-REQ-68/107, INV-13).
 *
 * Кадры проходят реальный разбор `:protocol` → `TelemetryFrame`; скорость,
 * дистанция и время берутся только из `telemetry`. Конец поездки закрывает
 * сессию и не пускает поздние кадры дальше, а руль не пересчитывает значения
 * с течением времени.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CompanionRideFeedTest {

    @Test
    fun `telemetry becomes the ride screen values and the link state`() = runTest {
        val feed = CompanionRideFeed()
        val received = collectTelemetry(feed)

        feed.onLinkUp()
        feed.onFrame(telemetry(seq = 1, speedCms = 1_000, distance = 2_500, elapsed = 120, battery = 84))

        assertEquals(1, received.size)
        val frame = received.single()
        assertEquals(36, frame.speedKmh, "10 м/с — это 36 км/ч")
        assertEquals(2_500.0, frame.distanceMeters)
        assertEquals(120_000L, frame.elapsedMillis)
        assertEquals(84, feed.link.value.primaryBattery)
        assertEquals(GpsState.ThreeD, feed.link.value.gps)
        assertTrue(feed.link.value.hasLink)
        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
    }

    @Test
    fun `ride_control end closes the session and later telemetry is ignored`() = runTest {
        val feed = CompanionRideFeed()
        val received = collectTelemetry(feed)

        feed.onFrame(telemetry(seq = 1, speedCms = 1_000, distance = 100, elapsed = 1))
        feed.onFrame(
            Frame(seq = 2, payload = RideControlPayload(RideAction.END)),
        )
        feed.onFrame(telemetry(seq = 3, speedCms = 2_000, distance = 200, elapsed = 2))
        runCurrent()

        assertEquals(CompanionSessionState.Ended, feed.sessionState.value)
        assertEquals(1, received.size, "после end ни одного кадра в экран")
        assertEquals(36, received.single().speedKmh)
    }

    @Test
    fun `a new start reopens the closed session`() = runTest {
        val feed = CompanionRideFeed()
        val received = collectTelemetry(feed)

        feed.onFrame(
            Frame(seq = 1, payload = RideControlPayload(RideAction.END)),
        )
        feed.onFrame(
            Frame(seq = 2, payload = RideControlPayload(RideAction.START)),
        )
        feed.onFrame(telemetry(seq = 3, speedCms = 0, distance = 0, elapsed = 0))
        runCurrent()

        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
        assertEquals(1, received.size)
    }

    @Test
    fun `the handlebar changes values only when telemetry arrives`() = runTest {
        val feed = CompanionRideFeed()
        val session = RideSession(
            clock = VirtualClock(testScheduler),
            frames = feed,
            wallClock = { "14:32" },
        )
        session.start(backgroundScope)
        runCurrent()
        assertEquals(SpeedValue.NoData, session.state.value.speed, "без данных — прочерк, а не 0")

        feed.onFrame(telemetry(seq = 1, speedCms = 1_028, distance = 1_000, elapsed = 60))
        runCurrent()
        assertEquals(SpeedValue.Digits(37), session.state.value.speed)
        assertEquals(1_000.0, session.state.value.metrics.distanceMeters)
        assertEquals(60_000L, session.state.value.metrics.elapsedMillis)

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(SpeedValue.Digits(37), session.state.value.speed, "руль не считает скорость сам")
        assertEquals(1_000.0, session.state.value.metrics.distanceMeters, "дистанция только из кадра")
        assertEquals(60_000L, session.state.value.metrics.elapsedMillis, "время только из кадра")
        assertTrue(feed.link.value.hasLink)
        assertFalse(feed.sessionState.value == CompanionSessionState.Ended)
    }

    private fun TestScope.collectTelemetry(feed: CompanionRideFeed): MutableList<TelemetryFrame> {
        val received = mutableListOf<TelemetryFrame>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            feed.telemetry.collect { received += it }
        }
        return received
    }

    private fun telemetry(
        seq: Int,
        speedCms: Int,
        distance: Long,
        elapsed: Long,
        battery: Int = 84,
    ): Frame = Frame(
        seq = seq,
        payload = TelemetryPayload(
            speedCentimetersPerSecond = speedCms,
            distanceMeters = distance,
            elapsedSeconds = elapsed,
            sampledAtMillis = elapsed * 1_000L,
            batteryPercent = battery,
            gpsFix = TelemetryPayload.GPS_FIX_3D,
            gpsStale = false,
            rideRunning = true,
        ),
    )

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }
}
