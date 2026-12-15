package com.velocompanion.primary.app

import com.velocompanion.primary.R
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Уведомление сервиса поездки на JVM (E01-REQ-105).
 *
 * Реальное уведомление собирает `RideSessionService` ровно из этого описания;
 * тест утверждает, что оно ongoing на канале LOW и несёт действие «Закончить
 * поездку». Проверка не требует Robolectric — Android-обёртка над описанием
 * остаётся тонкой и не может изменить состав действия.
 */
class RideNotificationContentTest {

    @Test
    fun `the ride notification is ongoing with an End ride action`() {
        val spec = RideNotificationContent.spec()

        assertTrue(spec.ongoing)
        assertEquals(RideNotificationImportance.LOW, spec.importance)
        assertEquals(RideNotificationContent.CHANNEL_ID, spec.channelId)
        assertEquals(1, spec.actions.size)
        val action = spec.actions.single()
        assertEquals(RideNotificationContent.ACTION_END_RIDE, action.id)
        assertEquals(R.string.action_end_ride, action.titleRes)
        assertFalse(action.id.isBlank())
    }
}
