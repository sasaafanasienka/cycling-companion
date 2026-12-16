package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.Role
import com.velocompanion.protocol.payload.TelemetryPayload
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The companion half of the bond-only pairing model (R39..R50, INV-20).
 *
 * Nothing here waits, sleeps or touches Android: time comes in as an argument,
 * and identity travels as the two GATT operations the real transport performs —
 * an `ANNOUNCE` write and an `IDENTITY` read. No test depends on a notification,
 * because the flow does not.
 */
class PairingClientTest {

    // --- the search window ------------------------------------------------

    @Test
    fun `searching starts a thirty second window with seconds on the screen`() {
        val fixture = PairingClientFixture()

        assertTrue(fixture.client.startSearch(nowMillis = 1_000))

        assertEquals(CompanionPairingState.Searching(1_000), fixture.client.state.value)
        assertEquals(0L, fixture.client.searchingSeconds(1_000))
        assertEquals(7L, fixture.client.searchingSeconds(8_000))
        assertFalse(fixture.client.searchTimedOut(30_999), "29 с ещё не таймаут")
        assertTrue(fixture.client.searchTimedOut(31_000), "30 с — явный пустой результат")
    }

    @Test
    fun `retry restarts the window from now`() {
        val fixture = PairingClientFixture().searching(nowMillis = 0)

        fixture.client.retry(nowMillis = 40_000)

        assertEquals(CompanionPairingState.Searching(40_000), fixture.client.state.value)
        assertFalse(fixture.client.searchTimedOut(40_001))
    }

    @Test
    fun `no search starts while the platform blocks it`() {
        val fixture = PairingClientFixture()
        fixture.client.onPlatformStatus(PermissionState.Granted, BluetoothStatus.OFF)

        assertFalse(fixture.client.startSearch(nowMillis = 0))
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)

        fixture.client.onPlatformStatus(
            PermissionState.Denied(setOf(BleAccess.SCAN), "нет разрешения на поиск"),
            BluetoothStatus.ON,
        )
        val denied = assertIs<CompanionDegradation.PermissionDenied>(fixture.client.degradation.value)
        assertEquals(setOf(BleAccess.SCAN), denied.missing)
        assertFalse(fixture.client.startSearch(nowMillis = 0))

        fixture.client.onPlatformStatus(PermissionState.Granted, BluetoothStatus.NO_ADAPTER)
        assertEquals(CompanionDegradation.BluetoothUnavailable, fixture.client.degradation.value)

        fixture.client.onPlatformStatus(PermissionState.Granted, BluetoothStatus.ON)
        assertNull(fixture.client.degradation.value)
        assertTrue(fixture.client.startSearch(nowMillis = 0))
    }

    // --- found, waiting and the OS bond -----------------------------------

    @Test
    fun `a first unpaired phone waits for the primary to bond`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)

        assertEquals(CompanionPairingState.WaitingForBond(fixture.primary.peer()), fixture.client.state.value)
        assertFalse(fixture.client.isIdentityConfirmed)
        assertEquals(0, fixture.client.announceWrites, "до bond ничего не пишется")
    }

    @Test
    fun `a phone bonded by hand in the android settings is not asked to pair again`() {
        val fixture = PairingClientFixture()
        val steps = fixture.searching().client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 0)

        // The bond exists at connect: the exchange starts, and no record exists yet.
        assertEquals(listOf(IdentityStep.WriteAnnounce), steps)
        assertEquals(CompanionPairingState.CheckingIdentity(fixture.primary.peer()), fixture.client.state.value)
        assertEquals(0, fixture.store.saveCount, "запись появляется только после вердикта")
    }

    @Test
    fun `bonding shows the waiting state and bonded moves on to the check`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)

        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDING)
        assertEquals(CompanionPairingState.WaitingForBond(fixture.primary.peer()), fixture.client.state.value)

        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDED)
        assertEquals(CompanionPairingState.CheckingIdentity(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `a lost bond on a recorded pair asks to pair again on the primary`() {
        val fixture = PairingClientFixture()
        fixture.preloadRecord()
        fixture.searching().found(bonded = false)

        assertEquals(CompanionPairingState.BondMissing(fixture.primary.peer()), fixture.client.state.value)
        fixture.client.onBondChanged(fixture.primary.address, PeerBond.NONE)
        assertEquals(CompanionPairingState.BondMissing(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `a bond change for another address is ignored`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)

        fixture.client.onBondChanged("AA:BB:CC:DD:EE:99", PeerBond.BONDED)

        assertEquals(CompanionPairingState.WaitingForBond(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `a bond that arrives after the connect starts the announce write once`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)

        val steps = fixture.client.onBondReady(nowMillis = 100)
        assertEquals(listOf(IdentityStep.WriteAnnounce), steps)
        assertEquals(1, fixture.client.announceWrites)
        assertEquals(CompanionPairingState.CheckingIdentity(fixture.primary.peer()), fixture.client.state.value)
        assertTrue(fixture.client.identitySeconds(100) == 0L, "счётчик проверки начался")

        // The OS re-reports the bond: no second write for the same attempt.
        assertEquals(emptyList(), fixture.client.onBondReady(nowMillis = 120))
        assertEquals(1, fixture.client.announceWrites)
    }

    // --- identity over read and write (R43, INV-20) -----------------------

    @Test
    fun `a bond that already exists writes the announce and reads the identity to connected`() {
        val fixture = PairingClientFixture().searching()

        val first = fixture.client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 0)
        assertEquals(listOf(IdentityStep.WriteAnnounce), first)

        val second = fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)
        assertEquals(listOf(IdentityStep.ReadIdentity), second)

        fixture.client.onIdentityRead(
            value = fixture.primary.identity(),
            status = GATT_SUCCESS,
            nowMillis = 20,
        )

        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertEquals(1, fixture.client.announceWrites)
        assertEquals(1, fixture.client.identityReads)
        assertEquals(IdentityVerdict.Ok, fixture.client.lastVerdict)
        val record = requireNotNull(fixture.store.load())
        assertContentEquals(fixture.primary.primaryId, record.deviceIdPrimary)
        assertContentEquals(fixture.primary.companionId, record.deviceIdCompanion)
        assertEquals(fixture.primary.address, record.peerAddress)
        assertTrue(fixture.events.text().contains("identity ok"), "в журнале есть вердикт")
    }

    @Test
    fun `the announce payload the write carries is the identity, not just a name`() {
        val fixture = PairingClientFixture().searching()
        fixture.client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 0)

        val payload = AnnouncePayload.encode(
            name = "Pixel 9",
            deviceId = fixture.primary.companionId,
            schemaMajor = IDENTITY_SCHEMA_MAJOR,
        )
        val decoded = requireNotNull(AnnouncePayload.decode(payload))

        assertEquals(IDENTITY_SCHEMA_MAJOR, decoded.schemaMajor)
        assertContentEquals(fixture.primary.companionId, decoded.deviceId)
        assertEquals("Pixel 9", decoded.name)
    }

    @Test
    fun `another ble address than the recorded one is a stranger before any operation`() {
        val fixture = PairingClientFixture()
        fixture.preloadRecord()
        val stranger = PairingClientFixture(store = fixture.store, primary = fixture.primary)

        val steps = stranger.searching().client.onPeerFound(
            stranger.primary.peer(address = "AA:BB:CC:DD:EE:99"),
            bonded = true,
            nowMillis = 0,
        )

        assertTrue(steps.isEmpty(), "чужая пара не запускает обмен")
        val state = assertIs<CompanionPairingState.IdentityMismatch>(stranger.client.state.value)
        assertEquals("AA:BB:CC:DD:EE:99", state.peer.address)
        assertEquals(0, fixture.store.saveCount, "запись не перезаписана")
    }

    @Test
    fun `an identity answer with a foreign device id is a stranger and no data flows`() {
        val fixture = PairingClientFixture()
        val record = fixture.preloadRecord()
        fixture.searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)

        fixture.client.onIdentityRead(
            value = fixture.primary.identity(deviceId = hexToBytes("99aabbccddeeff00")),
            status = GATT_SUCCESS,
            nowMillis = 20,
        )

        assertEquals(CompanionPairingState.IdentityMismatch(fixture.primary.peer()), fixture.client.state.value)
        assertFalse(fixture.client.isIdentityConfirmed)
        assertEquals(record, fixture.store.record, "пара цела")
        assertEquals(0, fixture.store.saveCount)
        assertFalse(fixture.client.allowsOutbound(telemetryFrame()), "данные не идут чужому")
        assertEquals(IdentityVerdict.PeerMismatch, fixture.client.lastVerdict)
    }

    @Test
    fun `an identity status five is a stranger even when the answer names our pair`() {
        val fixture = PairingClientFixture()
        fixture.preloadRecord()
        fixture.searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)

        fixture.client.onIdentityRead(
            value = fixture.primary.identity(status = IdentityStatus.PEER_IDENTITY_MISMATCH),
            status = GATT_SUCCESS,
            nowMillis = 20,
        )

        assertEquals(CompanionPairingState.IdentityMismatch(fixture.primary.peer()), fixture.client.state.value)
        assertFalse(fixture.client.isIdentityConfirmed)
    }

    @Test
    fun `an identity answer of another schema major says the versions are incompatible`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)

        fixture.client.onIdentityRead(
            value = fixture.primary.identity(schemaMajor = 3),
            status = GATT_SUCCESS,
            nowMillis = 20,
        )

        assertEquals(CompanionPairingState.VersionMismatch, fixture.client.state.value)
        assertEquals(0, fixture.store.saveCount, "несовместимая сборка не становится парой")
    }

    @Test
    fun `an identity status of another version is the version state, not a stranger`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)

        fixture.client.onIdentityRead(
            value = fixture.primary.identity(status = IdentityStatus.VERSION_MISMATCH),
            status = GATT_SUCCESS,
            nowMillis = 20,
        )

        assertEquals(CompanionPairingState.VersionMismatch, fixture.client.state.value)
    }

    @Test
    fun `a primary without the identity characteristic is an incompatible build`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        fixture.client.onIdentityUnsupported()

        assertEquals(CompanionPairingState.VersionMismatch, fixture.client.state.value)
        assertFalse(fixture.client.isIdentityConfirmed)
    }

    // --- the 5 s window and its one retry (R43) ---------------------------

    @Test
    fun `a refused announce write is retried once and then reports no response`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        val retry = fixture.client.onAnnounceWritten(status = 133, nowMillis = 10)
        assertEquals(listOf(IdentityStep.WriteAnnounce), retry)
        assertEquals(2, fixture.client.announceWrites)

        fixture.client.onAnnounceWritten(status = 133, nowMillis = 20)

        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
        assertFalse(fixture.client.isIdentityConfirmed)
    }

    @Test
    fun `a refused identity read is retried once and then reports no response`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)

        val retry = fixture.client.onIdentityRead(value = null, status = 133, nowMillis = 20)
        assertEquals(listOf(IdentityStep.ReadIdentity), retry)

        fixture.client.onIdentityRead(value = null, status = 133, nowMillis = 30)

        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `an operation that never answers is retried by the clock and then reported`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        // The write is still in flight at the end of its window: one retry.
        assertEquals(listOf(IdentityStep.WriteAnnounce), fixture.client.onTick(nowMillis = 5_000))
        // The retry also never answers: «Не отвечает».
        assertTrue(fixture.client.onTick(nowMillis = 10_000).isEmpty())
        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `an answer inside the window cancels the deadline and the missing subscription is the data state`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)
        fixture.client.onIdentityRead(fixture.primary.identity(), GATT_SUCCESS, nowMillis = 20)

        assertTrue(fixture.client.onTick(nowMillis = 60_000).isEmpty(), "повторов больше нет")
        assertNull(fixture.client.identitySeconds(60_000), "у вердикта нет секунд ожидания")
        // The pair is fine; the frames are not, and that is its own sentence.
        assertIs<CompanionPairingState.LinkUpNoData>(fixture.client.state.value)
        assertTrue(fixture.client.isIdentityConfirmed)
    }

    @Test
    fun `a pending answer keeps the window open and ends in no response`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 10)
        fixture.client.onIdentityRead(
            value = fixture.primary.identity(status = IdentityStatus.PENDING),
            status = GATT_SUCCESS,
            nowMillis = 20,
        )
        assertEquals(CompanionPairingState.CheckingIdentity(fixture.primary.peer()), fixture.client.state.value)

        // The window of the read runs out: exactly one more read, then the state.
        assertEquals(listOf(IdentityStep.ReadIdentity), fixture.client.onTick(nowMillis = 5_020))
        fixture.client.onTick(nowMillis = 10_020)
        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `the checking state carries growing seconds and nothing else does`() {
        val fixture = PairingClientFixture().searching().found(bonded = true, nowMillis = 1_000)

        assertEquals(0L, fixture.client.identitySeconds(1_000))
        assertEquals(2L, fixture.client.identitySeconds(3_500))
        assertEquals(
            CompanionPairingState.CheckingIdentity(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }

    // --- the subscription is a separate fact (INV-5) ----------------------

    @Test
    fun `a confirmed identity without a subscription is the data state, not a failed check`() {
        val fixture = PairingClientFixture().bondAndConnect()
        fixture.client.onLinkLive(nowMillis = 20)
        fixture.client.onSubscriptionChanged(subscribed = false, failureCode = null)

        // Inside the window the screen still says "connected"; then the data state.
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
        fixture.client.onTick(nowMillis = 5_100)

        val state = assertIs<CompanionPairingState.LinkUpNoData>(fixture.client.state.value)
        assertEquals(fixture.primary.peer(), state.peer)
        assertNull(state.code)
        assertTrue(fixture.client.isIdentityConfirmed, "пара по-прежнему наша")
    }

    @Test
    fun `a refused subscription is the data state at once, with the code`() {
        val fixture = PairingClientFixture().bondAndConnect()

        fixture.client.onSubscriptionChanged(subscribed = false, failureCode = 133)

        val state = assertIs<CompanionPairingState.LinkUpNoData>(fixture.client.state.value)
        assertEquals(133, state.code)
    }

    @Test
    fun `the subscription coming up returns to connected`() {
        val fixture = PairingClientFixture().bondAndConnect()
        fixture.client.onSubscriptionChanged(subscribed = false, failureCode = 133)

        fixture.client.onSubscriptionChanged(subscribed = true, failureCode = null)

        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
        assertTrue(fixture.client.isSubscribed)
    }

    // --- the session hello is not a gate ---------------------------------

    @Test
    fun `the session hello is nineteen bytes of schema v2 and goes only after identity`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        assertTrue(fixture.live().isEmpty(), "до вердикта hello не уходит")

        fixture.answerIdentity()
        val frame = fixture.live().single()
        val hello = assertIs<HelloPayload>(frame.payload)

        assertEquals(19, FrameCodec.encode(frame).size)
        assertEquals(Version.V2_0, hello.protoMin)
        assertEquals(Version.V2_1, hello.protoMax)
        assertEquals(Role.COMPANION, hello.role)
        assertContentEquals(fixture.primary.companionId, hello.deviceId)
        assertTrue(fixture.live().isEmpty(), "второй hello на том же линке не нужен")
    }

    @Test
    fun `the identity clock sends the session hello when the link went live before the verdict`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        assertTrue(fixture.live(nowMillis = 0).isEmpty(), "до вердикта hello не уходит")

        fixture.answerIdentity()
        val frame = fixture.client.sessionHello(nowMillis = 1_000).single()

        assertIs<HelloPayload>(frame.payload)
        assertTrue(
            fixture.client.sessionHello(nowMillis = 2_000).isEmpty(),
            "повторный тик не шлёт второй hello",
        )
    }

    @Test
    fun `a primary hello range decides the effective version and ride_session support`() {
        val fixture = PairingClientFixture().bondAndConnect()
        assertNull(fixture.client.negotiatedVersion, "no primary hello yet")

        fixture.client.onFrame(
            fixture.primary.hello(protoMin = Version.V2_0, protoMax = Version.V2_0),
            nowMillis = 30,
        )
        assertEquals(Version.V2_0, fixture.client.negotiatedVersion)
        assertFalse(
            fixture.client.peerSupportsRideSession,
            "a v2.0 primary never sends ride_session",
        )

        fixture.client.onFrame(
            fixture.primary.hello(protoMin = Version.V2_0, protoMax = Version.V2_1),
            nowMillis = 40,
        )
        assertEquals(Version.V2_1, fixture.client.negotiatedVersion)
        assertTrue(fixture.client.peerSupportsRideSession)
    }

    @Test
    fun `a reconnect inside the hello window sends hello again`() {
        val fixture = PairingClientFixture().bondAndConnect(nowMillis = 0)
        assertTrue(fixture.live(nowMillis = 10).isNotEmpty())
        fixture.client.onLinkLost()

        fixture.found(bonded = true, nowMillis = 100)
        fixture.answerIdentity(nowMillis = 110)
        val hello = fixture.live(nowMillis = 120)

        assertEquals(1, hello.size, "a new link gets its hello inside five seconds")
        assertIs<HelloPayload>(hello.single().payload)
        assertNull(fixture.client.negotiatedVersion, "the new link still negotiates")
    }

    @Test
    fun `a hello of the peer is answered with the verdict, not with a state change`() {
        val fixture = PairingClientFixture().bondAndConnect()

        val answers = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 30)
        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.OK, ack.status)
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)

        val stranger = PairingClientFixture()
        stranger.preloadRecord(deviceIdPrimary = hexToBytes("99aabbccddeeff00"))
        stranger.bondAndConnect()
        val refused = assertIs<CompanionPairingState.IdentityMismatch>(stranger.client.state.value)
        val refusedAck = assertIs<AckPayload>(
            stranger.client.onFrame(
                stranger.primary.hello(deviceId = hexToBytes("99aabbccddeeff00")),
                nowMillis = 40,
            ).single().payload,
        )
        assertEquals(AckStatus.PEER_IDENTITY_MISMATCH, refusedAck.status)
        assertFalse(stranger.client.isIdentityConfirmed)
        assertEquals(0, stranger.store.saveCount)
        assertTrue(refused.peer.address.isNotEmpty())
    }

    @Test
    fun `a hello of a companion role is not an identity of the primary`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        val answers = fixture.client.onFrame(
            fixture.primary.hello(role = Role.COMPANION),
            nowMillis = 10,
        )

        assertTrue(answers.isEmpty())
        assertEquals(CompanionPairingState.CheckingIdentity(fixture.primary.peer()), fixture.client.state.value)
    }

    // --- the record and the data gate -------------------------------------

    @Test
    fun `ride data is gated by identity while control frames always pass`() {
        val fixture = PairingClientFixture()

        assertFalse(fixture.client.allowsOutbound(telemetryFrame()), "данные не уходят до проверки")
        assertTrue(fixture.client.allowsOutbound(commandFrame()), "команда проходит всегда")

        val connected = PairingClientFixture().bondAndConnect()
        assertTrue(connected.client.allowsOutbound(telemetryFrame()), "после вердикта поток открыт")
    }

    @Test
    fun `the record the client writes carries facts and nothing else`() {
        val fixture = PairingClientFixture().bondAndConnect()
        val record = requireNotNull(fixture.store.load())

        // The four facts ADR-006 allows plus the record's own schema version.
        assertEquals(8, record.deviceIdPrimary.size)
        assertEquals(8, record.deviceIdCompanion.size)
        assertEquals(fixture.primary.address, record.peerAddress)
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
        assertContentEquals(fixture.primary.primaryId, record.deviceIdPrimary)
    }

    @Test
    fun `an existing record is never replaced by a second pairing`() {
        val fixture = PairingClientFixture()
        val record = fixture.preloadRecord(pairedAtMillis = 1_000)
        fixture.bondAndConnect()

        assertEquals(record, fixture.store.load())
        assertEquals(0, fixture.store.saveCount)
    }

    // --- forgetting the pair (R50) ----------------------------------------

    @Test
    fun `forgetting the pair removes the record and stops every wait`() {
        val fixture = PairingClientFixture().bondAndConnect()

        fixture.client.forgetPair()

        assertNull(fixture.store.load())
        assertFalse(fixture.client.isIdentityConfirmed)
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)
        assertTrue(fixture.client.onTick(nowMillis = 60_000).isEmpty(), "ничего не начинается само")
    }

    @Test
    fun `forget pair on a live link sends nothing and nothing starts by itself`() {
        val fixture = PairingClientFixture().bondAndConnect()
        fixture.live(nowMillis = 20)

        fixture.client.forgetPair()

        assertTrue(fixture.live(nowMillis = 30).isEmpty())
        assertTrue(fixture.client.onTick(nowMillis = 10_000).isEmpty())
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)
    }

    // --- link loss --------------------------------------------------------

    @Test
    fun `a lost link returns to idle but a diagnosis stays readable`() {
        val connected = PairingClientFixture().bondAndConnect()
        connected.client.onLinkLost()
        assertEquals(CompanionPairingState.Idle, connected.client.state.value)
        assertFalse(connected.client.isIdentityConfirmed)

        val stranger = PairingClientFixture()
        stranger.preloadRecord(deviceIdPrimary = hexToBytes("99aabbccddeeff00"))
        stranger.bondAndConnect()
        stranger.client.onLinkLost()
        assertIs<CompanionPairingState.IdentityMismatch>(stranger.client.state.value)
    }

    // --- Retry: the way out of every diagnosis (R50, INV-5) --------------

    @Test
    fun `retry drops a live link only for a diagnosis that lives in the identity exchange`() {
        val stranger = CompanionPairingState.IdentityMismatch(PairingClientFixture().primary.peer())
        assertEquals(RetryAction.ReopenLink, retryAction(live = true, state = stranger))
        assertEquals(RetryAction.ReopenLink, retryAction(live = false, state = stranger))
        assertEquals(
            RetryAction.ReopenLink,
            retryAction(live = true, state = CompanionPairingState.NoResponse(stranger.peer)),
        )
        assertEquals(RetryAction.ReopenLink, retryAction(live = true, state = CompanionPairingState.VersionMismatch))
        assertEquals(
            RetryAction.KeepLink,
            retryAction(live = true, state = CompanionPairingState.Searching(startedAtMillis = 0)),
        )
        assertEquals(
            RetryAction.KeepLink,
            retryAction(live = true, state = CompanionPairingState.Connected(stranger.peer)),
        )
        // The data state has its own action: the pair is fine, only the `CCCD` is not.
        assertEquals(
            RetryAction.KeepLink,
            retryAction(live = true, state = CompanionPairingState.LinkUpNoData(stranger.peer, code = 133)),
        )
    }

    private fun telemetryFrame(): Frame = Frame(
        seq = 1,
        payload = TelemetryPayload(
            speedCentimetersPerSecond = 100,
            distanceMeters = 10,
            elapsedSeconds = 1,
            sampledAtMillis = 1,
            batteryPercent = 50,
            gpsFix = TelemetryPayload.GPS_FIX_3D,
            gpsStale = false,
            rideRunning = true,
        ),
    )

    private fun commandFrame(): Frame = Frame(
        seq = 2,
        payload = MediaCommandPayload(command = 1, commandId = 1),
    )
}
