package com.velocompanion.companion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Тёмная тема `companion` (E02-REQ-07, E02-REQ-09).
 *
 * Светлой темы нет: тема всегда тёмная независимо от системной настройки, и
 * светлой бывает только карта — это настройка райдера (s06). Все цвета и кегли
 * берутся из [VeloPalette] и [VeloType]; здесь нет ни одного литерала размера
 * или цвета, кроме прозрачного.
 *
 * Семейства шрифтов приходят параметром, потому что цифры по DESIGN.md идут
 * `sans-serif-condensed`, а Compose адресует его только через платформенный
 * `Typeface` (см. [PlatformTypeface]); тест подставляет свои семейства и
 * проверяет роли.
 */
@Immutable
data class VeloColors(
    val background: Color,
    val surface: Color,
    val surfaceSunken: Color,
    val surfaceOverMap: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val stale: Color,
    val danger: Color,
    val success: Color,
    val scrim: Color,
)

@Immutable
data class VeloTypography(
    val speedPrimary: TextStyle,
    val speedCompact: TextStyle,
    val speedUnit: TextStyle,
    val speedUnitCompact: TextStyle,
    val noDataSpeed: TextStyle,
    val metricValue: TextStyle,
    val metricLabel: TextStyle,
    val status: TextStyle,
    val chip: TextStyle,
    val navAttribution: TextStyle,
    val mapTitle: TextStyle,
    val mapHint: TextStyle,
    val cardSender: TextStyle,
    val cardText: TextStyle,
    val cardMeta: TextStyle,
    val cardGlyph: TextStyle,
    val trackTitle: TextStyle,
    val trackArtist: TextStyle,
    val trackPlayer: TextStyle,
    val stripTitle: TextStyle,
    val stripArtist: TextStyle,
    val caller: TextStyle,
    val callSubline: TextStyle,
)

/** Единственный экземпляр тёмной палитры: светлого варианта в продукте нет. */
val DarkVeloColors: VeloColors = VeloColors(
    background = Color(VeloPalette.BACKGROUND),
    surface = Color(VeloPalette.SURFACE),
    surfaceSunken = Color(VeloPalette.SURFACE_SUNKEN),
    surfaceOverMap = Color(VeloPalette.SURFACE_OVER_MAP),
    hairline = Color(VeloPalette.HAIRLINE),
    accent = Color(VeloPalette.ACCENT),
    onAccent = Color(VeloPalette.ON_ACCENT),
    text = Color(VeloPalette.TEXT),
    textSecondary = Color(VeloPalette.TEXT_SECONDARY),
    textMuted = Color(VeloPalette.TEXT_MUTED),
    stale = Color(VeloPalette.STALE),
    danger = Color(VeloPalette.DANGER),
    success = Color(VeloPalette.SUCCESS),
    scrim = Color(VeloPalette.SCRIM),
)

/**
 * Типографика по ролям DESIGN.md: цифры (скорость, значения метрик) — семейство
 * [digits], текст (статус, чипы, подписи) — [text]. Цифры всегда табличные
 * (`tnum`), иначе смена 9 → 10 дёргает соседние символы (E02-REQ-22).
 */
fun veloTypography(digits: FontFamily, text: FontFamily): VeloTypography = VeloTypography(
    speedPrimary = TextStyle(
        fontFamily = digits,
        fontSize = VeloType.SPEED_PRIMARY_SP.sp,
        fontWeight = FontWeight(VeloType.SPEED_WEIGHT),
        lineHeight = VeloType.SPEED_PRIMARY_LINE_SP.sp,
        letterSpacing = VeloType.SPEED_PRIMARY_TRACKING_SP.sp,
        fontFeatureSettings = VeloType.TABULAR_FIGURES,
    ),
    speedCompact = TextStyle(
        fontFamily = digits,
        fontSize = VeloType.SPEED_COMPACT_SP.sp,
        fontWeight = FontWeight(VeloType.SPEED_WEIGHT),
        lineHeight = VeloType.SPEED_COMPACT_LINE_SP.sp,
        letterSpacing = VeloType.SPEED_COMPACT_TRACKING_SP.sp,
        fontFeatureSettings = VeloType.TABULAR_FIGURES,
    ),
    speedUnit = TextStyle(
        fontFamily = text,
        fontSize = VeloType.SPEED_UNIT_SP.sp,
        fontWeight = FontWeight(VeloType.UNIT_WEIGHT),
        lineHeight = VeloType.SPEED_UNIT_SP.sp,
        letterSpacing = VeloType.SPEED_UNIT_TRACKING_SP.sp,
    ),
    speedUnitCompact = TextStyle(
        fontFamily = text,
        fontSize = VeloType.SPEED_UNIT_COMPACT_SP.sp,
        fontWeight = FontWeight(VeloType.UNIT_WEIGHT),
        lineHeight = VeloType.SPEED_UNIT_COMPACT_SP.sp,
        letterSpacing = VeloType.SPEED_UNIT_COMPACT_TRACKING_SP.sp,
    ),
    noDataSpeed = TextStyle(
        fontFamily = digits,
        fontSize = VeloType.NO_DATA_SPEED_SP.sp,
        fontWeight = FontWeight(VeloType.SPEED_WEIGHT),
        fontFeatureSettings = VeloType.TABULAR_FIGURES,
    ),
    metricValue = TextStyle(
        fontFamily = digits,
        fontSize = VeloType.METRIC_VALUE_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.METRIC_VALUE_LINE_SP.sp,
        letterSpacing = VeloType.METRIC_VALUE_TRACKING_SP.sp,
        fontFeatureSettings = VeloType.TABULAR_FIGURES,
    ),
    metricLabel = TextStyle(
        fontFamily = text,
        fontSize = VeloType.METRIC_LABEL_SP.sp,
        fontWeight = FontWeight(VeloType.LABEL_WEIGHT),
        lineHeight = VeloType.METRIC_LABEL_LINE_SP.sp,
        letterSpacing = VeloType.METRIC_LABEL_TRACKING_SP.sp,
    ),
    status = TextStyle(
        fontFamily = text,
        fontSize = VeloType.STATUS_SP.sp,
        fontWeight = FontWeight(VeloType.STATUS_WEIGHT),
        lineHeight = VeloType.STATUS_LINE_SP.sp,
        letterSpacing = VeloType.STATUS_TRACKING_SP.sp,
        fontFeatureSettings = VeloType.TABULAR_FIGURES,
    ),
    chip = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CHIP_SP.sp,
        fontWeight = FontWeight(VeloType.LABEL_WEIGHT),
        lineHeight = VeloType.CHIP_LINE_SP.sp,
        letterSpacing = VeloType.CHIP_TRACKING_SP.sp,
    ),
    navAttribution = TextStyle(
        fontFamily = text,
        fontSize = VeloType.NAV_ATTRIBUTION_SP.sp,
        fontWeight = FontWeight(500),
        lineHeight = VeloType.NAV_ATTRIBUTION_LINE_SP.sp,
        letterSpacing = VeloType.NAV_ATTRIBUTION_TRACKING_SP.sp,
    ),
    mapTitle = TextStyle(
        fontFamily = text,
        fontSize = VeloType.MAP_TITLE_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.MAP_TITLE_LINE_SP.sp,
        fontFeatureSettings = VeloType.TABULAR_FIGURES,
    ),
    mapHint = TextStyle(
        fontFamily = text,
        fontSize = VeloType.MAP_HINT_SP.sp,
        fontWeight = FontWeight(400),
        lineHeight = VeloType.MAP_HINT_LINE_SP.sp,
    ),
    cardSender = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CARD_SENDER_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.CARD_SENDER_LINE_SP.sp,
        letterSpacing = VeloType.CARD_SENDER_TRACKING_SP.sp,
    ),
    cardText = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CARD_TEXT_SP.sp,
        fontWeight = FontWeight(500),
        lineHeight = VeloType.CARD_TEXT_LINE_SP.sp,
    ),
    cardMeta = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CARD_META_SP.sp,
        fontWeight = FontWeight(VeloType.LABEL_WEIGHT),
        lineHeight = VeloType.CARD_META_LINE_SP.sp,
        letterSpacing = VeloType.CARD_META_TRACKING_SP.sp,
    ),
    cardGlyph = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CARD_GLYPH_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.CARD_GLYPH_LINE_SP.sp,
    ),
    trackTitle = TextStyle(
        fontFamily = text,
        fontSize = VeloType.TRACK_TITLE_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.TRACK_TITLE_LINE_SP.sp,
        letterSpacing = VeloType.TRACK_TITLE_TRACKING_SP.sp,
    ),
    trackArtist = TextStyle(
        fontFamily = text,
        fontSize = VeloType.TRACK_ARTIST_SP.sp,
        fontWeight = FontWeight(500),
        lineHeight = VeloType.TRACK_ARTIST_LINE_SP.sp,
    ),
    trackPlayer = TextStyle(
        fontFamily = text,
        fontSize = VeloType.TRACK_PLAYER_SP.sp,
        fontWeight = FontWeight(VeloType.LABEL_WEIGHT),
        lineHeight = VeloType.TRACK_PLAYER_LINE_SP.sp,
        letterSpacing = VeloType.TRACK_PLAYER_TRACKING_SP.sp,
    ),
    stripTitle = TextStyle(
        fontFamily = text,
        fontSize = VeloType.STRIP_TITLE_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.STRIP_TITLE_LINE_SP.sp,
        letterSpacing = VeloType.STRIP_TITLE_TRACKING_SP.sp,
    ),
    stripArtist = TextStyle(
        fontFamily = text,
        fontSize = VeloType.STRIP_ARTIST_SP.sp,
        fontWeight = FontWeight(500),
        lineHeight = VeloType.STRIP_ARTIST_LINE_SP.sp,
    ),
    caller = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CALLER_SP.sp,
        fontWeight = FontWeight(VeloType.METRIC_VALUE_WEIGHT),
        lineHeight = VeloType.CALLER_LINE_SP.sp,
        letterSpacing = VeloType.CALLER_TRACKING_SP.sp,
    ),
    callSubline = TextStyle(
        fontFamily = text,
        fontSize = VeloType.CALL_SUBLINE_SP.sp,
        fontWeight = FontWeight(500),
        lineHeight = VeloType.CALL_SUBLINE_LINE_SP.sp,
    ),
)

/** Значения по умолчанию для превью и тестов: системный sans на обе роли. */
val VeloTypographyTokens: VeloTypography = veloTypography(FontFamily.SansSerif, FontFamily.SansSerif)

val LocalVeloColors = staticCompositionLocalOf { DarkVeloColors }
val LocalVeloTypography = staticCompositionLocalOf { VeloTypographyTokens }

/** Тема экрана поездки: тёмная схема Material плюс токены Velocompanion. */
@Composable
fun VelocompanionTheme(
    // Системная тема читается только чтобы её проигнорировать (E02-REQ-09); параметр
    // существует, чтобы тест и превью могли позвать тему при светлой системе.
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = DarkVeloColors
    val digits = remember { PlatformTypeface.systemFamily(VeloType.DIGIT_FAMILY) }
    val text = remember { PlatformTypeface.systemFamily(VeloType.TEXT_FAMILY) }
    val typography = remember(digits, text) { veloTypography(digits, text) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            error = colors.danger,
        ),
    ) {
        CompositionLocalProvider(
            LocalVeloColors provides colors,
            LocalVeloTypography provides typography,
            content = content,
        )
    }
}
