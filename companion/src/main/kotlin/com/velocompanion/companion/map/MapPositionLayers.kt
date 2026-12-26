package com.velocompanion.companion.map

import com.velocompanion.companion.ride.MapPositionPlan
import com.velocompanion.companion.ride.MapPositionRule
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource

/**
 * Draws the ride line and moves the camera to the latest puck (E03-REQ-58..66).
 *
 * The renderer stays in the map package (E03-REQ-20). Both line layers are
 * map-local: the solid layer carries the 2dp route colour of the selected
 * tone; the gap layer carries the same width/colour over dash pieces built in
 * [MapPositionGeoJson]. The camera target is the puck and the top padding
 * places it on the reserved zone centre (62% of the band height) so the puck
 * overlay in `MapBandSlot` and the line endpoint coincide. No URL, tile
 * source or network code lives here.
 */
internal object MapPositionLayers {

    const val SOLID_SOURCE_ID: String = "ride-line-solid"
    const val GAP_SOURCE_ID: String = "ride-line-gap"
    const val SOLID_LAYER_ID: String = "ride-line-solid-layer"
    const val GAP_LAYER_ID: String = "ride-line-gap-layer"

    fun apply(map: MapLibreMap, style: Style, plan: MapPositionPlan, viewHeightPx: Int) {
        ensureLayers(style)
        (style.getSource(SOLID_SOURCE_ID) as? GeoJsonSource)
            ?.setGeoJson(MapPositionGeoJson.solid(plan.solidLines))
        (style.getSource(GAP_SOURCE_ID) as? GeoJsonSource)
            ?.setGeoJson(MapPositionGeoJson.gap(plan.dashedLines))

        val routeColor = plan.routeColor.toInt()
        (style.getLayer(SOLID_LAYER_ID) as? LineLayer)?.setProperties(
            PropertyFactory.lineColor(routeColor),
            PropertyFactory.lineWidth(MapPositionRule.LINE_WIDTH_DP),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
        (style.getLayer(GAP_LAYER_ID) as? LineLayer)?.setProperties(
            PropertyFactory.lineColor(routeColor),
            PropertyFactory.lineWidth(MapPositionRule.LINE_WIDTH_DP),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )

        val target = plan.cameraTarget ?: return
        if (viewHeightPx > 0) {
            @Suppress("DEPRECATION") // MapLibre 13.8 exposes only setPadding for camera offset.
            map.setPadding(0, MapPositionRule.cameraTopPaddingPx(viewHeightPx), 0, 0)
        }
        map.moveCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(target.latitude, target.longitude),
                plan.zoom,
            ),
        )
    }

    private fun ensureLayers(style: Style) {
        if (style.getSource(SOLID_SOURCE_ID) != null) return
        style.addSource(GeoJsonSource(SOLID_SOURCE_ID, MapPositionGeoJson.EMPTY))
        style.addSource(GeoJsonSource(GAP_SOURCE_ID, MapPositionGeoJson.EMPTY))
        style.addLayer(LineLayer(SOLID_LAYER_ID, SOLID_SOURCE_ID))
        style.addLayer(LineLayer(GAP_LAYER_ID, GAP_SOURCE_ID))
    }
}
