package com.velocompanion.companion.app

import android.content.pm.ServiceInfo
import com.velocompanion.companion.platform.companionForegroundServiceTypes
import org.junit.Test
import kotlin.test.assertEquals

/**
 * E03-REQ-86/87 + ADR-010: the one companion service stays `connectedDevice`
 * and adds the guarded `location` type only while the rider's fallback is
 * powered; API 26–28 passes 0 for the untyped legacy path.
 */
class CompanionForegroundTypesTest {

    @Test
    fun `fallback adds location only on api 29 and above`() {
        assertEquals(0, companionForegroundServiceTypes(locationFallback = false, apiAtLeastQ = false))
        assertEquals(0, companionForegroundServiceTypes(locationFallback = true, apiAtLeastQ = false))
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            companionForegroundServiceTypes(locationFallback = false, apiAtLeastQ = true),
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            companionForegroundServiceTypes(locationFallback = true, apiAtLeastQ = true),
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            companionForegroundServiceTypes(
                locationFallback = true,
                apiAtLeastQ = true,
                connectedDeviceAvailable = false,
            ),
            "without BLUETOOTH_CONNECT the fallback stays a legal location-only FGS",
        )
    }
}
