package com.velocompanion.companion.journal

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.BulkReassembler
import com.velocompanion.protocol.DecodeCounters
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.payload.NotificationPayload
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * E01-REQ-95: a bad frame increments the protocol drop counter and the app
 * journals that counter as a line with the open session id and cumulative
 * `count`.
 */
class DropCountersJournalTest {

    private class FixedMono(var now: Long = 0L) : MonotonicClock {
        override fun nowMillis(): Long = now
    }

    private class FixedWall : WallClock {
        override fun nowEpochMillis(): Long = 1_796_894_042_418L
    }

    @Test
    fun `unknown type bad version oversize and fragment timeout become journal lines`() {
        val dir = Files.createTempDirectory("velo-drops").toFile()
        val mono = FixedMono()
        val session = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
        val journal = CompanionJournal(session, mono)
        val id = 0x8f14e45fceea167aUL
        journal.onRideSession(id, 0L)

        val counters = DecodeCounters()
        val reassembler = BulkReassembler(counters = counters)
        val watcher = DecodeDropWatcher(counters) { kind -> journal.onDrop(kind, 10L) }

        fun decode(bytes: ByteArray) {
            FrameCodec.decode(bytes, counters)
            watcher.afterDecode()
        }

        decode(byteArrayOf(0x20, 0x7F, 0x00, 0x00)) // unknown type
        decode(byteArrayOf(0x20, 0x7F, 0x00, 0x00)) // second unknown type
        decode(byteArrayOf(0x10, 0x01, 0x00, 0x00)) // bad version
        decode(ByteArray(21).also { it[0] = 0x20; it[1] = 0x01 }) // oversize telemetry
        val bulk = Frame(
            seq = 1,
            payload = NotificationPayload(
                event = 1,
                verdict = 1,
                notifId = 1,
                iconId = 1,
                sender = "sender",
                text = "a long notification text that forces bulk fragments",
            ),
        )
        val fragments = BulkFragmenter.fragment(bulk, 20, messageId = 2)
        assertTrue(fragments.size > 1)
        assertTrue(reassembler.accept(fragments.first(), 0L).result is com.velocompanion.protocol.ReassemblyResult.Incomplete)
        assertTrue(reassembler.expire(500L).isNotEmpty())
        watcher.afterDecode()

        val parsed = session.exportText().lines().filter { it.isNotBlank() }
            .map { assertNotNull(JournalFormat.parse(it)) }
        assertEquals(
            listOf("unknown_type", "unknown_type", "bad_version", "oversize", "fragment_timeout"),
            parsed.map { it.event },
            "companion opens the session without a mark; drops belong to the adopted id",
        )
        assertTrue(parsed.all { it.session == "8f14e45fceea167a" })
        assertEquals(listOf("1", "2"), parsed.filter { it.event == "unknown_type" }.map { it.metric("count") })
        assertEquals("1", parsed.first { it.event == "bad_version" }.metric("count"))
        assertEquals("1", parsed.first { it.event == "oversize" }.metric("count"))
        assertEquals("1", parsed.first { it.event == "fragment_timeout" }.metric("count"))
    }
}
