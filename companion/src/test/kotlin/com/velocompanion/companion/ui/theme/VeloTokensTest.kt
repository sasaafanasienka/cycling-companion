package com.velocompanion.companion.ui.theme

import androidx.compose.ui.text.font.FontFamily
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Токены против DESIGN.md: цвета, кегли, размеры, семейства по ролям и контраст
 * (E02-REQ-07, 22, 127, 128; INV-10).
 *
 * Контраст считается по WCAG 2.x, а не «на глаз»: ожидаемые отношения взяты из
 * таблицы измерений DESIGN.md. Допуск 0.15 — это точность округления самих
 * значений в таблице.
 */
class VeloTokensTest {

    @Test
    fun `palette carries the design colours verbatim`() {
        assertEquals("#0B0F0C", hex(VeloPalette.BACKGROUND))
        assertEquals("#121814", hex(VeloPalette.SURFACE))
        assertEquals("#080B09", hex(VeloPalette.SURFACE_SUNKEN))
        assertEquals("#121613", hex(VeloPalette.SURFACE_OVER_MAP))
        assertEquals("#2A342C", hex(VeloPalette.HAIRLINE))
        assertEquals("#C6FF00", hex(VeloPalette.ACCENT))
        assertEquals("#0B0F0C", hex(VeloPalette.ON_ACCENT))
        assertEquals("#F2F5EE", hex(VeloPalette.TEXT))
        assertEquals("#A7B3A6", hex(VeloPalette.TEXT_SECONDARY))
        assertEquals("#95A196", hex(VeloPalette.TEXT_MUTED))
        assertEquals("#E8C766", hex(VeloPalette.STALE))
        assertEquals("#FF8A80", hex(VeloPalette.DANGER))
        assertEquals("#66E39A", hex(VeloPalette.SUCCESS))
        assertEquals("#0E1410", hex(VeloPalette.MAP_BG_DARK))
        assertEquals("#2B4A00", hex(VeloPalette.MAP_ROUTE_LIGHT))
    }

    @Test
    fun `ride values keep the measured contrast of the design table`() {
        assertEquals(17.53, Contrast.ratio(VeloPalette.TEXT, VeloPalette.BACKGROUND), TOLERANCE)
        assertEquals(16.28, Contrast.ratio(VeloPalette.ACCENT, VeloPalette.BACKGROUND), TOLERANCE)
        assertEquals(8.86, Contrast.ratio(VeloPalette.TEXT_SECONDARY, VeloPalette.BACKGROUND), TOLERANCE)
        assertEquals(11.76, Contrast.ratio(VeloPalette.STALE, VeloPalette.BACKGROUND), TOLERANCE)
        assertEquals(8.46, Contrast.ratio(VeloPalette.DANGER, VeloPalette.BACKGROUND), TOLERANCE)
        assertEquals(11.97, Contrast.ratio(VeloPalette.SUCCESS, VeloPalette.BACKGROUND), TOLERANCE)
        assertEquals(7.18, Contrast.ratio(VeloPalette.TEXT_MUTED, VeloPalette.BACKGROUND), TOLERANCE)
    }

    @Test
    fun `every ride value and the dash clear the seven to one floor`() {
        listOf(
            VeloPalette.TEXT,
            VeloPalette.ACCENT,
            VeloPalette.TEXT_SECONDARY,
            VeloPalette.STALE,
            VeloPalette.DANGER,
            VeloPalette.SUCCESS,
            VeloPalette.TEXT_MUTED,
        ).forEach { token ->
            val ratio = Contrast.ratio(token, VeloPalette.BACKGROUND)
            assertTrue(ratio >= Contrast.RIDE_VALUE_FLOOR, "${hex(token)} держит $ratio:1")
        }
    }

    @Test
    fun `map attribution clears four and a half to one in both tones`() {
        assertTrue(Contrast.ratio(VeloPalette.MAP_LABEL_DARK, VeloPalette.MAP_BG_DARK) >= Contrast.ATTRIBUTION_FLOOR)
        assertTrue(Contrast.ratio(VeloPalette.MAP_LABEL_LIGHT, VeloPalette.MAP_BG_LIGHT) >= Contrast.ATTRIBUTION_FLOOR)
        assertTrue(Contrast.ratio(VeloPalette.MAP_ROUTE_LIGHT, VeloPalette.MAP_BG_LIGHT) >= Contrast.ATTRIBUTION_FLOOR)
    }

    @Test
    fun `the dark theme is the only theme`() {
        assertEquals(androidx.compose.ui.graphics.Color(VeloPalette.BACKGROUND), DarkVeloColors.background)
        assertEquals(androidx.compose.ui.graphics.Color(VeloPalette.ACCENT), DarkVeloColors.accent)
        assertEquals(androidx.compose.ui.graphics.Color(VeloPalette.TEXT_MUTED), DarkVeloColors.textMuted)
        assertEquals(androidx.compose.ui.graphics.Color(VeloPalette.STALE), DarkVeloColors.stale)
    }

    @Test
    fun `digits and text families are pinned by role`() {
        val digits = FontFamily.Monospace
        val text = FontFamily.Serif
        val typography = veloTypography(digits = digits, text = text)

        assertEquals(digits, typography.speedPrimary.fontFamily)
        assertEquals(digits, typography.speedCompact.fontFamily)
        assertEquals(digits, typography.metricValue.fontFamily)
        assertEquals(digits, typography.noDataSpeed.fontFamily)
        assertEquals(text, typography.speedUnit.fontFamily)
        assertEquals(text, typography.metricLabel.fontFamily)
        assertEquals(text, typography.status.fontFamily)
        assertEquals(text, typography.chip.fontFamily)

        // Контракт называет системное семейство цифр; тема берёт его по имени.
        assertEquals("sans-serif-condensed", VeloType.DIGIT_FAMILY)
        assertEquals("sans-serif", VeloType.TEXT_FAMILY)
    }

    @Test
    fun `the theme typography carries the tokens and tabular digits`() {
        assertEquals(148f, VeloTypographyTokens.speedPrimary.fontSize.value)
        assertEquals(60f, VeloTypographyTokens.speedCompact.fontSize.value)
        assertEquals(20f, VeloTypographyTokens.speedUnit.fontSize.value)
        assertEquals(14f, VeloTypographyTokens.speedUnitCompact.fontSize.value)
        assertEquals(26f, VeloTypographyTokens.metricValue.fontSize.value)
        assertEquals(12f, VeloTypographyTokens.metricLabel.fontSize.value)
        assertEquals(84f, VeloTypographyTokens.noDataSpeed.fontSize.value)
        assertEquals(14f, VeloTypographyTokens.status.fontSize.value)
        assertEquals(32f, VeloTypographyTokens.caller.fontSize.value)
        assertEquals(38f, VeloTypographyTokens.caller.lineHeight.value)
        assertEquals(20f, VeloTypographyTokens.callSubline.fontSize.value)
        assertEquals(26f, VeloTypographyTokens.callSubline.lineHeight.value)
        assertEquals("tnum", VeloTypographyTokens.speedPrimary.fontFeatureSettings)
        assertEquals("tnum", VeloTypographyTokens.speedCompact.fontFeatureSettings)
        assertEquals("tnum", VeloTypographyTokens.metricValue.fontFeatureSettings)
    }

    @Test
    fun `typography keeps the two speed stages`() {
        assertEquals(148f, VeloType.SPEED_PRIMARY_SP)
        assertEquals(140f, VeloType.SPEED_PRIMARY_LINE_SP)
        assertEquals(-4f, VeloType.SPEED_PRIMARY_TRACKING_SP)
        assertEquals(60f, VeloType.SPEED_COMPACT_SP)
        assertEquals(20f, VeloType.SPEED_UNIT_SP)
        assertEquals(14f, VeloType.SPEED_UNIT_COMPACT_SP)
        assertEquals(84f, VeloType.NO_DATA_SPEED_SP)
        assertEquals("tnum", VeloType.TABULAR_FIGURES)
        assertEquals(800, VeloType.SPEED_WEIGHT)
    }

    @Test
    fun `band sizes and paddings match the design`() {
        assertEquals(16, VeloDimens.SCREEN_EDGE_DP)
        assertEquals(12, VeloDimens.BAND_GAP_DP)
        assertEquals(32, VeloDimens.STATUS_RAIL_DP)
        assertEquals(72, VeloDimens.STATUS_RAIL_EXPANDED_DP)
        assertEquals(260, VeloDimens.SPEED_BAND_A_DP)
        assertEquals(92, VeloDimens.SPEED_BAND_B_DP)
        assertEquals(328, VeloDimens.CARD_WIDTH_DP)
        assertEquals(28, VeloDimens.CARD_CORNER_DP)
        assertEquals(360, VeloDimens.CARD_MAX_HEIGHT_DP)
        assertEquals(48, VeloDimens.CARD_CENTER_OFFSET_DP)
        assertEquals(64, VeloDimens.CARD_OVERLAP_MAX_DP)
        assertEquals(27, VeloDimens.CARD_OVERLAP_PERCENT)
        assertEquals(73, VeloDimens.MAP_VISIBLE_MIN_PERCENT)
        assertEquals(196, VeloDimens.CARD_STUB_HEIGHT_DP)
        assertEquals(196, VeloDimens.CALL_CARD_HEIGHT_DP)
        assertEquals(2, VeloDimens.CALL_CARD_BORDER_DP)
        assertEquals(28, VeloDimens.CHIP_VISUAL_DP)
        assertEquals(84, VeloDimens.METRICS_ROW_DP)
        assertEquals(48, VeloDimens.MAP_FADE_DP)
        assertEquals(24, VeloDimens.MAP_FADE_HIGH_CONTRAST_DP)
        assertEquals(340, VeloDimens.METRICS_TWO_COLUMNS_BELOW_DP)
        assertEquals(1.15f, VeloDimens.METRICS_TWO_COLUMNS_ABOVE_FONT_SCALE)
        assertEquals(44, VeloDimens.TOUCH_TARGET_DP)
        assertEquals(48, VeloDimens.ACTION_DP)
        assertEquals(56, VeloDimens.MEDIA_STRIP_DP)
        assertEquals(12, VeloDimens.MEDIA_STRIP_GAP_DP)
        assertEquals(68, VeloDimens.METRICS_RAISE_WITH_STRIP_DP)
        assertEquals(2, VeloDimens.STALE_HATCH_RULE_DP)
        assertEquals(8, VeloDimens.STALE_HATCH_PERIOD_DP)
        assertEquals(4, VeloDimens.STALE_HATCH_PAINTED_DP)
        assertEquals(45, VeloDimens.STALE_HATCH_ANGLE_DEG)
        assertEquals(56, VeloDimens.SETTINGS_ROW_DP)
        assertEquals(24, VeloDimens.SETTINGS_SHEET_RADIUS_DP)
        assertEquals(2, VeloDimens.LINE_HIGH_CONTRAST_DP)
    }

    @Test
    fun `opacities and timings match the design`() {
        assertEquals(0.92f, VeloOpacity.CARD_SCRIM)
        assertEquals(0.98f, VeloOpacity.CARD_SCRIM_HIGH_CONTRAST)
        assertEquals(0.92f, VeloOpacity.cardScrim(highContrast = false))
        assertEquals(0.98f, VeloOpacity.cardScrim(highContrast = true))
        assertEquals(0.55f, VeloOpacity.SETTINGS_SCRIM_ALPHA)
        assertEquals(0.04f, VeloOpacity.MAP_HATCH_AREA)
        assertEquals(0.45f, VeloOpacity.CARD_SHADOW_ALPHA)
        assertEquals(180, VeloTimings.CARD_ENTER_MS)
        assertEquals(180, VeloTimings.CARD_EXIT_MS)
        assertEquals(8, VeloTimings.CARD_ENTER_RISE_DP)
        assertEquals(120, VeloTimings.STAGE_ENTER_MS)
        assertEquals(120, VeloTimings.STAGE_CROSSFADE_MS)
        assertEquals(240, VeloTimings.MAP_TONE_SWAP_MS)
        assertEquals(120, VeloTimings.CALL_PREEMPT_MS)
        assertEquals(600, VeloTimings.RETURN_DELAY_MS)
        assertEquals(3_000L, VeloTimings.STALE_AFTER_MS)
        assertEquals(1_000L, VeloTimings.RIDE_TICK_MS)
        assertEquals(120, VeloTimings.MEDIA_STRIP_APPEAR_MS)
        assertEquals(120, VeloTimings.MEDIA_CONTENT_FADE_MS)
    }

    @Test
    fun `the card shadow is 0 8 24 at 45 percent black`() {
        assertEquals(8, VeloDimens.CARD_SHADOW_ELEVATION_DP)
        assertEquals(24, VeloDimens.CARD_SHADOW_BLUR_DP)
        assertEquals(0.45f, VeloOpacity.CARD_SHADOW_ALPHA)
        assertEquals(1, VeloDimens.CARD_BORDER_DP)
        assertEquals(20, VeloDimens.CARD_PAD_DP)
    }

    @Test
    fun `contrast math follows wcag`() {
        assertEquals(1.0, Contrast.ratio(VeloPalette.TEXT, VeloPalette.TEXT), 0.0001)
        assertEquals(21.0, Contrast.ratio(0xFFFFFFFF, 0xFF000000), 0.2)
        assertEquals(19.07, Contrast.ratio(VeloPalette.TEXT, 0xFF000000), 0.05)
    }

    private fun hex(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)

    private companion object {
        const val TOLERANCE = 0.15
    }
}
