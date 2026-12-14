package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.FrameTransport
import com.velocompanion.primary.ble.TransportResult
import com.velocompanion.protocol.Frame

/** What happened to a frame the producer handed to the gate. */
sealed interface SendOutcome {

    /** The transport accepted the frame. */
    data object Sent : SendOutcome

    /** The identity gate is closed: the frame never left the app (E01-REQ-100). */
    data object BlockedByIdentityGate : SendOutcome

    /** The transport refused; the reason is its value, not an exception. */
    data class TransportRejected(val result: TransportResult.Rejected) : SendOutcome
}

/**
 * Data gate on top of the transport seam (ADR-006, INV-12).
 *
 * Between a frame producer and `FrameTransport` stands one check: until identity
 * is confirmed by the BLE address and `hello.deviceId`, frames that carry data do
 * not go out at all. The seam itself is untouched — the block happens before
 * `send`, not inside the GATT implementation, so the BLE transport stays simple
 * and identical for every frame.
 *
 * The check is a separate class rather than a method of the coordinator for one
 * reason: it is visible in a test. `GatedSenderTest` runs the gate over loopback
 * and proves that not a single `telemetry`/`position` shows up on the other side
 * before identity is confirmed.
 */
class GatedSender(
    private val coordinator: PairingCoordinator,
    private val transport: FrameTransport,
) {

    /** Passes the frame to the transport when the identity gate is open. */
    suspend fun send(frame: Frame): SendOutcome {
        if (!coordinator.allowsOutbound(frame)) return SendOutcome.BlockedByIdentityGate
        return when (val result = transport.send(frame)) {
            TransportResult.Accepted -> SendOutcome.Sent
            is TransportResult.Rejected -> SendOutcome.TransportRejected(result)
        }
    }
}
