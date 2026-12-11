package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.TestFrames
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.crypto.EcdhP256
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PairingKey
import com.velocompanion.protocol.crypto.PairingTranscript
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.PairReplyPayload
import com.velocompanion.protocol.payload.PairReplyStatus
import com.velocompanion.protocol.payload.Role
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Машина сопряжения `primary` (E01-REQ-43..51, E01-REQ-99..101).
 *
 * Время — аргумент, поэтому окно в пять минут и граница трёх отказов
 * проверяются без `sleep`; криптография настоящая, ключи детерминированные.
 */
class PairingCoordinatorTest {

    private val pin = "042519"

    private fun fixture(
        windowMillis: Long = PairingLimits.DEFAULT_WINDOW_MILLIS,
        maxFailures: Int = PairingLimits.DEFAULT_MAX_FAILURES,
    ): PairingFixture = PairingFixture(windowMillis = windowMillis, maxFailures = maxFailures, pin = pin)

    /** Одноразовый ключ «собеседника»: детерминированный, но не совпадает с ключом primary. */
    private fun companionEphemeral(seed: Int = 0x55): EphemeralKeyPair {
        val privateKey = ByteArray(32) { seed.toByte() }
        return EphemeralKeyPair(privateKey, EcdhP256.publicKeyFromPrivateForTests(privateKey))
    }

    private fun phraseEqual(actual: ByteArray, expected: ByteArray) {
        assertContentEquals(expected, actual, "ключи должны совпасть байт в байт")
    }

    @Test
    fun `rider starts pairing with a six digit pin and a five minute window`() {
        val fixture = fixture()

        assertTrue(fixture.coordinator.startPairing(nowMillis = 1_000))

        val state = assertIs<PairingState.WindowOpen>(fixture.coordinator.state.value)
        assertEquals(pin, state.pin)
        assertEquals(6, state.pin.length)
        assertTrue(state.pin.all { it.isDigit() })
        assertEquals(1_000 + PairingLimits.DEFAULT_WINDOW_MILLIS, state.expiresAtMillis)
        assertEquals(0, state.failures)
        assertEquals(pin, fixture.coordinator.pin)
    }

    @Test
    fun `pair request with the right pin is accepted and derives the same key on both sides`() {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 1_000)
        fixture.exchangeHello()
        val ephemeral = companionEphemeral()

        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(ephemeral, pin), nowMillis = 2_000)
            .single()
        val payload = assertIs<PairReplyPayload>(reply.payload)

        assertEquals(PairReplyStatus.OK, payload.status)
        val pinKey = fixture.companion.pinKey(pin)
        val pairingKey = PairingKey.derive(
            ecdhSharedSecret = EcdhP256.sharedSecret(ephemeral.privateKey, payload.ephemeralPublicKey),
            pinKey = pinKey,
            deviceIdPrimary = fixture.primaryId,
            deviceIdCompanion = fixture.companionId,
        )
        phraseEqual(requireNotNull(fixture.store.loadKey()), pairingKey)
        assertTrue(
            PairingTranscript.verifyReplyConfirm(
                pinKey,
                Version.V1_0,
                Version.V1_0,
                fixture.companionId,
                fixture.primaryId,
                ephemeral.publicKey,
                payload.ephemeralPublicKey,
                payload.confirm,
            ),
            "confirm обязан сходиться у companion",
        )

        val record = requireNotNull(fixture.store.loadRecord())
        assertEquals(1L, record.sessionId)
        phraseEqual(fixture.companionId, record.deviceIdCompanion)
        phraseEqual(fixture.primaryId, record.deviceIdPrimary)
        assertEquals(PairingState.Paired(1L), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.sessionConfirmed)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `a pair request before hello is refused because the salt is unknown`() {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 0)

        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral(), pin), nowMillis = 1_000)
            .single()

        assertEquals(PairReplyStatus.WINDOW_CLOSED, assertIs<PairReplyPayload>(reply.payload).status)
        assertNull(fixture.store.loadKey(), "без hello пара не выводится")
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `wrong pin is answered with status one and keeps the gate closed`() {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()

        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral(), pin = "000000"), nowMillis = 100)
            .single()

        assertEquals(PairReplyStatus.PROOF_REJECTED, assertIs<PairReplyPayload>(reply.payload).status)
        assertEquals(1, assertIs<PairingState.WindowOpen>(fixture.coordinator.state.value).failures)
        assertNull(fixture.store.loadKey())
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `the third failure closes the window and later requests are refused`() {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()

        repeat(3) { attempt ->
            val reply = fixture.coordinator
                .onFrame(fixture.companion.pairRequest(companionEphemeral(), pin = "999999"), nowMillis = 100L * attempt)
                .single()
            assertEquals(PairReplyStatus.PROOF_REJECTED, assertIs<PairReplyPayload>(reply.payload).status)
        }

        assertEquals(PairingState.WindowClosed(3), fixture.coordinator.state.value)
        assertNull(fixture.coordinator.pin, "после третьего отказа PIN снимается с экрана")

        val late = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral(), pin), nowMillis = 500)
            .single()
        assertEquals(PairReplyStatus.WINDOW_CLOSED, assertIs<PairReplyPayload>(late.payload).status)
        assertFalse(fixture.coordinator.sessionConfirmed)
    }

    @Test
    fun `only the rider reopens the window after three strikes`() {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()
        repeat(3) {
            fixture.coordinator.onFrame(fixture.companion.pairRequest(companionEphemeral(), "000000"), it.toLong())
        }
        assertEquals(PairingState.WindowClosed(3), fixture.coordinator.state.value)

        assertTrue(fixture.coordinator.startPairing(nowMillis = 1_000))
        assertEquals(0, assertIs<PairingState.WindowOpen>(fixture.coordinator.state.value).failures)

        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral()), nowMillis = 2_000)
            .single()
        assertEquals(PairReplyStatus.OK, assertIs<PairReplyPayload>(reply.payload).status)
    }

    @Test
    fun `window accepts a request at 4 59 and refuses at 5 00`() {
        val inside = fixture()
        inside.coordinator.startPairing(nowMillis = 0)
        inside.exchangeHello()
        val accepted = inside.coordinator
            .onFrame(inside.companion.pairRequest(companionEphemeral()), nowMillis = 299_999)
            .single()
        assertEquals(PairReplyStatus.OK, assertIs<PairReplyPayload>(accepted.payload).status)

        val onBoundary = fixture()
        onBoundary.coordinator.startPairing(nowMillis = 0)
        onBoundary.exchangeHello()
        val refused = onBoundary.coordinator
            .onFrame(onBoundary.companion.pairRequest(companionEphemeral()), nowMillis = 300_000)
            .single()
        assertEquals(PairReplyStatus.WINDOW_CLOSED, assertIs<PairReplyPayload>(refused.payload).status)
        assertEquals(PairingState.WindowExpired(0), onBoundary.coordinator.state.value)
    }

    @Test
    fun `a later session is opened by pair_proof with no pin`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val sessionId = requireNotNull(fixture.store.loadRecord()).sessionId + 1

        val ack = fixture.coordinator
            .onFrame(fixture.companion.pairProof(sessionId, pairingKey), nowMillis = 10_000)
            .single()

        assertEquals(AckStatus.OK, assertIs<AckPayload>(ack.payload).status)
        assertEquals(sessionId, assertIs<PairingState.Paired>(fixture.coordinator.state.value).sessionId)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertEquals(sessionId, requireNotNull(fixture.store.loadRecord()).sessionId)
    }

    @Test
    fun `a corrupted proof tag is answered with status five and keeps the stream silent`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val sessionId = requireNotNull(fixture.store.loadRecord()).sessionId + 1
        val bad = fixture.companion.pairProofWithTag(
            sessionId = sessionId,
            nonce = ByteArray(8) { 0x7F },
            tag = ByteArray(16) { 0x3C },
        )

        val ack = fixture.coordinator.onFrame(bad, nowMillis = 10_000).single()

        assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.position()))
        assertFalse(fixture.coordinator.sessionConfirmed)
    }

    @Test
    fun `a proof with the stored session id is an idempotent re-ack`() {
        val fixture = pairedFixture()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val storedSession = requireNotNull(fixture.store.loadRecord()).sessionId
        fixture.newSession()

        // Тот же sessionId и новый nonce: ack потерялся, компаньон повторил
        // доказательство. Пара не стирается, ack(0) приходит снова (F-2).
        val ack = fixture.coordinator
            .onFrame(
                fixture.companion.pairProof(storedSession, pairingKey, nonce = ByteArray(8) { 0x51.toByte() }),
                nowMillis = 10_000,
            )
            .single()

        assertEquals(AckStatus.OK, assertIs<AckPayload>(ack.payload).status)
        assertEquals(PairingState.Paired(storedSession), fixture.coordinator.state.value)
        assertContentEquals(pairingKey, requireNotNull(fixture.store.loadKey()), "ключ не тронут")
        assertEquals(storedSession, requireNotNull(fixture.store.loadRecord()).sessionId)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `an older session id is a replay and invalidates the pair`() {
        val fixture = pairedFixture()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val storedSession = requireNotNull(fixture.store.loadRecord()).sessionId
        fixture.newSession()

        val ack = fixture.coordinator
            .onFrame(fixture.companion.pairProof(storedSession - 1, pairingKey), nowMillis = 10_000)
            .single()

        assertEquals(AckStatus.REPLAY, assertIs<AckPayload>(ack.payload).status)
        assertEquals(PairingState.PairAgainNeeded, fixture.coordinator.state.value)
        assertNull(fixture.store.loadKey(), "переустановка обнуляет запись пары")
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `an unauthenticated frame cannot erase the pair before the tag is checked`() {
        val fixture = pairedFixture()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        fixture.newSession()

        // Нулевой sessionId и мусорный тег: если бы replay проверялся первым,
        // это стёрло бы пару без знания ключа (F-1).
        val ack = fixture.coordinator
            .onFrame(
                fixture.companion.pairProofWithTag(
                    sessionId = 0,
                    nonce = ByteArray(8),
                    tag = ByteArray(16),
                ),
                nowMillis = 10_000,
            )
            .single()

        assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        assertContentEquals(pairingKey, requireNotNull(fixture.store.loadKey()), "пара цела")
        requireNotNull(fixture.store.loadRecord()) { "запись пары не стёрта" }
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `a hello from a foreign device id is refused and the pair is kept`() {
        val fixture = pairedFixture()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        fixture.coordinator.onLinkLost()
        val foreignId = hexToBytes("99aabbccddeeff00")

        val answers = fixture.coordinator.onFrame(fixture.peerHello(deviceId = foreignId), nowMillis = 0)

        assertTrue(answers.isEmpty(), "чужому устройству не отвечают hello")
        assertEquals(PairingState.ForeignPeer, fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))

        // Даже верный тег от чужого deviceId не открывает поток (F-4).
        val sessionId = requireNotNull(fixture.store.loadRecord()).sessionId + 1
        val ack = fixture.coordinator
            .onFrame(fixture.companion.pairProof(sessionId, pairingKey), nowMillis = 10_000)
            .single()
        assertEquals(AckStatus.PEER_IDENTITY_MISMATCH, assertIs<AckPayload>(ack.payload).status)
        assertContentEquals(pairingKey, requireNotNull(fixture.store.loadKey()), "пара цела")
        assertFalse(fixture.coordinator.sessionConfirmed)
    }

    @Test
    fun `a link from a foreign ble address is refused even with the right device id`() {
        val fixture = pairedFixture()
        // Запись пары хранит адрес, с которого сопрягались.
        val record = requireNotNull(fixture.store.loadRecord())
        fixture.store.save(
            PairingRecord(
                record.deviceIdPrimary,
                record.deviceIdCompanion,
                record.sessionId,
                record.pairedAtMillis,
                peerAddress = "AA:BB:CC:DD:EE:01",
            ),
            requireNotNull(fixture.store.loadKey()),
        )
        fixture.coordinator.onLinkLost()
        fixture.coordinator.onPeerAddress("AA:BB:CC:DD:EE:99")

        val answers = fixture.coordinator.onFrame(fixture.peerHello(), nowMillis = 0)

        assertTrue(answers.isEmpty(), "чужой адрес не получает hello")
        assertEquals(PairingState.ForeignPeer, fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `foreign peers count towards the three strikes`() {
        val fixture = pairedFixture()
        val foreignId = hexToBytes("99aabbccddeeff00")
        repeat(3) { attempt ->
            fixture.coordinator.onLinkLost()
            fixture.coordinator.onFrame(fixture.peerHello(deviceId = foreignId), nowMillis = 0)
            fixture.coordinator.onFrame(
                fixture.companion.pairRequest(companionEphemeral(), pin),
                nowMillis = 100L + attempt,
            )
        }

        assertEquals(PairingState.WindowClosed(3), fixture.coordinator.state.value)
    }

    @Test
    fun `a pair request before hello is recorded with its own reason`() {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 0)

        fixture.coordinator.onFrame(
            fixture.companion.pairRequest(companionEphemeral(), pin),
            nowMillis = 1_000,
        )

        assertTrue(
            fixture.audit.describeAll().contains("peer_unknown"),
            "причина отказа видна в аудите (F-20)",
        )
    }

    @Test
    fun `an exhausted session id asks for a new pairing instead of wrapping to zero`() {
        val fixture = fixture()
        fixture.store.preload(
            PairingRecord(
                fixture.primaryId,
                fixture.companionId,
                sessionId = PairingRecord.MAX_SESSION_ID,
                pairedAtMillis = 0,
            ),
            ByteArray(32) { 0x11 },
        )
        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()

        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral(), pin), nowMillis = 1_000)
            .single()

        assertEquals(PairReplyStatus.PROOF_REJECTED, assertIs<PairReplyPayload>(reply.payload).status)
        assertEquals(
            PairingRecord.MAX_SESSION_ID,
            requireNotNull(fixture.store.loadRecord()).sessionId,
            "номер не обнулился",
        )
        assertTrue(fixture.audit.describeAll().contains("session_exhausted"))
    }

    @Test
    fun `three failed proofs close the window until the rider acts`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val sessionId = requireNotNull(fixture.store.loadRecord()).sessionId + 1
        repeat(3) { attempt ->
            val ack = fixture.coordinator
                .onFrame(
                    fixture.companion.pairProofWithTag(sessionId, ByteArray(8) { attempt.toByte() }, ByteArray(16)),
                    nowMillis = 10_000L + attempt,
                )
                .single()
            assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        }

        assertEquals(PairingState.WindowClosed(3), fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `a proof without a stored pair is rejected`() {
        val fixture = fixture()

        val ack = fixture.coordinator
            .onFrame(fixture.companion.pairProof(1, ByteArray(32) { 0x11 }), nowMillis = 1_000)
            .single()

        assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        assertFalse(fixture.coordinator.sessionConfirmed)
    }

    @Test
    fun `a proof from a foreign pairing key is rejected`() {
        val fixture = fixture()
        fixture.store.preload(
            PairingRecord(fixture.primaryId, fixture.companionId, sessionId = 5, pairedAtMillis = 0),
            ByteArray(32) { 0x7A },
        )
        fixture.exchangeHello()

        val ack = fixture.coordinator
            .onFrame(
                fixture.companion.pairProof(6, ByteArray(32) { 0x11 }),
                nowMillis = 1_000,
            )
            .single()

        assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        assertFalse(fixture.coordinator.sessionConfirmed)
    }

    @Test
    fun `payload frames are gated and control frames are not`() {
        val fixture = fixture()
        val iconFrame = Frame(
            seq = 40,
            payload = IconPayload(
                iconId = 1,
                packageDigest = 0x1234,
                format = IconPayload.FORMAT_MONOCHROME_16X16,
                bitmap = ByteArray(IconPayload.BITMAP_BYTES),
            ),
        )
        val gated = listOf(
            TestFrames.telemetry(),
            TestFrames.position(),
            TestFrames.notification(),
            iconFrame,
            TestFrames.maximalMediaMetadata(),
        )
        val control = listOf(TestFrames.ack(), TestFrames.timeSync(), TestFrames.rideControlEnd())

        gated.forEach { assertFalse(fixture.coordinator.allowsOutbound(it), "загейчен ${it.type}") }
        control.forEach { assertTrue(fixture.coordinator.allowsOutbound(it), "пропущен ${it.type}") }
        assertTrue(fixture.coordinator.allowsOutbound(fixture.coordinator.helloFrame()))

        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()
        fixture.coordinator.onFrame(fixture.companion.pairRequest(companionEphemeral()), nowMillis = 1)
        gated.forEach { assertTrue(fixture.coordinator.allowsOutbound(it), "после пары открыт ${it.type}") }
    }

    @Test
    fun `link loss closes the gate but keeps the pair`() {
        val fixture = pairedFixture()
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))

        fixture.newSession()

        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertFalse(fixture.coordinator.sessionConfirmed)
        assertTrue(requireNotNull(fixture.store.loadRecord()).sessionId >= 1)
    }

    @Test
    fun `hello is nineteen bytes and declares the primary role`() {
        val fixture = fixture()

        val hello = fixture.coordinator.helloFrame()
        val payload = assertIs<HelloPayload>(hello.payload)

        assertEquals(19, FrameCodec.encode(hello).size)
        assertEquals(Role.PRIMARY, payload.role)
        assertEquals(Version.V1_0, payload.protoMax)
        phraseEqual(fixture.primaryId, payload.deviceId)
    }

    @Test
    fun `a hello from the companion is answered exactly once`() {
        val fixture = fixture()

        val answers = fixture.coordinator.onFrame(fixture.peerHello(), nowMillis = 0)
        val repeated = fixture.coordinator.onFrame(fixture.peerHello(), nowMillis = 10)

        assertEquals(1, answers.size)
        assertEquals(Role.PRIMARY, assertIs<HelloPayload>(answers.single().payload).role)
        assertTrue(repeated.isEmpty(), "на повторный hello ответа нет")
    }

    @Test
    fun `permission denial is an explicit state and blocks pairing`() {
        val fixture = fixture()
        fixture.coordinator.onPlatformStatus(
            permissions = PermissionState.Denied(setOf(BleAccess.ADVERTISE), "нет разрешения на объявление"),
            bluetooth = BluetoothStatus.ON,
        )

        val degradation = assertIs<PairingDegradation.PermissionDenied>(fixture.coordinator.degradation.value)
        assertEquals(setOf(BleAccess.ADVERTISE), degradation.missing)
        assertFalse(fixture.coordinator.startPairing(nowMillis = 0))
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `bluetooth off and a missing adapter are distinct degradations`() {
        val fixture = fixture()

        fixture.coordinator.onPlatformStatus(PermissionState.Granted, BluetoothStatus.OFF)
        assertEquals(PairingDegradation.BluetoothOff, fixture.coordinator.degradation.value)
        assertFalse(fixture.coordinator.startPairing(nowMillis = 0))

        fixture.coordinator.onPlatformStatus(PermissionState.Granted, BluetoothStatus.NO_ADAPTER)
        assertEquals(PairingDegradation.BluetoothUnavailable, fixture.coordinator.degradation.value)

        fixture.coordinator.onPlatformStatus(PermissionState.Granted, BluetoothStatus.ON)
        assertNull(fixture.coordinator.degradation.value)
        assertTrue(fixture.coordinator.startPairing(nowMillis = 0))
    }

    @Test
    fun `a second pairing advances the session id`() {
        val fixture = pairedFixture()
        assertEquals(1L, requireNotNull(fixture.store.loadRecord()).sessionId)

        fixture.coordinator.stopPairing()
        assertTrue(fixture.coordinator.startPairing(nowMillis = 5_000))
        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral(seed = 0x66)), nowMillis = 5_100)
            .single()

        assertEquals(PairReplyStatus.OK, assertIs<PairReplyPayload>(reply.payload).status)
        assertEquals(2L, requireNotNull(fixture.store.loadRecord()).sessionId)
    }

    @Test
    fun `audit events carry no pin key proof or tag`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val sessionId = requireNotNull(fixture.store.loadRecord()).sessionId + 1
        fixture.coordinator.onFrame(
            fixture.companion.pairProofWithTag(sessionId, ByteArray(8), ByteArray(16)),
            nowMillis = 10_000,
        )

        val text = fixture.audit.describeAll()
        val pinKey = fixture.companion.pinKey(pin)
        val requestProof = PairingTranscript.requestProof(
            pinKey,
            Version.V1_0,
            Version.V1_0,
            fixture.companionId,
            fixture.primaryId,
            companionEphemeral().publicKey,
        )

        assertTrue(text.contains(PairAuditEvent.NAME_PAIR_RESULT), "событие сопряжения записано")
        assertTrue(text.contains(PairAuditEvent.NAME_PROOF_RESULT), "событие доказательства записано")
        assertFalse(text.contains(pin), "PIN в аудит не попадает")
        assertFalse(text.contains(bytesToHex(pairingKey)), "pairingKey в аудит не попадает")
        assertFalse(text.contains(bytesToHex(pinKey)), "ключ PIN в аудит не попадает")
        assertFalse(text.contains(bytesToHex(requestProof)), "proof в аудит не попадает")
        assertFalse(text.contains(bytesToHex(ByteArray(16))), "tag в аудит не попадает")
        assertFalse(fixture.audit.events.any { it.toString().contains(pin) })
    }

    @Test
    fun `pair_proof is not accepted for a session at or below the stored id`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val stored = requireNotNull(fixture.store.loadRecord()).sessionId

        val lower = fixture.coordinator
            .onFrame(fixture.companion.pairProof(stored - 1, pairingKey), nowMillis = 1_000)
            .single()

        assertEquals(AckStatus.REPLAY, assertIs<AckPayload>(lower.payload).status)
        assertEquals(PairingState.PairAgainNeeded, fixture.coordinator.state.value)
    }

    @Test
    fun `tag verification is bound to the session nonce`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val nextSession = requireNotNull(fixture.store.loadRecord()).sessionId + 1
        val good = KeyConfirmation.pairProofTag(pairingKey, nextSession, ByteArray(8) { 1 })

        assertTrue(KeyConfirmation.verifyPairProofTag(pairingKey, nextSession, ByteArray(8) { 1 }, good))
        val tampered = good.copyOf().also { it[0] = (it[0] + 1).toByte() }
        val ack = fixture.coordinator
            .onFrame(
                fixture.companion.pairProofWithTag(nextSession, ByteArray(8) { 1 }, tampered),
                nowMillis = 1_000,
            )
            .single()
        assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        assertNotEquals(FrameType.PAIR_PROOF, ack.type)
    }

    @Test
    fun `a keystore failure is a value and not a crash`() {
        val fixture = fixture()
        fixture.store.failOnSave = true
        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()

        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral()), nowMillis = 1_000)
            .single()

        assertEquals(PairReplyStatus.PROOF_REJECTED, assertIs<PairReplyPayload>(reply.payload).status)
        assertNull(fixture.store.loadKey(), "несохранённой пары не существует")
        assertFalse(fixture.coordinator.sessionConfirmed)
        assertTrue(
            fixture.audit.describeAll().contains("storage_unavailable"),
            "причина отказа видна в аудите",
        )
    }

    @Test
    fun `a keystore failure on a later session keeps the stream closed`() {
        val fixture = pairedFixture()
        fixture.newSession()
        val pairingKey = requireNotNull(fixture.store.loadKey())
        val sessionId = requireNotNull(fixture.store.loadRecord()).sessionId + 1
        fixture.store.failOnSave = true

        val ack = fixture.coordinator
            .onFrame(fixture.companion.pairProof(sessionId, pairingKey), nowMillis = 10_000)
            .single()

        assertEquals(AckStatus.PROOF_REJECTED, assertIs<AckPayload>(ack.payload).status)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    /** Пара, собранная честным рукопожатием: нужна половине тестов. */
    private fun pairedFixture(): PairingFixture {
        val fixture = fixture()
        fixture.coordinator.startPairing(nowMillis = 0)
        fixture.exchangeHello()
        val reply = fixture.coordinator
            .onFrame(fixture.companion.pairRequest(companionEphemeral()), nowMillis = 1_000)
            .single()
        assertEquals(PairReplyStatus.OK, assertIs<PairReplyPayload>(reply.payload).status)
        return fixture
    }
}
