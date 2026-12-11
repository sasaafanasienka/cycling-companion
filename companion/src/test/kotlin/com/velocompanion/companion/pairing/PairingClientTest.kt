package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PairingKey
import com.velocompanion.protocol.crypto.PairingTranscript
import com.velocompanion.protocol.crypto.PinKdf
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.PairProofPayload
import com.velocompanion.protocol.payload.PairReplyPayload
import com.velocompanion.protocol.payload.PairReplyStatus
import com.velocompanion.protocol.payload.PairRequestPayload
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
 * Машина сопряжения `companion` (E01-REQ-43..50, E01-REQ-99..101).
 *
 * `primary` здесь честный: он считает доказательство и подтверждение теми же
 * формулами контракта, поэтому «клиент отправил правильный `pair_request`» и
 * «клиент проверил `confirm`» доказываются на настоящей криптографии.
 */
class PairingClientTest {

    private val pin = "042519"

    /** Стенд одной стороны: клиент, честный primary, хранилище, аудит, nonce. */
    private class Fixture(
        val store: FakePairingStore = FakePairingStore(),
        val audit: RecordingAudit = RecordingAudit(),
        val nonces: SequentialNonceSource = SequentialNonceSource(),
    ) {
        val primary = PrimarySide()
        val client = PairingClient(
            localDeviceId = primary.companionId,
            ephemeralKeys = SeededEphemeralKeys(),
            nonces = nonces,
            store = store,
            audit = audit,
        )

        fun linked(): Fixture {
            client.onLinkLive()
            client.onFrame(primary.hello(), nowMillis = 0)
            return this
        }

        fun request(): PairRequestPayload = assertIs(client.submitPin("042519", nowMillis = 1).single().payload)
    }

    @Test
    fun `link live sends a nineteen byte hello with the companion role`() {
        val fixture = Fixture()

        val frames = fixture.client.onLinkLive()
        val hello = assertIs<HelloPayload>(frames.single().payload)

        assertEquals(19, FrameCodec.encode(frames.single()).size)
        assertEquals(Role.COMPANION, hello.role)
        assertContentEquals(fixture.primary.companionId, hello.deviceId)
    }

    @Test
    fun `pin must be six digits and nothing is sent otherwise`() {
        val fixture = Fixture().linked()

        assertTrue(fixture.client.submitPin("12345", nowMillis = 1).isEmpty())
        assertTrue(fixture.client.submitPin("12345a", nowMillis = 1).isEmpty())
        assertTrue(fixture.client.submitPin("", nowMillis = 1).isEmpty())
        assertEquals(CompanionPairingState.PinEntry, fixture.client.state.value)
    }

    @Test
    fun `pin request carries a 65 byte key and an 8 byte proof the primary accepts`() {
        val fixture = Fixture().linked()

        val frame = fixture.client.submitPin(pin, nowMillis = 1).single()
        val payload = assertIs<PairRequestPayload>(frame.payload)

        assertEquals(65, payload.ephemeralPublicKey.size)
        assertEquals(8, payload.proof.size)
        assertTrue(fixture.primary.accepts(payload, pin), "честный primary принимает доказательство")
        assertFalse(fixture.primary.accepts(payload, "000000"), "с другим PIN доказательство не сходится")
    }

    @Test
    fun `a verified reply stores the key and opens the session`() {
        val fixture = Fixture().linked()
        val request = fixture.request()

        fixture.client.onFrame(fixture.primary.reply(request, pin), nowMillis = 2)

        val storedKey = requireNotNull(fixture.store.loadKey())
        assertContentEquals(fixture.primary.pairingKey(request, pin), storedKey, "ключ совпал с primary")
        assertNotEquals(
            bytesToHex(fixture.primary.pairingKey(request, "000000")),
            bytesToHex(storedKey),
            "с другим PIN выводится другой ключ",
        )
        val record = requireNotNull(fixture.store.loadRecord())
        assertEquals(1L, record.sessionId)
        assertContentEquals(fixture.primary.primaryId, record.deviceIdPrimary)
        assertContentEquals(fixture.primary.companionId, record.deviceIdCompanion)
        assertEquals(CompanionPairingState.Paired(1L), fixture.client.state.value)
        assertTrue(fixture.client.sessionConfirmed)
        assertTrue(fixture.audit.describeAll().contains(PairAuditEvent.NAME_PAIR_RESULT))
    }

    @Test
    fun `a reply with a foreign confirm is not trusted`() {
        val fixture = Fixture().linked()
        val request = fixture.request()
        val forged = fixture.primary.reply(request, pin).let { frame ->
            val payload = assertIs<PairReplyPayload>(frame.payload)
            Frame(
                seq = frame.seq,
                payload = PairReplyPayload(payload.status, payload.ephemeralPublicKey, ByteArray(8)),
            )
        }

        fixture.client.onFrame(forged, nowMillis = 2)

        assertNull(fixture.store.loadKey(), "неверный confirm не сохраняет ключ")
        assertEquals(CompanionPairingState.WrongPin(2), fixture.client.state.value)
    }

    @Test
    fun `wrong pin replies count down and the third stops the attempts`() {
        val fixture = Fixture().linked()
        repeat(3) { attempt ->
            val request = fixture.request()
            fixture.client.onFrame(
                fixture.primary.reply(request, pin, status = PairReplyStatus.PROOF_REJECTED),
                nowMillis = 2L + attempt,
            )
        }

        assertEquals(CompanionPairingState.PairNotConfirmed, fixture.client.state.value)
        assertTrue(
            fixture.client.submitPin(pin, nowMillis = 10).isEmpty(),
            "после трёх отказов попытки прекращены",
        )
    }

    @Test
    fun `a closed window is a state that refuses further pins`() {
        val fixture = Fixture().linked()
        val request = fixture.request()

        fixture.client.onFrame(
            fixture.primary.reply(request, pin, status = PairReplyStatus.WINDOW_CLOSED),
            nowMillis = 2,
        )

        assertEquals(CompanionPairingState.WindowClosed, fixture.client.state.value)
        assertTrue(fixture.client.submitPin(pin, nowMillis = 3).isEmpty())
    }

    @Test
    fun `pair proof is sent once with the next session id`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)

        fixture.client.onLinkLive()
        val proofs = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100)
        val first = assertIs<PairProofPayload>(proofs.single().payload)

        assertEquals(6L, first.sessionId)
        assertEquals(KeyConfirmation.NONCE_BYTES, first.nonce.size)
        assertTrue(KeyConfirmation.verifyPairProofTag(pairingKey, first.sessionId, first.nonce, first.tag))
        assertTrue(
            fixture.client.onFrame(fixture.primary.hello(), nowMillis = 200).isEmpty(),
            "второго доказательства в сессии нет",
        )
    }

    @Test
    fun `ack ok advances the stored session id`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        val proof = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100).single()

        fixture.client.onFrame(fixture.primary.ack(proof.seq, AckStatus.OK), nowMillis = 200)

        assertEquals(6L, requireNotNull(store.loadRecord()).sessionId)
        assertEquals(CompanionPairingState.Paired(6L), fixture.client.state.value)
    }

    @Test
    fun `ack replay drops the pair and asks to pair again`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        val proof = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100).single()

        fixture.client.onFrame(fixture.primary.ack(proof.seq, AckStatus.REPLAY), nowMillis = 200)

        assertEquals(CompanionPairingState.PairAgainNeeded, fixture.client.state.value)
        assertNull(store.loadKey())
        assertNull(store.loadRecord())
    }

    @Test
    fun `three negative acks stop the attempts`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        var proof = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 0).single()

        repeat(3) { attempt ->
            val next = fixture.client.onFrame(
                fixture.primary.ack(proof.seq, AckStatus.PROOF_REJECTED),
                nowMillis = 10L + attempt,
            )
            if (attempt < 2) {
                // Отказ не обрывает сессию: следующая попытка идёт с новым nonce.
                proof = next.single()
                assertIs<PairProofPayload>(proof.payload)
            } else {
                assertTrue(next.isEmpty(), "после третьего отказа повторов нет")
            }
        }

        assertEquals(CompanionPairingState.PairNotConfirmed, fixture.client.state.value)
    }

    @Test
    fun `ack timeout retries once with a new nonce and then gives up`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        val first = assertIs<PairProofPayload>(
            fixture.client.onFrame(fixture.primary.hello(), nowMillis = 0).single().payload,
        )

        assertNull(fixture.client.onAckTimeout(nowMillis = 100), "до 500 мс повтора нет")

        val retry = assertIs<PairProofPayload>(
            requireNotNull(fixture.client.onAckTimeout(nowMillis = 500)).payload,
        )
        assertEquals(first.sessionId, retry.sessionId)
        assertFalse(first.nonce.contentEquals(retry.nonce), "повтор несёт новый nonce")
        assertTrue(KeyConfirmation.verifyPairProofTag(pairingKey, retry.sessionId, retry.nonce, retry.tag))

        assertNull(fixture.client.onAckTimeout(nowMillis = 2_000), "второго повтора нет")
        assertEquals(CompanionPairingState.PairingInProgress(1), fixture.client.state.value)
    }

    @Test
    fun `an ack for another frame does not confirm the proof`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        val proof = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100).single()

        fixture.client.onFrame(
            fixture.primary.ack(proof.seq + 1, AckStatus.OK),
            nowMillis = 200,
        )

        assertEquals(CompanionPairingState.PairingInProgress(0), fixture.client.state.value)
        assertEquals(5L, requireNotNull(store.loadRecord()).sessionId, "сессия не сдвинулась")

        fixture.client.onFrame(fixture.primary.ack(proof.seq, AckStatus.OK), nowMillis = 300)
        assertEquals(CompanionPairingState.Paired(6L), fixture.client.state.value)
    }

    @Test
    fun `an ack for the previous attempt does not confirm the retry`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        val first = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 0).single()
        val retry = requireNotNull(fixture.client.onAckTimeout(nowMillis = 500))

        fixture.client.onFrame(fixture.primary.ack(first.seq, AckStatus.OK), nowMillis = 600)
        assertNotEquals(CompanionPairingState.Paired(6L), fixture.client.state.value)

        fixture.client.onFrame(fixture.primary.ack(retry.seq, AckStatus.OK), nowMillis = 700)
        assertEquals(CompanionPairingState.Paired(6L), fixture.client.state.value)
    }

    @Test
    fun `a hello from a foreign device id is refused and no proof is issued`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()

        val frames = fixture.client.onFrame(
            fixture.primary.hello(deviceId = hexToBytes("99aabbccddeeff00")),
            nowMillis = 100,
        )

        assertTrue(frames.isEmpty(), "чужому primary тег не выдаётся")
        assertEquals(CompanionPairingState.ForeignPeer, fixture.client.state.value)
        assertContentEquals(pairingKey, requireNotNull(store.loadKey()), "пара цела")
        assertTrue(fixture.client.submitPin(pin, nowMillis = 200).isEmpty())
    }

    @Test
    fun `an exhausted session id asks for a new pairing`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        store.preload(
            PairingRecord(primary.primaryId, primary.companionId, PairingRecord.MAX_SESSION_ID, 0),
            ByteArray(32) { (0x60 + it).toByte() },
        )
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()

        val frames = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100)

        assertTrue(frames.isEmpty())
        assertEquals(CompanionPairingState.PairAgainNeeded, fixture.client.state.value)
    }

    @Test
    fun `an ack with peer identity mismatch is an explicit state and keeps the pair`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        val pairingKey = ByteArray(32) { (0x60 + it).toByte() }
        store.preload(PairingRecord(primary.primaryId, primary.companionId, 5, 0), pairingKey)
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        val proof = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100).single()

        fixture.client.onFrame(
            fixture.primary.ack(proof.seq, AckStatus.PEER_IDENTITY_MISMATCH),
            nowMillis = 200,
        )

        assertEquals(CompanionPairingState.ForeignPeer, fixture.client.state.value)
        assertContentEquals(pairingKey, requireNotNull(store.loadKey()), "пара цела")
        assertEquals(5L, requireNotNull(store.loadRecord()).sessionId)
    }

    @Test
    fun `a link from a foreign ble address is refused even with the right device id`() {
        val store = FakePairingStore()
        val primary = PrimarySide()
        store.preload(
            PairingRecord(
                primary.primaryId,
                primary.companionId,
                5,
                0,
                peerAddress = "AA:BB:CC:DD:EE:01",
            ),
            ByteArray(32) { (0x60 + it).toByte() },
        )
        val fixture = Fixture(store = store)
        fixture.client.onLinkLive()
        fixture.client.onPeerAddress("AA:BB:CC:DD:EE:99")

        val frames = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 100)

        assertTrue(frames.isEmpty(), "чужой адрес не получает тег")
        assertEquals(CompanionPairingState.ForeignPeer, fixture.client.state.value)
        requireNotNull(store.loadKey()) { "пара цела" }
    }

    @Test
    fun `bond required is an explicit state`() {
        val fixture = Fixture()

        fixture.client.onBondRequired(encryptionRequiredByOs = true)

        assertEquals(
            CompanionPairingState.BondRequired(encryptionRequired = true),
            fixture.client.state.value,
        )
    }

    @Test
    fun `a keystore failure is a value and not a crash`() {
        val fixture = Fixture().linked()
        val request = fixture.request()
        fixture.store.failOnSave = true

        fixture.client.onFrame(fixture.primary.reply(request, pin), nowMillis = 2)

        assertNull(fixture.store.loadKey(), "несохранённой пары не существует")
        assertEquals(CompanionPairingState.PairAgainNeeded, fixture.client.state.value)
        assertTrue(
            fixture.audit.describeAll().contains("storage_unavailable"),
            "причина отказа видна в аудите",
        )
    }

    @Test
    fun `bond loss shows the pair again state`() {
        val fixture = Fixture()

        fixture.client.onBondMissing()

        assertEquals(CompanionPairingState.PairAgainNeeded, fixture.client.state.value)
    }

    @Test
    fun `permission denial and bluetooth off are explicit states`() {
        val fixture = Fixture()

        fixture.client.onPlatformStatus(
            PermissionState.Denied(setOf(BleAccess.SCAN), "нет разрешения на поиск"),
            BluetoothStatus.ON,
        )
        val denied = assertIs<CompanionDegradation.PermissionDenied>(fixture.client.degradation.value)
        assertEquals(setOf(BleAccess.SCAN), denied.missing)

        fixture.client.onPlatformStatus(PermissionState.Granted, BluetoothStatus.OFF)
        assertEquals(CompanionDegradation.BluetoothOff, fixture.client.degradation.value)

        fixture.client.onPlatformStatus(PermissionState.Granted, BluetoothStatus.NO_ADAPTER)
        assertEquals(CompanionDegradation.BluetoothUnavailable, fixture.client.degradation.value)

        fixture.client.onPlatformStatus(PermissionState.Granted, BluetoothStatus.ON)
        assertNull(fixture.client.degradation.value)
    }

    @Test
    fun `audit events carry no pin key proof or tag`() {
        val fixture = Fixture().linked()
        val request = fixture.request()
        fixture.client.onFrame(fixture.primary.reply(request, pin), nowMillis = 2)
        val pairingKey = requireNotNull(fixture.store.loadKey())

        val text = fixture.audit.describeAll()
        val pinKey = PinKdf.derive(pin.toCharArray(), PairingKey.pairSalt(fixture.primary.primaryId, fixture.primary.companionId))
        val requestProof = PairingTranscript.requestProof(
            pinKey,
            Version.V1_0,
            Version.V1_0,
            fixture.primary.companionId,
            fixture.primary.primaryId,
            request.ephemeralPublicKey,
        )

        assertFalse(text.contains(pin), "PIN в аудит не попадает")
        assertFalse(text.contains(bytesToHex(pairingKey)), "pairingKey в аудит не попадает")
        assertFalse(text.contains(bytesToHex(pinKey)), "ключ PIN в аудит не попадает")
        assertFalse(text.contains(bytesToHex(requestProof)), "proof в аудит не попадает")
        assertTrue(text.contains(PairAuditEvent.NAME_PAIR_RESULT))
    }
}
