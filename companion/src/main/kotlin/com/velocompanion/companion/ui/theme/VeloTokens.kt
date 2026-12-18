package com.velocompanion.companion.ui.theme

/**
 * Токены экрана поездки — перенос DESIGN.md один к одному.
 *
 * Здесь нет `android.*` и Compose: значения читают и тема, и JVM-тесты, которые
 * доказывают контраст (INV-10) и размеры полос. Числа не «подобраны» здесь, а
 * цитируются из DESIGN.md (`colors`, `typography`, `layout`, `rounded`,
 * `spacing`, `opacity`, `motion`, `components`); при расхождении прав DESIGN.md,
 * а не этот файл.
 *
 * Цвета хранятся как ARGB в `Long`, чтобы файл оставался чистым Kotlin: тема
 * превращает их в `Color`, тесты считают по ним относительную яркость.
 */
object VeloPalette {

    const val BACKGROUND: Long = 0xFF0B0F0C
    const val SURFACE: Long = 0xFF121814
    const val SURFACE_SUNKEN: Long = 0xFF080B09
    const val SURFACE_OVER_MAP: Long = 0xFF121613
    const val HAIRLINE: Long = 0xFF2A342C

    const val ACCENT: Long = 0xFFC6FF00
    const val ACCENT_PRESSED: Long = 0xFFA8D900
    const val ACCENT_MUTED: Long = 0xFF7C9A12
    const val ON_ACCENT: Long = 0xFF0B0F0C

    const val TEXT: Long = 0xFFF2F5EE
    const val TEXT_SECONDARY: Long = 0xFFA7B3A6
    const val TEXT_MUTED: Long = 0xFF95A196
    const val STALE: Long = 0xFFE8C766
    const val DANGER: Long = 0xFFFF8A80
    const val SUCCESS: Long = 0xFF66E39A

    const val MAP_BG_DARK: Long = 0xFF0E1410
    const val MAP_BG_LIGHT: Long = 0xFFE9EEE6
    const val MAP_ROUTE_DARK: Long = 0xFFC6FF00
    const val MAP_ROUTE_LIGHT: Long = 0xFF2B4A00
    const val MAP_LABEL_DARK: Long = 0xFFD5DED2
    const val MAP_LABEL_LIGHT: Long = 0xFF1C241B
    const val MAP_PUCK_DARK: Long = 0xFFF2F5EE
    const val MAP_PUCK_LIGHT: Long = 0xFF0B0F0C

    const val SCRIM: Long = 0xFF000000
}

/** Размеры и трекинг типографики DESIGN.md, в sp. */
object VeloType {

    const val SPEED_PRIMARY_SP = 148f
    const val SPEED_PRIMARY_LINE_SP = 140f
    const val SPEED_PRIMARY_TRACKING_SP = -4f

    const val SPEED_COMPACT_SP = 60f
    const val SPEED_COMPACT_LINE_SP = 60f
    const val SPEED_COMPACT_TRACKING_SP = -1.5f

    const val SPEED_UNIT_SP = 20f
    const val SPEED_UNIT_TRACKING_SP = 2f

    const val SPEED_UNIT_COMPACT_SP = 14f
    const val SPEED_UNIT_COMPACT_TRACKING_SP = 1.5f

    /** Прочерк «нет данных»: 84sp у скорости и 26sp у метрик (DESIGN, `no-data`). */
    const val NO_DATA_SPEED_SP = 84f

    const val METRIC_VALUE_SP = 26f
    const val METRIC_VALUE_LINE_SP = 30f
    const val METRIC_VALUE_TRACKING_SP = -0.5f

    const val METRIC_LABEL_SP = 12f
    const val METRIC_LABEL_LINE_SP = 16f
    const val METRIC_LABEL_TRACKING_SP = 1f

    /** Notification card (DESIGN.md, typography card-sender/card-text/card-meta). */
    const val CARD_SENDER_SP = 30f
    const val CARD_SENDER_LINE_SP = 38f
    const val CARD_SENDER_TRACKING_SP = -0.4f
    const val CARD_TEXT_SP = 28f
    const val CARD_TEXT_LINE_SP = 38f
    const val CARD_META_SP = 16f
    const val CARD_META_LINE_SP = 20f
    const val CARD_META_TRACKING_SP = 0.6f
    const val CARD_GLYPH_SP = 24f
    const val CARD_GLYPH_LINE_SP = 36f

    /** Media card (DESIGN.md, typography track-title/track-artist/track-player). */
    const val TRACK_TITLE_SP = 28f
    const val TRACK_TITLE_LINE_SP = 32f
    const val TRACK_TITLE_TRACKING_SP = -0.4f
    const val TRACK_ARTIST_SP = 20f
    const val TRACK_ARTIST_LINE_SP = 26f
    const val TRACK_PLAYER_SP = 14f
    const val TRACK_PLAYER_LINE_SP = 18f
    const val TRACK_PLAYER_TRACKING_SP = 0.6f

    /** Media strip (DESIGN.md, typography strip-title/strip-artist). */
    const val STRIP_TITLE_SP = 20f
    const val STRIP_TITLE_LINE_SP = 24f
    const val STRIP_TITLE_TRACKING_SP = -0.2f
    const val STRIP_ARTIST_SP = 14f
    const val STRIP_ARTIST_LINE_SP = 18f

    /** Call card (DESIGN.md, typography caller): 32/38, weight 700. */
    const val CALLER_SP = 32f
    const val CALLER_LINE_SP = 38f
    const val CALLER_TRACKING_SP = -0.5f

    /** Call card subline «на основном телефоне» (DESIGN.md, call-card): 20/26. */
    const val CALL_SUBLINE_SP = 20f
    const val CALL_SUBLINE_LINE_SP = 26f

    const val STATUS_SP = 14f
    const val STATUS_LINE_SP = 18f
    const val STATUS_TRACKING_SP = 0.4f

    const val CHIP_SP = 12f
    const val CHIP_LINE_SP = 16f
    const val CHIP_TRACKING_SP = 0.5f

    const val NAV_ATTRIBUTION_SP = 11f
    const val NAV_ATTRIBUTION_LINE_SP = 14f
    const val NAV_ATTRIBUTION_TRACKING_SP = 0.2f

    /** Заглушка полосы карты: 24sp надпись и 16sp подсказка (EXPERIENCE.md, «Нет карты»). */
    const val MAP_TITLE_SP = 24f
    const val MAP_HINT_SP = 16f

    /**
     * Межстрочный интервал заглушки. Нужен числами, а не «на глаз»: резерв под
     * текст считается как `(28 + 20) × fontScale + 8dp`, поэтому при системном
     * масштабе 1.3× блок — 70.4dp, а не 56dp, и зона точки не занимается
     * (E02-REQ-63, 65).
     */
    const val MAP_TITLE_LINE_SP = 28f
    const val MAP_HINT_LINE_SP = 20f

    const val SPEED_WEIGHT = 800
    const val UNIT_WEIGHT = 600
    const val METRIC_VALUE_WEIGHT = 700
    const val LABEL_WEIGHT = 600
    const val STATUS_WEIGHT = 600

    /** Табличные цифры: скорость не дёргает соседние символы при 9 → 10 (E02-REQ-22). */
    const val TABULAR_FIGURES = "tnum"

    /**
     * Системное семейство цифр из DESIGN.md. Compose не умеет адресовать
     * семейство по имени, поэтому тема строит его через платформенный
     * `Typeface.create` (см. `PlatformTypeface`).
     */
    const val DIGIT_FAMILY = "sans-serif-condensed"

    /** Системное семейство текста из DESIGN.md. */
    const val TEXT_FAMILY = "sans-serif"
}

/** Размеры полос, отступов и целей, в dp. */
object VeloDimens {

    const val SCREEN_EDGE_DP = 16
    const val BAND_GAP_DP = 12
    const val SPACING_1_DP = 4
    const val SPACING_2_DP = 8
    const val SPACING_3_DP = 12
    const val SPACING_4_DP = 16

    const val STATUS_RAIL_DP = 32
    const val STATUS_RAIL_EXPANDED_DP = 72
    const val RAIL_EXPAND_EXTRA_DP = STATUS_RAIL_EXPANDED_DP - STATUS_RAIL_DP

    /**
     * Ряд действия в развёрнутой строке: 40dp внутри 72dp. Кнопка 48dp
     * перекрывает ряд на 4dp сверху и снизу — цель больше ряда, как у чипов в
     * обычной строке.
     */
    const val RAIL_ACTION_ROW_DP = STATUS_RAIL_EXPANDED_DP - STATUS_RAIL_DP

    const val SPEED_BAND_A_DP = 260
    const val SPEED_BAND_B_DP = 92

    const val CARD_WIDTH_DP = 328
    const val CARD_MAX_HEIGHT_DP = 360
    const val CARD_CENTER_OFFSET_DP = 48
    const val CARD_CORNER_DP = 28
    const val CARD_OVERLAP_MAX_DP = 64
    const val CARD_BORDER_DP = 1
    const val CARD_PAD_DP = 20

    /** Высота полноразмерной карточки (DESIGN, `media-card`): 196dp. */
    const val CARD_STUB_HEIGHT_DP = 196

    /** Call and missed-call card (DESIGN, `call-card`): 328×196dp, 2dp danger border. */
    const val CALL_CARD_HEIGHT_DP = 196
    const val CALL_CARD_BORDER_DP = 2

    /** Тень карточки `0 8dp 24dp rgba(0,0,0,0.45)`: единственная тень экрана. */
    const val CARD_SHADOW_ELEVATION_DP = 8
    const val CARD_SHADOW_BLUR_DP = 24

    /**
     * Предел налезания карточки на полосу карты — доля высоты полосы
     * (E02-REQ-69, INV-19). Проценты связывающие; [CARD_OVERLAP_MAX_DP] —
     * справочное значение для эталона 234dp (64dp — округление 63.18dp, а не
     * второй предел), поэтому ни один расчёт его не читает.
     */
    const val CARD_OVERLAP_PERCENT = 27

    /**
     * Сколько полосы карты обязано остаться видимым при предельном налезании,
     * % (E02-REQ-73). На эталоне это 171dp из 234dp — 73.08 %, ровно
     * `nav-visible-min-at-max-overlap` из DESIGN.md; при справочных 64dp
     * видимых было бы 170dp, то есть 72.6 %, и граница бы нарушилась. Поэтому
     * 73 % — проверка следствия формулы, а не второго числа.
     */
    const val MAP_VISIBLE_MIN_PERCENT = 73

    const val METRICS_ROW_DP = 84
    const val METRICS_GAP_ABOVE_MAP_DP = 12
    const val METRICS_TWO_COLUMNS_BELOW_DP = 340
    const val METRICS_TWO_COLUMNS_ABOVE_FONT_SCALE = 1.15f
    const val METRIC_DIVIDER_DP = 1

    const val MAP_REFERENCE_HEIGHT_DP = 780
    const val MAP_REFERENCE_BAND_DP = 234
    const val MAP_FADE_DP = 48
    const val MAP_FADE_HIGH_CONTRAST_DP = 24
    const val MAP_ATTRIBUTION_INSET_DP = 8
    const val MAP_HATCH_STROKE_DP = 1

    /**
     * Штриховка в высоком контрасте: линии 2dp вместо 1dp (EXPERIENCE.md,
     * `high-contrast`: «те же размеры; α карточки 0.98, линии 2dp, раствор 24dp»).
     * Шаг пересчитывается от доли площади, поэтому 4% остаются 4%.
     */
    const val MAP_HATCH_STROKE_HIGH_CONTRAST_DP = 2

    /** Зона атрибуции: 96 × 14dp — ширина строки и `nav-attribution` 11sp/14sp. */
    const val MAP_ATTRIBUTION_WIDTH_DP = 96
    const val MAP_ATTRIBUTION_HEIGHT_DP = 14

    const val MAP_TITLE_BLOCK_DP = 56

    const val PUCK_ZONE_RADIUS_DP = 56
    const val PUCK_ZONE_CENTER_FRACTION = 0.62f

    const val LINK_DOT_DP = 8
    const val TOUCH_TARGET_DP = 44
    const val ACTION_DP = 48
    const val PLAYER_BUTTON_DP = 44
    const val CHIP_VISUAL_DP = 28
    const val STALE_CHIP_DP = 24

    /**
     * Штриховка stale (DESIGN, `stale-mark`: 2dp-линия под значением метрики,
     * диагональ 45°, шаг 8/4dp; mockup — 4dp цвета и 4dp прозрачного в периоде
     * 8dp). Рисуется внутри строки значения, места в раскладке не занимает.
     */
    const val STALE_HATCH_RULE_DP = 2
    const val STALE_HATCH_PERIOD_DP = 8
    const val STALE_HATCH_PAINTED_DP = 4
    const val STALE_HATCH_ANGLE_DEG = 45

    const val CLOCK_TARGET_DP = 48

    /** Шторка настроек: строки 56dp и радиус верха 24dp (DESIGN, `settings-sheet`). */
    const val SETTINGS_ROW_DP = 56
    const val SETTINGS_SHEET_RADIUS_DP = 24

    /** Линии в высоком контрасте — 2dp (DESIGN, `high-contrast`). */
    const val LINE_HIGH_CONTRAST_DP = 2

    const val MEDIA_STRIP_DP = 56
    const val MEDIA_STRIP_GAP_DP = 12
    const val MEDIA_STRIP_CORNER_DP = 16
    const val METRICS_RAISE_WITH_STRIP_DP = 68

    /** Media card of E05 s01 (DESIGN, `media-card`): 328×196dp, three 64dp buttons, 12dp gaps. */
    const val MEDIA_CARD_HEIGHT_DP = 196
    const val MEDIA_BUTTON_DP = 64
    const val MEDIA_BUTTON_GAP_DP = 12
    const val MEDIA_BUTTON_RADIUS_DP = 16
    const val MEDIA_GLYPH_DP = 24
}

/** Прозрачности и производные доли из DESIGN.md (`opacity`). */
object VeloOpacity {

    /** Материал карточки и полоски над картой: 0.92, в высоком контрасте 0.98 (DESIGN). */
    const val CARD_SCRIM = 0.92f
    const val CARD_SCRIM_HIGH_CONTRAST = 0.98f
    const val PRESSED = 0.12f
    const val CHIP_BORDER = 0.45f

    /** Скрим шторки настроек — 55 % чёрного (DESIGN, `settings-sheet`). */
    const val SETTINGS_SCRIM_ALPHA = 0.55f

    fun cardScrim(highContrast: Boolean): Float =
        if (highContrast) CARD_SCRIM_HIGH_CONTRAST else CARD_SCRIM

    /** Тень карточки: 45 % чёрного (DESIGN, `Elevation & Depth`). */
    const val CARD_SHADOW_ALPHA = 0.45f

    /** Штриховка заглушки карты: 4 % площади полосы (DESIGN, `placeholder`). */
    const val MAP_HATCH_AREA = 0.04f
}

/** Тайминги DESIGN.md (`motion`) и порог stale из INV-8. */
object VeloTimings {

    /** Вход карточки: 180ms, непрозрачность 0 → 1 и подъём 8dp (E02-REQ-34). */
    const val CARD_ENTER_MS = 180
    const val CARD_ENTER_RISE_DP = 8

    /** Выход проигравшего в последовательном кроссфейде (E02-REQ-33). */
    const val CARD_EXIT_MS = 180

    /** Вход победителя в последовательном кроссфейде: 180 + 120ms (E02-REQ-33). */
    const val STAGE_ENTER_MS = 120

    /** Кроссфейд ступени скорости (E02-REQ-17). */
    const val STAGE_CROSSFADE_MS = 120

    /** Смена тональности карты (E02-REQ-117; DESIGN, `map-tone-swap`). */
    const val MAP_TONE_SWAP_MS = 240

    /** Звонок прерывает текущего жильца за 120ms (E02-REQ-29). */
    const val CALL_PREEMPT_MS = 120

    /** Возврат прежнего жильца после ухода высшего (E02-REQ-35). */
    const val RETURN_DELAY_MS = 600

    /** Фраза stale живёт в чипе статус-строки, а не поверх значения. */
    const val STALE_AFTER_MS = 3_000L

    /** Период единственного периодического таймера раскладки (E02-REQ-143). */
    const val RIDE_TICK_MS = 1_000L

    /** До первого кадра значения нули; через 1 с без кадра — прочерк (E02-REQ-135, 136). */
    const val AWAITING_DATA_MS = 1_000L

    /** Кнопка резерва предлагается, когда связи нет дольше 5 с (E02-REQ-138). */
    const val FALLBACK_OFFER_AFTER_MS = 5_000L

    /** Media command wait for its `ack`; a timeout unblocks without resending (E05-REQ-32). */
    const val MEDIA_COMMAND_TIMEOUT_MS = 1_500L

    /** «Нет активного плеера» after a player-button tap without a session (E05-REQ-21). */
    const val MEDIA_NO_PLAYER_MS = 3_000L

    /** E05-REQ-102..104, 107: strip appearance/disappearance and its 68dp metrics lift. */
    const val MEDIA_STRIP_APPEAR_MS = 120

    /** E05-REQ-105, 107: in-place media text, pending label and glyph crossfade. */
    const val MEDIA_CONTENT_FADE_MS = 120
}
