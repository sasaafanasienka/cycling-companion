package com.velocompanion.primary.pairing

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.crypto.EcdhP256
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PairingKey
import com.velocompanion.protocol.crypto.PairingTranscript
import com.velocompanion.protocol.crypto.PinKdf
import com.velocompanion.protocol.payload.PairProofPayload
import com.velocompanion.protocol.payload.PairRequestPayload

/**
 * Фейки сопряжения для JVM-тестов: хранилище в памяти, фиксированные PIN,
 * nonce и одноразовые ключи. Ни один из них не трогает Android — в этом и
 * смысл: вся логика гейта проверяется без эмулятора (ADR-014).
 */

internal fun hexToBytes(text: String): ByteArray {
    require(text.length % 2 == 0) { "hex нечётной длины: $text" }
    return ByteArray(text.length / 2) { index ->
        text.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

internal fun bytesToHex(bytes: ByteArray): String {
    val digits = "0123456789abcdef"
    return buildString(bytes.size * 2) {
        bytes.forEach { byte ->
            val value = byte.toInt() and 0xFF
            append(digits[value ushr 4]).append(digits[value and 0x0F])
        }
    }
}

/** Хранилище пары в памяти: то же, что Keystore-обёртка, но без диска. */
internal class FakePairingStore : PairingStore {

    private var record: PairingRecord? = null
    private var key: ByteArray? = null


    /** Эмуляция отказа Keystore: `save` бросает, как неисправный провайдер. */
    var failOnSave: Boolean = false

    override fun loadRecord(): PairingRecord? = record?.let {
        PairingRecord(
            deviceIdPrimary = it.deviceIdPrimary.copyOf(),
            deviceIdCompanion = it.deviceIdCompanion.copyOf(),
            sessionId = it.sessionId,
            pairedAtMillis = it.pairedAtMillis,
            schemaVersion = it.schemaVersion,
            peerAddress = it.peerAddress,
        )
    }

    override fun loadKey(): ByteArray? = key?.copyOf()

    override fun save(record: PairingRecord, pairingKey: ByteArray) {
        if (failOnSave) throw IllegalStateException("Keystore недоступен")
        this.record = record
        this.key = pairingKey.copyOf()
    }

    override fun clear() {
        record = null
        key = null
    }

    /** Запись пары, существовавшая до запуска: эмуляция «сопрягали раньше». */
    fun preload(record: PairingRecord, pairingKey: ByteArray) = save(record, pairingKey)
}

/** PIN, который «показан на экране»: фиксированный, чтобы вектор был воспроизводим. */
internal class FixedPinSource(var pin: String = "042519") : PinSource {
    override fun nextPin(): String = pin
}

/** Детерминированные одноразовые ключи: скаляр из семени, точка — арифметикой. */
internal class SeededEphemeralKeys(private var seed: Int = 0x11) : EphemeralKeySource {

    val generated: MutableList<EphemeralKeyPair> = mutableListOf()

    override fun generate(): EphemeralKeyPair {
        val privateKey = ByteArray(32) { seed.toByte() }
        val pair = EphemeralKeyPair(
            privateKey = privateKey,
            publicKey = EcdhP256.publicKeyFromPrivateForTests(privateKey),
        )
        seed = (seed + 1) and 0xFF
        generated += pair
        return pair
    }
}

/** Записывает события аудита, чтобы проверить их на отсутствие секретов. */
internal class RecordingAudit : PairingAudit {

    val events: MutableList<PairAuditEvent> = mutableListOf()

    override fun record(event: PairAuditEvent) {
        events += event
    }

    fun describeAll(): String = events.joinToString("\n") { it.describe() }
}

/**
 * Противоположный конец пары: считает то же, что `companion`, но без его
 * машины состояний. Нужен, чтобы `primary` проверялся на настоящих
 * доказательствах, а не на подделках.
 */
internal class CompanionSide(
    val primaryId: ByteArray = hexToBytes("0102030405060708"),
    val companionId: ByteArray = hexToBytes("1112131415161718"),
) {

    fun pinKey(pin: String): ByteArray =
        PinKdf.derive(pin.toCharArray(), PairingKey.pairSalt(primaryId, companionId))

    fun pairRequest(
        ephemeral: EphemeralKeyPair,
        pin: String = "042519",
        seq: Int = 20,
    ): Frame = Frame(
        seq = seq,
        payload = PairRequestPayload(
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            ephemeralPublicKey = ephemeral.publicKey,
            proof = PairingTranscript.requestProof(
                pinKey = pinKey(pin),
                protoMin = Version.V1_0,
                protoMax = Version.V1_0,
                deviceIdCompanion = companionId,
                deviceIdPrimary = primaryId,
                ephemeralPublicCompanion = ephemeral.publicKey,
            ),
        ),
    )

    fun pairProof(
        sessionId: Long,
        pairingKey: ByteArray,
        nonce: ByteArray = ByteArray(8) { (0x41 + it).toByte() },
        seq: Int = 21,
    ): Frame = Frame(
        seq = seq,
        payload = PairProofPayload(
            sessionId = sessionId,
            nonce = nonce,
            tag = KeyConfirmation.pairProofTag(pairingKey, sessionId, nonce),
        ),
    )

    fun pairProofWithTag(sessionId: Long, nonce: ByteArray, tag: ByteArray, seq: Int = 21): Frame = Frame(
        seq = seq,
        payload = PairProofPayload(sessionId = sessionId, nonce = nonce, tag = tag),
    )
}

/**
 * Стенд одной стороны: координатор `primary`, фейковое хранилище, фиксированные
 * PIN и ключи, плюс «собеседник» [CompanionSide].
 */
internal class PairingFixture(
    windowMillis: Long = PairingLimits.DEFAULT_WINDOW_MILLIS,
    maxFailures: Int = PairingLimits.DEFAULT_MAX_FAILURES,
    pin: String = "042519",
) {

    val companion = CompanionSide()
    val primaryId: ByteArray = companion.primaryId
    val companionId: ByteArray = companion.companionId
    val store = FakePairingStore()
    val audit = RecordingAudit()
    val pins = FixedPinSource(pin)
    val keys = SeededEphemeralKeys()
    val limits = PairingLimits(windowMillis = windowMillis, maxFailures = maxFailures)
    val nonce = ByteArray(8) { (0x31 + it).toByte() }
    val coordinator = PairingCoordinator(
        localDeviceId = primaryId,
        pinSource = pins,
        ephemeralKeys = keys,
        store = store,
        audit = audit,
        limits = limits,
    )

    /** `hello` от `companion`, как его пришлёт настоящий клиент. */
    fun peerHello(deviceId: ByteArray = companionId): Frame = Frame(
        seq = 30,
        payload = com.velocompanion.protocol.payload.HelloPayload(
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            role = com.velocompanion.protocol.payload.Role.COMPANION,
            caps = 0,
            deviceId = deviceId,
            appVersion = 1,
        ),
    )

    /** Полный рукопожатный обмен до `pair_request`: обе стороны сказали hello. */
    fun exchangeHello() {
        coordinator.onFrame(peerHello(), nowMillis = 0)
    }

    /** Новая сессия связи: прошлая потеряна, `hello` сказан заново. */
    fun newSession() {
        coordinator.onLinkLost()
        exchangeHello()
    }

    /** Адрес из линка и `hello` — в том порядке, в каком их видит координатор. */
    fun newSessionFrom(address: String) {
        coordinator.onLinkLost()
        coordinator.onPeerAddress(address)
        exchangeHello()
    }
}
