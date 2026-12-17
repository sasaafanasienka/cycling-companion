package com.velocompanion.primary.pairing

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.HelloRateLimiter
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.Role

/**
 * Fakes of the pairing flow for the JVM tests: the store in memory, a fixed peer
 * and the announcement the companion would write.
 *
 * None of them touches Android — that is the point: the whole identity gate is
 * verified without an emulator (ADR-014).
 */

internal fun hexToBytes(text: String): ByteArray {
    require(text.length % 2 == 0) { "hex has odd length: $text" }
    return ByteArray(text.length / 2) { index ->
        text.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

internal fun bytesToHex(bytes: ByteArray): String {
    val digits = "0123456789abcdef"
    return buildString(bytes.size * 2) {
        bytes.forEach { byte ->
            val value = byte.toInt() and 0xFF
            append(digits[value ushr 4]).append(digits[value and 0x0F])
        }
    }
}

/** Pair record in memory: the same as the preferences store, without a disk. */
internal class FakePairingRecordStore : PairingRecordStore {

    var record: PairingRecord? = null
        private set

    /** How many times the record was written; a mismatch must leave it at zero. */
    var saveCount: Int = 0
        private set

    override fun load(): PairingRecord? = record

    override fun save(record: PairingRecord) {
        this.record = record
        saveCount++
    }

    override fun clear() {
        record = null
    }

    /** A record that existed before the app started ("paired before"). */
    fun preload(record: PairingRecord) {
        this.record = record
    }
}

/**
 * One side of the link under test: the `primary` coordinator plus the peer that
 * the GATT layer would report.
 */
internal class PairingFixture(
    val primaryId: ByteArray = hexToBytes("0102030405060708"),
    val companionId: ByteArray = hexToBytes("1112131415161718"),
    val peerAddress: String = "AA:BB:CC:DD:EE:01",
    val peerName: String = "Pixel на руле",
    hellos: HelloRateLimiter = HelloRateLimiter(),
    resolveIdentityAddress: (String) -> String? = { null },
) {

    val store = FakePairingRecordStore()
    val limits = PairingLimits()
    val coordinator = PairingCoordinator(
        localDeviceId = primaryId,
        store = store,
        limits = limits,
        hellos = hellos,
        resolveIdentityAddress = resolveIdentityAddress,
    )

    fun peer(address: String = peerAddress, name: String = peerName): PairingPeer =
        PairingPeer(address = address, name = name)

    /** What the companion writes into `ANNOUNCE`. */
    fun announcement(
        deviceId: ByteArray = companionId,
        name: String = peerName,
        schemaMajor: Int = IDENTITY_SCHEMA_MAJOR,
    ): PeerAnnouncement = PeerAnnouncement(name = name, deviceId = deviceId, schemaMajor = schemaMajor)

    /** `hello` as the companion may still send it for schema negotiation. */
    fun companionHello(
        deviceId: ByteArray = companionId,
        seq: Int = 30,
        role: Role = Role.COMPANION,
        protoMin: Version = Version.V2_0,
        protoMax: Version = Version.V2_0,
    ): Frame = Frame(
        seq = seq,
        payload = HelloPayload(
            protoMin = protoMin,
            protoMax = protoMax,
            role = role,
            caps = 0,
            deviceId = deviceId,
            appVersion = 1,
        ),
    )

    /** The companion connected over GATT; `bonded` mirrors the OS state. */
    fun connect(address: String = peerAddress, bonded: Boolean = false, nowMillis: Long = 0L) {
        coordinator.onPeerConnected(peer(address = address), bonded = bonded, nowMillis = nowMillis)
    }

    /** The rider tapped Pair and the OS reported the bond afterwards. */
    fun bond(nowMillis: Long = 0L): IdentityValue {
        coordinator.onBondRequested()
        coordinator.onBondChanged(peerAddress, PeerBond.BONDED)
        return coordinator.onPeerBond(bonded = true, nowMillis = nowMillis)
    }

    /** The peer writes its `deviceId` and `primary` serves the answer. */
    fun announce(
        deviceId: ByteArray = companionId,
        schemaMajor: Int = IDENTITY_SCHEMA_MAJOR,
        address: String = peerAddress,
        nowMillis: Long = 0L,
    ): IdentityValue = coordinator.onPeerAnnounce(
        announcement = announcement(deviceId = deviceId, schemaMajor = schemaMajor),
        address = address,
        nowMillis = nowMillis,
    )

    /** A record that existed before this run. */
    fun preloadRecord(
        deviceIdCompanion: ByteArray = companionId,
        address: String = peerAddress,
        pairedAtMillis: Long = 1_000L,
    ): PairingRecord = PairingRecord(
        deviceIdPrimary = primaryId,
        deviceIdCompanion = deviceIdCompanion,
        peerAddress = address,
        pairedAtMillis = pairedAtMillis,
    ).also { store.preload(it) }
}
