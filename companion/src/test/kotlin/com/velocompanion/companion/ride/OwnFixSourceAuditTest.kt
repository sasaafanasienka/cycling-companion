package com.velocompanion.companion.ride

import java.io.File
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * E03 s03 boundary scans (E03-REQ-83..85, 94; INV-13, INV-14, INV-15): the own
 * fix is a position-only path that ends at the puck. It cannot enter metrics,
 * the ride line or the journal, and the >300 m return stays instant.
 */
class OwnFixSourceAuditTest {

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

    private val ride = "companion/src/main/kotlin/com/velocompanion/companion/ride/"
    private val journal = "companion/src/main/kotlin/com/velocompanion/companion/journal/"

    @Test
    fun `own fix handler never touches metrics telemetry journal or the primary tracker`() {
        val session = source(ride + "RideSession.kt")
        val handler = body(session, "private fun onOwnFixFrame(frame: PositionFrame) {")
        listOf(
            "metrics",
            "RideMetrics",
            "speed",
            "distance",
            "elapsed",
            "average",
            "stale",
            "onFrame(",
            "TelemetryFrame",
            "positionTracker",
            "events.onDraw",
            "events.onPositionDraw",
            "pendingPositionDraws",
            "onDrawn",
            "events.onStage",
        ).forEach { token ->
            assertFalse(handler.contains(token), "onOwnFixFrame must not use $token (INV-13/15)")
        }
        assertTrue(handler.contains("frame.ownFix"))
        assertTrue(handler.contains("OwnFixRule.shouldRun"))
    }

    @Test
    fun `own fix rule carries no metric protocol or journal vocabulary`() {
        val ownRule = source(ride + "OwnFix.kt")
        listOf(
            "com.velocompanion.protocol",
            "TelemetryFrame",
            "RideMetrics",
            "speedKmh",
            "speedCentimetersPerSecond",
            "elapsedMillis",
            "averageKmh",
            "onDraw",
            "onPositionDraw",
            "Journal",
        ).forEach { token ->
            assertFalse(ownRule.contains(token), "OwnFix.kt must not contain $token")
        }
        assertTrue(ownRule.contains("fallbackActive && !linkUp"))
    }

    @Test
    fun `own fix never becomes a ride line point and the journal has no own fix event`() {
        val position = source(ride + "RidePosition.kt")
        assertTrue(
            position.contains("if (frame.ownFix) return false"),
            "the primary line tracker rejects own-fix frames (E03-REQ-94)",
        )
        assertTrue(position.contains("val ownFix: Boolean = false"))
        val journalFiles = projectFile(journal).walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        assertTrue(journalFiles.isNotEmpty(), "the journal package exists")
        journalFiles.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            listOf("ownFix", "own_fix", "ownfix").forEach { token ->
                assertFalse(text.contains(token, ignoreCase = true), "${file.name} has no own-fix journal event")
            }
        }
        // The own-fix puck ends at the map; it is not a source for speed/distance/time.
        val metrics = source(ride + "RideMetrics.kt")
        assertFalse(metrics.contains("ownFix"), "RideMetrics has no own-fix input")
    }

    @Test
    fun `the position updated caption lives only in the map slot and the camera never animates`() {
        val slot = source(ride + "ui/MapBandSlot.kt")
        assertTrue(slot.contains("RideCopy.POSITION_UPDATED"))
        assertTrue(slot.contains("MAP_POSITION_UPDATED_TAG"))
        assertTrue(slot.contains("positionUpdated"))
        val screen = source(ride + "ui/RideScreen.kt")
        assertTrue(screen.contains("positionUpdated = state.mapPosition.positionUpdated"))
        val layers = source("companion/src/main/kotlin/com/velocompanion/companion/map/MapPositionLayers.kt")
        assertTrue(layers.contains("moveCamera"), "the return centers instantly")
        assertFalse(layers.contains("animateCamera"), "no animated >300 m jump")
    }

    @Test
    fun `location is requested only through onboarding and the fgs reads the guarded flag`() {
        val activity = source("companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt")
        assertTrue(activity.contains("fallbackLocationPermissions()"))
        val onboarding = source(
            "companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt",
        )
        assertTrue(onboarding.contains("fun fallbackLocationPermissions()"))
        assertTrue(onboarding.contains("RuntimePermissions.ACCESS_FINE_LOCATION"))
        assertTrue(onboarding.contains("RuntimePermissions.ACCESS_COARSE_LOCATION"))
        val service = source("companion/src/main/kotlin/com/velocompanion/companion/app/CompanionLinkService.kt")
        assertTrue(service.contains("CompanionRideRuntime.fallbackLocationActive"))
        assertTrue(service.contains("companionForegroundServiceTypes"))
        val feed = source(ride + "CompanionRideFeed.kt")
        assertTrue(feed.contains("var fallbackLocationActive"))
        // No own-fix frame is ever sent over BLE: the protocol feed only forwards primary payloads.
        assertFalse(feed.contains("ownFix = true"))
    }
}
