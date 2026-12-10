package com.velocompanion.protocol.crypto

import com.velocompanion.protocol.Version
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Подтверждение пары: `pair_proof.tag` (AD-6, E01-REQ-98).
 *
 * `tag = HMAC-SHA256(pairingKey, "vc/proof/v1" ‖ sessionId:u32le ‖ nonce:8 ‖
 * protoMajor:u8 ‖ protoMinor:u8)[0..15]`. Это единственное место, где тег
 * считается; `primary` проверяет его тем же кодом и только по собранному
 * сообщению, никогда по фрагменту.
 */
object KeyConfirmation {

    private const val ALGORITHM: String = "HmacSHA256"

    /** ASCII-префикс транскрипта доказательства. */
    const val PROOF_INFO: String = "vc/proof/v1"

    /** Усечение тега до 16 байт — ровно столько несёт payload. */
    const val TAG_BYTES: Int = 16

    /** Размер nonce в доказательстве. */
    const val NONCE_BYTES: Int = 8

    /** Размер `sessionId` в транскрипте — u32. */
    const val SESSION_ID_BYTES: Int = 4

    /** Размер версии в транскрипте — `major:u8` + `minor:u8`. */
    const val VERSION_BYTES: Int = 2

    fun pairProofTag(
        pairingKey: ByteArray,
        sessionId: Long,
        nonce: ByteArray,
        version: Version = Version.V1_0,
    ): ByteArray {
        require(pairingKey.isNotEmpty()) { "pairingKey пуст" }
        require(sessionId in 0..0xFFFF_FFFFL) { "sessionId вне u32: $sessionId" }
        require(nonce.size == NONCE_BYTES) { "nonce должен быть $NONCE_BYTES байт: ${nonce.size}" }
        val info = PROOF_INFO.toByteArray(Charsets.US_ASCII)
        val transcriptBytes = info.size + SESSION_ID_BYTES + NONCE_BYTES + VERSION_BYTES
        val message = ByteBuffer.allocate(transcriptBytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(info)
            .putInt(sessionId.toInt())
            .put(nonce)
            .put(version.major.toByte())
            .put(version.minor.toByte())
            .array()
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(pairingKey, ALGORITHM))
        return mac.doFinal(message).copyOf(TAG_BYTES)
    }

    /** Сравнение за постоянное время: `MessageDigest.isEqual`, а не `==`. */
    fun verifyPairProofTag(
        pairingKey: ByteArray,
        sessionId: Long,
        nonce: ByteArray,
        tag: ByteArray,
        version: Version = Version.V1_0,
    ): Boolean = MessageDigest.isEqual(pairProofTag(pairingKey, sessionId, nonce, version), tag)
}
