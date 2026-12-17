package com.velocompanion.companion.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The icon cache of E04-REQ-64..65: keyed by `(packageDigest, iconId)`, 32
 * entries, LRU eviction, lookup by the id the notification carries.
 */
class NotificationIconCacheTest {

    @Test
    fun `an icon is cached by digest and id and looked up by its id`() {
        val cache = NotificationIconCache()
        val icon = icon(iconId = 7, digest = 0xBEEF)

        cache.put(icon)

        assertEquals(1, cache.size)
        assertEquals(icon, cache.lookup(7))
        assertNull(cache.lookup(8))
    }

    @Test
    fun `the cache keeps at most 32 entries and evicts the least recently used`() {
        val cache = NotificationIconCache()
        (1..32).forEach { cache.put(icon(iconId = it, digest = it)) }

        assertEquals(32, cache.size)
        cache.lookup(1) // make 1 recently used
        cache.put(icon(iconId = 33, digest = 33))

        assertEquals(32, cache.size)
        assertNotNull(cache.lookup(1), "the accessed entry survives")
        assertNull(cache.lookup(2), "the least recently used entry was evicted")
        assertNotNull(cache.lookup(33))
    }

    @Test
    fun `two digests with the same icon id are two entries and lookup picks the recent one`() {
        val cache = NotificationIconCache()
        val first = icon(iconId = 1, digest = 0x1111).copy(bitmap = List(32) { 1 })
        val second = icon(iconId = 1, digest = 0x2222).copy(bitmap = List(32) { 2 })

        cache.put(first)
        cache.put(second)

        assertEquals(2, cache.size)
        assertEquals(second, cache.lookup(1), "the most recently used matching entry wins")
        assertEquals(second, cache.lookup(1), "the other entry is still stored, but not the latest")
        assertEquals(2, cache.size)
    }

    @Test
    fun `re-putting the same key updates the value without growing the cache`() {
        val cache = NotificationIconCache()
        cache.put(icon(1, 1))
        cache.put(icon(1, 1).copy(format = 1, bitmap = List(32) { 9 }))

        assertEquals(1, cache.size)
        assertTrue(cache.lookup(1)!!.bitmap.all { it == 9.toByte() })
    }

    private fun icon(iconId: Int, digest: Int): CachedNotificationIcon = CachedNotificationIcon(
        iconId = iconId,
        packageDigest = digest,
        format = 1,
        bitmap = List(32) { iconId.toByte() },
    )
}
