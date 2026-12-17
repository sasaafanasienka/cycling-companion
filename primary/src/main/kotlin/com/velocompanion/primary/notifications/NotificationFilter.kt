package com.velocompanion.primary.notifications

import com.velocompanion.protocol.payload.NotificationEvent

/**
 * The three filters of the «Уведомления» section (E04-REQ-12..14, E04-REQ-38).
 *
 * `verdict` is the existing E02 mapping of the `notification` frame's verdict
 * byte: 1 all apps, 2 calls only, 3 favourites. The order and values are not
 * renumbered and the companion row already reads them read-only.
 */
enum class NotificationFilter(
    val label: String,
    val wire: String,
    val verdict: Int,
) {
    ALL_APPS("Все приложения", "all_apps", 1),
    CALLS_ONLY("Только звонки", "calls_only", 2),
    FAVOURITES("Избранные", "favourites", 3),
    ;

    companion object {
        /** Unknown stored values fall back to the default filter (E04-REQ-13). */
        fun fromWire(value: String?): NotificationFilter =
            entries.firstOrNull { it.wire == value } ?: ALL_APPS
    }
}

/**
 * Pure filter rules applied on `primary` before any frame is enqueued
 * (E04-REQ-18..19, E04-REQ-25..28, AD-9).
 *
 * Favourites are plain local strings (a name or a number): no contacts, no
 * `Person`, no people extras. A match is the sender after trimming compared
 * case-insensitively with the entry; a group chat arrives with its conversation
 * name in `sender`, so the same rule applies to it.
 */
object NotificationFilterRules {

    /** Calls and missed calls pass under every filter and never change with it. */
    fun isCall(event: Int): Boolean =
        event == NotificationEvent.CALL || event == NotificationEvent.MISSED_CALL

    fun matchesFavourite(sender: String, favourites: List<String>): Boolean {
        val normalizedSender = sender.trim()
        if (normalizedSender.isEmpty()) return false
        return favourites.any { entry ->
            val normalizedEntry = entry.trim()
            normalizedEntry.isNotEmpty() &&
                normalizedEntry.equals(normalizedSender, ignoreCase = true)
        }
    }

    fun allowsPosted(
        filter: NotificationFilter,
        event: Int,
        sender: String,
        favourites: List<String>,
    ): Boolean {
        if (isCall(event)) return true
        return when (filter) {
            NotificationFilter.ALL_APPS -> true
            NotificationFilter.CALLS_ONLY -> false
            NotificationFilter.FAVOURITES -> matchesFavourite(sender, favourites)
        }
    }
}
