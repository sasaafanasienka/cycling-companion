package com.velocompanion.companion.ride

import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * E03 s02 pure position rules: only accepted primary position samples reach the
 * in-memory puck/line, `gapBefore` draws a dashed segment, duplicates and
 * out-of-order samples add nothing, and the camera/style plan follows the puck
 * and the selected map tone. No metrics, no persistence.
 */
class RidePositionTest {

    private fun frame(
        lat: Int,
        lon: Int,
        sampledAt: Long,
        gapBefore: Boolean = false,
        ownFix: Boolean = false,
    ) = PositionFrame(lat, lon, sampledAt, gapBefore, ownFix)

    @Test
    fun `first accepted position places the puck and creates no zero length line`() {
        val tracker = RidePositionTracker()
        assertTrue(tracker.accept(frame(539_006_000, 275_590_000, 1_000)))

        val state = tracker.state
        assertEquals(MapPoint(539_006_000, 275_590_000), state.puck)
        assertTrue(state.line.isEmpty(), "one point is not a line")
    }

    @Test
    fun `consecutive samples build one solid line and keep it in memory only`() {
        val tracker = RidePositionTracker()
        tracker.accept(frame(539_006_000, 275_590_000, 1_000))
        tracker.accept(frame(539_006_500, 275_591_200, 2_000))
        tracker.accept(frame(539_007_000, 275_592_400, 3_000))

        val state = tracker.state
        assertEquals(MapPoint(539_007_000, 275_592_400), state.puck)
        assertEquals(1, state.line.size)
        val line = state.line.single()
        assertFalse(line.dashed)
        assertEquals(
            listOf(
                MapPoint(539_006_000, 275_590_000),
                MapPoint(539_006_500, 275_591_200),
                MapPoint(539_007_000, 275_592_400),
            ),
            line.points,
        )
    }

    @Test
    fun `gapBefore draws a dashed segment from the previous point and later samples continue solid`() {
        val tracker = RidePositionTracker()
        tracker.accept(frame(539_006_000, 275_590_000, 1_000))
        tracker.accept(frame(539_006_500, 275_591_200, 2_000))
        tracker.accept(frame(539_020_000, 275_610_000, 3_000, gapBefore = true))
        tracker.accept(frame(539_020_500, 275_611_200, 4_000))

        val line = tracker.state.line
        assertEquals(3, line.size)
        assertFalse(line[0].dashed)
        assertEquals(
            listOf(MapPoint(539_006_000, 275_590_000), MapPoint(539_006_500, 275_591_200)),
            line[0].points,
        )
        assertTrue(line[1].dashed)
        assertEquals(
            listOf(MapPoint(539_006_500, 275_591_200), MapPoint(539_020_000, 275_610_000)),
            line[1].points,
            "the dashed gap runs from the previous point to the new point",
        )
        assertFalse(line[2].dashed)
        assertEquals(
            listOf(MapPoint(539_020_000, 275_610_000), MapPoint(539_020_500, 275_611_200)),
            line[2].points,
        )
    }

    @Test
    fun `duplicate and out of order frames are ignored and add no duplicate point`() {
        val tracker = RidePositionTracker()
        assertTrue(tracker.accept(frame(539_006_000, 275_590_000, 2_000)))
        assertTrue(tracker.accept(frame(539_006_500, 275_591_200, 3_000)))
        assertEquals(2, tracker.state.line.single().points.size)

        val unchanged = tracker.state
        assertFalse(tracker.accept(frame(539_006_500, 275_591_200, 3_000)), "same sample is a duplicate")
        assertFalse(tracker.accept(frame(539_006_600, 275_591_300, 3_000)), "same timestamp is not newer")
        assertFalse(tracker.accept(frame(539_006_700, 275_591_400, 2_500)), "older sample is stale")
        assertEquals(unchanged, tracker.state)
        assertEquals(2, tracker.state.line.single().points.size)
    }

    @Test
    fun `an ownFix frame is not drawn and cannot add a line point in this story`() {
        val tracker = RidePositionTracker()
        tracker.accept(frame(539_006_000, 275_590_000, 1_000))
        val before = tracker.state

        assertFalse(tracker.accept(frame(540_000_000, 280_000_000, 2_000, ownFix = true)))
        assertEquals(before, tracker.state, "own fix belongs to S3; S2 keeps INV-14")
    }

    @Test
    fun `a jump over 300 m adds only the two accepted endpoints with no invented points`() {
        val tracker = RidePositionTracker()
        tracker.accept(frame(539_006_000, 275_590_000, 1_000))
        // ~4.5 km north and ~3.4 km east: a >300 m jump. Neither intermediate
        // nor backfilled samples may be invented (ADR-007, E03-REQ-64/66).
        tracker.accept(frame(543_500_000, 310_000_000, 2_000, gapBefore = true))

        val line = tracker.state.line.single()
        assertEquals(2, line.points.size)
        assertEquals(
            listOf(MapPoint(539_006_000, 275_590_000), MapPoint(543_500_000, 310_000_000)),
            line.points,
        )
        assertTrue(tracker.state.puck == MapPoint(543_500_000, 310_000_000))
    }

    @Test
    fun `ride end clears the line and continuity but keeps the last puck`() {
        val tracker = RidePositionTracker()
        tracker.accept(frame(539_006_000, 275_590_000, 1_000))
        tracker.accept(frame(539_006_500, 275_591_200, 2_000))
        tracker.clearLine()

        assertEquals(MapPoint(539_006_500, 275_591_200), tracker.state.puck, "the map stays at the last puck")
        assertTrue(tracker.state.line.isEmpty(), "the ride line is cleared at ride end")

        assertTrue(tracker.accept(frame(539_007_000, 275_592_400, 1_000)))
        assertTrue(tracker.state.line.isEmpty(), "a new ride does not connect to the previous ride's puck")
    }

    @Test
    fun `plan centers the camera on the puck and uses the tone route and puck tokens`() {
        val position = RideMapPosition(
            puck = MapPoint(539_006_000, 275_590_000),
            line = listOf(
                RideLineSegment(
                    listOf(MapPoint(539_006_000, 275_590_000), MapPoint(539_006_500, 275_591_200)),
                    dashed = false,
                ),
                RideLineSegment(
                    listOf(MapPoint(539_006_500, 275_591_200), MapPoint(539_020_000, 275_610_000)),
                    dashed = true,
                ),
            ),
        )

        val dark = MapPositionRule.plan(position, MapTone.Dark)
        assertEquals(position.puck, dark.cameraTarget)
        assertEquals(1, dark.solidLines.size)
        assertEquals(1, dark.dashedLines.size)
        assertEquals(MapPositionRule.RIDE_ZOOM, dark.zoom)
        assertEquals(MapStyles.Dark.route, dark.routeColor)
        assertEquals(MapStyles.Dark.puck, dark.puckColor)
        assertEquals(MapStyles.Dark.background, dark.ringColor)
        assertEquals(2f, MapPositionRule.LINE_WIDTH_DP)
        assertEquals(18f, MapPositionRule.PUCK_DIAMETER_DP)
        assertEquals(3f, MapPositionRule.PUCK_RING_DP)

        val light = MapPositionRule.plan(position, MapTone.Light)
        assertEquals(MapStyles.Light.route, light.routeColor)
        assertEquals(MapStyles.Light.puck, light.puckColor)
        assertEquals(MapStyles.Light.background, light.ringColor)
    }

    @Test
    fun `the puck and camera target sit in the reserved puck zone at both band heights`() {
        listOf(234, 192).forEach { bandHeightDp ->
            val zone = MapBand.puckZone(360f, bandHeightDp)
            val zoneCenterY = (zone.topDp + zone.bottomDp) / 2f
            assertEquals(0.62f * bandHeightDp, zoneCenterY, 0.01f, "reserved zone centre is at 62%")

            // The camera padding puts the target at 62% of the band height.
            val viewHeightPx = bandHeightDp * 3
            val padding = MapPositionRule.cameraTopPaddingPx(viewHeightPx)
            val targetY = (padding + viewHeightPx) / 2f
            assertEquals(0.62f * viewHeightPx, targetY, 0.51f, "target renders on the zone centre")

            val mapCenterY = bandHeightDp / 2f
            assertTrue(
                abs(zoneCenterY - mapCenterY) + MapPositionRule.PUCK_DIAMETER_DP / 2f <=
                    zone.heightDp / 2f,
                "even without padding the map centre puck stays fully inside the 56dp zone at $bandHeightDp dp",
            )
        }
    }
}
