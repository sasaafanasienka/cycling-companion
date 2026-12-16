package com.velocompanion.companion.app

import com.velocompanion.companion.R

/** Важность канала уведомления без привязки к Android-константам на JVM. */
enum class CompanionNotificationImportance {
    LOW,
}

/**
 * Состояние связи, которое несёт ongoing-уведомление `companion` (ADR-010).
 *
 * Только два факта, которые сервис действительно знает: есть ли линк и заряд
 * основного телефона из последней телеметрии. Заряд `null` — ещё не приходил.
 */
data class CompanionNotificationState(
    val hasLink: Boolean = false,
    val primaryBatteryPercent: Int? = null,
)

/**
 * Описание уведомления сервиса связи, пригодное для JVM-проверки (E01-REQ-88).
 *
 * Сервис собирает `NotificationCompat.Builder` ровно из этого описания, а тест
 * на JVM утверждает, что уведомление ongoing и на канале `LOW`. Обновления
 * состояния меняют только текст, а не важность и не постоянность.
 */
data class CompanionNotificationSpec(
    val channelId: String,
    val channelNameRes: Int,
    val importance: CompanionNotificationImportance,
    val titleRes: Int,
    val textRes: Int,
    val batteryPercent: Int?,
    val smallIconRes: Int,
    val ongoing: Boolean,
)

/** Единственный источник описания уведомления сервиса связи (E01-REQ-88). */
object CompanionNotificationContent {

    const val CHANNEL_ID: String = "companion_link"

    fun spec(state: CompanionNotificationState): CompanionNotificationSpec {
        val battery = state.primaryBatteryPercent?.takeIf { it in 0..100 }
        return CompanionNotificationSpec(
            channelId = CHANNEL_ID,
            channelNameRes = R.string.notification_channel_companion,
            importance = CompanionNotificationImportance.LOW,
            titleRes = R.string.notification_companion_title,
            textRes = when {
                !state.hasLink -> R.string.notification_companion_connecting
                battery != null -> R.string.notification_companion_connected_battery
                else -> R.string.notification_companion_connected
            },
            batteryPercent = battery,
            smallIconRes = R.drawable.ic_launcher,
            ongoing = true,
        )
    }
}
