package com.velocompanion.companion.platform

import com.velocompanion.companion.pairing.PairingRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The pair record as bytes on disk (INV-6, ADR-006).
 *
 * What matters here is not that the object round-trips but that preferences hold
 * nothing but facts: two `deviceId`s, the peer address, the pairing time and the
 * record's own schema version. A long-lived key would show up as an extra entry —
 * which is exactly what a real device file would then contain.
 */
class AndroidPairingRecordStoreTest {

    private val prefs = FakeSharedPreferences()
    private val store = AndroidPairingRecordStore(prefs)

    private val primary = ByteArray(8) { (0x10 + it).toByte() }
    private val companion = ByteArray(8) { (0x20 + it).toByte() }

    @Test
    fun `a saved record stores facts only and nothing that looks like a key`() {
        store.save(
            PairingRecord(
                deviceIdPrimary = primary,
                deviceIdCompanion = companion,
                peerAddress = "AA:BB:CC:DD:EE:01",
                pairedAtMillis = 1_700_000_000_000L,
            ),
        )

        val keys = prefs.values.keys.toSet()
        assertEquals(
            setOf(
                "device_id_primary",
                "device_id_companion",
                "peer_address",
                "paired_at",
                "schema_version",
            ),
            keys,
        )
        val offending = keys.filter { key ->
            listOf("key", "secret", "proof", "session", "nonce", "tag").any { it in key.lowercase() }
        }
        assertTrue(offending.isEmpty(), "в записи пары нечего оберегать ключом: $offending")
        assertEquals("AA:BB:CC:DD:EE:01", prefs.values["peer_address"])
        assertEquals(1_700_000_000_000L, prefs.values["paired_at"])
        assertEquals(PairingRecord.SCHEMA_VERSION, prefs.values["schema_version"])
    }

    @Test
    fun `a saved record loads back with both identities and the address`() {
        store.save(
            PairingRecord(
                deviceIdPrimary = primary,
                deviceIdCompanion = companion,
                peerAddress = "AA:BB:CC:DD:EE:01",
                pairedAtMillis = 42L,
            ),
        )

        val record = requireNotNull(store.load())
        assertEquals(primary.toList(), record.deviceIdPrimary.toList())
        assertEquals(companion.toList(), record.deviceIdCompanion.toList())
        assertEquals("AA:BB:CC:DD:EE:01", record.peerAddress)
        assertEquals(42L, record.pairedAtMillis)
        assertTrue(record.matchesAddress("aa:bb:cc:dd:ee:01"), "сравнение адреса без учёта регистра")
    }

    @Test
    fun `a record of the retired pin ceremony reads as not paired`() {
        prefs.values["schema_version"] = 1
        prefs.values["device_id_primary"] = "AAAA"
        prefs.values["device_id_companion"] = "BBBB"
        prefs.values["peer_address"] = "AA:BB:CC:DD:EE:01"

        assertNull(store.load(), "старая запись не притворяется парой")
    }

    @Test
    fun `forgetting the pair removes every entry`() {
        store.save(
            PairingRecord(
                deviceIdPrimary = primary,
                deviceIdCompanion = companion,
                peerAddress = "AA:BB:CC:DD:EE:01",
                pairedAtMillis = 42L,
            ),
        )

        store.clear()

        assertTrue(prefs.values.isEmpty())
        assertNull(store.load())
    }

    @Test
    fun `a malformed identifier is not a record`() {
        store.save(
            PairingRecord(
                deviceIdPrimary = primary,
                deviceIdCompanion = companion,
                peerAddress = "AA:BB:CC:DD:EE:01",
                pairedAtMillis = 42L,
            ),
        )
        prefs.values["device_id_primary"] = "not base64!"

        assertNull(store.load())
    }
}
