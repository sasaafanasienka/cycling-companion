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
 * Режим `minimal-fallback`: райдер включает его один раз нажатием на кнопку в
 * развёрнутой строке, но только после того, как связи нет дольше 5 с и доступ к
 * локации выдан (E02-REQ-138..142, INV-14, E02-INV-4).
 *
 * Состояние режима не зависит от того, есть ли связь сейчас: ссылка только
 * предлагает кнопку и снимает предложение, а включённый режим остаётся
 * решением райдера до следующего нажатия. Пока режим включён, значения
 * держатся stale, а своей позиции `E02` не рисует — только подпись
 * [positionLabel] (E03 владеет точкой, E02-REQ-68, 142).
 */
data class FallbackState(
    val offered: Boolean = false,
    val active: Boolean = false,
    val location: RideAccess = RideAccess.Granted,
    val positionLabel: String = RideCopy.FALLBACK_POSITION_LABEL,
) {

    /** Кнопка нажимается, если предложение действительно или режим уже включён. */
    val enabled: Boolean get() = active || location is RideAccess.Granted

    /** Причина, по которой кнопка выключена (E02-REQ-141). */
    val disabledReason: String?
        get() = when {
            active -> null
            location is RideAccess.Denied -> location.reason
            location is RideAccess.Unavailable -> location.reason
            else -> null
        }
}

/**
 * Готовая к отрисовке полоса статуса: связь, возраст кадра, заряды обоих
 * телефонов, GPS, часы и зарезервированные слоты (E02-REQ-86..100).
 *
 * Возраст кадра `null`, пока последнему кадру меньше 3 с: отдельного текста
 * возраста в живом состоянии нет, он живёт в чипе stale и в развёрнутой строке.
 *
 * Строки уведомлений: строка потери связи (когда связи нет), строка активного
 * резерва (когда связь есть, а режим включён), строка деградации (отказ или
 * недоступная возможность). Каждая строка добавляет 40dp для одной строки
 * связи или 48dp при деградации/двух строках; сумма задаёт высоту, а карта
 * остаётся 30% (E02-REQ-98, E02-INV-1).
 */
data class StatusRailState(
    val link: LinkIndicator = LinkIndicator.NoLink,
    val frameAgeSeconds: Long? = null,
    /** Целые секунды без связи для строки «Связи нет · N с» (E02-REQ-97). */
    val linkDownSeconds: Long? = null,
    val primaryBattery: Int? = null,
    val companionBattery: Int? = null,
    val gps: GpsState = GpsState.NoFix,
    val clock: String = "",
    val chip: RailChip? = null,
    val playerButtonVisible: Boolean = false,
    val versionIncompatible: Boolean = false,
    val fallback: FallbackState = FallbackState(),
    val degradation: DegradationNotice? = null,
) {

    /** Строка потери связи — только пока связи нет (E02-REQ-86, 97, 137). */
    val showsLinkDownRow: Boolean get() = link == LinkIndicator.NoLink

    /** Отдельная строка состояния резерва нужна, когда связь уже вернулась. */
    val showsActiveFallbackRow: Boolean get() = fallback.active && !showsLinkDownRow

    /** Строка явной деградации: отказ в доступе или недоступная возможность. */
    val showsDegradationRow: Boolean get() = degradation != null

    /** Сколько строк действия нарисовано под верхним рядом. */
    val rowCount: Int
        get() = listOf(
            showsLinkDownRow,
            showsActiveFallbackRow,
            showsDegradationRow,
        ).count { it }

    /** Развёрнутая строка — любое состояние, которому нужна своя строка. */
    val expanded: Boolean get() = rowCount > 0

    /**
     * Высота одной строки уведомления: 40dp для одной строки связи (72dp
     * развёрнутой строки), а при строке деградации или двух строках — 48dp,
     * равные кнопке: две кнопки 48dp не перекрываются, а строка деградации
     * вмещает потерю и причину без обрезки.
     */
    val rowHeightDp: Int
        get() = if (rowCount > 1 || showsDegradationRow) VeloDimens.ACTION_DP else VeloDimens.RAIL_ACTION_ROW_DP

    val heightDp: Int
        get() = VeloDimens.STATUS_RAIL_DP + rowCount * rowHeightDp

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
    val degradation: Boolean = false,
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
        fallback = actions.onFallbackClick != null &&
            (state.fallback.active || (state.showsLinkDownRow && state.fallback.offered)),
        degradation = actions.onDegradationAction != null && state.degradation != null,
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
