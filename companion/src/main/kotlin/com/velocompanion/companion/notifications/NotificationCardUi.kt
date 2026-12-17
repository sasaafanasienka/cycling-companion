package com.velocompanion.companion.notifications

import com.velocompanion.protocol.payload.IconPayload

/** What the card's 36dp icon slot draws. */
sealed interface NotificationCardIcon {

    /** The cached 16×16 mask (32 bytes, row-major MSB-first). */
    data class Mask(val bytes: List<Byte>) : NotificationCardIcon

    /** The first code point of the sender (E04-REQ-66). */
    data class Glyph(val letter: String) : NotificationCardIcon

    /** Neutral bell when the sender is empty and no icon exists (E04-REQ-67). */
    data object Bell : NotificationCardIcon
}

/**
 * Everything the notification card draws (E04-REQ-69..73). No app name, no
 * arrival time and no action exist in this model.
 */
data class NotificationCardUi(
    val notifId: Int,
    val iconId: Int,
    val sender: String,
    val text: String,
    val waiting: Int,
    val icon: NotificationCardIcon,
)

/**
 * Icon or glyph selection. The digest is never an input here: a missing icon
 * falls back to the sender's first code point, and an empty sender to the bell
 * (E04-REQ-66..68).
 */
object NotificationIconResolver {

    fun resolve(icon: CachedNotificationIcon?, sender: String): NotificationCardIcon {
        if (icon != null &&
            icon.format == IconPayload.FORMAT_MONOCHROME_16X16 &&
            icon.bitmap.size == NotificationIconCache.BITMAP_BYTES
        ) {
            return NotificationCardIcon.Mask(icon.bitmap)
        }
        val first = firstCodePoint(sender)
        return if (first.isEmpty()) NotificationCardIcon.Bell else NotificationCardIcon.Glyph(first)
    }

    fun firstCodePoint(sender: String): String {
        if (sender.isEmpty()) return ""
        return String(Character.toChars(sender.codePointAt(0)))
    }
}
