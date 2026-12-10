package com.velocompanion.protocol

import com.velocompanion.protocol.payload.FragmentPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PairProofPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Контракт кодека: round-trip, объявленные длины, границы и отбросы. */
class CodecContractTest {

    @Test
    fun `round trip holds for every declared type`() {
        TestFrames.all().forEach { frame ->
            val bytes = FrameCodec.encode(frame)
            val decoded = FrameCodec.decode(bytes)
            assertIs<DecodeResult.Decoded>(decoded, "${frame.type} не декодировался")
            assertEquals(frame, decoded.frame, "round-trip ${frame.type}")
            assertContentEquals(bytes, FrameCodec.encode(decoded.frame), "перекодирование ${frame.type}")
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
            FrameType.PAIR_REQUEST to 79,
            FrameType.PAIR_REPLY to 78,
            FrameType.PAIR_PROOF to 32,
        )
        TestFrames.all().forEach { frame ->
            val length = expected[frame.type] ?: return@forEach
            assertEquals(length, FrameCodec.encode(frame).size, "длина ${frame.type}")
            assertEquals(length, frame.type.fixedFrameBytes, "реестр ${frame.type}")
        }
        assertEquals(20, FrameCodec.encode(TestFrames.telemetry()).size)
        assertEquals(20, FrameCodec.encode(TestFrames.position()).size)
    }

    @Test
    fun `small frames are capped at twenty bytes`() {
        val small = listOf(
            FrameType.ACK,
            FrameType.HELLO,
            FrameType.TIME_SYNC,
            FrameType.MEDIA_COMMAND,
            FrameType.RIDE_CONTROL,
        )
        TestFrames.all().filter { it.type in small }.forEach { frame ->
            assertTrue(FrameCodec.encode(frame).size <= 20, "${frame.type} длиннее 20 байт")
        }
    }

    @Test
    fun `hello payload is frozen at nineteen bytes`() {
        val bytes = FrameCodec.encode(TestFrames.hello())
        assertEquals(19, bytes.size)
        assertEquals(15, bytes.size - FrameType.FRAME_HEADER_BYTES)
    }

    @Test
    fun `pair proof payload is twenty eight bytes and frame is thirty two`() {
        val bytes = FrameCodec.encode(TestFrames.pairProof())
        assertEquals(32, bytes.size)
        assertEquals(28, bytes.size - FrameType.FRAME_HEADER_BYTES)
        val decoded = FrameCodec.decode(bytes)
        assertIs<DecodeResult.Decoded>(decoded)
        assertIs<PairProofPayload>(decoded.frame.payload)
    }

    @Test
    fun `documented maximum media metadata is 136 bytes and sets TRUNCATED`() {
        val frame = longMediaMetadata()
        val bytes = FrameCodec.encode(frame)
        assertEquals(136, bytes.size, "player 48 + title 48 + artist 32 — 136 байт (ADR-008)")
        assertEquals(MediaMetadataPayload.MAX_FRAME_BYTES, bytes.size)
        assertTrue(FrameFlags(bytes[3].toInt() and 0xFF).has(FrameFlags.TRUNCATED), "TRUNCATED выставлен")
        assertTrue(frame.payload.wasTruncated)

        val decoded = FrameCodec.decode(bytes)
        assertIs<DecodeResult.Decoded>(decoded)
        val payload = assertIs<MediaMetadataPayload>(decoded.frame.payload)
        assertEquals(48, Utf8.byteLength(payload.player))
        assertEquals(48, Utf8.byteLength(payload.title))
        assertEquals(32, Utf8.byteLength(payload.artist))
        assertFalse(payload.wasTruncated, "на проводе строки уже в лимите")
        assertTrue(decoded.frame.flags.has(FrameFlags.TRUNCATED), "бит сохраняется при разборе")
        assertContentEquals(bytes, FrameCodec.encode(decoded.frame))
    }

    @Test
    fun `over-limit media strings always fit and never throw`() {
        val frame = longMediaMetadata()
        val bytes = FrameCodec.encode(frame)
        assertTrue(bytes.size <= FrameType.MESSAGE_CEILING_BYTES)
        assertEquals(136, bytes.size)
        // equals/hashCode тоже не бросают на переполненном payload.
        assertEquals(longMediaMetadata(seq = 1), longMediaMetadata(seq = 1))
        assertEquals(longMediaMetadata(seq = 1).hashCode(), longMediaMetadata(seq = 1).hashCode())
    }

    @Test
    fun `over-limit media frame equals its decoded form`() {
        val frame = longMediaMetadata()
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(FrameCodec.encode(frame)))
        assertTrue(decoded.frame.flags.has(FrameFlags.TRUNCATED), "на проводе бит выставлен")
        assertFalse(frame.flags.has(FrameFlags.TRUNCATED), "исходный кадр бита не нёс")
        // TRUNCATED — производный бит, в равенстве не участвует.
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
        assertEquals(127, bytes.size, "максимальная форма notification — 127 байт")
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
                    assertIs<DecodeResult.Malformed>(result, "обрезка $length у ${frame.type}")
                }
                val bumped = counters.totals().values.sum()
                if (result is DecodeResult.Decoded) {
                    assertEquals(0, bumped, "успешный разбор не двигает счётчики")
                } else {
                    assertEquals(1, bumped, "отброс двигает ровно один счётчик: ${counters.totals()}")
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
            it[0] = 0x10
            it[1] = FrameType.NOTIFICATION.code.toByte()
            it[2] = 0x01
        }
        val ceilingCounters = DecodeCounters()
        val ceilingResult = FrameCodec.decode(atCeiling, ceilingCounters)
        assertIs<DecodeResult.Malformed>(ceilingResult, "180 байт — предел длины, но структура синтетическая")
        assertEquals(0, ceilingCounters.oversize)
        assertEquals(1, ceilingCounters.malformed)

        val overCounters = DecodeCounters()
        val overResult = FrameCodec.decode(atCeiling + byteArrayOf(0), overCounters)
        assertIs<DecodeResult.Oversize>(overResult)
        assertEquals(1, overCounters.oversize)
    }

    @Test
    fun `header only bulk frame is malformed`() {
        val headerOnly = byteArrayOf(0x10, FrameType.NOTIFICATION.code.toByte(), 0x01, 0x00)
        assertIs<DecodeResult.Malformed>(FrameCodec.decode(headerOnly))
    }

    @Test
    fun `unknown type is counted and never throws`() {
        val counters = DecodeCounters()
        val bytes = byteArrayOf(0x10, 0x7F, 0x01, 0xF0.toByte()) + ByteArray(16)
        assertIs<DecodeResult.UnknownType>(FrameCodec.decode(bytes, counters))
        assertEquals(1, counters.unknownType)
        assertEquals(0, counters.badVersion)
        assertEquals(0, counters.oversize)
        assertEquals(0, counters.malformed)
        assertEquals(0, counters.badFragment)
    }

    @Test
    fun `unknown major and bad first byte are unsupported versions`() {
        listOf(0x00, 0x20, 0xFF).forEach { first ->
            val counters = DecodeCounters()
            val bytes = byteArrayOf(first.toByte(), FrameType.TELEMETRY.code.toByte(), 0x01, 0x00) +
                ByteArray(TelemetryPayload.PAYLOAD_BYTES)
            assertIs<DecodeResult.UnsupportedVersion>(
                FrameCodec.decode(bytes, counters),
                "первый байт ${first.toString(16)}",
            )
            assertEquals(1, counters.badVersion, "bad_version для ${first.toString(16)}")
        }
    }

    @Test
    fun `newer minor is accepted and unknown flag bits are preserved`() {
        val original = FrameCodec.encode(TestFrames.telemetry())
        val newerMinor = original.copyOf().also { it[0] = 0x1F }
        // b5..b7 зарезервированы; кодек их сохраняет, но не придумывает им смысл.
        val flagsSet = newerMinor.copyOf().also { it[3] = 0xE0.toByte() }
        val decoded = FrameCodec.decode(flagsSet)
        assertIs<DecodeResult.Decoded>(decoded)
        assertEquals(Version(1, 15), decoded.frame.version)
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
        // 10 12 01 02 00 00 01: media_metadata, START=0, MORE=1 — невалидно.
        val counters = DecodeCounters()
        val bytes = byteArrayOf(0x10, 0x12, 0x01, 0x02, 0x00, 0x00, 0x01)
        assertIs<DecodeResult.Malformed>(FrameCodec.decode(bytes, counters))
        assertEquals(1, counters.badFragment)
        assertEquals(1, counters.totals()["bad_fragment"])
        assertEquals(0, counters.malformed)
    }

    @Test
    fun `fragment payload longer than its type allows is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            FragmentPayload(FrameType.PAIR_PROOF, messageId = 1, fragmentIndex = 0, data = ByteArray(27))
        }
        assertFailsWith<IllegalArgumentException> {
            FragmentPayload(FrameType.PAIR_PROOF, messageId = 1, fragmentIndex = 0, data = ByteArray(0))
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
        val bytes = byteArrayOf(0x10, FrameType.NOTIFICATION.code.toByte(), 0x06, 0x00) + payload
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
    fun `version negotiation is explicit`() {
        assertEquals(
            NegotiationResult.Compatible(Version(1, 2)),
            VersionNegotiation.negotiate(
                VersionRange(Version(1, 0), Version(1, 2)),
                VersionRange(Version(1, 1), Version(1, 4)),
            ),
        )
        assertIs<NegotiationResult.Incompatible>(
            VersionNegotiation.negotiate(
                VersionRange(Version(1, 0), Version(1, 0)),
                VersionRange(Version(1, 1), Version(1, 2)),
            ),
        )
        assertIs<NegotiationResult.Incompatible>(
            VersionNegotiation.negotiate(
                VersionRange(Version(1, 0), Version(1, 0)),
                VersionRange(Version(2, 0), Version(2, 0)),
            ),
        )
        assertFalse(VersionRange(Version(1, 0), Version(1, 0)).contains(Version(1, 1)))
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
