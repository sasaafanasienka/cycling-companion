package com.velocompanion.companion.ride

import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.journal.JournalDevice
import com.velocompanion.companion.journal.JournalEvent
import com.velocompanion.companion.journal.JournalFormat
import com.velocompanion.companion.journal.JournalMeasure
import com.velocompanion.companion.journal.JournalMetric
import com.velocompanion.companion.journal.ParsedJournalLine
import com.velocompanion.companion.journal.SessionJournal
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * E04-REQ-122/123/127 through the real companion path: notification frames
 * from `CompanionRideFeed` -> `RideSession` -> `RideEventSink` -> local
 * `CompanionJournal`. The tests use virtual time and a temp file; no phone,
 * BLE or telemetry is involved.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationJournalRideTest {

    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
        override fun nowMillis(): Long = scheduler.currentTime
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private class Harness(private val scope: TestScope) {
        val scheduler: TestCoroutineScheduler = scope.testScheduler
        val clock = VirtualClock(scheduler)
        val dir: File = Files.createTempDirectory("velo-notification-ride").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        val journal = CompanionJournal(sessionJournal, clock)
        val feed = CompanionRideFeed().apply { attachJournal(journal) }
        val session = RideSession(clock = clock, frames = feed, wallClock = { "14:32" })
        val id = 0x8f14e45fceea167aUL
        private var seq = 0

        fun start() {
            session.start(scope.backgroundScope)
            scope.runCurrent()
            feed.onFrame(rideSessionFrame())
            scope.runCurrent()
        }

        fun emit(event: Int, notifId: Int, sender: String = "SecretContact", text: String = "Meet at 55.7558N") {
            feed.onFrame(
                Frame(
                    seq = seq++,
                    version = Version.V2_1,
                    payload = NotificationPayload(
                        event = event,
                        verdict = 1,
                        notifId = notifId,
                        iconId = 0,
                        sender = sender,
                        text = text,
                    ),
                ),
            )
            scope.runCurrent()
        }

        fun remove(notifId: Int) {
            emit(NotificationEvent.REMOVED, notifId, sender = "", text = "")
        }

        fun endRide() {
            feed.onFrame(Frame(seq = seq++, payload = RideControlPayload(action = RideAction.END)))
            scope.runCurrent()
        }

        private fun rideSessionFrame(): Frame = Frame(
            seq = seq++,
            version = Version.V2_1,
            payload = RideSessionPayload(sessionId = id),
        )

        fun lines(): List<ParsedJournalLine> =
            sessionJournal.exportText().lines().filter { it.isNotBlank() }
                .map { assertNotNull(JournalFormat.parse(it)) }

        fun notifications(): List<ParsedJournalLine> =
            lines().filter { it.event == "notification_shown" || it.event == "notification_hidden" }
    }

    private fun TestScope.advanceToSteady(session: RideSession, kind: ResidentKind, maxMillis: Long = 4_000) {
        var elapsed = 0L
        while (elapsed < maxMillis) {
            advanceTimeBy(1)
            runCurrent()
            elapsed += 1
            val phase = session.state.value.phase
            if (phase is StagePhase.Steady && phase.resident.kind == kind) return
        }
        error("no steady $kind within $maxMillis ms")
    }

    @Test
    fun `notification card writes shown at full opacity and hidden on the 3 s timer without content`() = runTest {
        val h = Harness(this)
        h.start()

        h.emit(NotificationEvent.POSTED, 7)
        advanceTimeBy(299)
        runCurrent()
        assertTrue(h.notifications().isEmpty(), "no shown line before full opacity")

        advanceTimeBy(1)
        runCurrent()
        assertEquals(300L, h.scheduler.currentTime)
        val shown = h.notifications().single()
        assertEquals("notification_shown", shown.event)
        assertEquals("posted", shown.metric("kind"))
        assertEquals("7", shown.metric("notifId"))
        assertEquals("300", shown.metric("shownAt"))
        assertEquals(300L, shown.mono)
        assertEquals("8f14e45fceea167a", shown.session)
        assertEquals(listOf("kind", "notifId", "shownAt"), shown.metrics.map { it.key })

        advanceTimeBy(2_999)
        runCurrent()
        assertEquals(1, h.notifications().size, "still visible before 3 s from full opacity")
        advanceTimeBy(1)
        runCurrent()

        val lines = h.notifications()
        assertEquals(listOf("notification_shown", "notification_hidden"), lines.map { it.event })
        val hidden = lines[1]
        assertEquals("7", hidden.metric("notifId"))
        assertEquals("300", hidden.metric("shownAt"))
        assertEquals("3300", hidden.metric("hiddenAt"))
        assertEquals("timer", hidden.metric("reason"))
        assertEquals(3300L, hidden.mono)
        assertEquals(listOf("notifId", "shownAt", "hiddenAt", "reason"), hidden.metrics.map { it.key })

        val text = h.sessionJournal.exportText()
        listOf("SecretContact", "Meet at", "55.7558").forEach { sentinel ->
            assertFalse(text.contains(sentinel, ignoreCase = true), "journal leaked $sentinel")
        }
    }

    @Test
    fun `call card writes call kind and hides on source removal`() = runTest {
        val h = Harness(this)
        h.start()

        h.emit(NotificationEvent.CALL, 5, sender = "Мама", text = "")
        advanceTimeBy(239)
        runCurrent()
        assertTrue(h.notifications().isEmpty(), "no shown line while the call card enters")
        advanceTimeBy(1)
        runCurrent()

        val shown = h.notifications().single()
        assertEquals("notification_shown", shown.event)
        assertEquals("call", shown.metric("kind"))
        assertEquals("5", shown.metric("notifId"))
        assertEquals("240", shown.metric("shownAt"))

        advanceTimeBy(500)
        runCurrent()
        h.remove(5)

        val hidden = h.notifications().last()
        assertEquals("notification_hidden", hidden.event)
        assertEquals("5", hidden.metric("notifId"))
        assertEquals("240", hidden.metric("shownAt"))
        assertEquals("740", hidden.metric("hiddenAt"))
        assertEquals("removed", hidden.metric("reason"))
        assertEquals(740L, hidden.mono)
    }

    @Test
    fun `missed call card writes missed_call kind and hides on the 8 s timer`() = runTest {
        val h = Harness(this)
        h.start()

        h.emit(NotificationEvent.MISSED_CALL, 6, sender = "Мама", text = "")
        advanceTimeBy(299)
        runCurrent()
        assertTrue(h.notifications().isEmpty())
        advanceTimeBy(1)
        runCurrent()

        val shown = h.notifications().single()
        assertEquals("missed_call", shown.metric("kind"))
        assertEquals("6", shown.metric("notifId"))
        assertEquals("300", shown.metric("shownAt"))

        advanceTimeBy(7_999)
        runCurrent()
        assertEquals(1, h.notifications().size, "missed card holds for 8 s from full opacity")
        advanceTimeBy(1)
        runCurrent()

        val hidden = h.notifications().last()
        assertEquals("notification_hidden", hidden.event)
        assertEquals("6", hidden.metric("notifId"))
        assertEquals("300", hidden.metric("shownAt"))
        assertEquals("8300", hidden.metric("hiddenAt"))
        assertEquals("timer", hidden.metric("reason"))
    }

    @Test
    fun `a call preempts a shown notification and the returned card is shown again`() = runTest {
        val h = Harness(this)
        h.start()

        h.emit(NotificationEvent.POSTED, 1)
        advanceToSteady(h.session, ResidentKind.Notification)
        assertEquals("300", h.notifications().single().metric("shownAt"))

        advanceTimeBy(200)
        runCurrent()
        h.emit(NotificationEvent.CALL, 2, sender = "Мама", text = "")
        advanceToSteady(h.session, ResidentKind.Call)
        val afterCall = h.notifications()
        assertEquals(
            listOf("notification_shown", "notification_hidden", "notification_shown"),
            afterCall.map { it.event },
        )
        val preempted = afterCall[1]
        assertEquals("1", preempted.metric("notifId"))
        assertEquals("300", preempted.metric("shownAt"))
        assertEquals("500", preempted.metric("hiddenAt"))
        assertEquals("preempted", preempted.metric("reason"))
        val callShown = afterCall[2]
        assertEquals("call", callShown.metric("kind"))
        assertEquals("2", callShown.metric("notifId"))
        assertEquals("740", callShown.metric("shownAt"))

        advanceTimeBy(1_000)
        runCurrent()
        h.remove(2)
        val afterCallEnd = h.notifications()
        val callHidden = afterCallEnd.last()
        assertEquals("notification_hidden", callHidden.event)
        assertEquals("2", callHidden.metric("notifId"))
        assertEquals("740", callHidden.metric("shownAt"))
        assertEquals("1740", callHidden.metric("hiddenAt"))
        assertEquals("removed", callHidden.metric("reason"))

        // The displaced notification returns through the E02 arbiter (600 ms
        // return delay + 180 ms enter) and reaches full opacity again.
        advanceToSteady(h.session, ResidentKind.Notification)
        val returned = h.notifications().last()
        assertEquals("notification_shown", returned.event)
        assertEquals("posted", returned.metric("kind"))
        assertEquals("1", returned.metric("notifId"))
        assertEquals("2520", returned.metric("shownAt"))
    }

    @Test
    fun `local swipe hides the shown notification with reason swipe`() = runTest {
        val h = Harness(this)
        h.start()
        h.emit(NotificationEvent.POSTED, 1)
        advanceToSteady(h.session, ResidentKind.Notification)

        advanceTimeBy(700)
        runCurrent()
        assertTrue(h.session.swipeDismissNotification())
        runCurrent()

        val hidden = h.notifications().last()
        assertEquals("notification_hidden", hidden.event)
        assertEquals("1", hidden.metric("notifId"))
        assertEquals("300", hidden.metric("shownAt"))
        assertEquals("1000", hidden.metric("hiddenAt"))
        assertEquals("swipe", hidden.metric("reason"))
    }

    @Test
    fun `source removal hides the shown notification with reason removed`() = runTest {
        val h = Harness(this)
        h.start()
        h.emit(NotificationEvent.POSTED, 1)
        advanceToSteady(h.session, ResidentKind.Notification)

        advanceTimeBy(100)
        runCurrent()
        h.remove(1)

        val hidden = h.notifications().last()
        assertEquals("notification_hidden", hidden.event)
        assertEquals("1", hidden.metric("notifId"))
        assertEquals("300", hidden.metric("shownAt"))
        assertEquals("400", hidden.metric("hiddenAt"))
        assertEquals("removed", hidden.metric("reason"))
    }

    @Test
    fun `a ride end closes the journal without a notification hidden line`() = runTest {
        val h = Harness(this)
        h.start()
        h.emit(NotificationEvent.POSTED, 1)
        advanceToSteady(h.session, ResidentKind.Notification)

        h.endRide()
        val events = h.lines().map { it.event }
        assertTrue("ride_end" in events)
        assertEquals(1, h.notifications().count { it.event == "notification_shown" })
        assertEquals(
            0,
            h.notifications().count { it.event == "notification_hidden" },
            "the ride-end reset closes the journal with ride_end, not a hidden reason",
        )
    }

    @Test
    fun `real companion lines merged with a synthetic primary journal give the OKR-6 p95`() = runTest {
        val h = Harness(this)
        h.start()
        h.journal.onTimeSync(offsetMillis = 0L, rttMillis = 5L, monoMillis = 0L)
        h.emit(NotificationEvent.POSTED, 1)
        advanceToSteady(h.session, ResidentKind.Notification)

        val companionText = h.sessionJournal.exportText()
        val primaryText = listOf(
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 0L,
                device = JournalDevice.PRIMARY,
                session = h.id,
                event = JournalEvent.SESSION_START,
            ),
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 0L,
                device = JournalDevice.PRIMARY,
                session = h.id,
                event = JournalEvent.NOTIFICATION_POSTED,
                metrics = listOf(
                    JournalMetric("kind", "posted"),
                    JournalMetric("notifId", "1"),
                    JournalMetric("postedAt", "0"),
                ),
            ),
        ).joinToString("\n") + "\n"

        val result = JournalMeasure.measure(primaryText, companionText)
        assertEquals(1, result.okr6.samples)
        assertEquals(listOf(300L), result.okr6.gapsMillis)
        assertEquals(300L, result.okr6.p95Millis)
        assertTrue(result.okr6.passable)
        assertEquals(0, result.okr6.missingPosted.size)
        assertEquals(0, result.okr6.missingShown.size)
    }
}
