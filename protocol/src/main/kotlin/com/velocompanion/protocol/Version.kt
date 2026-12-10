package com.velocompanion.protocol

/**
 * Версия схемы кадра (AD-5, E01-REQ-16): старший ниббл — major, младший — minor.
 * v1.0 записывается байтом `0x10`; minor растёт только добавлением типов и битов,
 * существующие раскладки не меняются.
 */
data class Version(val major: Int, val minor: Int) {

    init {
        require(major in 0..NIBBLE_MAX) { "major вне ниббла: $major" }
        require(minor in 0..NIBBLE_MAX) { "minor вне ниббла: $minor" }
    }

    /** Байт провода: `(major << 4) | minor`. */
    val wireByte: Int get() = (major shl 4) or minor

    fun toByte(): Byte = wireByte.toByte()

    companion object {
        const val NIBBLE_MAX: Int = 0x0F

        /** Единственный major, который знает эта сборка. */
        const val CURRENT_MAJOR: Int = 1

        val V1_0: Version = Version(1, 0)

        fun fromWireByte(raw: Int): Version = Version((raw ushr 4) and NIBBLE_MAX, raw and NIBBLE_MAX)
    }
}

/**
 * Диапазон поддерживаемых версий одного major — то, что несёт `hello`
 * (`protoMin..protoMax`) и с чем сравнивается диапазон пира.
 */
data class VersionRange(val min: Version, val max: Version) {

    init {
        require(min.major == max.major) { "диапазон не может пересекать major: $min..$max" }
        require(min.minor <= max.minor) { "пустой диапазон: $min..$max" }
    }

    fun contains(version: Version): Boolean =
        version.major == min.major && version.minor in min.minor..max.minor

    /** Пересечение диапазонов одного major; `null`, если его нет. */
    fun effectiveWith(other: VersionRange): Version? {
        if (min.major != other.min.major) return null
        val low = maxOf(min.minor, other.min.minor)
        val high = minOf(max.minor, other.max.minor)
        return if (low <= high) Version(min.major, high) else null
    }
}

/** Результат согласования версий (E01-REQ-30): явное состояние, а не исключение. */
sealed interface NegotiationResult {
    data class Compatible(val effective: Version) : NegotiationResult

    data object Incompatible : NegotiationResult
}

object VersionNegotiation {

    /** Эффективная версия — `min(свойMax, чужойMax)` в пределах общего major. */
    fun negotiate(local: VersionRange, remote: VersionRange): NegotiationResult {
        val effective = local.effectiveWith(remote) ?: return NegotiationResult.Incompatible
        return NegotiationResult.Compatible(effective)
    }
}
