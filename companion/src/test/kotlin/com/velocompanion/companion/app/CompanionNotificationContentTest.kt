package com.velocompanion.companion.app

import com.velocompanion.companion.R
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Ongoing low-importance notification of the companion link service (E01-REQ-88). */
class CompanionNotificationContentTest {

    @Test
    fun `the link notification is ongoing on a low importance channel`() {
        val spec = CompanionNotificationContent.spec(CompanionNotificationState())

        assertTrue(spec.ongoing)
        assertEquals(CompanionNotificationImportance.LOW, spec.importance)
        assertEquals(CompanionNotificationContent.CHANNEL_ID, spec.channelId)
        assertEquals(R.string.notification_companion_connecting, spec.textRes)
    }

    @Test
    fun `a live link carries the primary battery when telemetry has one`() {
        val spec = CompanionNotificationContent.spec(
            CompanionNotificationState(hasLink = true, primaryBatteryPercent = 84),
        )

        assertEquals(R.string.notification_companion_connected_battery, spec.textRes)
        assertEquals(84, spec.batteryPercent)
        assertTrue(spec.ongoing)
    }

    @Test
    fun `a live link without a battery still says that the link is up`() {
        val spec = CompanionNotificationContent.spec(
            CompanionNotificationState(hasLink = true, primaryBatteryPercent = null),
        )

        assertEquals(R.string.notification_companion_connected, spec.textRes)
        assertEquals(null, spec.batteryPercent)
    }

    @Test
    fun `out-of-range battery values are not shown`() {
        val spec = CompanionNotificationContent.spec(
            CompanionNotificationState(hasLink = true, primaryBatteryPercent = 101),
        )

        assertEquals(R.string.notification_companion_connected, spec.textRes)
        assertEquals(null, spec.batteryPercent)
    }
}
