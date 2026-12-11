package com.velocompanion.companion.pairing

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.crypto.EcdhP256
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PairingKey
import com.velocompanion.protocol.crypto.PairingTranscript
import com.velocompanion.protocol.crypto.PinKdf
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.PairReplyPayload
import com.velocompanion.protocol.payload.PairRequestPayload
import com.velocompanion.protocol.payload.Role

/**
 * Фейки для JVM-тестов `companion`: хранилище в памяти, детерминированные ключи
 * и nonce, «собеседник» — честный `primary`, считающий те же формулы, что
 * `PairingCoordinator`, но без его машины состояний.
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

    fun preload(record: PairingRecord, pairingKey: ByteArray) = save(record, pairingKey)
}

/** Детерминированные одноразовые ключи: скаляр из семени, точка — арифметикой. */
internal class SeededEphemeralKeys(private var seed: Int = 0x55) : EphemeralKeySource {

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

/** Nonce: в тестах фиксирован и меняется по требованию. */
internal class SequentialNonceSource(start: Int = 0x31) : NonceSource {

    private var seed = start
    val issued: MutableList<ByteArray> = mutableListOf()

    override fun nextNonce(): ByteArray {
        val nonce = ByteArray(KeyConfirmation.NONCE_BYTES) { (seed + it).toByte() }
        seed = (seed + 1) and 0xFF
        issued += nonce
        return nonce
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
 * Честный `primary` для тестов клиента: принимает `pair_request` и отвечает
 * ровно так, как это делает координатор, — но без окон и счётчиков, потому что
 * они проверяются в `:primary`.
 */
internal class PrimarySide(
    val primaryId: ByteArray = hexToBytes("0102030405060708"),
    val companionId: ByteArray = hexToBytes("1112131415161718"),
) {

    val ephemeral: EphemeralKeyPair = EphemeralKeyPair(
        privateKey = ByteArray(32) { 0x77 },
        publicKey = EcdhP256.publicKeyFromPrivateForTests(ByteArray(32) { 0x77 }),
    )

    fun pinKey(pin: String): ByteArray =
        PinKdf.derive(pin.toCharArray(), PairingKey.pairSalt(primaryId, companionId))

    fun accepts(payload: PairRequestPayload, pin: String): Boolean =
        PairingTranscript.verifyRequestProof(
            pinKey(pin),
            payload.protoMin,
            payload.protoMax,
            companionId,
            primaryId,
            payload.ephemeralPublicKey,
            payload.proof,
        )

    fun pairingKey(payload: PairRequestPayload, pin: String): ByteArray = PairingKey.derive(
        ecdhSharedSecret = EcdhP256.sharedSecret(ephemeral.privateKey, payload.ephemeralPublicKey),
        pinKey = pinKey(pin),
        deviceIdPrimary = primaryId,
        deviceIdCompanion = companionId,
    )

    /** Ответ на `pair_request`; при `status != 0` подтверждение нулевое. */
    fun reply(
        payload: PairRequestPayload,
        pin: String,
        status: Int = 0,
        seq: Int = 40,
    ): Frame = Frame(
        seq = seq,
        payload = PairReplyPayload(
            status = status,
            ephemeralPublicKey = ephemeral.publicKey,
            confirm = if (status == 0) {
                PairingTranscript.replyConfirm(
                    pinKey = pinKey(pin),
                    protoMin = payload.protoMin,
                    protoMax = payload.protoMax,
                    deviceIdCompanion = companionId,
                    deviceIdPrimary = primaryId,
                    ephemeralPublicCompanion = payload.ephemeralPublicKey,
                    ephemeralPublicPrimary = ephemeral.publicKey,
                )
            } else {
                ByteArray(8)
            },
        ),
    )

    fun hello(deviceId: ByteArray = primaryId, seq: Int = 41): Frame = Frame(
        seq = seq,
        payload = HelloPayload(
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            role = Role.PRIMARY,
            caps = 0,
            deviceId = deviceId,
            appVersion = 1,
        ),
    )

    fun ack(ackedSeq: Int, status: Int, seq: Int = 42): Frame = Frame(
        seq = seq,
        payload = AckPayload(ackedSeq = ackedSeq, status = status),
    )
}
