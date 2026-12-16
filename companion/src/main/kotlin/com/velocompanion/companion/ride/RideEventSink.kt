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

    /** The speed stage changed; [resident] is the kind drawn at the change. */
    fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind)

    /** One rider setting changed to the fixed token [value]. */
    fun onSettings(key: String, value: String)

    /** One resting card placement, dp from the content top. */
    fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int)

    companion object {

        /** No measurement destination: used when a source has no journal attached. */
        val None: RideEventSink = object : RideEventSink {
            override fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long) = Unit
            override fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind) = Unit
            override fun onSettings(key: String, value: String) = Unit
            override fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) = Unit
        }
    }
}
