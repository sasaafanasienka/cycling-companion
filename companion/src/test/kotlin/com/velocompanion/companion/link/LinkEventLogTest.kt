package com.velocompanion.companion.link

import com.velocompanion.companion.pairing.IdentityStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The link journal (INV-5): eight entries, monotonic milliseconds and the words
 * the rider sees and copies.
 *
 * The text is asserted literally: it is the one artifact of a failed pairing that
 * leaves the phone, so a renamed event is a change to what the owner can read.
 */
class LinkEventLogTest {

    @Test
    fun `an empty journal is empty text, not a placeholder`() {
        val log = LinkEventLog()

        assertTrue(log.lines().isEmpty())
        assertEquals("", log.text())
    }

    @Test
    fun `every event has one stable line`() {
        val log = LinkEventLog()
        val events = listOf(
            LinkEvent(LinkEventKind.BOND) to 0L,
            LinkEvent(LinkEventKind.GATT_CONNECTED) to 10L,
            LinkEvent(LinkEventKind.SERVICES_DISCOVERED) to 20L,
            LinkEvent(LinkEventKind.ANNOUNCE_WRITE) to 30L,
            LinkEvent(LinkEventKind.IDENTITY_READ) to 40L,
            LinkEvent(LinkEventKind.SUBSCRIBE) to 50L,
            LinkEvent(LinkEventKind.IDENTITY, ok = true) to 60L,
            LinkEvent(LinkEventKind.DISCONNECTED, code = 133) to 70L,
        )

        events.forEach { (event, at) -> log.record(event, at) }

        assertEquals(
            listOf(
                "0 мс  bond",
                "10 мс  gatt connected",
                "20 мс  services discovered",
                "30 мс  write announce ok",
                "40 мс  read identity ok",
                "50 мс  subscribe ok",
                "60 мс  identity ok",
                "70 мс  disconnected (133)",
            ),
            log.lines().map { it.display() },
        )
    }

    @Test
    fun `a refusal carries the code that refused it`() {
        val log = LinkEventLog()

        log.record(LinkEvent(LinkEventKind.ANNOUNCE_WRITE, ok = false, code = 133), 1_000)
        log.record(LinkEvent(LinkEventKind.IDENTITY_READ, ok = false, code = 5), 1_100)
        log.record(LinkEvent(LinkEventKind.SUBSCRIBE, ok = false, code = 133), 1_200)
        log.record(LinkEvent(LinkEventKind.IDENTITY, ok = false, code = IdentityStatus.PEER_IDENTITY_MISMATCH), 1_300)
        log.record(LinkEvent(LinkEventKind.IDENTITY, ok = false, code = IdentityStatus.VERSION_MISMATCH), 1_400)

        assertEquals(
            listOf(
                "1000 мс  write announce fail (133)",
                "1100 мс  read identity fail (5)",
                "1200 мс  subscribe fail (133)",
                "1300 мс  identity mismatch (5)",
                "1400 мс  identity version (4)",
            ),
            log.lines().map { it.display() },
        )
    }

    @Test
    fun `the journal keeps the last eight entries and drops the oldest`() {
        val log = LinkEventLog()

        repeat(10) { index ->
            log.record(LinkEvent(LinkEventKind.GATT_CONNECTED), atMillis = index.toLong())
        }

        val lines = log.lines()
        assertEquals(LinkEventLog.CAPACITY, lines.size)
        assertEquals(2L, lines.first().atMillis, "первые два события вытеснены")
        assertEquals(9L, lines.last().atMillis)
    }

    @Test
    fun `clearing the journal starts a new session`() {
        val log = LinkEventLog()
        log.record(LinkEvent(LinkEventKind.BOND), 1)

        log.clear()

        assertTrue(log.lines().isEmpty())
        assertEquals("", log.text())
    }

    @Test
    fun `the copied text is the same lines, one per row`() {
        val log = LinkEventLog()
        log.record(LinkEvent(LinkEventKind.BOND), 0)
        log.record(LinkEvent(LinkEventKind.IDENTITY, ok = true), 800)

        assertEquals("0 мс  bond\n800 мс  identity ok", log.text())
    }
}
