package com.velocompanion.primary.notifications

import java.security.MessageDigest

/**
 * The 16×16 monochrome icon mask that crosses the BLE boundary (E04-REQ-59..61,
 * ADR-009).
 *
 * The mask is 32 bytes: 16 rows of 2 bytes, row-major, most significant bit
 * first (bit 7 of the first byte of a row is its leftmost pixel). A pixel is
 * set when its alpha is at least 128; colour does not matter because the
 * companion draws the mask in its own monochrome ink.
 */
object NotificationIconMask {

    const val SIZE: Int = 16
    const val BYTES: Int = 32
    const val ALPHA_THRESHOLD: Int = 128

    /**
     * Convert a 16×16 ARGB pixel array to the wire mask. The caller passes
     * `Bitmap.getPixels` output; anything else is a programmer error.
     */
    fun fromArgb(pixels: IntArray): ByteArray {
        require(pixels.size == SIZE * SIZE) {
            "icon mask needs ${SIZE * SIZE} pixels: ${pixels.size}"
        }
        val out = ByteArray(BYTES)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val pixel = pixels[y * SIZE + x]
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha >= ALPHA_THRESHOLD) {
                    val index = y * 2 + x / 8
                    val bit = 1 shl (7 - (x % 8))
                    out[index] = (out[index].toInt() or bit).toByte()
                }
            }
        }
        return out
    }

    /**
     * Stable 16-bit package digest. The package name itself never crosses the
     * boundary; the digest is the cache key component of the `icon` frame
     * (E04-REQ-60). SHA-256 keeps it stable across processes and app updates.
     */
    fun digest(packageName: String): Int {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(packageName.toByteArray(Charsets.UTF_8))
        return ((hash[0].toInt() and 0xFF) shl 8) or (hash[1].toInt() and 0xFF)
    }
}
