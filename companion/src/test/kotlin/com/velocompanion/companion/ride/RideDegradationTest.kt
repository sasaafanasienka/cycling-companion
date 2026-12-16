package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.companion.ui.theme.VeloDimens
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Явные состояния деградации и подпись резерва (E02-REQ-132, 133, 134, 141,
 * 142; INV-5, INV-14, E02-INV-4).
 *
 * Проверяется на чистых значениях без Android: фасад отдаёт
 * `Granted/Denied(reason)/Unavailable(reason)`, а экран получает одну строку
 * с названной потерей, причиной и одним действием 48dp; запросов разрешений
 * в коде экрана нет.
 */
class RideDegradationTest {

    @Test
    fun `platform permission states map to the ride access values`() {
        assertEquals(RideAccess.Granted, PermissionState.Granted.toRideAccess())
        assertEquals(
            RideAccess.Denied("нет разрешения"),
            PermissionState.Denied(setOf(BleAccess.SCAN), "нет разрешения").toRideAccess(),
        )
        assertEquals(
            RideAccess.Unavailable("Bluetooth недоступен"),
            PermissionState.Unavailable("Bluetooth недоступен").toRideAccess(),
        )
    }

    @Test
    fun `granted access produces no degradation notice`() {
        assertNull(DegradationRules.notice(RideAccessSnapshot()))
        assertNull(DegradationRules.notice(RideAccessSnapshot(bluetooth = RideAccess.Granted, location = RideAccess.Granted)))
    }

    @Test
    fun `denied location and bluetooth name both losses and offer one 48dp action`() {
        val notice = assertNotNull(
            DegradationRules.notice(
                RideAccessSnapshot(
                    bluetooth = RideAccess.Denied("нет разрешения Bluetooth"),
                    location = RideAccess.Denied("нет разрешения на геолокацию"),
                ),
            ),
        )
        assertEquals(DegradationKind.Denied, notice.kind)
        assertTrue(notice.line.startsWith("Нет доступа: "))
        assertTrue(notice.line.contains("связь с основным телефоном"))
        assertTrue(notice.line.contains("GPS телефона на руле"))
        assertTrue(notice.reason.contains("нет разрешения Bluetooth"))
        assertTrue(notice.reason.contains("нет разрешения на геолокацию"))
        assertEquals("Настройки", notice.actionLabel)
        assertEquals(48, VeloDimens.ACTION_DP, "one 48dp action")
    }

    @Test
    fun `unavailable capability carries the platform reason and a live action`() {
        val notice = assertNotNull(
            DegradationRules.notice(
                RideAccessSnapshot(
                    bluetooth = RideAccess.Unavailable("Bluetooth недоступен на этом устройстве"),
                ),
            ),
        )
        assertEquals(DegradationKind.Unavailable, notice.kind)
        assertTrue(notice.line.startsWith("Недоступно: "))
        assertTrue(notice.line.contains("связь с основным телефоном"))
        assertEquals("Bluetooth недоступен на этом устройстве", notice.reason)
        assertEquals("Настройки", notice.actionLabel)
        assertTrue(notice.actionLabel.isNotBlank(), "the action is never a dead control")
    }

    @Test
    fun `location-only denial names the fallback position label`() {
        val notice = assertNotNull(
            DegradationRules.notice(
                RideAccessSnapshot(location = RideAccess.Denied("нет разрешения на геолокацию")),
            ),
        )
        assertEquals("Нет доступа: GPS телефона на руле", notice.line)
        assertEquals("нет разрешения на геолокацию", notice.reason)
        assertEquals("GPS телефона на руле", RideCopy.FALLBACK_POSITION_LABEL)
    }

    @Test
    fun `fallback state disables the button with the reason and carries the position label`() {
        val denied = FallbackState(
            offered = true,
            location = RideAccess.Denied("нет разрешения на геолокацию"),
        )
        assertFalse(denied.enabled)
        assertEquals("нет разрешения на геолокацию", denied.disabledReason)
        assertEquals("GPS телефона на руле", denied.positionLabel)

        val granted = FallbackState(offered = true)
        assertTrue(granted.enabled)
        assertNull(granted.disabledReason)

        val active = FallbackState(offered = false, active = true, location = RideAccess.Denied("отозвано"))
        assertTrue(active.enabled, "an active mode can always be turned off by the rider")
        assertNull(active.disabledReason)
        assertTrue(RideCopy.FALLBACK_ACTIVE_LINE.contains(active.positionLabel))
        assertEquals("Выключить", RideCopy.FALLBACK_STOP)
    }

    @Test
    fun `rail rows keep the map band at thirty percent with one or two rows`() {
        val oneRow = BandLayout.bands(780, SpeedGeometry.A, railRowCount = 1)
        assertEquals(72, oneRow.railDp)
        assertEquals(202, oneRow.stageDp)
        assertEquals(234, oneRow.mapDp)
        assertEquals(780, oneRow.totalDp)

        val twoRows = BandLayout.bands(780, SpeedGeometry.A, railRowCount = 2)
        assertEquals(128, twoRows.railDp)
        assertEquals(146, twoRows.stageDp)
        assertEquals(234, twoRows.mapDp)
        assertEquals(780, twoRows.totalDp)

        val shortScreen = BandLayout.bands(640, SpeedGeometry.A, railRowCount = 2)
        assertEquals(192, shortScreen.mapDp)
        assertEquals(640, shortScreen.totalDp)
        assertEquals(48, shortScreen.stageDp)

        val degradedOnly = BandLayout.bands(780, SpeedGeometry.A, railRowCount = 1, railHasDegradation = true)
        assertEquals(80, degradedOnly.railDp)
        assertEquals(194, degradedOnly.stageDp)
        assertEquals(234, degradedOnly.mapDp)
        assertEquals(780, degradedOnly.totalDp)
    }

    @Test
    fun `the ride screen never requests a runtime permission`() {
        val files = buildList {
            add(projectFile("companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt"))
            addAll(
                projectFile("companion/src/main/kotlin/com/velocompanion/companion/ride")
                    .walkTopDown()
                    .filter { it.isFile && it.extension == "kt" }
                    .toList(),
            )
        }
        val forbidden = listOf(
            "requestPermissions",
            "RequestPermission",
            "registerForActivityResult",
            "ActivityResultContracts",
        )
        files.forEach { file ->
            val source = file.readText()
            forbidden.forEach { token ->
                assertFalse(
                    source.contains(token),
                    "${file.name} must not request permissions ($token); E01 onboarding owns requests",
                )
            }
        }
    }

    private fun projectFile(relative: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }
}
