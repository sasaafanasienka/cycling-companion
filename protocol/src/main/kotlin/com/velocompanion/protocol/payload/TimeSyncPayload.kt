package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `time_sync` (`0x05`) — 12 байт: `[t0:u32][t1:u32]` (E01-REQ-20).
 *
 * `companion` шлёт `t0` = свои монотонные часы, `primary` возвращает `t0` и
 * `t1` = свои; смещение считается по обмену с минимальным RTT.
 */
data class TimeSyncPayload(
    val t0Millis: Long,
    val t1Millis: Long,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.TIME_SYNC

    init {
        if (t0Millis !in 0..0xFFFF_FFFFL) payloadOutOfRange("t0", t0Millis, 0, 0xFFFF_FFFFL)
        if (t1Millis !in 0..0xFFFF_FFFFL) payloadOutOfRange("t1", t1Millis, 0, 0xFFFF_FFFFL)
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU32(t0Millis)
        putU32(t1Millis)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 8

        fun fromBytes(bytes: ByteArray): TimeSyncPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            return TimeSyncPayload(t0Millis = buffer.getU32(), t1Millis = buffer.getU32())
        }
    }
}
