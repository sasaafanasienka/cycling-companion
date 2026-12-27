package com.velocompanion.companion.map

import com.velocompanion.companion.network.NetworkSnapshot
import com.velocompanion.companion.network.NetworkState
import com.velocompanion.companion.network.NetworkTransport
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Шов стиля (E03-REQ-05..11, 38, 52, 53, ADR-013): dev без ключа на публичном
 * street-стиле OpenFreeMap Liberty (решение владельца 2026-12-27), prod из
 * конфигурации, пустой prod-URL — валидный `NoKey`, растровый URL идёт тем же
 * источником с тем же лимитом кэша.
 */
class MapStyleConfigTest {

    @Test
    fun `dev uses the public OpenFreeMap Liberty street style without a key`() {
        val source = MapStyleConfig.dev()
        assertEquals("https://tiles.openfreemap.org/styles/liberty", source.styleUrl)
        assertEquals(MapStyleConfig.DEV_STYLE_URL, source.styleUrl)
        assertFalse(source.requiresKey)
        assertFalse(source.missingKey)
        assertEquals(MapStyleConfig.DEV_ATTRIBUTION, source.attribution)
        assertTrue(source.attribution.contains("OpenFreeMap"))
        assertTrue(source.attribution.contains("OpenMapTiles"))
        assertTrue(source.attribution.contains("OpenStreetMap contributors"))
        assertEquals(200L, source.cacheLimitMb)
        assertEquals(200L * 1024L * 1024L, source.cacheLimitBytes)
    }

    @Test
    fun `prod reads the keyed style url, attribution and key requirement from the source`() {
        val source = MapStyleConfig.prod("https://tiles.example.test/style.json?key=test", "© Example Maps")
        assertEquals("https://tiles.example.test/style.json?key=test", source.styleUrl)
        assertEquals("© Example Maps", source.attribution)
        assertTrue(source.requiresKey)
        assertFalse(source.missingKey)
        assertEquals(MapStyleConfig.CACHE_LIMIT_MB, source.cacheLimitMb)
        assertEquals("© Example Maps", source.attribution)
    }

    @Test
    fun `prod without a keyed url is a valid NoKey configuration`() {
        listOf(null, "", "   ").forEach { url ->
            val source = MapStyleConfig.prod(url)
            assertFalse(source.hasStyleUrl)
            assertTrue(source.missingKey)
            assertTrue(source.requiresKey)
            assertEquals(
                MapAvailability.NoKey,
                MapAvailabilityRule.evaluate(
                    MapAvailabilityFacts(
                        network = NetworkSnapshot(state = NetworkState.UP, transport = NetworkTransport.WIFI),
                        source = source,
                    ),
                ),
            )
        }
    }

    @Test
    fun `prod without an attribution keeps the neutral renderer fallback`() {
        val source = MapStyleConfig.prod("https://tiles.example.test/style.json?key=test")
        assertEquals(MapStyleConfig.PROD_FALLBACK_ATTRIBUTION, source.attribution)
        assertEquals("© MapLibre", source.attribution)
        assertTrue(source.attribution != MapStyleConfig.DEV_ATTRIBUTION)
        assertFalse(source.missingKey)
    }

    @Test
    fun `the build type selects dev or prod and dev ignores the prod config`() {
        val debug = MapStyleConfig.forBuild(isDebug = true, prodStyleUrl = "https://prod.example/style", prodAttribution = "© Prod")
        assertEquals(MapStyleConfig.DEV_STYLE_URL, debug.styleUrl)
        assertEquals(MapStyleConfig.DEV_ATTRIBUTION, debug.attribution)
        assertFalse(debug.requiresKey)

        val release = MapStyleConfig.forBuild(isDebug = false, prodStyleUrl = "https://prod.example/style", prodAttribution = "© Prod")
        assertEquals("https://prod.example/style", release.styleUrl)
        assertEquals("© Prod", release.attribution)
        assertTrue(release.requiresKey)

        val releaseWithoutKey = MapStyleConfig.forBuild(isDebug = false, prodStyleUrl = null)
        assertTrue(releaseWithoutKey.missingKey)
    }

    @Test
    fun `a raster style url flows through the same source, limit and availability`() {
        val raster = MapStyleConfig.prod("https://provider.example/raster-style.json?key=test", "© Raster")
        assertNotNull(raster.styleUrl)
        assertEquals(MapStyleConfig.CACHE_LIMIT_MB, raster.cacheLimitMb)
        assertFalse(raster.missingKey)

        val facts = MapAvailabilityFacts(
            network = NetworkSnapshot(state = NetworkState.UP, transport = NetworkTransport.BLUETOOTH),
            source = raster,
        )
        assertEquals(MapAvailability.Ready, MapAvailabilityRule.evaluate(facts))
        // Raster tiles keep z/x/y keys in the same file cache.
        assertEquals("tiles/3/4/5", TileCacheKeys.keyFor("https://provider.example/raster/3/4/5.png"))
    }
}
