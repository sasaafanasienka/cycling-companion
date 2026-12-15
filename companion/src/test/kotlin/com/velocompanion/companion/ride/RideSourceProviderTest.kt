package com.velocompanion.companion.ride

import org.junit.Test
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Рабочий путь экрана поездки — живой фид, а не отладочный фейк (E01-REQ-68). */
class RideSourceProviderTest {

    @Test
    fun `the ride screen source defaults to the live link feed`() {
        assertTrue(RideSourceProvider.isAvailable)
        assertSame(
            CompanionRideRuntime.feed,
            RideSourceProvider.create(RideSourceOptions()),
            "без debug-регистрации экран получает кадры из линка",
        )
    }
}
