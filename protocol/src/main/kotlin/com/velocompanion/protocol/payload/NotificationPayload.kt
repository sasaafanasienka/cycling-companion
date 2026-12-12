package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Utf8

/**
 * Типы событий кадра `notification` (AD-9).
 *
 * Значение [CALL] добавлено решением владельца 2026-12-11 аддитивно: оно живёт в
 * существующем байте `event`, раскладка кадра и major не меняются (AD-5). Читатель,
 * который значения не знает, обязан трактовать его как [POSTED] и посчитать
 * `unknown_event` (ADR-005, ADR-009).
 */
object NotificationEvent {
    const val POSTED: Int = 1
    const val UPDATED: Int = 2
    const val REMOVED: Int = 3
    const val MISSED_CALL: Int = 4

    /** Входящий звонок (ringing): единственная причина поднять жильца до 900 (E02-REQ-153). */
    const val CALL: Int = 5
}

/**
 * `notification` (`0x10`) — bulk, payload 7..176 байт (кадр ≤ 180):
 * `[event:u8][verdict:u8][notifId:u16][iconId:u8][senderLen:u8][sender…]
 * [textLen:u8][text…]`.
 *
 * Отправитель ≤ 20 байт UTF-8, текст ≤ 96 байт UTF-8; обрезка — по границе
 * символа, иначе кириллица или эмодзи развалились бы (E01-REQ-33).
 */
data class NotificationPayload(
    val event: Int,
    val verdict: Int,
    val notifId: Int,
    val iconId: Int,
    val sender: String,
    val text: String,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.NOTIFICATION

    init {
        if (event !in 0..0xFF) payloadOutOfRange("event", event.toLong(), 0, 0xFF)
        if (verdict !in 0..0xFF) payloadOutOfRange("verdict", verdict.toLong(), 0, 0xFF)
        if (notifId !in 0..0xFFFF) payloadOutOfRange("notifId", notifId.toLong(), 0, 0xFFFF)
        if (iconId !in 0..0xFF) payloadOutOfRange("iconId", iconId.toLong(), 0, 0xFF)
    }

    /** Отправитель после обрезки по границе символа. */
    val senderOnWire: String get() = Utf8.truncate(sender, SENDER_LIMIT_BYTES)

    /** Текст после обрезки по границе символа. */
    val textOnWire: String get() = Utf8.truncate(text, TEXT_LIMIT_BYTES)

    override val wasTruncated: Boolean
        get() = Utf8.byteLength(sender) > SENDER_LIMIT_BYTES || Utf8.byteLength(text) > TEXT_LIMIT_BYTES

    override fun encode(): ByteArray {
        val senderBytes = senderOnWire.toByteArray(Charsets.UTF_8)
        val textBytes = textOnWire.toByteArray(Charsets.UTF_8)
        val payloadBytes = FIXED_BYTES + senderBytes.size + textBytes.size
        return payloadBuffer(payloadBytes).apply {
            putU8(event)
            putU8(verdict)
            putU16(notifId)
            putU8(iconId)
            putU8(senderBytes.size)
            put(senderBytes)
            putU8(textBytes.size)
            put(textBytes)
        }.array()
    }

    companion object {
        const val SENDER_LIMIT_BYTES: Int = 20
        const val TEXT_LIMIT_BYTES: Int = 96
        const val FIXED_BYTES: Int = 7

        fun fromBytes(bytes: ByteArray): NotificationPayload? {
            if (bytes.size < FIXED_BYTES) return null
            val buffer = payloadReader(bytes)
            val event = buffer.getU8()
            val verdict = buffer.getU8()
            val notifId = buffer.getU16()
            val iconId = buffer.getU8()
            val senderLength = buffer.getU8()
            if (buffer.remaining() < senderLength + 1) return null
            val senderBytes = ByteArray(senderLength)
            buffer.get(senderBytes)
            val textLength = buffer.getU8()
            if (buffer.remaining() != textLength) return null
            val textBytes = ByteArray(textLength)
            buffer.get(textBytes)
            val sender = Utf8.decodeStrict(senderBytes) ?: return null
            val text = Utf8.decodeStrict(textBytes) ?: return null
            if (senderBytes.size > SENDER_LIMIT_BYTES || textBytes.size > TEXT_LIMIT_BYTES) return null
            return NotificationPayload(event, verdict, notifId, iconId, sender, text)
        }
    }
}
