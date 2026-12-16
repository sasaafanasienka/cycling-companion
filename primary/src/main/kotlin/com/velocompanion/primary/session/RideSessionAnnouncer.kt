package com.velocompanion.primary.session

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.RideSessionPayload

/**
 * Owns the per-ride 64-bit `sessionId` of `primary` and its `ride_session`
 * announcement (E01-REQ-108, ADR-015).
 *
 * The random value itself is injected ([newSessionId]); this class only decides
 * when a new id is created, when the current one is announced again, and what
 * happens when the CONTROL queue refuses the frame. A refused announcement
 * stays pending and is retried by the next [flush] — the link-state/tick
 * retry ADR-004 prescribes — while a repeated flush with nothing pending is a
 * no-op. The old id is dropped on [endSession], so the next ride starts with a
 * fresh value from the generator.
 */
class RideSessionAnnouncer(
    private val newSessionId: () -> ULong,
    private val nextSeq: () -> Int,
    private val enqueue: (Frame) -> Boolean,
) {

    private var sessionId: ULong? = null
    private var active: Boolean = false
    private var announcementPending: Boolean = false

    /** Ids already issued in this process: a later ride never reuses one (ADR-015). */
    private val issuedIds: MutableSet<ULong> = mutableSetOf()

    /** The id of the open ride, or `null` when no ride session is active. */
    val currentSessionId: ULong? get() = sessionId

    /** `true` while a ride session is open; a repeated start does not create a new id. */
    val isSessionActive: Boolean get() = active

    /** `true` while an announcement was requested but not yet accepted by the queue. */
    val hasPendingAnnouncement: Boolean get() = announcementPending

    /**
     * Open a new ride session and generate its id once. Calling this while a
     * session is already active returns the existing id and creates nothing.
     */
    @Synchronized
    fun startSession(): ULong {
        if (active) return checkNotNull(sessionId) { "an active session always has an id" }
        val generated = generateFresh()
        sessionId = generated
        active = true
        announcementPending = false
        return generated
    }

    /**
     * Draw from the injected generator until the id was never issued in this
     * process. The generator is random in production; the loop only protects
     * the "never reused within the process" rule against a repeat.
     */
    private fun generateFresh(): ULong {
        repeat(MAX_ID_DRAW_ATTEMPTS) {
            val candidate = newSessionId()
            if (issuedIds.add(candidate)) return candidate
        }
        error("session id generator repeated $MAX_ID_DRAW_ATTEMPTS ids")
    }

    /** Ask for a `ride_session` with the current id; repeated requests collapse into one. */
    @Synchronized
    fun requestAnnouncement(): Boolean {
        if (!active) return false
        announcementPending = true
        return true
    }

    /**
     * Try to enqueue the pending announcement. Returns `true` when nothing is
     * pending or the queue accepted it; `false` leaves it pending for a retry.
     */
    @Synchronized
    fun flush(): Boolean {
        if (!announcementPending) return true
        val id = sessionId ?: return false
        val frame = Frame(
            version = Version.V2_1,
            seq = nextSeq(),
            payload = RideSessionPayload(sessionId = id),
        )
        val accepted = enqueue(frame)
        if (accepted) announcementPending = false
        return accepted
    }

    /** Close the ride: the old id is never reused, and a pending announcement is dropped. */
    @Synchronized
    fun endSession() {
        active = false
        sessionId = null
        announcementPending = false
    }

    private companion object {
        /** Enough draws for a 64-bit random id without hiding a broken generator forever. */
        const val MAX_ID_DRAW_ATTEMPTS: Int = 16
    }
}
