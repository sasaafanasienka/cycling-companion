package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Арифметика полос (V1, E02-REQ-56, 57, 98): 32 + 260 + 242 + 12 + 234 = 780dp и
 * те же 780dp с развёрнутой строкой, только 40dp уходят из центральной сцены.
 *
 * Карта — ровно `floor(0.30 × contentHeight)` в любом состоянии, поэтому тест
 * проверяет и 640dp, и 840dp, и то, что при развёрнутой строке она не меняется
 * (E02-INV-1).
 */
class BandLayoutTest {

    @Test
    fun `reference 780 dp splits into 32 plus 260 plus 242 plus 12 plus 234`() {
        val bands = BandLayout.bands(contentHeightDp = 780, geometry = SpeedGeometry.A)

        assertEquals(32, bands.railDp)
        assertEquals(260, bands.speedDp)
        assertEquals(12, bands.gapDp)
        assertEquals(242, bands.stageDp)
        assertEquals(234, bands.mapDp)
        assertEquals(780, bands.totalDp)
    }

    @Test
    fun `an expanded rail takes 40 dp from the centre and keeps the map at 234 dp`() {
        val bands = BandLayout.bands(contentHeightDp = 780, geometry = SpeedGeometry.A, railExpanded = true)

        assertEquals(72, bands.railDp)
        assertEquals(202, bands.stageDp)
        assertEquals(234, bands.mapDp, "полоса карты не меняется ни в каком состоянии")
        assertEquals(780, bands.totalDp)
    }

    @Test
    fun `stage B geometry gives the centre 410 dp`() {
        val bands = BandLayout.bands(contentHeightDp = 780, geometry = SpeedGeometry.B)

        assertEquals(92, bands.speedDp)
        assertEquals(410, bands.stageDp)
        assertEquals(234, bands.mapDp)
        assertEquals(780, bands.totalDp)
    }

    @Test
    fun `the strip band is 328 by 56 with a 12 dp gap and it never moves the speed band`() {
        val without = BandLayout.bands(contentHeightDp = 780, geometry = SpeedGeometry.A)
        val with = BandLayout.bands(contentHeightDp = 780, geometry = SpeedGeometry.A, stripVisible = true)

        assertEquals(328, VeloDimens.CARD_WIDTH_DP, "ширина полоски — ширина карточки по DESIGN.md")
        assertEquals(56, VeloDimens.MEDIA_STRIP_DP)
        assertEquals(12, VeloDimens.MEDIA_STRIP_GAP_DP, "12dp до карты")
        assertEquals(16, VeloDimens.MEDIA_STRIP_CORNER_DP)
        assertEquals(68, VeloDimens.METRICS_RAISE_WITH_STRIP_DP, "56 + 12 — подъём метрик")
        assertEquals(without.speedDp, with.speedDp, "полоска полосу скорости не сжимает")
        assertEquals(without.railDp, with.railDp)
        assertEquals(without.gapDp, with.gapDp)
        assertEquals(without.stageDp - 68, with.stageDp, "68dp уходят из центральной сцены")
    }

    @Test
    fun `the media strip takes 68 dp from the centre and nobody moves the map`() {
        val bands = BandLayout.bands(
            contentHeightDp = 780,
            geometry = SpeedGeometry.A,
            stripVisible = true,
        )

        assertEquals(68, bands.stripDp)
        assertEquals(174, bands.stageDp, "242 − 68 = 174dp, как в EXPERIENCE.md")
        assertEquals(234, bands.mapDp)
        assertEquals(780, bands.totalDp)
    }

    @Test
    fun `the column children add up to the content height with and without the strip slot`() {
        listOf(false, true).forEach { strip ->
            val bands = BandLayout.bands(780, SpeedGeometry.A, railExpanded = false, stripVisible = strip)
            // Дети колонки: строка статуса, зазор, скорость, сцена, [слот полоски], карта.
            val children = listOfNotNull(
                bands.railDp,
                bands.gapDp,
                bands.speedDp,
                bands.stageDp,
                bands.stripDp.takeIf { it > 0 },
                bands.mapDp,
            )

            assertEquals(780, children.sum(), "сумма детей колонки равна высоте контента")
            assertEquals(234, bands.mapDp, "карта остаётся 234dp")
            assertEquals(
                if (strip) VeloDimens.MEDIA_STRIP_DP + VeloDimens.MEDIA_STRIP_GAP_DP else 0,
                bands.stripDp,
            )
        }
    }

    @Test
    fun `the metrics row sits 12 dp above the map and 68 dp higher with the strip`() {
        assertEquals(780 - 234 - 12, BandLayout.metricsBottomFromTopDp(780))
        assertEquals(780 - 234 - 12 - 68, BandLayout.metricsBottomFromTopDp(780, stripVisible = true))
    }

    @Test
    fun `the map band is exactly 30 percent at other heights`() {
        assertEquals(234, BandLayout.mapHeightDp(780))
        assertEquals(192, BandLayout.mapHeightDp(640))
        assertEquals(252, BandLayout.mapHeightDp(840))
        assertEquals(0, BandLayout.mapHeightDp(0))
        assertEquals(29, BandLayout.mapHeightDp(99), "floor, а не округление вверх")
    }

    @Test
    fun `every state keeps the map at thirty percent of the content height`() {
        listOf(640, 780, 840).forEach { height ->
            val expected = height * 30 / 100
            listOf(SpeedGeometry.A, SpeedGeometry.B).forEach { geometry ->
                listOf(false, true).forEach { expanded ->
                    listOf(false, true).forEach { strip ->
                        val bands = BandLayout.bands(height, geometry, expanded, strip)
                        assertEquals(expected, bands.mapDp)
                        assertEquals(height, bands.totalDp)
                    }
                }
            }
        }
    }

    @Test
    fun `the puck zone keeps its reserved radius and sits at 62 percent of the band`() {
        val map = MapBand.geometry(VeloDimens.MAP_REFERENCE_BAND_DP)

        assertEquals(56, map.puckRadiusDp)
        assertEquals(234 * 0.62f, map.puckCenterFromTopDp, 0.01f)
        assertEquals(234 * 0.62f - 56, map.puckTopDp, 0.01f)
        assertEquals(48, map.fadeHeightDp)
        assertEquals(24, MapBand.geometry(234, highContrast = true).fadeHeightDp)
        assertEquals(8, map.attributionInsetDp)
    }

    @Test
    fun `the placeholder text block stays above the reserved puck zone`() {
        val map = MapBand.geometry(VeloDimens.MAP_REFERENCE_BAND_DP)
        val textTop = map.puckTopDp - VeloDimens.MAP_TITLE_BLOCK_DP - VeloDimens.SPACING_2_DP

        assertTrue(textTop > 0f, "блок помещается выше зоны точки: $textTop")
        assertTrue(
            textTop + VeloDimens.MAP_TITLE_BLOCK_DP <= map.puckTopDp,
            "низ блока выше верха зоны точки",
        )
    }

    @Test
    fun `the hatch covers four percent of the band, not five point nine`() {
        val step = MapBand.hatchStepDp()
        // Линии идут под 45°, поэтому перпендикулярный шаг — это step/√2, а доля
        // заливки — stroke / (step/√2). Шаг выбран так, чтобы доля была ровно 4 %.
        val perpendicular = step / kotlin.math.sqrt(2f)
        val coverage = VeloDimens.MAP_HATCH_STROKE_DP / perpendicular

        assertEquals(VeloOpacity.MAP_HATCH_AREA, coverage, 0.001f)
        assertEquals(35.36f, step, 0.01f)
        assertTrue(step > 0f)
    }

    @Test
    fun `a card of 196 dp stops ten dp above the map`() {
        val placement = CardPlacement.place(contentHeightDp = 780, cardHeightDp = 196)

        assertEquals(196, placement.heightDp)
        assertEquals(VeloDimens.CARD_WIDTH_DP, placement.widthDp)
        assertEquals(340, placement.topDp)
        assertEquals(false, placement.clamped)
        val cardBottom = placement.topDp + placement.heightDp
        assertEquals(546 - 10, cardBottom, "низ карточки в 10dp над картой, как в DESIGN.md")
    }

    @Test
    fun `the overlap limit is a share of the band, 64 dp being the reference value`() {
        val placement = CardPlacement.place(contentHeightDp = 780, cardHeightDp = 360)
        val mapTop = 780 - BandLayout.mapHeightDp(780)
        val overlap = BandLayout.mapHeightDp(780) * 27 / 100

        assertEquals(63, overlap)
        assertEquals(64, VeloDimens.CARD_OVERLAP_MAX_DP, "справочное значение эталона")
        assertEquals(mapTop + overlap, placement.topDp + placement.heightDp)
        assertTrue(placement.clamped, "высокая карточка упирается в предел налезания")
        assertEquals(overlap, placement.overlapDp)
    }

    @Test
    fun `a card taller than the maximum is capped at 360 dp`() {
        val capped = CardPlacement.place(contentHeightDp = 780, cardHeightDp = 520)

        assertEquals(VeloDimens.CARD_MAX_HEIGHT_DP, capped.heightDp)
    }
}
