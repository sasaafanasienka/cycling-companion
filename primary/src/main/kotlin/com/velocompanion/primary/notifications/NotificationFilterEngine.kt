package com.velocompanion.primary.notifications

import com.velocompanion.protocol.payload.NotificationEvent

/**
 * Result of applying the active primary filter to one notification event
 * (E04-REQ-29..30, E04-REQ-35..36).
 *
 * [Send] means the event may be turned into a notification frame with [verdict];
 * [Filtered] means the posted notification was rejected (no frame, one journal
 * line); [Ignored] means an update or removal of an already filtered
 * notification must not be sent.
 */
sealed interface NotificationFilterResult {

    data class Send(val verdict: Int) : NotificationFilterResult

    data object Filtered : NotificationFilterResult

    data object Ignored : NotificationFilterResult
}

/**
 * Pure filter-before-send seam of the primary (E04-REQ-25..36, E04-REQ-38, AD-9).
 *
 * The active filter and favourites are read at the moment an event arrives, so
 * a filter change affects only notifications arriving after it and the new
 * `verdict` shows on the next accepted frame. The posted allow/filtered
 * decision is stored per `notifId`; every `updated` and `removed` of that id
 * uses the stored decision. A rejection calls [onFiltered] exactly once, when
 * the notification is first rejected; updates and removals of a rejected
 * notification are ignored without counting again.
 *
 * Calls and missed calls bypass the content rule: they pass every filter, and
 * their stored decision lets their updates/removals through.
 */
class NotificationFilterEngine(
    private val settings: () -> NotificationSettings,
    private val onFiltered: () -> Unit,
) {

    private sealed interface Decision {
        data object Allowed : Decision
        data object Filtered : Decision
    }

    private val decisions: MutableMap<Int, Decision> = mutableMapOf()

    @Synchronized
    fun onNotification(event: Int, notifId: Int, sender: String): NotificationFilterResult =
        when (event) {
            NotificationEvent.REMOVED -> {
                val decision = decisions.remove(notifId)
                when (decision) {
                    Decision.Allowed -> NotificationFilterResult.Send(settings().filter.verdict)
                    Decision.Filtered -> NotificationFilterResult.Ignored
                    // Nothing was recorded in this process (for example a cold
                    // start): removal carries no content to filter. The companion
                    // ignores an unknown removed id on its side (E04-REQ-37).
                    null -> NotificationFilterResult.Send(settings().filter.verdict)
                }
            }

            NotificationEvent.UPDATED -> {
                when (decisions[notifId]) {
                    Decision.Allowed -> NotificationFilterResult.Send(settings().filter.verdict)
                    Decision.Filtered -> NotificationFilterResult.Ignored
                    null -> decideNew(notifId, event, sender)
                }
            }

            NotificationEvent.CALL, NotificationEvent.MISSED_CALL -> {
                decisions[notifId] = Decision.Allowed
                NotificationFilterResult.Send(settings().filter.verdict)
            }

            else -> decideNew(notifId, event, sender)
        }

    private fun decideNew(notifId: Int, event: Int, sender: String): NotificationFilterResult {
        val current = settings()
        val allowed = NotificationFilterRules.allowsPosted(
            filter = current.filter,
            event = event,
            sender = sender,
            favourites = current.favourites,
        )
        return if (allowed) {
            decisions[notifId] = Decision.Allowed
            NotificationFilterResult.Send(current.filter.verdict)
        } else {
            decisions[notifId] = Decision.Filtered
            onFiltered()
            NotificationFilterResult.Filtered
        }
    }
}
