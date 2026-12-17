package com.velocompanion.primary.pairing

import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Bug 16 regression on `primary`: the record stores the companion's stable
 * public identity beside the LE RPA, and a connection from either recorded
 * address passes the identity check only with the recorded `deviceId`
 * (INV-20, ADR-006).
 */
class PeerIdentityResolutionTest {

    private val rpa = "62:AF:03:72:57:3E"
    private val identity = "50:DA:D6:C1:27:E9"

    private val bonded = listOf(
        BondedPeer(rpa, "Redmi Note 11", BondedTransport.LE),
        BondedPeer(identity, "Redmi Note 11", BondedTransport.BR_EDR),
        BondedPeer("AA:BB:CC:DD:EE:99", "Other phone", BondedTransport.BR_EDR),
    )

    @Test
    fun `a unique bonded classic identity with the same system name resolves the RPA`() {
        assertEquals(identity, identityAddressFor(rpa, "Redmi Note 11", bonded))
        assertNull(identityAddressFor(rpa, "Redmi Note 11", bonded.filter { it.transport != BondedTransport.BR_EDR }))
        assertNull(identityAddressFor(rpa, "", bonded))
    }

    @Test
    fun `pairing through the bond resolver stores the companion identity beside the RPA`() {
        val fixture = PairingFixture(
            peerAddress = rpa,
            resolveIdentityAddress = { address -> identity.takeIf { address.equals(rpa, ignoreCase = true) } },
        )
        fixture.connect(bonded = true, nowMillis = 1_000)

        val answer = fixture.announce(nowMillis = 2_000)

        assertEquals(IdentityStatus.OK, answer.status)
        val record = requireNotNull(fixture.store.load())
        assertEquals(rpa, record.peerAddress)
        assertEquals(identity, record.peerIdentityAddress)
        assertEquals(identity, record.autoConnectAddress)
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
        assertEquals(1, fixture.store.saveCount)
    }

    @Test
    fun `an announce from the stored identity address is confirmed and the record is reused`() {
        val fixture = PairingFixture(peerAddress = rpa)
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        fixture.connect(address = identity, bonded = true, nowMillis = 2_000)
        assertEquals(PairingState.CheckingIdentity(fixture.peer(address = identity)), fixture.coordinator.state.value)

        val answer = fixture.announce(address = identity, nowMillis = 2_100)

        assertEquals(IdentityStatus.OK, answer.status)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertEquals(PairingState.Connected(fixture.peer(address = identity)), fixture.coordinator.state.value)
        assertEquals(0, fixture.store.saveCount, "the existing record is reused, not rewritten")
        assertEquals(identity, requireNotNull(fixture.store.load()).peerIdentityAddress)
    }

    @Test
    fun `an announce from the old bonded RPA still confirms the same pair`() {
        val fixture = PairingFixture(peerAddress = rpa)
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        fixture.connect(address = rpa, bonded = true, nowMillis = 2_000)
        val answer = fixture.announce(address = rpa, nowMillis = 2_100)

        assertEquals(IdentityStatus.OK, answer.status)
        assertEquals(0, fixture.store.saveCount)
    }

    @Test
    fun `a raw rotated RPA resolves through the system bond to the recorded identity`() {
        val newRpa = "6A:11:22:33:44:55"
        val fixture = PairingFixture(
            peerAddress = rpa,
            resolveIdentityAddress = { address -> identity.takeIf { address.equals(newRpa, ignoreCase = true) } },
        )
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        fixture.connect(address = newRpa, bonded = true, nowMillis = 2_000)
        assertEquals(
            PairingState.CheckingIdentity(fixture.peer(address = newRpa)),
            fixture.coordinator.state.value,
        )

        val answer = fixture.announce(address = newRpa, nowMillis = 2_100)

        assertEquals(IdentityStatus.OK, answer.status)
        assertTrue(fixture.coordinator.isIdentityConfirmed)
        assertEquals(0, fixture.store.saveCount, "the existing record is reused, not rewritten")
    }

    @Test
    fun `a foreign address is refused with status five even when a classic identity is recorded`() {
        val fixture = PairingFixture(peerAddress = rpa)
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        fixture.connect(address = "AA:BB:CC:DD:EE:99", bonded = true, nowMillis = 2_000)
        assertIs<PairingState.IdentityMismatch>(fixture.coordinator.state.value)
        val answer = fixture.announce(address = "AA:BB:CC:DD:EE:99", nowMillis = 2_100)

        assertEquals(IdentityStatus.PEER_IDENTITY_MISMATCH, answer.status)
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertEquals(0, fixture.store.saveCount)
    }

    @Test
    fun `a foreign device id at the recorded identity address is refused with status five`() {
        val fixture = PairingFixture(peerAddress = rpa)
        fixture.store.preload(
            fixture.preloadRecord(address = rpa, pairedAtMillis = 1_000).withIdentityAddress(identity),
        )

        fixture.connect(address = identity, bonded = true, nowMillis = 2_000)
        val answer = fixture.announce(
            deviceId = hexToBytes("99aabbccddeeff00"),
            address = identity,
            nowMillis = 2_100,
        )

        assertEquals(IdentityStatus.PEER_IDENTITY_MISMATCH, answer.status)
        assertFalse(fixture.coordinator.isIdentityConfirmed)
        assertEquals(0, fixture.store.saveCount)
        assertContentEquals(fixture.companionId, requireNotNull(fixture.store.load()).deviceIdCompanion)
    }
}
