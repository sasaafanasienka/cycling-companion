package com.velocompanion.protocol.crypto

import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.P256_PUBLIC_KEY_BYTES
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Транскрипты сопряжения: доказательство в `pair_request` и подтверждение в
 * `pair_reply` (AD-6, E01-REQ-45, E01-REQ-47).
 *
 * Раскладка каноническая и одна на обе стороны; меняться не может, иначе
 * доказательство перестанет сходиться у второй стороны:
 *
 * ```text
 * request = "vc/pair/v1/request" ‖ protoMin:u8 ‖ protoMax:u8
 *           ‖ deviceIdCompanion:8 ‖ deviceIdPrimary:8 ‖ ephemeralPubCompanion:65
 * confirm = "vc/pair/v1/confirm" ‖ protoMin:u8 ‖ protoMax:u8
 *           ‖ deviceIdCompanion:8 ‖ deviceIdPrimary:8
 *           ‖ ephemeralPubCompanion:65 ‖ ephemeralPubPrimary:65
 * ```
 *
 * `proof = HMAC-SHA256(pbkdf2(pin, salt), request)[0..7]` знает только владелец
 * PIN, поэтому неверный PIN отсекается до вывода `pairingKey`. `confirm`
 * доказывает, что `primary` вывел тот же ключ: в нём уже оба одноразовых ключа,
 * то есть обе половины транскрипта из ADR-006.
 *
 * Сравнение — `MessageDigest.isEqual`, а не `==`: иначе тег сравнивается по
 * времени и превращается в оракул (ADR-006).
 */
object PairingTranscript {

    /** Префикс транскрипта `pair_request`. */
    const val REQUEST_INFO: String = "vc/pair/v1/request"

    /** Префикс транскрипта `pair_reply`. */
    const val CONFIRM_INFO: String = "vc/pair/v1/confirm"

    /** Длина усечённого подтверждения — 8 байт, как `proof` в реестре. */
    const val PROOF_BYTES: Int = 8

    private const val ALGORITHM: String = "HmacSHA256"

    /** Доказательство для `pair_request` (сторона `companion`). */
    fun requestProof(
        pinKey: ByteArray,
        protoMin: Version,
        protoMax: Version,
        deviceIdCompanion: ByteArray,
        deviceIdPrimary: ByteArray,
        ephemeralPublicCompanion: ByteArray,
    ): ByteArray = truncate(
        hmac(
            pinKey,
            transcript(
                info = REQUEST_INFO,
                protoMin = protoMin,
                protoMax = protoMax,
                deviceIdCompanion = deviceIdCompanion,
                deviceIdPrimary = deviceIdPrimary,
                ephemeralPublicCompanion = ephemeralPublicCompanion,
                ephemeralPublicPrimary = null,
            ),
        ),
    )

    /** Проверка `pair_request.proof` на стороне `primary`, за постоянное время. */
    fun verifyRequestProof(
        pinKey: ByteArray,
        protoMin: Version,
        protoMax: Version,
        deviceIdCompanion: ByteArray,
        deviceIdPrimary: ByteArray,
        ephemeralPublicCompanion: ByteArray,
        proof: ByteArray,
    ): Boolean = MessageDigest.isEqual(
        requestProof(
            pinKey,
            protoMin,
            protoMax,
            deviceIdCompanion,
            deviceIdPrimary,
            ephemeralPublicCompanion,
        ),
        proof,
    )

    /** Подтверждение для `pair_reply` (сторона `primary`). */
    fun replyConfirm(
        pinKey: ByteArray,
        protoMin: Version,
        protoMax: Version,
        deviceIdCompanion: ByteArray,
        deviceIdPrimary: ByteArray,
        ephemeralPublicCompanion: ByteArray,
        ephemeralPublicPrimary: ByteArray,
    ): ByteArray = truncate(
        hmac(
            pinKey,
            transcript(
                info = CONFIRM_INFO,
                protoMin = protoMin,
                protoMax = protoMax,
                deviceIdCompanion = deviceIdCompanion,
                deviceIdPrimary = deviceIdPrimary,
                ephemeralPublicCompanion = ephemeralPublicCompanion,
                ephemeralPublicPrimary = ephemeralPublicPrimary,
            ),
        ),
    )

    /** Проверка `pair_reply.confirm` на стороне `companion`, за постоянное время. */
    fun verifyReplyConfirm(
        pinKey: ByteArray,
        protoMin: Version,
        protoMax: Version,
        deviceIdCompanion: ByteArray,
        deviceIdPrimary: ByteArray,
        ephemeralPublicCompanion: ByteArray,
        ephemeralPublicPrimary: ByteArray,
        confirm: ByteArray,
    ): Boolean = MessageDigest.isEqual(
        replyConfirm(
            pinKey,
            protoMin,
            protoMax,
            deviceIdCompanion,
            deviceIdPrimary,
            ephemeralPublicCompanion,
            ephemeralPublicPrimary,
        ),
        confirm,
    )

    private fun transcript(
        info: String,
        protoMin: Version,
        protoMax: Version,
        deviceIdCompanion: ByteArray,
        deviceIdPrimary: ByteArray,
        ephemeralPublicCompanion: ByteArray,
        ephemeralPublicPrimary: ByteArray?,
    ): ByteArray {
        require(deviceIdCompanion.size == HelloPayload.DEVICE_ID_BYTES) {
            "deviceIdCompanion должен быть ${HelloPayload.DEVICE_ID_BYTES} байт"
        }
        require(deviceIdPrimary.size == HelloPayload.DEVICE_ID_BYTES) {
            "deviceIdPrimary должен быть ${HelloPayload.DEVICE_ID_BYTES} байт"
        }
        require(ephemeralPublicCompanion.size == P256_PUBLIC_KEY_BYTES) {
            "ephemeralPubCompanion должен быть $P256_PUBLIC_KEY_BYTES байт"
        }
        if (ephemeralPublicPrimary != null) {
            require(ephemeralPublicPrimary.size == P256_PUBLIC_KEY_BYTES) {
                "ephemeralPubPrimary должен быть $P256_PUBLIC_KEY_BYTES байт"
            }
        }
        val infoBytes = info.toByteArray(Charsets.US_ASCII)
        val fixedBytes = infoBytes.size + 2 + 2 * HelloPayload.DEVICE_ID_BYTES +
            P256_PUBLIC_KEY_BYTES + (ephemeralPublicPrimary?.size ?: 0)
        val out = ByteArray(fixedBytes)
        var offset = 0
        infoBytes.copyInto(out, destinationOffset = offset)
        offset += infoBytes.size
        out[offset++] = protoMin.toByte()
        out[offset++] = protoMax.toByte()
        deviceIdCompanion.copyInto(out, destinationOffset = offset)
        offset += HelloPayload.DEVICE_ID_BYTES
        deviceIdPrimary.copyInto(out, destinationOffset = offset)
        offset += HelloPayload.DEVICE_ID_BYTES
        ephemeralPublicCompanion.copyInto(out, destinationOffset = offset)
        offset += P256_PUBLIC_KEY_BYTES
        ephemeralPublicPrimary?.copyInto(out, destinationOffset = offset)
        return out
    }

    private fun hmac(key: ByteArray, message: ByteArray): ByteArray {
        require(key.isNotEmpty()) { "ключ транскрипта пуст" }
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(key, ALGORITHM))
        return mac.doFinal(message)
    }

    private fun truncate(bytes: ByteArray): ByteArray = bytes.copyOf(PROOF_BYTES)
}
