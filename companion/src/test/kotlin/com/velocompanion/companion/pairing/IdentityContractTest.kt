package com.velocompanion.companion.pairing

import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * The bytes of the identity exchange (ADR-006): the two payload shapes, the
 * status codes and the pure verdicts.
 *
 * Both ends of the pair read these bytes with the same file, so this test is the
 * place where "the client and the server agree" is proved without two phones.
 */
class IdentityContractTest {

    // --- `ANNOUNCE`: what the client says about itself ---------------------

    @Test
    fun `an announcement carries the name, the device id and the schema major`() {
        val deviceId = hexToBytes("1112131415161718")

        val bytes = AnnouncePayload.encode(name = "Pixel 9", deviceId = deviceId, schemaMajor = 2)
        val decoded = requireNotNull(AnnouncePayload.decode(bytes))

        assertEquals("Pixel 9", decoded.name)
        assertContentEquals(deviceId, decoded.deviceId)
        assertEquals(2, decoded.schemaMajor)
        assertEquals(AnnouncePayload.sizeFor(nameBytes = "Pixel 9".length), bytes.size)
    }

    @Test
    fun `a long name is cut to whole characters inside twenty bytes`() {
        // Nine Cyrillic letters are 18 bytes, the tenth would make 20 and the
        // eleventh 22: the cut has to land on a character, not inside one.
        val bytes = AnnouncePayload.encode(
            name = "АААААААААААА",
            deviceId = hexToBytes("1112131415161718"),
            schemaMajor = 2,
        )

        val decoded = requireNotNull(AnnouncePayload.decode(bytes))
        assertEquals("АААААААААА", decoded.name)
        assertEquals(20, decoded.name.toByteArray(Charsets.UTF_8).size)
    }

    @Test
    fun `the 0_3_4 name-only announce is not an identity and decodes to null`() {
        // A build before this change wrote `[len][name]` and nothing else.
        val legacy = byteArrayOf(7) + "Pixel 9".toByteArray(Charsets.UTF_8)

        assertNull(AnnouncePayload.decode(legacy))
    }

    @Test
    fun `a short, empty or oversized announcement decodes to null`() {
        assertNull(AnnouncePayload.decode(ByteArray(0)))
        assertNull(AnnouncePayload.decode(byteArrayOf(0) + ByteArray(9)))
        assertNull(
            AnnouncePayload.decode(
                AnnouncePayload.encode("Pixel 9", hexToBytes("1112131415161718"), 2).dropLast(1).toByteArray(),
            ),
        )
        // A declared length above the cap is refused before the bytes are read.
        assertNull(AnnouncePayload.decode(byteArrayOf(30) + ByteArray(30 + 9)))
    }

    // --- `IDENTITY`: what the server answers ------------------------------

    @Test
    fun `an identity value is ten bytes of device id, status and schema major`() {
        val deviceId = hexToBytes("0102030405060708")

        val bytes = IdentityPayload.encode(deviceId = deviceId, status = IdentityStatus.OK, schemaMajor = 2)
        val decoded = requireNotNull(IdentityPayload.decode(bytes))

        assertEquals(IdentityPayload.BYTES, bytes.size)
        assertContentEquals(deviceId, decoded.deviceId)
        assertEquals(IdentityStatus.OK, decoded.status)
        assertEquals(2, decoded.schemaMajor)
    }

    @Test
    fun `an identity value of the wrong size is not an answer`() {
        assertNull(IdentityPayload.decode(null))
        assertNull(IdentityPayload.decode(ByteArray(9)))
        assertNull(IdentityPayload.decode(ByteArray(11)))
    }

    // --- the server's verdict on an announcement --------------------------

    @Test
    fun `a matching announcement is status zero`() {
        val record = record()

        val status = statusForAnnouncement(
            announcement = announcement(),
            record = record,
            address = record.peerAddress,
            bonded = true,
        )

        assertEquals(IdentityStatus.OK, status)
    }

    @Test
    fun `a foreign device id or address is status five and never zero`() {
        val record = record(deviceIdCompanion = hexToBytes("99aabbccddeeff00"))

        assertEquals(
            IdentityStatus.PEER_IDENTITY_MISMATCH,
            statusForAnnouncement(announcement(), record, record.peerAddress, bonded = true),
        )
        assertEquals(
            IdentityStatus.PEER_IDENTITY_MISMATCH,
            statusForAnnouncement(announcement(), record(), address = "AA:BB:CC:DD:EE:99", bonded = true),
        )
    }

    @Test
    fun `another schema major is status four`() {
        val status = statusForAnnouncement(
            announcement = announcement(schemaMajor = 3),
            record = null,
            address = "AA:BB:CC:DD:EE:01",
            bonded = true,
        )

        assertEquals(IdentityStatus.VERSION_MISMATCH, status)
    }

    @Test
    fun `without a record the bond decides between zero and pending`() {
        assertEquals(
            IdentityStatus.PENDING,
            statusForAnnouncement(announcement(), record = null, address = "AA:BB:CC:DD:EE:01", bonded = false),
        )
        assertEquals(
            IdentityStatus.OK,
            statusForAnnouncement(announcement(), record = null, address = "AA:BB:CC:DD:EE:01", bonded = true),
        )
    }

    // --- the client's verdict on an identity value ------------------------

    @Test
    fun `an ok answer that names the recorded primary is ok`() {
        val verdict = verdictForIdentity(
            value = IdentityValue(record().deviceIdPrimary, IdentityStatus.OK, 2),
            record = record(),
        )

        assertEquals(IdentityVerdict.Ok, verdict)
    }

    @Test
    fun `an ok answer that names another primary is a stranger`() {
        val verdict = verdictForIdentity(
            value = IdentityValue(hexToBytes("99aabbccddeeff00"), IdentityStatus.OK, 2),
            record = record(),
        )

        assertEquals(IdentityVerdict.PeerMismatch, verdict)
    }

    @Test
    fun `the statuses four and five and another schema major are named verdicts`() {
        assertEquals(
            IdentityVerdict.PeerMismatch,
            verdictForIdentity(IdentityValue(record().deviceIdPrimary, IdentityStatus.PEER_IDENTITY_MISMATCH, 2), record()),
        )
        assertEquals(
            IdentityVerdict.VersionMismatch,
            verdictForIdentity(IdentityValue(record().deviceIdPrimary, IdentityStatus.VERSION_MISMATCH, 2), record()),
        )
        assertEquals(
            IdentityVerdict.VersionMismatch,
            verdictForIdentity(IdentityValue(record().deviceIdPrimary, IdentityStatus.OK, 3), record()),
        )
    }

    @Test
    fun `no answer and a pending status are pending, not a diagnosis`() {
        assertEquals(IdentityVerdict.Pending, verdictForIdentity(value = null, record = record()))
        assertEquals(
            IdentityVerdict.Pending,
            verdictForIdentity(IdentityValue(record().deviceIdPrimary, IdentityStatus.PENDING, 2), record()),
        )
        // An unknown status is read as "not decided yet", never as a pair.
        assertEquals(
            IdentityVerdict.Pending,
            verdictForIdentity(IdentityValue(record().deviceIdPrimary, status = 42, schemaMajor = 2), record()),
        )
    }

    @Test
    fun `the first pairing has no record and is judged by the answer alone`() {
        val verdict = verdictForIdentity(
            value = IdentityValue(hexToBytes("0102030405060708"), IdentityStatus.OK, 2),
            record = null,
        )

        assertEquals(IdentityVerdict.Ok, verdict)
    }

    private fun announcement(
        deviceId: ByteArray = hexToBytes("1112131415161718"),
        schemaMajor: Int = 2,
    ): PeerAnnouncement = PeerAnnouncement(name = "Pixel 9", deviceId = deviceId, schemaMajor = schemaMajor)

    private fun record(
        deviceIdPrimary: ByteArray = hexToBytes("0102030405060708"),
        deviceIdCompanion: ByteArray = hexToBytes("1112131415161718"),
        address: String = "AA:BB:CC:DD:EE:01",
    ): PairingRecord = PairingRecord(
        deviceIdPrimary = deviceIdPrimary,
        deviceIdCompanion = deviceIdCompanion,
        peerAddress = address,
        pairedAtMillis = 1_000L,
    )
}
