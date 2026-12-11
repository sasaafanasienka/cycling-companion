package com.velocompanion.companion.pairing

import com.velocompanion.protocol.crypto.KeyConfirmation
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

/**
 * Контракт сопряжения, общий для обоих концов пары (AD-6, E01-REQ-43..51).
 *
 * Здесь только правила и типы, которые обязаны совпадать у `primary` и
 * `companion` буквально: числа окна и счётчика, запись пары, хранилище ключа,
 * аудит и источники секретов. Роли различаются не этими типами, а машинами
 * состояний (`PairingCoordinator` и `PairingClient`), поэтому они живут в
 * отдельных файлах и не зеркалируются.
 *
 * Файл обязан быть одинаковым в обоих приложениях (проверяется
 * `checkAppCopyParity`): лимит окна, посчитанный по-разному на двух концах, —
 * это окно, которое закрывается на одном телефоне и молчит на другом.
 */

/**
 * Числа сопряжения.
 *
 * Окно — 5 минут (E01-REQ-44), отказов до закрытия — три (E01-REQ-48),
 * ожидание `ack` — 500 мс с одним повтором (ADR-006). Все значения — параметры,
 * потому что тест на JVM не должен ждать пять минут, чтобы проверить границу.
 */
data class PairingLimits(
    val windowMillis: Long = DEFAULT_WINDOW_MILLIS,
    val maxFailures: Int = DEFAULT_MAX_FAILURES,
    val ackTimeoutMillis: Long = DEFAULT_ACK_TIMEOUT_MILLIS,
    val pinDigits: Int = PIN_DIGITS,
) {

    init {
        require(windowMillis > 0) { "окно сопряжения должно быть положительным: $windowMillis" }
        require(maxFailures >= 1) { "порог отказов должен быть хотя бы 1: $maxFailures" }
        require(ackTimeoutMillis > 0) { "таймаут ack должен быть положительным: $ackTimeoutMillis" }
    }

    companion object {
        /** Пять минут окна сопряжения (E01-REQ-44). */
        const val DEFAULT_WINDOW_MILLIS: Long = 5 * 60 * 1000L

        /** Три отказа закрывают окно (E01-REQ-48). */
        const val DEFAULT_MAX_FAILURES: Int = 3

        /** Ожидание `ack` на `pair_proof` (ADR-006). */
        const val DEFAULT_ACK_TIMEOUT_MILLIS: Long = 500L

        /** PIN — ровно шесть цифр (E01-REQ-43). */
        const val PIN_DIGITS: Int = 6

        /** Нижняя и верхняя границы шестизначного PIN. */
        const val PIN_MIN: Int = 0
        const val PIN_MAX: Int = 999_999
    }
}

/** Почему пара не подтверждена; значение для журнала, а не текст для экрана. */
enum class ProofRejection {

    /** HMAC не сошёлся: чужой ключ, испорченный тег, неверный PIN. */
    PROOF_MISMATCH,

    /** `sessionId` не больше сохранённого: повтор или сброс данных (ADR-006). */
    REPLAY,

    /** Пары нет вовсе: `pairingKey` не сохранён или не читается. */
    NOT_PAIRED,

    /** Окно сопряжения закрыто: истекло или исчерпаны три отказа. */
    WINDOW_CLOSED,

    /**
     * Keystore не смог обернуть или прочитать ключ. Вывод ключа при этом верен,
     * но пару нельзя сохранить — это явный отказ, а не молчание (INV-5, AS-9).
     */
    STORAGE_UNAVAILABLE,

    /** `hello` пришёл от устройства, чей `deviceId` не совпал с записью пары. */
    PEER_MISMATCH,

    /** Кадр сопряжения пришёл до `hello`: `deviceId` пира ещё неизвестен. */
    PEER_UNKNOWN,

    /** `sessionId` исчерпан (u32): монотонность кончилась, нужно сопряжение заново. */
    SESSION_EXHAUSTED,
}

/** Кто пишет событие аудита. */
enum class PairRole {
    PRIMARY,
    COMPANION,
}

/**
 * Одно событие аудита сопряжения и доказательства пары.
 *
 * Полей ровно столько, сколько разрешено журналу (E01-REQ-51): роль, имя
 * события, `sessionId`, код статуса, счётчик отказов и причина. PIN,
 * `pairingKey`, `proof` и `tag` сюда не попадают никогда, и [describe] — тот
 * самый текст, который увидит журнал s09.
 */
data class PairAuditEvent(
    val role: PairRole,
    val name: String,
    val sessionId: Long? = null,
    val status: Int? = null,
    val failures: Int = 0,
    val rejection: ProofRejection? = null,
) {

    /** Строка для журнала: только метаданные, ни одного секрета. */
    fun describe(): String = buildString {
        append(role.name.lowercase()).append(' ').append(name)
        sessionId?.let { append(" session=").append(it) }
        status?.let { append(" status=").append(it) }
        append(" failures=").append(failures)
        rejection?.let { append(" reason=").append(it.name.lowercase()) }
    }

    override fun toString(): String = describe()

    companion object {
        /** Событие результата сопряжения по PIN (`pair_result` журнала). */
        const val NAME_PAIR_RESULT: String = "pair_result"

        /** Событие результата проверки `pair_proof` (`pair_proof_result` журнала). */
        const val NAME_PROOF_RESULT: String = "pair_proof_result"
    }
}

/**
 * Куда уходит аудит. По умолчанию — никуда: журнал сессии принадлежит s09
 * (E01-REQ-90..104), и до него приложение не заводит второй писатель.
 */
fun interface PairingAudit {

    fun record(event: PairAuditEvent)

    companion object {
        /** Заглушка по умолчанию: событие не пишется никуда. */
        val NONE: PairingAudit = PairingAudit { }
    }
}

/**
 * Запись пары: то, что переживает перезапуск (ADR-006).
 *
 * `sessionId` — монотонно растущий номер сессии пары; он же ключ свода двух
 * журналов (ADR-014), поэтому терять его нельзя: сброс означает повторное
 * сопряжение по PIN.
 */
class PairingRecord(
    val deviceIdPrimary: ByteArray,
    val deviceIdCompanion: ByteArray,
    val sessionId: Long,
    val pairedAtMillis: Long,
    val schemaVersion: Int = SCHEMA_VERSION,
    /**
     * BLE-адрес пира, с которым сопрягались (ADR-006, правило идентичности).
     * Заявка `deviceId` из `hello` подделывается, адрес приходит из линка;
     * `null` — запись старше этого поля, тогда проверяется только `deviceId`.
     */
    val peerAddress: String? = null,
) {

    init {
        require(deviceIdPrimary.size == DEVICE_ID_BYTES) { "deviceIdPrimary должен быть $DEVICE_ID_BYTES байт" }
        require(deviceIdCompanion.size == DEVICE_ID_BYTES) { "deviceIdCompanion должен быть $DEVICE_ID_BYTES байт" }
        require(sessionId in 0..MAX_SESSION_ID) { "sessionId вне u32: $sessionId" }
    }

    /** Копия с другим `sessionId` — новый номер сессии без новой записи. */
    fun withSessionId(newSessionId: Long): PairingRecord = PairingRecord(
        deviceIdPrimary = deviceIdPrimary.copyOf(),
        deviceIdCompanion = deviceIdCompanion.copyOf(),
        sessionId = newSessionId,
        pairedAtMillis = pairedAtMillis,
        schemaVersion = schemaVersion,
        peerAddress = peerAddress,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PairingRecord) return false
        return sessionId == other.sessionId &&
            pairedAtMillis == other.pairedAtMillis &&
            schemaVersion == other.schemaVersion &&
            peerAddress == other.peerAddress &&
            deviceIdPrimary.contentEquals(other.deviceIdPrimary) &&
            deviceIdCompanion.contentEquals(other.deviceIdCompanion)
    }

    override fun hashCode(): Int {
        var result = deviceIdPrimary.contentHashCode()
        result = 31 * result + deviceIdCompanion.contentHashCode()
        result = 31 * result + sessionId.hashCode()
        result = 31 * result + pairedAtMillis.hashCode()
        result = 31 * result + schemaVersion
        result = 31 * result + (peerAddress?.hashCode() ?: 0)
        return result
    }

    /** Без идентификаторов: они не секрет, но и не нужны вне криптографии. */
    override fun toString(): String =
        "PairingRecord(session=$sessionId, schema=$schemaVersion, pairedAt=$pairedAtMillis)"

    companion object {
        /** `deviceId` — 8 байт, как в `hello` (ADR-005). */
        const val DEVICE_ID_BYTES: Int = 8

        /** Верхняя граница `sessionId` — u32 из `pair_proof`. */
        const val MAX_SESSION_ID: Long = 0xFFFF_FFFFL

        /** Версия схемы записи пары; растёт вместе с форматом хранения. */
        const val SCHEMA_VERSION: Int = 1
    }
}

/**
 * Хранилище пары (E01-REQ-46).
 *
 * `pairingKey` существует на диске только обёрнутым неэкспортируемым ключом
 * `AndroidKeyStore` (AES/GCM), поэтому интерфейс не отдаёт ничего, кроме самого
 * ключа в памяти. JVM-фейк для тестов хранит байты как есть — это тест, а не
 * диск.
 */
interface PairingStore {

    fun loadRecord(): PairingRecord?

    /** `null`, если пары нет или обёртка не расшифровывается. */
    fun loadKey(): ByteArray?

    fun save(record: PairingRecord, pairingKey: ByteArray)

    /** Удаляет запись и ключ: смена PIN и повторное сопряжение (ADR-006). */
    fun clear()
}

/** Одноразовая пара P-256: то, что уходит в `pair_request`/`pair_reply`. */
class EphemeralKeyPair(
    val privateKey: ByteArray,
    val publicKey: ByteArray,
) {
    init {
        require(publicKey.size == PUBLIC_KEY_BYTES) { "publicKey должен быть $PUBLIC_KEY_BYTES байт" }
        require(privateKey.size == PRIVATE_KEY_BYTES) { "privateKey должен быть $PRIVATE_KEY_BYTES байт" }
    }

    companion object {
        const val PUBLIC_KEY_BYTES: Int = 65
        const val PRIVATE_KEY_BYTES: Int = 32
    }
}

/** Источник одноразовых ключей; в тестах — фиксированные векторы. */
fun interface EphemeralKeySource {
    fun generate(): EphemeralKeyPair
}

/**
 * Источник PIN. На `primary` — генератор шести цифр (E01-REQ-43); на
 * `companion` PIN приходит от райдера, поэтому источник там не используется, но
 * тип общий: лимиты и формат PIN обязаны совпадать.
 */
fun interface PinSource {
    fun nextPin(): String
}

/** Источник `nonce` доказательства: 8 случайных байт (ADR-006). */
fun interface NonceSource {
    fun nextNonce(): ByteArray
}

/**
 * Генератор PIN на `SecureRandom`.
 *
 * `nextInt(1_000_000)` даёт 0..999_999, а ведущие нули восстанавливаются
 * `padStart`: PIN `000042` — такой же шестизначный, как `123456`. Смещение
 * распределения из-за модуля 2^32 на 10^6 пренебрежимо и на 20 бит энтропии не
 * влияет (PIN защищён ещё и SC-каналом, ADR-006).
 */
class SecurePinSource(private val random: SecureRandom = SecureRandom()) : PinSource {

    override fun nextPin(): String {
        val value = random.nextInt(1_000_000)
        return value.toString().padStart(PairingLimits.PIN_DIGITS, '0')
    }
}

/** `nonce` из `SecureRandom`; длина — 8 байт, как в `pair_proof`. */
class SecureNonceSource(private val random: SecureRandom = SecureRandom()) : NonceSource {

    override fun nextNonce(): ByteArray =
        ByteArray(KeyConfirmation.NONCE_BYTES).also { random.nextBytes(it) }
}

/**
 * Одноразовые ключи P-256 средствами JCE: `KeyPairGenerator("EC")` и
 * `secp256r1` доступны без гардов на JVM и на Android 26+ (ADR-006).
 *
 * Открытый ключ кодируется несжатой точкой `04 ‖ X ‖ Y` — ровно то, что несут
 * `pair_request` и `pair_reply`; приватный скаляр — 32 байта big-endian.
 */
class SecureEphemeralKeySource(private val random: SecureRandom = SecureRandom()) : EphemeralKeySource {

    override fun generate(): EphemeralKeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec(CURVE_NAME), random)
        val pair = generator.generateKeyPair()
        val private = (pair.private as ECPrivateKey).s
        val public = (pair.public as ECPublicKey).w
        return EphemeralKeyPair(
            privateKey = leftPad(trimLeadingZero(private), EphemeralKeyPair.PRIVATE_KEY_BYTES),
            publicKey = ByteArray(EphemeralKeyPair.PUBLIC_KEY_BYTES).also { out ->
                out[0] = 0x04
                leftPad(trimLeadingZero(public.affineX), 32).copyInto(out, destinationOffset = 1)
                leftPad(trimLeadingZero(public.affineY), 32).copyInto(out, destinationOffset = 33)
            },
        )
    }

    private fun trimLeadingZero(value: java.math.BigInteger): ByteArray {
        val bytes = value.toByteArray()
        return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
    }

    private fun leftPad(bytes: ByteArray, length: Int): ByteArray {
        require(bytes.size <= length) { "значение длиннее $length байт: ${bytes.size}" }
        if (bytes.size == length) return bytes
        return ByteArray(length).also { bytes.copyInto(it, destinationOffset = length - bytes.size) }
    }

    private companion object {
        /** Та же кривая, что у контракта (AD-6). */
        const val CURVE_NAME: String = "secp256r1"
    }
}

/**
 * Счётчик `seq` отправляемых кадров: 8 бит, переполняется каждые 256 кадров
 * (ADR-004). Получатель различает дубли по окну, а не по абсолютному значению,
 * поэтому «сброс в ноль» — штатное поведение, а не ошибка.
 */
class SeqCounter(startAt: Int = 0) {

    private var next: Int = startAt and 0xFF

    fun next(): Int {
        val current = next
        next = (current + 1) and 0xFF
        return current
    }
}
