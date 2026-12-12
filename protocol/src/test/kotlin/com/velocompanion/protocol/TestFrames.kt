package com.velocompanion.protocol

import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.HelloPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PairProofPayload
import com.velocompanion.protocol.payload.PairReplyPayload
import com.velocompanion.protocol.payload.PairRequestPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.Role
import com.velocompanion.protocol.payload.TelemetryPayload
import com.velocompanion.protocol.payload.TimeSyncPayload

/** Общие фиксированные входы для golden-векторов и round-trip тестов. */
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
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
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
     * Тот же кадр с `event = call (5)`: значение вписано литералом, а не
     * константой, чтобы смена `NotificationEvent.CALL` ломала вектор, а не
     * подстраивала его под себя (E02-REQ-153).
     */
    fun notificationCall(seq: Int = 23): Frame = Frame(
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

    fun mediaCommand(seq: Int = 9): Frame = Frame(
        seq = seq,
        payload = MediaCommandPayload(command = 1, commandId = 0x42),
    )

    fun rideControl(seq: Int = 10): Frame = Frame(
        seq = seq,
        payload = RideControlPayload(action = 1),
    )

    fun pairRequest(seq: Int = 11): Frame = Frame(
        seq = seq,
        payload = PairRequestPayload(
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            ephemeralPublicKey = byteArrayOf(0x04) + ByteArray(64) { it.toByte() },
            proof = ByteArray(8) { (0xA0 + it).toByte() },
        ),
    )

    fun pairReply(seq: Int = 12): Frame = Frame(
        seq = seq,
        payload = PairReplyPayload(
            status = 0,
            ephemeralPublicKey = byteArrayOf(0x04) + ByteArray(64) { (0x40 + it).toByte() },
            confirm = ByteArray(8) { (0xB0 + it).toByte() },
        ),
    )

    fun pairProof(seq: Int = 13): Frame = Frame(
        seq = seq,
        payload = PairProofPayload(
            sessionId = 42,
            nonce = ByteArray(8) { it.toByte() },
            tag = ByteArray(16) { (0xC0 + it).toByte() },
        ),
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
        pairRequest(),
        pairReply(),
        pairProof(),
    )
}

/** Hex-хелперы тестов: векторы записаны литералами и сравниваются с байтами. */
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
        require(hex.length % 2 == 0) { "hex нечётной длины: $hex" }
        return ByteArray(hex.length / 2) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private const val HEX_DIGITS: String = "0123456789abcdef"
}
