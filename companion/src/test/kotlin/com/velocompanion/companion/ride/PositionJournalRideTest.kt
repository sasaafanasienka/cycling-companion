package com.velocompanion.companion.ride

import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.journal.JournalDevice
import com.velocompanion.companion.journal.JournalEvent
import com.velocompanion.companion.journal.JournalFormat
import com.velocompanion.companion.journal.SessionJournal
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * E03-REQ-72..76: `position_draw` through the real feed/session/journal path.
 * Only the timestamps enter the line; sample time uses the latest time_sync
 * offset; the event is ride-scoped, never `session=none`, and never contains a
 * coordinate. RIDE_END stops it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PositionJournalRideTest {

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    private fun newJournal(clock: MonotonicClock): Pair<SessionJournal, CompanionJournal> {
        val dir: File = Files.createTempDirectory("velo-position-journal").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        return sessionJournal to CompanionJournal(sessionJournal, clock)
    }

    private fun rideSession(id: ULong, seq: Int = 1): Frame = Frame(
        version = Version.V2_1,
        seq = seq,
        payload = RideSessionPayload(sessionId = id),
    )

    private fun position(
        seq: Int,
        sampledAt: Long,
        lat: Int = 557_558_000,
        lon: Int = 376_173_000,
        gapBefore: Boolean = false,
        ownFix: Boolean = false,
    ): Frame = Frame(
        seq = seq,
        payload = PositionPayload(
            latitudeE7 = lat,
            longitudeE7 = lon,
            speedCentimetersPerSecond = 850,
            accuracyDecimeters = 35,
            fixQuality = PositionPayload.FIX_3D,
            ownFix = ownFix,
            gapBefore = gapBefore,
            sampledAtMillis = sampledAt,
        ),
    )

    @Test
    fun `position_draw is ride scoped uses the latest offset and carries no coordinates`() = runTest {
        val clock = FakeMonotonicClock(1_000)
        val (sessionJournal, journal) = newJournal(clock)
        val feed = CompanionRideFeed()
        feed.attachJournal(journal)
        feed.onLinkUp()
        val session = RideSession(clock = clock, frames = feed, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()
        val sessionId = 0x8f14e45fceea167aUL

        journal.onTimeSync(offsetMillis = 500L, rttMillis = 10L, monoMillis = 1_000L)
        clock.now = 1_500
        feed.onFrame(rideSession(sessionId))
        clock.now = 2_000
        feed.onFrame(position(seq = 2, sampledAt = 10_000L))
        runCurrent()
        clock.now = 12_000
        session.onDrawn()

        val first = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        val firstPosition = first.single { it.event == JournalEvent.POSITION_DRAW.wire }
        assertEquals(JournalFormat.hex16(sessionId), firstPosition.session)
        assertEquals("9500", firstPosition.metric("sampleAt"), "10000 - offset 500")
        assertEquals("12000", firstPosition.metric("drawAt"))
        assertEquals("2500", firstPosition.metric("latencyMs"))
        assertEquals(12_000L, firstPosition.mono, "line mono is the draw moment")
        assertEquals(listOf("sampleAt", "drawAt", "latencyMs"), firstPosition.metrics.map { it.key })
        assertFalse(first.any { it.event == JournalEvent.FIRST_DRAW.wire }, "first_draw stays telemetry-only")
        val raw = firstPosition.raw
        listOf(
            "557558000", "376173000", "55.7558", "37.6173", "latitude", "longitude",
            "speed", "accuracy", "ownFix", "gapBefore",
        ).forEach { token ->
            assertFalse(raw.contains(token, ignoreCase = true), "position_draw leaked $token: $raw")
        }

        // A later time_sync exchange changes the offset used by the next draw.
        clock.now = 12_100
        journal.onTimeSync(offsetMillis = 700L, rttMillis = 5L)
        feed.onFrame(position(seq = 3, sampledAt = 20_000L, gapBefore = true))
        runCurrent()
        clock.now = 22_000
        session.onDrawn()
        val second = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
            .filter { it.event == JournalEvent.POSITION_DRAW.wire }
        assertEquals(2, second.size)
        val secondPosition = second.last()
        assertEquals("19300", secondPosition.metric("sampleAt"), "20000 - latest offset 700")
        assertEquals("22000", secondPosition.metric("drawAt"))
        assertEquals("2700", secondPosition.metric("latencyMs"))

        // Ride end closes the journal session first; a late position writes nothing.
        clock.now = 23_000
        feed.onFrame(Frame(seq = 4, payload = RideControlPayload(RideAction.END)))
        runCurrent()
        assertEquals(CompanionSessionState.Ended, feed.sessionState.value)
        feed.onFrame(position(seq = 5, sampledAt = 30_000L))
        clock.now = 31_000
        session.onDrawn()
        val afterEnd = sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
            .filter { it.event == JournalEvent.POSITION_DRAW.wire }
        assertEquals(2, afterEnd.size, "no position_draw after ride_end")
        assertTrue(afterEnd.all { it.session != JournalFormat.SESSION_NONE })
    }

    @Test
    fun `position_draw is never written without an adopted session id or with session none`() = runTest {
        val clock = FakeMonotonicClock(1_000)
        val (sessionJournal, journal) = newJournal(clock)
        val feed = CompanionRideFeed()
        feed.attachJournal(journal)
        feed.onLinkUp()
        val session = RideSession(clock = clock, frames = feed, wallClock = { "14:32" })
        session.start(backgroundScope)
        runCurrent()

        journal.onPositionDraw(sampledAtMillis = 1_000L, drawAtMillis = 2_000L)
        feed.onFrame(position(seq = 1, sampledAt = 5_000L))
        runCurrent()
        clock.now = 6_000
        session.onDrawn()

        assertEquals("", sessionJournal.exportText(), "no adopted id means no ride-scoped line at all")
        assertNull(feed.adoptedSessionId.value, "the companion never invents a session id")
        assertFalse(sessionJournal.exportText().contains(JournalFormat.SESSION_NONE))
    }
}
