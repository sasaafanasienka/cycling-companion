package com.velocompanion.companion.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.velocompanion.companion.ride.CompanionRideRuntime
import com.velocompanion.companion.ride.FakeRideFrameSource
import com.velocompanion.companion.ride.RideSourceProvider
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.TelemetryPayload

/**
 * Отладочная проводка экрана поездки.
 *
 * Живой источник (`CompanionRideRuntime.feed`) работает и в debug, и в release.
 * Фейк подключается только по флагу `demo_stream` и только в этой сборке:
 * без флага отладочная проводка отдаёт тот же живой поток из линка, что и
 * продукт (E01-REQ-68, INV-13).
 */
class DebugRideInitializer : ContentProvider() {

    override fun onCreate(): Boolean {
        RideSourceProvider.register { options ->
            if (options.demoStream && options.stationary) {
                // Debug-only simulated primary: the frame still goes through
                // the real protocol parser and `CompanionRideFeed`, so the
                // emulator screenshot proves the live screen path.
                DebugStationaryPrimary.start()
                CompanionRideRuntime.feed
            } else if (options.demoStream) {
                FakeRideFrameSource(
                    noLink = options.noLink,
                    versionIncompatible = options.versionIncompatible,
                )
            } else {
                CompanionRideRuntime.feed
            }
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

/**
 * Debug-only «стоячий primary»: 1 Гц настоящих `telemetry` + `position` кадров
 * через тот же `CompanionRideFeed`, что и линк.
 *
 * Нужен только для скриншота экрана поездки на эмуляторе, где нет второго
 * телефона по BLE: кадры собираются через `:protocol` и разбираются рабочим
 * путём, а флаг `demo_stream` + `stationary` не существует в release.
 */
private object DebugStationaryPrimary {

    private val handler = Handler(Looper.getMainLooper())
    private var running: Boolean = false
    private var seq: Int = 0
    private var elapsedSeconds: Long = 0L

    private val tick = object : Runnable {
        override fun run() {
            val sampledAt = elapsedSeconds * 1_000L
            CompanionRideRuntime.feed.onLinkUp()
            CompanionRideRuntime.feed.onFrame(
                Frame(
                    seq = seq++,
                    payload = TelemetryPayload(
                        speedCentimetersPerSecond = 0,
                        distanceMeters = 0L,
                        elapsedSeconds = elapsedSeconds,
                        sampledAtMillis = sampledAt,
                        batteryPercent = 84,
                        gpsFix = TelemetryPayload.GPS_FIX_3D,
                        gpsStale = false,
                        rideRunning = true,
                    ),
                ),
            )
            CompanionRideRuntime.feed.onFrame(
                Frame(
                    seq = seq++,
                    payload = PositionPayload(
                        latitudeE7 = 0,
                        longitudeE7 = 0,
                        speedCentimetersPerSecond = 0,
                        accuracyDecimeters = 50,
                        fixQuality = TelemetryPayload.GPS_FIX_3D,
                        ownFix = false,
                        gapBefore = false,
                        sampledAtMillis = sampledAt,
                    ),
                ),
            )
            elapsedSeconds += 1L
            handler.postDelayed(this, 1_000L)
        }
    }

    fun start() {
        if (running) return
        running = true
        handler.post(tick)
    }
}
