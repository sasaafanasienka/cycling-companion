package com.velocompanion.companion.pairing

/**
 * Contract of the device link, shared by both ends of the pair (ADR-006).
 *
 * Only the rules and types that have to be literally identical on `primary` and
 * `companion` live here: the numbers of the search, the pair record, its store
 * and the `seq` counter. The two roles differ not in these types but in their
 * state machines, so those live in separate files and are not mirrored.
 *
 * Pairing itself is the Android system bond and nothing else (R37, R38, INV-20).
 * There is no in-app PIN, no pairing window, no attempt counter, no ECDH, no
 * PBKDF2/HKDF and no long-lived `pairingKey`: the link keys live in the
 * Bluetooth stack and the app cannot reach them (INV-6 by construction). What is
 * left is identity: the BLE identity address from the link plus `hello.deviceId`
 * against the record below.
 *
 * This file must be copied verbatim into both apps (checked by
 * `checkAppCopyParity`): a search limit counted differently on the two ends is a
 * wait that ends on one phone and not on the other.
 */

/**
 * A GATT peer as the link reports it.
 *
 * [address] is the BLE identity address from the connection — the only fact the
 * OS gives us about who connected. [name] is what the peer announced (or the
 * system device name); it is display material only and is never used for
 * identity, because a name is freely chosen by the other side.
 */
data class PairingPeer(
    val address: String,
    val name: String = "",
)

/** A number of the pairing flow. */
data class PairingLimits(
    /**
     * How long the rider-facing search runs before the screen says "nothing
     * found" and offers Retry (R49). Advertising itself keeps running while the
     * service is alive; this is the progress window, not the radio lifetime.
     */
    val searchTimeoutMillis: Long = DEFAULT_SEARCH_TIMEOUT_MILLIS,
    /**
     * No more than one advertising start in this interval (AD-10): a lost link
     * must not turn into an advertise/stop storm.
     */
    val advertisingRestartMillis: Long = DEFAULT_ADVERTISING_RESTART_MILLIS,
    /**
     * How long the handshake may take once the link is live: `hello` has to be
     * answered by the peer inside this window, or the screen says "no answer"
     * and offers an action (R43).
     *
     * Six seconds, not three: the schema allows at most one `hello` per peer per
     * five seconds (`HelloRateLimiter`), and the one repeat goes out at
     * [handshakeRepeatMillis]. A shorter deadline would either break that
     * promise or leave no room for the repeat at all.
     */
    val handshakeTimeoutMillis: Long = DEFAULT_HANDSHAKE_TIMEOUT_MILLIS,
    /**
     * When the single repeat of `hello` goes out, counted from the first one.
     *
     * Never shorter than the protocol's hello limiter window: a repeat inside
     * five seconds would be refused by [com.velocompanion.protocol.HelloRateLimiter]
     * and the schema promises "at most one `hello` per peer per 5 s".
     */
    val handshakeRepeatMillis: Long = DEFAULT_HANDSHAKE_REPEAT_MILLIS,
) {

    init {
        require(searchTimeoutMillis > 0) { "search timeout must be positive: $searchTimeoutMillis" }
        require(advertisingRestartMillis >= 0) {
            "advertising restart interval cannot be negative: $advertisingRestartMillis"
        }
        require(handshakeTimeoutMillis > 0) { "handshake timeout must be positive: $handshakeTimeoutMillis" }
        require(handshakeRepeatMillis > 0) { "handshake repeat must be positive: $handshakeRepeatMillis" }
        require(handshakeRepeatMillis < handshakeTimeoutMillis) {
            "the repeat has to happen before the deadline: $handshakeRepeatMillis >= $handshakeTimeoutMillis"
        }
    }

    companion object {
        /** Thirty seconds of search before the explicit empty result (R49). */
        const val DEFAULT_SEARCH_TIMEOUT_MILLIS: Long = 30_000L

        /** At most one advertising start per fifteen seconds (AD-10). */
        const val DEFAULT_ADVERTISING_RESTART_MILLIS: Long = 15_000L

        /**
         * Six seconds for `hello` and its answer: five of them are the hello
         * limiter window, the last one is the answer to the repeat.
         */
        const val DEFAULT_HANDSHAKE_TIMEOUT_MILLIS: Long = 6_000L

        /** The one repeat, at the limiter's minimum interval (ADR-005). */
        const val DEFAULT_HANDSHAKE_REPEAT_MILLIS: Long = 5_000L
    }
}

/**
 * The pair record: facts only, no secrets (ADR-006).
 *
 * Both `deviceId`s, the peer's BLE address, the time of pairing and the schema
 * version of the record itself. There is no `sessionId`, no wrapped key and no
 * proof material — the bond owns the keys, and this record only answers "is this
 * the phone the rider paired".
 */
class PairingRecord(
    val deviceIdPrimary: ByteArray,
    val deviceIdCompanion: ByteArray,
    val peerAddress: String,
    val pairedAtMillis: Long,
    val schemaVersion: Int = SCHEMA_VERSION,
) {

    init {
        require(deviceIdPrimary.size == DEVICE_ID_BYTES) { "deviceIdPrimary must be $DEVICE_ID_BYTES bytes" }
        require(deviceIdCompanion.size == DEVICE_ID_BYTES) { "deviceIdCompanion must be $DEVICE_ID_BYTES bytes" }
        require(peerAddress.isNotBlank()) { "peerAddress cannot be blank" }
    }

    /** `true` when [address] is the recorded peer; comparison ignores case. */
    fun matchesAddress(address: String): Boolean = peerAddress.equals(address, ignoreCase = true)

    /** `true` when the announced `deviceId` is the recorded companion. */
    fun matchesCompanionDeviceId(deviceId: ByteArray): Boolean = deviceIdCompanion.contentEquals(deviceId)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PairingRecord) return false
        return pairedAtMillis == other.pairedAtMillis &&
            schemaVersion == other.schemaVersion &&
            matchesAddress(other.peerAddress) &&
            deviceIdPrimary.contentEquals(other.deviceIdPrimary) &&
            deviceIdCompanion.contentEquals(other.deviceIdCompanion)
    }

    override fun hashCode(): Int {
        var result = deviceIdPrimary.contentHashCode()
        result = 31 * result + deviceIdCompanion.contentHashCode()
        result = 31 * result + peerAddress.lowercase().hashCode()
        result = 31 * result + pairedAtMillis.hashCode()
        result = 31 * result + schemaVersion
        return result
    }

    /** Identifiers are not a secret, but they are useless outside identity checks. */
    override fun toString(): String =
        "PairingRecord(schema=$schemaVersion, pairedAt=$pairedAtMillis, address=$peerAddress)"

    companion object {
        /** `deviceId` is 8 bytes, as in `hello` (ADR-005). */
        const val DEVICE_ID_BYTES: Int = 8

        /**
         * Version of the stored record. Raised to 2 when the pairing model moved
         * to the system bond: the old record carried a session counter and an
         * optional address, this one always carries the address and no counters.
         */
        const val SCHEMA_VERSION: Int = 2
    }
}

/**
 * Where the pair record lives.
 *
 * The interface speaks in records only: there is no key to load or wrap any
 * more, so a platform implementation is a plain preferences read/write (ADR-006).
 */
interface PairingRecordStore {

    /** The stored record, or `null` when the phones were never paired. */
    fun load(): PairingRecord?

    /** Store the record; an existing one is replaced only by an explicit action. */
    fun save(record: PairingRecord)

    /** Forget the pair: the next phone may then be recorded in its place. */
    fun clear()
}

/** Bond state of the connected peer, as the OS reports it. */
enum class PeerBond {
    NONE,
    BONDING,
    BONDED,
}

/**
 * Sender counter of outgoing frames: 8 bits, wraps every 256 frames (ADR-004).
 *
 * The receiver tells duplicates and stale frames apart by a window, not by the
 * absolute value, so "wrap to zero" is normal behaviour rather than an error.
 */
class SeqCounter(startAt: Int = 0) {

    private var next: Int = startAt and 0xFF

    fun next(): Int {
        val current = next
        next = (current + 1) and 0xFF
        return current
    }
}
