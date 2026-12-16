package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.TestFrames
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PermissionState
import com.velocompanion.protocol.Frame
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
 * Time is an argument, so the search window and the identity window are tested
 * without `sleep`; there is no cryptography left to fake, which is the point of
 * the system-bond model. Identity is proved the way the phone proves it: the peer
 * writes `ANNOUNCE` and reads `IDENTITY` — no notification is involved.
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
    fun `bond state from the OS moves the screen to the identity check`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.coordinator.onBondRequested()

        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDING)
        assertEquals(PairingState.Bonding(fixture.peer()), fixture.coordinator.state.value)

        fixture.coordinator.onBondChanged(fixture.peerAddress, PeerBond.BONDED)
        assertEquals(PairingState.CheckingIdentity(fixture.peer()), fixture.coordinator.state.value)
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

    // --- identity over the written device id (R43, INV-20) ----------------

    @Test
    fun `the announce of a bonded peer creates the record and serves status zero`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true, nowMillis = 5_000)

        val answer = fixture.announce(nowMillis = 6_000)

        assertEquals(IdentityStatus.OK, answer.status)
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))

        val record = requireNotNull(fixture.store.load()) { "the pair record was created" }
        assertContentEquals(fixture.primaryId, record.deviceIdPrimary)
        assertContentEquals(fixture.companionId, record.deviceIdCompanion)
        assertEquals(fixture.peerAddress, record.peerAddress)
        assertEquals(6_000L, record.pairedAtMillis)
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
        assertContentEquals(fixture.primaryId, answer.deviceId)
        assertEquals(IDENTITY_SCHEMA_MAJOR, answer.schemaMajor)
    }

    @Test
    fun `an announced name update of the same peer keeps the confirmed identity`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true, nowMillis = 5_000)
        fixture.announce(nowMillis = 6_000)
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)

        // The transport republishes the peer when the announced name changes.
        val renamed = fixture.peer(name = "Redmi Note 11")
        val hello = fixture.coordinator.onPeerConnected(renamed, bonded = true, nowMillis = 7_000)

        assertTrue(hello.isEmpty(), "a name update is not a new connection")
        assertEquals(PairingState.Connected(renamed), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertEquals(IdentityStatus.OK, fixture.coordinator.identityValue().status)
        assertEquals(1, fixture.store.saveCount, "the record is not rewritten")

        fixture.coordinator.onTick(nowMillis = 20_000)
        assertEquals(PairingState.LinkUpNoData(renamed, null), fixture.coordinator.state.value)
        fixture.coordinator.onSubscriptionChanged(subscribed = true, code = null)
        assertEquals(PairingState.Connected(renamed), fixture.coordinator.state.value)
    }

    @Test
    fun `an announce carrying the bond fact is answered without waiting for the broadcast`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false, nowMillis = 1_000)

        // The GATT write sees device.bondState BONDED a moment before the
        // coordinator's bond broadcast is collected.
        val answer = fixture.coordinator.onPeerAnnounce(
            announcement = fixture.announcement(),
            address = fixture.peerAddress,
            nowMillis = 2_000,
            bonded = true,
        )

        assertEquals(IdentityStatus.OK, answer.status)
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertEquals(1, fixture.store.saveCount)
    }

    @Test
    fun `an announce without a system bond creates nothing and answers pending`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false, nowMillis = 1_000)

        val answer = fixture.announce(nowMillis = 2_000)

        assertEquals(IdentityStatus.PENDING, answer.status)
        assertNull(fixture.store.load())
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
    }

    @Test
    fun `a bond after the announce re-checks it and creates the record`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false, nowMillis = 1_000)
        assertEquals(IdentityStatus.PENDING, fixture.announce(nowMillis = 2_000).status)

        val answer = fixture.bond(nowMillis = 3_000)

        assertEquals(IdentityStatus.OK, answer.status)
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
        assertContentEquals(fixture.companionId, requireNotNull(fixture.store.load()).deviceIdCompanion)
    }

    @Test
    fun `a foreign device id is answered with status five and the record is kept`() {
        val fixture = PairingFixture()
        val original = fixture.preloadRecord()
        fixture.connect(bonded = true, nowMillis = 1_000)

        val answer = fixture.announce(deviceId = hexToBytes("99aabbccddeeff00"), nowMillis = 2_000)

        assertEquals(IdentityStatus.PEER_IDENTITY_MISMATCH, answer.status)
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

        assertEquals(
            PairingState.IdentityMismatch(fixture.peer(address = "AA:BB:CC:DD:EE:99")),
            fixture.coordinator.state.value,
        )
        assertEquals(0, fixture.store.saveCount)
        assertContentEquals(fixture.companionId, requireNotNull(fixture.store.load()).deviceIdCompanion)

        // A stranger that announces under that address is refused, not recorded.
        val answer = fixture.announce(address = "AA:BB:CC:DD:EE:99", nowMillis = 2_000)
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertEquals(0, fixture.store.saveCount)
        assertTrue(answer.status != IdentityStatus.OK)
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
        assertEquals(PairingState.CheckingIdentity(fixture.peer()), fixture.coordinator.state.value)

        assertEquals(IdentityStatus.OK, fixture.announce(nowMillis = 51_000).status)

        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.telemetry()))
        assertEquals(0, fixture.store.saveCount, "the existing record is reused, not rewritten")
        assertEquals(1_000L, requireNotNull(fixture.store.load()).pairedAtMillis)
    }

    @Test
    fun `a repeated announce is answered every time it is valid`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        assertEquals(IdentityStatus.OK, fixture.announce(nowMillis = 0).status)
        assertEquals(IdentityStatus.OK, fixture.announce(nowMillis = 10).status)
        assertEquals(1, fixture.store.saveCount, "the record is written once")
    }

    @Test
    fun `a peer that speaks another schema major is answered with status four`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        val answer = fixture.announce(schemaMajor = 3, nowMillis = 1_000)

        assertEquals(IdentityStatus.VERSION_MISMATCH, answer.status)
        assertEquals(PairingState.VersionMismatch(fixture.peer()), fixture.coordinator.state.value)
        assertEquals(0, fixture.store.saveCount, "несовместимая сборка не становится парой")
        assertFalse(fixture.coordinator.isIdentityConfirmed)
    }

    @Test
    fun `the identity value the peer reads carries the verdict and this phone's id`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        assertEquals(IdentityStatus.PENDING, fixture.coordinator.identityValue().status)

        fixture.announce(nowMillis = 0)
        val served = fixture.coordinator.identityValue()

        assertEquals(IdentityStatus.OK, served.status)
        assertContentEquals(fixture.primaryId, served.deviceId)
        assertEquals(IDENTITY_SCHEMA_MAJOR, served.schemaMajor)
    }

    // --- the identity window (R43) ---------------------------------------

    @Test
    fun `a bond the peer never announces ends in no response after its windows`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.bond(nowMillis = 1_000)

        // One window per allowed retry: the peer's write and its one retry.
        fixture.coordinator.onTick(nowMillis = 10_999)
        assertEquals(PairingState.CheckingIdentity(fixture.peer()), fixture.coordinator.state.value)
        assertEquals(5L, fixture.coordinator.identitySeconds(nowMillis = 6_000))

        fixture.coordinator.onTick(nowMillis = 11_000)

        assertEquals(PairingState.NoResponse(fixture.peer()), fixture.coordinator.state.value)
        assertNull(fixture.coordinator.identitySeconds(nowMillis = 11_500), "в ошибке прогресса нет")
    }

    @Test
    fun `retry opens a fresh identity window instead of dropping the link`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.bond(nowMillis = 1_000)
        fixture.coordinator.onTick(nowMillis = 11_000)
        assertIs<PairingState.NoResponse>(fixture.coordinator.state.value)

        fixture.coordinator.restartIdentity(nowMillis = 12_000)

        assertEquals(PairingState.CheckingIdentity(fixture.peer()), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.onTick(nowMillis = 21_999) == Unit)
        assertEquals(PairingState.CheckingIdentity(fixture.peer()), fixture.coordinator.state.value)
        fixture.coordinator.onTick(nowMillis = 22_000)
        assertEquals(PairingState.NoResponse(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `an announce inside the window decides identity and leaves the frames to the data state`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = false)
        fixture.bond(nowMillis = 1_000)
        fixture.announce(nowMillis = 2_000)

        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertNull(fixture.coordinator.identitySeconds(nowMillis = 4_000), "вердикт — не ожидание")

        fixture.coordinator.onTick(nowMillis = 60_000)

        // The pair is fine; the peer never subscribed, and that is its own sentence.
        assertIs<PairingState.LinkUpNoData>(fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
    }

    // --- the frame subscription is a separate fact (INV-5) ---------------

    @Test
    fun `a confirmed identity without a subscription is the data state`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)

        fixture.coordinator.onTick(nowMillis = 5_999)
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)

        fixture.coordinator.onTick(nowMillis = 6_000)

        val state = assertIs<PairingState.LinkUpNoData>(fixture.coordinator.state.value)
        assertNull(state.code)
        assertTrue(fixture.coordinator.isIdentityConfirmed, "пара по-прежнему наша")
    }

    @Test
    fun `a refused subscription is the data state at once, with the code`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)

        fixture.coordinator.onSubscriptionChanged(subscribed = false, code = 133)

        val state = assertIs<PairingState.LinkUpNoData>(fixture.coordinator.state.value)
        assertEquals(133, state.code)
    }

    @Test
    fun `the subscription coming up returns to connected`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)
        fixture.coordinator.onSubscriptionChanged(subscribed = false, code = 133)

        fixture.coordinator.onSubscriptionChanged(subscribed = true, code = null)

        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isLinkLive)
    }

    @Test
    fun `a descriptor write removing the subscription is the data state at once`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)

        // The GATT server saw the peer's CCCD write clearing notifications; no
        // five-second tick is involved.
        fixture.coordinator.onSubscriptionChanged(subscribed = false, code = 133)

        val state = assertIs<PairingState.LinkUpNoData>(fixture.coordinator.state.value)
        assertEquals(133, state.code)
        assertFalse(fixture.coordinator.isLinkLive)
    }

    @Test
    fun `a descriptor write enabling the subscription reconnects without a timeout`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)
        fixture.coordinator.onTick(nowMillis = 6_000)
        assertIs<PairingState.LinkUpNoData>(fixture.coordinator.state.value)

        // No onTick after this: the server callback itself is the fact.
        fixture.coordinator.onSubscriptionChanged(subscribed = true, code = null)

        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
        assertTrue(fixture.coordinator.isLinkLive)
    }

    // --- the session hello still answers a valid hello --------------------

    @Test
    fun `a hello is answered from the verdict the write produced`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)

        val answers = fixture.coordinator.onFrame(fixture.companionHello(), nowMillis = 2_000)
        val ack = assertIs<AckPayload>(answers.single().payload)

        assertEquals(AckStatus.OK, ack.status)
        assertEquals(30, ack.ackedSeq, "ack answers the hello it accepted")
        assertEquals(PairingState.Connected(fixture.peer()), fixture.coordinator.state.value)
    }

    @Test
    fun `a hello of a stranger is answered with status five`() {
        val fixture = PairingFixture()
        val original = fixture.preloadRecord()
        fixture.connect(bonded = true)
        fixture.announce(deviceId = hexToBytes("99aabbccddeeff00"), nowMillis = 1_000)

        val answers = fixture.coordinator.onFrame(
            fixture.companionHello(deviceId = hexToBytes("99aabbccddeeff00")),
            nowMillis = 2_000,
        )

        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.PEER_IDENTITY_MISMATCH, ack.status)
        assertEquals(PairingState.IdentityMismatch(fixture.peer()), fixture.coordinator.state.value)
        assertEquals(0, fixture.store.saveCount)
        assertEquals(original, fixture.store.load())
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
    fun `the session hello of this side goes out once, only after the verdict`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        assertTrue(fixture.coordinator.onLinkLive(nowMillis = 0).isEmpty(), "до вердикта hello не уходит")

        fixture.announce(nowMillis = 1_000)
        val hello = fixture.coordinator.onLinkLive(nowMillis = 1_200).single()

        assertIs<HelloPayload>(hello.payload)
        assertEquals(1, fixture.coordinator.helloSendCount)
    }

    @Test
    fun `the identity clock sends the session hello when the link went live before the verdict`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)

        assertTrue(fixture.coordinator.onLinkLive(nowMillis = 0).isEmpty(), "до вердикта hello не уходит")

        fixture.announce(nowMillis = 1_000)
        val hello = fixture.coordinator.sessionHello(nowMillis = 1_200).single()

        assertIs<HelloPayload>(hello.payload)
        assertEquals(1, fixture.coordinator.helloSendCount)
        assertTrue(
            fixture.coordinator.sessionHello(nowMillis = 1_800).isEmpty(),
            "повторный тик не шлёт второй hello",
        )
    }

    @Test
    fun `hello is nineteen bytes and declares the 2 0 to 2 1 range with the primary role`() {
        val fixture = PairingFixture()

        val hello = fixture.coordinator.helloFrame()
        val payload = assertIs<HelloPayload>(hello.payload)

        assertEquals(19, FrameCodec.encode(hello).size)
        assertEquals(0x20, FrameCodec.encode(hello)[0].toInt() and 0xFF)
        assertEquals(Role.PRIMARY, payload.role)
        assertEquals(Version.V2_0, payload.protoMin)
        assertEquals(Version.V2_1, payload.protoMax)
        assertContentEquals(fixture.primaryId, payload.deviceId)
    }

    @Test
    fun `the companion hello range decides whether ride_session may be sent`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)
        assertNull(fixture.coordinator.negotiatedVersion, "no hello yet, no negotiated version")
        assertFalse(fixture.coordinator.peerSupportsRideSession)

        val oldAnswers = fixture.coordinator.onFrame(
            fixture.companionHello(protoMin = Version.V2_0, protoMax = Version.V2_0),
            nowMillis = 1_100,
        )
        assertIs<AckPayload>(oldAnswers.single().payload)
        assertEquals(Version.V2_0, fixture.coordinator.negotiatedVersion)
        assertFalse(fixture.coordinator.peerSupportsRideSession, "v2.0 peer gets no ride_session")

        val newAnswers = fixture.coordinator.onFrame(
            fixture.companionHello(protoMin = Version.V2_0, protoMax = Version.V2_1),
            nowMillis = 1_200,
        )
        assertIs<AckPayload>(newAnswers.single().payload)
        assertEquals(Version.V2_1, fixture.coordinator.negotiatedVersion)
        assertTrue(fixture.coordinator.peerSupportsRideSession, "v2.1 peer gets ride_session")
    }

    @Test
    fun `ride_session waits for the identity verdict like a data frame`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.rideSession()))

        fixture.announce(nowMillis = 0)
        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.rideSession()))

        fixture.coordinator.onPeerDisconnected(nowMillis = 10_000)
        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.rideSession()))
    }

    @Test
    fun `a reconnect inside the hello window sends hello again and clears the negotiation`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 1_000)
        assertTrue(fixture.coordinator.onLinkLive(nowMillis = 1_100).isNotEmpty())
        assertEquals(1, fixture.coordinator.helloSendCount)

        fixture.coordinator.onFrame(
            fixture.companionHello(protoMin = Version.V2_0, protoMax = Version.V2_1),
            nowMillis = 1_200,
        )
        assertTrue(fixture.coordinator.peerSupportsRideSession)

        fixture.coordinator.onPeerDisconnected(nowMillis = 1_300)
        assertNull(fixture.coordinator.negotiatedVersion, "a new link negotiates anew")
        assertFalse(fixture.coordinator.peerSupportsRideSession)
        fixture.connect(bonded = true, nowMillis = 1_400)
        fixture.announce(nowMillis = 1_500)

        val hello = fixture.coordinator.onLinkLive(nowMillis = 1_600)

        assertEquals(1, hello.size, "a reconnect inside five seconds still sends hello")
        assertEquals(2, fixture.coordinator.helloSendCount)
    }

    // --- link loss and forgetting ----------------------------------------

    @Test
    fun `link loss closes the gate and keeps the record`() {
        val fixture = PairingFixture()
        fixture.connect(bonded = true)
        fixture.announce(nowMillis = 0)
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
        fixture.announce(nowMillis = 0)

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
        fixture.announce(nowMillis = 10)
        val hellosBefore = fixture.coordinator.helloSendCount

        fixture.coordinator.forgetPair()

        assertEquals(hellosBefore, fixture.coordinator.helloSendCount, "после «забыть пару» hello не уходит")
        fixture.coordinator.onTick(nowMillis = 10_000)
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
        // A late link loss must not turn the reset screen back into a search.
        fixture.coordinator.onPeerDisconnected(nowMillis = 10_000)
        assertEquals(PairingState.Idle, fixture.coordinator.state.value)
        assertEquals(hellosBefore, fixture.coordinator.helloSendCount)
    }

    // --- advertising and the search window (AD-10, R47..R50) -------------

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

    // --- the data gate ----------------------------------------------------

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
        fixture.announce(nowMillis = 0)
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
            FrameType.RIDE_SESSION,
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
                FrameType.RIDE_SESSION -> TestFrames.rideSession()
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
