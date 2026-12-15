package com.velocompanion.primary.app

import com.velocompanion.primary.R

/** Важность канала уведомления без привязки к Android-константам на JVM. */
enum class RideNotificationImportance {
    LOW,
}

/** Одно действие уведомления: стабильный id для `PendingIntent` и подпись. */
data class RideNotificationActionSpec(
    val id: String,
    val titleRes: Int,
)

/**
 * Описание уведомления сервиса поездки, пригодное для JVM-проверки.
 *
 * Сервис собирает `NotificationCompat.Builder` ровно из этого описания, а
 * тест на JVM утверждает, что у уведомления есть действие «Закончить поездку»
 * и что оно ongoing на канале `LOW` (E01-REQ-105). Так проверка не требует
 * Robolectric и не может разойтись с реальным уведомлением.
 */
data class RideNotificationSpec(
    val channelId: String,
    val channelNameRes: Int,
    val importance: RideNotificationImportance,
    val titleRes: Int,
    val textRes: Int,
    val smallIconRes: Int,
    val ongoing: Boolean,
    val actions: List<RideNotificationActionSpec>,
)

/** Единственный источник описания уведомления сервиса (E01-REQ-105). */
object RideNotificationContent {

    const val CHANNEL_ID: String = "ride_session"

    /** Действие «Закончить поездку»; по нему сервис узнаёт нажатие из шторки. */
    const val ACTION_END_RIDE: String = "com.velocompanion.primary.action.END_RIDE"

    fun spec(): RideNotificationSpec = RideNotificationSpec(
        channelId = CHANNEL_ID,
        channelNameRes = R.string.notification_channel_ride,
        importance = RideNotificationImportance.LOW,
        titleRes = R.string.notification_ride_title,
        textRes = R.string.notification_ride_text,
        smallIconRes = R.drawable.ic_launcher,
        ongoing = true,
        actions = listOf(
            RideNotificationActionSpec(
                id = ACTION_END_RIDE,
                titleRes = R.string.action_end_ride,
            ),
        ),
    )
}
