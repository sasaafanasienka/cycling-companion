package com.velocompanion.protocol

import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * `event = call (5)` — аддитивное значение существующего байта кадра
 * `notification` (E02-REQ-153..155, AD-5, ADR-009).
 *
 * Тест держит две вещи, которые легко потерять при правке: лестница значений
 * не поехала (`missed_call` остаётся 4, `call` занимает 5), а новый кадр
 * отличается от старого ровно одним байтом и ни одним больше — то есть раскладка
 * и длины не тронуты.
 */
class NotificationEventTest {

    @Test
    fun `the event ladder keeps missed call at four and puts call at five`() {
        assertEquals(1, NotificationEvent.POSTED)
        assertEquals(2, NotificationEvent.UPDATED)
        assertEquals(3, NotificationEvent.REMOVED)
        assertEquals(4, NotificationEvent.MISSED_CALL, "значение 4 не переиспользуется")
        assertEquals(5, NotificationEvent.CALL)

        val ladder = listOf(
            NotificationEvent.POSTED,
            NotificationEvent.UPDATED,
            NotificationEvent.REMOVED,
            NotificationEvent.MISSED_CALL,
            NotificationEvent.CALL,
        )
        assertEquals(ladder.size, ladder.distinct().size, "значения перечисления уникальны")
    }

    @Test
    fun `event call differs from posted in exactly one byte`() {
        // Один и тот же `seq`, чтобы разница была только в значении события.
        val posted = FrameCodec.encode(TestFrames.notification(seq = 23))
        val call = FrameCodec.encode(TestFrames.notificationCall(seq = 23))

        assertEquals(posted.size, call.size, "длина кадра не меняется")
        val differing = posted.indices.filter { posted[it] != call[it] }
        assertEquals(listOf(EVENT_OFFSET), differing, "меняется только байт event")
        assertEquals(NotificationEvent.POSTED.toByte(), posted[EVENT_OFFSET])
        assertEquals(NotificationEvent.CALL.toByte(), call[EVENT_OFFSET])
    }

    @Test
    fun `a call frame round-trips with the value intact`() {
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(FrameCodec.encode(TestFrames.notificationCall())))
        val payload = assertIs<NotificationPayload>(decoded.frame.payload)

        assertEquals(NotificationEvent.CALL, payload.event)
        assertEquals(TestFrames.NOTIFICATION_SENDER, payload.sender)
        assertEquals(TestFrames.NOTIFICATION_TEXT, payload.text)
        assertTrue(payload.wasTruncated.not(), "короткий кадр не обрезан")
    }

    private companion object {

        /** Заголовок кадра — 4 байта, поэтому `event` живёт по смещению 4. */
        const val EVENT_OFFSET = 4
    }
}
