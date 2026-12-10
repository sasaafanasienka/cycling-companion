package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/** Действия конца/старта поездки в `ride_control`. */
object RideAction {
    const val START: Int = 1
    const val PAUSE: Int = 2
    const val RESUME: Int = 3
    const val END: Int = 4
}

/**
 * `ride_control` (`0x21`) — 5 байт: `[action:u8]` (E01-REQ-20).
 * Направление — оба: экран шлёт 1–4, `primary` шлёт `end` из уведомления FGS.
 */
data class RideControlPayload(val action: Int) : FramePayload {

    override val frameType: FrameType get() = FrameType.RIDE_CONTROL

    init {
        if (action !in 0..0xFF) payloadOutOfRange("action", action.toLong(), 0, 0xFF)
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply { putU8(action) }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 1

        fun fromBytes(bytes: ByteArray): RideControlPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            return RideControlPayload(action = payloadReader(bytes).getU8())
        }
    }
}
