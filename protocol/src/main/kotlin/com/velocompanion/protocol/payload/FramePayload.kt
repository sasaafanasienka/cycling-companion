package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * Полезная нагрузка кадра: раскладка конкретного типа плюс её байты.
 *
 * Каждая реализация знает свой [frameType] и умеет отдать канонические байты.
 * Фрагмент — тоже payload, но отдельный: он не притворяется целым
 * `notification` или `media_metadata` (E01-REQ-26).
 */
sealed interface FramePayload {
    val frameType: FrameType

    fun encode(): ByteArray

    /**
     * `true`, если строковое поле было урезано лимитом кадра. Кодек по этому
     * признаку выставляет `TRUNCATED` в `flags` (ADR-005, ADR-008).
     */
    val wasTruncated: Boolean get() = false
}

/**
 * Кусок bulk-сообщения: `[messageId:u8][fragmentIndex:u8][data…]` внутри кадра
 * того же типа (ADR-004, E01-REQ-22, E01-REQ-23).
 */
data class FragmentPayload(
    override val frameType: FrameType,
    val messageId: Int,
    val fragmentIndex: Int,
    val data: ByteArray,
) : FramePayload {

    init {
        require(frameType.isBulk) { "фрагментировать можно только bulk-кадр: $frameType" }
        require(messageId in 0..0xFF) { "messageId вне байта: $messageId" }
        require(fragmentIndex in 0 until FrameType.MAX_FRAGMENTS) {
            "fragmentIndex вне v2: $fragmentIndex"
        }
        require(data.isNotEmpty()) { "фрагмент без данных бессмысленен" }
        require(data.size <= frameType.maxPayloadBytes - FrameType.FRAGMENT_HEADER_BYTES) {
            "фрагмент длиннее, чем payload типа: ${data.size}"
        }
    }

    override fun encode(): ByteArray {
        val out = ByteArray(FrameType.FRAGMENT_HEADER_BYTES + data.size)
        out[0] = messageId.toByte()
        out[1] = fragmentIndex.toByte()
        data.copyInto(out, destinationOffset = FrameType.FRAGMENT_HEADER_BYTES)
        return out
    }
}
