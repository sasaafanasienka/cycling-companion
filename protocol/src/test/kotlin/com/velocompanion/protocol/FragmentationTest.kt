package com.velocompanion.protocol

import com.velocompanion.protocol.payload.FragmentPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Фрагментация bulk-кадров и сборка по `(type, messageId)` (E01-REQ-22..26). */
class FragmentationTest {

    /** Документированная максимальная форма media_metadata: 136 байт (ADR-008). */
    private fun maximalMediaMetadata(seq: Int = 20): Frame = Frame(
        seq = seq,
        payload = MediaMetadataPayload(
            state = 1,
            player = "p".repeat(MediaMetadataPayload.PLAYER_LIMIT_BYTES),
            title = "t".repeat(MediaMetadataPayload.TITLE_LIMIT_BYTES),
            artist = "a".repeat(MediaMetadataPayload.ARTIST_LIMIT_BYTES),
        ),
    )

    @Test
    fun `maximal documented media_metadata is 136 bytes and splits into ten chunks`() {
        val frame = maximalMediaMetadata()
        assertEquals(136, FrameCodec.encode(frame).size)

        val fragments = BulkFragmenter.fragment(frame, attPayload = 20, messageId = 3)
        assertEquals(10, fragments.size, "132 байта payload при чанке 14 — десять фрагментов")
        fragments.forEachIndexed { index, fragment ->
            val bytes = FrameCodec.encode(fragment)
            assertTrue(bytes.size <= 20, "фрагмент $index длиннее attPayload")
            val payload = assertIs<FragmentPayload>(fragment.payload)
            assertEquals(3, payload.messageId)
            assertEquals(index, payload.fragmentIndex)
            assertTrue(fragment.flags.has(FrameFlags.FRAGMENT_START), "фрагмент $index помечен")
            assertEquals(index < fragments.lastIndex, fragment.flags.has(FrameFlags.FRAGMENT_MORE))
            assertEquals(if (index < fragments.lastIndex) 14 else 6, payload.data.size)
            assertEquals((20 + index) and 0xFF, fragment.seq)
        }

        val reassembler = BulkReassembler()
        val results = fragments.map { reassembler.accept(it, nowMillis = 0).result }
        assertEquals(ReassemblyResult.Incomplete, results.first())
        val complete = assertIs<ReassemblyResult.Complete>(results.last())
        assertEquals(frame, complete.frame)
        assertEquals(0, reassembler.pendingCount)
    }

    @Test
    fun `a whole frame bypasses the reassembler and comes out complete`() {
        val reassembler = BulkReassembler()
        val frame = TestFrames.mediaMetadata()

        assertEquals(
            ReassemblyResult.Complete(frame),
            reassembleOrComplete(frame, reassembler, nowMillis = 0),
        )
        assertEquals(0, reassembler.pendingCount)
    }

    @Test
    fun `a fragment still goes through the reassembler`() {
        val reassembler = BulkReassembler()
        val fragments = BulkFragmenter.fragment(maximalMediaMetadata(), attPayload = 20, messageId = 7)

        assertEquals(
            ReassemblyResult.Incomplete,
            reassembleOrComplete(fragments.first(), reassembler, nowMillis = 0),
        )
        val last = fragments.drop(1).map {
            reassembleOrComplete(it, reassembler, nowMillis = 0)
        }.last()
        assertEquals(ReassemblyResult.Complete(maximalMediaMetadata()), last)
        assertEquals(0, reassembler.pendingCount)
    }

    @Test
    fun `message that fits attPayload is not fragmented`() {
        val frame = TestFrames.mediaMetadata()
        val fragments = BulkFragmenter.fragment(frame, attPayload = 32, messageId = 9)
        assertEquals(1, fragments.size)
        assertEquals(frame, fragments.single())
    }

    @Test
    fun `lost fragment discards the whole message after 400 ms`() {
        val counters = DecodeCounters()
        val reassembler = BulkReassembler(counters = counters)
        val fragments = BulkFragmenter.fragment(maximalMediaMetadata(), attPayload = 20, messageId = 5)

        val first = reassembler.accept(fragments[0], nowMillis = 1_000)
        assertEquals(ReassemblyResult.Incomplete, first.result)
        assertTrue(first.expired.isEmpty())
        assertTrue(reassembler.expire(1_399).isEmpty(), "399 мс — ещё ждём")
        val timedOut = reassembler.expire(1_400)
        assertEquals(1, timedOut.size)
        assertEquals(ReassemblyResult.TimedOut(FrameType.MEDIA_METADATA, 5), timedOut.single())
        assertEquals(0, reassembler.pendingCount, "неполная сборка выброшена целиком")
        assertEquals(1, counters.fragmentTimeout)

        // Следующий фрагмент после таймаута — уже сирота, и причина видна.
        val orphan = reassembler.accept(fragments[1], nowMillis = 1_401)
        assertEquals(ReassemblyResult.Discarded(DiscardReason.ORPHAN), orphan.result)
    }

    @Test
    fun `accept surfaces expired series together with the new result`() {
        val reassembler = BulkReassembler()
        val fragments = BulkFragmenter.fragment(maximalMediaMetadata(), attPayload = 20, messageId = 8)
        reassembler.accept(fragments[0], nowMillis = 0)
        val later = reassembler.accept(fragments[1], nowMillis = 500)
        assertEquals(listOf(ReassemblyResult.TimedOut(FrameType.MEDIA_METADATA, 8)), later.expired)
        assertEquals(ReassemblyResult.Discarded(DiscardReason.ORPHAN), later.result)
    }

    @Test
    fun `incomplete message never yields a partial payload`() {
        val reassembler = BulkReassembler()
        val fragments = BulkFragmenter.fragment(maximalMediaMetadata(), attPayload = 20, messageId = 6)
        val results = fragments.dropLast(1).map { reassembler.accept(it, nowMillis = 0).result }
        assertTrue(results.none { it is ReassemblyResult.Complete }, "половина сообщения не собирается")
        assertTrue(results.all { it == ReassemblyResult.Incomplete })
        assertEquals(1, reassembler.pendingCount)
    }

    @Test
    fun `fragments of two messages are assembled by type and messageId`() {
        val reassembler = BulkReassembler()
        val first = BulkFragmenter.fragment(
            TestFrames.mediaMetadataMaximal(seq = 31),
            attPayload = 20,
            messageId = 1,
        )
        val second = BulkFragmenter.fragment(
            TestFrames.mediaMetadataMaximal(seq = 41),
            attPayload = 20,
            messageId = 2,
        )
        assertEquals(10, first.size, "132 байта payload при чанке 14 — десять фрагментов")
        assertEquals(10, second.size)

        assertEquals(ReassemblyResult.Incomplete, reassembler.accept(first[0], nowMillis = 0).result)
        assertEquals(ReassemblyResult.Incomplete, reassembler.accept(second[0], nowMillis = 0).result)
        assertTrue(reassembler.expire(0).isEmpty(), "обе серии ещё живы")

        val completeFirst = first.drop(1).map { reassembler.accept(it, nowMillis = 0).result }
            .filterIsInstance<ReassemblyResult.Complete>()
            .single()
        val completeSecond = second.drop(1).map { reassembler.accept(it, nowMillis = 0).result }
            .filterIsInstance<ReassemblyResult.Complete>()
            .single()
        assertEquals(TestFrames.mediaMetadataMaximal(seq = 31), completeFirst.frame)
        assertEquals(TestFrames.mediaMetadataMaximal(seq = 41), completeSecond.frame)
    }

    @Test
    fun `out of order fragment drops the series with its reason`() {
        val reassembler = BulkReassembler()
        val fragments = BulkFragmenter.fragment(maximalMediaMetadata(), attPayload = 20, messageId = 4)
        assertEquals(ReassemblyResult.Incomplete, reassembler.accept(fragments[0], nowMillis = 0).result)
        val outOfOrder = reassembler.accept(fragments[2], nowMillis = 0)
        assertEquals(ReassemblyResult.Discarded(DiscardReason.OUT_OF_ORDER), outOfOrder.result)
        assertEquals(0, reassembler.pendingCount)
    }

    @Test
    fun `message bits are carried once by the first fragment`() {
        val truncated = Frame(
            seq = 22,
            flags = FrameFlags(FrameFlags.ACK_REQUESTED),
            payload = MediaMetadataPayload(
                state = 1,
                player = "подкаст".repeat(20),
                title = "очень длинный трек".repeat(20),
                artist = "очень длинный исполнитель".repeat(20),
            ),
        )
        assertTrue(truncated.payload.wasTruncated)

        val fragments = BulkFragmenter.fragment(truncated, attPayload = 20, messageId = 2)
        assertTrue(fragments.size > 1)
        val firstFlags = fragments.first().flags
        assertTrue(firstFlags.has(FrameFlags.ACK_REQUESTED), "ACK_REQUESTED один раз, на первом")
        assertTrue(firstFlags.has(FrameFlags.TRUNCATED), "TRUNCATED один раз, на первом")
        assertTrue(
            fragments.drop(1).none { it.flags.has(FrameFlags.ACK_REQUESTED) },
            "продолжения не запрашивают подтверждение повторно",
        )

        val reassembler = BulkReassembler()
        val complete = fragments.map { reassembler.accept(it, nowMillis = 0).result }
            .filterIsInstance<ReassemblyResult.Complete>()
            .single()
        assertTrue(complete.frame.flags.has(FrameFlags.ACK_REQUESTED))
        assertTrue(complete.frame.flags.has(FrameFlags.TRUNCATED))
    }

    @Test
    fun `fragmenter refuses more than sixteen fragments`() {
        assertFailsWith<IllegalArgumentException> {
            BulkFragmenter.fragment(maximalMediaMetadata(), attPayload = 13, messageId = 1)
        }
    }

    @Test
    fun `fragmenter refuses a non bulk frame`() {
        assertFailsWith<IllegalArgumentException> {
            BulkFragmenter.fragment(TestFrames.ack(), attPayload = 20, messageId = 1)
        }
    }

    @Test
    fun `reassembly ignores a non fragment frame`() {
        val reassembler = BulkReassembler()
        val result = reassembler.accept(TestFrames.notification(), nowMillis = 0)
        assertEquals(ReassemblyResult.Discarded(DiscardReason.NOT_A_FRAGMENT), result.result)
        assertTrue(result.expired.isEmpty())
        assertNull(reassembler.expire(10_000).firstOrNull())
    }
}
