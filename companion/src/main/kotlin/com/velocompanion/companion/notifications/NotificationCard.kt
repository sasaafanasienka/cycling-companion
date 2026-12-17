package com.velocompanion.companion.notifications

/**
 * The notification content that may cross the BLE boundary (E04-REQ-49,
 * ADR-009). The card knows only the local id, the icon id, the sender and the
 * already-truncated text; there is no app name, arrival time or action.
 */
data class NotificationCard(
    val notifId: Int,
    val iconId: Int,
    val sender: String,
    val text: String,
)
