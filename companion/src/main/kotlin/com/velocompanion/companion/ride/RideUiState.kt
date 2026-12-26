package com.velocompanion.companion.ride

import com.velocompanion.companion.media.MediaCardUi
import com.velocompanion.companion.media.MediaRemoteCommand
import com.velocompanion.companion.media.MediaStripUi
import com.velocompanion.companion.notifications.CallCardUi
import com.velocompanion.companion.notifications.MissedCallCardUi
import com.velocompanion.companion.notifications.NotificationCardUi

/** Значение скорости: цифры или честный прочерк «нет данных» (DESIGN, `no-data`). */
sealed interface SpeedValue {

    data class Digits(val kmh: Int) : SpeedValue

    /**
     * Прочерк «—» 84sp в `textMuted`, без штриховки и чипа. До первого кадра
     * секунду стоят нули, затем при отсутствии кадра — этот прочерк
     * (E02-REQ-135, 136, 160); он никогда не становится stale (E02-REQ-159).
     */
    data object NoData : SpeedValue
}

/** Полоса карты: до E03 — честная заглушка, а не пустота и не спиннер (E02-REQ-62). */
data class MapBandState(
    val content: MapBandContent = MapBandContent.Placeholder,
    val title: String = RideCopy.MAP_NO_MAP,
    val hint: String = RideCopy.MAP_TETHERING_HINT,
) {

    val placeholder: Boolean get() = content == MapBandContent.Placeholder
}

/**
 * Что полоса карты показывает прямо сейчас.
 *
 * Ровно два состояния — заглушка и последний кадр. Третьего, «загружается», нет
 * и не будет: полоса либо показывает явное состояние, либо карту, поэтому
 * спиннер не появляется даже на 2 с (E02-REQ-66).
 */
enum class MapBandContent {
    Placeholder,
    LastFrame,
}

/**
 * Одно состояние экрана поездки на `StateFlow` (ADR-014).
 *
 * Здесь только то, что рисуется: скорость и её ступень, полоса статуса, жилец
 * центральной сцены с фазой перехода, строка метрик и полоса карты. Сцена
 * рисуется от [phase], а не от флагов: иначе проигравший исчезает за один кадр
 * вместо своих 180ms и вход теряет свои 120ms (E02-REQ-33, 37).
 */
data class RideUiState(
    val speed: SpeedValue = SpeedValue.NoData,
    val stage: SpeedStage = SpeedStage.A,
    val rail: StatusRailState = StatusRailState(),
    val metrics: RideMetrics = RideMetrics(),
    /**
     * Все показанные значения поездки помечены stale: после последнего
     * применённого кадра прошло 3 с (INV-8, E02-REQ-101). Снимается первым
     * свежим кадром и концом поездки; на прочерке «—» не появляется.
     */
    val stale: Boolean = false,
    val resident: Resident = Resident.Metrics,
    val phase: StagePhase = StagePhase.Steady(Resident.Metrics),
    val map: MapBandState = MapBandState(),
    /**
     * In-memory map position of the current ride (E03-REQ-57..67): the last
     * primary puck and the ride line. It is never persisted and never carries
     * a ride metric.
     */
    val mapPosition: RideMapPosition = RideMapPosition(),
    /**
     * Намерение владельца полоски: `true`, пока медиасессия жива (ставит `E05`
     * через `RideSession.setStripVisible`). Намерение не затирается сценой.
     */
    val stripRequested: Boolean = false,
    /**
     * Что рисуется: `stripRequested` без полноразмерного жильца на сцене
     * (E02-REQ-51). Полоска — отдельная полоса, не жилец сцены (E02-REQ-49), а
     * подъём метрик на 68dp и арифметика полос живут на этом флаге.
     */
    val stripVisible: Boolean = false,
    /**
     * Высокий контраст: раствор карты 24dp вместо 48dp, линии 2dp вместо 1dp,
     * α карточки 0.98, без прозрачности под текстом значений (E02-REQ-60, 119,
     * 127..129). Настройка райдера из s06, поэтому флаг один на всё состояние.
     */
    val highContrast: Boolean = false,
    /** Тональность карты, независимая от всегда тёмной темы (E02-REQ-114..116). */
    val mapTone: MapTone = MapTone.Dark,
    /** Яркость окна 20–100 %, по умолчанию 75 % (E02-REQ-120, 121). */
    val brightnessPercent: Int = RideSettings.BRIGHTNESS_DEFAULT_PERCENT,
    /** Открыта ли единственная шторка настроек (E02-REQ-112, 113). */
    val settingsVisible: Boolean = false,
    /** Байт `verdict` последнего кадра `notification` в сессии, если он был (ADR-009). */
    val filterVerdict: Int? = null,
    /**
     * The notification card painted in the center stage, or `null` when the
     * painted resident is not a notification (E04-REQ-69..73). It is built by
     * `RideSession` only from the allowed frame fields and the icon cache.
     */
    val notification: NotificationCardUi? = null,
    /**
     * The call card painted in the center stage while the call resident (900)
     * is visible, or `null` otherwise (E04-REQ-101, 104). The card is only a
     * statement that the primary is ringing.
     */
    val call: CallCardUi? = null,
    /**
     * The missed-call card painted in the center stage while the missed
     * resident (800) is visible, or `null` otherwise (E04-REQ-102, 109).
     */
    val missedCall: MissedCallCardUi? = null,
    /**
     * The full media card painted in the center stage while the media resident
     * (700) is visible, or `null` otherwise. Built by `RideSession` only from
     * `media_metadata` and companion-local no-player/pending state
     * (E05-REQ-17..23, 31, 41..49).
     */
    val media: MediaCardUi? = null,
    /**
     * The content of the collapsed media strip while the active session is in
     * the strip form, or `null` when the card form is shown, the session ended
     * or a higher card hides both forms (E05-REQ-55, 61, 68).
     */
    val mediaStrip: MediaStripUi? = null,
    /** Возраст последнего применённого кадра в целых секундах для строки «Связь». */
    val frameAgeSeconds: Long? = null,
) {

    /**
     * Что именно нарисовано в центре, решает [StagePresentation.painted] по фазе:
     * отдельного флага «метрики видны» нет, иначе он разошёлся бы с фазой.
     */
    val painted: StagePresentation.Painted
        get() = StagePresentation.painted(phase, progress = 1f)
}

/**
 * Действия райдера на экране поездки. Скорость в них отсутствует намеренно:
 * нажатие на цифру ничего не делает (E02-REQ-11).
 *
 * `null` — намеренное «размещено, не связано»: кнопка не рисуется и её зона не
 * принимает нажатий, поэтому в этой истории нет мёртвых целей. Часы открывают
 * единственную шторку настроек (s06), её закрытие и изменения трёх настроек идут
 * теми же действиями, а резервный приёмник — в s07.
 */
data class RideActions(
    val onClockClick: (() -> Unit)? = null,
    val onPlayerClick: (() -> Unit)? = null,
    /**
     * One of the four transport commands from the full media card. `null`
     * leaves the buttons out (the card uses `MediaCardUi.buttonsEnabled` for
     * the pending/no-player states).
     */
    val onMediaCommand: ((MediaRemoteCommand) -> Unit)? = null,
    /**
     * Any tap on the full media card body restarts its 8 s dwell timer
     * (E05-REQ-52). Transport buttons also reset it through [onMediaCommand].
     */
    val onMediaCardTap: (() -> Unit)? = null,
    /**
     * A tap on the media strip (not its play/pause button) expands the full
     * card for a fresh 8 s (E05-REQ-53).
     */
    val onMediaStripTap: (() -> Unit)? = null,
    val onChipClick: (() -> Unit)? = null,
    val onFallbackClick: (() -> Unit)? = null,
    val onDegradationAction: (() -> Unit)? = null,
    val onCloseSettings: (() -> Unit)? = null,
    val onMapToneSelected: ((MapTone) -> Unit)? = null,
    val onHighContrastChange: ((Boolean) -> Unit)? = null,
    val onBrightnessChange: ((Int) -> Unit)? = null,
)
