package com.velocompanion.protocol

/**
 * One mandatory G2 golden vector: a fixed input and a fixed expected value.
 * [actual] calls the code under test; [expected] is a literal produced by hand
 * from `protocol/SCHEMA-v2.md` (byte layout plus the size table), never by the
 * codec it is meant to police.
 */
data class GoldenVector(
    val id: String,
    val name: String,
    val expected: String,
    val actual: () -> String,
) {
    override fun toString(): String = "$id $name"
}

/**
 * The eighteen mandatory contract vectors of schema v2 (G2): the 17 v2.0
 * vectors stay valid and v2.1 adds the eighteenth `ride_session` vector.
 *
 * Ten of them are one frame per v2.0 registry type; the rest pin the additive
 * `event = call`, fragmentation at MTU 23, an unknown type, a v1 frame, a frame
 * without a version, an oversize frame and UTF-8 truncation. V18 pins the
 * additive v2.1 frame and its version byte `0x21`.
 */
object GoldenVectors {

    const val EXPECTED_COUNT: Int = 18

    // V01–V17 are v2.0: the first byte is `0x20`, not `0x10`.
    private const val TELEMETRY_HEX = "20010100d20431d40000100e000015cd5b07570a"
    private const val POSITION_HEX = "20020200e07236034ba2a4015203230a16cd5b07"
    private const val ACK_HEX = "200303002a0000"
    private const val HELLO_HEX = "20040400202002010001020304050607080201"
    private const val TIME_SYNC_HEX = "200505000403020108070605"
    private const val NOTIFICATION_HEX =
        "20100600010234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"

    /**
     * The same frame with `event = call (5)`: proves that a new value lives in an
     * existing byte, that the layout did not move and that length is unchanged —
     * exactly one byte differs from [NOTIFICATION_HEX] (E02-REQ-153, AD-5).
     */
    private const val NOTIFICATION_CALL_HEX =
        "20100600050234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"
    private const val ICON_HEX =
        "2011070007efbe01000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
    private const val MEDIA_METADATA_HEX = "20120800010753706f7469667905547261636b06417274697374"
    private const val MEDIA_COMMAND_HEX = "202009000142"
    private const val RIDE_CONTROL_HEX = "20210a0001"

    /**
     * V18: `ride_session` v2.1 — header `21 22 0b 00`, payload is the id
     * `0x0123456789ABCDEF` little-endian, so the frame is exactly 12 bytes.
     */
    private const val RIDE_SESSION_HEX = "21220b00efcdab8967452301"

    /** One byte of the maximal `media_metadata` payload, repeated to its limit. */
    private const val PLAYER_BYTE = "70"
    private const val TITLE_BYTE = "74"
    private const val ARTIST_BYTE = "61"

    /**
     * `media_metadata` at its documented maximum (136 bytes, payload 132) cut
     * into ten fragments at `attPayload` 20 / MTU 23, message id 7, starting at
     * `seq` 0, and the frame the series must reassemble into.
     *
     * The header of each fragment is `20 12 <seq> <flags>`; `FRAGMENT_START` is
     * on every fragment, `FRAGMENT_MORE` on all but the last, and the fragment
     * header is `07 <index>`.
     */
    private val FRAGMENTATION_EXPECTED: String = listOf(
        "2012000307000130" + PLAYER_BYTE.repeat(12),
        "201201030701" + PLAYER_BYTE.repeat(14),
        "201202030702" + PLAYER_BYTE.repeat(14),
        "201203030703" + PLAYER_BYTE.repeat(8) + "30" + TITLE_BYTE.repeat(5),
        "201204030704" + TITLE_BYTE.repeat(14),
        "201205030705" + TITLE_BYTE.repeat(14),
        "201206030706" + TITLE_BYTE.repeat(14),
        "201207030707" + TITLE_BYTE + "20" + ARTIST_BYTE.repeat(12),
        "201208030708" + ARTIST_BYTE.repeat(14),
        "201209010709" + ARTIST_BYTE.repeat(6),
        "20120000" + "0130" + PLAYER_BYTE.repeat(48) + "30" +
            TITLE_BYTE.repeat(48) + "20" + ARTIST_BYTE.repeat(32),
    ).joinToString("|")

    fun all(): List<GoldenVector> = listOf(
        frameVector("V01", "telemetry", TELEMETRY_HEX, TestFrames.telemetry()),
        frameVector("V02", "position", POSITION_HEX, TestFrames.position()),
        frameVector("V03", "ack", ACK_HEX, TestFrames.ack()),
        frameVector("V04", "hello", HELLO_HEX, TestFrames.hello()),
        frameVector("V05", "time_sync", TIME_SYNC_HEX, TestFrames.timeSync()),
        frameVector("V06", "notification", NOTIFICATION_HEX, TestFrames.notification()),
        frameVector("V07", "icon", ICON_HEX, TestFrames.icon()),
        frameVector("V08", "media_metadata", MEDIA_METADATA_HEX, TestFrames.mediaMetadata()),
        frameVector("V09", "media_command", MEDIA_COMMAND_HEX, TestFrames.mediaCommand()),
        frameVector("V10", "ride_control", RIDE_CONTROL_HEX, TestFrames.rideControl()),
        GoldenVector(
            "V11",
            "notification with event = call (5) next to event = posted (1)",
            "$NOTIFICATION_HEX|$NOTIFICATION_CALL_HEX",
        ) {
            listOf(
                Hex.encode(FrameCodec.encode(TestFrames.notification())),
                Hex.encode(FrameCodec.encode(TestFrames.notificationCall())),
            ).joinToString("|")
        },
        GoldenVector(
            "V12",
            "media_metadata fragmented into ten fragments at attPayload 20 (MTU 23)",
            FRAGMENTATION_EXPECTED,
        ) {
            val fragments = BulkFragmenter.fragment(
                TestFrames.mediaMetadataMaximal(),
                attPayload = 20,
                messageId = 7,
            )
            val reassembler = BulkReassembler()
            val complete = fragments.map { reassembler.accept(it, nowMillis = 0).result }
                .filterIsInstance<ReassemblyResult.Complete>()
                .single()
            (fragments.map { Hex.encode(FrameCodec.encode(it)) } +
                Hex.encode(FrameCodec.encode(complete.frame))).joinToString("|")
        },
        GoldenVector("V13", "unknown type 0x7F", "UnknownType:unknown_type=1") {
            val counters = DecodeCounters()
            val bytes = Hex.decode("207f0100" + "00".repeat(16))
            val result = FrameCodec.decode(bytes, counters)
            "${resultName(result)}:unknown_type=${counters.unknownType}"
        },
        GoldenVector(
            "V14",
            "v1 frame (version = 0x10) is unsupported",
            "UnsupportedVersion:bad_version=1",
        ) {
            val counters = DecodeCounters()
            val bytes = Hex.decode("10010100d20431d40000100e000015cd5b07570a")
            val result = FrameCodec.decode(bytes, counters)
            "${resultName(result)}:bad_version=${counters.badVersion}"
        },
        GoldenVector("V15", "first byte 0x00", "UnsupportedVersion:bad_version=1") {
            val counters = DecodeCounters()
            val result = FrameCodec.decode(Hex.decode("00010100" + "00".repeat(16)), counters)
            "${resultName(result)}:bad_version=${counters.badVersion}"
        },
        GoldenVector("V16", "bulk frame over 180 bytes", "Oversize:oversize=1") {
            val counters = DecodeCounters()
            val bytes = ByteArray(181).also {
                it[0] = 0x20
                it[1] = 0x10
                it[2] = 0x01
            }
            val result = FrameCodec.decode(bytes, counters)
            "${resultName(result)}:oversize=${counters.oversize}"
        },
        GoldenVector("V17", "UTF-8 truncation on a character boundary", "Пр|🚴|validUtf8=true") {
            val cyrillic = Utf8.truncate("Привет", maxBytes = 5)
            val emoji = Utf8.truncate("🚴🏁", maxBytes = 5)
            val valid = Utf8.byteLength(cyrillic) == 4 &&
                Utf8.byteLength(emoji) == 4 &&
                cyrillic.toByteArray(Charsets.UTF_8).size == 4 &&
                emoji.toByteArray(Charsets.UTF_8).size == 4
            "$cyrillic|$emoji|validUtf8=$valid"
        },
        frameVector("V18", "ride_session v2.1 (0x22, version 0x21, 12 bytes)", RIDE_SESSION_HEX, TestFrames.rideSession()),
    )

    private fun frameVector(id: String, name: String, expected: String, frame: Frame): GoldenVector =
        GoldenVector(id, name, expected) { Hex.encode(FrameCodec.encode(frame)) }

    private fun resultName(result: DecodeResult): String = when (result) {
        is DecodeResult.Decoded -> "Decoded"
        DecodeResult.UnknownType -> "UnknownType"
        DecodeResult.UnsupportedVersion -> "UnsupportedVersion"
        DecodeResult.Malformed -> "Malformed"
        DecodeResult.Oversize -> "Oversize"
    }
}
