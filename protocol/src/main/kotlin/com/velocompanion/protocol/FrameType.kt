package com.velocompanion.protocol

/**
 * Канонический реестр кадров v1 (AD-4, AD-5, E01-REQ-17).
 *
 * Номер типа выдаётся один раз и не переиспользуется. Раскладки и точные длины —
 * в `protocol/SCHEMA-v1.md`; здесь только то, что нужно кодеку и фрагментатору:
 * код, максимальная длина кадра и признак bulk-класса.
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
    PAIR_REQUEST(0x30, "pair_request", 79, 79, true),
    PAIR_REPLY(0x31, "pair_reply", 78, 78, true),
    PAIR_PROOF(0x32, "pair_proof", 32, 32, true),
    ;

    /** Максимум полезной нагрузки: длина кадра минус четырёхбайтный заголовок. */
    val maxPayloadBytes: Int get() = maxFrameBytes - FRAME_HEADER_BYTES

    companion object {
        const val FRAME_HEADER_BYTES: Int = 4

        /**
         * Фрагментный заголовок внутри payload: `[messageId:u8][fragmentIndex:u8]`.
         * Единственное определение этих двух байт на весь модуль (ADR-004).
         */
        const val FRAGMENT_HEADER_BYTES: Int = 2

        /** Потолок кадра и собранного сообщения (E01-REQ-21). */
        const val MESSAGE_CEILING_BYTES: Int = 180

        /** Больше фрагментов v1 не существует (ADR-004). */
        const val MAX_FRAGMENTS: Int = 16

        fun fromCode(code: Int): FrameType? = entries.firstOrNull { it.code == code }
    }
}

/** Признак класса кадра для кодека и фрагментатора. */
val FrameType.hasFixedLength: Boolean get() = fixedFrameBytes != null
