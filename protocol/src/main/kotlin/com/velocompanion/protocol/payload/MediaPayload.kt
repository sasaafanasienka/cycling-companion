package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Utf8

/** Состояние активного плеера в `media_metadata`. */
object MediaPlaybackState {
    const val PLAYING: Int = 1
    const val PAUSED: Int = 2
    const val NONE: Int = 3
}

/** Команды пульта `media_command`. */
object MediaCommand {
    const val PLAY: Int = 1
    const val PAUSE: Int = 2
    const val NEXT: Int = 3
    const val PREVIOUS: Int = 4
}

/**
 * `media_metadata` (`0x12`) — bulk, кадр ≤ 180 байт (ADR-008, ADR-004):
 * `[state:u8][playerLen:u8][player…][titleLen:u8][title…][artistLen:u8][artist…]`.
 *
 * Лимиты строк заданы ADR-008 и жёстко держат бюджет: player ≤ 48, title ≤ 48,
 * artist ≤ 32 байта UTF-8. Максимальная форма — payload 132, кадр 136 байт,
 * 44 байта запаса до потолка 180. Обрезка идёт по границе code point в порядке
 * artist → title → player; если урезано хотя бы одно поле, [wasTruncated] даёт
 * `true`, и кодек выставляет `TRUNCATED`.
 *
 * Длины строк в кадре переменные (пишется фактическая длина), поэтому кадр не
 * фиксированной длины; но он никогда не превышает 136 байт независимо от
 * входных строк — `encode()` тотален для любых значений.
 */
data class MediaMetadataPayload(
    val state: Int,
    val player: String,
    val title: String,
    val artist: String,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.MEDIA_METADATA

    init {
        if (state !in 0..0xFF) payloadOutOfRange("state", state.toLong(), 0, 0xFF)
    }

    val playerOnWire: String get() = Utf8.truncate(player, PLAYER_LIMIT_BYTES)
    val titleOnWire: String get() = Utf8.truncate(title, TITLE_LIMIT_BYTES)
    val artistOnWire: String get() = Utf8.truncate(artist, ARTIST_LIMIT_BYTES)

    override val wasTruncated: Boolean
        get() = Utf8.byteLength(player) > PLAYER_LIMIT_BYTES ||
            Utf8.byteLength(title) > TITLE_LIMIT_BYTES ||
            Utf8.byteLength(artist) > ARTIST_LIMIT_BYTES

    override fun encode(): ByteArray {
        val playerBytes = playerOnWire.toByteArray(Charsets.UTF_8)
        val titleBytes = titleOnWire.toByteArray(Charsets.UTF_8)
        val artistBytes = artistOnWire.toByteArray(Charsets.UTF_8)
        val payloadBytes = FIXED_BYTES + playerBytes.size + titleBytes.size + artistBytes.size
        return payloadBuffer(payloadBytes).apply {
            putU8(state)
            putU8(playerBytes.size)
            put(playerBytes)
            putU8(titleBytes.size)
            put(titleBytes)
            putU8(artistBytes.size)
            put(artistBytes)
        }.array()
    }

    companion object {
        const val PLAYER_LIMIT_BYTES: Int = 48
        const val TITLE_LIMIT_BYTES: Int = 48
        const val ARTIST_LIMIT_BYTES: Int = 32
        const val FIXED_BYTES: Int = 4

        /** Максимальная документированная форма: payload и кадр целиком. */
        const val MAX_PAYLOAD_BYTES: Int = FIXED_BYTES + PLAYER_LIMIT_BYTES + TITLE_LIMIT_BYTES + ARTIST_LIMIT_BYTES
        const val MAX_FRAME_BYTES: Int = FrameType.FRAME_HEADER_BYTES + MAX_PAYLOAD_BYTES

        fun fromBytes(bytes: ByteArray): MediaMetadataPayload? {
            if (bytes.size < FIXED_BYTES) return null
            val buffer = payloadReader(bytes)
            val state = buffer.getU8()
            val playerLength = buffer.getU8()
            if (buffer.remaining() < playerLength + 1) return null
            val playerBytes = ByteArray(playerLength)
            buffer.get(playerBytes)
            val titleLength = buffer.getU8()
            if (buffer.remaining() < titleLength + 1) return null
            val titleBytes = ByteArray(titleLength)
            buffer.get(titleBytes)
            val artistLength = buffer.getU8()
            if (buffer.remaining() != artistLength) return null
            val artistBytes = ByteArray(artistLength)
            buffer.get(artistBytes)
            if (playerBytes.size > PLAYER_LIMIT_BYTES) return null
            if (titleBytes.size > TITLE_LIMIT_BYTES) return null
            if (artistBytes.size > ARTIST_LIMIT_BYTES) return null
            val player = Utf8.decodeStrict(playerBytes) ?: return null
            val title = Utf8.decodeStrict(titleBytes) ?: return null
            val artist = Utf8.decodeStrict(artistBytes) ?: return null
            return MediaMetadataPayload(state, player, title, artist)
        }
    }
}

/**
 * `media_command` (`0x20`) — 6 байт: `[command:u8][commandId:u8]` (E01-REQ-20).
 */
data class MediaCommandPayload(
    val command: Int,
    val commandId: Int,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.MEDIA_COMMAND

    init {
        if (command !in 0..0xFF) payloadOutOfRange("command", command.toLong(), 0, 0xFF)
        if (commandId !in 0..0xFF) payloadOutOfRange("commandId", commandId.toLong(), 0, 0xFF)
    }

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU8(command)
        putU8(commandId)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 2

        fun fromBytes(bytes: ByteArray): MediaCommandPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            return MediaCommandPayload(command = buffer.getU8(), commandId = buffer.getU8())
        }
    }
}
