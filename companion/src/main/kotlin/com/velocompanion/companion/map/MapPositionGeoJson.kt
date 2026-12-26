package com.velocompanion.companion.map

import com.velocompanion.companion.ride.MapPoint
import com.velocompanion.companion.ride.MapPositionRule
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Deterministic GeoJSON for the in-memory ride line (E03-REQ-64..66).
 *
 * Solid and gap parts are separate FeatureCollections. A normal line is one
 * solid polyline; a `gapBefore` line is split into short dash pieces along the
 * segment from the previous point to the new point, so the gap is drawn dashed
 * by geometry (the OpenGL MapLibre renderer ignored the line-dasharray paint
 * property in the emulator evidence run). Coordinates are GeoJSON
 * `[longitude, latitude]` pairs; a line with fewer than two points is omitted.
 * No map data, URL or network access lives here.
 */
object MapPositionGeoJson {

    const val EMPTY: String = """{"type":"FeatureCollection","features":[]}"""

    fun solid(lines: List<List<MapPoint>>): String = featureCollection(lines.filter { it.size >= 2 })

    fun gap(lines: List<List<MapPoint>>): String = featureCollection(dashes(lines))

    /** The dash pieces of the `gapBefore` lines, in the map's E7 units. */
    fun dashes(lines: List<List<MapPoint>>): List<List<MapPoint>> {
        val pieces = mutableListOf<List<MapPoint>>()
        lines.filter { it.size >= 2 }.forEach { line ->
            for (index in 0 until line.size - 1) {
                val from = line[index]
                val to = line[index + 1]
                val length = distanceMeters(from, to)
                if (length <= 0.0) continue
                val dash = MapPositionRule.GAP_DASH_LENGTH_METERS
                val period = dash * 2.0
                var offset = 0.0
                while (offset < length) {
                    val end = min(offset + dash, length)
                    val startPoint = interpolate(from, to, offset / length)
                    val endPoint = interpolate(from, to, end / length)
                    if (startPoint != endPoint) pieces += listOf(startPoint, endPoint)
                    offset += period
                }
            }
        }
        return pieces
    }

    private fun featureCollection(lines: List<List<MapPoint>>): String {
        val valid = lines.filter { it.size >= 2 }
        if (valid.isEmpty()) return EMPTY
        val coordinates = valid.joinToString(",") { line ->
            "[" + line.joinToString(",") { point ->
                "[${point.longitude},${point.latitude}]"
            } + "]"
        }
        return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},""" +
            """"geometry":{"type":"MultiLineString","coordinates":[$coordinates]}}]}"""
    }

    private fun distanceMeters(from: MapPoint, to: MapPoint): Double {
        val dLat = (to.latitude - from.latitude) * METERS_PER_DEGREE
        val meanLat = Math.toRadians((from.latitude + to.latitude) / 2.0)
        val dLon = (to.longitude - from.longitude) * METERS_PER_DEGREE * cos(meanLat)
        return sqrt(dLat * dLat + dLon * dLon)
    }

    private fun interpolate(from: MapPoint, to: MapPoint, fraction: Double): MapPoint = MapPoint(
        latitudeE7 = from.latitudeE7 + ((to.latitudeE7 - from.latitudeE7) * fraction).roundToInt(),
        longitudeE7 = from.longitudeE7 + ((to.longitudeE7 - from.longitudeE7) * fraction).roundToInt(),
    )

    private const val METERS_PER_DEGREE: Double = 111_320.0
}
