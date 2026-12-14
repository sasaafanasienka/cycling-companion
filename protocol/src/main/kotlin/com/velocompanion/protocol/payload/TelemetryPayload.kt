package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType

/**
 * `telemetry` (`0x01`) — ровно 20 байт (E01-REQ-18, AD-4).
 *
 * payload 16 байт: `speed:u16` (0,01 м/с) | `distance:u32` (м) |
 * `elapsed:u32` (с) | `sampledAt:u32` (мс монотонных часов `primary`) |
 * `batteryPrimary:u8` (%, 255 = неизвестно) | `status:u8`.
 * Средняя и максимальная скорость не передаются — это агрегация отображения.
 */
data class TelemetryPayload(
    val speedCentimetersPerSecond: Int,
    val distanceMeters: Long,
    val elapsedSeconds: Long,
    val sampledAtMillis: Long,
    val batteryPercent: Int,
    val gpsFix: Int,
    val gpsStale: Boolean,
    val rideRunning: Boolean,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.TELEMETRY

    init {
        if (speedCentimetersPerSecond !in 0..0xFFFF) {
            payloadOutOfRange("speed", speedCentimetersPerSecond.toLong(), 0, 0xFFFF)
        }
        if (distanceMeters !in 0..0xFFFF_FFFFL) {
            payloadOutOfRange("distance", distanceMeters, 0, 0xFFFF_FFFFL)
        }
        if (elapsedSeconds !in 0..0xFFFF_FFFFL) {
            payloadOutOfRange("elapsed", elapsedSeconds, 0, 0xFFFF_FFFFL)
        }
        if (sampledAtMillis !in 0..0xFFFF_FFFFL) {
            payloadOutOfRange("sampledAt", sampledAtMillis, 0, 0xFFFF_FFFFL)
        }
        if (batteryPercent !in 0..0xFF) {
            payloadOutOfRange("batteryPrimary", batteryPercent.toLong(), 0, 0xFF)
        }
        if (gpsFix !in 0..GPS_FIX_MASK) {
            payloadOutOfRange("gpsFix", gpsFix.toLong(), 0, GPS_FIX_MASK.toLong())
        }
    }

    /** b0–b1 `gpsFix`, b2 `gpsStale`, b3 `rideRunning`, b4–b7 зарезервированы. */
    val statusByte: Int
        get() = (gpsFix and GPS_FIX_MASK) or
            (if (gpsStale) STATUS_GPS_STALE else 0) or
            (if (rideRunning) STATUS_RIDE_RUNNING else 0)

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU16(speedCentimetersPerSecond)
        putU32(distanceMeters)
        putU32(elapsedSeconds)
        putU32(sampledAtMillis)
        putU8(batteryPercent)
        putU8(statusByte)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 16

        const val GPS_FIX_NONE: Int = 0
        const val GPS_FIX_2D: Int = 1
        const val GPS_FIX_3D: Int = 2
        const val GPS_FIX_MASK: Int = 0x03
        const val STATUS_GPS_STALE: Int = 0x04
        const val STATUS_RIDE_RUNNING: Int = 0x08

        /** `null` — payload не соответствует раскладке (кодек вернёт `Malformed`). */
        fun fromBytes(bytes: ByteArray): TelemetryPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer = payloadReader(bytes)
            val speed = buffer.getU16()
            val distance = buffer.getU32()
            val elapsed = buffer.getU32()
            val sampledAt = buffer.getU32()
            val battery = buffer.getU8()
            val status = buffer.getU8()
            return TelemetryPayload(
                speedCentimetersPerSecond = speed,
                distanceMeters = distance,
                elapsedSeconds = elapsed,
                sampledAtMillis = sampledAt,
                batteryPercent = battery,
                gpsFix = status and GPS_FIX_MASK,
                gpsStale = status and STATUS_GPS_STALE != 0,
                rideRunning = status and STATUS_RIDE_RUNNING != 0,
            )
        }
    }
}
