package com.velocompanion.companion.ride

import com.velocompanion.companion.media.MediaSignal
import com.velocompanion.companion.notifications.NotificationSignal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Один принятый кадр телеметрии `primary` — уже разобранный, без собственных
 * вычислений: скорость, дистанция и время приходят готовыми (INV-13,
 * E02-REQ-83, E02-INV-3).
 */
data class TelemetryFrame(
    val speedKmh: Int,
    val distanceMeters: Double,
    val elapsedMillis: Long,
    /** Монотонная метка сэмпла `primary`; понадобится журналу `draw` в s08. */
    val sampledAtMillis: Long,
)

/** Состояние связи и то, что экран берёт из кадра, а не из своих датчиков. */
data class LinkSnapshot(
    val hasLink: Boolean = false,
    val primaryBattery: Int? = null,
    val companionBattery: Int? = null,
    val gps: GpsState = GpsState.NoFix,
    val versionIncompatible: Boolean = false,
)

/**
 * Шов данных экрана поездки.
 *
 * Рабочий путь — [CompanionRideFeed] из линка (`E01` s08): он превращает
 * принятые `telemetry` в [TelemetryFrame] и держит состояние связи. Уведомления
 * придут из `E04`, медиа — из `E05`; ни одна строка `ride/` не знает про GATT.
 * Отладочный фейк остаётся только в `src/debug` и только за флагом.
 */
interface RideFrameSource {

    val telemetry: Flow<TelemetryFrame>

    /**
     * Accepted primary `position` frames for the map (E03-REQ-57..66). The
     * live feed emits them only while the link is up and the ride is open;
     * fakes without position default to an empty flow.
     */
    val positions: Flow<PositionFrame>
        get() = emptyFlow()

    val link: StateFlow<LinkSnapshot>

    /**
     * Конец поездки: источник получил `ride_control(end)` и закрыл сессию
     * (E02-REQ-109..111). Экран очищает значения и снимает stale, но владение
     * сессией и её повторное открытие по `ride_control(start)` остаются у
     * источника: `CompanionRideFeed` не пускает поздние кадры дальше.
     */
    val rideEnded: Flow<Unit>

    /**
     * Байт `verdict` последнего дошедшего кадра `notification` в текущей сессии
     * или `null`, пока такого кадра не было (ADR-009). Это единственный вход
     * строки «Фильтр: …» на руле; сам фильтр живёт только на `primary`.
     */
    val filterVerdict: StateFlow<Int?>

    /**
     * Domain notification/icon signals of E04 s02. The live feed emits them
     * after the unknown-removed gate; fakes and sources without notifications
     * default to an empty flow, so no existing source has to change.
     */
    val notifications: Flow<NotificationSignal>
        get() = emptyFlow()

    /**
     * Media signals of E05 s01: decoded `media_metadata` and `ack` frames from
     * the primary. The live [CompanionRideFeed] emits them after the
     * unknown-removed gate; fakes default to an empty flow (E05-REQ-10..16).
     */
    val media: Flow<MediaSignal>
        get() = emptyFlow()

    /**
     * Send one `media_command` through the live link. `false` means the
     * outbound queue refused the frame; the rider's tap is not retried
     * (E05-REQ-35). The default keeps fakes and sources without a link
     * compiling; only the live feed has a transport.
     */
    fun sendMediaCommand(command: Int, commandId: Int): Boolean = false

    /**
     * Measurement sink of this source (`E02-REQ-145..151`). The live
     * [CompanionRideFeed] forwards to its attached local journal; fakes and tests
     * default to a no-op, so no measurement ever leaves the device (INV-7).
     */
    val eventSink: RideEventSink
        get() = RideEventSink.None
}
