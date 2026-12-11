package com.velocompanion.protocol.crypto

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import javax.crypto.KeyAgreement

/**
 * Одноразовый ECDH на P-256 для сопряжения по PIN (AD-6, E01-REQ-45).
 *
 * Здесь только чистые функции над байтами: `:protocol` запрещено само трогать
 * случайность (ADR-003), поэтому пару ключей генерирует приложение, а контракт
 * умеет ровно три вещи — вывести открытый ключ из скаляра, посчитать общий
 * секрет и проверить, что чужая точка лежит на кривой.
 *
 * Кодировка точки — несжатая, `04 ‖ X ‖ Y` по 32 байта, как в `pair_request` и
 * `pair_reply` (`P256_PUBLIC_KEY_BYTES` = 65). Скаляр — 32 байта big-endian.
 *
 * Вывод открытого ключа считается здесь арифметикой на `BigInteger`, а не через
 * `KeyFactory`: JCE не умеет строить открытый ключ из одного приватного, а
 * детерминированный вектор в тестах без этого не записать. Общий секрет, зато,
 * считает сам JCE (`KeyAgreement("ECDH")`) — то есть проверка «обе стороны
 * получают одно и то же» идёт через реализацию платформы.
 */
object EcdhP256 {

    /** Кривая AD-6; она же `prime256v1`, известная и JVM, и Android 26+. */
    const val CURVE_NAME: String = "secp256r1"

    /** Несжатая точка: `0x04` плюс две координаты по 32 байта. */
    const val PUBLIC_KEY_BYTES: Int = 65

    /** Приватный скаляр — 32 байта big-endian. */
    const val PRIVATE_KEY_BYTES: Int = 32

    /** Общий секрет ECDH — X-координата, 32 байта. */
    const val SHARED_SECRET_BYTES: Int = 32

    private const val COORDINATE_BYTES: Int = 32
    private const val UNCOMPRESSED_TAG: Int = 0x04
    private val THREE: BigInteger = BigInteger.valueOf(3)

    private val parameters: ECParameterSpec by lazy {
        val algorithmParameters = AlgorithmParameters.getInstance("EC")
        algorithmParameters.init(ECGenParameterSpec(CURVE_NAME))
        algorithmParameters.getParameterSpec(ECParameterSpec::class.java)
    }

    /**
     * Открытый ключ из приватного скаляра: `d·G`, несжатая точка 65 байт.
     *
     * **Только для тестов и векторов, никогда для настоящих ключей:** умножение
     * в аффинных координатах зависит от значения скаляра по времени, то есть
     * уязвимо к атакам по времени. В приложении пара ключей приходит из
     * `KeyPairGenerator`, а здесь нужна детерминированная проверка «скаляр → точка»,
     * без которой golden-вектор не записать.
     */
    fun publicKeyFromPrivateForTests(privateKey: ByteArray): ByteArray {
        require(privateKey.size == PRIVATE_KEY_BYTES) {
            "приватный ключ должен быть $PRIVATE_KEY_BYTES байт: ${privateKey.size}"
        }
        val params = parameters
        val scalar = BigInteger(1, privateKey)
        require(scalar.signum() > 0 && scalar < params.order) {
            "приватный скаляр вне порядка кривой"
        }
        val point = multiply(scalar, params.generator, params)
        require(point != ECPoint.POINT_INFINITY) { "скаляр дал точку на бесконечности" }
        return encodePoint(point)
    }

    /** Общий секрет ECDH: `d·Q` по X-координате, 32 байта. */
    fun sharedSecret(privateKey: ByteArray, peerPublicKey: ByteArray): ByteArray {
        require(privateKey.size == PRIVATE_KEY_BYTES) {
            "приватный ключ должен быть $PRIVATE_KEY_BYTES байт: ${privateKey.size}"
        }
        require(isValidPublicKey(peerPublicKey)) { "открытый ключ пира не лежит на P-256" }
        val params = parameters
        val keyFactory = KeyFactory.getInstance("EC")
        val privateKeyObject = keyFactory.generatePrivate(
            ECPrivateKeySpec(BigInteger(1, privateKey), params),
        )
        val publicKeyObject = keyFactory.generatePublic(
            ECPublicKeySpec(decodePoint(peerPublicKey), params),
        )
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKeyObject)
        agreement.doPhase(publicKeyObject, true)
        return leftPad(agreement.generateSecret(), SHARED_SECRET_BYTES)
    }

    /**
     * Лежит ли точка на кривой и внутри поля.
     *
     * Проверка обязательна: без неё чужая точка с подменённой координатой дала бы
     * неверный общий секрет вместо явного отказа (E01-REQ-45).
     */
    fun isValidPublicKey(publicKey: ByteArray): Boolean {
        if (publicKey.size != PUBLIC_KEY_BYTES) return false
        if (publicKey[0].toInt() and 0xFF != UNCOMPRESSED_TAG) return false
        val point = decodePoint(publicKey)
        val params = parameters
        val prime = fieldPrime(params)
        if (point.affineX.signum() <= 0 || point.affineX >= prime) return false
        if (point.affineY.signum() <= 0 || point.affineY >= prime) return false
        val left = point.affineY.multiply(point.affineY).mod(prime)
        val right = point.affineX.pow(3)
            .add(params.curve.a.multiply(point.affineX))
            .add(params.curve.b)
            .mod(prime)
        return left == right
    }

    private fun fieldPrime(params: ECParameterSpec): BigInteger =
        (params.curve.field as ECFieldFp).p

    private fun encodePoint(point: ECPoint): ByteArray = ByteArray(PUBLIC_KEY_BYTES).also { out ->
        out[0] = UNCOMPRESSED_TAG.toByte()
        fixedLength(point.affineX).copyInto(out, destinationOffset = 1)
        fixedLength(point.affineY).copyInto(out, destinationOffset = 1 + COORDINATE_BYTES)
    }

    private fun decodePoint(bytes: ByteArray): ECPoint = ECPoint(
        BigInteger(1, bytes.copyOfRange(1, 1 + COORDINATE_BYTES)),
        BigInteger(1, bytes.copyOfRange(1 + COORDINATE_BYTES, PUBLIC_KEY_BYTES)),
    )

    private fun fixedLength(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val unsigned = if (raw.size > COORDINATE_BYTES && raw[0] == 0.toByte()) {
            raw.copyOfRange(raw.size - COORDINATE_BYTES, raw.size)
        } else {
            raw
        }
        return leftPad(unsigned, COORDINATE_BYTES)
    }

    private fun leftPad(bytes: ByteArray, length: Int): ByteArray {
        require(bytes.size <= length) { "значение длиннее $length байт: ${bytes.size}" }
        if (bytes.size == length) return bytes
        return ByteArray(length).also { bytes.copyInto(it, destinationOffset = length - bytes.size) }
    }

    /** `k·P` удвоением-сложением в аффинных координатах: вызывается раз на пару. */
    private fun multiply(scalar: BigInteger, point: ECPoint, params: ECParameterSpec): ECPoint {
        val prime = fieldPrime(params)
        val curveA = params.curve.a
        var result = ECPoint.POINT_INFINITY
        var addend = point
        var remaining = scalar
        while (remaining.signum() > 0) {
            if (remaining.testBit(0)) result = add(result, addend, prime, curveA)
            addend = add(addend, addend, prime, curveA)
            remaining = remaining.shiftRight(1)
        }
        return result
    }

    private fun add(left: ECPoint, right: ECPoint, prime: BigInteger, curveA: BigInteger): ECPoint {
        if (left == ECPoint.POINT_INFINITY) return right
        if (right == ECPoint.POINT_INFINITY) return left
        val x1 = left.affineX
        val y1 = left.affineY
        val x2 = right.affineX
        val y2 = right.affineY
        val slope = if (x1 == x2) {
            // Вертикальная пара суммируется в бесконечность; иначе — удвоение.
            if (y1.add(y2).mod(prime).signum() == 0) return ECPoint.POINT_INFINITY
            x1.multiply(x1).multiply(THREE).add(curveA).mod(prime)
                .multiply(y1.shiftLeft(1).mod(prime).modInverse(prime))
                .mod(prime)
        } else {
            y2.subtract(y1).mod(prime)
                .multiply(x2.subtract(x1).mod(prime).modInverse(prime))
                .mod(prime)
        }
        val x3 = slope.multiply(slope).subtract(x1).subtract(x2).mod(prime)
        val y3 = slope.multiply(x1.subtract(x3)).subtract(y1).mod(prime)
        return ECPoint(x3, y3)
    }
}
