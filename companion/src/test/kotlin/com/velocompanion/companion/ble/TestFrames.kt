package com.velocompanion.companion.ble

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.RideSessionPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import com.velocompanion.protocol.payload.TimeSyncPayload

/**
 * Frames for the queue and loopback tests: one per priority class plus the
 * boundary cases (a bulk frame that must be fragmented).
 */
internal object TestFrames {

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
            gapBefore = false,
            sampledAtMillis = 123_456_790,
        ),
    )

    fun ack(seq: Int = 3): Frame = Frame(
        seq = seq,
        payload = AckPayload(ackedSeq = seq, status = 0, detail = 0),
    )

    fun notification(seq: Int = 4, notifId: Int = 1): Frame = Frame(
        seq = seq,
        payload = NotificationPayload(
            event = NotificationEvent.POSTED,
            verdict = 0,
            notifId = notifId,
            iconId = 0,
            sender = "Аня",
            text = "Привет",
        ),
    )

    fun rideControlEnd(seq: Int = 5): Frame = Frame(
        seq = seq,
        payload = RideControlPayload(action = RideAction.END),
    )

    fun timeSync(seq: Int = 8): Frame = Frame(
        seq = seq,
        payload = TimeSyncPayload(t0Millis = 0x01020304, t1Millis = 0x05060708),
    )

    /** v2.1 CONTROL frame: the per-ride session announcement (ADR-015). */
    fun rideSession(seq: Int = 7, sessionId: ULong = 0x0123_4567_89AB_CDEFuL): Frame = Frame(
        version = Version.V2_1,
        seq = seq,
        payload = RideSessionPayload(sessionId = sessionId),
    )

    fun mediaCommand(seq: Int = 9): Frame = Frame(
        seq = seq,
        payload = MediaCommandPayload(command = 1, commandId = 0x42),
    )

    /** Documented maximum form: 136 bytes, ten fragments at MTU 23 (ADR-008). */
    fun maximalMediaMetadata(seq: Int = 6): Frame = Frame(
        seq = seq,
        payload = MediaMetadataPayload(
            state = MediaPlaybackState.PLAYING,
            player = "p".repeat(MediaMetadataPayload.PLAYER_LIMIT_BYTES),
            title = "t".repeat(MediaMetadataPayload.TITLE_LIMIT_BYTES),
            artist = "a".repeat(MediaMetadataPayload.ARTIST_LIMIT_BYTES),
        ),
    )
}
