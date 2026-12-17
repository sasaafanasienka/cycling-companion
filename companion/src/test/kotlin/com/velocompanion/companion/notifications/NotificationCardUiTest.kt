package com.velocompanion.companion.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Card icon selection of E04-REQ-66..68: cached mask, else the sender's first
 * code point, else the neutral bell. The digest is never an input.
 */
class NotificationCardUiTest {

    @Test
    fun `a cached format-1 icon becomes the card mask`() {
        val bytes = List(32) { it.toByte() }
        val icon = CachedNotificationIcon(iconId = 3, packageDigest = 0xBEEF, format = 1, bitmap = bytes)

        val resolved = NotificationIconResolver.resolve(icon, "Аня")

        val mask = assertIs<NotificationCardIcon.Mask>(resolved)
        assertEquals(bytes, mask.bytes)
    }

    @Test
    fun `a missing icon uses the first code point of the sender`() {
        val resolved = NotificationIconResolver.resolve(null, "Аня")

        val glyph = assertIs<NotificationCardIcon.Glyph>(resolved)
        assertEquals("А", glyph.letter)
    }

    @Test
    fun `an emoji sender keeps the whole first code point`() {
        val resolved = NotificationIconResolver.resolve(null, "😀Аня")

        assertEquals("😀", assertIs<NotificationCardIcon.Glyph>(resolved).letter)
    }

    @Test
    fun `an empty sender with no icon uses the neutral bell`() {
        assertIs<NotificationCardIcon.Bell>(NotificationIconResolver.resolve(null, ""))
    }

    @Test
    fun `an unsupported icon format falls back to the sender glyph`() {
        val icon = CachedNotificationIcon(
            iconId = 3,
            packageDigest = 0xBEEF,
            format = 2,
            bitmap = List(32) { 0 },
        )

        assertEquals("А", assertIs<NotificationCardIcon.Glyph>(NotificationIconResolver.resolve(icon, "Аня")).letter)
    }

    @Test
    fun `the resolved card model carries only the allowed card fields`() {
        val ui = NotificationCardUi(
            notifId = 5,
            iconId = 3,
            sender = "Аня",
            text = "Привет",
            waiting = 2,
            icon = NotificationCardIcon.Bell,
        )

        assertEquals(5, ui.notifId)
        assertEquals(3, ui.iconId)
        assertEquals("Аня", ui.sender)
        assertEquals("Привет", ui.text)
        assertEquals(2, ui.waiting)
        assertTrue(ui.icon is NotificationCardIcon.Bell)
    }
}
