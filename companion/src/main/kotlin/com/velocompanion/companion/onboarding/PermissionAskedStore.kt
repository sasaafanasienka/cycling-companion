package com.velocompanion.companion.onboarding

import android.content.Context
import androidx.core.content.edit

/**
 * Помнит, что системный диалог разрешений уже показывали (E01-REQ-78).
 *
 * Без этого флага отказ «навсегда» не отличить от «ещё не спрашивали»:
 * `shouldShowRequestPermissionRationale` возвращает `false` в обоих случаях.
 * Флаг переживает перезапуск процесса, поэтому кнопка «Открыть настройки
 * приложения» не пропадает после смерти Activity.
 */
class PermissionAskedStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Диалог уже показывали хотя бы раз. */
    fun asked(): Boolean = prefs.getBoolean(KEY_ASKED, false)

    /** Отметить показ диалога (вызывается после ответа системы). */
    fun markAsked() {
        prefs.edit { putBoolean(KEY_ASKED, true) }
    }

    private companion object {
        const val PREFS: String = "velocompanion.onboarding"
        const val KEY_ASKED: String = "permissions_asked"
    }
}
