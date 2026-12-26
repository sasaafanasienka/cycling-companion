package com.velocompanion.companion.map

import com.velocompanion.companion.ride.MapPoint
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * E03-REQ-64..66: the in-memory line becomes deterministic GeoJSON
 * `[longitude, latitude]` MultiLineStrings for the solid and geometry-dashed
 * gap layers; a stale/duplicate point never reaches GeoJSON because the
 * tracker rejected it, and a single point is not a line.
 */
class MapPositionGeoJsonTest {

    private val a = MapPoint(100_000_000, 200_000_000)
    private val b = MapPoint(110_000_000, 210_000_000)
    private val c = MapPoint(120_000_000, 220_000_000)

    @Test
    fun `solid lines become a MultiLineString in longitude latitude order`() {
        val expected =
            """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},""" +
                """"geometry":{"type":"MultiLineString","coordinates":[[[20.0,10.0],[21.0,11.0]]]}}]}"""
        assertEquals(expected, MapPositionGeoJson.solid(listOf(listOf(a, b))))
    }

    @Test
    fun `gap splits its two-point line into dash pieces from the previous point`() {
        // 0.00004 degrees of latitude is ~4.45 m at the equator: one full 2 m
        // dash, a 2 m gap, then the remaining 0.45 m dash up to the endpoint.
        val from = MapPoint(0, 0)
        val to = MapPoint(400, 0)
        val pieces = MapPositionGeoJson.dashes(listOf(listOf(from, to)))
        assertEquals(2, pieces.size)
        assertEquals(listOf(MapPoint(0, 0), MapPoint(180, 0)), pieces[0])
        assertEquals(listOf(MapPoint(359, 0), MapPoint(400, 0)), pieces[1])
        assertEquals(MapPoint(0, 0), pieces.first().first(), "the dashed gap starts at the previous point")
        assertEquals(MapPoint(400, 0), pieces.last().last(), "the dashed gap reaches the new point")

        val gap = MapPositionGeoJson.gap(listOf(listOf(from, to)))
        assertTrue(gap.contains("""[[0.0,0.0],[0.0,1.8E-5]]"""))
        assertTrue(gap.contains("""[[0.0,3.59E-5],[0.0,4.0E-5]]"""))
    }

    @Test
    fun `empty and single-point inputs produce an empty FeatureCollection`() {
        assertEquals(MapPositionGeoJson.EMPTY, MapPositionGeoJson.solid(emptyList()))
        assertEquals(MapPositionGeoJson.EMPTY, MapPositionGeoJson.solid(listOf(listOf(a))))
        assertEquals(MapPositionGeoJson.EMPTY, MapPositionGeoJson.gap(emptyList()))
    }

    @Test
    fun `several solid points stay one line and a single point is not drawn`() {
        val solid = MapPositionGeoJson.solid(listOf(listOf(a, b, c)))
        assertEquals(
            """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},""" +
                """"geometry":{"type":"MultiLineString","coordinates":[[[20.0,10.0],[21.0,11.0],[22.0,12.0]]]}}]}""",
            solid,
        )
        assertEquals(MapPositionGeoJson.EMPTY, MapPositionGeoJson.gap(listOf(listOf(a))))
    }
}
