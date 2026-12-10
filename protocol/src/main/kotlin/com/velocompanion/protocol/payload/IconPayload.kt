package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `icon` (`0x11`) — bulk ровно 40 байт: `[iconId:u8][packageDigest:u16]
 * [format:u8][32 × битмап 16×16 1bpp]` (AD-9).
 *
 * Иконка передаётся один раз на пакет; `companion` кэширует её по
 * `(packageDigest, iconId)`.
 */
data class IconPayload(
    val iconId: Int,
    val packageDigest: Int,
    val format: Int,
    val bitmap: ByteArray,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.ICON

    init {
        if (iconId !in 0..0xFF) payloadOutOfRange("iconId", iconId.toLong(), 0, 0xFF)
        if (packageDigest !in 0..0xFFFF) payloadOutOfRange("packageDigest", packageDigest.toLong(), 0, 0xFFFF)
        if (format !in 0..0xFF) payloadOutOfRange("format", format.toLong(), 0, 0xFF)
        require(bitmap.size == BITMAP_BYTES) { "битмап иконки должен быть $BITMAP_BYTES байт: ${bitmap.size}" }
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU8(iconId)
        putU16(packageDigest)
        putU8(format)
        put(bitmap)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 36
        const val BITMAP_BYTES: Int = 32
        const val FORMAT_MONOCHROME_16X16: Int = 1

        fun fromBytes(bytes: ByteArray): IconPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            val iconId = buffer.getU8()
            val packageDigest = buffer.getU16()
            val format = buffer.getU8()
            val bitmap = ByteArray(BITMAP_BYTES)
            buffer.get(bitmap)
            return IconPayload(iconId, packageDigest, format, bitmap)
        }
    }
}
