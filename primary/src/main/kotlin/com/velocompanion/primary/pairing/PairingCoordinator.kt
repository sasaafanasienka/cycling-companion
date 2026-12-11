package com.velocompanion.primary.pairing

import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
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
 * Машина сопряжения на `primary` (AD-6, E01-REQ-43..51, E01-REQ-98..101).
 *
 * Один детерминированный класс без Android и без часов: время приходит
 * аргументом, поэтому окно в 5 минут и граница трёх отказов проверяются на JVM
 * без `sleep` и без устройств. Всё, что класс делает наружу, — возвращает
 * кадры-ответы и меняет [state]: ни GATT, ни Keystore он не трогает, они
 * приходят интерфейсами ([PairingStore], [PinSource], [EphemeralKeySource]).
 *
 * Порядок рукопожатия (ADR-006, «Порядок сессии и гейт данных»):
 *
 * 1. Ссылка поднялась — `primary` отвечает `hello` ([onLinkLive]).
 * 2. Райдер открывает окно — [startPairing] даёт шестизначный PIN на 5 минут.
 * 3. `companion` присылает `pair_request`; неверное доказательство —
 *    `pair_reply(status=1)` и рост счётчика, третий отказ закрывает окно.
 * 4. Верное доказательство — `pairingKey` выводится и уходит в [PairingStore]
 *    обёрнутым, окно закрывается, сессия считается подтверждённой.
 * 5. Каждая следующая сессия — один `pair_proof` сразу после `hello`; тег
 *    проверяется за постоянное время, `sessionId` обязан быть больше
 *    сохранённого, иначе это replay и пара недействительна.
 * 6. До подтверждения ни `telemetry`, ни `position`, ни `notification`, ни
 *    `media_metadata` не проходят [allowsOutbound] — гейт E01-REQ-100.
 *
 * Класс не потокобезопасен намеренно: на устройстве им владеет один
 * `LinkSupervisor`-поток, а тесту нужна воспроизводимость, а не мьютекс.
 */
class PairingCoordinator(
    private val localDeviceId: ByteArray,
    private val pinSource: PinSource,
    private val ephemeralKeys: EphemeralKeySource,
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

    private class Window(
        val pin: String,
        val expiresAtMillis: Long,
        var failures: Int,
    )

    private val _state = MutableStateFlow<PairingState>(PairingState.Idle)
    private val _degradation = MutableStateFlow<PairingDegradation?>(null)

    /** Что показать на экране `primary`: PIN, окно, пара или отказ. */
    val state: StateFlow<PairingState> = _state.asStateFlow()

    /** Почему сопряжение сейчас невозможно (INV-5); `null` — всё в порядке. */
    val degradation: StateFlow<PairingDegradation?> = _degradation.asStateFlow()

    private var window: Window? = null
    private var peerDeviceId: ByteArray? = null
    private var peerAddress: String? = null
    private var peerTrusted: Boolean = false
    private var failures: Int = 0
    private var helloAnswered: Boolean = false
    private var confirmedSessionId: Long? = null

    /** Подтверждена ли текущая сессия; именно это открывает поток. */
    val sessionConfirmed: Boolean get() = confirmedSessionId != null

    /** Текущий PIN, пока окно открыто; `null` после закрытия. */
    val pin: String? get() = window?.pin

    /**
     * Платформенные ограничения: разрешения и адаптер (INV-5).
     *
     * Состояние окна не сбрасывается: райдер включит Bluetooth и продолжит с тем
     * же PIN, а не будет искать его заново.
     */
    fun onPlatformStatus(permissions: PermissionState, bluetooth: BluetoothStatus) {
        _degradation.value = when {
            bluetooth == BluetoothStatus.NO_ADAPTER -> PairingDegradation.BluetoothUnavailable
            bluetooth == BluetoothStatus.OFF -> PairingDegradation.BluetoothOff
            permissions is PermissionState.Denied ->
                PairingDegradation.PermissionDenied(permissions.missing, permissions.reason)

            permissions is PermissionState.Unavailable ->
                PairingDegradation.BluetoothUnavailable

            else -> null
        }
    }

    /**
     * Райдер открыл окно сопряжения (E01-REQ-43, E01-REQ-44).
     *
     * Возвращает `false`, если платформа не даёт: окно не открывается молча, а
     * экран показывает [degradation].
     */
    fun startPairing(nowMillis: Long): Boolean {
        if (_degradation.value != null) return false
        val pin = pinSource.nextPin()
        require(pin.length == limits.pinDigits && pin.all { it.isDigit() }) {
            "PIN обязан быть шестизначным: '$pin'"
        }
        val pinValue = pin.toInt()
        require(pinValue in PairingLimits.PIN_MIN..PairingLimits.PIN_MAX) {
            "PIN вне диапазона ${PairingLimits.PIN_MIN}..${PairingLimits.PIN_MAX}: $pinValue"
        }
        window = Window(pin = pin, expiresAtMillis = nowMillis + limits.windowMillis, failures = 0)
        failures = 0
        _state.value = PairingState.WindowOpen(pin, window!!.expiresAtMillis, 0)
        return true
    }

    /** Райдер закрыл окно сам: окно снимается, пара остаётся. */
    fun stopPairing() {
        window = null
        refreshState()
    }

    /** Ссылка поднялась: `primary` объявляет себя первым кадром сессии. */
    fun onLinkLive(): List<Frame> {
        helloAnswered = true
        return listOf(helloFrame())
    }

    /**
     * Ссылка пропала: гейт закрывается до нового доказательства, а `deviceId`
     * пира забывается — новый линк обязан представиться заново (F-7).
     */
    fun onLinkLost() {
        confirmedSessionId = null
        helloAnswered = false
        peerDeviceId = null
        peerAddress = null
        peerTrusted = false
    }

    /**
     * Адрес подключившегося пира из линка (ADR-006, правило идентичности).
     *
     * `deviceId` в `hello` — заявка и подделывается; адрес приходит из соединения,
     * поэтому при существующей записи пара сверяется и по нему. `null` — линк
     * закрылся или адрес недоступен, тогда решает `deviceId`.
     */
    fun onPeerAddress(address: String?) {
        peerAddress = address
        val record = store.loadRecord() ?: return
        if (!addressMatches(record, address)) {
            peerTrusted = false
            _state.value = PairingState.ForeignPeer
        }
    }

    private fun addressMatches(record: PairingRecord, address: String?): Boolean =
        record.peerAddress == null || address == record.peerAddress

    /** `hello` основного телефона; роль, версии и `deviceId` — из реестра v1. */
    fun helloFrame(): Frame = Frame(
        seq = seq.next(),
        payload = HelloPayload(
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            role = Role.PRIMARY,
            caps = CAPABILITIES,
            deviceId = localDeviceId.copyOf(),
            appVersion = APP_VERSION,
        ),
    )

    /**
     * Кадр от пира. Возвращает ответы к отправке; всё незнакомое — пустой список,
     * потому что неизвестные кадры отбрасываются до бизнес-логики (ADR-005).
     */
    fun onFrame(frame: Frame, nowMillis: Long): List<Frame> = when (val payload = frame.payload) {
        is HelloPayload -> onPeerHello(payload)
        is PairRequestPayload -> onPairRequest(frame, payload, nowMillis)
        is PairProofPayload -> onPairProof(frame, payload)
        else -> emptyList()
    }

    /**
     * Пропускать ли кадр в линк (E01-REQ-100).
     *
     * До подтверждения пары не уходит ничего, что несёт данные: `telemetry`,
     * `position`, `notification`, `icon`, `media_metadata`. Управляющие кадры —
     * `hello`, `ack`, `pair_*`, `time_sync`, `ride_control`, `media_command` —
     * проходят всегда, иначе гейт нечем было бы открыть.
     *
     * Гейт открыт только когда подтверждена текущая сессия **и** `hello` этой
     * сессии пришёл от того `deviceId`, что записан в паре (F-4, F-7): иначе
     * второй подключившийся централ наследовал бы поток без доказательства.
     */
    fun allowsOutbound(frame: Frame): Boolean =
        !frame.type.isPayloadGated() || (sessionConfirmed && peerTrusted)

    private fun onPeerHello(payload: HelloPayload): List<Frame> {
        if (payload.role != Role.COMPANION) return emptyList()
        val incoming = payload.deviceId
        peerDeviceId = incoming.copyOf()
        val record = store.loadRecord()
        // Запись пары — это одна конкретная пара (A-2). Чужой deviceId или чужой
        // адрес при существующей записи не получает ни тега, ни потока: гейт
        // остаётся закрытым, а экран показывает явное состояние (F-4, INV-5).
        peerTrusted = record == null ||
            (incoming.contentEquals(record.deviceIdCompanion) && addressMatches(record, peerAddress))
        if (!peerTrusted) {
            _state.value = PairingState.ForeignPeer
            return emptyList()
        }
        if (helloAnswered) return emptyList()
        helloAnswered = true
        return listOf(helloFrame())
    }

    private fun onPairRequest(
        frame: Frame,
        payload: PairRequestPayload,
        nowMillis: Long,
    ): List<Frame> {
        val peerId = peerDeviceId
        val current = window
        if (peerId == null || !peerTrusted) {
            // Без `hello` не из чего собрать соль пары, а чужой `deviceId`/адрес
            // при существующей записи — не та пара (A-2). Чужой пир двигает
            // счётчик отказов, как требует ADR-006.
            val reason = if (peerId == null) ProofRejection.PEER_UNKNOWN else ProofRejection.PEER_MISMATCH
            val counted = if (reason == ProofRejection.PEER_MISMATCH) countFailure() else failures
            audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.WINDOW_CLOSED, counted, reason)
            return listOf(pairReply(frame, PairReplyStatus.WINDOW_CLOSED, newEphemeral(), ByteArray(CONFIRM_BYTES)))
        }
        if (current == null) {
            audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.WINDOW_CLOSED, failures, ProofRejection.WINDOW_CLOSED)
            return listOf(pairReply(frame, PairReplyStatus.WINDOW_CLOSED, newEphemeral(), ByteArray(CONFIRM_BYTES)))
        }
        if (nowMillis >= current.expiresAtMillis) {
            window = null
            _state.value = PairingState.WindowExpired(current.failures)
            audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.WINDOW_CLOSED, current.failures, ProofRejection.WINDOW_CLOSED)
            return listOf(pairReply(frame, PairReplyStatus.WINDOW_CLOSED, newEphemeral(), ByteArray(CONFIRM_BYTES)))
        }

        val ephemeral = newEphemeral()
        val pinKey = PinKdf.derive(current.pin.toCharArray(), PairingKey.pairSalt(localDeviceId, peerId))
        val proofMatches = PairingTranscript.verifyRequestProof(
            pinKey = pinKey,
            protoMin = payload.protoMin,
            protoMax = payload.protoMax,
            deviceIdCompanion = peerId,
            deviceIdPrimary = localDeviceId,
            ephemeralPublicCompanion = payload.ephemeralPublicKey,
            proof = payload.proof,
        )
        val sharedSecret = if (proofMatches) {
            runCatching { EcdhP256.sharedSecret(ephemeral.privateKey, payload.ephemeralPublicKey) }.getOrNull()
        } else {
            null
        }

        if (!proofMatches || sharedSecret == null) {
            val counted = countFailure()
            audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.PROOF_REJECTED, counted, ProofRejection.PROOF_MISMATCH)
            return listOf(pairReply(frame, PairReplyStatus.PROOF_REJECTED, ephemeral, ByteArray(CONFIRM_BYTES)))
        }

        val pairingKey = PairingKey.derive(sharedSecret, pinKey, localDeviceId, peerId)
        val confirm = PairingTranscript.replyConfirm(
            pinKey = pinKey,
            protoMin = payload.protoMin,
            protoMax = payload.protoMax,
            deviceIdCompanion = peerId,
            deviceIdPrimary = localDeviceId,
            ephemeralPublicCompanion = payload.ephemeralPublicKey,
            ephemeralPublicPrimary = ephemeral.publicKey,
        )
        val sessionId = nextSessionId()
        if (sessionId == null) {
            // u32 кончился: номер обязан только расти, поэтому дальше — новое
            // сопряжение, а не молчаливое обнуление (F-17).
            val counted = countFailure()
            audit(
                PairAuditEvent.NAME_PAIR_RESULT,
                PairReplyStatus.PROOF_REJECTED,
                counted,
                ProofRejection.SESSION_EXHAUSTED,
            )
            return listOf(pairReply(frame, PairReplyStatus.PROOF_REJECTED, ephemeral, ByteArray(CONFIRM_BYTES)))
        }
        val stored = runCatching {
            store.save(
                PairingRecord(
                    deviceIdPrimary = localDeviceId.copyOf(),
                    deviceIdCompanion = peerId.copyOf(),
                    sessionId = sessionId,
                    pairedAtMillis = nowMillis,
                    peerAddress = peerAddress,
                ),
                pairingKey,
            )
        }
        if (stored.isFailure) {
            // Keystore не смог обернуть ключ: пары нет, но и падения в GATT-callback
            // тоже нет — отказ виден значением и в аудите (E01-REQ-31, INV-5).
            val counted = countFailure()
            audit(
                PairAuditEvent.NAME_PAIR_RESULT,
                PairReplyStatus.PROOF_REJECTED,
                counted,
                ProofRejection.STORAGE_UNAVAILABLE,
            )
            return listOf(pairReply(frame, PairReplyStatus.PROOF_REJECTED, ephemeral, ByteArray(CONFIRM_BYTES)))
        }
        window = null
        failures = 0
        confirmedSessionId = sessionId
        audit(PairAuditEvent.NAME_PAIR_RESULT, PairReplyStatus.OK, 0, sessionId = sessionId)
        _state.value = PairingState.Paired(sessionId)
        return listOf(pairReply(frame, PairReplyStatus.OK, ephemeral, confirm))
    }

    private fun onPairProof(frame: Frame, payload: PairProofPayload): List<Frame> {
        val record = store.loadRecord()
        val pairingKey = store.loadKey()
        if (record == null || pairingKey == null) {
            val counted = countFailure()
            audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.PROOF_REJECTED, counted, ProofRejection.NOT_PAIRED, payload.sessionId)
            return listOf(ack(frame, AckStatus.PROOF_REJECTED))
        }
        val peerId = peerDeviceId
        if (peerId == null || !peerId.contentEquals(record.deviceIdCompanion) ||
            !addressMatches(record, peerAddress)
        ) {
            // Чужой `deviceId` или чужой адрес при существующей записи — не та
            // пара: `ack(7)`, запись не трогается, счётчик отказов растёт (F-4).
            val reason = if (peerId == null) ProofRejection.PEER_UNKNOWN else ProofRejection.PEER_MISMATCH
            val counted = countFailure()
            audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.PEER_IDENTITY_MISMATCH, counted, reason, payload.sessionId)
            return listOf(ack(frame, AckStatus.PEER_IDENTITY_MISMATCH))
        }

        // Порядок обязателен: сначала тег за постоянное время, потом `sessionId`.
        // Неаутентифицированный кадр не должен ни стирать пару, ни двигать номер
        // сессии — иначе любой, у кого есть bond, сбросил бы пару нулями (F-1).
        val tagMatches = KeyConfirmation.verifyPairProofTag(
            pairingKey = pairingKey,
            sessionId = payload.sessionId,
            nonce = payload.nonce,
            tag = payload.tag,
        )
        if (!tagMatches) {
            val counted = countFailure()
            audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.PROOF_REJECTED, counted, ProofRejection.PROOF_MISMATCH, payload.sessionId)
            return listOf(ack(frame, AckStatus.PROOF_REJECTED))
        }

        if (payload.sessionId < record.sessionId) {
            // Тег верный, но номер меньше сохранённого — переустановка или сброс
            // данных: пара недействительна, нужно новое сопряжение (ADR-006).
            store.clear()
            confirmedSessionId = null
            val counted = countFailure()
            audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.REPLAY, counted, ProofRejection.REPLAY, payload.sessionId)
            _state.value = PairingState.PairAgainNeeded
            return listOf(ack(frame, AckStatus.REPLAY))
        }
        if (payload.sessionId == record.sessionId) {
            // Идемпотентный повтор той же сессии: `ack` потерялся, компаньон
            // повторил доказательство с новым nonce. Пара цела, `ack(0)` снова (F-2).
            confirmedSessionId = payload.sessionId
            failures = 0
            audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.OK, 0, sessionId = payload.sessionId)
            _state.value = PairingState.Paired(payload.sessionId)
            return listOf(ack(frame, AckStatus.OK))
        }

        val persisted = runCatching { store.save(record.withSessionId(payload.sessionId), pairingKey) }
        if (persisted.isFailure) {
            val counted = countFailure()
            audit(
                PairAuditEvent.NAME_PROOF_RESULT,
                AckStatus.PROOF_REJECTED,
                counted,
                ProofRejection.STORAGE_UNAVAILABLE,
                payload.sessionId,
            )
            return listOf(ack(frame, AckStatus.PROOF_REJECTED))
        }
        confirmedSessionId = payload.sessionId
        failures = 0
        audit(PairAuditEvent.NAME_PROOF_RESULT, AckStatus.OK, 0, sessionId = payload.sessionId)
        _state.value = PairingState.Paired(payload.sessionId)
        return listOf(ack(frame, AckStatus.OK))
    }

    /** Счётчик отказов: третий закрывает окно, открыть его может только райдер. */
    private fun countFailure(): Int {
        failures++
        window?.failures = failures
        if (failures >= limits.maxFailures) {
            window = null
            _state.value = PairingState.WindowClosed(failures)
        } else {
            refreshState()
        }
        return failures
    }

    private fun refreshState() {
        val current = window
        _state.value = when {
            current != null -> PairingState.WindowOpen(current.pin, current.expiresAtMillis, current.failures)
            confirmedSessionId != null -> PairingState.Paired(confirmedSessionId!!)
            else -> PairingState.Idle
        }
    }

    /** Следующий номер сессии или `null`, если u32 исчерпан (F-17). */
    private fun nextSessionId(): Long? {
        val previous = store.loadRecord()?.sessionId ?: 0L
        if (previous >= PairingRecord.MAX_SESSION_ID) return null
        return previous + 1
    }

    private fun newEphemeral(): EphemeralKeyPair = ephemeralKeys.generate()

    private fun pairReply(
        request: Frame,
        status: Int,
        ephemeral: EphemeralKeyPair,
        confirm: ByteArray,
    ): Frame = Frame(
        seq = seq.next(),
        payload = PairReplyPayload(
            status = status,
            ephemeralPublicKey = ephemeral.publicKey,
            confirm = confirm,
        ),
    )

    private fun ack(proof: Frame, status: Int): Frame = Frame(
        seq = seq.next(),
        payload = AckPayload(ackedSeq = proof.seq, status = status),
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
                role = PairRole.PRIMARY,
                name = name,
                sessionId = sessionId,
                status = status,
                failures = failures,
                rejection = rejection,
            ),
        )
    }

    private companion object {
        /** Подтверждение в `pair_reply` — 8 байт (реестр v1). */
        const val CONFIRM_BYTES: Int = 8

        /** Возможности не объявляются: `hello`-переговоры — история s05. */
        const val CAPABILITIES: Int = 0

        /** Версия приложения для `hello`; версии каталога не участвуют. */
        const val APP_VERSION: Int = 1
    }
}

/**
 * Какие кадры гейтит подтверждение пары. Список — из ADR-006: до подтверждения
 * не уходят `telemetry`, `position`, `notification`, `icon` и `media_metadata`
 * (артворк — те же данные, что метаданные трека, и до пары ему там не место);
 * всё остальное несёт управление, и без него рукопожатие невозможно.
 */
private fun FrameType.isPayloadGated(): Boolean = when (this) {
    FrameType.TELEMETRY,
    FrameType.POSITION,
    FrameType.NOTIFICATION,
    FrameType.ICON,
    FrameType.MEDIA_METADATA,
    -> true

    else -> false
}
