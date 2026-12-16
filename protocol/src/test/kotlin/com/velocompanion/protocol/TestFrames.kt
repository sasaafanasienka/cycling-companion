package com.velocompanion.protocol

import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import com.velocompanion.protocol.payload.Role
import com.velocompanion.protocol.payload.TelemetryPayload
import com.velocompanion.protocol.payload.TimeSyncPayload

/** Shared fixed inputs for the golden vectors and the round-trip tests. */
internal object TestFrames {

    const val NOTIFICATION_SENDER: String = "Аня"
    const val NOTIFICATION_TEXT: String = "Привет"

    fun telemetry(seq: Int = 1): Frame = Frame(
        seq = seq,
        payload = TelemetryPayload(
            speedCentimetersPerSecond = 1234,
            distanceMeters = 54_321,
            elapsedSeconds = 3_600,
            sampledAtMillis = 123_456_789,
            batteryPercent = 87,
            gpsFix = TelemetryPayload.GPS_FIX_3D,
            gpsStale = false,
            rideRunning = true,
        ),
    )

    fun position(seq: Int = 2): Frame = Frame(
        seq = seq,
        payload = PositionPayload(
            latitudeE7 = 53_900_000,
            longitudeE7 = 27_566_667,
            speedCentimetersPerSecond = 850,
            accuracyDecimeters = 35,
            fixQuality = PositionPayload.FIX_3D,
            ownFix = false,
            gapBefore = true,
            sampledAtMillis = 123_456_790,
        ),
    )

    fun ack(seq: Int = 3): Frame = Frame(
        seq = seq,
        payload = AckPayload(ackedSeq = 42, status = 0, detail = 0),
    )

    fun hello(seq: Int = 4): Frame = Frame(
        seq = seq,
        payload = HelloPayload(
            protoMin = Version.V2_0,
            protoMax = Version.V2_0,
            role = Role.COMPANION,
            caps = 1,
            deviceId = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8),
            appVersion = 0x0102,
        ),
    )

    fun timeSync(seq: Int = 5): Frame = Frame(
        seq = seq,
        payload = TimeSyncPayload(t0Millis = 0x01020304, t1Millis = 0x05060708),
    )

    fun notification(seq: Int = 6): Frame = Frame(
        seq = seq,
        payload = NotificationPayload(
            event = 1,
            verdict = 2,
            notifId = 0x1234,
            iconId = 7,
            sender = NOTIFICATION_SENDER,
            text = NOTIFICATION_TEXT,
        ),
    )

    /**
     * The same frame with `event = call (5)`, and deliberately the same `seq`:
     * only one byte of the frame may change, which is what makes the new value
     * additive (E02-REQ-153, AD-5).
     */
    fun notificationCall(seq: Int = 6): Frame = Frame(
        seq = seq,
        payload = NotificationPayload(
            event = 5,
            verdict = 2,
            notifId = 0x1234,
            iconId = 7,
            sender = NOTIFICATION_SENDER,
            text = NOTIFICATION_TEXT,
        ),
    )

    fun icon(seq: Int = 7): Frame = Frame(
        seq = seq,
        payload = IconPayload(
            iconId = 7,
            packageDigest = 0xBEEF,
            format = IconPayload.FORMAT_MONOCHROME_16X16,
            bitmap = ByteArray(32) { it.toByte() },
        ),
    )

    fun mediaMetadata(seq: Int = 8): Frame = Frame(
        seq = seq,
        payload = MediaMetadataPayload(state = 1, player = "Spotify", title = "Track", artist = "Artist"),
    )

    /** Documented maximum form: 136 bytes, ten fragments at MTU 23 (ADR-008). */
    fun mediaMetadataMaximal(seq: Int = 0): Frame = Frame(
        seq = seq,
        payload = MediaMetadataPayload(
            state = 1,
            player = "p".repeat(MediaMetadataPayload.PLAYER_LIMIT_BYTES),
            title = "t".repeat(MediaMetadataPayload.TITLE_LIMIT_BYTES),
            artist = "a".repeat(MediaMetadataPayload.ARTIST_LIMIT_BYTES),
        ),
    )

    fun mediaCommand(seq: Int = 9): Frame = Frame(
        seq = seq,
        payload = MediaCommandPayload(command = 1, commandId = 0x42),
    )

    fun rideControl(seq: Int = 10): Frame = Frame(
        seq = seq,
        payload = RideControlPayload(action = 1),
    )

    /**
     * The v2.1 vector frame: `ride_session`, version `0x21`, seq 11, and a
     * fixed id whose little-endian bytes are `ef cd ab 89 67 45 23 01`.
     */
    fun rideSession(
        seq: Int = 11,
        sessionId: ULong = 0x0123_4567_89AB_CDEFuL,
    ): Frame = Frame(
        version = Version.V2_1,
        seq = seq,
        payload = RideSessionPayload(sessionId = sessionId),
    )

    fun all(): List<Frame> = listOf(
        telemetry(),
        position(),
        ack(),
        hello(),
        timeSync(),
        notification(),
        icon(),
        mediaMetadata(),
        mediaCommand(),
        rideControl(),
        rideSession(),
    )
}

/** Hex helpers for the tests: vectors are literals and are compared with bytes. */
internal object Hex {

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        bytes.forEach { byte ->
            val value = byte.toInt() and 0xFF
            out.append(HEX_DIGITS[value ushr 4]).append(HEX_DIGITS[value and 0x0F])
        }
        return out.toString()
    }

    fun decode(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "hex has odd length: $hex" }
        return ByteArray(hex.length / 2) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private const val HEX_DIGITS: String = "0123456789abcdef"
}
