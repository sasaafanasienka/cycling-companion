package com.velocompanion.companion.ride

import com.velocompanion.companion.notifications.NotificationSignal
import com.velocompanion.companion.notifications.NotificationSignalKind
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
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
import kotlin.test.assertNull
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
        assertEquals(SpeedValue.Digits(0), session.state.value.speed, "до первого кадра — нули, не прочерк")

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

    @Test
    fun `ride_control end reaches the screen and clears the live values`() = runTest {
        val feed = CompanionRideFeed()
        val session = RideSession(
            clock = VirtualClock(testScheduler),
            frames = feed,
            wallClock = { "14:32" },
        )
        session.start(backgroundScope)
        runCurrent()

        feed.onFrame(telemetry(seq = 1, speedCms = 1_028, distance = 24_800, elapsed = 4_320))
        runCurrent()
        assertEquals(SpeedValue.Digits(37), session.state.value.speed)
        assertEquals(4_320_000L, session.state.value.metrics.elapsedMillis)
        assertEquals(24_800.0, session.state.value.metrics.distanceMeters)

        feed.onFrame(Frame(seq = 2, payload = RideControlPayload(RideAction.END)))
        runCurrent()
        val state = session.state.value
        assertEquals(SpeedValue.Digits(0), state.speed)
        assertEquals(0L, state.metrics.elapsedMillis)
        assertEquals(0.0, state.metrics.distanceMeters)
        assertEquals(0.0, state.metrics.averageKmh)
        assertEquals(SpeedStage.A, state.stage)
        assertEquals(ResidentKind.Metrics, state.resident.kind)
        assertFalse(state.stale)
        assertNull(state.rail.chip)

        // Late telemetry is still ignored by the feed and does not revive the ride.
        feed.onFrame(telemetry(seq = 3, speedCms = 2_000, distance = 200, elapsed = 2))
        runCurrent()
        assertEquals(SpeedValue.Digits(0), session.state.value.speed)
        assertEquals(0L, session.state.value.metrics.elapsedMillis)
        assertEquals(0.0, session.state.value.metrics.distanceMeters)
    }

    @Test
    fun `a fresh feed frame clears the stale marks`() = runTest {
        val feed = CompanionRideFeed()
        val session = RideSession(
            clock = VirtualClock(testScheduler),
            frames = feed,
            wallClock = { "14:32" },
        )
        session.start(backgroundScope)
        runCurrent()

        feed.onFrame(telemetry(seq = 1, speedCms = 1_028, distance = 24_800, elapsed = 4_320))
        runCurrent()
        advanceTimeBy(3_000L)
        runCurrent()
        assertTrue(session.state.value.stale)
        assertEquals(RailChip.Stale(3), session.state.value.rail.chip)

        feed.onFrame(telemetry(seq = 2, speedCms = 667, distance = 25_000, elapsed = 4_321))
        runCurrent()
        val state = session.state.value
        assertFalse(state.stale)
        assertNull(state.rail.chip)
        assertEquals(LinkIndicator.Live, state.rail.link)
        assertEquals(SpeedValue.Digits(24), state.speed)
        assertEquals(SpeedStage.A, state.stage)
    }

    @Test
    fun `ride_control start reopens the feed after end`() = runTest {
        val feed = CompanionRideFeed()
        val ended = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            feed.rideEnded.collect { ended += it }
        }
        feed.onFrame(telemetry(seq = 1, speedCms = 1_028, distance = 24_800, elapsed = 4_320))
        feed.onFrame(Frame(seq = 2, payload = RideControlPayload(RideAction.END)))
        runCurrent()
        assertEquals(1, ended.size, "end is one event on the seam")

        feed.onFrame(Frame(seq = 3, payload = RideControlPayload(RideAction.START)))
        feed.onFrame(telemetry(seq = 4, speedCms = 667, distance = 25_000, elapsed = 4_321))
        runCurrent()
        assertEquals(1, ended.size, "start does not emit an end event")
        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
    }

    @Test
    fun `a notification verdict is captured for the filter row and cleared with the session`() = runTest {
        val feed = CompanionRideFeed()
        assertNull(feed.filterVerdict.value, "до первого уведомления значения нет")

        feed.onFrame(notification(seq = 1, verdict = 2))
        runCurrent()
        assertEquals(2, feed.filterVerdict.value)

        feed.onFrame(notification(seq = 2, verdict = 3))
        runCurrent()
        assertEquals(3, feed.filterVerdict.value, "каждый кадр обновляет последний вердикт")

        feed.onFrame(Frame(seq = 3, payload = RideControlPayload(RideAction.END)))
        runCurrent()
        assertNull(feed.filterVerdict.value, "конец поездки закрывает сессию")

        feed.onFrame(notification(seq = 4, verdict = 1))
        runCurrent()
        assertNull(feed.filterVerdict.value, "поздний кадр после конца игнорируется")

        feed.onFrame(Frame(seq = 5, payload = RideControlPayload(RideAction.START)))
        runCurrent()
        assertNull(feed.filterVerdict.value, "новая сессия начинается без уведомлений")
        feed.onFrame(notification(seq = 6, verdict = 1))
        runCurrent()
        assertEquals(1, feed.filterVerdict.value)
        assertEquals("Все приложения", RideSettingsCopy.filterLabel(feed.filterVerdict.value))
    }

    @Test
    fun `removed for an unknown notifId is ignored and a known removal updates the row`() = runTest {
        val feed = CompanionRideFeed()

        feed.onFrame(notification(seq = 1, event = NotificationEvent.REMOVED, notifId = 99, verdict = 3))
        runCurrent()
        assertNull(feed.filterVerdict.value, "E04-REQ-37: unknown removed is ignored")

        feed.onFrame(notification(seq = 2, verdict = 2))
        runCurrent()
        assertEquals(2, feed.filterVerdict.value)

        feed.onFrame(notification(seq = 3, event = NotificationEvent.REMOVED, notifId = 2, verdict = 3))
        runCurrent()
        assertEquals(3, feed.filterVerdict.value, "a known removed frame is the last frame")
    }

    @Test
    fun `notification frames become domain signals with the reader resident`() = runTest {
        val feed = CompanionRideFeed()
        val signals = collectNotifications(feed)

        feed.onFrame(notification(seq = 1, verdict = 1, notifId = 1))
        feed.onFrame(
            notification(seq = 2, verdict = 1, event = NotificationEvent.UPDATED, notifId = 1),
        )
        feed.onFrame(
            notification(seq = 3, verdict = 1, event = NotificationEvent.REMOVED, notifId = 1),
        )
        feed.onFrame(
            notification(seq = 4, verdict = 1, event = NotificationEvent.REMOVED, notifId = 99),
        )
        feed.onFrame(
            notification(seq = 5, verdict = 2, event = NotificationEvent.CALL, notifId = 7),
        )
        runCurrent()

        val events = signals.filterIsInstance<NotificationSignal.Event>()
        assertEquals(
            listOf(
                NotificationSignalKind.Posted,
                NotificationSignalKind.Updated,
                NotificationSignalKind.Removed,
                NotificationSignalKind.Call,
            ),
            events.map { it.kind },
            "the unknown removal never reaches the queue",
        )
        assertEquals(ResidentKind.Notification, events[0].resident?.kind)
        assertEquals(ResidentKind.Notification, events[1].resident?.kind)
        assertNull(events[2].resident)
        assertEquals(ResidentKind.Call, events[3].resident?.kind)
    }

    @Test
    fun `icon frames become icon signals with the digest format and bitmap`() = runTest {
        val feed = CompanionRideFeed()
        val signals = collectNotifications(feed)
        val mask = ByteArray(32) { (it + 1).toByte() }

        feed.onFrame(
            Frame(
                seq = 1,
                payload = IconPayload(
                    iconId = 3,
                    packageDigest = 0xBEEF,
                    format = IconPayload.FORMAT_MONOCHROME_16X16,
                    bitmap = mask,
                ),
            ),
        )
        runCurrent()

        val icon = signals.filterIsInstance<NotificationSignal.Icon>().single()
        assertEquals(3, icon.iconId)
        assertEquals(0xBEEF, icon.packageDigest)
        assertEquals(IconPayload.FORMAT_MONOCHROME_16X16, icon.format)
        assertEquals(mask.toList(), icon.bitmap)
    }

    private fun TestScope.collectNotifications(feed: CompanionRideFeed): MutableList<NotificationSignal> {
        val received = mutableListOf<NotificationSignal>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            feed.notifications.collect { received += it }
        }
        return received
    }

    private fun notification(
        seq: Int,
        verdict: Int,
        event: Int = NotificationEvent.POSTED,
        notifId: Int = seq,
    ): Frame = Frame(
        seq = seq,
        payload = NotificationPayload(
            event = event,
            verdict = verdict,
            notifId = notifId,
            iconId = 0,
            sender = "Отправитель",
            text = "Текст",
        ),
    )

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
