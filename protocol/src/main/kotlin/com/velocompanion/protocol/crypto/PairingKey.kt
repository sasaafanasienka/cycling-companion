package com.velocompanion.protocol.crypto

import com.velocompanion.protocol.payload.HelloPayload

/**
 * Вывод долговременного `pairingKey` (AD-6, E01-REQ-45).
 *
 * `pairingKey = HKDF-SHA256(IKM = ecdhShared ‖ PBKDF2(pin, salt),
 * salt = deviceIdPrimary ‖ deviceIdCompanion, info = "velocompanion/pair/v1")`.
 *
 * Соль одна и та же для PBKDF2 и для HKDF, и это не совпадение: 16 байт соли по
 * AS-2 — ровно два восьмибайтных `deviceId` из `hello`, поэтому соль не нужно
 * передавать отдельным полем, а `pair_request`/`pair_reply` остаются
 * замороженными на 79/78 байтах (ADR-005, ADR-006).
 */
object PairingKey {

    /** `info` HKDF; строка из AD-6 дословно. */
    const val INFO: String = "velocompanion/pair/v1"

    /** Длина долговременного ключа — 256 бит. */
    const val KEY_BYTES: Int = 32

    /** Соль пары: `deviceIdPrimary ‖ deviceIdCompanion`. */
    const val SALT_BYTES: Int = 2 * HelloPayload.DEVICE_ID_BYTES

    /** Соль пары из двух идентификаторов; порядок фиксирован — primary первым. */
    fun pairSalt(deviceIdPrimary: ByteArray, deviceIdCompanion: ByteArray): ByteArray {
        require(deviceIdPrimary.size == HelloPayload.DEVICE_ID_BYTES) {
            "deviceIdPrimary должен быть ${HelloPayload.DEVICE_ID_BYTES} байт"
        }
        require(deviceIdCompanion.size == HelloPayload.DEVICE_ID_BYTES) {
            "deviceIdCompanion должен быть ${HelloPayload.DEVICE_ID_BYTES} байт"
        }
        return deviceIdPrimary + deviceIdCompanion
    }

    fun derive(
        ecdhSharedSecret: ByteArray,
        pinKey: ByteArray,
        deviceIdPrimary: ByteArray,
        deviceIdCompanion: ByteArray,
    ): ByteArray {
        require(ecdhSharedSecret.size == EcdhP256.SHARED_SECRET_BYTES) {
            "общий секрет должен быть ${EcdhP256.SHARED_SECRET_BYTES} байт: ${ecdhSharedSecret.size}"
        }
        require(pinKey.isNotEmpty()) { "ключ PIN пуст" }
        val inputKeyMaterial = ecdhSharedSecret + pinKey
        return Hkdf.derive(
            inputKeyMaterial = inputKeyMaterial,
            salt = pairSalt(deviceIdPrimary, deviceIdCompanion),
            info = INFO.toByteArray(Charsets.US_ASCII),
            length = KEY_BYTES,
        )
    }
}
