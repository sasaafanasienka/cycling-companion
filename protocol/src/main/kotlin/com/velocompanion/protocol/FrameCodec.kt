package com.velocompanion.protocol

import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.FragmentPayload
import com.velocompanion.protocol.payload.FramePayload
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import com.velocompanion.protocol.payload.TimeSyncPayload

/**
 * Result of decoding one frame. No path throws into a GATT callback: everything
 * unrecognised becomes a value.
 */
sealed interface DecodeResult {

    data class Decoded(val frame: Frame) : DecodeResult

    /** Type is not part of the v2 registry. */
    data object UnknownType : DecodeResult

    /**
     * Major is not the one this build knows — including a v1 frame (`0x1x`),
     * which schema v2 dropped on purpose (ADR-005). The caller shows the
     * explicit "versions incompatible" state and keeps the ride screen usable.
     */
    data object UnsupportedVersion : DecodeResult

    /** Bytes do not form the declared layout. */
    data object Malformed : DecodeResult

    /** Frame is longer than the declared maximum of its type. */
    data object Oversize : DecodeResult
}

/**
 * Drop counters for the session journal (`unknown_type`, `bad_version`,
 * `oversize`, `fragment_timeout`). Counters are caller state, not contract
 * state: `:protocol` never writes them anywhere.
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
 * Schema v2 codec: four header bytes `version|type|seq|flags` plus the payload
 * (AD-4). Little-endian in every multi-byte field.
 *
 * Encoding is total for any string values: field limits keep the payload under
 * the ceiling structurally, and if a field was cut, `TRUNCATED` is added to
 * `flags` (ADR-005, ADR-008) — the sender cannot forget the bit. Only an
 * inconsistent call (a fragment without `START`, a whole frame with fragment
 * bits, a frame above the declared maximum) is a programmer error.
 *
 * Decoding honours the contract: every problem comes back as a [DecodeResult]
 * value and bumps exactly one counter.
 */
object FrameCodec {

    fun encode(frame: Frame): ByteArray {
        val payloadBytes = frame.payload.encode()
        val type = frame.type
        val totalBytes = FrameType.FRAME_HEADER_BYTES + payloadBytes.size
        require(totalBytes <= type.maxFrameBytes) {
            "${type.wireName} is longer than its declared maximum: $totalBytes > ${type.maxFrameBytes}"
        }
        val flags = if (frame.payload.wasTruncated) {
            frame.flags.with(FrameFlags.TRUNCATED)
        } else {
            frame.flags
        }
        if (flags.isFragmented) {
            require(frame.payload is FragmentPayload) {
                "fragment flags without FragmentPayload on ${type.wireName}"
            }
            require(flags.has(FrameFlags.FRAGMENT_START)) {
                "fragment without FRAGMENT_START: combination (0,1) is invalid"
            }
            require(totalBytes <= FrameType.MESSAGE_CEILING_BYTES) {
                "fragment is longer than the message ceiling: $totalBytes"
            }
        } else {
            require(frame.payload !is FragmentPayload) {
                "FragmentPayload requires fragment flags"
            }
            val fixed = type.fixedFrameBytes
            require(fixed == null || totalBytes == fixed) {
                "${type.wireName} must be exactly $fixed bytes: $totalBytes"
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

        // v2.1 introduced ride_session; a 0x22 frame marked 0x20 is inconsistent.
        // Reject it as a value instead of letting Frame's invariant throw.
        if (type == FrameType.RIDE_SESSION && version.minor < 1) {
            counters.recordMalformed()
            return DecodeResult.Malformed
        }

        if (flags.isFragmented) {
            if (!type.isBulk || payloadBytes.size < FrameType.FRAGMENT_HEADER_BYTES + 1) {
                counters.recordMalformed()
                return DecodeResult.Malformed
            }
            // (START=0, MORE=1) is invalid: a whole frame never sets MORE and a
            // fragment never arrives without START (ADR-004).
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
        FrameType.RIDE_SESSION -> RideSessionPayload.fromBytes(bytes)
    }
}
