package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `pair_proof` (`0x32`) — bulk ровно 32 байта, payload 28 (AD-6, E01-REQ-98):
 * `[sessionId:u32][nonce:8][tag:16]`.
 *
 * `tag = HMAC-SHA256(pairingKey, "vc/proof/v1" ‖ sessionId ‖ nonce ‖
 * protoMajor ‖ protoMinor)[0..15]`. Тег проверяется только по собранному
 * сообщению: в одиночном фрагменте доказательства не существует.
 */
data class PairProofPayload(
    val sessionId: Long,
    val nonce: ByteArray,
    val tag: ByteArray,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.PAIR_PROOF

    init {
        if (sessionId !in 0..0xFFFF_FFFFL) {
            payloadOutOfRange("sessionId", sessionId, 0, 0xFFFF_FFFFL)
        }
        require(nonce.size == NONCE_BYTES) { "nonce должен быть $NONCE_BYTES байт: ${nonce.size}" }
        require(tag.size == TAG_BYTES) { "tag должен быть $TAG_BYTES байт: ${tag.size}" }
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU32(sessionId)
        put(nonce)
        put(tag)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 28
        const val NONCE_BYTES: Int = 8
        const val TAG_BYTES: Int = 16

        fun fromBytes(bytes: ByteArray): PairProofPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            val sessionId = buffer.getU32()
            val nonce = ByteArray(NONCE_BYTES)
            buffer.get(nonce)
            val tag = ByteArray(TAG_BYTES)
            buffer.get(tag)
            return PairProofPayload(sessionId, nonce, tag)
        }
    }
}
