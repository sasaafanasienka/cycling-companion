package com.velocompanion.primary.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri

/**
 * Отладочная проводка экрана сопряжения: сценарии состояний без радио.
 *
 * Только debug-сборка. Провайдер создаётся системой до `Application.onCreate`,
 * поэтому к моменту старта активности сценарий уже зарегистрирован. В release
 * этого класса и провайдера нет: экран показывает только настоящие факты.
 */
class DebugPairingInitializer : ContentProvider() {

    override fun onCreate(): Boolean {
        DebugPairingScenario.register()
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
