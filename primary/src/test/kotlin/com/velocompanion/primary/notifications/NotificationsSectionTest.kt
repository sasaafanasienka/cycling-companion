package com.velocompanion.primary.notifications

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pure state of the «Уведомления» section on the existing primary screen
 * (E04-REQ-03..05, E04-REQ-08..12, E04-REQ-17, E04-REQ-24).
 */
class NotificationsSectionTest {

    @Test
    fun `the section title is exactly notifications and it carries one settings action`() {
        val state = notificationsSectionState(listenerEnabled = true, settings = NotificationSettings())
        assertEquals("Уведомления", state.title)
        assertEquals(NotificationSectionAction.OPEN_LISTENER_SETTINGS, state.accessAction)
        assertEquals(
            "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS",
            NotificationsSectionCopy.SETTINGS_ACTION,
        )
        assertTrue(state.accessActionLabel.isNotBlank())
    }

    @Test
    fun `a disabled listener shows the explicit denied state with its reason`() {
        val state = notificationsSectionState(listenerEnabled = false, settings = NotificationSettings())

        assertEquals(NotificationAccessState.Denied, state.access)
        assertEquals("Нет доступа к уведомлениям", state.accessText)
        assertEquals(NotificationsSectionCopy.ACCESS_DENIED_REASON, state.accessReason)
        assertTrue(state.accessReason?.isNotBlank() == true)
        assertEquals("Открыть настройки доступа", state.accessActionLabel)
    }

    @Test
    fun `a granted listener shows the granted state without a denied reason`() {
        val state = notificationsSectionState(listenerEnabled = true, settings = NotificationSettings())

        assertEquals(NotificationAccessState.Granted, state.access)
        assertEquals("Доступ к уведомлениям есть", state.accessText)
        assertNull(state.accessReason)
    }

    @Test
    fun `exactly three filters are offered and the selected one mirrors settings`() {
        val state = notificationsSectionState(
            listenerEnabled = true,
            settings = NotificationSettings(filter = NotificationFilter.CALLS_ONLY),
        )

        assertEquals(NotificationFilter.entries, state.filters)
        assertEquals(
            listOf("Все приложения", "Только звонки", "Избранные"),
            state.filters.map { it.label },
        )
        assertEquals(NotificationFilter.CALLS_ONLY, state.filter)
    }

    @Test
    fun `an empty favourites list advertises the calls-only outcome and entries are shown`() {
        val empty = notificationsSectionState(true, NotificationSettings(favourites = emptyList()))
        assertEquals("Список пуст: проходят только звонки и пропущенные.", empty.emptyFavouritesHint)

        val withEntries = notificationsSectionState(true, NotificationSettings(favourites = listOf("Мама")))
        assertNull(withEntries.emptyFavouritesHint)
        assertEquals(listOf("Мама"), withEntries.favourites)
        assertTrue(NotificationsSectionCopy.FAVOURITES_HINT.contains("доступ к контактам не нужен"))
    }
}
