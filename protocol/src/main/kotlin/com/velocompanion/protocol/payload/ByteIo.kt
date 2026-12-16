package com.velocompanion.protocol.payload

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Мелкие помощники little-endian для ручных раскладок.
 *
 * `java.nio.ByteBuffer` — единственный I/O-подобный тип, разрешённый контракту
 * (ADR-003): он ничего не читает и не пишет, пока не попросят, и одинаков на
 * JVM и Android 26+.
 */
internal fun payloadBuffer(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

internal fun payloadReader(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

internal fun ByteBuffer.putU8(value: Int): ByteBuffer = put(value.toByte())

internal fun ByteBuffer.getU8(): Int = get().toInt() and 0xFF

internal fun ByteBuffer.putU16(value: Int): ByteBuffer = putShort(value.toShort())

internal fun ByteBuffer.getU16(): Int = short.toInt() and 0xFFFF

internal fun ByteBuffer.putU32(value: Long): ByteBuffer = putInt(value.toInt())

internal fun ByteBuffer.getU32(): Long = int.toLong() and 0xFFFF_FFFFL

internal fun ByteBuffer.putU64(value: ULong): ByteBuffer = putLong(value.toLong())

internal fun ByteBuffer.getU64(): ULong = long.toULong()

internal fun payloadOutOfRange(field: String, value: Long, min: Long, max: Long): Nothing =
    throw IllegalArgumentException("$field вне раскладки: $value (ожидалось $min..$max)")
