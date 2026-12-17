package com.velocompanion.companion.pairing

import com.velocompanion.companion.link.PeerSelector
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Bug 16 regression: the pair record stores the peer's stable public identity
 * address beside the LE RPA seen at pairing, and a changed peer RPA resolves to
 * the same recorded peer (INV-20, ADR-006).
 *
 * The Android bond-list resolver is faked here by facts only: the RPA entry and
 * the Classic/public identity entry of the same phone in the system bond list.
 * The identity check itself stays strict: a foreign address or a foreign
 * `deviceId` is still refused.
 */
class PeerIdentityResolutionTest {

    private val rpa = "54:77:E2:22:B6:21"
    private val identity = "E4:84:D3:F2:A6:35"

    private val bonded = listOf(
        BondedPeer(rpa, "Xiaomi 12 Lite", BondedTransport.DUAL),
        BondedPeer(identity, "Xiaomi 12 Lite", BondedTransport.BR_EDR),
        BondedPeer("AA:BB:CC:DD:EE:99", "Other phone", BondedTransport.BR_EDR),
    )

    // --- the pure identity resolution policy -------------------------------

    @Test
    fun `a unique bonded classic identity with the same system name resolves the RPA`() {
        assertEquals(identity, identityAddressFor(rpa, "Xiaomi 12 Lite", bonded))
        assertEquals(identity, identityAddressFor(rpa.lowercase(), " xiaomi 12 lite ", bonded))
    }

    @Test
    fun `a link already at the bonded classic identity resolves to itself`() {
        assertEquals(identity, identityAddressFor(identity, "Xiaomi 12 Lite", bonded))
    }

    @Test
    fun `without a matching classic identity the legacy RPA stays alone`() {
        assertNull(identityAddressFor(rpa, "Xiaomi 12 Lite", bonded.filter { it.transport != BondedTransport.BR_EDR }))
        assertNull(identityAddressFor(rpa, "", bonded))
        assertNull(identityAddressFor(rpa, "Some other phone", bonded))
        assertNull(identityAddressFor(rpa, "Xiaomi 12 Lite", emptyList()))
    }

    @Test
    fun `a bonded DUAL identity is accepted when no Classic identity matches`() {
        val dualIdentity = listOf(
            BondedPeer(rpa, "Xiaomi 12 Lite", BondedTransport.LE),
            BondedPeer(identity, "Xiaomi 12 Lite", BondedTransport.DUAL),
        )

        assertEquals(identity, identityAddressFor(rpa, "Xiaomi 12 Lite", dualIdentity))
    }

    @Test
    fun `two classic identities with the same system name fail closed`() {
        val ambiguous = bonded + BondedPeer("11:22:33:44:55:66", "Xiaomi 12 Lite", BondedTransport.BR_EDR)

        assertNull(identityAddressFor(rpa, "Xiaomi 12 Lite", ambiguous))
    }

    // --- the record accepts both recorded facts only -----------------------

    @Test
    fun `a record with both addresses accepts the RPA and the identity and still rejects a foreign address`() {
        val record = record(peerAddress = rpa, peerIdentityAddress = identity)

        assertTrue(record.matchesAddress(rpa))
        assertTrue(record.matchesAddress(rpa.lowercase()))
        assertTrue(record.matchesAddress(identity))
        assertTrue(record.matchesAddress(identity.lowercase()))
        assertFalse(record.matchesAddress("AA:BB:CC:DD:EE:99"))
        assertEquals(identity, record.autoConnectAddress)
        assertEquals(listOf(rpa, identity), record.knownAddresses())
    }

    @Test
    fun `without an identity fact the record keeps the old single-address behaviour`() {
        val record = record(peerAddress = rpa)

        assertNull(record.peerIdentityAddress)
        assertEquals(rpa, record.autoConnectAddress)
        assertEquals(listOf(rpa), record.knownAddresses())
        assertTrue(record.matchesAddress(rpa))
        assertFalse(record.matchesAddress(identity))
    }

    // --- pairing persists the identity (bug 16) ----------------------------

    @Test
    fun `pairing through the bond resolver stores the stable identity beside the RPA`() {
        val fixture = PairingClientFixture(
            resolveIdentityAddress = { address -> identity.takeIf { address.equals(rpa, ignoreCase = true) } },
        )
        fixture.searching().found(address = rpa, bonded = true, nowMillis = 0)
        fixture.answerIdentity(nowMillis = 10)

        val record = requireNotNull(fixture.store.load())
        assertEquals(rpa, record.peerAddress)
        assertEquals(identity, record.peerIdentityAddress)
        assertEquals(identity, record.autoConnectAddress)
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
        assertEquals(1, fixture.store.saveCount)
    }

    @Test
    fun `a resolver returning the link address itself does not duplicate the fact`() {
        val fixture = PairingClientFixture(resolveIdentityAddress = { it })
        fixture.searching().found(address = rpa, bonded = true, nowMillis = 0)
        fixture.answerIdentity(nowMillis = 10)

        val record = requireNotNull(fixture.store.load())
        assertEquals(rpa, record.peerAddress)
        assertNull(record.peerIdentityAddress)
    }

    // --- reconnect after the RPA rotates -----------------------------------

    @Test
    fun `a reconnect at the stable identity address is accepted without rewriting the record`() {
        val fixture = PairingClientFixture()
        val record = fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity)
        fixture.store.preload(record)

        val steps = fixture.client.onPeerFound(
            fixture.primary.peer(address = identity),
            bonded = true,
            nowMillis = 100,
        )

        assertEquals(listOf(IdentityStep.WriteAnnounce), steps, "identity address is the recorded peer")
        fixture.answerIdentity(nowMillis = 200)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertEquals(
            CompanionPairingState.Connected(fixture.primary.peer(address = identity)),
            fixture.client.state.value,
        )
        assertEquals(0, fixture.store.saveCount, "the existing record is reused, not rewritten")
        assertContentEquals(fixture.primary.primaryId, requireNotNull(fixture.store.load()).deviceIdPrimary)
    }

    @Test
    fun `a reconnect at the old bonded RPA still works`() {
        val fixture = PairingClientFixture()
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        val steps = fixture.client.onPeerFound(fixture.primary.peer(address = rpa), bonded = true, nowMillis = 100)

        assertEquals(listOf(IdentityStep.WriteAnnounce), steps)
        fixture.answerIdentity(nowMillis = 200)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertEquals(0, fixture.store.saveCount)
    }

    @Test
    fun `a raw rotated RPA resolves through the system bond to the recorded identity`() {
        val newRpa = "6A:11:22:33:44:55"
        val fixture = PairingClientFixture(
            resolveIdentityAddress = { address -> identity.takeIf { address.equals(newRpa, ignoreCase = true) } },
        )
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        val steps = fixture.client.onPeerFound(fixture.primary.peer(address = newRpa), bonded = true, nowMillis = 100)

        assertEquals(listOf(IdentityStep.WriteAnnounce), steps, "new RPA resolves to the recorded identity")
        fixture.answerIdentity(nowMillis = 200)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertEquals(CompanionPairingState.Connected(fixture.primary.peer(address = newRpa)), fixture.client.state.value)
        assertEquals(0, fixture.store.saveCount)
    }

    @Test
    fun `a foreign address is still a stranger even with an identity record`() {
        val fixture = PairingClientFixture()
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        val steps = fixture.client.onPeerFound(
            fixture.primary.peer(address = "AA:BB:CC:DD:EE:99"),
            bonded = true,
            nowMillis = 100,
        )

        assertTrue(steps.isEmpty(), "a foreign address never starts the exchange")
        assertIs<CompanionPairingState.IdentityMismatch>(fixture.client.state.value)
        assertEquals(0, fixture.store.saveCount)
    }

    @Test
    fun `a foreign device id at the identity address is still refused`() {
        val fixture = PairingClientFixture()
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )
        fixture.client.onPeerFound(fixture.primary.peer(address = identity), bonded = true, nowMillis = 100)

        fixture.client.onAnnounceWritten(GATT_SUCCESS, nowMillis = 110)
        fixture.client.onIdentityRead(
            value = fixture.primary.identity(deviceId = hexToBytes("99aabbccddeeff00")),
            status = GATT_SUCCESS,
            nowMillis = 120,
        )

        assertIs<CompanionPairingState.IdentityMismatch>(fixture.client.state.value)
        assertFalse(fixture.client.isIdentityConfirmed)
        assertEquals(0, fixture.store.saveCount)
        assertEquals(IdentityVerdict.PeerMismatch, fixture.client.lastVerdict)
    }

    // --- the scan accepts either recorded address immediately --------------

    @Test
    fun `the scan accepts the stable identity at once without three-address pinning`() {
        val newRpa = "6A:11:22:33:44:55"
        val selector = PeerSelector(
            expectedAddress = rpa,
            expectedIdentityAddress = identity,
            resolveAddress = { address -> identity.takeIf { address.equals(newRpa, ignoreCase = true) } },
        )
        selector.onScanStarted(nowMillis = 0)

        assertNull(selector.scanAddress)
        assertTrue(selector.accepts(identity))
        assertEquals(identity, selector.choose(identity, nowMillis = 0))
        assertTrue(selector.accepts(rpa))
        assertTrue(selector.accepts(newRpa), "новый RPA резолвится в identity из записи")
        assertEquals(newRpa, selector.choose(newRpa, nowMillis = 0))
        assertFalse(selector.accepts("AA:BB:CC:DD:EE:99"))
    }

    private fun record(
        peerAddress: String = rpa,
        peerIdentityAddress: String? = null,
    ): PairingRecord = PairingRecord(
        deviceIdPrimary = hexToBytes("0102030405060708"),
        deviceIdCompanion = hexToBytes("1112131415161718"),
        peerAddress = peerAddress,
        pairedAtMillis = 1_000L,
        peerIdentityAddress = peerIdentityAddress,
    )
}
