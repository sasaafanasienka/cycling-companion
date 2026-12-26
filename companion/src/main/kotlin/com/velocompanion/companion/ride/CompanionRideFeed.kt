package com.velocompanion.companion.ride

import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.media.MediaMetadata
import com.velocompanion.companion.media.MediaPlayback
import com.velocompanion.companion.media.MediaSignal
import com.velocompanion.companion.network.NetworkProbe
import com.velocompanion.companion.notifications.NotificationResidentReader
import com.velocompanion.companion.notifications.NotificationSignal
import com.velocompanion.companion.notifications.toSignal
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
import com.velocompanion.protocol.payload.RideSessionPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** Состояние сессии на руле: ещё не начиналась, жива или закрыта концом поездки. */
enum class CompanionSessionState {
    None,
    Live,
    Ended,
}

/**
 * Живой источник кадров экрана поездки из линка (E01-REQ-63..69, REQ-107).
 *
 * За швом [RideFrameSource] стоит именно он: `CompanionPairingGraph` передаёт
 * сюда каждый принятый кадр. Здесь нет ни одного вычисления скорости,
 * дистанции или времени — только перевод полей `telemetry` в экранные единицы
 * (см/с → км/ч) и хранение последнего состояния (INV-13, E01-REQ-68).
 *
 * `ride_control(end)` закрывает сессию: состояние становится [Ended], а
 * поздние `telemetry` игнорируются, пока не придёт `ride_control(start)`.
 * Журнал сессии — история s09; этот класс — её минимальный предшественник,
 * который уже не даёт рулю показывать кадры после конца поездки.
 */
class CompanionRideFeed : RideFrameSource {

    private val _link = MutableStateFlow(LinkSnapshot())
    override val link: StateFlow<LinkSnapshot> = _link.asStateFlow()

    private val _telemetry = MutableSharedFlow<TelemetryFrame>(extraBufferCapacity = 16)
    override val telemetry: Flow<TelemetryFrame> = _telemetry

    /** Accepted primary `position` frames for the map (E03-REQ-57..66). */
    private val _positions = MutableSharedFlow<PositionFrame>(extraBufferCapacity = 16)
    override val positions: Flow<PositionFrame> = _positions

    private val _rideEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Байт `verdict` последнего кадра `notification` этой сессии (ADR-009).
     * Пока уведомления не было или сессия закрыта, строка фильтра в шторке
     * честно говорит «как на основном телефоне» (E02-REQ-124).
     */
    private val _filterVerdict = MutableStateFlow<Int?>(null)
    override val filterVerdict: StateFlow<Int?> = _filterVerdict.asStateFlow()

    /**
     * Notification/icon signals for the ride session (E04 s02). Emitted after
     * the unknown-removed gate and the reader mapping; the ride session owns
     * the queue and the stage.
     */
    private val _notifications = MutableSharedFlow<NotificationSignal>(extraBufferCapacity = 32)
    override val notifications: Flow<NotificationSignal> = _notifications

    /**
     * Media signals of E05 s01: `media_metadata` and `ack` frames from the
     * primary. The current metadata is a conflated state so a ride screen
     * opened while the session is already active still receives the current
     * track; acks are one-shot events. The ride session owns the card, the
     * no-player state and the command pending/ack tracking.
     */
    private val _mediaMetadata = MutableStateFlow<MediaMetadata?>(null)
    private val _mediaAcks = MutableSharedFlow<MediaSignal.Ack>(extraBufferCapacity = 16)
    override val media: Flow<MediaSignal> = merge(
        _mediaMetadata.filterNotNull().map { metadata -> MediaSignal.Metadata(metadata) },
        _mediaAcks,
    )

    /**
     * Live transport for `media_command`, installed by [CompanionPairingGraph]
     * while its link is alive and by a debug scenario in `src/debug`. `false`
     * means the outbound queue refused the frame (E05-REQ-35).
     */
    @Volatile
    var mediaCommandSink: ((command: Int, commandId: Int) -> Boolean)? = null

    override fun sendMediaCommand(command: Int, commandId: Int): Boolean =
        mediaCommandSink?.invoke(command, commandId) ?: false

    /**
     * Событие конца поездки для экрана (E02-REQ-109..111). Один кадр
     * `ride_control(end)` из линка приходит сюда; поздние `telemetry` до
     * `ride_control(start)` сюда не доходят, как и раньше.
     */
    override val rideEnded: Flow<Unit> = _rideEnded

    private val _sessionState = MutableStateFlow(CompanionSessionState.None)

    /** Наблюдаемое состояние сессии: `Ended` выставляется по `ride_control(end)`. */
    val sessionState: StateFlow<CompanionSessionState> = _sessionState.asStateFlow()

    private val _adoptedSessionId = MutableStateFlow<ULong?>(null)

    /**
     * The 64-bit `sessionId` adopted from the primary's `ride_session` frame
     * (E01-REQ-108, ADR-015), or `null` while none has arrived.
     *
     * This is the companion's adoption point for story 1.9: the journal uses
     * this value and never derives one from telemetry, clocks or the pair
     * record. The feed never invents a value: a v2.0 primary sends no frame, so
     * the stream and screen keep working with `null` here.
     */
    val adoptedSessionId: StateFlow<ULong?> = _adoptedSessionId.asStateFlow()

    private var ended: Boolean = false

    /**
     * Ids currently known to this session: a `removed` for an id that was never
     * announced is ignored (E04-REQ-37). The full notification queue belongs to
     * E04 s02; this set is only the frame-level identity check.
     */
    private val knownNotifIds: MutableSet<Int> = mutableSetOf()

    /** The wire reader of E02: event byte -> resident request, unknown counter. */
    private val notificationReader = NotificationResidentReader()

    /**
     * The journal of this device (story 1.9), attached by the graph. It sees
     * only accepted ride facts: `ride_session` adoption, accepted telemetry for
     * `first_frame`, and `ride_control(end)`; notification/position payloads
     * never reach it.
     */
    @Volatile
    private var journal: CompanionJournal? = null

    /**
     * The measurement sink of the live source: forwards draw/stage/settings/
     * overlap facts to the attached local journal. Journal rules (adopted
     * `ride_session`, `time_sync` offset, ride scoping) stay in the journal.
     */
    override val eventSink: RideEventSink = object : RideEventSink {
        override fun onDraw(frame: TelemetryFrame, appliedAtMillis: Long, drawAtMillis: Long) {
            journal?.onDraw(frame.sampledAtMillis, drawAtMillis)
        }

        override fun onPositionDraw(frame: PositionFrame, drawAtMillis: Long) {
            journal?.onPositionDraw(frame.sampledAtMillis, drawAtMillis)
        }

        override fun onStage(from: SpeedStage, to: SpeedStage, resident: ResidentKind) {
            journal?.onStage(from.name, to.name, resident.id)
        }

        override fun onSettings(key: String, value: String) {
            journal?.onSettings(key, value)
        }

        override fun onOverlap(cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) {
            journal?.onOverlap(cardBottomDp, navTopDp, bandHeightDp)
        }

        override fun onMediaTap(cmdId: Int, tappedAtMillis: Long) {
            journal?.onMediaTap(cmdId, tappedAtMillis)
        }

        override fun onNotificationShown(kind: String, notifId: Int, shownAtMillis: Long) {
            journal?.onNotificationShown(kind, notifId, shownAtMillis)
        }

        override fun onNotificationHidden(
            notifId: Int,
            shownAtMillis: Long,
            hiddenAtMillis: Long,
            reason: String,
        ) {
            journal?.onNotificationHidden(notifId, shownAtMillis, hiddenAtMillis, reason)
        }
    }

    /** Attach the journal writer; `null` detaches it (tests and graph teardown). */
    fun attachJournal(journal: CompanionJournal?) {
        this.journal = journal
    }

    /** Линк жив: подключено — точка в строке статуса зелёная. */
    fun onLinkUp() {
        _link.value = _link.value.copy(hasLink = true)
    }

    /** Линк пропал: строка статуса разворачивается, значения остаются до кадра. */
    fun onLinkDown() {
        _link.value = _link.value.copy(hasLink = false)
    }

    /** Версии несовместимы: руль показывает слово вместо кластера зарядов. */
    fun onVersionIncompatible(incompatible: Boolean) {
        _link.value = _link.value.copy(versionIncompatible = incompatible)
    }

    /**
     * Принять кадр линка. `telemetry` — единственный источник скорости,
     * дистанции и времени (E01-REQ-68); `position` в экранные значения не
     * попадает — его владелец E03.
     */
    fun onFrame(frame: Frame) {
        when (val payload = frame.payload) {
            is TelemetryPayload -> onTelemetry(payload)
            is PositionPayload -> onPosition(payload)
            is RideControlPayload -> onRideControl(payload)
            is RideSessionPayload -> onRideSession(payload)
            is NotificationPayload -> onNotification(payload)
            is IconPayload -> onIcon(payload)
            is MediaMetadataPayload -> onMediaMetadata(payload, frame.flags.has(FrameFlags.TRUNCATED))
            is AckPayload -> onAck(payload)
            else -> Unit
        }
    }

    /**
     * Adopt the primary's id. The same value repeated is a no-op; a different
     * value replaces the exposed id, which is what a cold-started primary or a
     * new ride looks like on the wire. The journal closes the old session with
     * `ride_end` and opens the new one; it never derives an id.
     */
    private fun onRideSession(payload: RideSessionPayload) {
        if (_adoptedSessionId.value == payload.sessionId) return
        _adoptedSessionId.value = payload.sessionId
        journal?.onRideSession(payload.sessionId)
    }

    private fun onTelemetry(payload: TelemetryPayload) {
        if (ended) return
        journal?.onTelemetry()
        _sessionState.value = CompanionSessionState.Live
        _link.value = _link.value.copy(
            hasLink = true,
            primaryBattery = payload.batteryPercent.takeUnless { it == UNKNOWN_BATTERY },
            gps = when {
                payload.gpsStale -> GpsState.NoFix
                payload.gpsFix == TelemetryPayload.GPS_FIX_3D -> GpsState.ThreeD
                payload.gpsFix == TelemetryPayload.GPS_FIX_2D -> GpsState.TwoD
                else -> GpsState.NoFix
            },
        )
        _telemetry.tryEmit(
            TelemetryFrame(
                // 1 см/с = 0,036 км/ч; округление до целого — только отображение.
                speedKmh = ((payload.speedCentimetersPerSecond * 36L + 500L) / 1_000L).toInt(),
                distanceMeters = payload.distanceMeters.toDouble(),
                elapsedMillis = payload.elapsedSeconds * 1_000L,
                sampledAtMillis = payload.sampledAtMillis,
            ),
        )
    }

    /**
     * E03-REQ-57..66: only the primary's `position` frame feeds the map, and
     * only while the BLE link is up and the ride is open. The speed, accuracy
     * and fix fields are deliberately not forwarded: position feeds the puck
     * and line, never a ride metric (E03-REQ-71, INV-13, INV-15).
     */
    private fun onPosition(payload: PositionPayload) {
        if (ended || !_link.value.hasLink) return
        _positions.tryEmit(
            PositionFrame(
                latitudeE7 = payload.latitudeE7,
                longitudeE7 = payload.longitudeE7,
                sampledAtMillis = payload.sampledAtMillis,
                gapBefore = payload.gapBefore,
                ownFix = payload.ownFix,
            ),
        )
    }

    /**
     * The verdict byte stays the only source of the read-only filter row
     * (ADR-009, E02-REQ-124). A removal of an unknown id is ignored completely
     * (E04-REQ-37). Accepted events are also forwarded to the notification
     * queue of E04 s02; the companion never re-filters (E04-REQ-42).
     */
    private fun onNotification(payload: NotificationPayload) {
        if (ended) return
        if (payload.event == NotificationEvent.REMOVED) {
            if (payload.notifId !in knownNotifIds) return
            knownNotifIds.remove(payload.notifId)
        } else {
            knownNotifIds.add(payload.notifId)
        }
        _filterVerdict.value = payload.verdict
        _notifications.tryEmit(payload.toSignal(notificationReader))
    }

    /** Icon frames feed the companion cache; they carry no notification content. */
    private fun onIcon(payload: IconPayload) {
        _notifications.tryEmit(
            NotificationSignal.Icon(
                iconId = payload.iconId,
                packageDigest = payload.packageDigest,
                format = payload.format,
                bitmap = payload.bitmap.toList(),
            ),
        )
    }

    /**
     * E05 s01: one `media_metadata` becomes one metadata signal. Unknown
     * future state values are ignored instead of being guessed. The frame's
     * TRUNCATED bit is carried to the card mapping; state `none` keeps the
     * same signal and the session hides the card (E05-REQ-13, 15, 16, 49).
     */
    private fun onMediaMetadata(payload: MediaMetadataPayload, truncated: Boolean) {
        if (ended) return
        val playback = when (payload.state) {
            MediaPlaybackState.PLAYING -> MediaPlayback.PLAYING
            MediaPlaybackState.PAUSED -> MediaPlayback.PAUSED
            MediaPlaybackState.NONE -> MediaPlayback.NONE
            else -> return
        }
        _mediaMetadata.value = MediaMetadata(
            playback = playback,
            player = payload.player,
            title = payload.title,
            artist = payload.artist,
            truncated = truncated,
        )
    }

    /**
     * E05-REQ-28..34: any `ack` is forwarded with its `ackedSeq`/status; the
     * ride session accepts only the one matching its pending `commandId`.
     */
    private fun onAck(payload: AckPayload) {
        if (ended) return
        _mediaAcks.tryEmit(MediaSignal.Ack(commandId = payload.ackedSeq, status = payload.status))
    }

    private fun onRideControl(payload: RideControlPayload) {
        when (payload.action) {
            RideAction.END -> {
                closeSession()
                journal?.onRideControlEnd()
            }
            RideAction.START -> openSession()
            else -> Unit
        }
    }

    private fun closeSession() {
        ended = true
        knownNotifIds.clear()
        _sessionState.value = CompanionSessionState.Ended
        _filterVerdict.value = null
        _rideEnded.tryEmit(Unit)
    }

    private fun openSession() {
        ended = false
        knownNotifIds.clear()
        _filterVerdict.value = null
        _sessionState.value = CompanionSessionState.Live
    }

    private companion object {
        const val UNKNOWN_BATTERY: Int = 255
    }
}

/**
 * Процессный держатель живого фида руля.
 *
 * `CompanionPairingGraph` пишет сюда кадры и состояние линка, а экран поездки
 * читает тот же экземпляр через [RideSourceProvider]. Один экземпляр на
 * процесс — иначе экран и линк говорили бы с разными фидами.
 */
object CompanionRideRuntime {
    val feed: CompanionRideFeed = CompanionRideFeed()

    /**
     * The one network observation of the process (E06-REQ-13, ADR-012).
     *
     * `CompanionPairingGraph` feeds it from platform callbacks; E03 reads
     * `network.snapshot` for the tile loader, last frame and no-map verdict.
     * E06 itself draws no map: it only publishes the state and the tile-access
     * verdict. It lives here, beside [feed], because the map feature consumes
     * the same process runtime as the ride screen.
     */
    val network: NetworkProbe = NetworkProbe()

    /**
     * E03-REQ-86/87: true only while the rider's `minimal-fallback` is active,
     * the BLE link is down and location is granted. `RideActivity`/`RideGraph`
     * drive it from the session; the one `CompanionLinkService` reads it to add
     * the guarded `location` foreground-service type and returns to
     * `connectedDevice` when the session clears the flag.
     */
    @Volatile
    var fallbackLocationActive: Boolean = false
}
