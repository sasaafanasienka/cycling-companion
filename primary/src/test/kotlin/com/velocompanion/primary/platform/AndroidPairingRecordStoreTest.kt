package com.velocompanion.primary.platform

import com.velocompanion.primary.notifications.FakeSharedPreferences
import com.velocompanion.primary.pairing.PairingRecord
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The `primary` pair record as bytes on disk (INV-6, ADR-006, bug 16).
 */
class AndroidPairingRecordStoreTest {

    private val prefs = FakeSharedPreferences()
    private val store = AndroidPairingRecordStore(prefs)

    private val primary = ByteArray(8) { (0x10 + it).toByte() }
    private val companion = ByteArray(8) { (0x20 + it).toByte() }

    @Test
    fun `a saved stable identity address loads back and resolves the rotated RPA`() {
        val rpa = "62:AF:03:72:57:3E"
        val identity = "50:DA:D6:C1:27:E9"
        store.save(
            PairingRecord(
                deviceIdPrimary = primary,
                deviceIdCompanion = companion,
                peerAddress = rpa,
                pairedAtMillis = 42L,
                peerIdentityAddress = identity,
            ),
        )

        assertEquals(identity, prefs.values["peer_identity_address"])
        val record = requireNotNull(store.load())
        assertEquals(identity, record.autoConnectAddress)
        assertTrue(record.matchesAddress(rpa))
        assertTrue(record.matchesAddress(identity.lowercase()))
        assertEquals(false, record.matchesAddress("AA:BB:CC:DD:EE:99"))
    }

    @Test
    fun `a schema 2 record from 0_6_0 still loads and keeps its recorded LE address`() {
        prefs.values["schema_version"] = 2
        prefs.values["device_id_primary"] = java.util.Base64.getEncoder().encodeToString(primary)
        prefs.values["device_id_companion"] = java.util.Base64.getEncoder().encodeToString(companion)
        prefs.values["peer_address"] = "62:AF:03:72:57:3E"
        prefs.values["paired_at"] = 42L

        val record = requireNotNull(store.load())
        assertEquals(PairingRecord.SCHEMA_VERSION, record.schemaVersion)
        assertEquals("62:AF:03:72:57:3E", record.peerAddress)
        assertNull(record.peerIdentityAddress)
        assertEquals("62:AF:03:72:57:3E", record.autoConnectAddress)
        assertTrue(record.matchesAddress("62:AF:03:72:57:3E"))
    }

    @Test
    fun `the retired schema 1 record still reads as not paired`() {
        prefs.values["schema_version"] = 1
        prefs.values["device_id_primary"] = "AAAA"
        prefs.values["device_id_companion"] = "BBBB"
        prefs.values["peer_address"] = "62:AF:03:72:57:3E"

        assertNull(store.load())
    }

    @Test
    fun `forgetting the pair removes the identity key too`() {
        store.save(
            PairingRecord(
                deviceIdPrimary = primary,
                deviceIdCompanion = companion,
                peerAddress = "62:AF:03:72:57:3E",
                pairedAtMillis = 42L,
                peerIdentityAddress = "50:DA:D6:C1:27:E9",
            ),
        )

        store.clear()

        assertTrue(prefs.values.isEmpty())
        assertNull(store.load())
    }
}
