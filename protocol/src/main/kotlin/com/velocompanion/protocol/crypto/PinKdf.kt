package com.velocompanion.protocol.crypto

import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2-HMAC-SHA256 для PIN-ключа (AD-6, AS-2).
 *
 * Параметры фиксированы: 210 000 итераций, 16-байтная соль на пару, 256-битный
 * ключ. `PBKDF2WithHmacSHA256` появился ровно в API 26, то есть на полу
 * `minSdk`; гард не нужен.
 */
object PinKdf {

    private const val ALGORITHM: String = "PBKDF2WithHmacSHA256"

    /** Итерации по AS-2: 210 000. */
    const val DEFAULT_ITERATIONS: Int = 210_000

    /** Соль на пару — 16 байт. */
    const val SALT_BYTES: Int = 16

    /** Длина PIN-ключа — 256 бит. */
    const val KEY_BITS: Int = 256

    fun derive(
        pin: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_ITERATIONS,
        keyBits: Int = KEY_BITS,
    ): ByteArray {
        require(salt.isNotEmpty()) { "соль PIN-ключа пуста" }
        require(iterations > 0) { "итераций PBKDF2 должно быть больше нуля: $iterations" }
        require(keyBits > 0 && keyBits % 8 == 0) { "длина ключа должна быть кратна 8: $keyBits" }
        val spec = PBEKeySpec(pin, salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
