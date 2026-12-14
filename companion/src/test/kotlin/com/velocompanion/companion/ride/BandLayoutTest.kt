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
    fun `a card taller than the overlap budget is cut there, before the 360 dp cap`() {
        val capped = CardPlacement.place(contentHeightDp = 780, cardHeightDp = 520)

        // Потолок 360dp остаётся правилом (E02-REQ-41), но на эталоне его
        // опережает предел налезания: 2 × (609 − 438) = 342dp (E02-REQ-69).
        assertEquals(VeloDimens.CARD_MAX_HEIGHT_DP, 360)
        assertEquals(342, capped.heightDp)
        assertEquals(609, capped.bottomDp, "низ на mapTop + 63dp")
        assertTrue(capped.heightDp < VeloDimens.CARD_MAX_HEIGHT_DP)
        assertTrue(capped.clamped)
    }

    @Test
    fun `every content height from 640 to 900 dp keeps the band at the exact floor`() {
        (640..900).forEach { height ->
            val expected = height * 30 / 100
            SpeedGeometry.entries.forEach { geometry ->
                listOf(false, true).forEach { expanded ->
                    listOf(false, true).forEach { strip ->
                        val bands = BandLayout.bands(height, geometry, expanded, strip)
                        assertEquals(expected, bands.mapDp, "h=$height $geometry rail=$expanded strip=$strip")
                        // Не сумма: `stageDp` — остаток, он сходится всегда. Проверяем
                        // явные константы полос и то, что центру остаётся место.
                        assertEquals(
                            height - bands.railDp - bands.speedDp - bands.gapDp - bands.stripDp - bands.mapDp,
                            bands.stageDp,
                            "сцена — остаток после явных полос при h=$height",
                        )
                        assertTrue(bands.stageDp > 0, "центр не схлопывается при h=$height rail=$expanded")
                    }
                }
            }
        }
    }

    @Test
    fun `the reference children are the named constants and nothing is a remainder`() {
        val normal = BandLayout.bands(780, SpeedGeometry.A)
        assertEquals(listOf(32, 12, 260, 242, 0, 234), normal.children())

        assertEquals(
            listOf(72, 12, 260, 202, 0, 234),
            BandLayout.bands(780, SpeedGeometry.A, railExpanded = true).children(),
            "развёрнутая строка берёт 40dp у сцены",
        )
        assertEquals(
            listOf(32, 12, 92, 410, 0, 234),
            BandLayout.bands(780, SpeedGeometry.B).children(),
            "ступень B отдаёт центру 410dp",
        )
        assertEquals(
            listOf(32, 12, 260, 174, 68, 234),
            BandLayout.bands(780, SpeedGeometry.A, stripVisible = true).children(),
            "полоска 56 + 12dp забирает 68dp у сцены",
        )

        assertEquals(780, 32 + 12 + 260 + 242 + 0 + 234, "эталон складывается явными константами")
        assertEquals(780, 72 + 12 + 260 + 202 + 0 + 234)
        assertEquals(780, 32 + 12 + 92 + 410 + 0 + 234)
        assertEquals(780, 32 + 12 + 260 + 174 + 68 + 234)
    }

    private fun RideBands.children(): List<Int> =
        listOf(railDp, gapDp, speedDp, stageDp, stripDp, mapDp)

    @Test
    fun `the band top never moves when the rail expands or the strip appears`() {
        listOf(640, 780, 900).forEach { height ->
            val tops = SpeedGeometry.entries.flatMap { geometry ->
                listOf(false, true).flatMap { expanded ->
                    listOf(false, true).map { strip ->
                        height - BandLayout.bands(height, geometry, expanded, strip).mapDp
                    }
                }
            }
            assertEquals(1, tops.distinct().size, "верх карты один и тот же во всех состояниях при h=$height")
            assertEquals(height - height * 30 / 100, tops.first())
        }
    }

    @Test
    fun `at the overlap limit at least 73 percent of the band stays visible`() {
        (640..900).forEach { height ->
            val band = BandLayout.mapHeightDp(height)
            val overlap = CardOverlap.limitDp(band)
            val visible = band - overlap
            assertTrue(
                visible * 100 >= band * VeloDimens.MAP_VISIBLE_MIN_PERCENT,
                "видно $visible из $band при h=$height, это меньше 73%",
            )
        }
    }

    @Test
    fun `the fade is 48 dp and 24 dp in high contrast and never reaches the puck`() {
        assertEquals(48, MapBand.fadeHeightDp(highContrast = false))
        assertEquals(24, MapBand.fadeHeightDp(highContrast = true))

        listOf(false, true).forEach { highContrast ->
            listOf(234, 192).forEach { band ->
                val fade = MapBand.fadeZone(360f, band, highContrast)
                val puck = MapBand.puckZone(360f, band)

                assertEquals(MapBand.fadeHeightDp(highContrast).toFloat(), fade.heightDp)
                assertTrue(
                    !fade.intersects(puck),
                    "раствор не задевает зону точки: полоса $band, highContrast=$highContrast",
                )
                assertTrue(fade.bottomDp < puck.topDp, "верх круга ниже низа раствора")
            }
        }
    }

    @Test
    fun `high contrast doubles the hatch stroke and keeps the area at four percent`() {
        val normal = MapBand.hatchStrokeDp(highContrast = false)
        val contrast = MapBand.hatchStrokeDp(highContrast = true)

        assertEquals(1f, normal)
        assertEquals(2f, contrast)
        assertEquals(35.36f, MapBand.hatchStepDp(normal), 0.01f, "1dp через ≈35.4dp по x — это 4%")
        assertEquals(
            VeloOpacity.MAP_HATCH_AREA,
            coverage(normal, MapBand.hatchStepDp(normal)),
            0.0001f,
        )
        assertEquals(
            VeloOpacity.MAP_HATCH_AREA,
            coverage(contrast, MapBand.hatchStepDp(contrast)),
            0.0001f,
            "линия 2dp с шагом от толщины даёт те же 4%, а не 8%",
        )
        assertEquals(
            0.0589f,
            coverage(normal, 24f),
            0.001f,
            "шаг 24dp по x — это 17dp перпендикулярно и 5.9%, а не 4%: шаг выводится из площади",
        )
    }

    /**
     * Доля площади при линии `stroke` и шаге `step` по x: линия идёт под 45°,
     * поэтому перпендикулярный шаг — `step / √2`, а заливка — `stroke / он`.
     * Живёт в тесте: продуктовый код не обязан уметь считать обратную величину.
     */
    private fun coverage(strokeDp: Float, stepDp: Float): Float =
        if (stepDp <= 0f) 0f else strokeDp / (stepDp / kotlin.math.sqrt(2f))

    @Test
    fun `the placeholder block is measured from the scaled text, not from 56 dp`() {
        assertEquals(56f, MapBand.placeholderBlockDp(fontScale = 1f), 0.01f, "28 + 20 + 8 = 56dp")
        assertEquals(56f, VeloDimens.MAP_TITLE_BLOCK_DP.toFloat(), 0.01f, "номинал токена совпадает")
        assertEquals(70.4f, MapBand.placeholderBlockDp(fontScale = 1.3f), 0.01f, "при 1.3× блок 70.4dp")
    }

    @Test
    fun `the placeholder text keeps its clearance at the system font scale of 1_3`() {
        listOf(1f, 1.3f).forEach { fontScale ->
            listOf(780 to 234, 640 to 192).forEach { (content, band) ->
                val nominal = MapBand.placeholderBlockDp(fontScale)
                val scale = MapBand.placeholderScale(nominal, band)
                val block = nominal * scale
                val text = MapBand.placeholderZone(360f, band, block)
                val puck = MapBand.puckZone(360f, band)

                assertTrue(scale > 0f && scale <= 1f, "блок только ужимается: scale=$scale")
                assertTrue(text.topDp >= 0f, "блок в полосе при контенте $content fontScale=$fontScale")
                assertTrue(
                    text.bottomDp <= puck.topDp,
                    "низ блока ${text.bottomDp} выше верха круга ${puck.topDp} " +
                        "при контенте $content fontScale=$fontScale",
                )
                assertTrue(!text.intersects(puck), "блок не занимает зону точки")
                assertTrue(
                    puck.topDp - text.bottomDp >= VeloDimens.SPACING_2_DP - 0.01f,
                    "зазор не меньше 8dp: ${puck.topDp - text.bottomDp}",
                )
            }
        }
    }

    @Test
    fun `the placeholder text ends above the puck circle at the reference and on a low screen`() {
        listOf(780 to 234, 640 to 192).forEach { (content, band) ->
            val geometry = MapBand.geometry(band)
            val nominal = MapBand.placeholderBlockDp(fontScale = 1f)
            val block = nominal * MapBand.placeholderScale(nominal, band)
            val text = MapBand.placeholderZone(360f, band, block)
            val puck = MapBand.puckZone(360f, band)

            assertEquals(
                band * VeloDimens.PUCK_ZONE_CENTER_FRACTION - VeloDimens.PUCK_ZONE_RADIUS_DP,
                geometry.puckTopDp,
                0.01f,
            )
            assertTrue(text.topDp >= 0f, "блок не выходит за верх полосы при контенте $content")
            assertTrue(
                text.bottomDp <= puck.topDp,
                "низ блока ${text.bottomDp} выше верха круга ${puck.topDp} при контенте $content",
            )
            assertTrue(!text.intersects(puck), "блок не занимает зону точки")
        }
    }

    @Test
    fun `the attribution corner sits above the gesture bar and clear of the puck`() {
        val attribution = MapBand.attributionZone(bandWidthDp = 360f, bandHeightDp = 234, navBarInsetDp = 24f)
        val puck = MapBand.puckZone(360f, 234)

        assertEquals(VeloDimens.MAP_ATTRIBUTION_WIDTH_DP.toFloat(), attribution.widthDp)
        assertEquals(VeloDimens.MAP_ATTRIBUTION_HEIGHT_DP.toFloat(), attribution.heightDp)
        assertEquals(360f - VeloDimens.MAP_ATTRIBUTION_INSET_DP, attribution.rightDp)
        assertEquals(234f - 24f - VeloDimens.MAP_ATTRIBUTION_INSET_DP, attribution.bottomDp)
        assertTrue(attribution.bottomDp <= 234f, "зона внутри полосы")
        assertTrue(!attribution.intersects(puck), "атрибуция не задевает точку")
        assertTrue(
            !attribution.intersects(MapBand.placeholderZone(360f, 234)),
            "атрибуция не задевает текст заглушки",
        )
    }

    @Test
    fun `the geometry reports the tokens the band draws with`() {
        val normal = MapBand.geometry(234)
        val contrast = MapBand.geometry(234, highContrast = true)

        assertEquals(48, normal.fadeHeightDp)
        assertEquals(24, contrast.fadeHeightDp)
        assertEquals(1f, normal.hatchStrokeDp)
        assertEquals(2f, contrast.hatchStrokeDp)
        assertEquals(8, normal.attributionInsetDp)
        assertEquals(VeloDimens.MAP_ATTRIBUTION_WIDTH_DP, normal.attributionWidthDp)
        assertEquals(VeloDimens.MAP_ATTRIBUTION_HEIGHT_DP, normal.attributionHeightDp)
        assertEquals(56, normal.puckRadiusDp)
        assertEquals(234 * 0.62f, normal.puckCenterFromTopDp, 0.01f)
    }
}
