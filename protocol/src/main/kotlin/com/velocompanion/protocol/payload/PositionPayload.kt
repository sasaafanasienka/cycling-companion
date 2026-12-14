package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `position` (`0x02`) — ровно 20 байт (E01-REQ-19, AD-4).
 *
 * payload 16 байт: `lat:i32` и `lon:i32` (1e-7 градуса) | `speed:u16`
 * (0,01 м/с) | `accuracy:u8` (дециметры) | `flags:u8` | `sampledAt:u32` (мс).
 * Высота и курс в v2 не передаются — это был бы новый тип, а не выросший кадр.
 */
data class PositionPayload(
    val latitudeE7: Int,
    val longitudeE7: Int,
    val speedCentimetersPerSecond: Int,
    val accuracyDecimeters: Int,
    val fixQuality: Int,
    val ownFix: Boolean,
    val gapBefore: Boolean,
    val sampledAtMillis: Long,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.POSITION

    init {
        if (speedCentimetersPerSecond !in 0..0xFFFF) {
            payloadOutOfRange("speed", speedCentimetersPerSecond.toLong(), 0, 0xFFFF)
        }
        if (accuracyDecimeters !in 0..0xFF) {
            payloadOutOfRange("accuracy", accuracyDecimeters.toLong(), 0, 0xFF)
        }
        if (fixQuality !in 0..FIX_QUALITY_MASK) {
            payloadOutOfRange("fixQuality", fixQuality.toLong(), 0, FIX_QUALITY_MASK.toLong())
        }
        if (sampledAtMillis !in 0..0xFFFF_FFFFL) {
            payloadOutOfRange("sampledAt", sampledAtMillis, 0, 0xFFFF_FFFFL)
        }
    }

    /** b0–b1 `fixQuality`, b2 `ownFix`, b3 `gapBefore`, b4–b7 зарезервированы. */
    val flagsByte: Int
        get() = (fixQuality and FIX_QUALITY_MASK) or
            (if (ownFix) FLAG_OWN_FIX else 0) or
            (if (gapBefore) FLAG_GAP_BEFORE else 0)

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putInt(latitudeE7)
        putInt(longitudeE7)
        putU16(speedCentimetersPerSecond)
        putU8(accuracyDecimeters)
        putU8(flagsByte)
        putU32(sampledAtMillis)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 16

        const val FIX_NONE: Int = 0
        const val FIX_2D: Int = 1
        const val FIX_3D: Int = 2
        const val FIX_QUALITY_MASK: Int = 0x03
        const val FLAG_OWN_FIX: Int = 0x04
        const val FLAG_GAP_BEFORE: Int = 0x08

        fun fromBytes(bytes: ByteArray): PositionPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            val lat = buffer.int
            val lon = buffer.int
            val speed = buffer.getU16()
            val accuracy = buffer.getU8()
            val flags = buffer.getU8()
            val sampledAt = buffer.getU32()
            return PositionPayload(
                latitudeE7 = lat,
                longitudeE7 = lon,
                speedCentimetersPerSecond = speed,
                accuracyDecimeters = accuracy,
                fixQuality = flags and FIX_QUALITY_MASK,
                ownFix = flags and FLAG_OWN_FIX != 0,
                gapBefore = flags and FLAG_GAP_BEFORE != 0,
                sampledAtMillis = sampledAt,
            )
        }
    }
}
