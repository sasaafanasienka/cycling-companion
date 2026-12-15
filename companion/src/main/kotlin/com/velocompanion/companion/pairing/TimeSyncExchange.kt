package com.velocompanion.companion.pairing

import com.velocompanion.protocol.payload.TimeSyncPayload

/** One completed `time_sync` exchange: `t0` send, `t1` primary, `t3` receive; all wire millis. */
data class TimeSyncSample(
    val t0Millis: Long,
    val t1Millis: Long,
    val t3Millis: Long,
    val rttMillis: Long,
    val offsetMillis: Long,
)

/**
 * `time_sync` cadence and offset choice of `companion` (E01-REQ-59, E01-REQ-60).
 *
 * The companion asks every 30 s while the session is live and immediately after
 * every reconnect. The primary echoes `t0` and writes its own `t1`; the companion
 * stamps `t3`, computes the round-trip time and, once four exchanges have
 * completed, adopts the offset of the exchange with the lowest RTT. Keeping the
 * last four samples means a new exchange can replace a noisy old one without
 * keeping an unbounded history.
 *
 * Time is an argument, so the 30 s cadence and the reconnect trigger are
 * proved on the JVM with a virtual clock; nothing here touches Android.
 */
class TimeSyncExchange(
    private val intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    private val samplesRequired: Int = REQUIRED_SAMPLES,
    private val windowSize: Int = samplesRequired,
) {

    init {
        require(intervalMillis > 0L) { "time_sync interval must be positive: $intervalMillis" }
        require(samplesRequired >= 1) { "at least one sample is needed: $samplesRequired" }
        require(windowSize >= samplesRequired) { "the window cannot be smaller than the sample count" }
    }

    private val samples: ArrayDeque<TimeSyncSample> = ArrayDeque(windowSize)

    private var lastRequestAtMillis: Long? = null
    private var pendingT0: Long? = null

    /** Offset adopted from the lowest-RTT sample once enough exchanges completed, or `null`. */
    var adoptedOffsetMillis: Long? = null
        private set

    /** RTT of the last completed exchange, for diagnostics. */
    var lastRttMillis: Long? = null
        private set

    /** The samples in the current four-sample window, oldest first. */
    val completedSamples: List<TimeSyncSample> get() = samples.toList()

    /** How many exchanges have completed in this session. */
    var completedExchanges: Int = 0
        private set

    /** A new link is live: the next tick must ask immediately (E01-REQ-59). */
    fun onReconnect() {
        lastRequestAtMillis = null
        pendingT0 = null
    }

    /** The link dropped: an unanswered request belongs to the old link. */
    fun onLinkLost() {
        pendingT0 = null
    }

    /** `true` when a new request may go out at [nowMillis]. */
    fun isDue(nowMillis: Long): Boolean {
        val last = lastRequestAtMillis ?: return true
        return nowMillis - last >= intervalMillis
    }

    /**
     * Build the next request, or `null` when it is not due. `t0` is wrapped to
     * the 32-bit wire field; the full clock stays in [lastRequestAtMillis].
     */
    fun request(nowMillis: Long): TimeSyncPayload? {
        if (!isDue(nowMillis)) return null
        val t0 = nowMillis and WIRE_MASK
        pendingT0 = t0
        lastRequestAtMillis = nowMillis
        return TimeSyncPayload(t0Millis = t0, t1Millis = 0L)
    }

    /**
     * The primary answered. A response whose `t0` does not match the outstanding
     * request is a stale frame from an older attempt and is ignored. A pending
     * answer with `t1 == 0` is not an answer yet.
     */
    fun onResponse(payload: TimeSyncPayload, nowMillis: Long): TimeSyncSample? {
        val pending = pendingT0 ?: return null
        if (payload.t0Millis != pending) return null
        if (payload.t1Millis == 0L) return null
        pendingT0 = null
        val t3 = nowMillis and WIRE_MASK
        val rtt = (t3 - pending) and WIRE_MASK
        val offset = payload.t1Millis - (pending + rtt / 2L)
        val sample = TimeSyncSample(
            t0Millis = pending,
            t1Millis = payload.t1Millis,
            t3Millis = t3,
            rttMillis = rtt,
            offsetMillis = offset,
        )
        completedExchanges++
        lastRttMillis = rtt
        samples.addLast(sample)
        while (samples.size > windowSize) samples.removeFirst()
        if (completedExchanges >= samplesRequired && samples.size >= samplesRequired) {
            adoptedOffsetMillis = samples.minByOrNull { it.rttMillis }?.offsetMillis
        }
        return sample
    }

    companion object {
        /** E01-REQ-59: exchange while the session is live, every 30 s. */
        const val DEFAULT_INTERVAL_MILLIS: Long = 30_000L

        /** E01-REQ-60: four exchanges before the offset is chosen. */
        const val REQUIRED_SAMPLES: Int = 4

        private const val WIRE_MASK: Long = 0xFFFF_FFFFL
    }
}
