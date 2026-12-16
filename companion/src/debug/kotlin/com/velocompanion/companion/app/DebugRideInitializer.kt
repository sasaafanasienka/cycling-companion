package com.velocompanion.companion.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.velocompanion.companion.ride.CompanionRideRuntime
import com.velocompanion.companion.ride.FakeRideFrameSource
import com.velocompanion.companion.ride.RideSourceProvider
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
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
        val app = context?.applicationContext
        RideSourceProvider.register { options ->
            if (options.demoStream && app != null) DebugRideJournal.attach(app)
            when {
                options.demoStream && options.demoStale -> {
                    DebugStationaryPrimary.start(DebugRideScenario.Stale)
                    CompanionRideRuntime.feed
                }

                options.demoStream && options.demoEnd -> {
                    DebugStationaryPrimary.start(DebugRideScenario.End)
                    CompanionRideRuntime.feed
                }

                options.demoStream && options.demoFilter -> {
                    // Debug-only: one notification frame carries verdict 2 so the
                    // read-only filter row can be screenshotted before E04 exists.
                    DebugStationaryPrimary.start(DebugRideScenario.Stationary)
                    DebugStationaryPrimary.emitFilterVerification()
                    CompanionRideRuntime.feed
                }

                options.demoStream && options.stationary -> {
                    // Debug-only simulated primary: the frame still goes through
                    // the real protocol parser and `CompanionRideFeed`, so the
                    // emulator screenshot proves the live screen path.
                    DebugStationaryPrimary.start(DebugRideScenario.Stationary)
                    CompanionRideRuntime.feed
                }

                options.demoStream -> {
                    FakeRideFrameSource(
                        noLink = options.noLink,
                        versionIncompatible = options.versionIncompatible,
                    )
                }

                else -> CompanionRideRuntime.feed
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

/** Сценарий отладочного «primary» на эмуляторе (только debug). */
private enum class DebugRideScenario {
    /** Стоячая поездка 0 км/ч каждый тик — прежний сценарий E01 s08. */
    Stationary,

    /** Несколько живых кадров, пауза длиннее 3 с (stale), затем снова кадры. */
    Stale,

    /** Несколько живых кадров, затем `ride_control(end)` и остановка. */
    End,
}

/**
 * Debug-only «primary» для скриншотов на эмуляторе: 1 Гц настоящих
 * `telemetry` + `position` кадров через тот же `CompanionRideFeed` и `:protocol`,
 * что и линк.
 *
 * В release этого класса нет; на эмуляторе нет второго телефона по BLE, поэтому
 * сценарии Stale/End гоняют реальные кадры протокола через рабочий путь
 * экрана. Stale после трёх кадров (`t=0..2`) молчит 10 с: значения уходят в
 * stale на `t=5` и оживают на `t=12`; End после трёх кадров на `t=4` шлёт
 * `ride_control(end)`, то есть внутри 3-секундного окна.
 */
private object DebugStationaryPrimary {

    private val handler = Handler(Looper.getMainLooper())
    private var running: Boolean = false
    private var scenario: DebugRideScenario = DebugRideScenario.Stationary
    private var seq: Int = 0
    private var elapsedSeconds: Long = 0L
    private var ticks: Int = 0

    private val resume: Runnable = Runnable {
        if (running) handler.post(tick)
    }

    private val endRide: Runnable = Runnable {
        if (!running) return@Runnable
        CompanionRideRuntime.feed.onFrame(
            Frame(seq = seq++, payload = RideControlPayload(RideAction.END)),
        )
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            if (!running) return
            emitFrames()
            ticks += 1
            when (scenario) {
                DebugRideScenario.Stationary -> handler.postDelayed(this, TICK_MS)
                DebugRideScenario.Stale -> when {
                    ticks < LIVE_FRAMES -> handler.postDelayed(this, TICK_MS)
                    ticks == LIVE_FRAMES -> handler.postDelayed(resume, STALE_PAUSE_MS)
                    else -> handler.postDelayed(this, TICK_MS)
                }

                DebugRideScenario.End -> when {
                    ticks < LIVE_FRAMES -> handler.postDelayed(this, TICK_MS)
                    ticks == LIVE_FRAMES -> handler.postDelayed(endRide, END_DELAY_MS)
                }
            }
        }
    }

    fun start(requested: DebugRideScenario) {
        if (running) return
        running = true
        scenario = requested
        ticks = 0
        DebugRideJournal.startRide()
        handler.post(tick)
    }

    /** Один кадр `notification` с `verdict = 2` для строки фильтра (E02-REQ-124). */
    fun emitFilterVerification() {
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                payload = NotificationPayload(
                    event = NotificationEvent.POSTED,
                    verdict = 2,
                    notifId = 1,
                    iconId = 0,
                    sender = "Проверка",
                    text = "Только звонки",
                ),
            ),
        )
    }

    private fun emitFrames() {
        val feed = CompanionRideRuntime.feed
        feed.onLinkUp()
        when (scenario) {
            DebugRideScenario.Stationary -> {
                val sampledAt = SystemClock.elapsedRealtime() and 0xFFFF_FFFFL
                feed.onFrame(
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
                feed.onFrame(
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
            }

            DebugRideScenario.Stale, DebugRideScenario.End -> {
                val sampledAt = SystemClock.elapsedRealtime() and 0xFFFF_FFFFL
                feed.onFrame(
                    Frame(
                        seq = seq++,
                        payload = TelemetryPayload(
                            speedCentimetersPerSecond = DEMO_SPEED_CMS,
                            distanceMeters = DEMO_DISTANCE_METERS,
                            elapsedSeconds = DEMO_ELAPSED_SECONDS,
                            sampledAtMillis = sampledAt,
                            batteryPercent = 84,
                            gpsFix = TelemetryPayload.GPS_FIX_3D,
                            gpsStale = false,
                            rideRunning = true,
                        ),
                    ),
                )
                feed.onFrame(
                    Frame(
                        seq = seq++,
                        payload = PositionPayload(
                            latitudeE7 = 0,
                            longitudeE7 = 0,
                            speedCentimetersPerSecond = DEMO_SPEED_CMS,
                            accuracyDecimeters = 50,
                            fixQuality = TelemetryPayload.GPS_FIX_3D,
                            ownFix = false,
                            gapBefore = false,
                            sampledAtMillis = sampledAt,
                        ),
                    ),
                )
            }
        }
    }

    private const val TICK_MS = 1_000L
    private const val LIVE_FRAMES = 3
    private const val STALE_PAUSE_MS = 10_000L
    private const val END_DELAY_MS = 2_000L

    /** 37 км/ч, 24,8 км, 1:12 — значения из контракта для читаемого скриншота. */
    private const val DEMO_SPEED_CMS = 1_028
    private const val DEMO_DISTANCE_METERS = 24_800L
    private const val DEMO_ELAPSED_SECONDS = 4_320L
}
