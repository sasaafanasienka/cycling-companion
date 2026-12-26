package com.velocompanion.companion.ride

/** E02-REQ-145: a frame's new values must be drawn within this many milliseconds of apply. */
const val DRAW_IN_STEP_MS: Long = 32L

/**
 * Measurement seam of the ride screen (E02-REQ-145..151, INV-7).
 *
 * The session reports facts, never a measurement destination: the live source
 * forwards them to the local session journal, while a fake source and the JVM
 * tests can observe or ignore them. No implementation sends anything off the
 * device.
 */
interface RideEventSink {

    /** New values of [frame] were drawn at [drawAtMillis] (companion monotonic clock). */
    fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long)

    /**
     * An accepted position frame was drawn on the map at [drawAtMillis]
     * (companion monotonic clock; E03-REQ-72..76). Only timestamps are passed:
     * no coordinate or position-derived value can enter a journal line.
     */
    fun onPositionDraw(frame: PositionFrame, drawAtMillis: Long) = Unit

    /** The speed stage changed; [resident] is the kind drawn at the change. */
    fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind)

    /** One rider setting changed to the fixed token [value]. */
    fun onSettings(key: String, value: String)

    /** One resting card placement, dp from the content top. */
    fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int)

    /**
     * The rider sent a transport command and the outbound queue accepted it
     * (E05-REQ-73, 82). [cmdId] is the protocol `commandId` byte;
     * [tappedAtMillis] is the companion monotonic send moment.
     */
    fun onMediaTap(cmdId: Int, tappedAtMillis: Long)

    /**
     * A notification-zone card reached full opacity (E04-REQ-122, 127).
     * [kind] is the fixed token `posted`, `call` or `missed_call`.
     */
    fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long)

    /**
     * A card that had reached full opacity hid (E04-REQ-123, 127).
     * [reason] is the fixed token `timer`, `swipe`, `removed` or `preempted`.
     */
    fun onNotificationHidden(notifId: Int, shownAtMillis: Long, hiddenAtMillis: Long, reason: String)

    companion object {

        /** No measurement destination: used when a source has no journal attached. */
        val None: RideEventSink = object : RideEventSink {
            override fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long) = Unit
            override fun onPositionDraw(frame: PositionFrame, drawAtMillis: Long) = Unit
            override fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind) = Unit
            override fun onSettings(key: String, value: String) = Unit
            override fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) = Unit
            override fun onMediaTap(cmdId: Int, tappedAtMillis: Long) = Unit
            override fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long) = Unit
            override fun onNotificationHidden(
                notifId: Int,
                shownAtMillis: Long,
                hiddenAtMillis: Long,
                reason: String,
            ) = Unit
        }
    }
}
