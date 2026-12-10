package com.velocompanion.protocol.crypto

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * HKDF-SHA256 по RFC 5869 (AD-6).
 *
 * `pairingKey = HKDF-SHA256(ecdhShared ‖ PBKDF2(pin), salt = deviceIdP ‖
 * deviceIdC, info = "velocompanion/pair/v1")`. `javax.crypto.KDF` (API 33+)
 * не нужен: HKDF собирается из HMAC и работает на JVM и Android 26+.
 */
object Hkdf {

    private const val ALGORITHM: String = "HmacSHA256"

    /** Длина выхода одного блока SHA-256. */
    const val HASH_BYTES: Int = 32

    /** RFC 5869 ограничивает выход 255 блоками. */
    const val MAX_OUTPUT_BYTES: Int = 255 * HASH_BYTES

    /** `extract`: PRK = HMAC(salt, IKM). */
    fun extract(salt: ByteArray, inputKeyMaterial: ByteArray): ByteArray {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(salt, ALGORITHM))
        return mac.doFinal(inputKeyMaterial)
    }

    /** `expand`: T(i) = HMAC(PRK, T(i-1) ‖ info ‖ i), выход — первые [length] байт. */
    fun expand(pseudoRandomKey: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 0..MAX_OUTPUT_BYTES) { "length вне RFC 5869: $length" }
        if (length == 0) return ByteArray(0)
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(pseudoRandomKey, ALGORITHM))
        val output = ByteArray(length)
        var previousBlock = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.reset()
            mac.update(previousBlock)
            mac.update(info)
            mac.update(counter.toByte())
            previousBlock = mac.doFinal()
            val copied = minOf(previousBlock.size, length - offset)
            previousBlock.copyInto(output, destinationOffset = offset, endIndex = copied)
            offset += copied
            counter++
        }
        return output
    }

    /** `extract` + `expand` одной функцией: обычный способ вывести ключ. */
    fun derive(
        inputKeyMaterial: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int,
    ): ByteArray = expand(extract(salt, inputKeyMaterial), info, length)
}
