package com.velocompanion.primary.notifications

/**
 * Rider-facing copy of the «Уведомления» section (E04-REQ-03..08, E04-REQ-12,
 * E04-REQ-17). It lives beside the pure section model so the JVM tests can
 * assert the exact Russian wording the rider sees.
 */
object NotificationsSectionCopy {

    const val TITLE: String = "Уведомления"

    const val ACCESS_GRANTED: String = "Доступ к уведомлениям есть"
    const val ACCESS_DENIED: String = "Нет доступа к уведомлениям"
    const val ACCESS_DENIED_REASON: String =
        "Слушатель уведомлений выключен или отозван в системных настройках: руль не узнает об уведомлениях."
    const val ACTION_OPEN_ACCESS: String = "Открыть настройки доступа"

    const val FILTER_LABEL: String = "Фильтр"
    const val FAVOURITES_LABEL: String = "Избранные отправители"
    const val FAVOURITES_HINT: String =
        "Имя или номер из уведомления. Список хранится только на этом телефоне; доступ к контактам не нужен."
    const val FAVOURITES_EMPTY: String = "Список пуст: проходят только звонки и пропущенные."
    const val FAVOURITE_INPUT_LABEL: String = "Имя или номер"
    const val ACTION_ADD_FAVOURITE: String = "Добавить"
    const val ACTION_REMOVE_FAVOURITE: String = "Удалить"

    /** Same value as `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`. */
    const val SETTINGS_ACTION: String = "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
}

/** Whether the rider granted the special notification-listener access. */
sealed interface NotificationAccessState {
    data object Granted : NotificationAccessState
    data object Denied : NotificationAccessState
}

/** The one action of the access row (E04-REQ-05, E04-REQ-08). */
enum class NotificationSectionAction {
    OPEN_LISTENER_SETTINGS,
}

/**
 * Pure state of the «Уведомления» section on the existing primary screen
 * (E04-REQ-03..05, E04-REQ-08, E04-REQ-12..17, E04-REQ-24).
 *
 * The section is not a separate screen: it renders inside the existing
 * pairing/onboarding screen, stays visible after onboarding, and carries the
 * access state with one settings action, the three filters and local favourites.
 */
data class NotificationsSectionState(
    val access: NotificationAccessState,
    val filter: NotificationFilter,
    val filters: List<NotificationFilter>,
    val favourites: List<String>,
) {
    val title: String get() = NotificationsSectionCopy.TITLE

    val accessText: String
        get() = when (access) {
            NotificationAccessState.Granted -> NotificationsSectionCopy.ACCESS_GRANTED
            NotificationAccessState.Denied -> NotificationsSectionCopy.ACCESS_DENIED
        }

    val accessReason: String?
        get() = when (access) {
            NotificationAccessState.Granted -> null
            NotificationAccessState.Denied -> NotificationsSectionCopy.ACCESS_DENIED_REASON
        }

    val accessActionLabel: String get() = NotificationsSectionCopy.ACTION_OPEN_ACCESS

    val accessAction: NotificationSectionAction
        get() = NotificationSectionAction.OPEN_LISTENER_SETTINGS

    val emptyFavouritesHint: String?
        get() = if (favourites.isEmpty()) NotificationsSectionCopy.FAVOURITES_EMPTY else null
}

fun notificationsSectionState(
    listenerEnabled: Boolean,
    settings: NotificationSettings,
): NotificationsSectionState = NotificationsSectionState(
    access = if (listenerEnabled) NotificationAccessState.Granted else NotificationAccessState.Denied,
    filter = settings.filter,
    filters = NotificationFilter.entries.toList(),
    favourites = settings.favourites,
)
