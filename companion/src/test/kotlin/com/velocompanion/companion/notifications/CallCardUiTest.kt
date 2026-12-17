package com.velocompanion.companion.notifications

import com.velocompanion.companion.ride.RideCopy
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Call and missed-call card content (E04-REQ-101..103): the labels are the
 * exact DESIGN/story strings, the subline is call-only and neither model
 * carries an action, duration or telecom field.
 */
class CallCardUiTest {

    @Test
    fun `the call card has the ring label the caller and the primary subline`() {
        val call = CallCardUi(notifId = 7, sender = "Мама")

        assertEquals("ЗВОНОК", RideCopy.CALL_LABEL)
        assertEquals("на основном телефоне", RideCopy.CALL_ON_PRIMARY)
        assertEquals(7, call.notifId)
        assertEquals("Мама", call.sender)
    }

    @Test
    fun `the missed card has the missed label and the sender without a count`() {
        val missed = MissedCallCardUi(notifId = 8, sender = "Мама")

        assertEquals("ПРОПУЩЕННЫЙ ЗВОНОК", RideCopy.MISSED_CALL_LABEL)
        assertEquals(8, missed.notifId)
        assertEquals("Мама", missed.sender)
        assertEquals(listOf(8, "Мама"), listOf(missed.notifId, missed.sender))
    }

    @Test
    fun `the card copy carries no action or duration`() {
        val copy = listOf(RideCopy.CALL_LABEL, RideCopy.CALL_ON_PRIMARY, RideCopy.MISSED_CALL_LABEL)
        val forbidden = listOf("ответ", "сброс", "перезвон", "длительн", "answer", "reject", "callback", "duration")
        forbidden.forEach { token ->
            assertTrue(
                copy.none { it.contains(token, ignoreCase = true) },
                "E04-REQ-103, 120: call/missed copy must not offer $token",
            )
        }
        assertFalse(copy.any { it.contains("!") }, "the chip glyph is not part of the card copy")
    }
}
