package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.TestFrames
import com.velocompanion.primary.ble.loopbackPair
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.crypto.EcdhP256
import com.velocompanion.protocol.payload.PairReplyPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Гейт данных на loopback (E01-REQ-100, INV-12).
 *
 * Доказывает ровно то, что можно доказать без телефонов: до подтверждения пары
 * ни один кадр с данными не доходит до второй стороны, а после подтверждения
 * доходит. Эфир и OS-bond проверяются на стенде (G3) и здесь не имитируются.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProofGatedSenderTest {

    private val pin = "042519"

    private fun companionEphemeral(): EphemeralKeyPair {
        val privateKey = ByteArray(32) { 0x55 }
        return EphemeralKeyPair(privateKey, EcdhP256.publicKeyFromPrivateForTests(privateKey))
    }

    @Test
    fun `no telemetry or position crosses the link before the pair is confirmed`() = runTest {
        val (primaryEnd, companionEnd) = loopbackPair()
        val fixture = PairingFixture(pin = pin)
        val sender = ProofGatedSender(fixture.coordinator, primaryEnd)
        val received = mutableListOf<Frame>()
        val collector = backgroundScope.launch { companionEnd.incoming.toList(received) }
        runCurrent()

        assertEquals(SendOutcome.BlockedByPairingGate, sender.send(TestFrames.telemetry()))
        assertEquals(SendOutcome.BlockedByPairingGate, sender.send(TestFrames.position()))

        assertEquals(SendOutcome.Sent, sender.send(fixture.coordinator.helloFrame()))
        runCurrent()
        assertEquals(listOf(FrameType.HELLO), received.map { it.type }, "до пары ушёл только hello")

        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()
        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral(), pin), nowMillis = 1_000)
            .single()
        assertEquals(
            com.velocompanion.protocol.payload.PairReplyStatus.OK,
            assertIs<PairReplyPayload>(reply.payload).status,
        )

        assertEquals(SendOutcome.Sent, sender.send(TestFrames.telemetry()))
        assertEquals(SendOutcome.Sent, sender.send(TestFrames.position()))
        runCurrent()

        assertEquals(
            listOf(FrameType.HELLO, FrameType.TELEMETRY, FrameType.POSITION),
            received.map { it.type },
            "после подтверждения поток открыт",
        )
        collector.cancel()
    }

    @Test
    fun `a blocked frame never reaches a live transport`() = runTest {
        val (primaryEnd, companionEnd) = loopbackPair()
        val fixture = PairingFixture(pin = pin)
        val sender = ProofGatedSender(fixture.coordinator, primaryEnd)
        val received = mutableListOf<Frame>()
        val collector = backgroundScope.launch { companionEnd.incoming.toList(received) }
        runCurrent()

        repeat(3) {
            assertEquals(SendOutcome.BlockedByPairingGate, sender.send(TestFrames.notification()))
        }
        runCurrent()

        assertTrue(received.isEmpty(), "заблокированные кадры не попадают даже в канал")
        collector.cancel()
    }
}
