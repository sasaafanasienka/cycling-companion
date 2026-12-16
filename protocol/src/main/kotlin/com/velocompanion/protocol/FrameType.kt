package com.velocompanion.protocol

/**
 * Canonical frame registry of schema v2 (AD-4, AD-5, ADR-005).
 *
 * A type number is issued once and never reused. Layouts and exact lengths live
 * in `protocol/SCHEMA-v2.md`; this enum carries only what the codec and the
 * fragmenter need: the code, the maximum frame length and the bulk flag.
 *
 * v2 removed `pair_request` (`0x30`), `pair_reply` (`0x31`) and `pair_proof`
 * (`0x32`) together with the in-app PIN ceremony: pairing is the Android system
 * bond, and the app only checks identity by the BLE address and `hello.deviceId`
 * (ADR-006, OQ-14, INV-20). Those type bytes stay retired and are never reused.
 *
 * v2.1 is additive inside major 2: `ride_session` (`0x22`, exactly 12 bytes)
 * carries the per-ride `sessionId` (ADR-015). The ten v2.0 layouts did not move.
 */
enum class FrameType(
    val code: Int,
    val wireName: String,
    val maxFrameBytes: Int,
    val fixedFrameBytes: Int?,
    val isBulk: Boolean,
) {
    TELEMETRY(0x01, "telemetry", 20, 20, false),
    POSITION(0x02, "position", 20, 20, false),
    ACK(0x03, "ack", 7, 7, false),
    HELLO(0x04, "hello", 19, 19, false),
    TIME_SYNC(0x05, "time_sync", 12, 12, false),
    NOTIFICATION(0x10, "notification", 180, null, true),
    ICON(0x11, "icon", 40, 40, true),
    MEDIA_METADATA(0x12, "media_metadata", 180, null, true),
    MEDIA_COMMAND(0x20, "media_command", 6, 6, false),
    RIDE_CONTROL(0x21, "ride_control", 5, 5, false),
    RIDE_SESSION(0x22, "ride_session", 12, 12, false),
    ;

    /** Maximum payload: frame length minus the four-byte header. */
    val maxPayloadBytes: Int get() = maxFrameBytes - FRAME_HEADER_BYTES

    val hasFixedLength: Boolean get() = fixedFrameBytes != null

    companion object {
        const val FRAME_HEADER_BYTES: Int = 4

        /**
         * Fragment header inside the payload: `[messageId:u8][fragmentIndex:u8]`.
         * The single definition of those two bytes for the whole module (ADR-004).
         */
        const val FRAGMENT_HEADER_BYTES: Int = 2

        /** Frame and assembled-message ceiling (ADR-004). */
        const val MESSAGE_CEILING_BYTES: Int = 180

        /** v2 never has more fragments than this (ADR-004). */
        const val MAX_FRAGMENTS: Int = 16

        /** Type bytes retired with v1; kept here so nobody reuses them by accident. */
        val RETIRED_CODES: Set<Int> = setOf(0x30, 0x31, 0x32)

        fun fromCode(code: Int): FrameType? = entries.firstOrNull { it.code == code }
    }
}
