package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.FrameTransport
import com.velocompanion.primary.ble.TransportResult
import com.velocompanion.protocol.Frame
import kotlinx.coroutines.withTimeoutOrNull

/** What happened to a frame the producer handed to the gate. */
sealed interface SendOutcome {

    /** The transport accepted the frame. */
    data object Sent : SendOutcome

    /** The identity gate is closed: the frame never left the app (E01-REQ-100). */
    data object BlockedByIdentityGate : SendOutcome

    /** The transport refused; the reason is its value, not an exception. */
    data class TransportRejected(val result: TransportResult.Rejected) : SendOutcome

    /**
     * The transport did not accept the frame inside the send window.
     *
     * A live link whose notification writer is stuck (for example inside a
     * blocked Bluetooth GATT call) must not hold the single graph sender
     * forever: the frame stays undelivered and the graph reports the link lost
     * so the existing advertise/auto-connect path can start a fresh link.
     */
    data object TimedOut : SendOutcome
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
    private val sendTimeoutMillis: Long = DEFAULT_SEND_TIMEOUT_MILLIS,
) {

    init {
        require(sendTimeoutMillis > 0L) { "send window must be positive: $sendTimeoutMillis" }
    }

    /** Passes the frame to the transport when the identity gate is open. */
    suspend fun send(frame: Frame): SendOutcome {
        if (!coordinator.allowsOutbound(frame)) return SendOutcome.BlockedByIdentityGate
        // A live link may still have a blocked Bluetooth writer: the transport
        // accepts into its queue and only then blocks. Bound the wait so one
        // stuck writer turns into a value the graph can act on, not a frozen
        // sender and a silently dropping outbound channel (bug 17).
        val result = withTimeoutOrNull(sendTimeoutMillis) { transport.send(frame) }
            ?: return SendOutcome.TimedOut
        return when (result) {
            TransportResult.Accepted -> SendOutcome.Sent
            is TransportResult.Rejected -> SendOutcome.TransportRejected(result)
        }
    }

    companion object {
        /** Longer than any healthy handoff into the transport, shorter than a full writer stall. */
        const val DEFAULT_SEND_TIMEOUT_MILLIS: Long = 5_000L
    }
}
