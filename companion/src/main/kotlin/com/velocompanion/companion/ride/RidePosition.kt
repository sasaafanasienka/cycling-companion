package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import kotlin.math.roundToInt

/**
 * One map point in the protocol's 1e-7 degree units. No speed, accuracy or
 * elapsed time: the position frame feeds the map only (E03-REQ-71).
 */
data class MapPoint(val latitudeE7: Int, val longitudeE7: Int) {
    val latitude: Double get() = latitudeE7 / 10_000_000.0
    val longitude: Double get() = longitudeE7 / 10_000_000.0
}

/**
 * One accepted primary `position` frame at the ride seam (E03-REQ-57..66).
 * Only geometry, sample time and the two declared flag bits are carried.
 */
data class PositionFrame(
    val latitudeE7: Int,
    val longitudeE7: Int,
    val sampledAtMillis: Long,
    val gapBefore: Boolean = false,
    val ownFix: Boolean = false,
)

/**
 * A connected part of the current ride line. A normal segment is a solid
 * polyline; a `gapBefore` frame starts a dashed two-point segment from the
 * previous point (E03-REQ-66).
 */
data class RideLineSegment(val points: List<MapPoint>, val dashed: Boolean)

/**
 * The in-memory map position of the current ride (E03-REQ-62..67): the last
 * known puck and the current line. It is never persisted (A-3).
 */
data class RideMapPosition(
    val puck: MapPoint? = null,
    val line: List<RideLineSegment> = emptyList(),
    /**
     * E03-REQ-92: the shown puck came from the companion's own GNSS fallback
     * (`ownFix = true`), not from a primary position frame.
     */
    val ownFix: Boolean = false,
    /**
     * E03-REQ-93: the first primary after fallback was >300 m from the shown
     * puck; the map band shows «позиция обновлена».
     */
    val positionUpdated: Boolean = false,
)

/**
 * Pure in-memory accumulator of the primary's position frames.
 *
 * Acceptance rules:
 * - own-fix frames are not drawn in S2 (own fix is S3, INV-14);
 * - a duplicate or out-of-order frame (sampledAt not newer than the last
 *   accepted one) is ignored, so it cannot add a second line point;
 * - a first accepted frame only places the puck (no zero-length line);
 * - an accepted frame with `gapBefore` draws a dashed segment from the
 *   previous point to the new one; following points continue a solid segment;
 * - a large jump is drawn as one segment between the two accepted points:
 *   no intermediate point is ever invented and missed samples are not
 *   backfilled.
 */
class RidePositionTracker {

    private var lastSample: PositionFrame? = null
    private var lastPoint: MapPoint? = null
    private val segments: MutableList<RideLineSegment> = mutableListOf()

    var state: RideMapPosition = RideMapPosition()
        private set

    /** Accepts [frame] when it is a newer non-own-fix sample; returns whether it was accepted. */
    fun accept(frame: PositionFrame): Boolean {
        if (frame.ownFix) return false
        val previous = lastSample
        if (previous != null && frame.sampledAtMillis <= previous.sampledAtMillis) return false

        val point = MapPoint(frame.latitudeE7, frame.longitudeE7)
        val previousPoint = lastPoint
        val updated = segments.toMutableList()
        if (previousPoint != null) {
            if (frame.gapBefore) {
                updated += RideLineSegment(listOf(previousPoint, point), dashed = true)
            } else {
                val tail = updated.lastOrNull()
                if (tail != null && !tail.dashed && tail.points.lastOrNull() == previousPoint) {
                    updated[updated.lastIndex] = tail.copy(points = tail.points + point)
                } else {
                    updated += RideLineSegment(listOf(previousPoint, point), dashed = false)
                }
            }
        }
        segments.clear()
        segments += updated
        lastSample = frame
        lastPoint = point
        state = RideMapPosition(puck = point, line = segments.toList())
        return true
    }

    /**
     * Ride end (E03-REQ-67): clear the line and its continuity, keep the last
     * puck so the map stays where it was. The next ride starts without a
     * segment from the previous ride's last point.
     */
    fun clearLine() {
        segments.clear()
        lastSample = null
        lastPoint = null
        state = state.copy(line = emptyList())
    }
}

/**
 * Render plan of the map position inside the band (E03-REQ-58..66, DESIGN.md
 * Nav band): camera target, solid/gap geometry and the selected tone's
 * route/puck/ring colours. Pure so the map behaviour is testable on the JVM.
 */
data class MapPositionPlan(
    val cameraTarget: MapPoint?,
    val zoom: Double,
    val solidLines: List<List<MapPoint>>,
    val dashedLines: List<List<MapPoint>>,
    val routeColor: Long,
    val puckColor: Long,
    val ringColor: Long,
)

object MapPositionRule {

    /** Ride line width and the puck/ring tokens of DESIGN.md `nav-band`. */
    const val LINE_WIDTH_DP: Float = 2f
    const val PUCK_DIAMETER_DP: Float = 18f
    const val PUCK_RING_DP: Float = 3f
    const val GAP_DASH_LENGTH_METERS: Double = 2.0

    /** Follow zoom once a position is known; no user gesture is needed. */
    const val RIDE_ZOOM: Double = 17.0

    /**
     * Top camera padding that puts the target at the puck zone centre
     * (62% of the band height): padded viewport centre = (top + H) / 2.
     */
    fun cameraTopPaddingPx(viewHeightPx: Int): Int {
        if (viewHeightPx <= 0) return 0
        val shift = (VeloDimens.PUCK_ZONE_CENTER_FRACTION - 0.5f) * 2f * viewHeightPx
        return shift.roundToInt().coerceAtLeast(0)
    }

    fun plan(position: RideMapPosition, tone: MapTone): MapPositionPlan {
        val style = MapStyles.forTone(tone)
        val solid = mutableListOf<List<MapPoint>>()
        val dashed = mutableListOf<List<MapPoint>>()
        position.line.forEach { segment ->
            if (segment.points.size < 2) return@forEach
            if (segment.dashed) dashed += segment.points else solid += segment.points
        }
        return MapPositionPlan(
            cameraTarget = position.puck,
            zoom = RIDE_ZOOM,
            solidLines = solid,
            dashedLines = dashed,
            routeColor = style.route,
            puckColor = style.puck,
            ringColor = style.background,
        )
    }
}
