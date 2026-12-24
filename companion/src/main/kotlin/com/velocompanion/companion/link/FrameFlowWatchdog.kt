package com.velocompanion.companion.link

/**
 * Detects a live link that has stopped delivering primary→companion frames
 * (bug 17).
 *
 * The link state is owned by the GATT callbacks, and on the 2026-12-24 stand
 * those callbacks stopped while the link still claimed `Live`: telemetry and
 * media metadata simply vanished. The companion cannot see the Bluetooth
 * stack's internals, so the only honest signal is the absence of complete
 * frames. This pure clock-driven helper tracks that absence; the graph decides
 * whether frames are expected right now and turns a stall into
 * [com.velocompanion.companion.ble.LinkLossReason.LINK_ERROR].
 *
 * Time is an argument: the JVM tests move a virtual clock, no timers here.
 */
class FrameFlowWatchdog(
    private val stallMillis: Long = DEFAULT_STALL_MILLIS,
) {

    init {
        require(stallMillis > 0L) { "stall window must be positive: $stallMillis" }
    }

    private var liveSinceMillis: Long? = null
    private var lastFrameAtMillis: Long? = null

    /**
     * The link became live: a fresh link starts with no frame yet.
     *
     * A link that never delivered a frame is not declared stalled, because a
     * quiet live link can be legitimate (an ended ride, or a primary that has
     * not started its stream yet). The graph arms the check only for a ride
     * session that is already [Live][com.velocompanion.companion.ride.CompanionSessionState.Live];
     * on a reconnect this means waiting for the first frame of the new link.
     */
    @Synchronized
    fun onLinkLive(nowMillis: Long) {
        liveSinceMillis = nowMillis
        lastFrameAtMillis = null
    }

    /** Any complete frame from the primary resets the clock. */
    @Synchronized
    fun onFrame(nowMillis: Long) {
        if (liveSinceMillis != null) lastFrameAtMillis = nowMillis
    }

    /** The link is gone or closed: no stall may be reported while it is down. */
    @Synchronized
    fun onLinkDown() {
        liveSinceMillis = null
        lastFrameAtMillis = null
    }

    /** `true` when the link is live, has delivered a frame, and then went silent. */
    @Synchronized
    fun isStalled(nowMillis: Long): Boolean {
        liveSinceMillis ?: return false
        val last = lastFrameAtMillis ?: return false
        return nowMillis - last >= stallMillis
    }

    companion object {
        /** Ten missed 1 Hz telemetry ticks; beyond a transient BLE hiccup. */
        const val DEFAULT_STALL_MILLIS: Long = 10_000L
    }
}
