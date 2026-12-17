package com.velocompanion.companion.notifications

/** One cached icon as it arrived in the `icon` frame. */
data class CachedNotificationIcon(
    val iconId: Int,
    val packageDigest: Int,
    val format: Int,
    val bitmap: List<Byte>,
)

/**
 * LRU cache of received icons keyed by `(packageDigest, iconId)` (E04-REQ-64,
 * 65). At most 32 entries; the least recently used entry is evicted.
 *
 * The `notification` frame carries only `iconId`, so [lookup] resolves the most
 * recently used entry with that id. The primary assigns an id per package in a
 * process, which makes that resolution unambiguous; the digest stays part of
 * the storage key as the contract requires.
 */
class NotificationIconCache(private val maxEntries: Int = MAX_ENTRIES) {

    init {
        require(maxEntries >= 1) { "maxEntries must be positive: $maxEntries" }
    }

    private data class Key(val packageDigest: Int, val iconId: Int)

    private val entries: LinkedHashMap<Key, CachedNotificationIcon> =
        LinkedHashMap(16, 0.75f, true)

    val size: Int get() = entries.size

    fun put(icon: CachedNotificationIcon) {
        require(icon.bitmap.size == BITMAP_BYTES) {
            "icon bitmap must be $BITMAP_BYTES bytes: ${icon.bitmap.size}"
        }
        val key = Key(icon.packageDigest, icon.iconId)
        entries.remove(key)
        entries[key] = icon
        while (entries.size > maxEntries) {
            val eldest = entries.entries.iterator().next()
            entries.remove(eldest.key)
        }
    }

    /** Returns the most recently used matching icon and marks it as used. */
    fun lookup(iconId: Int): CachedNotificationIcon? {
        val match = entries.entries.lastOrNull { it.value.iconId == iconId } ?: return null
        return entries[Key(match.value.packageDigest, match.value.iconId)]
    }

    fun clear() {
        entries.clear()
    }

    companion object {
        const val MAX_ENTRIES: Int = 32
        const val BITMAP_BYTES: Int = 32
    }
}
