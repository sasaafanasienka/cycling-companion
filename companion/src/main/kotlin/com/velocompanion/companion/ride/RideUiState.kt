package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens

/** Значение скорости: цифры или честный прочерк «нет данных» (DESIGN, `no-data`). */
sealed interface SpeedValue {

    data class Digits(val kmh: Int) : SpeedValue

    /**
     * Прочерк «—» 84sp в `textMuted`, без штриховки и чипа. Переход в него по
     * таймауту 1 с — история s07; здесь он существует как состояние отрисовки,
     * чтобы экран не пришлось перестраивать под него позже.
     */
    data object NoData : SpeedValue
}

/** Полоса карты: до E03 — честная заглушка, а не пустота и не спиннер (E02-REQ-62). */
data class MapBandState(
    val placeholder: Boolean = true,
    val fadeHeightDp: Int = VeloDimens.MAP_FADE_DP,
    val title: String = RideCopy.MAP_NO_MAP,
    val hint: String = RideCopy.MAP_TETHERING_HINT,
)

/**
 * Одно состояние экрана поездки на `StateFlow` (ADR-014).
 *
 * Здесь только то, что рисуется: скорость и её ступень, полоса статуса, жилец
 * центральной сцены с фазой перехода, строка метрик и полоса карты. Сцена
 * рисуется от [phase], а не от флагов: иначе проигравший исчезает за один кадр
 * вместо своих 180ms и вход теряет свои 120ms (E02-REQ-33, 37).
 */
data class RideUiState(
    val speed: SpeedValue = SpeedValue.Digits(0),
    val stage: SpeedStage = SpeedStage.A,
    val rail: StatusRailState = StatusRailState(),
    val metrics: RideMetrics = RideMetrics.ZERO,
    val resident: Resident = Resident.Metrics,
    val phase: StagePhase = StagePhase.Steady(Resident.Metrics),
    val map: MapBandState = MapBandState(),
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
 * принимает нажатий, поэтому в этой истории нет мёртвых целей. Шторка настроек
 * приходит в s06 (`onClockClick`), резервный приёмник — в s07
 * (`onFallbackClick`), пропущенный звонок и плеер — в s02/s05.
 */
data class RideActions(
    val onClockClick: (() -> Unit)? = null,
    val onPlayerClick: (() -> Unit)? = null,
    val onChipClick: (() -> Unit)? = null,
    val onFallbackClick: (() -> Unit)? = null,
)
