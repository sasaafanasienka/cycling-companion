package com.velocompanion.protocol

import com.velocompanion.protocol.crypto.Hkdf
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PinKdf

/**
 * Один обязательный golden-вектор G2: фиксированный вход и фиксированное
 * ожидаемое значение. [actual] вызывает код под тестом; [expected] — литерал,
 * полученный независимой реализацией (Python `hashlib` и ручная упаковка), а не
 * тем же кодеком.
 */
data class GoldenVector(
    val id: String,
    val name: String,
    val expected: String,
    val actual: () -> String,
) {
    override fun toString(): String = "$id $name"
}

/** Двадцать три обязательных вектора контракта (G2). */
object GoldenVectors {

    const val EXPECTED_COUNT: Int = 23

    private const val TELEMETRY_HEX = "10010100d20431d40000100e000015cd5b07570a"
    private const val POSITION_HEX = "10020200e07236034ba2a4015203230a16cd5b07"
    private const val ACK_HEX = "100303002a0000"
    private const val HELLO_HEX = "10040400101002010001020304050607080201"
    private const val TIME_SYNC_HEX = "100505000403020108070605"
    private const val NOTIFICATION_HEX =
        "10100600010234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"

    /**
     * Тот же кадр, но `event = call (5)`: доказывает, что новое значение живёт в
     * существующем байте, а раскладка не поехала (E02-REQ-153, AD-5).
     */
    private const val NOTIFICATION_CALL_HEX =
        "10101700050234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"
    private const val ICON_HEX =
        "1011070007efbe01000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
    private const val MEDIA_METADATA_HEX = "10120800010753706f7469667905547261636b06417274697374"
    private const val MEDIA_COMMAND_HEX = "102009000142"
    private const val RIDE_CONTROL_HEX = "10210a0001"
    private const val PAIR_REQUEST_HEX =
        "10300b00101004000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f" +
            "202122232425262728292a2b2c2d2e2f303132333435363738393a3b3c3d3e3fa0a1a2a3a4a5a6a7"
    private const val PAIR_REPLY_HEX =
        "10310c000004404142434445464748494a4b4c4d4e4f505152535455565758595a5b5c5d5e5f60" +
            "6162636465666768696a6b6c6d6e6f707172737475767778797a7b7c7d7e7fb0b1b2b3b4b5b6b7"
    private const val PAIR_PROOF_HEX = "10320d002a0000000001020304050607c0c1c2c3c4c5c6c7c8c9cacbcccdcecf"
    private const val HKDF_OKM_HEX =
        "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"
    private const val PBKDF2_HEX = "f7ceaac6731b326cee1f24b730af45ee0cf811722e84c8c0b9b525c0b1691d3a"
    private const val PAIR_PROOF_TAG_HEX = "3bc4cc891e1440879315628def49c2d8"

    private const val FRAGMENT_ONE_HEX = "10320d0307002a0000000001020304050607c0c1"
    private const val FRAGMENT_TWO_HEX = "10320e010701c2c3c4c5c6c7c8c9cacbcccdcecf"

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
        frameVector("V11", "pair_request", PAIR_REQUEST_HEX, TestFrames.pairRequest()),
        frameVector("V12", "pair_reply", PAIR_REPLY_HEX, TestFrames.pairReply()),
        frameVector("V13", "pair_proof", PAIR_PROOF_HEX, TestFrames.pairProof()),
        GoldenVector("V14", "HKDF-SHA256 RFC 5869", HKDF_OKM_HEX) {
            Hex.encode(
                Hkdf.derive(
                    inputKeyMaterial = ByteArray(22) { 0x0B },
                    salt = Hex.decode("000102030405060708090a0b0c"),
                    info = Hex.decode("f0f1f2f3f4f5f6f7f8f9"),
                    length = 42,
                ),
            )
        },
        GoldenVector("V15", "PBKDF2-HMAC-SHA256 fixed parameters", PBKDF2_HEX) {
            Hex.encode(
                PinKdf.derive(
                    pin = "123456".toCharArray(),
                    salt = ByteArray(16) { it.toByte() },
                ),
            )
        },
        GoldenVector("V16", "pair_proof.tag fixed key, session and nonce", PAIR_PROOF_TAG_HEX) {
            Hex.encode(
                KeyConfirmation.pairProofTag(
                    pairingKey = ByteArray(32) { it.toByte() },
                    sessionId = 42,
                    nonce = ByteArray(8) { it.toByte() },
                    version = Version.V1_0,
                ),
            )
        },
        GoldenVector(
            "V17",
            "pair_proof fragmented at attPayload 20 (MTU 23)",
            "$FRAGMENT_ONE_HEX|$FRAGMENT_TWO_HEX|$PAIR_PROOF_HEX",
        ) {
            val fragments = BulkFragmenter.fragment(TestFrames.pairProof(), attPayload = 20, messageId = 7)
            val reassembler = BulkReassembler()
            val complete = fragments.map { reassembler.accept(it, nowMillis = 0).result }
                .filterIsInstance<ReassemblyResult.Complete>()
                .single()
            listOf(
                Hex.encode(FrameCodec.encode(fragments[0])),
                Hex.encode(FrameCodec.encode(fragments[1])),
                Hex.encode(FrameCodec.encode(complete.frame)),
            ).joinToString("|")
        },
        GoldenVector("V18", "unknown type 0x7F", "UnknownType:unknown_type=1") {
            val counters = DecodeCounters()
            val bytes = Hex.decode("107f0100" + "00".repeat(16))
            val result = FrameCodec.decode(bytes, counters)
            "${resultName(result)}:unknown_type=${counters.unknownType}"
        },
        GoldenVector(
            "V19",
            "unknown major 0x20 and hello at most once per 5 s",
            "UnsupportedVersion:bad_version=1:hello=true,false,true",
        ) {
            val counters = DecodeCounters()
            val bytes = Hex.decode("20010100" + "00".repeat(16))
            val result = FrameCodec.decode(bytes, counters)
            val limiter = HelloRateLimiter()
            val allowed = listOf(limiter.allow(0), limiter.allow(4_999), limiter.allow(5_000))
            "${resultName(result)}:bad_version=${counters.badVersion}:hello=${allowed.joinToString(",")}"
        },
        GoldenVector("V20", "first byte 0x00", "UnsupportedVersion:bad_version=1") {
            val counters = DecodeCounters()
            val result = FrameCodec.decode(Hex.decode("00010100" + "00".repeat(16)), counters)
            "${resultName(result)}:bad_version=${counters.badVersion}"
        },
        GoldenVector("V21", "bulk frame over 180 bytes", "Oversize:oversize=1") {
            val counters = DecodeCounters()
            val bytes = ByteArray(181).also {
                it[0] = 0x10
                it[1] = 0x10
                it[2] = 0x01
            }
            val result = FrameCodec.decode(bytes, counters)
            "${resultName(result)}:oversize=${counters.oversize}"
        },
        GoldenVector("V22", "UTF-8 truncation on a character boundary", "Пр|🚴|validUtf8=true") {
            val cyrillic = Utf8.truncate("Привет", maxBytes = 5)
            val emoji = Utf8.truncate("🚴🏁", maxBytes = 5)
            val valid = Utf8.byteLength(cyrillic) == 4 &&
                Utf8.byteLength(emoji) == 4 &&
                cyrillic.toByteArray(Charsets.UTF_8).size == 4 &&
                emoji.toByteArray(Charsets.UTF_8).size == 4
            "$cyrillic|$emoji|validUtf8=$valid"
        },
        frameVector("V23", "notification with event = call (5)", NOTIFICATION_CALL_HEX, TestFrames.notificationCall()),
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
