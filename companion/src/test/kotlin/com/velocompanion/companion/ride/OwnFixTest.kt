package com.velocompanion.companion.ride

import com.velocompanion.companion.onboarding.fallbackLocationPermissions
import com.velocompanion.companion.platform.RuntimePermissions
import kotlin.math.abs
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * E03 s03 pure rules: the own GNSS runs only in the rider's fallback with the
 * link down and location granted, and the first primary after fallback jumps
 * without animation only when it is farther than 300 m (E03-REQ-78, 86, 88, 93).
 */
class OwnFixTest {

    @Test
    fun `own gnss guard needs mode link down and granted location`() {
        assertTrue(OwnFixRule.shouldRun(fallbackActive = true, linkUp = false, location = RideAccess.Granted))
        assertFalse(OwnFixRule.shouldRun(fallbackActive = false, linkUp = false, location = RideAccess.Granted))
        assertFalse(OwnFixRule.shouldRun(fallbackActive = true, linkUp = true, location = RideAccess.Granted))
        assertFalse(
            OwnFixRule.shouldRun(
                fallbackActive = true,
                linkUp = false,
                location = RideAccess.Denied("нет разрешения на геолокацию"),
            ),
        )
        assertFalse(
            OwnFixRule.shouldRun(
                fallbackActive = true,
                linkUp = false,
                location = RideAccess.Unavailable("Геолокация недоступна на этом устройстве"),
            ),
        )
    }

    @Test
    fun `the 300 metre rule is strict and missing points never trigger`() {
        val base = MapPoint(0, 0)
        // At the equator 26,900 E7 of longitude is ~299.1 m; 27,000 is ~300.2 m.
        val under = MapPoint(0, 26_900)
        val over = MapPoint(0, 27_000)
        assertTrue(OwnFixRule.distanceMeters(base, under) < OwnFixRule.RETURN_JUMP_METERS)
        assertTrue(OwnFixRule.distanceMeters(base, over) > OwnFixRule.RETURN_JUMP_METERS)
        assertFalse(OwnFixRule.returnJumpIsLarge(base, under))
        assertTrue(OwnFixRule.returnJumpIsLarge(base, over))
        assertFalse(OwnFixRule.returnJumpIsLarge(null, over))
        assertFalse(OwnFixRule.returnJumpIsLarge(base, null))
        assertFalse(OwnFixRule.returnJumpIsLarge(base, base))
        assertEquals(
            OwnFixRule.distanceMeters(base, over),
            OwnFixRule.distanceMeters(over, base),
            0.0001,
        )
        assertTrue(abs(OwnFixRule.distanceMeters(base, MapPoint(0, 10_000)) - 111.195) < 0.01)
    }

    @Test
    fun `own location permissions are exact and coarse plus fine`() {
        assertEquals(
            listOf(
                RuntimePermissions.ACCESS_FINE_LOCATION,
                RuntimePermissions.ACCESS_COARSE_LOCATION,
            ),
            fallbackLocationPermissions(),
        )
    }
}
