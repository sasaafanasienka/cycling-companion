package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.TestFrames
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.HelloRateLimiter
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.Role
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The identity-first pairing machine of `primary` (R37..R52, INV-20).
 *
 * Time is an argument, so the search window and the advertising interval are
 * tested without `sleep`; there is no cryptography left to fake, which is the
 * point of the system-bond model.
 */
class PairingCoordinatorTest {

    @Test
    fun `a search starts without a record and keeps the data gate closed`() {
        val fixture = PairingFixture()

        assertTrue(fixture.coordinator.startSearch(nowMillis = 1_000))

        assertEquals(PairingState.Searching(1_000), fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertTrue(fixture.coordinator.allowsOutbound(fixture.coordinator.helloFrame()))
        assertNull(fixture.store.load(), "nothing is recorded before identity")
    }

    @Test
    fun `the connected phone is shown by name and address and pairs only on a tap`() {
        val fixture = PairingFixture()
        fixture.coordinator.startSearch(nowMillis = 0)

        fixture.connect(bonded = false, nowMillis = 2_000)

        val found = assertIs<PairingState.Found>(fixture.coordinator.state.value)
        assertEquals(fixture.peerName, found.peer.name)
        assertEquals(fixture.peerAddress, found.peer.address)
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.position()), "no tap, no pairing")

        assertTrue(fixture.coordinator.onBondRequested())
        assertEquals(PairingState.Bonding(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `bond state from the OS moves the screen to bonded`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.coordinator.onBondRequested()

        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDING)
        assertEquals(PairingState.Bonding(fixture.peer()), fixture.coordinator.state.value)

        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDED)
        assertEquals(PairingState.Bonded(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `a refused bond is an explicit state the rider can retry`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.coordinator.onBondRequested()

        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.NONE)

        assertEquals(PairingState.BondFailed(fixture.peer()), fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertTrue(fixture.coordinator.onBondRequested(), "the rider may try the system dialog again")
        assertEquals(PairingState.Bonding(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `the first hello creates the record and opens the data gate`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true, nowMillis = 5_000)

        val answers = fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 6_000)

        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.OK, ack.status)
        assertEquals(30, ack.ackedSeq, "ack answers the hello it accepted")
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))

        val record = requireNotNull(fixture.store.load()) { "the pair record was created" }
        assertContentEquals(fixture.primaryId, record.deviceIdPrimary)
        assertContentEquals(fixture.companionId, record.deviceIdCompanion)
        assertEquals(fixture.peerAddress, record.peerAddress)
        assertEquals(6_000L, record.pairedAtMillis)
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
    }

    @Test
    fun `hello without a system bond creates nothing`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false, nowMillis = 1_000)

        val answers = fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 2_000)

        assertTrue(answers.isEmpty(), "no bond, no answer and no record")
        assertNull(fixture.store.load())
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `a foreign device id is answered with ack 5 and the record is kept`() {
        val fixture = PairingFixture()
        val original = fixture.preloadRecord()
        fixture.connect(bonded = true, nowMillis = 1_000)

        val answers = fixture.coordinator.onFrame(
            fixture.companionHello(deviceId = hexToBytes("99aabbccddeeff00")),
            nowMillis = 2_000,
        )

        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.PEER_IDENTITY_MISMATCH, ack.status)
        assertEquals(PairingState.IdentityMismatch(fixture.peer()), fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertEquals(0, fixture.store.saveCount, "the record is never overwritten")
        assertEquals(original, fixture.store.load())
        assertContentEquals(fixture.companionId, requireNotNull(fixture.store.load()).deviceIdCompanion)
    }

    @Test
    fun `a foreign address is caught before any bond is asked for`() {
        val fixture = PairingFixture()
        fixture.preloadRecord(address = "AA:BB:CC:DD:EE:01")

        fixture.connect(address = "AA:BB:CC:DD:EE:99", bonded = false, nowMillis = 1_000)

        assertEquals(PairingState.IdentityMismatch(fixture.peer(address = "AA:BB:CC:DD:EE:99")), fixture.coordinator.state.value)
        assertEquals(0, fixture.store.saveCount)
        assertContentEquals(fixture.companionId, requireNotNull(fixture.store.load()).deviceIdCompanion)

        val answers = fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 2_000)
        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.PEER_IDENTITY_MISMATCH, ack.status)
        assertFalse(fixture.coordinator.isIdentityConfirmed)
    }

    @Test
    fun `another phone is never bonded over an existing record`() {
        val fixture = PairingFixture()
        fixture.preloadRecord(address = "AA:BB:CC:DD:EE:01")
        val foreign = fixture.peer(address = "AA:BB:CC:DD:EE:99")
        fixture.connect(address = "AA:BB:CC:DD:EE:99")

        assertFalse(fixture.coordinator.onBondRequested(), "the stranger is not paired over the record")
        assertEquals(PairingState.IdentityMismatch(foreign), fixture.coordinator.state.value)
        assertEquals(0, fixture.store.saveCount)

        fixture.coordinator.forgetPair()
        assertEquals(PairingState.Idle, fixture.coordinator.state.value, "«Забыть пару» возвращает в начало")

        // A new connection from that phone is now a first meeting, not a stranger.
        fixture.connect(address = "AA:BB:CC:DD:EE:99", bonded = false, nowMillis = 5_000)
        assertEquals(PairingState.Found(foreign), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.onBondRequested(), "after forgetting, the flow may start again")
    }

    @Test
    fun `a recorded pair reconnects by address and device id without a new record`() {
        val fixture = PairingFixture()
        fixture.preloadRecord(pairedAtMillis = 1_000)

        fixture.connect(bonded = true, nowMillis = 50_000)
        assertEquals(PairingState.Bonded(fixture.peer()), fixture.coordinator.state.value)

        val answers = fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 51_000)

        assertEquals(AckStatus.OK, assertIs<AckPayload>(answers.single().payload).status)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertEquals(0, fixture.store.saveCount, "the existing record is reused, not rewritten")
        assertEquals(1_000L, requireNotNull(fixture.store.load()).pairedAtMillis)
    }

    @Test
    fun `a repeated hello is answered every time it is valid`() {
        // A peer that taps «Повторить» on an open link sends another hello; silence
        // here was the six-second dead end of 0.3.3.
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        assertEquals(1, fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 0).size)
        val answers = fixture.coordinator.onFrame(fixture.companionHello(seq = 31), nowMillis = 10)
        assertEquals(AckStatus.OK, assertIs<AckPayload>(answers.single().payload).status)
    }

    @Test
    fun `link loss closes the gate and keeps the record`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 0)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))

        fixture.coordinator.onPeerDisconnected(nowMillis = 10_000)

        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertEquals(PairingState.Searching(10_000), fixture.coordinator.state.value)
        requireNotNull(fixture.store.load()) { "the pair survives a lost link" }
    }

    @Test
    fun `forgetting the pair returns to idle and closes the gate`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 0)

        fixture.coordinator.forgetPair()

        assertNull(fixture.store.load(), "the record is gone")
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertFalse(fixture.coordinator.isLinkLive, "линк закрыт: подписки больше нет")
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
    }

    @Test
    fun `forget pair sends no hello and nothing starts by itself in ten seconds`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.coordinator.onLinkLive(nowMillis = 0)
        fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 10)
        val hellosBefore = fixture.coordinator.helloSendCount

        fixture.coordinator.forgetPair()

        assertEquals(hellosBefore, fixture.coordinator.helloSendCount, "после «забыть пару» hello не уходит")
        assertTrue(fixture.coordinator.onTick(nowMillis = 10_000).isEmpty(), "дедлайн отменён")
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
        // A late link loss must not turn the reset screen back into a search.
        fixture.coordinator.onPeerDisconnected(nowMillis = 10_000)
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
        assertEquals(hellosBefore, fixture.coordinator.helloSendCount)
    }

    // --- the bond is the second handshake trigger (R43) -------------------

    @Test
    fun `a bond before the subscription arms the deadline and live sends one hello`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)

        fixture.coordinator.onBondRequested()
        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDED)
        assertTrue(fixture.coordinator.onBondReady(nowMillis = 1_000).isEmpty(), "подписки ещё нет")
        assertEquals(PairingState.Bonded(fixture.peer()), fixture.coordinator.state.value)
        assertEquals(0L, fixture.coordinator.handshakeSeconds(nowMillis = 1_000), "ожидание уже идёт")

        val hello = fixture.coordinator.onLinkLive(nowMillis = 1_200).single()

        assertIs<HelloPayload>(hello.payload)
        assertEquals(1, fixture.coordinator.helloSendCount, "ровно один hello на попытку")
        assertEquals(0L, fixture.coordinator.handshakeSeconds(nowMillis = 1_400), "дедлайн от отправки")
    }

    @Test
    fun `a bond after the live link sends no second hello`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.coordinator.onLinkLive(nowMillis = 0)
        assertEquals(1, fixture.coordinator.helloSendCount)

        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDED)
        assertTrue(fixture.coordinator.onBondReady(nowMillis = 100).isEmpty())
        assertEquals(1, fixture.coordinator.helloSendCount, "повтор идёт только через лимитер")
    }

    @Test
    fun `a bond that the peer never answers with a subscription ends in no response`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDED)
        fixture.coordinator.onBondReady(nowMillis = 1_000)

        assertTrue(fixture.coordinator.onTick(nowMillis = 6_999).isEmpty(), "до шести секунд ждём")
        assertEquals(PairingState.Bonded(fixture.peer()), fixture.coordinator.state.value)

        assertTrue(fixture.coordinator.onTick(nowMillis = 7_000).isEmpty())
        assertEquals(PairingState.NoResponse(fixture.peer()), fixture.coordinator.state.value)
        assertNull(fixture.coordinator.handshakeSeconds(nowMillis = 7_500), "в ошибке прогресса нет")
    }

    @Test
    fun `retry on a live link repeats the handshake instead of dropping the link`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.coordinator.onLinkLive(nowMillis = 0)
        fixture.coordinator.onTick(nowMillis = 6_000)
        assertIs<PairingState.NoResponse>(fixture.coordinator.state.value)

        val hello = fixture.coordinator.restartHandshake(nowMillis = 7_000).single()

        assertIs<HelloPayload>(hello.payload)
        assertEquals(PairingState.Bonded(fixture.peer()), fixture.coordinator.state.value)
        assertEquals(2, fixture.coordinator.helloSendCount)
    }

    @Test
    fun `a companion that speaks another schema major is refused with ack four`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        val answers = fixture.coordinator.onFrame(
            fixture.companionHello(protoMin = Version.V1_0, protoMax = Version.V1_0),
            nowMillis = 1_000,
        )

        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.VERSION_MISMATCH, ack.status)
        assertEquals(PairingState.VersionMismatch(fixture.peer()), fixture.coordinator.state.value)
        assertEquals(0, fixture.store.saveCount, "несовместимая сборка не становится парой")
        assertFalse(fixture.coordinator.isIdentityConfirmed)
    }

    @Test
    fun `an unanswered handshake repeats hello once and then reports no response`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        assertEquals(1, fixture.coordinator.onLinkLive(nowMillis = 0).size)
        assertTrue(fixture.coordinator.onTick(nowMillis = 4_999).isEmpty(), "до пяти секунд повтора нет")
        assertEquals(1, fixture.coordinator.onTick(nowMillis = 5_000).size, "один повтор hello")
        assertTrue(fixture.coordinator.onTick(nowMillis = 5_500).isEmpty(), "второго повтора нет")
        assertTrue(fixture.coordinator.onTick(nowMillis = 6_000).isEmpty())
        assertEquals(PairingState.NoResponse(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `the hello repeat goes through the protocol limiter`() {
        val fixture = PairingFixture(hellos = HelloRateLimiter(windowMillis = 60_000))
        fixture.connect(bonded = true)

        fixture.coordinator.onLinkLive(nowMillis = 0)

        assertTrue(fixture.coordinator.onTick(nowMillis = 5_000).isEmpty(), "лимитер запрещает второй hello")
        assertTrue(fixture.coordinator.onTick(nowMillis = 6_000).isEmpty())
        assertEquals(PairingState.NoResponse(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `a hello that arrives before the deadline cancels the handshake clock`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.coordinator.onLinkLive(nowMillis = 0)

        fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 500)

        assertTrue(fixture.coordinator.onTick(nowMillis = 5_000).isEmpty(), "рукопожатие завершено")
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `advertising is not restarted more often than every fifteen seconds`() {
        val fixture = PairingFixture()

        assertTrue(fixture.coordinator.mayStartAdvertising(nowMillis = 0))
        fixture.coordinator.onAdvertisingStarted(nowMillis = 0)

        assertFalse(fixture.coordinator.mayStartAdvertising(nowMillis = 14_999))
        assertEquals(1L, fixture.coordinator.millisUntilAdvertisingAllowed(nowMillis = 14_999))
        assertTrue(fixture.coordinator.mayStartAdvertising(nowMillis = 15_000))
        assertEquals(0L, fixture.coordinator.millisUntilAdvertisingAllowed(nowMillis = 20_000))
    }

    @Test
    fun `a refused advertise waits the interval before the next attempt`() {
        val fixture = PairingFixture()

        fixture.coordinator.onAdvertisingFailed(nowMillis = 1_000)

        assertFalse(
            fixture.coordinator.mayStartAdvertising(nowMillis = 1_001),
            "отказ — это попытка: иначе одно «слишком много реклам» стало бы штормом",
        )
        assertTrue(fixture.coordinator.mayStartAdvertising(nowMillis = 16_000))
    }

    @Test
    fun `the search times out after thirty seconds and retry restarts the window`() {
        val fixture = PairingFixture()
        fixture.coordinator.startSearch(nowMillis = 1_000)

        assertFalse(fixture.coordinator.searchTimedOut(nowMillis = 30_999))
        assertTrue(fixture.coordinator.searchTimedOut(nowMillis = 31_000))

        assertTrue(fixture.coordinator.retry(nowMillis = 40_000))
        assertEquals(PairingState.Searching(40_000), fixture.coordinator.state.value)
        assertFalse(fixture.coordinator.searchTimedOut(nowMillis = 69_999))
    }

    @Test
    fun `bluetooth off and a missing adapter are explicit states and block the search`() {
        val fixture = PairingFixture()

        fixture.coordinator.onPlatformStatus(PermissionState.Granted, BluetoothStatus.OFF)
        assertEquals(PairingDegradation.BluetoothOff, fixture.coordinator.degradation.value)
        assertFalse(fixture.coordinator.startSearch(nowMillis = 0))
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)

        fixture.coordinator.onPlatformStatus(PermissionState.Granted, BluetoothStatus.NO_ADAPTER)
        assertEquals(PairingDegradation.BluetoothUnavailable, fixture.coordinator.degradation.value)

        fixture.coordinator.onPlatformStatus(PermissionState.Granted, BluetoothStatus.ON)
        assertNull(fixture.coordinator.degradation.value)
        assertTrue(fixture.coordinator.startSearch(nowMillis = 0))
    }

    @Test
    fun `permission denial is an explicit state and blocks the search`() {
        val fixture = PairingFixture()
        fixture.coordinator.onPlatformStatus(
            permissions = PermissionState.Denied(setOf(BleAccess.ADVERTISE), "нет разрешения на объявление"),
            bluetooth = BluetoothStatus.ON,
        )

        val degradation = assertIs<PairingDegradation.PermissionDenied>(fixture.coordinator.degradation.value)
        assertEquals(setOf(BleAccess.ADVERTISE), degradation.missing)
        assertFalse(fixture.coordinator.startSearch(nowMillis = 0))
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
    }

    @Test
    fun `hello is nineteen bytes and declares v2 with the primary role`() {
        val fixture = PairingFixture()

        val hello = fixture.coordinator.helloFrame()
        val payload = assertIs<HelloPayload>(hello.payload)

        assertEquals(19, FrameCodec.encode(hello).size)
        assertEquals(0x20, FrameCodec.encode(hello)[0].toInt() and 0xFF)
        assertEquals(Role.PRIMARY, payload.role)
        assertEquals(Version.V2_0, payload.protoMin)
        assertEquals(Version.V2_0, payload.protoMax)
        assertContentEquals(fixture.primaryId, payload.deviceId)
    }

    @Test
    fun `only data frames are gated and control frames pass`() {
        val fixture = PairingFixture()
        val icon = Frame(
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
            icon,
            TestFrames.maximalMediaMetadata(),
        )
        val control = listOf(
            TestFrames.ack(),
            TestFrames.timeSync(),
            TestFrames.rideControlEnd(),
            fixture.coordinator.helloFrame(),
        )

        gated.forEach { assertFalse(fixture.coordinator.allowsOutbound(it), "gated ${it.type}") }
        control.forEach { assertTrue(fixture.coordinator.allowsOutbound(it), "passed ${it.type}") }

        fixture.connect(bonded = true)
        fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 0)
        gated.forEach { assertTrue(fixture.coordinator.allowsOutbound(it), "open after identity ${it.type}") }
    }

    @Test
    fun `every registry type is classified as data or control`() {
        val fixture = PairingFixture()
        val gatedTypes = setOf(
            FrameType.TELEMETRY,
            FrameType.POSITION,
            FrameType.NOTIFICATION,
            FrameType.ICON,
            FrameType.MEDIA_METADATA,
        )
        FrameType.entries.forEach { type ->
            val frame = when (type) {
                FrameType.TELEMETRY -> TestFrames.telemetry()
                FrameType.POSITION -> TestFrames.position()
                FrameType.ACK -> TestFrames.ack()
                FrameType.HELLO -> fixture.coordinator.helloFrame()
                FrameType.TIME_SYNC -> TestFrames.timeSync()
                FrameType.NOTIFICATION -> TestFrames.notification()
                FrameType.ICON -> Frame(
                    seq = 41,
                    payload = IconPayload(
                        iconId = 1,
                        packageDigest = 1,
                        format = IconPayload.FORMAT_MONOCHROME_16X16,
                        bitmap = ByteArray(IconPayload.BITMAP_BYTES),
                    ),
                )

                FrameType.MEDIA_METADATA -> TestFrames.maximalMediaMetadata()
                FrameType.MEDIA_COMMAND -> TestFrames.mediaCommand()
                FrameType.RIDE_CONTROL -> TestFrames.rideControlEnd()
            }
            assertEquals(type, frame.type)
            if (type in gatedTypes) {
                assertFalse(fixture.coordinator.allowsOutbound(frame), "closed gate blocks ${type.wireName}")
            } else {
                assertTrue(fixture.coordinator.allowsOutbound(frame), "control frame passes ${type.wireName}")
            }
        }
    }
}
