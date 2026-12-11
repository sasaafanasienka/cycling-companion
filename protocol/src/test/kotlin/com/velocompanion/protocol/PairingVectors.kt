package com.velocompanion.protocol

import com.velocompanion.protocol.payload.HelloPayload

/**
 * Векторы сопряжения: фиксированные входы и ожидаемые значения, посчитанные
 * независимой реализацией (Python 3.13 + `cryptography` 51.0.1), а не кодом под
 * тестом. Тот же приём, что у [GoldenVectors]: литерал слева, вызов справа.
 *
 * Два идентификатора — 8 байт каждый, как `deviceId` в `hello`; соль пары — их
 * конкатенация (`PairingKey.SALT_BYTES` = 16).
 */
internal object PairingVectors {

    /** Приватный скаляр `companion`: 32 × `0x11`. */
    const val COMPANION_PRIVATE_HEX: String =
        "1111111111111111111111111111111111111111111111111111111111111111"

    /** Открытый ключ того же скаляра, несжатая точка. */
    const val COMPANION_PUBLIC_HEX: String =
        "040217e617f0b6443928278f96999e69a23a4f2c152bdf6d6cdf66e5b80282d4ed" +
            "194a7debcb97712d2dda3ca85aa8765a56f45fc758599652f2897c65306e5794"

    /** Приватный скаляр `primary`: 32 × `0x22`. */
    const val PRIMARY_PRIVATE_HEX: String =
        "2222222222222222222222222222222222222222222222222222222222222222"

    /** Открытый ключ `primary`, несжатая точка. */
    const val PRIMARY_PUBLIC_HEX: String =
        "04d65a93977caa3d1b081852ff57a79e465f1660577304baead505dd3a48589cf3" +
            "50185e895372df6221ea3a137557e473fddb6755f05bd507c3c533fce9c91285"

    /** Общий секрет ECDH двух скаляров, X-координата. */
    const val SHARED_SECRET_HEX: String =
        "ccfc261f58193c98ca4ad4a53bbac6f0ee29bc4d48438090446908622ca79af6"

    /** `deviceId` основного телефона. */
    const val DEVICE_ID_PRIMARY_HEX: String = "0102030405060708"

    /** `deviceId` телефона на руле. */
    const val DEVICE_ID_COMPANION_HEX: String = "1112131415161718"

    /** PIN, который райдер вводит на `companion`. */
    const val PIN: String = "123456"

    /** PBKDF2-HMAC-SHA256(«123456», соль пары, 210 000 итераций). */
    const val PIN_KEY_HEX: String =
        "5604d91d34fde376e7807f6b868ddcd47e991fdf1f73f1f74909fb5b85ef5128"

    /** Итоговый `pairingKey` — HKDF над `shared ‖ pinKey`. */
    const val PAIRING_KEY_HEX: String =
        "2ce1b1b412ab7f2f0ed42ced5819f29b98cfd8df2d0104a1f4b4f79cf264e83a"

    /** `pair_request.proof` для транскрипта с ключом `companion`. */
    const val REQUEST_PROOF_HEX: String = "d5983cbb4837bbe4"

    /** `pair_reply.confirm` для транскрипта с обоими одноразовыми ключами. */
    const val REPLY_CONFIRM_HEX: String = "699894306bb89830"

    /** `pair_proof.tag` при `sessionId` 7 и `nonce` `31..38`. */
    const val PROOF_TAG_HEX: String = "69281999b91a50812abecbbffaf52ec7"

    const val SESSION_ID: Long = 7

    fun companionPrivate(): ByteArray = Hex.decode(COMPANION_PRIVATE_HEX)

    fun companionPublic(): ByteArray = Hex.decode(COMPANION_PUBLIC_HEX)

    fun primaryPrivate(): ByteArray = Hex.decode(PRIMARY_PRIVATE_HEX)

    fun primaryPublic(): ByteArray = Hex.decode(PRIMARY_PUBLIC_HEX)

    fun deviceIdPrimary(): ByteArray = Hex.decode(DEVICE_ID_PRIMARY_HEX)

    fun deviceIdCompanion(): ByteArray = Hex.decode(DEVICE_ID_COMPANION_HEX)

    fun pairSalt(): ByteArray = deviceIdPrimary() + deviceIdCompanion()

    fun pinKey(): ByteArray = Hex.decode(PIN_KEY_HEX)

    fun nonce(): ByteArray = ByteArray(PairingKeyNonceBytes) { (0x31 + it).toByte() }

    /** Ровно восемь байт nonce, как в `pair_proof`. */
    const val PairingKeyNonceBytes: Int = 8

    /** Проверка, что литералы не разъехались по длине: 65 байт — точка, 8 — id. */
    fun assertShape(): Boolean =
        companionPublic().size == 65 &&
            primaryPublic().size == 65 &&
            deviceIdPrimary().size == HelloPayload.DEVICE_ID_BYTES &&
            deviceIdCompanion().size == HelloPayload.DEVICE_ID_BYTES
}
