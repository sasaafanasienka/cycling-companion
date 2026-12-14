package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.HelloRateLimiter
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
 * and the two frames the model answers to (`hello` and `ack`) are built by the
 * fake primary from the same constants `:protocol` publishes.
 */
class PairingClientTest {

    // --- `hello` and the search window ------------------------------------

    @Test
    fun `link live sends a nineteen byte hello of schema v2 with the companion role`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        val frame = fixture.live()
        val hello = assertIs<HelloPayload>(frame.payload)

        assertEquals(19, FrameCodec.encode(frame).size)
        assertEquals(Version.V2_0, hello.protoMin)
        assertEquals(Version.V2_0, hello.protoMax)
        assertEquals(Role.COMPANION, hello.role)
        assertContentEquals(fixture.primary.companionId, hello.deviceId)
    }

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
    }

    @Test
    fun `a phone bonded by hand in the android settings is not asked to pair again`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)

        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)
        assertTrue(fixture.store.saveCount == 0, "запись появляется только после ack(ok)")
    }

    @Test
    fun `bonding shows the waiting state and bonded moves on`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)

        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDING)
        assertEquals(CompanionPairingState.WaitingForBond(fixture.primary.peer()), fixture.client.state.value)

        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDED)
        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)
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

    // --- identity ---------------------------------------------------------

    @Test
    fun `another ble address than the recorded one is a stranger before any frame`() {
        val fixture = PairingClientFixture()
        fixture.preloadRecord()
        val stranger = PairingClientFixture(store = fixture.store, primary = fixture.primary)

        stranger.searching().found(address = "AA:BB:CC:DD:EE:99", bonded = true)

        val state = assertIs<CompanionPairingState.IdentityMismatch>(stranger.client.state.value)
        assertEquals("AA:BB:CC:DD:EE:99", state.peer.address)
        assertEquals(0, fixture.store.saveCount, "запись не перезаписана")
    }

    @Test
    fun `a hello from a foreign device id is refused with ack five and keeps the record`() {
        val fixture = PairingClientFixture()
        val record = fixture.preloadRecord()
        fixture.searching().found(bonded = true)
        fixture.live()

        val answers = fixture.client.onFrame(
            fixture.primary.hello(deviceId = hexToBytes("99aabbccddeeff00")),
            nowMillis = 10,
        )

        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.PEER_IDENTITY_MISMATCH, ack.status)
        assertEquals(CompanionPairingState.IdentityMismatch(fixture.primary.peer()), fixture.client.state.value)
        assertEquals(record, fixture.store.record, "пара цела")
        assertEquals(0, fixture.store.saveCount)
        assertFalse(fixture.client.isIdentityConfirmed)
    }

    @Test
    fun `an ack without peer identity is a stranger and the record stays`() {
        val fixture = PairingClientFixture()
        val record = fixture.preloadRecord()
        fixture.searching().found(bonded = true)
        val hello = fixture.live()

        fixture.client.onFrame(
            fixture.primary.ack(hello.seq, AckStatus.PEER_IDENTITY_MISMATCH),
            nowMillis = 10,
        )

        assertEquals(CompanionPairingState.IdentityMismatch(fixture.primary.peer()), fixture.client.state.value)
        assertEquals(record, fixture.store.record)
        assertFalse(fixture.client.isIdentityConfirmed)
    }

    // --- versions ---------------------------------------------------------

    @Test
    fun `a hello with an unsupported schema major says versions are incompatible`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.live()

        val answers = fixture.client.onFrame(
            fixture.primary.hello(protoMin = Version.V1_0, protoMax = Version.V1_0),
            nowMillis = 10,
        )

        val ack = assertIs<AckPayload>(answers.single().payload)
        assertEquals(AckStatus.VERSION_MISMATCH, ack.status)
        assertEquals(CompanionPairingState.VersionMismatch, fixture.client.state.value)
        assertEquals(0, fixture.store.saveCount)
    }

    @Test
    fun `an ack with version mismatch is an explicit state`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live()

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.VERSION_MISMATCH), nowMillis = 10)

        assertEquals(CompanionPairingState.VersionMismatch, fixture.client.state.value)
    }

    // --- connected and the record ----------------------------------------

    @Test
    fun `ack ok for our hello connects and records the pair from real facts`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live()
        fixture.client.onFrame(fixture.primary.hello(), nowMillis = 10)

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 20)

        val record = requireNotNull(fixture.store.load())
        assertContentEquals(fixture.primary.primaryId, record.deviceIdPrimary)
        assertContentEquals(fixture.primary.companionId, record.deviceIdCompanion)
        assertEquals(fixture.primary.address, record.peerAddress)
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
        assertTrue(fixture.client.isIdentityConfirmed)
    }

    @Test
    fun `an ack for another frame opens nothing`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live()

        fixture.client.onFrame(fixture.primary.ack(hello.seq + 1, AckStatus.OK), nowMillis = 10)

        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)
        assertNull(fixture.store.load())
        assertFalse(fixture.client.isIdentityConfirmed)
    }

    @Test
    fun `an existing record is never replaced by a second pairing`() {
        val fixture = PairingClientFixture()
        val record = fixture.preloadRecord()
        fixture.searching().found(address = "AA:BB:CC:DD:EE:99", bonded = true)
        val hello = fixture.live()
        fixture.client.onFrame(fixture.primary.hello(deviceId = record.deviceIdPrimary), nowMillis = 10)

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 20)

        assertEquals(record, fixture.store.record, "чужая пара не перезаписывает запись")
        assertEquals(0, fixture.store.saveCount)
        assertEquals(CompanionPairingState.IdentityMismatch(fixture.primary.peer(address = "AA:BB:CC:DD:EE:99")), fixture.client.state.value)
    }

    @Test
    fun `a recorded pair is not rewritten when the same phones connect again`() {
        val fixture = PairingClientFixture()
        fixture.preloadRecord()
        fixture.searching().found(bonded = true)
        val hello = fixture.live()
        fixture.client.onFrame(fixture.primary.hello(), nowMillis = 10)

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 20)

        assertEquals(0, fixture.store.saveCount, "существующая пара не переписывается")
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `forgetting the pair removes the record and stops every wait`() {
        val fixture = PairingClientFixture()
        fixture.preloadRecord()

        fixture.client.forgetPair()

        assertNull(fixture.store.load())
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)
        assertFalse(fixture.client.isLinkLive, "линк закрыт: подписки больше нет")
        assertNull(fixture.client.handshakeSeconds(nowMillis = 10_000))
    }

    @Test
    fun `forget pair on a live link sends nothing and nothing starts by itself`() {
        val fixture = PairingClientFixture().bondAndConnect()
        assertTrue(fixture.client.isIdentityConfirmed)
        val hellosBefore = fixture.client.helloSendCount

        fixture.client.forgetPair()

        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)
        assertEquals(hellosBefore, fixture.client.helloSendCount, "после «забыть пару» hello не уходит")
        assertFalse(fixture.client.isIdentityConfirmed)
        // Ten seconds later: no deadline, no repeat, no new handshake — the next
        // cycle starts only when the rider taps «Подключиться».
        assertTrue(fixture.client.onTick(nowMillis = 10_000).isEmpty(), "дедлайн отменён")
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)
        fixture.client.onLinkLost()
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)
        assertEquals(hellosBefore, fixture.client.helloSendCount)
    }

    @Test
    fun `a forgotten pair is recorded again from the next connect`() {
        val fixture = PairingClientFixture().bondAndConnect()
        fixture.client.forgetPair()
        assertEquals(CompanionPairingState.Idle, fixture.client.state.value)

        // The rider taps Connect again: a new link, a new search window.
        fixture.searching(nowMillis = 100).found(bonded = true, nowMillis = 200)
        val hello = fixture.live(nowMillis = 300)

        fixture.client.onFrame(fixture.primary.hello(), nowMillis = 310)
        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 320)

        val record = requireNotNull(fixture.store.load())
        assertEquals(fixture.primary.address, record.peerAddress)
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
    }

    // --- the bond is the second handshake trigger (R43) -------------------

    @Test
    fun `a bond before the subscription arms the handshake and live sends the one hello`() {
        // The real order on two phones: GATT is up, the OS bonds, the subscription
        // only then succeeds. Without the bond trigger the deadline and the send
        // had nothing to start them.
        val fixture = PairingClientFixture().searching().found(bonded = false)

        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDED)
        assertTrue(fixture.client.onBondReady(nowMillis = 1_000).isEmpty(), "подписки ещё нет — нечего слать")
        assertEquals(0L, fixture.client.handshakeSeconds(nowMillis = 1_000), "ожидание уже идёт")

        val hello = fixture.client.onLinkLive(nowMillis = 1_200).single()

        assertIs<HelloPayload>(hello.payload)
        assertEquals(1, fixture.client.helloSendCount, "ровно один hello на попытку")
        assertEquals(0L, fixture.client.handshakeSeconds(nowMillis = 1_400), "дедлайн считается от отправки")
    }

    @Test
    fun `a bond after the live link sends no second hello`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)
        fixture.live(nowMillis = 0)
        assertEquals(1, fixture.client.helloSendCount)

        // `Live` and `BOND_BONDED` arrive in either order; the second one is a no-op.
        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDED)
        assertTrue(fixture.client.onBondReady(nowMillis = 100).isEmpty())
        assertEquals(1, fixture.client.helloSendCount, "повтор идёт только через лимитер")
    }

    @Test
    fun `a live link that arrived before the peer starts the handshake when the peer is found`() {
        val fixture = PairingClientFixture().searching()

        assertTrue(fixture.client.onLinkLive(nowMillis = 0).isEmpty(), "peer ещё не известен")

        fixture.found(bonded = true, nowMillis = 100)

        assertEquals(1, fixture.client.helloSendCount, "найденный peer при уже живом линке шлёт hello")
        assertEquals(0L, fixture.client.handshakeSeconds(nowMillis = 100))
    }

    @Test
    fun `a bond that never becomes a live link reports no response six seconds later`() {
        val fixture = PairingClientFixture().searching().found(bonded = false)
        fixture.client.onBondChanged(fixture.primary.address, PeerBond.BONDED)
        fixture.client.onBondReady(nowMillis = 1_000)

        assertTrue(fixture.client.onTick(nowMillis = 6_999).isEmpty(), "до шести секунд ждём")
        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)

        assertTrue(fixture.client.onTick(nowMillis = 7_000).isEmpty())
        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
        assertNull(fixture.client.handshakeSeconds(nowMillis = 7_500), "в ошибке прогресса нет")
    }

    @Test
    fun `the diagnostics count the hellos that really went out`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        assertEquals(0, fixture.client.helloSendCount)

        fixture.live(nowMillis = 0)
        assertEquals(1, fixture.client.helloSendCount)

        fixture.client.onTick(nowMillis = 5_000)
        assertEquals(2, fixture.client.helloSendCount, "один повтор через лимитер")
        fixture.client.onTick(nowMillis = 5_100)
        assertEquals(2, fixture.client.helloSendCount, "второго повтора нет")
    }

    // --- the handshake deadline (R43) -------------------------------------

    @Test
    fun `an unanswered handshake repeats hello once and then reports no response`() {
        // The same numbers the device ships with: six seconds, one repeat at five.
        val fixture = PairingClientFixture()
        fixture.searching().found(bonded = true)
        fixture.live(nowMillis = 0)

        assertTrue(fixture.client.onTick(nowMillis = 4_999).isEmpty(), "до пяти секунд повтора нет")
        val repeat = fixture.client.onTick(nowMillis = 5_000)
        assertEquals(1, repeat.size, "один повтор hello")
        assertIs<HelloPayload>(repeat.single().payload)
        assertTrue(fixture.client.onTick(nowMillis = 5_500).isEmpty(), "второго повтора нет")
        assertTrue(fixture.client.onTick(nowMillis = 6_000).isEmpty(), "в срок ответа нет — кадров не шлём")
        assertEquals(
            CompanionPairingState.NoResponse(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }

    @Test
    fun `the repeat goes through the protocol hello limiter`() {
        // A limiter that has not opened yet refuses the repeat; the deadline still fires.
        val fixture = PairingClientFixture(hellos = HelloRateLimiter(windowMillis = 60_000))
        fixture.searching().found(bonded = true)
        fixture.live(nowMillis = 0)

        assertTrue(fixture.client.onTick(nowMillis = 5_000).isEmpty(), "лимитер запрещает второй hello")
        assertTrue(fixture.client.onTick(nowMillis = 6_000).isEmpty())
        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `an ack before the deadline cancels the handshake clock`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live(nowMillis = 0)
        fixture.client.onFrame(fixture.primary.hello(), nowMillis = 50)

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 100)

        assertTrue(fixture.client.onTick(nowMillis = 5_000).isEmpty(), "рукопожатие завершено")
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `a hello after a forgotten pair restarts the handshake without a restart`() {
        // The primary forgot the pair and opened a new handshake; this side already
        // sits in a diagnosis, so it answers in kind instead of waiting forever.
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.live(nowMillis = 0)
        fixture.client.onTick(nowMillis = 6_000)
        assertIs<CompanionPairingState.NoResponse>(fixture.client.state.value)

        val answers = fixture.client.onFrame(fixture.primary.hello(), nowMillis = 7_000)

        val sent = answers.single()
        val hello = assertIs<HelloPayload>(sent.payload)
        assertEquals(Role.COMPANION, hello.role)
        fixture.client.onFrame(fixture.primary.ack(sent.seq, AckStatus.OK), nowMillis = 7_100)
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `an ack that arrives before the primary's hello opens the link when it does`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live(nowMillis = 0)

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 100)
        fixture.client.onFrame(fixture.primary.hello(), nowMillis = 200)

        assertEquals(CompanionPairingState.Connected(fixture.primary.peer()), fixture.client.state.value)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertEquals(fixture.primary.address, requireNotNull(fixture.store.load()).peerAddress)
    }

    @Test
    fun `an ack that arrives before the primary's hello opens nothing and ends in no response`() {
        // The primary's `hello` is what carries its `deviceId`, so an `ack` alone
        // cannot become a record. Instead of a silent wait the clock reports it.
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live(nowMillis = 0)

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.OK), nowMillis = 100)

        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)
        assertNull(fixture.store.load(), "без deviceId primary запись не выдумывается")
        assertFalse(fixture.client.isIdentityConfirmed)
        fixture.client.onTick(nowMillis = 6_000)
        assertEquals(CompanionPairingState.NoResponse(fixture.primary.peer()), fixture.client.state.value)
    }

    // --- Retry: the way out of every diagnosis (R50, INV-5) --------------

    @Test
    fun `retry drops a live link only for a diagnosis that lives in the handshake`() {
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
        assertEquals(RetryAction.KeepLink, retryAction(live = true, state = CompanionPairingState.Connected(stranger.peer)))
    }

    // --- link loss and the data gate --------------------------------------

    @Test
    fun `a lost link returns to idle but a diagnosis stays readable`() {
        val connected = PairingClientFixture().bondAndConnect()
        connected.client.onLinkLost()
        assertEquals(CompanionPairingState.Idle, connected.client.state.value)
        assertFalse(connected.client.isIdentityConfirmed)

        val stranger = PairingClientFixture()
        stranger.preloadRecord()
        stranger.searching().found(address = "AA:BB:CC:DD:EE:99", bonded = true)
        stranger.client.onLinkLost()
        assertIs<CompanionPairingState.IdentityMismatch>(stranger.client.state.value)
    }

    @Test
    fun `ride data is gated by identity while control frames always pass`() {
        val fixture = PairingClientFixture()
        val telemetry = Frame(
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
        val command = Frame(
            seq = 2,
            payload = MediaCommandPayload(command = 1, commandId = 1),
        )

        assertFalse(fixture.client.allowsOutbound(telemetry), "данные не уходят до проверки")
        assertTrue(fixture.client.allowsOutbound(command), "команда проходит всегда")

        val connected = PairingClientFixture().bondAndConnect()
        assertTrue(connected.client.allowsOutbound(telemetry), "после ack(ok) поток открыт")
    }

    @Test
    fun `a hello of a companion role is not an identity of the primary`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        fixture.live()

        val answers = fixture.client.onFrame(
            fixture.primary.hello(role = Role.COMPANION),
            nowMillis = 10,
        )

        assertTrue(answers.isEmpty())
        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)
    }

    @Test
    fun `an unknown ack status keeps the gate closed without inventing a state`() {
        val fixture = PairingClientFixture().searching().found(bonded = true)
        val hello = fixture.live()

        fixture.client.onFrame(fixture.primary.ack(hello.seq, AckStatus.NOT_READY), nowMillis = 10)

        assertFalse(fixture.client.isIdentityConfirmed)
        assertEquals(CompanionPairingState.Bonded(fixture.primary.peer()), fixture.client.state.value)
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
}
