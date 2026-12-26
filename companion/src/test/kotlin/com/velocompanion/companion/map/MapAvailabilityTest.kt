package com.velocompanion.companion.map

import com.velocompanion.companion.network.NetworkSnapshot
import com.velocompanion.companion.network.NetworkState
import com.velocompanion.companion.network.NetworkTransport
import com.velocompanion.companion.network.TileAccess
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * `MapAvailability` (E03-REQ-28..37, 46, 47): все пять значений, чтение
 * `NetworkState`/`TileAccess` E06, приоритет ключа/квоты, отсутствие
 * ожидания/спиннера и явная заглушка при недоступности рендерера.
 */
class MapAvailabilityTest {

    private val dev = MapStyleConfig.dev()

    private fun snapshot(state: NetworkState) = NetworkSnapshot(
        state = state,
        transport = when (state) {
            NetworkState.UP -> NetworkTransport.WIFI
            else -> NetworkTransport.NONE
        },
    )

    private fun facts(
        network: NetworkSnapshot = snapshot(NetworkState.UP),
        source: MapStyleSource = dev,
        rendererReady: Boolean = true,
        quotaExceeded: Boolean = false,
        tileAvailable: Boolean = true,
    ) = MapAvailabilityFacts(network, source, rendererReady, quotaExceeded, tileAvailable)

    @Test
    fun `there are exactly five availability values and no loading one`() {
        assertEquals(
            listOf(
                MapAvailability.Ready,
                MapAvailability.NoNetwork,
                MapAvailability.NoKey,
                MapAvailability.QuotaExceeded,
                MapAvailability.NoTile,
            ),
            MapAvailability.entries,
        )
    }

    @Test
    fun `every network state below Up is NoNetwork without waiting`() {
        listOf(
            NetworkState.UNKNOWN,
            NetworkState.OFF,
            NetworkState.NO_UPSTREAM,
            NetworkState.DROPPED,
        ).forEach { state ->
            val snapshot = snapshot(state)
            assertEquals(TileAccess.UNAVAILABLE, snapshot.tileAccess, "$state has no tile access")
            assertEquals(
                MapAvailability.NoNetwork,
                MapAvailabilityRule.evaluate(facts(network = snapshot)),
                "$state must show the no-map state immediately",
            )
            assertFalse(MapAvailabilityRule.showsMap(facts(network = snapshot)))
        }
    }

    @Test
    fun `Up with tile access and a keyed style is Ready`() {
        val up = facts()
        assertEquals(TileAccess.AVAILABLE, up.network.tileAccess)
        assertEquals(MapAvailability.Ready, MapAvailabilityRule.evaluate(up))
        assertTrue(MapAvailabilityRule.showsMap(up))
    }

    @Test
    fun `an unavailable observation is NoNetwork because tile access is unavailable`() {
        val hidden = NetworkSnapshot(
            state = NetworkState.UNKNOWN,
            transport = NetworkTransport.NONE,
            observation = com.velocompanion.companion.network.NetworkObservation.Unavailable("refused"),
        )
        assertEquals(
            MapAvailability.NoNetwork,
            MapAvailabilityRule.evaluate(facts(network = hidden)),
        )
    }

    @Test
    fun `a prod source without a key is NoKey even when the network is down`() {
        val noKey = MapStyleConfig.prod(null)
        assertEquals(
            MapAvailability.NoKey,
            MapAvailabilityRule.evaluate(facts(network = snapshot(NetworkState.UP), source = noKey)),
        )
        assertEquals(
            MapAvailability.NoKey,
            MapAvailabilityRule.evaluate(facts(network = snapshot(NetworkState.OFF), source = noKey)),
        )
    }

    @Test
    fun `quota is latched and wins over network returning`() {
        val quota = facts(quotaExceeded = true)
        assertEquals(MapAvailability.QuotaExceeded, MapAvailabilityRule.evaluate(quota))
        assertEquals(
            MapAvailability.QuotaExceeded,
            MapAvailabilityRule.evaluate(quota.copy(network = snapshot(NetworkState.OFF))),
        )
        assertFalse(MapAvailabilityRule.showsMap(quota))
    }

    @Test
    fun `renderer failure and missing tiles both show the explicit no-map state`() {
        val rendererFailed = facts(rendererReady = false)
        assertEquals(MapAvailability.NoTile, MapAvailabilityRule.evaluate(rendererFailed))
        assertFalse(MapAvailabilityRule.showsMap(rendererFailed))

        val noTile = facts(tileAvailable = false)
        assertEquals(MapAvailability.NoTile, MapAvailabilityRule.evaluate(noTile))
        assertFalse(MapAvailabilityRule.showsMap(noTile))
    }

    @Test
    fun `a dev source without a style url cannot be Ready`() {
        val broken = dev.copy(styleUrl = null)
        assertEquals(MapAvailability.NoTile, MapAvailabilityRule.evaluate(facts(source = broken)))
    }
}
