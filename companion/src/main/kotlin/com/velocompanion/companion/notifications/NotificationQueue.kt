package com.velocompanion.companion.notifications

/**
 * The companion's notification queue (E04-REQ-73, 79..89, 92).
 *
 * One visible card and at most five waiting cards. A new card never replaces
 * the visible one: it joins the waiting tail; when the tail is full the oldest
 * waiting card is dropped. The class is time-free: [com.velocompanion.companion.ride.RideSession]
 * owns the 3 s timer and the stage transition, and calls [takeNext] only after
 * the previous card has left the stage.
 */
class NotificationQueue(private val maxWaiting: Int = MAX_WAITING) {

    init {
        require(maxWaiting >= 0) { "maxWaiting must not be negative: $maxWaiting" }
    }

    var visible: NotificationCard? = null
        private set

    private val waiting: ArrayDeque<NotificationCard> = ArrayDeque()

    /** Snapshot for tests and diagnostics; the UI only needs [waitingCount]. */
    val waitingCards: List<NotificationCard> get() = waiting.toList()

    val waitingCount: Int get() = waiting.size

    /** A new notification: append when a card is visible or older waiting cards exist. */
    fun onPosted(card: NotificationCard) {
        if (visible?.notifId == card.notifId) {
            visible = card
            return
        }
        val index = waiting.indexOfFirst { it.notifId == card.notifId }
        if (index >= 0) {
            waiting[index] = card
            return
        }
        if (visible == null && waiting.isEmpty()) {
            visible = card
            return
        }
        waiting.addLast(card)
        if (waiting.size > maxWaiting) waiting.removeFirst()
    }

    /** An update of the visible or a waiting card; unknown ids are treated as new. */
    fun onUpdated(card: NotificationCard) {
        if (visible?.notifId == card.notifId) {
            visible = card
            return
        }
        val index = waiting.indexOfFirst { it.notifId == card.notifId }
        if (index >= 0) {
            waiting[index] = card
            return
        }
        onPosted(card)
    }

    /**
     * Remove a card. Returns `true` only when the visible card was removed;
     * the caller then dismisses the stage. A waiting card is dropped silently.
     */
    fun remove(notifId: Int): Boolean {
        if (visible?.notifId == notifId) {
            visible = null
            return true
        }
        val index = waiting.indexOfFirst { it.notifId == notifId }
        if (index >= 0) waiting.removeAt(index)
        return false
    }

    /** Local swipe: only the visible card leaves; the queue itself is unchanged. */
    fun dismissVisible(): Boolean {
        if (visible == null) return false
        visible = null
        return true
    }

    /** Move the oldest waiting card to the stage, if the stage is free. */
    fun takeNext(): NotificationCard? {
        if (visible != null) return null
        if (waiting.isEmpty()) return null
        visible = waiting.removeFirst()
        return visible
    }

    fun clear() {
        visible = null
        waiting.clear()
    }

    companion object {
        const val MAX_WAITING: Int = 5
    }
}
