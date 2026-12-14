package com.velocompanion.companion.pairing

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.HelloRateLimiter
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.Role

/**
 * Fakes of the bond-only pairing flow for the JVM tests: the record store in
 * memory and a "primary" that builds the two frames the client ever answers to.
 *
 * None of them touches Android: the search window, the identity check and the
 * data gate are verified without an emulator (ADR-014). There is no PIN, no key
 * and no proof here, because there is none in the model.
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

    /** How many times the record was written; a stranger must leave it at zero. */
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
 * The primary phone as the client sees it: a peer on the link and the two frames
 * that matter — `hello` with an identity and an `ack` for a given `seq`.
 */
internal class FakePrimarySide(
    val primaryId: ByteArray = hexToBytes("0102030405060708"),
    val companionId: ByteArray = hexToBytes("1112131415161718"),
    val address: String = "AA:BB:CC:DD:EE:01",
    val name: String = "Pixel 9",
) {

    fun peer(address: String = this.address, name: String = this.name): PairingPeer =
        PairingPeer(address = address, name = name)

    fun hello(
        deviceId: ByteArray = primaryId,
        seq: Int = 41,
        protoMin: Version = Version.V2_0,
        protoMax: Version = Version.V2_0,
        role: Role = Role.PRIMARY,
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

    fun ack(ackedSeq: Int, status: Int, seq: Int = 42): Frame = Frame(
        seq = seq,
        payload = AckPayload(ackedSeq = ackedSeq, status = status),
    )
}

/** One side of the link under test: the client, the store and the fake primary. */
internal class PairingClientFixture(
    val store: FakePairingRecordStore = FakePairingRecordStore(),
    val primary: FakePrimarySide = FakePrimarySide(),
    limits: PairingLimits = PairingLimits(),
    hellos: HelloRateLimiter = HelloRateLimiter(),
) {

    val client = PairingClient(
        localDeviceId = primary.companionId,
        store = store,
        limits = limits,
        hellos = hellos,
    )

    /** The rider tapped Connect. */
    fun searching(nowMillis: Long = 0L): PairingClientFixture {
        client.startSearch(nowMillis)
        return this
    }

    /** The GATT link to the primary is up; [bonded] mirrors the OS bond state. */
    fun found(
        address: String = primary.address,
        bonded: Boolean = false,
        nowMillis: Long = 0L,
    ): PairingClientFixture {
        client.onPeerFound(primary.peer(address = address), bonded = bonded, nowMillis = nowMillis)
        return this
    }

    /** The subscription went through: the `hello` this side sends. */
    fun live(nowMillis: Long = 0L): Frame = client.onLinkLive(nowMillis).single()

    /** Search, find and open the link in the order the graph does it. */
    fun bondAndConnect(address: String = primary.address): PairingClientFixture {
        searching()
        found(address = address, bonded = true)
        val hello = live()
        client.onFrame(primary.hello(), nowMillis = 10L)
        client.onFrame(primary.ack(hello.seq, AckStatus.OK), nowMillis = 20L)
        return this
    }

    /** A record that existed before this run. */
    fun preloadRecord(
        deviceIdPrimary: ByteArray = primary.primaryId,
        deviceIdCompanion: ByteArray = primary.companionId,
        address: String = primary.address,
        pairedAtMillis: Long = 1_000L,
    ): PairingRecord = PairingRecord(
        deviceIdPrimary = deviceIdPrimary,
        deviceIdCompanion = deviceIdCompanion,
        peerAddress = address,
        pairedAtMillis = pairedAtMillis,
    ).also { store.preload(it) }
}
