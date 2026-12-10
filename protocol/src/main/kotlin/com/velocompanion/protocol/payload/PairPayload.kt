package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Version

/** Статусы `pair_reply` из ADR-006. */
object PairReplyStatus {
    const val OK: Int = 0
    const val PROOF_REJECTED: Int = 1
    const val WINDOW_CLOSED: Int = 2
}

/** Размер несжатой точки P-256: `0x04 || X || Y`. */
const val P256_PUBLIC_KEY_BYTES: Int = 65

/**
 * `pair_request` (`0x30`) — bulk ровно 79 байт (payload 75):
 * `[protoMin:u8][protoMax:u8][ephemeralPub:65][proof:8]`.
 *
 * `proof = HMAC-SHA256(pbkdf2(pin), transcript)[0..7]`; сам вывод ключа и
 * рукопожатие — история s04, здесь только раскладка и её байты.
 */
data class PairRequestPayload(
    val protoMin: Version,
    val protoMax: Version,
    val ephemeralPublicKey: ByteArray,
    val proof: ByteArray,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.PAIR_REQUEST

    init {
        require(protoMin.major == protoMax.major) { "диапазон pair_request пересекает major" }
        require(protoMin.minor <= protoMax.minor) { "пустой диапазон pair_request" }
        require(ephemeralPublicKey.size == P256_PUBLIC_KEY_BYTES) {
            "ephemeralPub должен быть $P256_PUBLIC_KEY_BYTES байт: ${ephemeralPublicKey.size}"
        }
        require(proof.size == PROOF_BYTES) { "proof должен быть $PROOF_BYTES байт: ${proof.size}" }
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU8(protoMin.wireByte)
        putU8(protoMax.wireByte)
        put(ephemeralPublicKey)
        put(proof)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 75
        const val PROOF_BYTES: Int = 8

        fun fromBytes(bytes: ByteArray): PairRequestPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            val protoMin = Version.fromWireByte(buffer.getU8())
            val protoMax = Version.fromWireByte(buffer.getU8())
            if (protoMin.major != protoMax.major || protoMin.minor > protoMax.minor) return null
            val ephemeral = ByteArray(P256_PUBLIC_KEY_BYTES)
            buffer.get(ephemeral)
            val proof = ByteArray(PROOF_BYTES)
            buffer.get(proof)
            return PairRequestPayload(protoMin, protoMax, ephemeral, proof)
        }
    }
}

/**
 * `pair_reply` (`0x31`) — bulk ровно 78 байт (payload 74):
 * `[status:u8][ephemeralPub:65][confirm:8]`.
 */
data class PairReplyPayload(
    val status: Int,
    val ephemeralPublicKey: ByteArray,
    val confirm: ByteArray,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.PAIR_REPLY

    init {
        if (status !in 0..0xFF) payloadOutOfRange("status", status.toLong(), 0, 0xFF)
        require(ephemeralPublicKey.size == P256_PUBLIC_KEY_BYTES) {
            "ephemeralPub должен быть $P256_PUBLIC_KEY_BYTES байт: ${ephemeralPublicKey.size}"
        }
        require(confirm.size == CONFIRM_BYTES) { "confirm должен быть $CONFIRM_BYTES байт: ${confirm.size}" }
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU8(status)
        put(ephemeralPublicKey)
        put(confirm)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 74
        const val CONFIRM_BYTES: Int = 8

        fun fromBytes(bytes: ByteArray): PairReplyPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            val status = buffer.getU8()
            val ephemeral = ByteArray(P256_PUBLIC_KEY_BYTES)
            buffer.get(ephemeral)
            val confirm = ByteArray(CONFIRM_BYTES)
            buffer.get(confirm)
            return PairReplyPayload(status, ephemeral, confirm)
        }
    }
}
