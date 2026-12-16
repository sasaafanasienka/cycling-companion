package com.velocompanion.protocol

import com.velocompanion.protocol.payload.FragmentPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Codec contract: round-trip, declared lengths, boundaries and drops. */
class CodecContractTest {

    @Test
    fun `round trip holds for every declared type`() {
        TestFrames.all().forEach { frame ->
            val bytes = FrameCodec.encode(frame)
            val decoded = FrameCodec.decode(bytes)
            assertIs<DecodeResult.Decoded>(decoded, "${frame.type} did not decode")
            assertEquals(frame, decoded.frame, "round-trip ${frame.type}")
            assertContentEquals(bytes, FrameCodec.encode(decoded.frame), "re-encode ${frame.type}")
        }
    }

    @Test
    fun `declared frame lengths match the registry`() {
        val expected = mapOf(
            FrameType.TELEMETRY to 20,
            FrameType.POSITION to 20,
            FrameType.ACK to 7,
            FrameType.HELLO to 19,
            FrameType.TIME_SYNC to 12,
            FrameType.ICON to 40,
            FrameType.MEDIA_COMMAND to 6,
            FrameType.RIDE_CONTROL to 5,
            FrameType.RIDE_SESSION to 12,
        )
        TestFrames.all().forEach { frame ->
            val length = expected[frame.type] ?: return@forEach
            assertEquals(length, FrameCodec.encode(frame).size, "length ${frame.type}")
            assertEquals(length, frame.type.fixedFrameBytes, "registry ${frame.type}")
        }
        assertEquals(20, FrameCodec.encode(TestFrames.telemetry()).size)
        assertEquals(20, FrameCodec.encode(TestFrames.position()).size)
    }

    @Test
    fun `the registry has exactly eleven types and retires the pairing codes`() {
        assertEquals(11, FrameType.entries.size, "v2.1 registry")
        assertEquals(
            listOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x10, 0x11, 0x12, 0x20, 0x21, 0x22),
            FrameType.entries.map { it.code },
            "type numbers from SCHEMA-v2.md",
        )
        FrameType.RETIRED_CODES.forEach { code ->
            assertEquals(null, FrameType.fromCode(code), "0x${code.toString(16)} is retired")
        }
    }

    @Test
    fun `small frames are capped at twenty bytes`() {
        val small = listOf(
            FrameType.ACK,
            FrameType.HELLO,
            FrameType.TIME_SYNC,
            FrameType.MEDIA_COMMAND,
            FrameType.RIDE_CONTROL,
            FrameType.RIDE_SESSION,
        )
        TestFrames.all().filter { it.type in small }.forEach { frame ->
            assertTrue(FrameCodec.encode(frame).size <= 20, "${frame.type} is longer than 20 bytes")
        }
    }

    @Test
    fun `hello payload is frozen at nineteen bytes`() {
        val bytes = FrameCodec.encode(TestFrames.hello())
        assertEquals(19, bytes.size)
        assertEquals(15, bytes.size - FrameType.FRAME_HEADER_BYTES)
    }

    @Test
    fun `every v2 0 frame keeps its version byte and ride_session carries 0x21`() {
        TestFrames.all().forEach { frame ->
            val bytes = FrameCodec.encode(frame)
            val expectedVersion = if (frame.type == FrameType.RIDE_SESSION) Version.V2_1 else Version.V2_0
            assertEquals(expectedVersion.wireByte, bytes[0].toInt() and 0xFF, "первый байт ${frame.type}")
            val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
            assertEquals(expectedVersion, decoded.frame.version)
        }
    }

    @Test
    fun `notification call event differs from posted in exactly one byte`() {
        val posted = FrameCodec.encode(TestFrames.notification())
        val call = FrameCodec.encode(TestFrames.notificationCall())

        assertEquals(posted.size, call.size, "length does not move")
        val differing = posted.indices.filter { posted[it] != call[it] }
        assertEquals(listOf(4), differing.map { it }, "only the event byte changes (offset 4)")
        assertEquals(5, call[4].toInt() and 0xFF, "event = call (5)")
    }

    @Test
    fun `documented maximum media metadata is 136 bytes and sets TRUNCATED`() {
        val frame = longMediaMetadata()
        val bytes = FrameCodec.encode(frame)
        assertEquals(136, bytes.size, "player 48 + title 48 + artist 32 — 136 bytes (ADR-008)")
        assertEquals(MediaMetadataPayload.MAX_FRAME_BYTES, bytes.size)
        assertTrue(FrameFlags(bytes[3].toInt() and 0xFF).has(FrameFlags.TRUNCATED), "TRUNCATED is set")
        assertTrue(frame.payload.wasTruncated)

        val decoded = FrameCodec.decode(bytes)
        assertIs<DecodeResult.Decoded>(decoded)
        val payload = assertIs<MediaMetadataPayload>(decoded.frame.payload)
        assertEquals(48, Utf8.byteLength(payload.player))
        assertEquals(48, Utf8.byteLength(payload.title))
        assertEquals(32, Utf8.byteLength(payload.artist))
        assertFalse(payload.wasTruncated, "on the wire the strings already fit")
        assertTrue(decoded.frame.flags.has(FrameFlags.TRUNCATED), "the bit survives decoding")
        assertContentEquals(bytes, FrameCodec.encode(decoded.frame))
    }

    @Test
    fun `maximal media metadata without truncation is 136 bytes and carries no bit`() {
        val bytes = FrameCodec.encode(TestFrames.mediaMetadataMaximal())
        assertEquals(136, bytes.size)
        assertFalse(FrameFlags(bytes[3].toInt() and 0xFF).has(FrameFlags.TRUNCATED))
    }

    @Test
    fun `over-limit media strings always fit and never throw`() {
        val frame = longMediaMetadata()
        val bytes = FrameCodec.encode(frame)
        assertTrue(bytes.size <= FrameType.MESSAGE_CEILING_BYTES)
        assertEquals(136, bytes.size)
        // equals/hashCode do not throw on an over-full payload either.
        assertEquals(longMediaMetadata(seq = 1), longMediaMetadata(seq = 1))
        assertEquals(longMediaMetadata(seq = 1).hashCode(), longMediaMetadata(seq = 1).hashCode())
    }

    @Test
    fun `over-limit media frame equals its decoded form`() {
        val frame = longMediaMetadata()
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(FrameCodec.encode(frame)))
        assertTrue(decoded.frame.flags.has(FrameFlags.TRUNCATED), "the wire carries the bit")
        assertFalse(frame.flags.has(FrameFlags.TRUNCATED), "the source frame did not")
        // TRUNCATED is derived, so it is not part of equality.
        assertEquals(frame, decoded.frame)
        assertEquals(frame.hashCode(), decoded.frame.hashCode())
    }

    @Test
    fun `notification over-limit strings fit and set TRUNCATED`() {
        val frame = Frame(
            seq = 6,
            payload = NotificationPayload(
                event = 1,
                verdict = 2,
                notifId = 1,
                iconId = 7,
                sender = "s".repeat(200),
                text = "t".repeat(200),
            ),
        )
        val bytes = FrameCodec.encode(frame)
        assertEquals(127, bytes.size, "the maximal notification form is 127 bytes")
        assertTrue(FrameFlags(bytes[3].toInt() and 0xFF).has(FrameFlags.TRUNCATED))
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
        val payload = assertIs<NotificationPayload>(decoded.frame.payload)
        assertEquals(NotificationPayload.SENDER_LIMIT_BYTES, Utf8.byteLength(payload.sender))
        assertEquals(NotificationPayload.TEXT_LIMIT_BYTES, Utf8.byteLength(payload.text))
    }

    @Test
    fun `decode on any truncation returns a value and exactly one counter`() {
        TestFrames.all().forEach { frame ->
            val bytes = FrameCodec.encode(frame)
            for (length in 0 until bytes.size) {
                val counters = DecodeCounters()
                val result = FrameCodec.decode(bytes.copyOf(length), counters)
                if (length < FrameType.FRAME_HEADER_BYTES) {
                    assertIs<DecodeResult.Malformed>(result, "truncation $length of ${frame.type}")
                }
                val bumped = counters.totals().values.sum()
                if (result is DecodeResult.Decoded) {
                    assertEquals(0, bumped, "a successful decode does not move counters")
                } else {
                    assertEquals(1, bumped, "a drop moves exactly one counter: ${counters.totals()}")
                }
            }
        }
    }

    @Test
    fun `truncated small frame is malformed`() {
        val bytes = FrameCodec.encode(TestFrames.telemetry())
        val counters = DecodeCounters()
        val result = FrameCodec.decode(bytes.copyOf(bytes.size - 1), counters)
        assertIs<DecodeResult.Malformed>(result)
        assertEquals(1, counters.malformed)
        assertEquals(0, counters.oversize)
    }

    @Test
    fun `small frame longer than its declared maximum is oversize`() {
        val bytes = FrameCodec.encode(TestFrames.ack()) + ByteArray(14)
        val counters = DecodeCounters()
        val result = FrameCodec.decode(bytes, counters)
        assertIs<DecodeResult.Oversize>(result)
        assertEquals(1, counters.oversize)
    }

    @Test
    fun `synthetic 180 byte bulk frame is length accepted but malformed and 181 is oversize`() {
        assertEquals(180, FrameType.MESSAGE_CEILING_BYTES)
        val atCeiling = ByteArray(180).also {
            it[0] = 0x20
            it[1] = FrameType.NOTIFICATION.code.toByte()
            it[2] = 0x01
        }
        val ceilingCounters = DecodeCounters()
        val ceilingResult = FrameCodec.decode(atCeiling, ceilingCounters)
        assertIs<DecodeResult.Malformed>(ceilingResult, "180 bytes is the length ceiling, the structure is synthetic")
        assertEquals(0, ceilingCounters.oversize)
        assertEquals(1, ceilingCounters.malformed)

        val overCounters = DecodeCounters()
        val overResult = FrameCodec.decode(atCeiling + byteArrayOf(0), overCounters)
        assertIs<DecodeResult.Oversize>(overResult)
        assertEquals(1, overCounters.oversize)
    }

    @Test
    fun `header only bulk frame is malformed`() {
        val headerOnly = byteArrayOf(0x20, FrameType.NOTIFICATION.code.toByte(), 0x01, 0x00)
        assertIs<DecodeResult.Malformed>(FrameCodec.decode(headerOnly))
    }

    @Test
    fun `unknown type is counted and never throws`() {
        val counters = DecodeCounters()
        val bytes = byteArrayOf(0x20, 0x7F, 0x01, 0xF0.toByte()) + ByteArray(16)
        assertIs<DecodeResult.UnknownType>(FrameCodec.decode(bytes, counters))
        assertEquals(1, counters.unknownType)
        assertEquals(0, counters.badVersion)
        assertEquals(0, counters.oversize)
        assertEquals(0, counters.malformed)
        assertEquals(0, counters.badFragment)
    }

    @Test
    fun `retired pairing type bytes are unknown and never decoded`() {
        FrameType.RETIRED_CODES.forEach { code ->
            val counters = DecodeCounters()
            val bytes = byteArrayOf(0x20, code.toByte(), 0x01, 0x00) + ByteArray(16)
            assertIs<DecodeResult.UnknownType>(FrameCodec.decode(bytes, counters), "0x${code.toString(16)}")
            assertEquals(1, counters.unknownType)
        }
    }

    @Test
    fun `v1 frames and bad first bytes are unsupported versions`() {
        listOf(0x00, 0x10, 0x1F, 0xFF).forEach { first ->
            val counters = DecodeCounters()
            val bytes = byteArrayOf(first.toByte(), FrameType.TELEMETRY.code.toByte(), 0x01, 0x00) +
                ByteArray(TelemetryPayload.PAYLOAD_BYTES)
            assertIs<DecodeResult.UnsupportedVersion>(
                FrameCodec.decode(bytes, counters),
                "first byte ${first.toString(16)}",
            )
            assertEquals(1, counters.badVersion, "bad_version for ${first.toString(16)}")
        }
    }

    @Test
    fun `newer minor is accepted and unknown flag bits are preserved`() {
        val original = FrameCodec.encode(TestFrames.telemetry())
        val newerMinor = original.copyOf().also { it[0] = 0x2F }
        // b5..b7 are reserved; the codec keeps them and invents no meaning.
        val flagsSet = newerMinor.copyOf().also { it[3] = 0xE0.toByte() }
        val decoded = FrameCodec.decode(flagsSet)
        assertIs<DecodeResult.Decoded>(decoded)
        assertEquals(Version(2, 15), decoded.frame.version)
        assertEquals(0xE0, decoded.frame.flags.bits)
        assertEquals(FrameType.TELEMETRY, decoded.frame.type)
        assertContentEquals(flagsSet, FrameCodec.encode(decoded.frame))
    }

    @Test
    fun `fragment flags on a fixed frame are malformed`() {
        val bytes = FrameCodec.encode(TestFrames.ack())
        bytes[3] = (FrameFlags.FRAGMENT_START or FrameFlags.FRAGMENT_MORE).toByte()
        assertIs<DecodeResult.Malformed>(FrameCodec.decode(bytes))
    }

    @Test
    fun `start zero more one is bad fragment`() {
        // 20 12 01 02 00 00 01: media_metadata, START=0, MORE=1 — invalid.
        val counters = DecodeCounters()
        val bytes = byteArrayOf(0x20, 0x12, 0x01, 0x02, 0x00, 0x00, 0x01)
        assertIs<DecodeResult.Malformed>(FrameCodec.decode(bytes, counters))
        assertEquals(1, counters.badFragment)
        assertEquals(1, counters.totals()["bad_fragment"])
        assertEquals(0, counters.malformed)
    }

    @Test
    fun `fragment payload longer than its type allows is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            FragmentPayload(FrameType.NOTIFICATION, messageId = 1, fragmentIndex = 0, data = ByteArray(175))
        }
        assertFailsWith<IllegalArgumentException> {
            FragmentPayload(FrameType.NOTIFICATION, messageId = 1, fragmentIndex = 0, data = ByteArray(0))
        }
    }

    @Test
    fun `invalid utf8 in notification is malformed`() {
        val senderLength = 2
        val payload = byteArrayOf(
            1, 2, 0x34, 0x12, 7,
            senderLength.toByte(), 0xC3.toByte(), 0x28,
            0,
        )
        val bytes = byteArrayOf(0x20, FrameType.NOTIFICATION.code.toByte(), 0x06, 0x00) + payload
        assertIs<DecodeResult.Malformed>(FrameCodec.decode(bytes))
    }

    @Test
    fun `notification lengths are counted in bytes`() {
        val payload = assertIs<NotificationPayload>(
            assertIs<DecodeResult.Decoded>(
                FrameCodec.decode(FrameCodec.encode(TestFrames.notification())),
            ).frame.payload,
        )
        assertEquals(6, Utf8.byteLength(payload.sender))
        assertEquals(12, Utf8.byteLength(payload.text))
    }

    @Test
    fun `version negotiation stays inside major 2 and refuses major 1`() {
        assertEquals(
            NegotiationResult.Compatible(Version(2, 2)),
            VersionNegotiation.negotiate(
                VersionRange(Version(2, 0), Version(2, 2)),
                VersionRange(Version(2, 1), Version(2, 4)),
            ),
        )
        assertIs<NegotiationResult.Incompatible>(
            VersionNegotiation.negotiate(
                VersionRange(Version(2, 0), Version(2, 0)),
                VersionRange(Version(2, 1), Version(2, 2)),
            ),
        )
        assertIs<NegotiationResult.Incompatible>(
            VersionNegotiation.negotiate(
                VersionRange(Version(2, 0), Version(2, 0)),
                VersionRange(Version.V1_0, Version.V1_0),
            ),
        )
        assertFalse(VersionRange(Version(2, 0), Version(2, 0)).contains(Version(2, 1)))
    }

    @Test
    fun `hello at most once per five seconds and a new link resets the window`() {
        val limiter = HelloRateLimiter()
        assertEquals(listOf(true, false, true), listOf(limiter.allow(0), limiter.allow(4_999), limiter.allow(5_000)))
        assertEquals(false, limiter.allow(5_001))
        limiter.reset()
        assertEquals(true, limiter.allow(5_001), "a new link may send hello again")
    }

    private fun longMediaMetadata(seq: Int = 1): Frame = Frame(
        seq = seq,
        payload = MediaMetadataPayload(
            state = 1,
            player = "p".repeat(200),
            title = "t".repeat(200),
            artist = "a".repeat(200),
        ),
    )
}
