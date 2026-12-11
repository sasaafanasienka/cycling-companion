package com.velocompanion.primary.pairing

import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.BulkReassembler
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.ReassemblyResult
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.payload.PairProofPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * `pair_proof` на MTU 23: два фрагмента и проверка тега только по собранному
 * сообщению (E01-REQ-98, граница из истории «`pair_proof` fragment case»).
 *
 * Тег не существует на фрагменте: 28 байт payload разрезаны на 14 + 14, и до
 * сборки проверять нечего. Это же правило защищает от «половина доказательства
 * принята» — неполная серия отбрасывается целиком.
 */
class PairProofFragmentTest {

    private val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
    private val nonce = ByteArray(KeyConfirmation.NONCE_BYTES) { (0x31 + it).toByte() }

    private fun proofFrame(sessionId: Long = 7, key: ByteArray = pairingKey): Frame = Frame(
        seq = 40,
        payload = PairProofPayload(
            sessionId = sessionId,
            nonce = nonce,
            tag = KeyConfirmation.pairProofTag(key, sessionId, nonce),
        ),
    )

    @Test
    fun `pair proof at attPayload 20 splits into two fragments with no tag on either`() {
        val frame = proofFrame()

        val fragments = BulkFragmenter.fragment(frame, attPayload = 20, messageId = 5)

        assertEquals(2, fragments.size)
        fragments.forEach { fragment ->
            assertFalse(fragment.payload is PairProofPayload, "фрагмент не несёт доказательство")
            assertTrue(fragment.flags.isFragmented)
        }
        val reassembler = BulkReassembler()
        val results = fragments.map { reassembler.accept(it, nowMillis = 0).result }
        assertEquals(ReassemblyResult.Incomplete, results.first())
        val complete = assertIs<ReassemblyResult.Complete>(results.last())
        val payload = assertIs<PairProofPayload>(complete.frame.payload)
        assertEquals(frame, complete.frame, "собранное сообщение совпадает с исходным кадром")
        assertTrue(
            KeyConfirmation.verifyPairProofTag(
                pairingKey,
                payload.sessionId,
                payload.nonce,
                payload.tag,
            ),
            "тег проверяется только по собранному сообщению",
        )
        assertEquals(0, reassembler.pendingCount)
    }

    @Test
    fun `a corrupted tag is refused only after the message is reassembled`() {
        val corrupted = proofFrame(key = ByteArray(32) { (0x60 + it).toByte() }).let { frame ->
            val payload = assertIs<PairProofPayload>(frame.payload)
            Frame(
                seq = frame.seq,
                payload = PairProofPayload(
                    sessionId = payload.sessionId,
                    nonce = payload.nonce,
                    tag = payload.tag.copyOf().also { it[0] = (it[0] + 1).toByte() },
                ),
            )
        }
        val reassembler = BulkReassembler()
        val complete = BulkFragmenter.fragment(corrupted, attPayload = 20, messageId = 6)
            .map { reassembler.accept(it, nowMillis = 0).result }
            .filterIsInstance<ReassemblyResult.Complete>()
            .single()
        val payload = assertIs<PairProofPayload>(complete.frame.payload)

        assertFalse(
            KeyConfirmation.verifyPairProofTag(
                pairingKey,
                payload.sessionId,
                payload.nonce,
                payload.tag,
            ),
        )
    }

    @Test
    fun `a lost fragment leaves nothing to verify and is discarded whole`() {
        val fragments = BulkFragmenter.fragment(proofFrame(), attPayload = 20, messageId = 9)
        val reassembler = BulkReassembler()

        val first = reassembler.accept(fragments.first(), nowMillis = 0)
        assertEquals(ReassemblyResult.Incomplete, first.result)
        assertEquals(1, reassembler.pendingCount)

        val afterTimeout = reassembler.accept(fragments.first(), nowMillis = 400)
        assertEquals(1, afterTimeout.expired.size, "серия отброшена по таймауту 400 мс")
    }
}
