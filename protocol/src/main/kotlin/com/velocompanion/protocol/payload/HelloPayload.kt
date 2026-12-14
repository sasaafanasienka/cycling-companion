package com.velocompanion.protocol.payload

import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.VersionRange
import java.nio.ByteBuffer

/** Роль устройства в паре. */
enum class Role(val code: Int) {
    PRIMARY(1),
    COMPANION(2),
    ;

    companion object {
        fun fromCode(code: Int): Role? = entries.firstOrNull { it.code == code }
    }
}

/**
 * `hello` (`0x04`) — ровно 19 байт, форма заморожена (AD-5).
 *
 * payload 15 байт: `[protoMin:u8][protoMax:u8][role:u8][caps:u16][deviceId:8]
 * [appVersion:u16]`. Доказательства пары в схеме v2 нет: аутентичность даёт
 * системный bond, а `hello` лишь сообщает версию и `deviceId` (ADR-006).
 * Добавить поле в `hello` нельзя — только новый тип.
 */
data class HelloPayload(
    val protoMin: Version,
    val protoMax: Version,
    val role: Role,
    val caps: Int,
    val deviceId: ByteArray,
    val appVersion: Int,
) : FramePayload {

    override val frameType: FrameType get() = FrameType.HELLO

    init {
        require(protoMin.major == protoMax.major) { "диапазон hello пересекает major" }
        require(protoMin.minor <= protoMax.minor) { "пустой диапазон hello" }
        require(deviceId.size == DEVICE_ID_BYTES) { "deviceId должен быть 8 байт: ${deviceId.size}" }
        if (caps !in 0..0xFFFF) payloadOutOfRange("caps", caps.toLong(), 0, 0xFFFF)
        if (appVersion !in 0..0xFFFF) payloadOutOfRange("appVersion", appVersion.toLong(), 0, 0xFFFF)
    }

    val versionRange: VersionRange get() = VersionRange(protoMin, protoMax)

    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
        putU8(protoMin.wireByte)
        putU8(protoMax.wireByte)
        putU8(role.code)
        putU16(caps)
        put(deviceId)
        putU16(appVersion)
    }.array()

    companion object {
        const val PAYLOAD_BYTES: Int = 15
        const val DEVICE_ID_BYTES: Int = 8

        fun fromBytes(bytes: ByteArray): HelloPayload? {
            if (bytes.size != PAYLOAD_BYTES) return null
            val buffer: ByteBuffer = payloadReader(bytes)
            val protoMin = Version.fromWireByte(buffer.getU8())
            val protoMax = Version.fromWireByte(buffer.getU8())
            val role = Role.fromCode(buffer.getU8()) ?: return null
            val caps = buffer.getU16()
            val deviceId = ByteArray(DEVICE_ID_BYTES)
            buffer.get(deviceId)
            val appVersion = buffer.getU16()
            if (protoMin.major != protoMax.major || protoMin.minor > protoMax.minor) return null
            return HelloPayload(protoMin, protoMax, role, caps, deviceId, appVersion)
        }
    }
}
