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
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState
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

                options.demoStream && options.demoMedia != null -> {
                    // Debug-only: E05 s01 media card/state screenshots go through
                    // the real protocol parser and `CompanionRideFeed`, like the
                    // other emulator scenarios. The command sink simulates the
                    // primary's transport/ack without a real player.
                    DebugStationaryPrimary.start(DebugRideScenario.Stationary)
                    DebugStationaryPrimary.emitMediaScenario(options.demoMedia)
                    DebugStationaryPrimary.installMediaCommandSink()
                    CompanionRideRuntime.feed
                }

                options.demoStream && options.demoNotification != null -> {
                    // Debug-only: the card/queue screenshots of E04 s02 go through
                    // the real protocol parser and `CompanionRideFeed`, like the
                    // other emulator scenarios. `demo_position` adds the moving
                    // E03 s02 position route (puck and ride line) under the card.
                    DebugStationaryPrimary.start(
                        if (options.demoPosition) DebugRideScenario.Position else DebugRideScenario.Stationary,
                    )
                    DebugStationaryPrimary.emitNotificationScenario(options.demoNotification)
                    CompanionRideRuntime.feed
                }

                options.demoStream && options.demoFallback -> {
                    // Debug-only: E03 s03 emulator proof of the fallback return:
                    // link is down first, then a primary position >300 m away.
                    DebugStationaryPrimary.start(DebugRideScenario.FallbackReturn)
                    CompanionRideRuntime.feed
                }

                options.demoStream && options.demoPosition -> {
                    // Debug-only: E03 s02 emulator proof of the moving puck, ride
                    // line and gap through the real feed and position frames.
                    DebugStationaryPrimary.start(DebugRideScenario.Position)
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

    /** E03 s02: движущийся ряд `position` с разрывом `gapBefore` для карты. */
    Position,

    /** E03 s03: связь потеряна, затем primary возвращается дальше 300 м. */
    FallbackReturn,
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

    /** How long the simulated primary waits before acking a media command (debug only). */
    private var mediaAckDelayMs: Long = MEDIA_ACK_DELAY_MS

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
                DebugRideScenario.Position -> handler.postDelayed(this, TICK_MS)
                DebugRideScenario.FallbackReturn -> handler.postDelayed(this, TICK_MS)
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

    /**
     * Debug-only notification scenarios for the E04 s02 emulator screenshots.
     * Every frame goes through `CompanionRideFeed` and the real protocol
     * parser; only the "primary" is simulated.
     */
    fun emitNotificationScenario(mode: String) {
        val start = NOTIFICATION_DEMO_DELAY_MS
        when (mode) {
            "burst" -> handler.postDelayed({
                emitIcon()
                emitPosted(1, "Аня", "Привет! Как ты?", 1)
                emitPosted(2, "Работа", "Совещание в 15:00", 1)
                emitPosted(3, "Семья", "Позвони маме", 1)
            }, start)

            "updated" -> {
                handler.postDelayed({
                    emitIcon()
                    emitPosted(1, "Аня", "Привет!", 1)
                }, start)
                handler.postDelayed({
                    emitUpdated(1, "Аня", "Обновлённый текст сообщения", 1)
                }, start + NOTIFICATION_DEMO_UPDATE_MS)
            }

            "removed" -> {
                handler.postDelayed({
                    emitIcon()
                    emitPosted(1, "Аня", "Первое сообщение", 1)
                    emitPosted(2, "Работа", "Второе сообщение", 1)
                }, start)
                handler.postDelayed({
                    emitRemoved(1)
                }, start + NOTIFICATION_DEMO_UPDATE_MS)
            }

            "long" -> handler.postDelayed({
                emitIcon()
                emitPosted(
                    1,
                    "Очень длинное имя отправителя",
                    "Длинный текст уведомления, который занимает четыре строки на руле и проверяет предел налезания на карту без потери точки положения и атрибуции.",
                    1,
                )
            }, start)

            "swipe" -> handler.postDelayed({
                emitIcon()
                emitPosted(1, "Аня", "Смахни меня влево", 1)
                emitPosted(2, "Работа", "Следующая карточка", 1)
            }, start)

            "filter" -> handler.postDelayed({
                emitIcon()
                emitPosted(1, "Проверка", "Только звонки", 2)
            }, start)

            "call" -> {
                // E04 s03: A and B are queued, then a ringing call preempts A
                // at 900. The call holds until a removed frame (not sent here),
                // so the emulator can show the frozen queue and the call card.
                handler.postDelayed({
                    emitIcon()
                    emitPosted(1, "Аня", "Привет! Как ты?", 1)
                    emitPosted(2, "Работа", "Совещание в 15:00", 1)
                }, start)
                handler.postDelayed({
                    emitCall(3, "Мама")
                }, start + CALL_DEMO_DELAY_MS)
            }

            "missed" -> {
                // E04 s03: the call is removed, then the primary posts missed_call
                // with a new id; the missed card lasts 8 s and becomes the chip.
                handler.postDelayed({
                    emitIcon()
                    emitPosted(1, "Аня", "Привет! Как ты?", 1)
                    emitPosted(2, "Работа", "Совещание в 15:00", 1)
                }, start)
                handler.postDelayed({
                    emitCall(3, "Мама")
                }, start + CALL_DEMO_DELAY_MS)
                handler.postDelayed({
                    emitRemoved(3)
                }, start + CALL_DEMO_REMOVE_MS)
                handler.postDelayed({
                    emitMissed(4, "Мама")
                }, start + CALL_DEMO_MISSED_MS)
            }
        }
    }

    /**
     * Debug-only media scenarios for the E05 s01 emulator screenshots. Every
     * frame goes through `CompanionRideFeed` and the real protocol payloads;
     * only the "primary" is simulated. `long` applies the same wire truncation
     * as the real primary so the companion sees the TRUNCATED bit.
     */
    fun emitMediaScenario(mode: String) {
        mediaAckDelayMs = if (mode == "pending") MEDIA_PENDING_ACK_DELAY_MS else MEDIA_ACK_DELAY_MS
        val start = MEDIA_DEMO_DELAY_MS
        when (mode) {
            "card" -> handler.postDelayed({
                emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
            }, start)

            "paused" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PAUSED, "Spotify", "Плот", "Земфира")
                }, start + MEDIA_DEMO_STATE_MS)
            }

            "unknown" -> handler.postDelayed({
                emitMedia(MediaPlaybackState.PAUSED, "Плеер", "", "")
            }, start)

            "none" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.NONE, "", "", "")
                }, start + MEDIA_DEMO_NONE_MS)
            }

            "long" -> handler.postDelayed({
                emitMedia(
                    MediaPlaybackState.PLAYING,
                    "Очень длинное имя музыкального приложения для проверки обрезки",
                    "Очень длинное название трека, которое не помещается в одну строку карточки",
                    "Очень длинное имя исполнителя, которое тоже не помещается",
                )
            }, start)

            "preempt" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitIcon()
                    emitPosted(1, "Аня", "Привет! Как ты?", 1)
                }, start + MEDIA_DEMO_PREEMPT_MS)
            }

            "pending" -> handler.postDelayed({
                emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
            }, start)

            // E05 s02 debug-only scenarios: a pause arrives after the card has
            // already collapsed, so the strip must keep its size and only
            // change the glyph; a notification/call/state-none arrives after
            // the 8 s collapse, so the strip is the form that hides/restores.
            "strip_paused" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PAUSED, "Spotify", "Плот", "Земфира")
                }, start + MEDIA_DEMO_AFTER_COLLAPSE_MS)
            }

            "preempt_strip" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitIcon()
                    emitPosted(1, "Аня", "Привет! Как ты?", 1)
                }, start + MEDIA_DEMO_AFTER_COLLAPSE_MS)
            }

            "call_strip" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitCall(7, "Мама")
                }, start + MEDIA_DEMO_AFTER_COLLAPSE_MS)
                handler.postDelayed({
                    emitRemoved(7)
                }, start + MEDIA_DEMO_AFTER_COLLAPSE_MS + MEDIA_DEMO_CALL_MS)
            }

            "call_full" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitCall(8, "Мама")
                }, start + MEDIA_DEMO_CALL_FULL_MS)
                handler.postDelayed({
                    emitRemoved(8)
                }, start + MEDIA_DEMO_CALL_FULL_MS + MEDIA_DEMO_CALL_MS)
            }

            "none_strip" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.NONE, "", "", "")
                }, start + MEDIA_DEMO_AFTER_COLLAPSE_MS)
            }

            // E05 s04 debug-only scenarios: a metadata/player change while the
            // card is full and while it has collapsed to the three-button
            // strip. The companion receives only media_metadata, as it does
            // from the real primary, so the surface must update in place.
            "card_track" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitMedia(
                        MediaPlaybackState.PLAYING,
                        "Яндекс Музыка",
                        "Второй трек",
                        "Другой исполнитель",
                    )
                }, start + MEDIA_DEMO_CARD_TRACK_MS)
            }

            "strip_track" -> {
                handler.postDelayed({
                    emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
                }, start)
                handler.postDelayed({
                    emitMedia(
                        MediaPlaybackState.PLAYING,
                        "Яндекс Музыка",
                        "Второй трек",
                        "Другой исполнитель",
                    )
                }, start + MEDIA_DEMO_AFTER_COLLAPSE_MS + MEDIA_DEMO_STRIP_TRACK_MS)
            }

            else -> handler.postDelayed({
                emitMedia(MediaPlaybackState.PLAYING, "Spotify", "Плот", "Земфира")
            }, start)
        }
    }

    /** Install the debug command sink that answers a media command with an `ack`. */
    fun installMediaCommandSink() {
        CompanionRideRuntime.feed.mediaCommandSink = { _, commandId ->
            handler.postDelayed({
                CompanionRideRuntime.feed.onFrame(
                    Frame(seq = seq++, payload = AckPayload(ackedSeq = commandId, status = 0)),
                )
            }, mediaAckDelayMs)
            true
        }
    }

    private fun emitMedia(state: Int, player: String, title: String, artist: String) {
        val original = MediaMetadataPayload(
            state = state,
            player = player,
            title = title,
            artist = artist,
        )
        val wire = original.copy(
            player = original.playerOnWire,
            title = original.titleOnWire,
            artist = original.artistOnWire,
        )
        val flags = if (original.wasTruncated) {
            FrameFlags(FrameFlags.TRUNCATED)
        } else {
            FrameFlags.NONE
        }
        CompanionRideRuntime.feed.onFrame(Frame(seq = seq++, flags = flags, payload = wire))
    }

    private fun emitCall(id: Int, sender: String) {
        val payload = NotificationPayload(
            event = NotificationEvent.CALL,
            verdict = 1,
            notifId = id,
            iconId = 0,
            sender = sender,
            text = "",
        )
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                payload = payload.copy(sender = payload.senderOnWire, text = payload.textOnWire),
            ),
        )
    }

    private fun emitMissed(id: Int, sender: String) {
        val payload = NotificationPayload(
            event = NotificationEvent.MISSED_CALL,
            verdict = 1,
            notifId = id,
            iconId = 0,
            sender = sender,
            text = "",
        )
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                payload = payload.copy(sender = payload.senderOnWire, text = payload.textOnWire),
            ),
        )
    }

    private fun emitIcon() {
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                payload = IconPayload(
                    iconId = DEMO_ICON_ID,
                    packageDigest = DEMO_PACKAGE_DIGEST,
                    format = IconPayload.FORMAT_MONOCHROME_16X16,
                    bitmap = demoIconMask(),
                ),
            ),
        )
    }

    private fun emitPosted(id: Int, sender: String, text: String, verdict: Int) {
        val payload = NotificationPayload(
            event = NotificationEvent.POSTED,
            verdict = verdict,
            notifId = id,
            iconId = DEMO_ICON_ID,
            sender = sender,
            text = text,
        )
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                // The emulator primary is simulated, but the card must still see
                // the same wire limits as a real primary (E04-REQ-52..53).
                payload = payload.copy(sender = payload.senderOnWire, text = payload.textOnWire),
            ),
        )
    }

    private fun emitUpdated(id: Int, sender: String, text: String, verdict: Int) {
        val payload = NotificationPayload(
            event = NotificationEvent.UPDATED,
            verdict = verdict,
            notifId = id,
            iconId = DEMO_ICON_ID,
            sender = sender,
            text = text,
        )
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                payload = payload.copy(sender = payload.senderOnWire, text = payload.textOnWire),
            ),
        )
    }

    private fun emitRemoved(id: Int) {
        CompanionRideRuntime.feed.onFrame(
            Frame(
                seq = seq++,
                payload = NotificationPayload(
                    event = NotificationEvent.REMOVED,
                    verdict = 1,
                    notifId = id,
                    iconId = 0,
                    sender = "",
                    text = "",
                ),
            ),
        )
    }

    private fun demoIconMask(): ByteArray {
        val out = ByteArray(IconPayload.BITMAP_BYTES)
        DEMO_ICON_ROWS.forEachIndexed { y, row ->
            row.forEachIndexed { x, char ->
                if (char == '#') {
                    val index = y * 2 + x / 8
                    val bit = 1 shl (7 - (x % 8))
                    out[index] = (out[index].toInt() or bit).toByte()
                }
            }
        }
        return out
    }

    private fun emitFrames() {
        val feed = CompanionRideRuntime.feed
        if (scenario == DebugRideScenario.FallbackReturn && ticks < FALLBACK_LINK_RETURN_TICKS) {
            feed.onLinkDown()
            return
        }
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
                            latitudeE7 = DEMO_BASE_LATITUDE_E7,
                            longitudeE7 = DEMO_BASE_LONGITUDE_E7,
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

            DebugRideScenario.Position -> {
                val index = ticks.coerceAtMost(DEMO_ROUTE.lastIndex)
                val sampledAt = SystemClock.elapsedRealtime() and 0xFFFF_FFFFL
                feed.onFrame(
                    Frame(
                        seq = seq++,
                        payload = TelemetryPayload(
                            speedCentimetersPerSecond = DEMO_POSITION_SPEED_CMS,
                            distanceMeters = 100L + ticks * 7L,
                            elapsedSeconds = 30L + ticks,
                            sampledAtMillis = sampledAt,
                            batteryPercent = 84,
                            gpsFix = TelemetryPayload.GPS_FIX_3D,
                            gpsStale = false,
                            rideRunning = true,
                        ),
                    ),
                )
                // The four route points (including the gap) are emitted once;
                // later ticks keep the ride alive but freeze the map at the last
                // accepted puck so the emulator can capture the stable frame.
                if (ticks <= DEMO_ROUTE.lastIndex) {
                    val point = DEMO_ROUTE[index]
                    feed.onFrame(
                        Frame(
                            seq = seq++,
                            payload = PositionPayload(
                                latitudeE7 = point.first,
                                longitudeE7 = point.second,
                                speedCentimetersPerSecond = DEMO_POSITION_SPEED_CMS,
                                accuracyDecimeters = 50,
                                fixQuality = TelemetryPayload.GPS_FIX_3D,
                                ownFix = false,
                                gapBefore = index == DEMO_GAP_INDEX,
                                sampledAtMillis = sampledAt,
                            ),
                        ),
                    )
                }
            }

            DebugRideScenario.FallbackReturn -> {
                // E03 s03: after the fallback was armed by the rider's tap, the
                // primary returns at a point >300 m north of the demo base fix.
                val sampledAt = SystemClock.elapsedRealtime() and 0xFFFF_FFFFL
                feed.onFrame(
                    Frame(
                        seq = seq++,
                        payload = TelemetryPayload(
                            speedCentimetersPerSecond = DEMO_POSITION_SPEED_CMS,
                            distanceMeters = 100L + ticks * 7L,
                            elapsedSeconds = 30L + ticks,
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
                            latitudeE7 = DEMO_BASE_LATITUDE_E7 + FALLBACK_RETURN_LAT_DELTA_E7,
                            longitudeE7 = DEMO_BASE_LONGITUDE_E7,
                            speedCentimetersPerSecond = DEMO_POSITION_SPEED_CMS,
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
                            latitudeE7 = DEMO_BASE_LATITUDE_E7,
                            longitudeE7 = DEMO_BASE_LONGITUDE_E7,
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

    /** E03 s03: link is down for this many 1 s ticks, then primary returns. */
    private const val FALLBACK_LINK_RETURN_TICKS: Int = 14

    /** ≈445 m north of the demo base fix, so the first primary is >300 m away. */
    private const val FALLBACK_RETURN_LAT_DELTA_E7: Int = 40_000
    private const val DEMO_POSITION_SPEED_CMS = 700
    private const val DEMO_GAP_INDEX = 3
    private const val DEMO_BASE_LATITUDE_E7 = 539_006_000
    private const val DEMO_BASE_LONGITUDE_E7 = 275_590_000

    /**
     * Deterministic E03 s02 debug route (Minsk, ~1e-7 degree units). P0..P2
     * are short solid steps, P3 jumps ~20 m north-east with `gapBefore` so
     * the map draws the dashed gap from the previous point; after P3 the
     * position series holds so the emulator can capture the stable frame.
     */
    private val DEMO_ROUTE: List<Pair<Int, Int>> = listOf(
        539_006_000 to 275_590_000,
        539_006_500 to 275_591_200,
        539_007_000 to 275_592_400,
        539_008_260 to 275_594_550,
    )
    private const val STALE_PAUSE_MS = 10_000L
    private const val END_DELAY_MS = 2_000L
    private const val NOTIFICATION_DEMO_DELAY_MS = 3_000L
    private const val NOTIFICATION_DEMO_UPDATE_MS = 800L
    private const val MEDIA_DEMO_DELAY_MS = 3_000L
    private const val MEDIA_DEMO_STATE_MS = 2_000L
    private const val MEDIA_DEMO_NONE_MS = 7_000L
    private const val MEDIA_DEMO_PREEMPT_MS = 2_500L
    /** After the 8 s dwell: the full card arrived at 3 s and collapsed at ~11.3 s. */
    private const val MEDIA_DEMO_AFTER_COLLAPSE_MS = 10_000L
    /** A track/player change while the card is still full (E05 s04 in-place). */
    private const val MEDIA_DEMO_CARD_TRACK_MS = 4_000L
    /** A track/player change after the card collapsed to the strip (E05 s04 in-place). */
    private const val MEDIA_DEMO_STRIP_TRACK_MS = 5_000L
    /** Before the 8 s dwell ends: the call preempts the full card. */
    private const val MEDIA_DEMO_CALL_FULL_MS = 2_500L
    /** A ringing call in the call_strip scenario. */
    private const val MEDIA_DEMO_CALL_MS = 4_000L
    private const val MEDIA_ACK_DELAY_MS = 300L
    private const val MEDIA_PENDING_ACK_DELAY_MS = 10_000L
    private const val CALL_DEMO_DELAY_MS = 2_000L
    private const val CALL_DEMO_REMOVE_MS = 4_000L
    private const val CALL_DEMO_MISSED_MS = 4_200L
    private const val DEMO_ICON_ID = 1
    private const val DEMO_PACKAGE_DIGEST = 0x1234

    private val DEMO_ICON_ROWS: List<String> = listOf(
        "................",
        "....########....",
        "...##########...",
        "..###......###..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..###......###..",
        "...##########...",
        "....########....",
        ".......##.......",
        ".......##.......",
        "......####......",
        "................",
        "................",
    )

    /** 37 км/ч, 24,8 км, 1:12 — значения из контракта для читаемого скриншота. */
    private const val DEMO_SPEED_CMS = 1_028
    private const val DEMO_DISTANCE_METERS = 24_800L
    private const val DEMO_ELAPSED_SECONDS = 4_320L
}
