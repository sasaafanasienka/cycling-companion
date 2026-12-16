package com.velocompanion.protocol

import com.velocompanion.protocol.payload.RideSessionPayload
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * v2.1 compatibility for the additive `ride_session` frame (ADR-015): the
 * eighteen-vector set stays readable by a v2.1 receiver, a receiver that knows
 * only the ten v2.0 types drops `0x22` as an unknown type, and the hello range
 * matrix keeps v2.0 peers on effective 2.0.
 */
class RideSessionCompatibilityTest {

    @Test
    fun `ride_session round trips for zero and the maximum id in twelve bytes`() {
        listOf(0uL, ULong.MAX_VALUE).forEach { id ->
            val frame = TestFrames.rideSession(seq = 7, sessionId = id)
            val bytes = FrameCodec.encode(frame)

            assertEquals(12, bytes.size, "header 4 + payload 8 for id $id")
            assertEquals(0x21, bytes[0].toInt() and 0xFF)
            assertEquals(FrameType.RIDE_SESSION.code, bytes[1].toInt() and 0xFF)

            val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
            assertEquals(frame, decoded.frame)
            assertEquals(id, (decoded.frame.payload as RideSessionPayload).sessionId)
            assertContentEquals(bytes, FrameCodec.encode(decoded.frame))
        }
    }

    @Test
    fun `sessionId is little endian in the payload`() {
        val bytes = FrameCodec.encode(TestFrames.rideSession(seq = 1, sessionId = 0x0123_4567_89AB_CDEFuL))

        assertEquals(
            listOf(0xEF, 0xCD, 0xAB, 0x89, 0x67, 0x45, 0x23, 0x01),
            bytes.drop(4).map { it.toInt() and 0xFF },
            "least significant byte first",
        )
    }

    @Test
    fun `a ride_session frame cannot carry schema 2 0`() {
        assertFailsWith<IllegalArgumentException> {
            Frame(version = Version.V2_0, seq = 1, payload = RideSessionPayload(1uL))
        }
    }

    @Test
    fun `a ride_session marked 2 0 is malformed and never throws`() {
        val bytes = FrameCodec.encode(TestFrames.rideSession()).also { it[0] = 0x20 }
        val counters = DecodeCounters()

        val result = FrameCodec.decode(bytes, counters)

        assertIs<DecodeResult.Malformed>(result)
        assertEquals(1, counters.malformed)
        assertEquals(0, counters.badVersion)
        assertEquals(1, counters.totals().values.sum())
    }

    @Test
    fun `a wrong ride_session length is malformed and never throws`() {
        val bytes = FrameCodec.encode(TestFrames.rideSession())
        (0 until bytes.size).forEach { length ->
            val counters = DecodeCounters()
            val result = FrameCodec.decode(bytes.copyOf(length), counters)
            if (length == bytes.size) {
                assertIs<DecodeResult.Decoded>(result)
                assertEquals(0, counters.totals().values.sum())
            } else {
                assertIs<DecodeResult.Malformed>(result, "truncation $length")
                assertEquals(1, counters.totals().values.sum(), "one counter for truncation $length")
            }
        }
        val tooLong = FrameCodec.decode(bytes + byteArrayOf(0))
        assertIs<DecodeResult.Oversize>(tooLong)
    }

    @Test
    fun `a v2 0 receiver drops ride_session as unknown type`() {
        val counters = DecodeCounters()
        val result = V20Receiver.decode(FrameCodec.encode(TestFrames.rideSession()), counters)

        assertIs<DecodeResult.UnknownType>(result)
        assertEquals(1, counters.unknownType)
        assertEquals(0, counters.badVersion)
        assertEquals(0, counters.oversize)
        assertEquals(0, counters.malformed)
    }

    @Test
    fun `v2 0 and v2 1 receivers agree on the ten v2 0 layouts`() {
        TestFrames.all().filter { it.type != FrameType.RIDE_SESSION }.forEach { frame ->
            val bytes = FrameCodec.encode(frame)
            val modern = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
            val legacyCounters = DecodeCounters()
            val legacy = assertIs<DecodeResult.Decoded>(V20Receiver.decode(bytes, legacyCounters))
            assertEquals(frame, modern.frame, "v2.1 reader ${frame.type}")
            assertEquals(frame, legacy.frame, "v2.0 reader ${frame.type}")
            assertEquals(0, legacyCounters.totals().values.sum())
        }
    }

    @Test
    fun `the v2 1 receiver reads all eighteen vectors including v2 0 frames`() {
        assertEquals(18, GoldenVectors.all().size)
        GoldenVectors.all().forEach { vector ->
            // Each vector's actual value is compared with its literal by
            // GoldenVectorTest; here the v2.1 reader must decode both versions.
            assertEquals(vector.expected, vector.actual(), vector.id)
        }
        TestFrames.all().forEach { frame ->
            assertIs<DecodeResult.Decoded>(FrameCodec.decode(FrameCodec.encode(frame)))
        }
    }

    @Test
    fun `hello range negotiation covers v2 0 and v2 1 peers`() {
        val newRange = VersionRange(Version.V2_0, Version.V2_1)
        val oldRange = VersionRange(Version.V2_0, Version.V2_0)

        assertEquals(
            NegotiationResult.Compatible(Version.V2_0),
            VersionNegotiation.negotiate(newRange, oldRange),
            "v2.1 build against a v2.0 peer",
        )
        assertEquals(
            NegotiationResult.Compatible(Version.V2_1),
            VersionNegotiation.negotiate(newRange, newRange),
            "two v2.1 builds",
        )
        assertEquals(
            NegotiationResult.Compatible(Version.V2_0),
            VersionNegotiation.negotiate(oldRange, oldRange),
            "two v2.0 builds",
        )
        assertEquals(
            NegotiationResult.Compatible(Version.V2_0),
            VersionNegotiation.negotiate(oldRange, newRange),
            "v2.0 build against a v2.1 peer",
        )
        assertEquals(Version(2, 1), Version.V2_1)
        assertContentEquals(byteArrayOf(0x21), byteArrayOf(Version.V2_1.toByte()))
    }

    /**
     * What a build that knows only the ten v2.0 types does: it checks major 2,
     * accepts exactly the v2.0 code set, and otherwise reports `UnknownType`
     * with the same counter — the compatibility rule of ADR-005, without the
     * new `0x22` branch.
     */
    private object V20Receiver {
        private val codes = setOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x10, 0x11, 0x12, 0x20, 0x21)

        fun decode(bytes: ByteArray, counters: DecodeCounters): DecodeResult {
            if (bytes.isEmpty()) {
                counters.recordMalformed()
                return DecodeResult.Malformed
            }
            if (Version.fromWireByte(bytes[0].toInt() and 0xFF).major != Version.CURRENT_MAJOR) {
                counters.recordBadVersion()
                return DecodeResult.UnsupportedVersion
            }
            if (bytes.size < FrameType.FRAME_HEADER_BYTES) {
                counters.recordMalformed()
                return DecodeResult.Malformed
            }
            if ((bytes[1].toInt() and 0xFF) !in codes) {
                counters.recordUnknownType()
                return DecodeResult.UnknownType
            }
            return FrameCodec.decode(bytes, counters)
        }
    }
}
