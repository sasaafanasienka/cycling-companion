package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/** Статусы `ack` из реестра v1. Новые значения читаются как есть, не ломая кадр. */
object AckStatus {
    const val OK: Int = 0
    const val UNKNOWN_COMMAND: Int = 1
    const val NOT_READY: Int = 2
    const val REJECTED_BY_STATE: Int = 3
    const val VERSION_MISMATCH: Int = 4
    const val PROOF_REJECTED: Int = 5
    const val REPLAY: Int = 6

    /**
     * Пир не тот, что записан в паре: чужой `deviceId` или чужой BLE-адрес
     * (ADR-006, правило идентичности). Доказательство не принимается, запись не
     * трогается, поток не открывается.
     */
    const val PEER_IDENTITY_MISMATCH: Int = 7
}

/**
 * `ack` (`0x03`) — 7 байт: `[ackedSeq:u8][status:u8][detail:u8]` (E01-REQ-20).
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
