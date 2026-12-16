package com.velocompanion.primary.session

import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.Frame
import kotlinx.coroutines.CoroutineScope

/** What a call to [RideSessionController.sync] did to the ride stream. */
enum class RideSessionSync {

    /** Nothing changed: the session is already streaming on this link or is not ready. */
    None,

    /** A new ride session started with a new id. */
    Started,

    /** The same ride was restored on a new link with the immediate duplicate. */
    Duplicated,
}

/**
 * Pure ride-session lifecycle for `primary` (E01-REQ-63..67, E01-REQ-108,
 * ADR-015): one id per ride, the 1 Hz [RideStreamer], the reconnect duplicate
 * and the ordering of `ride_session` before the first telemetry and before the
 * duplicate.
 *
 * The Android graph only supplies the seams: the injectable id generator, the
 * shared frame sequence counter, the stream sender and the CONTROL enqueue that
 * returns whether the queue accepted the frame. The class is JVM-testable over
 * a loopback transport without a device.
 *
 * `ready` means the identity is confirmed, the link is `Live` and the peer's
 * `hello` has negotiated a compatible schema; until then neither a session nor
 * a frame starts. `peerSupportsRideSession` is effective version 2.1; with a
 * v2.0 peer the stream runs and the id is still generated for `primary`'s own
 * use, but no `ride_session` is queued.
 */
class RideSessionController(
    scope: CoroutineScope,
    private val clock: MonotonicClock,
    metrics: RideMetricsEngine,
    nextSeq: () -> Int,
    private val sendStream: (Frame) -> Unit,
    private val enqueueAnnouncement: (Frame) -> Boolean,
    private val newSessionId: () -> ULong,
    tickMillis: Long = RideStreamer.TICK_MILLIS,
    /** Journal hook: one call when a new ride id is created, with its start moment. */
    private val onSessionStarted: (sessionId: ULong, monoMillis: Long) -> Unit = { _, _ -> },
    /** Journal hook: one call when the open ride closes with `ride_end`. */
    private val onSessionEnded: (sessionId: ULong, monoMillis: Long) -> Unit = { _, _ -> },
) {

    private val streamer = RideStreamer(
        scope = scope,
        clock = clock,
        metrics = metrics,
        nextSeq = nextSeq,
        send = sendStream,
        tickMillis = tickMillis,
    )

    private val announcer = RideSessionAnnouncer(
        newSessionId = newSessionId,
        nextSeq = nextSeq,
        enqueue = enqueueAnnouncement,
    )

    private var rideEnded: Boolean = false
    private var streamedLink: Any? = null

    /** `true` while the ride stream is live. */
    val isActive: Boolean get() = streamer.isActive

    /**
     * `true` when the streamer is active and its current link is [link]'s true
     * identity, i.e. [sync] already announced/deduplicated on that link. The
     * graph uses this to stop ordinary 1 Hz ticks from overtaking `ride_session`
     * while a reconnect is still waiting for the peer `hello`.
     */
    @Synchronized
    fun isStreamingOn(link: Any): Boolean = streamer.isActive && streamedLink === link

    /** The id of the open ride, or `null` when none is open. */
    val currentSessionId: ULong? get() = announcer.currentSessionId

    /** `true` while a `ride_session` waits for the CONTROL queue to accept it. */
    val hasPendingAnnouncement: Boolean get() = announcer.hasPendingAnnouncement

    /**
     * Bring the stream in step with the current link facts (called on `Live`,
     * on a compatible `hello` and on the identity tick).
     *
     * A new session creates the id and queues `ride_session` before the
     * streamer's first telemetry; a new live link of an existing session queues
     * the same id before the reconnect duplicate. A refused announcement leaves
     * the pending flag set, so the next tick tries again. An already ended ride
     * is not restarted until [onStartRequested].
     */
    @Synchronized
    fun sync(
        nowMillis: Long,
        link: Any,
        ready: Boolean,
        peerSupportsRideSession: Boolean,
    ): RideSessionSync {
        if (!ready || rideEnded) return RideSessionSync.None

        if (streamer.isActive) {
            if (streamedLink !== link) {
                streamedLink = link
                if (peerSupportsRideSession) {
                    announcer.requestAnnouncement()
                    announcer.flush()
                }
                streamer.duplicateNow(nowMillis, gapBefore = true)
                return RideSessionSync.Duplicated
            }
            if (peerSupportsRideSession) {
                announcer.flush()
            }
            return RideSessionSync.None
        }

        streamedLink = link
        val sessionId = announcer.startSession()
        onSessionStarted(sessionId, nowMillis)
        if (peerSupportsRideSession) {
            announcer.requestAnnouncement()
            announcer.flush()
        }
        streamer.start(nowMillis)
        return RideSessionSync.Started
    }

    /** The link dropped: the session and its id survive, the next `Live` duplicates. */
    @Synchronized
    fun onLinkLost() {
        streamedLink = null
    }

    /** `ride_control(start)` or a fresh pair: a finished ride may open again. */
    @Synchronized
    fun onStartRequested() {
        rideEnded = false
    }

    /**
     * End the ride: queue the outgoing `ride_control(end)` before stopping the
     * stream when [notifyPeer], close the id and refuse to start by itself.
     */
    @Synchronized
    fun end(notifyPeer: Boolean, nowMillis: Long = clock.nowMillis()) {
        rideEnded = true
        streamedLink = null
        val closingId = announcer.currentSessionId
        if (streamer.isActive) {
            streamer.end(notifyPeer = notifyPeer, nowMillis = nowMillis)
        }
        announcer.endSession()
        if (closingId != null) {
            onSessionEnded(closingId, nowMillis)
        }
    }
}
