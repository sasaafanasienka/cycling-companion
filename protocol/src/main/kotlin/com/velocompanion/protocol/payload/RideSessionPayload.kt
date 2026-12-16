package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `ride_session` (`0x22`, schema v2.1) — 12 байт: `[sessionId:u64]`
 * (ADR-015). Направление — только `primary → companion`.
 *
 * Значение — случайное беззнаковое 64-битное число, которое `primary`
 * генерирует при старте поездки; кадр его только переносит и ничего не
 * выводит. `:protocol` не знает о случайности, часах или журнале: id приходит
 * аргументом, байты уходят little-endian.
 */
data class RideSessionPayload(val sessionId: ULong) : FramePayload {

    override val frameType: FrameType get() = FrameType.RIDE_SESSION

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU64(sessionId)
    }.array()

    companion object {
        /** Payload — ровно 8 байт; с заголовком кадр ровно 12 байт. */
        const val PAYLOAD_BYTES: Int = 8

        fun fromBytes(bytes: ByteArray): RideSessionPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            return RideSessionPayload(sessionId = payloadReader(bytes).getU64())
        }
    }
}
