package com.velocompanion.companion.notifications

import com.velocompanion.companion.ride.ResidentKind
import com.velocompanion.companion.ride.ResidentSource
import com.velocompanion.companion.ride.SizeClass
import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Признак звонка на проводе (E02-REQ-153..156, ADR-009).
 *
 * Вход — настоящие кадры `notification` в hex, а не собранные в тесте объекты:
 * проверяется путь «байты → жилец», поэтому ошибка в значении, в смещении или в
 * чтении поля видна здесь, а не на стенде. Кадры совпадают с golden-векторами
 * `:protocol` и отличаются только байтом `event`.
 */
class NotificationResidentReaderTest {

    @Test
    fun `call on the wire becomes the call resident at 900`() {
        val reader = NotificationResidentReader()

        val request = assertNotNull(reader.read(payload(EVENT_CALL)))

        assertEquals(ResidentKind.Call, request.kind)
        assertEquals(900, request.priority)
        assertEquals(SizeClass.FullSize, request.sizeClass)
        assertEquals(ResidentSource.CallPipeline, request.source)
        assertEquals(0, reader.unknownEventCount, "значение 5 известно читателю")
    }

    @Test
    fun `a missed call becomes the missed-call resident at 800`() {
        val request = assertNotNull(NotificationResidentReader().read(payload(EVENT_MISSED_CALL)))

        assertEquals(ResidentKind.MissedCall, request.kind)
        assertEquals(800, request.priority)
        assertEquals(SizeClass.FullSize, request.sizeClass)
    }

    @Test
    fun `posted and updated both land at 800`() {
        listOf(EVENT_POSTED, EVENT_UPDATED).forEach { event ->
            val reader = NotificationResidentReader()
            val request = assertNotNull(reader.read(payload(event)), "event=$event")

            assertEquals(ResidentKind.Notification, request.kind, "event=$event")
            assertEquals(800, request.priority, "event=$event")
            assertEquals(0, reader.unknownEventCount, "event=$event известен")
        }
    }

    @Test
    fun `removed brings no resident into the stage`() {
        val reader = NotificationResidentReader()

        assertNull(reader.read(payload(EVENT_REMOVED)), "снятие карточки — дело источника, не сцены")
        assertEquals(0, reader.unknownEventCount, "удаление не неизвестное значение")
    }

    @Test
    fun `a reader that does not know call treats it as posted and counts unknown_event`() {
        // Так ведёт себя сборка до этого значения: карточка на 800, не на 900, и
        // счётчик для журнала (ADR-005, проверка в ADR-009).
        val reader = NotificationResidentReader(NotificationResidentReader.KNOWS_NO_CALL)

        val request = assertNotNull(reader.read(payload(EVENT_CALL)))

        assertEquals(ResidentKind.Notification, request.kind, "неизвестное значение — безопасный дефолт posted")
        assertEquals(800, request.priority, "до 900 звонок не поднимается")
        assertEquals(1, reader.unknownEventCount)
    }

    @Test
    fun `an undeclared event value is posted and counted every time`() {
        val reader = NotificationResidentReader()

        repeat(2) {
            val request = assertNotNull(reader.read(UNKNOWN_EVENT))
            assertEquals(ResidentKind.Notification, request.kind)
            assertEquals(800, request.priority)
        }
        assertEquals(2, reader.unknownEventCount, "счётчик считает каждое неизвестное значение")
        assertEquals(NotificationResidentReader.DEFAULT_KNOWN, setOf(1, 2, 3, 4, 5))
    }

    @Test
    fun `the values this story pins are the ones on the wire`() {
        assertEquals(1, NotificationEvent.POSTED)
        assertEquals(2, NotificationEvent.UPDATED)
        assertEquals(3, NotificationEvent.REMOVED)
        assertEquals(4, NotificationEvent.MISSED_CALL)
        assertEquals(5, NotificationEvent.CALL)
    }

    /** Кадр из hex: тот же приём, что у golden-векторов `:protocol`. */
    private fun payload(event: Int): NotificationPayload {
        val bytes = hex(HEADER_AND_BODY.replace(EVENT_PLACEHOLDER, "%02x".format(event)))
        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
        return assertIs<NotificationPayload>(decoded.frame.payload)
    }

    private fun hex(value: String): ByteArray = ByteArray(value.length / 2) { index ->
        value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }

    private companion object {

        const val EVENT_POSTED = 1
        const val EVENT_UPDATED = 2
        const val EVENT_REMOVED = 3
        const val EVENT_MISSED_CALL = 4
        const val EVENT_CALL = 5

        /** Значение, которого в реестре v2.0 нет: безопасный дефолт и счётчик. */
        const val UNKNOWN_EVENT = 6

        const val EVENT_PLACEHOLDER = "ee"

        /**
         * `version 20` (schema v2.0), `type 10` (`notification`), `seq 06`,
         * `flags 00`, затем payload: `event`, `verdict 02`, `notifId 3412`,
         * `iconId 07`, `senderLen 06` «Аня», `textLen 0c` «Привет». Кадр
         * совпадает с golden-вектором `V06` `:protocol` при `event = posted (1)`
         * и с `V11` при `event = call (5)` посимвольно; в этой копии меняется
         * только байт `event`.
         */
        const val HEADER_AND_BODY =
            "20100600ee0234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"
    }
}
