package com.velocompanion.companion.ride

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * The companion's own GNSS source for `minimal-fallback` (E03-REQ-78..95).
 *
 * It is a position source only: its frames are marked `ownFix = true` and end
 * at the map puck. Nothing in this seam touches metrics, the ride line or the
 * journal (INV-13, INV-14, INV-15).
 */
interface OwnFixSource {

    /** Own-fix position samples with `ownFix = true` and monotonic sample times. */
    val fixes: Flow<PositionFrame>

    /** Start the platform location source; idempotent and permission-guarded. */
    fun start()

    /** Stop the platform location source; idempotent. */
    fun stop()
}

/** Source used when no own GNSS is wired (tests, previews and non-fallback builds). */
object NoOwnFixSource : OwnFixSource {
    override val fixes: Flow<PositionFrame> = emptyFlow()
    override fun start() = Unit
    override fun stop() = Unit
}

/**
 * Guarded foreground-service power seam of the own fallback (ADR-010,
 * E03-REQ-86/87). `true` means the mode is active, the link is down and
 * location is granted, so the one FGS must include the `location` type.
 */
fun interface FallbackPowerPort {
    fun setLocationFallback(active: Boolean)
}

/** Pure rules of the own-fix fallback, testable on the JVM without Android. */
object OwnFixRule {

    /** ADR-007 / E03-REQ-93: a first primary farther than this jumps without animation. */
    const val RETURN_JUMP_METERS: Double = 300.0

    private const val EARTH_RADIUS_METERS: Double = 6_371_000.0

    /**
     * E03-REQ-78, 86, 88: the own GNSS runs only while the mode is active, the
     * BLE link is down and location permission is granted.
     */
    fun shouldRun(fallbackActive: Boolean, linkUp: Boolean, location: RideAccess): Boolean =
        fallbackActive && !linkUp && location is RideAccess.Granted

    /**
     * E03-REQ-93: true only when the shown puck and the first primary after
     * fallback are more than 300 m apart. A missing point never triggers.
     */
    fun returnJumpIsLarge(shown: MapPoint?, next: MapPoint?): Boolean {
        if (shown == null || next == null) return false
        return distanceMeters(shown, next) > RETURN_JUMP_METERS
    }

    /** Great-circle distance in metres between two E7 map points. */
    fun distanceMeters(from: MapPoint, to: MapPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val a = sin(dLat / 2.0).pow(2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0).pow(2)
        return 2.0 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
