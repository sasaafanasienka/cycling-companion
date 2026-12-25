package com.velocompanion.companion.journal

import com.velocompanion.companion.network.NetworkFacts
import com.velocompanion.companion.network.NetworkProbe
import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The additive `network` line of E06 (E06-REQ-26..28): golden layout, device /
 * session scope, fixed tokens only, and one line per state/transport change
 * through the probe listener (never a timer).
 */
class NetworkJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
        override fun nowEpochMillis(): Long = now
    }

    private data class Fixture(
        val dir: File,
        val journal: CompanionJournal,
        val sessionJournal: SessionJournal,
    )

    private fun newFixture(clock: FixedMono = FixedMono()): Fixture {
        val dir: File = Files.createTempDirectory("velo-network-journal").toFile()
        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
        return Fixture(dir, CompanionJournal(sessionJournal, clock), sessionJournal)
    }

    private fun lines(fixture: Fixture): List<ParsedJournalLine> =
        fixture.sessionJournal.exportText().lines()
            .filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }

    private val sessionA = 0x8f14e45fceea167aUL
    private val validatedBluetooth = NetworkFacts(bluetooth = true, internet = true, validated = true)
    private val validatedWifi = NetworkFacts(wifi = true, internet = true, validated = true)

    @Test
    fun `network line outside a ride keeps the v1 layout with only state and transport`() {
        val clock = FixedMono(820_000L)
        val fixture = newFixture(clock)

        fixture.journal.onNetwork("up", "bluetooth")

        val line = lines(fixture).single()
        assertEquals(
            "wall=2026-12-10T09:14:02.418Z|mono=820000|device=companion|session=none|" +
                "event=network|state=up|transport=bluetooth",
            line.raw,
        )
        assertEquals(JournalEvent.NETWORK.wire, line.event)
        assertNull(line.session)
        assertEquals(listOf("state", "transport"), line.metrics.map { it.key })
        assertEquals("up", line.metric("state"))
        assertEquals("bluetooth", line.metric("transport"))
    }

    @Test
    fun `network line follows the open journal session and falls back to none after ride_end`() {
        val clock = FixedMono(1_000L)
        val fixture = newFixture(clock)

        fixture.journal.onNetwork("off", "none", monoMillis = 1_000L)
        fixture.journal.onRideSession(sessionA, monoMillis = 1_100L)
        fixture.journal.onNetwork("up", "bluetooth", monoMillis = 1_200L)
        fixture.journal.onRideControlEnd(monoMillis = 1_300L)
        fixture.journal.onNetwork("dropped", "none", monoMillis = 1_400L)

        val parsed = lines(fixture)
        assertEquals(
            listOf("network", "network", "ride_end", "network"),
            parsed.map { it.event },
        )
        assertEquals(
            listOf(null, "8f14e45fceea167a", "8f14e45fceea167a", null),
            parsed.map { it.session },
        )
        assertEquals(
            listOf("off", "up", "dropped"),
            parsed.filter { it.event == "network" }.mapNotNull { it.metric("state") },
        )
    }

    @Test
    fun `one listener line per state or transport change and none for unchanged pairs`() {
        val clock = FixedMono(1_000L)
        val fixture = newFixture(clock)
        val probe = NetworkProbe()
        probe.setListener { snapshot ->
            fixture.journal.onNetwork(snapshot.state.wire, snapshot.transport.wire)
        }

        probe.onNetworkReport(emptyMap())
        clock.now = 1_100L
        probe.onNetworkAvailable(1L, validatedBluetooth)
        clock.now = 1_200L
        probe.onNetworkAvailable(2L, validatedWifi)
        clock.now = 1_300L
        probe.onNetworkLost(1L)
        clock.now = 1_400L
        probe.onNetworkLost(2L)

        val parsed = lines(fixture)
        assertEquals(4, parsed.size, "one network line per change, no duplicates")
        assertEquals(
            listOf("off", "up", "up", "dropped"),
            parsed.map { it.metric("state") },
        )
        assertEquals(
            listOf("none", "bluetooth", "wifi", "none"),
            parsed.map { it.metric("transport") },
        )
        assertTrue(parsed.all { it.event == "network" && it.metrics.size == 2 })
    }

    @Test
    fun `invalid token pairs are rejected without writing a line`() {
        val fixture = newFixture()

        listOf(
            "up" to "none",
            "off" to "bluetooth",
            "off" to "wifi",
            "unknown" to "bluetooth",
            "no_upstream" to "bluetooth",
            "dropped" to "wifi",
            "bogus" to "none",
            "up" to "other",
        ).forEach { (state, transport) ->
            fixture.journal.onNetwork(state, transport)
        }

        assertTrue(lines(fixture).isEmpty(), "only the fixed state/transport pairs of the format can be written")
    }
}
