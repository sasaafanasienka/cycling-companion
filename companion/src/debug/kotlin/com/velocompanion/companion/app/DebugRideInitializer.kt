package com.velocompanion.companion.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import com.velocompanion.companion.ride.FakeRideFrameSource
import com.velocompanion.companion.ride.RideSourceProvider

/**
 * Отладочная проводка экрана поездки: подключает фейковый источник кадров.
 *
 * Только debug-сборка. Провайдер создаётся системой до `Application.onCreate`,
 * поэтому к моменту нажатия «Экран поездки» источник уже зарегистрирован. В
 * release этого класса и провайдера нет — экран недоступен до `E01` s08.
 */
class DebugRideInitializer : ContentProvider() {

    override fun onCreate(): Boolean {
        RideSourceProvider.register { options ->
            FakeRideFrameSource(
                noLink = options.noLink,
                versionIncompatible = options.versionIncompatible,
            )
        }
        // Экран сопряжения тоже получает debug-сценарии: на эмуляторе нет ни
        // BLE, ни системного спаривания, и состояния поиска, ожидания и чужого
        // телефона иначе не снять (s04).
        DebugOnboardingScenario.register()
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
