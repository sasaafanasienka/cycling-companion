package com.velocompanion.companion.pairing

import com.velocompanion.protocol.Utf8
import com.velocompanion.protocol.Version

/**
 * Identity over GATT reads and writes instead of notifications (ADR-006).
 *
 * The handshake used to ride on the frame characteristic's `CCCD`: `hello` and
 * `ack` are notifications, and after a bond some stacks never re-establish the
 * subscription. Then neither side gets an answer, both wait out their own
 * deadline and both screens say "no answer" — a symmetric timeout is a transport
 * symptom, not a logic one. A notification is also fire-and-forget for the
 * sender: if the peer's subscription is missing, the bytes go nowhere and
 * nothing on either side learns it.
 *
 * So identity moves to the two operations the stack gives callbacks and retries
 * for:
 *
 * 1. `companion` **writes** `ANNOUNCE` — `[len:u8][name][deviceId:8][schemaMajor:u8]`.
 * 2. `primary` compares the written `deviceId` with the pair record, creates the
 *    record when there is none and the peer is bonded, and stores the answer as
 *    the value of `IDENTITY` — `[deviceId:8][status:u8][schemaMajor:u8]`.
 * 3. `companion` **reads** `IDENTITY` and checks both halves: the status and,
 *    against its own record, the `deviceId` of the phone that claims to be the
 *    pair. A wrong server cannot talk it into a pair.
 *
 * The bytes are not a frame and never enter `:protocol`: they carry no ride data,
 * no versioned frame header and no schema of their own beyond the two shapes
 * below. Both apps must agree on them literally, so this file is copied verbatim
 * into `:companion` (checked by `checkAppCopyParity`).
 */

/** Schema major of this build; the identity exchange advertises it in both shapes. */
const val IDENTITY_SCHEMA_MAJOR: Int = Version.CURRENT_MAJOR

/**
 * `BluetoothGatt.GATT_SUCCESS`, named in the contract so both state machines
 * stay free of Android and the JVM tests speak the same status codes as a phone.
 */
const val GATT_SUCCESS: Int = 0

/** Answer of `primary` in [IdentityPayload.status]. */
object IdentityStatus {

    /** The peer is the recorded pair, or the first one to be recorded after the bond. */
    const val OK: Int = 0

    /**
     * No verdict yet: the peer is not bonded, or its announce has not been
     * written. Not an error — the companion keeps waiting inside its op window.
     */
    const val PENDING: Int = 1

    /** The peer speaks another schema major: no record is written (ADR-005). */
    const val VERSION_MISMATCH: Int = 4

    /**
     * The peer is not the recorded one: its `deviceId`, its BLE address, or
     * both, differ from the record (INV-20).
     */
    const val PEER_IDENTITY_MISMATCH: Int = 5
}

/** What `companion` puts into `ANNOUNCE`: who is on the bars, not what it wants. */
data class PeerAnnouncement(
    /** Device name for the screen; display material only, never identity. */
    val name: String,
    /** 8-byte `deviceId` of the announcing phone. */
    val deviceId: ByteArray,
    /** Schema major of the announcing build. */
    val schemaMajor: Int,
)

/** What `primary` serves from `IDENTITY`: its own facts plus the verdict. */
data class IdentityValue(
    /** 8-byte `deviceId` of the phone that answered. */
    val deviceId: ByteArray,
    /** One of [IdentityStatus]. */
    val status: Int,
    /** Schema major of the answering build. */
    val schemaMajor: Int,
)

/** What the companion must do next in the identity exchange. */
sealed interface IdentityStep {

    /** Write our `deviceId` into `ANNOUNCE`; the answer comes from the stack. */
    data object WriteAnnounce : IdentityStep

    /** Read `primary`'s `IDENTITY`; the answer carries the verdict. */
    data object ReadIdentity : IdentityStep
}

/** The verdict the companion draws from one `IDENTITY` value. */
sealed interface IdentityVerdict {

    /** The answer is the recorded pair and the versions agree. */
    data object Ok : IdentityVerdict

    /** No answer yet, or `primary` has not decided: keep waiting, not an error. */
    data object Pending : IdentityVerdict

    /** Another phone answered under the recorded pair (INV-20). */
    data object PeerMismatch : IdentityVerdict

    /** The builds speak different schema majors (ADR-005). */
    data object VersionMismatch : IdentityVerdict
}

/** Codec of the `ANNOUNCE` value: `[len:u8][name:UTF-8 ≤ 20][deviceId:8][schemaMajor:u8]`. */
object AnnouncePayload {

    /** Longest name the payload may carry, in UTF-8 bytes (ADR-006). */
    const val NAME_MAX_BYTES: Int = 20

    /** `deviceId` is 8 bytes, exactly as in `hello` (ADR-005). */
    const val DEVICE_ID_BYTES: Int = PairingRecord.DEVICE_ID_BYTES

    /** Bytes of the announce payload for a name of [nameBytes] UTF-8 bytes. */
    fun sizeFor(nameBytes: Int): Int = 1 + nameBytes + DEVICE_ID_BYTES + 1

    /**
     * Encode an announcement. The name is cut to whole characters inside
     * [NAME_MAX_BYTES], because half a code point is not a name (the same rule
     * the pre-bond announce always had). A blank name is allowed: identity is the
     * `deviceId`, the name is for the screen only.
     */
    fun encode(name: String, deviceId: ByteArray, schemaMajor: Int): ByteArray {
        require(deviceId.size == DEVICE_ID_BYTES) { "deviceId must be $DEVICE_ID_BYTES bytes: ${deviceId.size}" }
        require(schemaMajor in 0..0xFF) { "schemaMajor is a byte: $schemaMajor" }
        val fitted = fit(name).toByteArray(Charsets.UTF_8)
        val out = ByteArray(sizeFor(fitted.size))
        out[0] = fitted.size.toByte()
        fitted.copyInto(out, destinationOffset = 1)
        deviceId.copyInto(out, destinationOffset = 1 + fitted.size)
        out[out.lastIndex] = schemaMajor.toByte()
        return out
    }

    /**
     * Decode an announcement, or `null` when the payload is not this shape.
     *
     * A write of the 0.3.4 shape — name and nothing else — decodes to `null` on
     * purpose: a build without a `deviceId` cannot be the pair, and `primary`
     * answers it with `status 4` instead of guessing.
     */
    fun decode(bytes: ByteArray): PeerAnnouncement? {
        if (bytes.size < sizeFor(0)) return null
        val declared = bytes[0].toInt() and 0xFF
        if (declared <= 0 || declared > NAME_MAX_BYTES) return null
        if (bytes.size != sizeFor(declared)) return null
        val name = Utf8.decodeStrict(bytes.copyOfRange(1, 1 + declared)) ?: return null
        if (name.isBlank()) return null
        val deviceId = bytes.copyOfRange(1 + declared, 1 + declared + DEVICE_ID_BYTES)
        val schemaMajor = bytes[bytes.lastIndex].toInt() and 0xFF
        return PeerAnnouncement(name = name, deviceId = deviceId, schemaMajor = schemaMajor)
    }

    /** Cut [name] to whole characters inside [NAME_MAX_BYTES] UTF-8 bytes. */
    fun fit(name: String): String = Utf8.truncate(name, NAME_MAX_BYTES)
}

/** Codec of the `IDENTITY` value: `[deviceId:8][status:u8][schemaMajor:u8]` — 10 bytes. */
object IdentityPayload {

    /** Whole value: 8 bytes of identity, one status byte, one schema byte. */
    const val BYTES: Int = PairingRecord.DEVICE_ID_BYTES + 2

    fun encode(deviceId: ByteArray, status: Int, schemaMajor: Int): ByteArray {
        require(deviceId.size == PairingRecord.DEVICE_ID_BYTES) {
            "deviceId must be ${PairingRecord.DEVICE_ID_BYTES} bytes: ${deviceId.size}"
        }
        require(status in 0..0xFF) { "status is a byte: $status" }
        require(schemaMajor in 0..0xFF) { "schemaMajor is a byte: $schemaMajor" }
        val out = ByteArray(BYTES)
        deviceId.copyInto(out)
        out[PairingRecord.DEVICE_ID_BYTES] = status.toByte()
        out[PairingRecord.DEVICE_ID_BYTES + 1] = schemaMajor.toByte()
        return out
    }

    fun decode(bytes: ByteArray?): IdentityValue? {
        if (bytes == null || bytes.size != BYTES) return null
        return IdentityValue(
            deviceId = bytes.copyOfRange(0, PairingRecord.DEVICE_ID_BYTES),
            status = bytes[PairingRecord.DEVICE_ID_BYTES].toInt() and 0xFF,
            schemaMajor = bytes[PairingRecord.DEVICE_ID_BYTES + 1].toInt() and 0xFF,
        )
    }
}

/**
 * `primary`'s verdict on an announcement, as the status byte of [IdentityValue].
 *
 * [record] is the pair record as it is before this answer: `null` means the
 * phones were never paired, and only the bond makes the announcing phone the
 * pair (ADR-006) — without one the answer stays [IdentityStatus.PENDING] and no
 * record is written. [address] is the BLE identity address from the connection,
 * the only fact the OS gives about who connected.
 */
fun statusForAnnouncement(
    announcement: PeerAnnouncement,
    record: PairingRecord?,
    address: String,
    bonded: Boolean,
): Int {
    if (announcement.schemaMajor != IDENTITY_SCHEMA_MAJOR) return IdentityStatus.VERSION_MISMATCH
    if (record == null) return if (bonded) IdentityStatus.OK else IdentityStatus.PENDING
    val sameAddress = record.matchesAddress(address)
    val sameDevice = record.matchesCompanionDeviceId(announcement.deviceId)
    return if (sameAddress && sameDevice) IdentityStatus.OK else IdentityStatus.PEER_IDENTITY_MISMATCH
}

/**
 * `companion`'s verdict on a read [value].
 *
 * The status is not trusted on its own: with a record in place the `deviceId`
 * served by the peer must still be the recorded primary, or an impostor with a
 * well-behaved server could open the pair (INV-20). Without a record — the first
 * pairing — the facts of the answer are what the record is written from.
 */
fun verdictForIdentity(value: IdentityValue?, record: PairingRecord?): IdentityVerdict {
    if (value == null) return IdentityVerdict.Pending
    if (value.schemaMajor != IDENTITY_SCHEMA_MAJOR) return IdentityVerdict.VersionMismatch
    when (value.status) {
        IdentityStatus.OK -> Unit
        IdentityStatus.VERSION_MISMATCH -> return IdentityVerdict.VersionMismatch
        IdentityStatus.PEER_IDENTITY_MISMATCH -> return IdentityVerdict.PeerMismatch
        // PENDING and anything this build does not know: no verdict yet.
        else -> return IdentityVerdict.Pending
    }
    if (record != null && !record.deviceIdPrimary.contentEquals(value.deviceId)) {
        return IdentityVerdict.PeerMismatch
    }
    return IdentityVerdict.Ok
}
