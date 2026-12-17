package com.velocompanion.primary.notifications

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon

/**
 * Renders a notification's small icon to the 16×16 monochrome mask of
 * E04-REQ-60. This is the only Android-dependent half of icon production; the
 * mask arithmetic itself is in [NotificationIconMask] and tested on the JVM.
 *
 * A missing or broken drawable is not an error: the pipeline sends no icon
 * frame and the companion draws the sender glyph or the neutral bell.
 */
object AndroidNotificationIconRenderer {

    fun render(context: Context, icon: Icon?): ByteArray? {
        if (icon == null) return null
        return runCatching {
            val drawable = icon.loadDrawable(context) ?: return null
            val bitmap = Bitmap.createBitmap(
                NotificationIconMask.SIZE,
                NotificationIconMask.SIZE,
                Bitmap.Config.ARGB_8888,
            )
            try {
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, NotificationIconMask.SIZE, NotificationIconMask.SIZE)
                drawable.draw(canvas)
                val pixels = IntArray(NotificationIconMask.SIZE * NotificationIconMask.SIZE)
                bitmap.getPixels(
                    pixels,
                    0,
                    NotificationIconMask.SIZE,
                    0,
                    0,
                    NotificationIconMask.SIZE,
                    NotificationIconMask.SIZE,
                )
                NotificationIconMask.fromArgb(pixels)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }
}
