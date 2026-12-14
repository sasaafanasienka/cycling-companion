package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `ack` statuses of schema v2. New values are read as they are without breaking
 * the frame (ADR-005); a reader that does not know a value treats it as a
 * generic refusal.
 */
object AckStatus {
    /** Identity confirmed, command applied, or the flow may open. */
    const val OK: Int = 0

    const val UNKNOWN_COMMAND: Int = 1
    const val NOT_READY: Int = 2
    const val REJECTED_BY_STATE: Int = 3

    /** The peer's negotiated schema range does not intersect ours. */
    const val VERSION_MISMATCH: Int = 4

    /**
     * The peer is not the recorded one: its BLE identity address or its
     * `hello.deviceId` does not match the pair record (ADR-006). The stream
     * stays closed, the record is neither created nor overwritten, and the
     * screen says "this is another phone".
     */
    const val PEER_IDENTITY_MISMATCH: Int = 5
}

/**
 * `ack` (`0x03`) — 7 bytes: `[ackedSeq:u8][status:u8][detail:u8]`.
 */
data class AckPayload(
    val ackedSeq: Int,
    val status: Int,
    val detail: Int = 0,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.ACK

    init {
        if (ackedSeq !in 0..0xFF) payloadOutOfRange("ackedSeq", ackedSeq.toLong(), 0, 0xFF)
        if (status !in 0..0xFF) payloadOutOfRange("status", status.toLong(), 0, 0xFF)
        if (detail !in 0..0xFF) payloadOutOfRange("detail", detail.toLong(), 0, 0xFF)
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU8(ackedSeq)
        putU8(status)
        putU8(detail)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 3

        fun fromBytes(bytes: ByteArray): AckPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            return AckPayload(ackedSeq = buffer.getU8(), status = buffer.getU8(), detail = buffer.getU8())
        }
    }
}
