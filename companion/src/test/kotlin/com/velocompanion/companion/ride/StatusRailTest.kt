package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloTimings
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Полоса статуса (E02-REQ-86..100): высота 32/72dp, точка 8dp, возраст кадра с
 * 3 с, заряды `P nn`/`C nn` с опасностью ниже 15 %, GPS, часы, слоты чипов,
 * микрокопия развёрнутой строки и зоны нажатий с зазорами 8dp.
 */
class StatusRailTest {

    @Test
    fun `the rail is 32 dp high and expands to 72 dp only without a link`() {
        assertEquals(32, StatusRailState(link = LinkIndicator.Live).heightDp)
        assertEquals(32, StatusRailState(link = LinkIndicator.Stale).heightDp)

        val down = StatusRailState(link = LinkIndicator.NoLink)
        assertEquals(72, down.heightDp)
        assertTrue(down.expanded)
        assertFalse(StatusRailState(link = LinkIndicator.Live).expanded)
        assertEquals(40, VeloDimens.RAIL_EXPAND_EXTRA_DP)
        assertEquals(40, VeloDimens.RAIL_ACTION_ROW_DP)
    }

    @Test
    fun `the link dot is 8 dp in green, amber and red`() {
        assertEquals(8, VeloDimens.LINK_DOT_DP)
        assertEquals(com.velocompanion.companion.ui.theme.VeloPalette.SUCCESS, StatusRailRules.dotColor(LinkIndicator.Live))
        assertEquals(com.velocompanion.companion.ui.theme.VeloPalette.STALE, StatusRailRules.dotColor(LinkIndicator.Stale))
        assertEquals(com.velocompanion.companion.ui.theme.VeloPalette.DANGER, StatusRailRules.dotColor(LinkIndicator.NoLink))
    }

    @Test
    fun `frame age appears in whole seconds from three seconds`() {
        assertNull(StatusRailRules.frameAgeSeconds(null))
        assertNull(StatusRailRules.frameAgeSeconds(0))
        assertNull(StatusRailRules.frameAgeSeconds(2_999))
        assertEquals(3, StatusRailRules.frameAgeSeconds(3_000))
        assertEquals(3, StatusRailRules.frameAgeSeconds(3_999))
        assertEquals(12, StatusRailRules.frameAgeSeconds(12_000))
        assertEquals(VeloTimings.STALE_AFTER_MS, StatusRailRules.FRAME_AGE_FROM_MS)
    }

    @Test
    fun `battery below fifteen percent uses the danger token`() {
        assertTrue(StatusRailRules.batteryIsDanger(14))
        assertFalse(StatusRailRules.batteryIsDanger(15))
        assertFalse(StatusRailRules.batteryIsDanger(null))
        assertEquals("P 84", RideCopy.primaryBattery(84))
        assertEquals("C 61", RideCopy.companionBattery(61))
        assertEquals("C 12", RideCopy.companionBattery(12))
    }

    @Test
    fun `gps shows no fix, 2D or 3D`() {
        assertEquals("—", StatusRailRules.gpsLabel(GpsState.NoFix))
        assertEquals("2D", StatusRailRules.gpsLabel(GpsState.TwoD))
        assertEquals("3D", StatusRailRules.gpsLabel(GpsState.ThreeD))
    }

    @Test
    fun `incompatible versions replace the battery and gps cluster with words`() {
        val state = StatusRailState(
            link = LinkIndicator.Live,
            primaryBattery = 84,
            companionBattery = 61,
            gps = GpsState.ThreeD,
            versionIncompatible = true,
        )

        assertEquals("Версии несовместимы", state.versionText)
        assertNull(StatusRailState(link = LinkIndicator.Live).versionText)
    }

    @Test
    fun `the stale chip wins over the missed call chip and both are single`() {
        assertEquals(RailChip.Stale(4), StatusRailRules.chip(staleSeconds = 4, missedCallPending = false))
        assertEquals(RailChip.MissedCall, StatusRailRules.chip(staleSeconds = null, missedCallPending = true))
        assertEquals(RailChip.Stale(4), StatusRailRules.chip(staleSeconds = 4, missedCallPending = true))
        assertNull(StatusRailRules.chip(staleSeconds = null, missedCallPending = false))
        assertEquals("УСТАРЕЛО · 4 с", RideCopy.staleChip(4))
    }

    @Test
    fun `values are stale only from three seconds and never before a frame`() {
        assertFalse(StatusRailRules.valuesStale(null))
        assertFalse(StatusRailRules.valuesStale(0))
        assertFalse(StatusRailRules.valuesStale(2_999))
        assertTrue(StatusRailRules.valuesStale(3_000))
        assertTrue(StatusRailRules.valuesStale(3_599))
        assertEquals(VeloTimings.STALE_AFTER_MS, StatusRailRules.FRAME_AGE_FROM_MS)
    }

    @Test
    fun `link state follows the frames and the link flag`() {
        assertEquals(LinkIndicator.NoLink, StatusRailRules.linkIndicator(frameAgeMillis = 0, hasLink = false))
        assertEquals(LinkIndicator.Live, StatusRailRules.linkIndicator(frameAgeMillis = 0, hasLink = true))
        assertEquals(LinkIndicator.Live, StatusRailRules.linkIndicator(frameAgeMillis = 2_999, hasLink = true))
        assertEquals(LinkIndicator.Stale, StatusRailRules.linkIndicator(frameAgeMillis = 3_000, hasLink = true))
    }

    @Test
    fun `the expanded rail carries the link line and one 48 dp action only when wired`() {
        assertEquals("Связи нет · 12 с", RideCopy.linkDown(12))
        assertEquals("Минимальный + свой GPS", RideCopy.FALLBACK_ACTION)
        assertEquals(48, VeloDimens.ACTION_DP)

        val down = StatusRailState(link = LinkIndicator.NoLink)
        assertFalse(StatusRailRules.affordances(down, RideActions()).fallback, "до s07 кнопки нет")
        assertFalse(
            StatusRailRules.affordances(down, RideActions(onFallbackClick = {})).fallback,
            "без 5 с без связи кнопка ещё не предложена",
        )
        val offered = down.copy(fallback = FallbackState(offered = true))
        assertTrue(
            StatusRailRules.affordances(offered, RideActions(onFallbackClick = {})).fallback,
            "после 5 с и с обработчиком кнопка появляется",
        )
        assertFalse(
            StatusRailRules.affordances(StatusRailState(link = LinkIndicator.Live), RideActions(onFallbackClick = {})).fallback,
            "в обычной строке резерва нет",
        )
    }

    @Test
    fun `targets exist only where a handler is wired`() {
        val state = StatusRailState(
            link = LinkIndicator.Live,
            chip = RailChip.MissedCall,
            playerButtonVisible = true,
        )

        val none = StatusRailRules.affordances(state, RideActions())
        assertFalse(none.clock)
        assertFalse(none.player)
        assertFalse(none.chip)

        val wired = StatusRailRules.affordances(
            state,
            RideActions(onClockClick = {}, onPlayerClick = {}, onChipClick = {}),
        )
        assertTrue(wired.clock)
        assertTrue(wired.player)
        assertTrue(wired.chip)
    }

    @Test
    fun `tap zones follow the real 48 plus 8 plus 44 plus 8 plus 44 layout`() {
        val width = 328f
        val all = RailAffordances(clock = true, player = true, chip = true, fallback = false)

        // Часы 48dp у правого края: [280, 328).
        assertEquals(RailTapTarget.CLOCK, StatusRailRules.tapTarget(all, x = 280f, width = width))
        assertEquals(RailTapTarget.CLOCK, StatusRailRules.tapTarget(all, x = 327.9f, width = width))
        // Зазор 8dp: [272, 280).
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(all, x = 272f, width = width))
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(all, x = 279.9f, width = width))
        // Чип 44dp: [228, 272).
        assertEquals(RailTapTarget.CHIP, StatusRailRules.tapTarget(all, x = 228f, width = width))
        assertEquals(RailTapTarget.CHIP, StatusRailRules.tapTarget(all, x = 271.9f, width = width))
        // Зазор 8dp: [220, 228).
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(all, x = 220f, width = width))
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(all, x = 227.9f, width = width))
        // Плеер 44dp: [176, 220).
        assertEquals(RailTapTarget.PLAYER, StatusRailRules.tapTarget(all, x = 176f, width = width))
        assertEquals(RailTapTarget.PLAYER, StatusRailRules.tapTarget(all, x = 219.9f, width = width))
        // Всё левее — не цель.
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(all, x = 175.9f, width = width))
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(all, x = 40f, width = width))
    }

    @Test
    fun `a zone whose target is not wired is not a target at all`() {
        val width = 328f
        val clockOnly = RailAffordances(clock = true)

        assertEquals(RailTapTarget.CLOCK, StatusRailRules.tapTarget(clockOnly, x = 300f, width = width))
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(clockOnly, x = 250f, width = width))
        assertEquals(RailTapTarget.NONE, StatusRailRules.tapTarget(clockOnly, x = 190f, width = width))
    }

    @Test
    fun `row count governs the rail height while the map stays thirty percent`() {
        val plain = StatusRailState(link = LinkIndicator.Live)
        assertEquals(0, plain.rowCount)
        assertFalse(plain.expanded)
        assertEquals(32, plain.heightDp)

        val down = StatusRailState(link = LinkIndicator.NoLink)
        assertEquals(1, down.rowCount)
        assertTrue(down.expanded)
        assertEquals(72, down.heightDp)

        val notice = DegradationNotice(
            kind = DegradationKind.Denied,
            line = "Нет доступа: GPS телефона на руле",
            reason = "нет разрешения на геолокацию",
        )
        val degradedOnly = StatusRailState(link = LinkIndicator.Live, degradation = notice)
        assertEquals(1, degradedOnly.rowCount)
        assertEquals(48, degradedOnly.rowHeightDp)
        assertEquals(80, degradedOnly.heightDp)

        val downAndDegraded = down.copy(degradation = notice)
        assertEquals(2, downAndDegraded.rowCount)
        assertEquals(48, downAndDegraded.rowHeightDp, "two rows use 48dp so the two 48dp buttons do not overlap")
        assertEquals(128, downAndDegraded.heightDp)
        assertTrue(downAndDegraded.showsDegradationRow)

        val activeWithLink = StatusRailState(
            link = LinkIndicator.Live,
            fallback = FallbackState(active = true),
        )
        assertEquals(1, activeWithLink.rowCount)
        assertTrue(activeWithLink.showsActiveFallbackRow)
        assertEquals(72, activeWithLink.heightDp)

        val activeWithoutLink = down.copy(fallback = FallbackState(active = true))
        assertEquals(1, activeWithoutLink.rowCount, "while link is down the active state lives in the link row")
        assertFalse(activeWithoutLink.showsActiveFallbackRow)
    }

    @Test
    fun `degradation action is only a target when a handler is wired`() {
        val notice = DegradationNotice(
            kind = DegradationKind.Unavailable,
            line = "Недоступно: связь с основным телефоном",
            reason = "Bluetooth недоступен на этом устройстве",
        )
        val state = StatusRailState(link = LinkIndicator.Live, degradation = notice)
        assertFalse(StatusRailRules.affordances(state, RideActions()).degradation)
        assertTrue(
            StatusRailRules.affordances(state, RideActions(onDegradationAction = {})).degradation,
        )
    }

    @Test
    fun `the player button is absent while no media pipeline exists`() {
        assertFalse(StatusRailState(link = LinkIndicator.Live).playerButtonVisible)
        assertFalse(
            StatusRailRules.affordances(
                StatusRailState(link = LinkIndicator.Live, playerButtonVisible = false),
                RideActions(onPlayerClick = {}),
            ).player,
        )
    }
}
