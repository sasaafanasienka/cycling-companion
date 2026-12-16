package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloPalette
import com.velocompanion.companion.ui.theme.VeloTimings

/** Состояние связи в полосе статуса: точка 8dp и текст (E02-REQ-87). */
enum class LinkIndicator {
    /** Кадры идут: зелёная точка. */
    Live,

    /** Кадров нет 3 с: янтарная точка и чип stale — не только цвет (E02-REQ-105). */
    Stale,

    /** Связи нет: красная точка, строка разворачивается. */
    NoLink,
}

/** GPS: нет фикса, 2D или 3D (E02-REQ-91). */
enum class GpsState {
    NoFix,
    TwoD,
    ThreeD,
}

/**
 * Чип статус-строки. Их два вида и они не сосуществуют: чип пропущенного звонка
 * уступает чипу stale, потому что два чипа не влезают в 328dp, и возвращается с
 * первым свежим кадром (EXPERIENCE, «Нет данных и устарело», правило 5).
 */
sealed interface RailChip {

    data class Stale(val seconds: Long) : RailChip

    data object MissedCall : RailChip
}

/**
 * Готовая к отрисовке полоса статуса: связь, возраст кадра, заряды обоих
 * телефонов, GPS, часы и зарезервированные слоты (E02-REQ-86..100).
 *
 * Возраст кадра `null`, пока последнему кадру меньше 3 с: отдельного текста
 * возраста в живом состоянии нет, он живёт в чипе stale и в развёрнутой строке.
 */
data class StatusRailState(
    val link: LinkIndicator = LinkIndicator.NoLink,
    val frameAgeSeconds: Long? = null,
    val primaryBattery: Int? = null,
    val companionBattery: Int? = null,
    val gps: GpsState = GpsState.NoFix,
    val clock: String = "",
    val chip: RailChip? = null,
    val playerButtonVisible: Boolean = false,
    val versionIncompatible: Boolean = false,
) {

    /** Развёрнутая строка — только на время потери связи (E02-REQ-86, 137). */
    val expanded: Boolean get() = link == LinkIndicator.NoLink

    val heightDp: Int
        get() = if (expanded) VeloDimens.STATUS_RAIL_EXPANDED_DP else VeloDimens.STATUS_RAIL_DP

    /**
     * Несовместимые версии объясняются словами вместо кластера зарядов и GPS:
     * цифры в этом состоянии недостоверны (E02-REQ-100).
     */
    val versionText: String?
        get() = if (versionIncompatible) RideCopy.VERSIONS_INCOMPATIBLE else null
}

/**
 * Что в строке действительно является целью нажатия.
 *
 * `null`-действие означает «размещено, не связано»: такая цель не рисуется и не
 * принимает нажатий, поэтому мёртвых кнопок на экране нет (E02-REQ-134).
 */
data class RailAffordances(
    val clock: Boolean = false,
    val player: Boolean = false,
    val chip: Boolean = false,
    val fallback: Boolean = false,
)

/** Что именно нажали в полосе статуса. */
enum class RailTapTarget {
    CLOCK,
    PLAYER,
    CHIP,
    NONE,
}

/** Правила полосы статуса — чистые функции, чтобы их проверял JVM-тест. */
object StatusRailRules {

    /** Порог, с которого показывается возраст кадра, — целые секунды (E02-REQ-88). */
    const val FRAME_AGE_FROM_MS: Long = VeloTimings.STALE_AFTER_MS

    /** Ниже 15 % заряд рисуется токеном danger (E02-REQ-90). */
    const val BATTERY_DANGER_BELOW_PERCENT: Int = 15

    fun frameAgeSeconds(ageMillis: Long?): Long? {
        if (ageMillis == null) return null
        if (ageMillis < FRAME_AGE_FROM_MS) return null
        return ageMillis / 1_000L
    }

    fun dotColor(link: LinkIndicator): Long = when (link) {
        LinkIndicator.Live -> VeloPalette.SUCCESS
        LinkIndicator.Stale -> VeloPalette.STALE
        LinkIndicator.NoLink -> VeloPalette.DANGER
    }

    fun batteryIsDanger(percent: Int?): Boolean =
        percent != null && percent < BATTERY_DANGER_BELOW_PERCENT

    fun gpsLabel(gps: GpsState): String = when (gps) {
        GpsState.NoFix -> RideCopy.GPS_NO_FIX
        GpsState.TwoD -> RideCopy.GPS_TWO_D
        GpsState.ThreeD -> RideCopy.GPS_THREE_D
    }

    /**
     * Единственный чип строки. Stale выигрывает: пропущенный звонок не теряется,
     * он возвращается с первым свежим кадром.
     */
    fun chip(staleSeconds: Long?, missedCallPending: Boolean): RailChip? = when {
        staleSeconds != null -> RailChip.Stale(staleSeconds)
        missedCallPending -> RailChip.MissedCall
        else -> null
    }

    /**
     * Значения stale, только если кадр уже был и последнему применённому кадру
     * исполняется 3 с (INV-8, E02-REQ-101). `null` — кадра ещё не было, поэтому
     * прочерк «—» никогда не становится stale (E02-REQ-159).
     */
    fun valuesStale(frameAgeMillis: Long?): Boolean =
        frameAgeMillis != null && frameAgeMillis >= FRAME_AGE_FROM_MS

    fun linkIndicator(frameAgeMillis: Long?, hasLink: Boolean): LinkIndicator = when {
        !hasLink -> LinkIndicator.NoLink
        valuesStale(frameAgeMillis) -> LinkIndicator.Stale
        else -> LinkIndicator.Live
    }

    /** Какие цели строки живые: зависит от состояния и от того, что вообще связано. */
    fun affordances(state: StatusRailState, actions: RideActions): RailAffordances = RailAffordances(
        clock = actions.onClockClick != null,
        player = actions.onPlayerClick != null && state.playerButtonVisible,
        chip = actions.onChipClick != null && state.chip is RailChip.MissedCall,
        fallback = actions.onFallbackClick != null && state.expanded,
    )

    /**
     * Куда пришлось нажатие. Строка собирается справа налево: часы 48dp, зазор
     * 8dp, слот чипа 44dp, зазор 8dp, кнопка плеера 44dp — зазоры тоже целиком
     * `NONE`, иначе правое ребро плеера уходило бы в чип (E02-REQ-96).
     */
    fun tapTarget(
        affordances: RailAffordances,
        x: Float,
        width: Float,
    ): RailTapTarget {
        val clockFrom = width - VeloDimens.CLOCK_TARGET_DP
        val chipTo = clockFrom - GAP_DP
        val chipFrom = chipTo - VeloDimens.TOUCH_TARGET_DP
        val playerTo = chipFrom - GAP_DP
        val playerFrom = playerTo - VeloDimens.PLAYER_BUTTON_DP
        return when {
            affordances.clock && x >= clockFrom -> RailTapTarget.CLOCK
            affordances.chip && x >= chipFrom && x < chipTo -> RailTapTarget.CHIP
            affordances.player && x >= playerFrom && x < playerTo -> RailTapTarget.PLAYER
            else -> RailTapTarget.NONE
        }
    }

    private const val GAP_DP = VeloDimens.SPACING_2_DP.toFloat()
}
