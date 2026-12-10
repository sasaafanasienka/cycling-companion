package com.velocompanion.protocol

import com.velocompanion.protocol.payload.FramePayload

/**
 * Кадр v1: четырёхбайтный заголовок `version|type|seq|flags` и payload (AD-4).
 *
 * Равенство — по байтам payload, а не по ссылке на массив: два независимо
 * собранных кадра с одинаковыми полями обязаны быть равны. `TRUNCATED` —
 * производный бит (`encode()` выставляет его, если payload урезан при
 * кодировании), поэтому в равенстве и `hashCode` он не участвует: иначе кадр с
 * переполненными строками не был бы равен своему `decode(encode())`, который
 * несёт этот бит в заголовке.
 */
data class Frame(
    val version: Version = Version.V1_0,
    val seq: Int,
    val flags: FrameFlags = FrameFlags.NONE,
    val payload: FramePayload,
) {

    init {
        require(version.major == Version.CURRENT_MAJOR) {
            "эта сборка знает только major ${Version.CURRENT_MAJOR}: $version"
        }
        require(seq in 0..0xFF) { "seq вне байта: $seq" }
    }

    val type: FrameType get() = payload.frameType

    /** Биты заголовка без производного `TRUNCATED`. */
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
