package com.velocompanion.companion.map

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Файловый LRU-кэш тайлов и глифов (E03-REQ-38..42): ключи z/x/y в файлах,
 * лимит 200 МБ по умолчанию, вытеснение самых старых, никакой БД, метаданные
 * Cache-Control/ETag переживают перезапуск.
 */
class TileCacheTest {

    private val root: File = Files.createTempDirectory("velo-tile-cache").toFile()

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun `tiles are keyed as z x y and glyphs and sprites get their own file keys`() {
        assertEquals("tiles/3/4/5", TileCacheKeys.keyFor("https://demotiles.maplibre.org/tiles/3/4/5.pbf"))
        assertEquals("tiles/12/2048/1362", TileCacheKeys.keyFor("https://provider.test/tiles/12/2048/1362"))
        assertEquals(
            "glyphs/Noto_Sans_Regular/0-255",
            TileCacheKeys.keyFor("https://demotiles.maplibre.org/font/Noto%20Sans%20Regular/0-255.pbf"),
        )
        val sprite = TileCacheKeys.keyFor("https://provider.test/sprites/maplibre/sprite.json")
        assertNotNull(sprite)
        assertTrue(sprite.startsWith("sprites/"), sprite)

        // Style/TileJSON are revalidated by the provider, not kept in the tile file cache.
        assertNull(TileCacheKeys.keyFor("https://demotiles.maplibre.org/style.json"))
        assertNull(TileCacheKeys.keyFor("not a url"))
    }

    @Test
    fun `write and read round-trip metadata and use z x y files without a database`() {
        val cache = TileCache(root)
        val tile = CachedTile(
            key = "tiles/3/4/5",
            body = ByteArray(128) { it.toByte() },
            etag = "W/\"abc\"",
            lastModified = "Mon, 26 Dec 2026 10:00:00 GMT",
            cacheControl = "max-age=600",
            expiresAtMillis = 5_000L,
        )
        assertTrue(cache.write("tiles/3/4/5", tile))
        assertEquals(5_000L, tile.expiresAtMillis)
        val file = cache.fileFor("tiles/3/4/5")
        assertEquals("tiles/3/4/5", file.relativeTo(root).invariantSeparatorsPath)
        assertTrue(file.isFile)

        val restored = TileCache(root).read("tiles/3/4/5")
        assertNotNull(restored)
        assertEquals(tile.body.toList(), restored.body.toList())
        assertEquals("W/\"abc\"", restored.etag)
        assertEquals("Mon, 26 Dec 2026 10:00:00 GMT", restored.lastModified)
        assertEquals("max-age=600", restored.cacheControl)
        assertEquals(5_000L, restored.expiresAtMillis)
        assertTrue(restored.isFresh(4_999L))
        assertFalse(restored.isFresh(5_000L))

        // Only files: no SQLite/Room/journal artifacts in the cache directory.
        val names = root.walkTopDown().filter { it.isFile }.map { it.name }.toList()
        assertTrue(names.none { it.endsWith(".db") || it.endsWith(".sqlite") || it.contains("journal") }, names.toString())
        assertEquals(listOf("tiles/3/4/5"), cache.keys())
        assertTrue(cache.sizeBytes() > 0L)
    }

    @Test
    fun `the least recently used entry is evicted when the limit is reached`() {
        val probe = TileCache(File(root, "probe"))
        assertTrue(probe.write("tiles/0/0/0", CachedTile("tiles/0/0/0", ByteArray(100), null, null, null, null)))
        val entryBytes = probe.fileFor("tiles/0/0/0").length()

        var now = 1_000L
        val cache = TileCache(File(root, "lru"), maxBytes = entryBytes * 3, clock = { now })
        fun body(tag: Int) = ByteArray(100) { tag.toByte() }
        assertTrue(cache.write("tiles/1/0/0", CachedTile("tiles/1/0/0", body(1), null, null, null, null)))

        now = 2_000L
        assertTrue(cache.write("tiles/1/1/0", CachedTile("tiles/1/1/0", body(2), null, null, null, null)))

        now = 3_000L
        assertTrue(cache.write("tiles/1/2/0", CachedTile("tiles/1/2/0", body(3), null, null, null, null)))
        assertEquals(3, cache.keys().size)
        assertTrue(cache.sizeBytes() <= entryBytes * 3)

        // Touch the oldest entry: it must survive the next eviction.
        now = 4_000L
        assertNotNull(cache.read("tiles/1/0/0"))

        now = 5_000L
        assertTrue(cache.write("tiles/1/3/0", CachedTile("tiles/1/3/0", body(4), null, null, null, null)))
        assertEquals(3, cache.keys().size)
        assertNull(cache.read("tiles/1/1/0"), "the least recently used entry was evicted")
        assertNotNull(cache.read("tiles/1/0/0"))
        assertNotNull(cache.read("tiles/1/2/0"))
        assertNotNull(cache.read("tiles/1/3/0"))
        assertTrue(cache.sizeBytes() <= entryBytes * 3)
    }

    @Test
    fun `an entry larger than the limit is refused and invalid keys are rejected`() {
        val cache = TileCache(File(root, "small"), maxBytes = 64)
        assertFalse(cache.write("tiles/1/1/1", CachedTile("tiles/1/1/1", ByteArray(256), null, null, null, null)))
        assertEquals(0L, cache.sizeBytes())

        listOf("../escape", "tiles/../../x", "", "/abs", "tiles//x").forEach { bad ->
            try {
                cache.fileFor(bad)
                throw AssertionError("key '$bad' must be rejected")
            } catch (expected: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun `cache-control decisions respect no-store, max-age, no-cache and expires`() {
        val now = 1_000_000L
        val noStore = HttpCachePolicy.decide("no-store, max-age=600", null, now)
        assertFalse(noStore.store)

        val maxAge = HttpCachePolicy.decide("public, max-age=600", null, now)
        assertTrue(maxAge.store)
        assertEquals(now + 600_000L, maxAge.expiresAtMillis)

        val noCache = HttpCachePolicy.decide("no-cache", null, now)
        assertTrue(noCache.store)
        assertFalse(noCache.isFresh(now), "no-cache must be revalidated before reuse")

        val zero = HttpCachePolicy.decide("max-age=0", null, now)
        assertTrue(zero.store)
        assertFalse(zero.isFresh(now))

        val expires = HttpCachePolicy.decide(null, "Mon, 26 Dec 2026 10:10:00 GMT", now)
        assertTrue(expires.store)
        assertNotNull(expires.expiresAtMillis)

        val absent = HttpCachePolicy.decide(null, null, now)
        assertTrue(absent.store)
        assertTrue(absent.isFresh(now + 3_600_000L))
    }
}
