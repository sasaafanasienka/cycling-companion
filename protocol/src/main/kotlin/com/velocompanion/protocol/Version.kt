package com.velocompanion.protocol

/**
 * Schema version of a frame (AD-5, ADR-005): high nibble is major, low nibble is
 * minor. v2.0 is the byte `0x20`, v2.1 is `0x21`; minor grows only by adding
 * types, values and flag bits, never by changing an existing layout.
 *
 * Major 1 is not supported by this build: schema v2 removed the three pairing
 * frames, which is a breaking change, so a `0x1x` frame decodes to
 * [DecodeResult.UnsupportedVersion] and the app shows the explicit
 * "versions incompatible" state instead of pretending the ride goes on.
 */
data class Version(val major: Int, val minor: Int) {

    init {
        require(major in 0..NIBBLE_MAX) { "major is outside a nibble: $major" }
        require(minor in 0..NIBBLE_MAX) { "minor is outside a nibble: $minor" }
    }

    /** Wire byte: `(major << 4) | minor`. */
    val wireByte: Int get() = (major shl 4) or minor

    fun toByte(): Byte = wireByte.toByte()

    companion object {
        const val NIBBLE_MAX: Int = 0x0F

        /** The only major this build understands. */
        const val CURRENT_MAJOR: Int = 2

        /** The ten v2.0 frame layouts carry this version. */
        val V2_0: Version = Version(2, 0)

        /** Additive schema v2.1: the `ride_session` frame carries this version. */
        val V2_1: Version = Version(2, 1)

        /**
         * Retired major 1. No layout of v1 is supported any more; the constant
         * exists so tests and the "versions incompatible" branch can name it.
         */
        val V1_0: Version = Version(1, 0)

        fun fromWireByte(raw: Int): Version = Version((raw ushr 4) and NIBBLE_MAX, raw and NIBBLE_MAX)
    }
}

/**
 * Range of supported versions of one major — what `hello` carries as
 * `protoMin..protoMax` and what is compared with the peer's range.
 */
data class VersionRange(val min: Version, val max: Version) {

    init {
        require(min.major == max.major) { "a range cannot cross a major: $min..$max" }
        require(min.minor <= max.minor) { "empty range: $min..$max" }
    }

    fun contains(version: Version): Boolean =
        version.major == min.major && version.minor in min.minor..max.minor

    /** Intersection of two ranges of one major; `null` when there is none. */
    fun effectiveWith(other: VersionRange): Version? {
        if (min.major != other.min.major) return null
        val low = maxOf(min.minor, other.min.minor)
        val high = minOf(max.minor, other.max.minor)
        return if (low <= high) Version(min.major, high) else null
    }
}

/** Result of version negotiation: an explicit state, never an exception. */
sealed interface NegotiationResult {
    data class Compatible(val effective: Version) : NegotiationResult

    data object Incompatible : NegotiationResult
}

object VersionNegotiation {

    /** Effective version is `min(localMax, remoteMax)` within a common major. */
    fun negotiate(local: VersionRange, remote: VersionRange): NegotiationResult {
        val effective = local.effectiveWith(remote) ?: return NegotiationResult.Incompatible
        return NegotiationResult.Compatible(effective)
    }
}
