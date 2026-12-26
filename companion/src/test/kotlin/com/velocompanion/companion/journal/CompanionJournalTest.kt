package com.velocompanion.companion.journal

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import com.velocompanion.companion.ride.CompanionRideFeed
import com.velocompanion.companion.ride.CompanionSessionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import java.io.File
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Companion journal lifecycle (E01-REQ-102/103/104/109, ADR-015): adopt the
 * `ride_session` id, never invent one, one `first_frame` per session per
 * process, `ride_end` on end or on a different id, v2.0 no ride lines, and no
 * PII in any line.
 */
class CompanionJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
        override fun nowEpochMillis(): Long = now
    }

    private fun newPair(clock: FixedMono = FixedMono()): Triple<File, CompanionJournal, CompanionRideFeed> {
        val dir: File = Files.createTempDirectory("velo-companion-journal").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        val journal = CompanionJournal(sessionJournal, clock)
        val feed = CompanionRideFeed()
        feed.attachJournal(journal)
        return Triple(dir, journal, feed)
    }

    private fun lines(dir: File): List<ParsedJournalLine> {
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, FixedMono(), FixedWall())
        return sessionJournal.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
    }

    private val sessionA = 0x8f14e45fceea167aUL
    private val sessionB = 0x000000000000002aUL
    private val sessionC = 0xffffffffffffffffUL

    @Test
    fun `telemetry before ride_session is displayed but not journaled`() {
        val (dir, _, feed) = newPair()
        feed.onFrame(telemetry(seq = 1))

        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
        assertNull(feed.adoptedSessionId.value, "the companion never invents an id")
        assertEquals("", SessionJournal(dir, JournalDevice.COMPANION, FixedMono(), FixedWall()).exportText())
        assertTrue(lines(dir).isEmpty())
    }

    @Test
    fun `one session id and one first_frame per session per process`() {
        val clock = FixedMono(1_000L)
        val (dir, _, feed) = newPair(clock)
        feed.onFrame(rideSession(sessionA))
        assertTrue(lines(dir).isEmpty(), "ride_session alone opens the journal state, no mark yet")
        clock.now = 1_500L
        feed.onFrame(telemetry(seq = 2))
        feed.onFrame(telemetry(seq = 3))
        feed.onFrame(rideSession(sessionA))
        feed.onFrame(telemetry(seq = 4))

        val parsed = lines(dir)
        assertEquals(listOf("first_frame"), parsed.map { it.event })
        assertEquals("8f14e45fceea167a", parsed.single().session)
        assertEquals("device=companion", "device=${parsed.single().device}")
        assertEquals("500", parsed.single().metric("sinceStart"))
        assertNull(parsed.single().metric("rtt"))
    }

    @Test
    fun `a different ride_session closes the old session with ride_end and opens the new one`() {
        val clock = FixedMono(100L)
        val (dir, _, feed) = newPair(clock)
        feed.onFrame(rideSession(sessionA))
        clock.now = 200L
        feed.onFrame(telemetry(seq = 1))
        clock.now = 300L
        feed.onFrame(rideSession(sessionB))
        clock.now = 400L
        feed.onFrame(telemetry(seq = 2))

        val parsed = lines(dir)
        assertEquals(listOf("first_frame", "ride_end", "first_frame"), parsed.map { it.event })
        assertEquals("8f14e45fceea167a", parsed[0].session)
        assertEquals("8f14e45fceea167a", parsed[1].session)
        assertEquals("000000000000002a", parsed[2].session)
        assertEquals("000000000000002a", parsed.last().session)
    }

    @Test
    fun `ride_control end closes with ride_end and later telemetry is ignored until a new id`() {
        val clock = FixedMono(0L)
        val (dir, _, feed) = newPair(clock)
        feed.onFrame(rideSession(sessionA))
        feed.onFrame(telemetry(seq = 1))
        clock.now = 50L
        feed.onFrame(rideControl(RideAction.END))
        feed.onFrame(rideControl(RideAction.END))
        feed.onFrame(telemetry(seq = 2))
        feed.onFrame(rideControl(RideAction.START))
        feed.onFrame(telemetry(seq = 3))
        feed.onFrame(rideSession(sessionC))
        feed.onFrame(telemetry(seq = 4))

        val parsed = lines(dir)
        assertEquals(
            listOf("first_frame", "ride_end", "first_frame"),
            parsed.map { it.event },
        )
        assertEquals(
            listOf("8f14e45fceea167a", "8f14e45fceea167a", "ffffffffffffffff"),
            parsed.map { it.session },
        )
    }

    @Test
    fun `a cold-started companion writes a second first_frame for the same id and the merge takes the earliest`() {
        val dir: File = Files.createTempDirectory("velo-companion-cold").toFile()
        val clock1 = FixedMono(100L)
        val journal1 = CompanionJournal(SessionJournal(dir, JournalDevice.COMPANION, clock1, FixedWall()), clock1)
        val feed1 = CompanionRideFeed().apply { attachJournal(journal1) }
        feed1.onFrame(rideSession(sessionA))
        clock1.now = 300L
        feed1.onFrame(telemetry(seq = 1))

        val clock2 = FixedMono(900L)
        val journal2 = CompanionJournal(SessionJournal(dir, JournalDevice.COMPANION, clock2, FixedWall()), clock2)
        val feed2 = CompanionRideFeed().apply { attachJournal(journal2) }
        feed2.onFrame(rideSession(sessionA))
        clock2.now = 1_000L
        feed2.onFrame(telemetry(seq = 2))

        val parsed = lines(dir)
        assertEquals(listOf("first_frame", "first_frame"), parsed.map { it.event })
        assertEquals(listOf(300L, 1_000L), parsed.map { it.mono })
        assertTrue(parsed.all { it.session == "8f14e45fceea167a" })
    }

    @Test
    fun `a v2 0 primary streams and displays but writes no ride lines`() {
        val (dir, journal, feed) = newPair()
        feed.onFrame(telemetry(seq = 1))
        feed.onFrame(telemetry(seq = 2))
        feed.onFrame(rideControl(RideAction.END))

        assertNull(feed.adoptedSessionId.value)
        assertTrue(lines(dir).isEmpty())
        assertNull(journal.sessionId)
    }

    @Test
    fun `time_sync uses the open session or none and first_frame carries the last rtt`() {
        val clock = FixedMono(10L)
        val (dir, journal, feed) = newPair(clock)
        journal.onTimeSync(offsetMillis = -40L, rttMillis = 20L)
        feed.onFrame(rideSession(sessionA))
        clock.now = 60L
        journal.onTimeSync(offsetMillis = 120L, rttMillis = 15L)
        clock.now = 100L
        feed.onFrame(telemetry(seq = 1))

        val parsed = lines(dir)
        assertEquals(listOf("time_sync", "time_sync", "time_sync", "first_frame"), parsed.map { it.event })
        assertNull(parsed[0].session)
        assertEquals("-40", parsed[0].metric("offset"))
        assertEquals("20", parsed[0].metric("rtt"))
        assertEquals("8f14e45fceea167a", parsed[1].session, "the pre-id sample is carried under the adopted session")
        assertEquals("-40", parsed[1].metric("offset"))
        assertEquals("20", parsed[1].metric("rtt"))
        assertEquals("8f14e45fceea167a", parsed[2].session)
        assertEquals("120", parsed[2].metric("offset"))
        assertEquals("15", parsed[2].metric("rtt"))
        assertEquals("8f14e45fceea167a", parsed[3].session)
        assertEquals("90", parsed[3].metric("sinceStart"))
        assertEquals("15", parsed[3].metric("rtt"))
    }

    @Test
    fun `no notification text contact name coordinate pin key or tag reaches the file`() {
        val (dir, journal, feed) = newPair(FixedMono(0L))
        feed.onFrame(rideSession(sessionA))
        feed.onFrame(
            Frame(
                seq = 5,
                payload = NotificationPayload(
                    event = 1,
                    verdict = 1,
                    notifId = 7,
                    iconId = 3,
                    sender = "SecretContact",
                    text = "Meet at 55.7558N 37.6173E",
                ),
            ),
        )
        feed.onFrame(
            Frame(
                seq = 6,
                payload = PositionPayload(
                    latitudeE7 = 557_558_000,
                    longitudeE7 = 376_173_000,
                    speedCentimetersPerSecond = 500,
                    accuracyDecimeters = 10,
                    fixQuality = PositionPayload.FIX_3D,
                    ownFix = false,
                    gapBefore = false,
                    sampledAtMillis = 1_000,
                ),
            ),
        )
        feed.onFrame(telemetry(seq = 7))
        journal.onDraw(sampledAtMillis = 60_000L, drawAtMillis = 61_000L)
        journal.onPositionDraw(sampledAtMillis = 60_000L, drawAtMillis = 61_000L)
        journal.onStage("A", "B", "notification")
        journal.onSettings("brightness", "40")
        journal.onOverlap(609, 546, 234)
        feed.onFrame(rideControl(RideAction.END))
        journal.onLinkState("live")
        journal.onTimeSync(offsetMillis = 110, rttMillis = 12)

        val text = SessionJournal(dir, JournalDevice.COMPANION, FixedMono(), FixedWall()).exportText()
        listOf(
            "SecretContact",
            "Meet at",
            "55.7558",
            "37.6173",
            "557558000",
            "376173000",
            "PIN",
            "proof",
            "pairingKey",
        ).forEach { sentinel ->
            assertFalse(text.contains(sentinel, ignoreCase = true), "journal leaked $sentinel")
        }
        val allowedKeys = setOf(
            "wall", "mono", "device", "session", "event", "sinceStart", "rtt", "offset",
            "cmdId", "gapMs", "count", "state", "reason",
            "sampleAt", "drawAt", "latencyMs", "from", "to", "resident", "key", "value",
            "cardBottom", "navTop", "ratio",
        )
        text.lines().filter { it.isNotBlank() }.forEach { line ->
            val parsed = assertNotNull(JournalFormat.parse(line))
            assertTrue(parsed.metrics.all { it.key in allowedKeys }, "unexpected metric key in $line")
            assertFalse(line.contains("SecretContact"))
        }
    }

    @Test
    fun `companion journal merges with the primary file by the same session id`() {
        val clock = FixedMono(1_000L)
        val (dir, journal, feed) = newPair(clock)
        feed.onFrame(rideSession(sessionA))
        clock.now = 1_100L
        journal.onTimeSync(offsetMillis = 500L, rttMillis = 10L)
        clock.now = 1_200L
        feed.onFrame(telemetry(seq = 1))
        feed.onFrame(rideControl(RideAction.END))

        val companionText = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall()).exportText()
        val primaryText = listOf(
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 1_000L,
                device = JournalDevice.PRIMARY,
                session = sessionA,
                event = JournalEvent.SESSION_START,
            ),
            JournalFormat.render(
                wallEpochMillis = 1_796_894_042_418L,
                monoMillis = 2_000L,
                device = JournalDevice.PRIMARY,
                session = sessionA,
                event = JournalEvent.RIDE_END,
                metrics = listOf(JournalMetric("sinceStart", "1000")),
            ),
        ).joinToString("\n") + "\n"

        val result = JournalMeasure.measure(primaryText, companionText)
        assertEquals(1, result.okr1.rides)
        assertEquals(1, result.okr1.ridesWithoutManualReconnect)
        assertEquals(1, result.okr4.sessionsMeasured)
        // first_frame mono 1200 + offset 500 - session_start mono 1000 = 700 ms
        assertEquals(listOf(700L), result.okr4.gapsMillis)
        assertEquals("8f14e45fceea167a", result.merged.offsets.keys.single())
        assertEquals(
            listOf("8f14e45fceea167a", "8f14e45fceea167a"),
            result.merged.sessions.values.single().events
                .filter { it.event == "first_frame" || it.event == "session_start" }
                .map { it.session },
        )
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

    private fun rideControl(action: Int, seq: Int = 9): Frame = Frame(
        seq = seq,
        payload = RideControlPayload(action = action),
    )
}
