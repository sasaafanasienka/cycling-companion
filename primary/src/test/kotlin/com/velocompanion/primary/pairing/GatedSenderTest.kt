package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.FrameTransport
import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.ble.TestFrames
import com.velocompanion.primary.ble.TransportError
import com.velocompanion.primary.ble.TransportResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The data gate over the transport seam (ADR-006).
 *
 * The gate is the replacement for the removed `pair_proof` check: until the BLE
 * address and `hello.deviceId` match the record, no data frame reaches the
 * transport, and a rejected identity keeps it that way.
 */
class GatedSenderTest {

    private class RecordingTransport(
        private val accepted: Boolean = true,
    ) : FrameTransport {

        private val _state = MutableStateFlow<LinkState>(LinkState.Live(20))
        override val state: StateFlow<LinkState> = _state
        override val incoming: Flow<Frame> = emptyFlow()

        val sent: MutableList<Frame> = mutableListOf()

        override suspend fun send(frame: Frame): TransportResult {
            if (!accepted) return TransportResult.Rejected(TransportError.WriteFailed)
            sent += frame
            return TransportResult.Accepted
        }

        override suspend fun close() = Unit
    }

    @Test
    fun `data frames are blocked until identity is confirmed`() = runTest {
        val fixture = PairingFixture()
        val transport = RecordingTransport()
        val sender = GatedSender(fixture.coordinator, transport)
        fixture.connect(bonded = true)

        assertEquals(SendOutcome.BlockedByIdentityGate, sender.send(TestFrames.telemetry()))
        assertEquals(SendOutcome.BlockedByIdentityGate, sender.send(TestFrames.position()))
        assertTrue(transport.sent.isEmpty(), "nothing with data left the app")

        fixture.announce(nowMillis = 0)

        assertEquals(SendOutcome.Sent, sender.send(TestFrames.telemetry()))
        assertEquals(listOf(TestFrames.telemetry()), transport.sent)
    }

    @Test
    fun `control frames pass even while the gate is closed`() = runTest {
        val fixture = PairingFixture()
        val transport = RecordingTransport()
        val sender = GatedSender(fixture.coordinator, transport)
        val hello = fixture.coordinator.helloFrame()

        assertEquals(SendOutcome.Sent, sender.send(hello))
        assertEquals(SendOutcome.Sent, sender.send(TestFrames.ack(seq = 4)))
        assertEquals(listOf(hello, TestFrames.ack(seq = 4)), transport.sent)
    }

    @Test
    fun `notification and icon frames are blocked until identity is confirmed`() = runTest {
        val fixture = PairingFixture()
        val transport = RecordingTransport()
        val sender = GatedSender(fixture.coordinator, transport)
        fixture.connect(bonded = true)

        val notification = Frame(
            seq = 10,
            payload = NotificationPayload(
                event = NotificationEvent.POSTED,
                verdict = 1,
                notifId = 1,
                iconId = 1,
                sender = "Аня",
                text = "Привет",
            ),
        )
        val icon = Frame(
            seq = 11,
            payload = IconPayload(
                iconId = 1,
                packageDigest = 0x1234,
                format = IconPayload.FORMAT_MONOCHROME_16X16,
                bitmap = ByteArray(IconPayload.BITMAP_BYTES),
            ),
        )

        assertEquals(SendOutcome.BlockedByIdentityGate, sender.send(notification))
        assertEquals(SendOutcome.BlockedByIdentityGate, sender.send(icon))
        assertTrue(transport.sent.isEmpty(), "E04-REQ-63: neither frame leaves before identity")

        fixture.announce(nowMillis = 0)

        assertEquals(SendOutcome.Sent, sender.send(notification))
        assertEquals(SendOutcome.Sent, sender.send(icon))
        assertEquals(listOf(notification, icon), transport.sent)
    }

    @Test
    fun `a foreign identity keeps the gate closed`() = runTest {
        val fixture = PairingFixture()
        fixture.preloadRecord()
        val transport = RecordingTransport()
        val sender = GatedSender(fixture.coordinator, transport)
        fixture.connect(bonded = true)

        fixture.announce(deviceId = hexToBytes("99aabbccddeeff00"), nowMillis = 1_000)
        assertEquals(SendOutcome.BlockedByIdentityGate, sender.send(TestFrames.telemetry()))
        assertTrue(transport.sent.isEmpty())
    }

    @Test
    fun `a transport refusal is a value, not an exception`() = runTest {
        val fixture = PairingFixture()
        val transport = RecordingTransport(accepted = false)
        val sender = GatedSender(fixture.coordinator, transport)
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 0)

        val outcome = sender.send(TestFrames.telemetry())

        assertEquals(SendOutcome.TransportRejected(TransportResult.Rejected(TransportError.WriteFailed)), outcome)
        assertTrue(transport.sent.isEmpty())
    }

    /** A writer that is stuck in the Bluetooth stack never accepts the frame. */
    private class NeverAcceptingTransport : FrameTransport {
        private val _state = MutableStateFlow<LinkState>(LinkState.Live(20))
        override val state: StateFlow<LinkState> = _state
        override val incoming: Flow<Frame> = emptyFlow()
        private val never = CompletableDeferred<TransportResult>()

        override suspend fun send(frame: Frame): TransportResult = never.await()
        override suspend fun close() = Unit
    }

    @Test
    fun `a transport that never accepts does not hold the sender forever`() = runTest {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 0)
        val sender = GatedSender(fixture.coordinator, NeverAcceptingTransport())

        // Virtual time: on the old code the sender waits forever and this
        // outer bound is what fails the test; the fix returns its own outcome
        // well inside the window (bug 17). No reference to the new outcome type
        // here, so this exact test also compiles and fails on the baseline.
        val outcome = withTimeoutOrNull(60_000L) { sender.send(TestFrames.telemetry()) }

        val result = assertNotNull(outcome, "the sender must not wait forever for a stuck transport")
        assertEquals("TimedOut", result::class.simpleName, "the bounded wait reports its timeout outcome")
    }
}
