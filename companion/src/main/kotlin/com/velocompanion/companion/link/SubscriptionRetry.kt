package com.velocompanion.companion.link

/**
 * The automatic retry of the frame `CCCD` after identity is confirmed (INV-5).
 *
 * The first subscription is written by the transport at bond time. If that
 * write did not result in a subscription, the rider must not be the one who
 * presses «Повторить подписку»: the app writes the same descriptor again after
 * [delaysMillis], never more than once per interval and never after the link or
 * the bond is gone. The schedule is a value so the JVM suite can prove the
 * timing without a radio:
 *
 * attempt 1 at +500 ms, attempt 2 at +1.5 s, attempt 3 at +3.5 s, attempt 4 at
 * +6.5 s; four attempts at most, inside an 8 s window.
 *
 * A missing bond pauses the schedule without spending an attempt: the write
 * would be refused by the OS anyway. A lost link, a subscription that came up,
 * or the rider's manual resubscribe finishes the schedule permanently.
 */
class SubscriptionRetry(
    private val delaysMillis: List<Long> = DEFAULT_DELAYS_MILLIS,
    private val windowMillis: Long = DEFAULT_WINDOW_MILLIS,
) {

    init {
        require(delaysMillis.isNotEmpty()) { "the retry schedule needs at least one attempt" }
        require(delaysMillis.all { it > 0L }) { "every retry delay must be positive: $delaysMillis" }
        require(windowMillis > 0L) { "the retry window must be positive: $windowMillis" }
    }

    /** What the next clock tick should do. */
    enum class Step {
        /** Nothing to write now: the next attempt is not due, or the schedule is over. */
        Wait,

        /** Write the `CCCD` again: the current attempt is due. */
        Write,

        /** All attempts are spent or the window closed: only the rider can retry. */
        Exhausted,
    }

    /** How many automatic writes were asked for since [start]. */
    var attempts: Int = 0
        private set

    private var startedAtMillis: Long? = null
    private var finished: Boolean = false
    private var exhausted: Boolean = false

    /** `true` while the schedule has started and has not stopped or succeeded. */
    val isActive: Boolean get() = startedAtMillis != null && !finished

    /** `true` once the schedule was stopped, failed or succeeded. */
    val isFinished: Boolean get() = finished

    /** `true` when the schedule ended because no attempt is left. */
    val isExhausted: Boolean get() = exhausted

    /** Start the schedule: the identity has just been confirmed. */
    fun start(nowMillis: Long) {
        if (startedAtMillis != null || finished) return
        startedAtMillis = nowMillis
        attempts = 0
        exhausted = false
    }

    /** The subscription is in place: no more writes. */
    fun onSubscribed() {
        finish()
    }

    /** The link is gone: no more writes on it. */
    fun onLinkLost() {
        finish()
    }

    /** The rider took over with «Повторить подписку»: the rider's write is the next one. */
    fun cancel() {
        finish()
    }

    /**
     * Advance the clock by one tick.
     *
     * [live] — the same link is still alive; [bonded] — the OS reports the bond;
     * [subscribed] — the frame `CCCD` is in place. A `Write` answer means the
     * current attempt is due now and the caller must ask the transport to write
     * the descriptor. The schedule never writes without a bond or after the link
     * is gone.
     */
    fun step(
        nowMillis: Long,
        live: Boolean,
        bonded: Boolean,
        subscribed: Boolean,
    ): Step {
        if (!live) {
            finish()
            return Step.Wait
        }
        if (subscribed) {
            finish()
            return Step.Wait
        }
        val startedAt = startedAtMillis ?: return Step.Wait
        if (finished) return Step.Wait
        if (nowMillis - startedAt >= windowMillis) {
            exhausted = true
            finish()
            return Step.Exhausted
        }
        if (!bonded) return Step.Wait
        if (attempts >= delaysMillis.size) {
            exhausted = true
            finish()
            return Step.Exhausted
        }
        val dueAt = startedAt + delaysMillis.take(attempts + 1).sum()
        if (nowMillis < dueAt) return Step.Wait
        attempts++
        return Step.Write
    }

    private fun finish() {
        finished = true
    }

    companion object {
        /** The intervals between automatic writes: 500 ms, 1 s, 2 s, 3 s. */
        val DEFAULT_DELAYS_MILLIS: List<Long> = listOf(500L, 1_000L, 2_000L, 3_000L)

        /** The whole automatic retry budget: 8 s. */
        const val DEFAULT_WINDOW_MILLIS: Long = 8_000L
    }
}
