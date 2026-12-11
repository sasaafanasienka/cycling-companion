package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.crypto.EcdhP256
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PairingKey
import com.velocompanion.protocol.crypto.PairingTranscript
import com.velocompanion.protocol.crypto.PinKdf
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.PairProofPayload
import com.velocompanion.protocol.payload.PairReplyPayload
import com.velocompanion.protocol.payload.PairReplyStatus
import com.velocompanion.protocol.payload.PairRequestPayload
import com.velocompanion.protocol.payload.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Машина сопряжения на `companion` (AD-6, E01-REQ-43..50, E01-REQ-99..101).
 *
 * Симметрична [PairingCoordinator] на `primary` и так же не знает Android: время,
 * случайность, хранилище и транспорт приходят интерфейсами, поэтому PIN-сценарий,
 * три отказа и `pair_proof` проверяются на JVM.
 *
 * Что делает клиент:
 *
 * 1. Ссылка поднялась — отправляет `hello` ([onLinkLive]).
 * 2. Получил `hello` от `primary`: если `pairingKey` сохранён — сразу
 *    `pair_proof` с номером сессии на единицу больше сохранённого; если нет —
 *    переходит в [CompanionPairingState.PinEntry].
 * 3. PIN с экрана `primary` превращается в `pair_request` ([submitPin]); сам PIN
 *    нигде не сохраняется, остаётся только PBKDF2-ключ до ответа.
 * 4. `pair_reply(status=0)` с верным `confirm` — ключ и запись пары сохранены,
 *    сессия подтверждена. `status=1` — PIN не подошёл, счётчик растёт.
 * 5. На `pair_proof` ждёт `ack` 500 мс; один повтор с новым `nonce`, дальше
 *    отказ. Три отрицательных `ack` — [CompanionPairingState.PairNotConfirmed],
 *    без бесконечного ретрая (INV-5).
 */
class PairingClient(
    private val localDeviceId: ByteArray,
    private val ephemeralKeys: EphemeralKeySource,
    private val nonces: NonceSource,
    private val store: PairingStore,
    private val audit: PairingAudit = PairingAudit.NONE,
    private val limits: PairingLimits = PairingLimits(),
    private val seq: SeqCounter = SeqCounter(),
) {

    init {
        require(localDeviceId.size == PairingRecord.DEVICE_ID_BYTES) {
            "deviceId должен быть ${PairingRecord.DEVICE_ID_BYTES} байт: ${localDeviceId.size}"
        }
    }

    /** Запрос собран, ждём `pair_reply`; PIN уже превращён в ключ и забыт. */
    private class PendingRequest(
        val ephemeral: EphemeralKeyPair,
        val pinKey: ByteArray,
        val protoMin: Version,
        val protoMax: Version,
    )

    /** Доказательство отправлено, ждём `ack`; повтор разрешён один раз. */
    private class PendingProof(
        val sessionId: Long,
        var nonce: ByteArray,
        var sentAtMillis: Long,
        var retried: Boolean,
        /** `seq` отправленного кадра: `ack` обязан ссылаться именно на него (F-3). */
        var seq: Int = 0,
    )

    private val _state = MutableStateFlow<CompanionPairingState>(CompanionPairingState.Idle)
    private val _degradation = MutableStateFlow<CompanionDegradation?>(null)

    /** Что показать на экране руля. */
    val state: StateFlow<CompanionPairingState> = _state.asStateFlow()

    /** Почему сопряжение сейчас невозможно (INV-5); `null` — всё в порядке. */
    val degradation: StateFlow<CompanionDegradation?> = _degradation.asStateFlow()

    private var peerDeviceId: ByteArray? = null
    private var peerAddress: String? = null
    private var pendingRequest: PendingRequest? = null
    private var pendingProof: PendingProof? = null
    private var failures: Int = 0
    private var proofSentForSession: Boolean = false

    /** Подтверждена ли пара в этой сессии; открывается только `ack(0)`. */
    val sessionConfirmed: Boolean get() = _state.value is CompanionPairingState.Paired

    fun onPlatformStatus(permissions: PermissionState, bluetooth: BluetoothStatus) {
        _degradation.value = when {
            bluetooth == BluetoothStatus.NO_ADAPTER -> CompanionDegradation.BluetoothUnavailable
            bluetooth == BluetoothStatus.OFF -> CompanionDegradation.BluetoothOff
            permissions is PermissionState.Denied ->
                CompanionDegradation.PermissionDenied(permissions.missing, permissions.reason)

            permissions is PermissionState.Unavailable ->
                CompanionDegradation.BluetoothUnavailable

            else -> null
        }
    }

    /** Ссылка поднялась: `hello` — первый кадр сессии. */
    fun onLinkLive(): List<Frame> {
        pendingRequest = null
        pendingProof = null
        proofSentForSession = false
        failures = 0
        _state.value = CompanionPairingState.Idle
        return listOf(helloFrame())
    }

    /** Ссылка пропала: неподтверждённое доказательство больше не ждём. */
    fun onLinkLost() {
        pendingProof = null
        pendingRequest = null
        proofSentForSession = false
        peerAddress = null
    }

    /**
     * Адрес подключившегося `primary` из линка (ADR-006, правило идентичности).
     *
     * `deviceId` из `hello` — заявка и подделывается; адрес приходит из
     * соединения. При существующей записи чужой адрес — «это не та пара»: тег не
     * выдаётся, запись цела.
     */
    fun onPeerAddress(address: String?) {
        peerAddress = address
        val record = store.loadRecord() ?: return
        if (!addressMatches(record, address)) {
            _state.value = CompanionPairingState.ForeignPeer
        }
    }

    private fun addressMatches(record: PairingRecord, address: String?): Boolean =
        record.peerAddress == null || address == record.peerAddress

    /** OS-bond потерян: пара остаётся, но линк без шифрования не поднимется (E01-REQ-50). */
    fun onBondMissing() {
        pendingProof = null
        _state.value = CompanionPairingState.PairAgainNeeded
    }

    /**
     * OS требует спаривания, а записи пары нет: это не «пара не подтверждена»,
     * а шаг системного диалога (F-6, E01-REQ-50).
     */
    fun onBondRequired(encryptionRequiredByOs: Boolean) {
        pendingProof = null
        _state.value = CompanionPairingState.BondRequired(encryptionRequiredByOs)
    }

    /** Найден `primary`: показываем, что идёт подключение/спаривание (скан — s05/s06). */
    fun onPeerFound() {
        if (_state.value is CompanionPairingState.Idle) {
            _state.value = CompanionPairingState.Scanning
        }
    }

    /** `hello` на руль; роль, версии и `deviceId` — из реестра v1. */
    fun helloFrame(): Frame = Frame(
        seq = seq.next(),
        payload = HelloPayload(
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            role = Role.COMPANION,
            caps = CAPABILITIES,
            deviceId = localDeviceId.copyOf(),
            appVersion = APP_VERSION,
        ),
    )

    /** Кадр от `primary`; всё незнакомое — пустой список (ADR-005). */
    fun onFrame(frame: Frame, nowMillis: Long): List<Frame> = when (val payload = frame.payload) {
        is HelloPayload -> onPeerHello(payload, nowMillis)
        is PairReplyPayload -> onPairReply(payload, nowMillis)
        is AckPayload -> onAck(payload, nowMillis)

        else -> emptyList()
    }

    /**
     * Райдер ввёл PIN с экрана `primary` (E01-REQ-43, E01-REQ-45).
     *
     * Возвращает `pair_request` к отправке; пустой список — ввод не принят
     * (не шесть цифр или ещё не известен `deviceId` `primary`), счётчик отказов
     * при этом не растёт: это ошибка ввода, а не отказ пары.
     */
    fun submitPin(pin: String, nowMillis: Long): List<Frame> {
        if (_state.value is CompanionPairingState.PairNotConfirmed) return emptyList()
        if (_state.value is CompanionPairingState.WindowClosed) return emptyList()
        if (_state.value is CompanionPairingState.ForeignPeer) return emptyList()
        if (pin.length != limits.pinDigits || pin.any { !it.isDigit() }) return emptyList()
        val pinValue = pin.toInt()
        if (pinValue !in PairingLimits.PIN_MIN..PairingLimits.PIN_MAX) return emptyList()
        val peerId = peerDeviceId ?: return emptyList()
        val record = store.loadRecord()
        if (record != null && (!peerId.contentEquals(record.deviceIdPrimary) ||
                !addressMatches(record, peerAddress))
        ) {
            _state.value = CompanionPairingState.ForeignPeer
            return emptyList()
        }
        val ephemeral = ephemeralKeys.generate()
        val pinKey = PinKdf.derive(pin.toCharArray(), PairingKey.pairSalt(peerId, localDeviceId))
        pendingRequest = PendingRequest(ephemeral, pinKey, Version.V1_0, Version.V1_0)
        _state.value = CompanionPairingState.PairingInProgress(failures)
        return listOf(
            Frame(
                seq = seq.next(),
                payload = PairRequestPayload(
                    protoMin = Version.V1_0,
                    protoMax = Version.V1_0,
                    ephemeralPublicKey = ephemeral.publicKey,
                    proof = PairingTranscript.requestProof(
                        pinKey = pinKey,
                        protoMin = Version.V1_0,
                        protoMax = Version.V1_0,
                        deviceIdCompanion = localDeviceId,
                        deviceIdPrimary = peerId,
                        ephemeralPublicCompanion = ephemeral.publicKey,
                    ),
                ),
            ),
        )
    }

    /**
     * Пора отправлять `pair_proof`: вызывается по таймеру сессии.
     *
     * `null` — либо пары нет, либо доказательство уже ушло в этой сессии.
     */
    fun buildPairProof(nowMillis: Long): Frame? {
        if (proofSentForSession) return null
        store.loadRecord() ?: return null
        val pairingKey = store.loadKey() ?: return null
        val sessionId = nextSessionId()
        if (sessionId == null) {
            // u32 исчерпан: номер обязан только расти, поэтому нужна новая пара (F-17).
            _state.value = CompanionPairingState.PairAgainNeeded
            return null
        }
        val nonce = nonces.nextNonce()
        val frame = proofFrame(sessionId, nonce, pairingKey)
        pendingProof = PendingProof(sessionId, nonce, nowMillis, retried = false, seq = frame.seq)
        proofSentForSession = true
        _state.value = CompanionPairingState.PairingInProgress(failures)
        return frame
    }

    /**
     * Ожидание `ack` истекло (ADR-006): один повтор с новым `nonce`, дальше
     * отказ. Возвращает кадр к отправке или `null`, если повтор уже был.
     */
    fun onAckTimeout(nowMillis: Long): Frame? {
        val pending = pendingProof ?: return null
        if (nowMillis - pending.sentAtMillis < limits.ackTimeoutMillis) return null
        val pairingKey = store.loadKey() ?: return null
        if (pending.retried) {
            pendingProof = null
            val counted = countFailure()
            if (counted < limits.maxFailures) {
                _state.value = CompanionPairingState.PairingInProgress(counted)
            }
            return null
        }
        val nonce = nonces.nextNonce()
        val retry = proofFrame(pending.sessionId, nonce, pairingKey)
        pending.nonce = nonce
        pending.sentAtMillis = nowMillis
        pending.retried = true
        pending.seq = retry.seq
        return retry
    }

    private fun onPeerHello(payload: HelloPayload, nowMillis: Long): List<Frame> {
        if (payload.role != Role.PRIMARY) return emptyList()
        peerDeviceId = payload.deviceId.copyOf()
        val record = store.loadRecord()
        if (record != null && (!payload.deviceId.contentEquals(record.deviceIdPrimary) ||
                !addressMatches(record, peerAddress))
        ) {
            // При существующей паре чужой `deviceId` или чужой адрес — не наш
            // primary: тег не выдаём, запись цела, экран объясняет (F-4).
            _state.value = CompanionPairingState.ForeignPeer
            return emptyList()
        }
        if (store.loadKey() == null) {
            _state.value = CompanionPairingState.PinEntry
            return emptyList()
        }
        val proof = buildPairProof(nowMillis) ?: return emptyList()
        return listOf(proof)
    }

    private fun onPairReply(payload: PairReplyPayload, nowMillis: Long): List<Frame> {
        val pending = pendingRequest ?: return emptyList()
        val peerId = peerDeviceId ?: return emptyList()
        when (payload.status) {
            PairReplyStatus.OK -> {
                val confirmMatches = PairingTranscript.verifyReplyConfirm(
                    pinKey = pending.pinKey,
                    protoMin = pending.protoMin,
                    protoMax = pending.protoMax,
                    deviceIdCompanion = localDeviceId,
                    deviceIdPrimary = peerId,
                    ephemeralPublicCompanion = pending.ephemeral.publicKey,
                    ephemeralPublicPrimary = payload.ephemeralPublicKey,
                    confirm = payload.confirm,
                )
                if (!confirmMatches) {
                    // primary подтвердил не тот ключ: доверять нельзя, пары нет.
                    pendingRequest = null
                    val counted = countFailure()
                    if (counted < limits.maxFailures) {
                        _state.value = CompanionPairingState.WrongPin(limits.maxFailures - counted)
                    }
                    audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.PROOF_REJECTED, counted, ProofRejection.PROOF_MISMATCH)
                    return emptyList()
                }
                val sharedSecret = runCatching {
                    EcdhP256.sharedSecret(pending.ephemeral.privateKey, payload.ephemeralPublicKey)
                }.getOrNull()
                if (sharedSecret == null) {
                    pendingRequest = null
                    val counted = countFailure()
                    if (counted < limits.maxFailures) {
                        _state.value = CompanionPairingState.WrongPin(limits.maxFailures - counted)
                    }
                    return emptyList()
                }
                val pairingKey = PairingKey.derive(sharedSecret, pending.pinKey, peerId, localDeviceId)
                val sessionId = nextSessionId()
                pendingRequest = null
                if (sessionId == null) {
                    countFailure()
                    audit(
                        PairAuditEvent.NAME_PAIR_RESULT,
                        PairReplyStatus.PROOF_REJECTED,
                        failures,
                        ProofRejection.SESSION_EXHAUSTED,
                    )
                    _state.value = CompanionPairingState.PairAgainNeeded
                    return emptyList()
                }
                val stored = runCatching {
                    store.save(
                        PairingRecord(
                            deviceIdPrimary = peerId.copyOf(),
                            deviceIdCompanion = localDeviceId.copyOf(),
                            sessionId = sessionId,
                            pairedAtMillis = nowMillis,
                            peerAddress = peerAddress,
                        ),
                        pairingKey,
                    )
                }
                if (stored.isFailure) {
                    // Keystore не смог обернуть ключ: явный отказ вместо падения.
                    countFailure()
                    audit(
                        PairAuditEvent.NAME_PAIR_RESULT,
                        PairReplyStatus.PROOF_REJECTED,
                        failures,
                        ProofRejection.STORAGE_UNAVAILABLE,
                    )
                    _state.value = CompanionPairingState.PairAgainNeeded
                    return emptyList()
                }
                failures = 0
                audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.OK, 0, sessionId = sessionId)
                _state.value = CompanionPairingState.Paired(sessionId)
            }

            PairReplyStatus.PROOF_REJECTED -> {
                pendingRequest = null
                val counted = countFailure()
                if (counted < limits.maxFailures) {
                    _state.value = CompanionPairingState.WrongPin(limits.maxFailures - counted)
                }
                audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.PROOF_REJECTED, counted, ProofRejection.PROOF_MISMATCH)
            }

            else -> {
                pendingRequest = null
                audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.WINDOW_CLOSED, failures, ProofRejection.WINDOW_CLOSED)
                _state.value = CompanionPairingState.WindowClosed
            }
        }
        return emptyList()
    }

    private fun onAck(payload: AckPayload, nowMillis: Long): List<Frame> {
        val pending = pendingProof ?: return emptyList()
        // `ack` привязан к конкретному доказательству: чужой `ackedSeq` (hello или
        // предыдущая попытка) не подтверждает ничего (F-3).
        if (payload.ackedSeq != pending.seq) return emptyList()
        when (payload.status) {
            AckStatus.OK -> {
                val record = store.loadRecord()
                val pairingKey = store.loadKey()
                if (record == null || pairingKey == null) {
                    countFailure()
                    return emptyList()
                }
                val persisted = runCatching { store.save(record.withSessionId(pending.sessionId), pairingKey) }
                pendingProof = null
                if (persisted.isFailure) {
                    countFailure()
                    audit(
                        PairAuditEvent.NAME_PROOF_RESULT,
                        AckStatus.PROOF_REJECTED,
                        failures,
                        ProofRejection.STORAGE_UNAVAILABLE,
                        pending.sessionId,
                    )
                    _state.value = CompanionPairingState.PairAgainNeeded
                    return emptyList()
                }
                failures = 0
                audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.OK, 0, sessionId = pending.sessionId)
                _state.value = CompanionPairingState.Paired(pending.sessionId)
            }

            AckStatus.REPLAY -> {
                // Номер меньше сохранённого: первичный телефон видел другую сессию.
                pendingProof = null
                store.clear()
                audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.REPLAY, failures, ProofRejection.REPLAY, pending.sessionId)
                _state.value = CompanionPairingState.PairAgainNeeded
            }

            AckStatus.PEER_IDENTITY_MISMATCH -> {
                // Отвечает не та пара: запись цела, доказательство больше не шлём.
                pendingProof = null
                val counted = countFailure()
                audit(
                    PairAuditEvent.NAME_PROOF_RESULT,
                    AckStatus.PEER_IDENTITY_MISMATCH,
                    counted,
                    ProofRejection.PEER_MISMATCH,
                    pending.sessionId,
                )
                _state.value = CompanionPairingState.ForeignPeer
            }

            else -> {
                val counted = countFailure()
                audit(PairAuditEvent.NAME_PROOF_RESULT, payload.status, counted, ProofRejection.PROOF_MISMATCH, pending.sessionId)
                if (counted >= limits.maxFailures) {
                    pendingProof = null
                    return emptyList()
                }
                // Отказ не прекращает сессию: пробуем ещё раз с новым nonce, пока
                // счётчик не дошёл до трёх. Дальше — только состояние
                // «пара не подтверждена» и никаких ретраев (AD-6, INV-5).
                val pairingKey = store.loadKey() ?: return emptyList()
                val nonce = nonces.nextNonce()
                val retry = proofFrame(pending.sessionId, nonce, pairingKey)
                pending.nonce = nonce
                pending.sentAtMillis = nowMillis
                pending.retried = true
                pending.seq = retry.seq
                _state.value = CompanionPairingState.PairingInProgress(counted)
                return listOf(retry)
            }
        }
        return emptyList()
    }

    private fun countFailure(): Int {
        failures++
        if (failures >= limits.maxFailures) {
            _state.value = CompanionPairingState.PairNotConfirmed
        }
        return failures
    }

    /** Следующий номер сессии или `null`, если u32 исчерпан (F-17). */
    private fun nextSessionId(): Long? {
        val previous = store.loadRecord()?.sessionId ?: 0L
        if (previous >= PairingRecord.MAX_SESSION_ID) return null
        return previous + 1
    }

    private fun proofFrame(sessionId: Long, nonce: ByteArray, pairingKey: ByteArray): Frame = Frame(
        seq = seq.next(),
        payload = PairProofPayload(
            sessionId = sessionId,
            nonce = nonce,
            tag = KeyConfirmation.pairProofTag(pairingKey, sessionId, nonce),
        ),
    )

    private fun audit(
        name: String,
        status: Int,
        failures: Int,
        rejection: ProofRejection? = null,
        sessionId: Long? = null,
    ) {
        audit.record(
            PairAuditEvent(
                role = PairRole.COMPANION,
                name = name,
                sessionId = sessionId,
                status = status,
                failures = failures,
                rejection = rejection,
            ),
        )
    }

    private companion object {
        /** Возможности не объявляются: `hello`-переговоры — история s05. */
        const val CAPABILITIES: Int = 0

        /** Версия приложения для `hello`. */
        const val APP_VERSION: Int = 1
    }
}
