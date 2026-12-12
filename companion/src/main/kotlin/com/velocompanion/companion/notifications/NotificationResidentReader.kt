package com.velocompanion.companion.notifications

import com.velocompanion.companion.ride.ResidentKind
import com.velocompanion.companion.ride.ResidentRequest
import com.velocompanion.companion.ride.ResidentSource
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload

/**
 * Читатель кадра `notification`: байт `event` → запрос жильца центральной сцены
 * (E02-REQ-153..156, ADR-009).
 *
 * Здесь заканчивается провод и начинается сцена: кадр не знает про приоритеты, а
 * сцена не знает про байты. Значение `call (5)` — аддитивное значение
 * существующего поля, поэтому читатель, который его не знает, обязан вести себя
 * ровно как раньше: показать карточку как `posted` на 800 и посчитать
 * `unknown_event` (ADR-005, ADR-009). Так деградация безопасная в обе стороны:
 * старый `companion` не поднимает звонок до 900, но и не теряет его.
 *
 * @param knownEvents значения, которые этот читатель знает. По умолчанию — все
 *   пять; тест (и старая сборка) передаёт набор без `call`, чтобы проверить
 *   безопасный дефолт.
 */
class NotificationResidentReader(
    private val knownEvents: Set<Int> = DEFAULT_KNOWN,
) {

    /** Счётчик `unknown_event` из ADR-005: в журнал его отдаст s08. */
    var unknownEventCount: Int = 0
        private set

    /**
     * `null` — кадр не приносит жильца: `removed` снимает карточку, а снятие
     * принадлежит источнику (`E04`), а не сцене.
     */
    fun read(payload: NotificationPayload): ResidentRequest? = read(payload.event)

    fun read(event: Int): ResidentRequest? {
        if (event !in knownEvents) {
            unknownEventCount += 1
            return notification()
        }
        return when (event) {
            NotificationEvent.REMOVED -> null
            NotificationEvent.MISSED_CALL -> incident(ResidentKind.MissedCall)
            NotificationEvent.CALL -> ResidentRequest(
                kind = ResidentKind.Call,
                source = ResidentSource.CallPipeline,
            )

            else -> notification()
        }
    }

    private fun notification(): ResidentRequest = ResidentRequest(
        kind = ResidentKind.Notification,
        source = ResidentSource.NotificationPipeline,
    )

    private fun incident(kind: ResidentKind): ResidentRequest = ResidentRequest(
        kind = kind,
        source = ResidentSource.NotificationPipeline,
    )

    companion object {

        /** Все значения реестра v1.0: 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call. */
        val DEFAULT_KNOWN: Set<Int> = setOf(
            NotificationEvent.POSTED,
            NotificationEvent.UPDATED,
            NotificationEvent.REMOVED,
            NotificationEvent.MISSED_CALL,
            NotificationEvent.CALL,
        )

        /** Читатель до `call (5)`: так ведёт себя сборка, которой значение незнакомо. */
        val KNOWS_NO_CALL: Set<Int> = setOf(
            NotificationEvent.POSTED,
            NotificationEvent.UPDATED,
            NotificationEvent.REMOVED,
            NotificationEvent.MISSED_CALL,
        )
    }
}
