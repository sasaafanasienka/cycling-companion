package com.velocompanion.primary.notifications

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the rider chose in the «Уведомления» section (E04-REQ-12..19):
 * the filter, default [NotificationFilter.ALL_APPS], and the local favourites
 * list of non-empty names or numbers. It lives on the primary only.
 */
data class NotificationSettings(
    val filter: NotificationFilter = NotificationFilter.ALL_APPS,
    val favourites: List<String> = emptyList(),
) {

    companion object {

        /** Trimmed non-empty entry, or `null` when the rider typed nothing usable. */
        fun sanitizeFavourite(raw: String): String? =
            raw.trim().takeIf { it.isNotEmpty() }

        fun sanitized(filter: NotificationFilter, favourites: Iterable<String>): NotificationSettings {
            val seen = mutableSetOf<String>()
            val clean = favourites.mapNotNull(::sanitizeFavourite)
                .filter { entry -> seen.add(entry.lowercase()) }
            return NotificationSettings(filter = filter, favourites = clean)
        }
    }
}

/** Persistence seam for the notification section; JVM tests provide their own store. */
interface NotificationSettingsStore {

    fun load(): NotificationSettings

    fun save(settings: NotificationSettings)
}

/**
 * Schema-versioned `SharedPreferences` storage on the primary (E04-REQ-14..15,
 * INV-6): the filter and the local favourites list survive process restarts and
 * app updates, and unknown schema or values fall back to safe defaults.
 */
class SharedPreferencesNotificationSettingsStore(
    private val prefs: SharedPreferences,
) : NotificationSettingsStore {

    override fun load(): NotificationSettings {
        if (prefs.getInt(KEY_SCHEMA, 0) != SCHEMA_VERSION) return NotificationSettings()
        val filter = NotificationFilter.fromWire(prefs.getString(KEY_FILTER, null))
        val favourites = prefs.getStringSet(KEY_FAVOURITES, emptySet()).orEmpty()
        return NotificationSettings.sanitized(filter, favourites)
    }

    override fun save(settings: NotificationSettings) {
        val clean = NotificationSettings.sanitized(settings.filter, settings.favourites)
        prefs.edit {
            putInt(KEY_SCHEMA, SCHEMA_VERSION)
            putString(KEY_FILTER, clean.filter.wire)
            putStringSet(KEY_FAVOURITES, LinkedHashSet(clean.favourites))
        }
    }

    companion object {

        const val PREFS_NAME: String = "velocompanion.notifications"
        const val SCHEMA_VERSION: Int = 1
        const val KEY_SCHEMA: String = "schema_version"
        const val KEY_FILTER: String = "filter"
        const val KEY_FAVOURITES: String = "favourites"
    }
}

/**
 * The one owner of the notification section in the primary process
 * (E04-REQ-14..17, AD-14): exposes [settings] as a `StateFlow` and writes every
 * change through the store so a new process reads the same filter and list.
 */
class NotificationSettingsRepository(
    private val store: NotificationSettingsStore,
) {

    private val _settings = MutableStateFlow(store.load())

    val settings: StateFlow<NotificationSettings> = _settings.asStateFlow()

    fun setFilter(filter: NotificationFilter) {
        update { it.copy(filter = filter) }
    }

    /**
     * Add a local favourite. Blank input is rejected; a case-insensitive
     * duplicate is ignored because matching itself is case-insensitive.
     */
    fun addFavourite(raw: String): Boolean {
        val entry = NotificationSettings.sanitizeFavourite(raw) ?: return false
        val current = _settings.value
        if (current.favourites.any { it.equals(entry, ignoreCase = true) }) return false
        update { it.copy(favourites = it.favourites + entry) }
        return true
    }

    fun removeFavourite(entry: String) {
        val target = entry.trim()
        if (target.isEmpty()) return
        update { current ->
            current.copy(
                favourites = current.favourites.filterNot { it.trim().equals(target, ignoreCase = true) },
            )
        }
    }

    private fun update(transform: (NotificationSettings) -> NotificationSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        store.save(next)
    }
}
