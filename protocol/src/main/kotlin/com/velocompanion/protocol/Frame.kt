package com.velocompanion.protocol

import com.velocompanion.protocol.payload.FramePayload
import com.velocompanion.protocol.payload.RideSessionPayload

/**
 * Schema v2 frame: a four-byte header `version|type|seq|flags` and a payload
 * (AD-4).
 *
 * Equality is by payload bytes, not by array identity: two independently built
 * frames with the same fields must be equal. `TRUNCATED` is a derived bit
 * (`encode()` sets it when the payload was cut while encoding), so it does not
 * take part in equality or `hashCode`; otherwise a frame with over-long strings
 * would not equal its own `decode(encode())`, which carries the bit in the
 * header.
 */
data class Frame(
    val version: Version = Version.V2_0,
    val seq: Int,
    val flags: FrameFlags = FrameFlags.NONE,
    val payload: FramePayload,
) {

    init {
        require(version.major == Version.CURRENT_MAJOR) {
            "this build knows only major ${Version.CURRENT_MAJOR}: $version"
        }
        require(seq in 0..0xFF) { "seq is outside a byte: $seq" }
        // v2.1 introduced the type; a ride_session frame must at least carry
        // that minor. The ten v2.0 frames keep 0x20 (ADR-015).
        require(payload !is RideSessionPayload || version.minor >= 1) {
            "ride_session requires schema 2.1: $version"
        }
    }

    val type: FrameType get() = payload.frameType

    /** Header bits without the derived `TRUNCATED`. */
    private val identityFlags: Int get() = flags.bits and FrameFlags.TRUNCATED.inv()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Frame) return false
        return version == other.version &&
            seq == other.seq &&
            identityFlags == other.identityFlags &&
            payload.frameType == other.payload.frameType &&
            payload.encode().contentEquals(other.payload.encode())
    }

    override fun hashCode(): Int {
        var result = version.hashCode()
        result = 31 * result + seq
        result = 31 * result + identityFlags
        result = 31 * result + payload.frameType.hashCode()
        result = 31 * result + payload.encode().contentHashCode()
        return result
    }
}
