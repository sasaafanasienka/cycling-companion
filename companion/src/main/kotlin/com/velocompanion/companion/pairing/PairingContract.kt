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
 * left is identity: the BLE identity address from the link plus the `deviceId`
 * the peer announces, both checked against the record below over GATT reads and
 * writes — never over a notification (ADR-006).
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
     * How long one GATT operation of the identity exchange may take: the
     * `ANNOUNCE` write, the `IDENTITY` read, and the `CCCD` subscription that
     * decides whether data can flow at all (ADR-006).
     *
     * Five seconds and one retry, counted per operation rather than per
     * handshake: an operation has a callback and a status, a notification does
     * not, and a deadline that counted a notification is exactly what made both
     * phones wait each other out in 0.3.4.
     */
    val identityOpTimeoutMillis: Long = DEFAULT_IDENTITY_OP_TIMEOUT_MILLIS,
    /** How many times one operation is retried before the screen says «Не отвечает». */
    val identityOpRetries: Int = DEFAULT_IDENTITY_OP_RETRIES,
) {

    init {
        require(searchTimeoutMillis > 0) { "search timeout must be positive: $searchTimeoutMillis" }
        require(advertisingRestartMillis >= 0) {
            "advertising restart interval cannot be negative: $advertisingRestartMillis"
        }
        require(identityOpTimeoutMillis > 0) {
            "identity operation timeout must be positive: $identityOpTimeoutMillis"
        }
        require(identityOpRetries >= 0) { "identity operation retries cannot be negative: $identityOpRetries" }
    }

    companion object {
        /** Thirty seconds of search before the explicit empty result (R49). */
        const val DEFAULT_SEARCH_TIMEOUT_MILLIS: Long = 30_000L

        /** At most one advertising start per fifteen seconds (AD-10). */
        const val DEFAULT_ADVERTISING_RESTART_MILLIS: Long = 15_000L

        /** Five seconds for one GATT write or read of the identity exchange. */
        const val DEFAULT_IDENTITY_OP_TIMEOUT_MILLIS: Long = 5_000L

        /** One retry of that operation, then the explicit «Не отвечает» (R43). */
        const val DEFAULT_IDENTITY_OP_RETRIES: Int = 1
    }
}

/**
 * The pair record: facts only, no secrets (ADR-006).
 *
 * Both `deviceId`s, the peer's BLE addresses, the time of pairing and the
 * schema version of the record itself. There is no `sessionId`, no wrapped key
 * and no proof material — the bond owns the keys, and this record only answers
 * "is this the phone the rider paired".
 *
 * [peerAddress] is the LE address the link reported when the pair was made; on
 * phones using LE privacy that is a resolvable private address (RPA) which
 * rotates. [peerIdentityAddress] is the peer's stable public identity address
 * resolved from the system bond (the Classic/public dual-mode identity of the
 * same phone, bug 16). Both are recorded facts of the same peer; a connection
 * from either is the recorded peer, and anything else is foreign (INV-20).
 */
class PairingRecord(
    val deviceIdPrimary: ByteArray,
    val deviceIdCompanion: ByteArray,
    val peerAddress: String,
    val pairedAtMillis: Long,
    val schemaVersion: Int = SCHEMA_VERSION,
    val peerIdentityAddress: String? = null,
) {

    init {
        require(deviceIdPrimary.size == DEVICE_ID_BYTES) { "deviceIdPrimary must be $DEVICE_ID_BYTES bytes" }
        require(deviceIdCompanion.size == DEVICE_ID_BYTES) { "deviceIdCompanion must be $DEVICE_ID_BYTES bytes" }
        require(peerAddress.isNotBlank()) { "peerAddress cannot be blank" }
        require(peerIdentityAddress == null || peerIdentityAddress.isNotBlank()) {
            "peerIdentityAddress cannot be blank"
        }
    }

    /**
     * The address auto-connect should ask the OS for first: the stable public
     * identity when the system bond exposed one, otherwise the recorded LE
     * address (legacy records and peers without a dual-mode bond).
     */
    val autoConnectAddress: String get() = peerIdentityAddress ?: peerAddress

    /** Every address fact recorded for this peer, in stable order. */
    fun knownAddresses(): List<String> =
        listOfNotNull(peerAddress, peerIdentityAddress).distinctBy { it.lowercase() }

    /**
     * `true` when [address] is the recorded peer: the LE address seen at pairing
     * or the stable identity address resolved from the system bond; comparison
     * ignores case.
     */
    fun matchesAddress(address: String): Boolean =
        peerAddress.equals(address, ignoreCase = true) ||
            peerIdentityAddress?.equals(address, ignoreCase = true) == true

    /** The same record with [address] as its resolved stable identity. */
    fun withIdentityAddress(address: String?): PairingRecord = PairingRecord(
        deviceIdPrimary = deviceIdPrimary.copyOf(),
        deviceIdCompanion = deviceIdCompanion.copyOf(),
        peerAddress = peerAddress,
        pairedAtMillis = pairedAtMillis,
        schemaVersion = SCHEMA_VERSION,
        peerIdentityAddress = address,
    )

    /** `true` when the announced `deviceId` is the recorded companion. */
    fun matchesCompanionDeviceId(deviceId: ByteArray): Boolean = deviceIdCompanion.contentEquals(deviceId)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PairingRecord) return false
        return pairedAtMillis == other.pairedAtMillis &&
            schemaVersion == other.schemaVersion &&
            peerAddress.equals(other.peerAddress, ignoreCase = true) &&
            peerIdentityAddress.equals(other.peerIdentityAddress, ignoreCase = true) &&
            deviceIdPrimary.contentEquals(other.deviceIdPrimary) &&
            deviceIdCompanion.contentEquals(other.deviceIdCompanion)
    }

    override fun hashCode(): Int {
        var result = deviceIdPrimary.contentHashCode()
        result = 31 * result + deviceIdCompanion.contentHashCode()
        result = 31 * result + peerAddress.lowercase().hashCode()
        result = 31 * result + (peerIdentityAddress?.lowercase()?.hashCode() ?: 0)
        result = 31 * result + pairedAtMillis.hashCode()
        result = 31 * result + schemaVersion
        return result
    }

    /** Identifiers are not a secret, but they are useless outside identity checks. */
    override fun toString(): String =
        "PairingRecord(schema=$schemaVersion, pairedAt=$pairedAtMillis, address=$peerAddress" +
            (peerIdentityAddress?.let { ", identity=$it" } ?: "") + ")"

    companion object {
        /** `deviceId` is 8 bytes, as in `hello` (ADR-005). */
        const val DEVICE_ID_BYTES: Int = 8

        /**
         * Version of the stored record. Raised to 2 when the pairing model moved
         * to the system bond; raised to 3 when the optional stable identity
         * address was added beside the LE address (bug 16). Schema 2 records
         * still load and migrate in memory.
         */
        const val SCHEMA_VERSION: Int = 3

        /** Oldest stored layout still readable by this build (schema 2, 0.6.0). */
        const val OLDEST_READABLE_SCHEMA: Int = 2
    }
}

/** Transport type of a system-bonded device, as the OS lists it. */
enum class BondedTransport {
    /** LE-only bond record (usually the RPA used at pairing). */
    LE,

    /** Classic / public identity record of a dual-mode phone. */
    BR_EDR,

    /** Device known on both transports under one address. */
    DUAL,

    /** The platform did not name a transport. */
    UNKNOWN,
}

/**
 * One system-bonded device as the OS reports it, for [identityAddressFor].
 *
 * [name] is the system Bluetooth name (display/correlation material only, never
 * identity); [transport] is the OS transport type, not a guessed bit pattern.
 */
data class BondedPeer(
    val address: String,
    val name: String = "",
    val transport: BondedTransport = BondedTransport.UNKNOWN,
)

/**
 * Resolve the peer's stable public identity address from the system bond list.
 *
 * On a dual-mode phone paired over LE with privacy, the OS bond list carries the
 * LE RPA record used at pairing and the phone's public identity record (same
 * system device name, distinct address). That public address is the identity the
 * controller keeps across RPA rotation; the RPA is only the transient address
 * [linkAddress]. Classic ([BondedTransport.BR_EDR]) records are preferred;
 * [BondedTransport.DUAL] records are accepted only when no Classic record
 * matched. The function returns the unique such identity address, or `null`
 * when the facts are missing or ambiguous — the caller then keeps the recorded
 * LE address (fail closed, no guessed identity and no name-only trust: the
 * identity address still has to match the pair record on every connection).
 *
 * When [linkAddress] itself is already a bonded Classic identity, it is
 * returned unchanged.
 */
fun identityAddressFor(
    linkAddress: String,
    linkName: String?,
    bonded: List<BondedPeer>,
): String? {
    if (linkAddress.isBlank()) return null
    if (bonded.any { it.address.equals(linkAddress, ignoreCase = true) && it.transport == BondedTransport.BR_EDR }) {
        return linkAddress
    }
    val name = linkName?.trim().orEmpty()
    if (name.isEmpty()) return null
    fun candidates(transport: BondedTransport): List<String> = bonded
        .filter { peer ->
            peer.transport == transport &&
                !peer.address.equals(linkAddress, ignoreCase = true) &&
                peer.name.trim().equals(name, ignoreCase = true)
        }
        .map { it.address }
        .distinctBy { it.lowercase() }
    val classic = candidates(BondedTransport.BR_EDR)
    if (classic.isNotEmpty()) return classic.singleOrNull()
    return candidates(BondedTransport.DUAL).singleOrNull()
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
