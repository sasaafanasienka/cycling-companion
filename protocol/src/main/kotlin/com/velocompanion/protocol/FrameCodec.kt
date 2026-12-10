package com.velocompanion.protocol

import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.FragmentPayload
import com.velocompanion.protocol.payload.FramePayload
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PairProofPayload
import com.velocompanion.protocol.payload.PairReplyPayload
import com.velocompanion.protocol.payload.PairRequestPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import com.velocompanion.protocol.payload.TimeSyncPayload

/**
 * Результат разбора одного кадра. Ни один путь не бросает исключение в
 * GATT-callback (E01-REQ-31): всё, что не распознано, становится значением.
 */
sealed interface DecodeResult {

    data class Decoded(val frame: Frame) : DecodeResult

    /** Тип не входит в реестр v1 (E01-REQ-27). */
    data object UnknownType : DecodeResult

    /** Major версии не тот, что знает эта сборка (E01-REQ-28, E01-REQ-29). */
    data object UnsupportedVersion : DecodeResult

    /** Байты не складываются в объявленную раскладку (E01-REQ-31). */
    data object Malformed : DecodeResult

    /** Кадр длиннее объявленного максимума типа (E01-REQ-32). */
    data object Oversize : DecodeResult
}

/**
 * Счётчики отбросов для журнала сессии (`unknown_type`, `bad_version`,
 * `oversize`, `fragment_timeout`). Счётчики — состояние вызывающего, а не
 * контракта: `:protocol` не пишет их никуда сам.
 */
class DecodeCounters {
    var unknownType: Int = 0
        private set

    var badVersion: Int = 0
        private set

    var oversize: Int = 0
        private set

    var malformed: Int = 0
        private set

    var fragmentTimeout: Int = 0
        private set

    var badFragment: Int = 0
        private set

    fun recordUnknownType() {
        unknownType++
    }

    fun recordBadVersion() {
        badVersion++
    }

    fun recordOversize() {
        oversize++
    }

    fun recordMalformed() {
        malformed++
    }

    fun recordBadFragment() {
        badFragment++
    }

    internal fun recordFragmentTimeout() {
        fragmentTimeout++
    }

    fun totals(): Map<String, Int> = linkedMapOf(
        "unknown_type" to unknownType,
        "bad_version" to badVersion,
        "oversize" to oversize,
        "malformed" to malformed,
        "fragment_timeout" to fragmentTimeout,
        "bad_fragment" to badFragment,
    )
}

/**
 * Кодек кадров v1: четыре байта заголовка `version|type|seq|flags` плюс payload
 * (AD-4). Little-endian во всех многобайтных полях.
 *
 * Кодирование тотально для любых строковых значений: лимиты полей структурно
 * держат payload ниже потолка, а если поле урезано, к `flags` добавляется
 * `TRUNCATED` (ADR-005, ADR-008) — отправитель не может забыть бит. Ошибкой
 * программиста остаётся только несогласованный вызов (фрагмент без `START`,
 * целый кадр с фрагментными битами, кадр длиннее объявленного максимума).
 *
 * Декодирование контракт соблюдает: любая проблема возвращается значением
 * [DecodeResult] и увеличивает соответствующий счётчик.
 */
object FrameCodec {

    fun encode(frame: Frame): ByteArray {
        val payloadBytes = frame.payload.encode()
        val type = frame.type
        val totalBytes = FrameType.FRAME_HEADER_BYTES + payloadBytes.size
        require(totalBytes <= type.maxFrameBytes) {
            "${type.wireName} длиннее объявленного максимума: $totalBytes > ${type.maxFrameBytes}"
        }
        val flags = if (frame.payload.wasTruncated) {
            frame.flags.with(FrameFlags.TRUNCATED)
        } else {
            frame.flags
        }
        if (flags.isFragmented) {
            require(frame.payload is FragmentPayload) {
                "фрагментные флаги без FragmentPayload у ${type.wireName}"
            }
            require(flags.has(FrameFlags.FRAGMENT_START)) {
                "фрагмент без FRAGMENT_START: комбинация (0,1) невалидна"
            }
            require(totalBytes <= FrameType.MESSAGE_CEILING_BYTES) {
                "фрагмент длиннее потолка сообщения: $totalBytes"
            }
        } else {
            require(frame.payload !is FragmentPayload) {
                "FragmentPayload требует фрагментных флагов"
            }
            val fixed = type.fixedFrameBytes
            require(fixed == null || totalBytes == fixed) {
                "${type.wireName} должен быть ровно $fixed байт: $totalBytes"
            }
        }

        val out = ByteArray(totalBytes)
        out[0] = frame.version.toByte()
        out[1] = type.code.toByte()
        out[2] = frame.seq.toByte()
        out[3] = flags.bits.toByte()
        payloadBytes.copyInto(out, destinationOffset = FrameType.FRAME_HEADER_BYTES)
        return out
    }

    fun decode(bytes: ByteArray): DecodeResult = decode(bytes, DecodeCounters())

    fun decode(bytes: ByteArray, counters: DecodeCounters): DecodeResult {
        if (bytes.size < FrameType.FRAME_HEADER_BYTES) {
            counters.recordMalformed()
            return DecodeResult.Malformed
        }

        val version = Version.fromWireByte(bytes[0].toInt() and 0xFF)
        if (version.major != Version.CURRENT_MAJOR) {
            counters.recordBadVersion()
            return DecodeResult.UnsupportedVersion
        }

        val type = FrameType.fromCode(bytes[1].toInt() and 0xFF)
        if (type == null) {
            counters.recordUnknownType()
            return DecodeResult.UnknownType
        }

        if (bytes.size > type.maxFrameBytes) {
            counters.recordOversize()
            return DecodeResult.Oversize
        }

        val seq = bytes[2].toInt() and 0xFF
        val flags = FrameFlags(bytes[3].toInt() and 0xFF)
        val payloadBytes = bytes.copyOfRange(FrameType.FRAME_HEADER_BYTES, bytes.size)

        if (flags.isFragmented) {
            if (!type.isBulk || payloadBytes.size < FrameType.FRAGMENT_HEADER_BYTES + 1) {
                counters.recordMalformed()
                return DecodeResult.Malformed
            }
            // (START=0, MORE=1) — невалидная комбинация: целый кадр никогда не
            // выставляет MORE, фрагмент никогда не приходит без START (ADR-004).
            if (!flags.has(FrameFlags.FRAGMENT_START)) {
                counters.recordBadFragment()
                return DecodeResult.Malformed
            }
            val messageId = payloadBytes[0].toInt() and 0xFF
            val fragmentIndex = payloadBytes[1].toInt() and 0xFF
            if (fragmentIndex >= FrameType.MAX_FRAGMENTS) {
                counters.recordBadFragment()
                return DecodeResult.Malformed
            }
            val data = payloadBytes.copyOfRange(FrameType.FRAGMENT_HEADER_BYTES, payloadBytes.size)
            if (data.size > type.maxPayloadBytes - FrameType.FRAGMENT_HEADER_BYTES) {
                counters.recordBadFragment()
                return DecodeResult.Malformed
            }
            return DecodeResult.Decoded(
                Frame(version, seq, flags, FragmentPayload(type, messageId, fragmentIndex, data)),
            )
        }

        val fixed = type.fixedFrameBytes
        if (fixed != null && bytes.size != fixed) {
            counters.recordMalformed()
            return DecodeResult.Malformed
        }

        val payload = decodePayload(type, payloadBytes)
        if (payload == null) {
            counters.recordMalformed()
            return DecodeResult.Malformed
        }
        return DecodeResult.Decoded(Frame(version, seq, flags, payload))
    }

    private fun decodePayload(type: FrameType, bytes: ByteArray): FramePayload? = when (type) {
        FrameType.TELEMETRY -> TelemetryPayload.fromBytes(bytes)
        FrameType.POSITION -> PositionPayload.fromBytes(bytes)
        FrameType.ACK -> AckPayload.fromBytes(bytes)
        FrameType.HELLO -> HelloPayload.fromBytes(bytes)
        FrameType.TIME_SYNC -> TimeSyncPayload.fromBytes(bytes)
        FrameType.NOTIFICATION -> NotificationPayload.fromBytes(bytes)
        FrameType.ICON -> IconPayload.fromBytes(bytes)
        FrameType.MEDIA_METADATA -> MediaMetadataPayload.fromBytes(bytes)
        FrameType.MEDIA_COMMAND -> MediaCommandPayload.fromBytes(bytes)
        FrameType.RIDE_CONTROL -> RideControlPayload.fromBytes(bytes)
        FrameType.PAIR_REQUEST -> PairRequestPayload.fromBytes(bytes)
        FrameType.PAIR_REPLY -> PairReplyPayload.fromBytes(bytes)
        FrameType.PAIR_PROOF -> PairProofPayload.fromBytes(bytes)
    }
}
