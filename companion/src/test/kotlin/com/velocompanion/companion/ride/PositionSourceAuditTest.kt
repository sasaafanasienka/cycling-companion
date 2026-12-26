package com.velocompanion.companion.ride

import java.io.File
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * E03-REQ-57..77 boundary scans: the position path is memory-only (no Room,
 * GPX, file, history or DB), carries no metric fields, feeds no ride metric,
 * and its draw event carries timestamps only. MapLibre usage stays in the map
 * package (checked by `MapSourceAuditTest`).
 */
class PositionSourceAuditTest {

    private fun projectFile(relative: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }

    private fun source(relative: String): String =
        projectFile(relative).readText(Charsets.UTF_8)

    private fun body(text: String, marker: String): String {
        val start = text.indexOf(marker)
        assertTrue(start >= 0, "missing $marker")
        val open = text.indexOf('{', start)
        val end = text.indexOf("\n    }", open)
        assertTrue(open >= 0 && end > open, "could not delimit $marker")
        return text.substring(open + 1, end)
    }

    @Test
    fun `position model and line are memory only with no persistence`() {
        val files = listOf(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/RidePosition.kt",
            "companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt",
            "companion/src/main/kotlin/com/velocompanion/companion/map/MapPositionGeoJson.kt",
            "companion/src/main/kotlin/com/velocompanion/companion/map/MapPositionLayers.kt",
        )
        val forbidden = listOf(
            "androidx.room",
            "Room",
            "SQLiteDatabase",
            "openOrCreateDatabase",
            "java.io",
            "File(",
            "SharedPreferences",
            "DataStore",
            "GPX",
            "gpx",
            "writeText",
        )
        files.forEach { relative ->
            val text = source(relative)
            forbidden.forEach { token ->
                assertFalse(
                    text.contains(token),
                    "$relative must keep the ride line in memory only (E03-REQ-64, A-3): $token",
                )
            }
        }
    }

    @Test
    fun `position model has no speed distance accuracy or metric fields`() {
        val model = source("companion/src/main/kotlin/com/velocompanion/companion/ride/RidePosition.kt")
        listOf(
            "TelemetryFrame",
            "RideMetrics",
            "SpeedStage",
            "speedCentimetersPerSecond",
            "accuracyDecimeters",
            "speedKmh",
            "distanceMeters",
            "elapsedMillis",
            "averageKmh",
        ).forEach { token ->
            assertFalse(model.contains(token), "RidePosition must not contain $token (E03-REQ-71)")
        }
        val frameFields = PositionFrame::class.java.declaredFields
            .map { it.name }
            .filterNot { it.startsWith("$") }
            .toSet()
        assertTrue(frameFields.containsAll(setOf("latitudeE7", "longitudeE7", "sampledAtMillis", "gapBefore", "ownFix")))
        assertTrue(frameFields.none { it.contains("speed") || it.contains("accuracy") || it.contains("metric") })
    }

    @Test
    fun `feed forwards position geometry and flags only and never a metric`() {
        val feed = body(
            source("companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt"),
            "private fun onPosition(payload: PositionPayload) {",
        )
        listOf(
            "speedCentimetersPerSecond",
            "accuracyDecimeters",
            "fixQuality",
            "TelemetryFrame",
            "onTelemetry",
            "journal",
            "metrics",
        ).forEach { token ->
            assertFalse(feed.contains(token), "feed onPosition must not use $token (E03-REQ-71)")
        }
        listOf("latitudeE7", "longitudeE7", "sampledAtMillis", "gapBefore", "ownFix").forEach { token ->
            assertTrue(feed.contains(token), "feed onPosition forwards $token")
        }
    }

    @Test
    fun `session position handler never touches a ride metric or telemetry draw`() {
        val session = source("companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt")
        val handler = body(session, "fun onPositionFrame(frame: PositionFrame) {")
        listOf(
            "speed",
            "metrics",
            "distance",
            "elapsed",
            "average",
            "stale",
            "onFrame(",
            "events.onDraw",
            "onDrawn",
            "TelemetryFrame",
            "events.onStage",
        ).forEach { token ->
            assertFalse(handler.contains(token), "onPositionFrame must not touch $token (E03-REQ-71)")
        }
        assertTrue(handler.contains("positionTracker.accept(frame)"))
        assertTrue(handler.contains("events.onPositionDraw") || handler.contains("pendingPositionDraws"))
    }

    @Test
    fun `journal position draw uses timestamps only and the map puck uses the reserved zone tokens`() {
        val journal = body(
            source("companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt"),
            "fun onPositionDraw(sampledAtMillis: Long, drawAtMillis: Long) {",
        )
        listOf("latitude", "longitude", "speed", "accuracy", "fixQuality", "ownFix").forEach { token ->
            assertFalse(journal.contains(token), "position_draw must stay timestamp-only (E03-REQ-74)")
        }
        assertTrue(journal.contains("JournalEvent.POSITION_DRAW"))
        listOf("sampleAt", "drawAt", "latencyMs").forEach { token ->
            assertTrue(journal.contains(token), "position_draw carries $token")
        }
        assertFalse(journal.contains("first_draw"), "first_draw stays telemetry-only")

        val slot = source("companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt")
        assertTrue(slot.contains("MapPositionRule.PUCK_DIAMETER_DP"))
        assertTrue(slot.contains("MapPositionRule.PUCK_RING_DP"))
        assertTrue(slot.contains("MAP_PUCK_TAG"))
        assertTrue(slot.contains("contentAlignment = Alignment.Center"))
        val screen = source("companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt")
        assertTrue(screen.contains("puck = state.mapPosition.puck"))
        val layers = source("companion/src/main/kotlin/com/velocompanion/companion/map/MapPositionLayers.kt")
        assertTrue(layers.contains("MapPositionRule.LINE_WIDTH_DP"))
        assertTrue(layers.contains("MapPositionGeoJson.gap"))
        assertTrue(layers.contains("MapPositionRule.cameraTopPaddingPx"))
        assertTrue(layers.contains("moveCamera"))
        val geoJson = source("companion/src/main/kotlin/com/velocompanion/companion/map/MapPositionGeoJson.kt")
        assertTrue(geoJson.contains("GAP_DASH_LENGTH_METERS"))
        assertTrue(geoJson.contains("fun dashes("))
    }
}
