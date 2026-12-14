package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloTimings
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Предел налезания карточки — один на весь экран (E02-REQ-69..75, INV-19).
 *
 * Тест держит три вещи, которые нельзя проверить «на глаз»:
 * 1) предел — это формула `floor(0.27 × band)`, а 64dp остаётся справочным числом
 *    DESIGN.md и самостоятельным лимитом не является (64dp нарушило бы 73 %);
 * 2) низ карточки не проходит ни предел, ни верх зарезервированных зон точки и
 *    атрибуции — на всех высотах 640..900dp, во всех состояниях полос, при любой
 *    навигационной вставке и **на кадре входа** с подъёмом 8dp (E02-REQ-34);
 * 3) содержимое, которое хочет быть выше бюджета, обрезается, а карточка не
 *    растёт — включая случай, когда системный масштаб шрифта удваивает текст
 *    (E02-REQ-74, 75).
 */
class CardOverlapTest {

    @Test
    fun `the limit is 27 percent of the band and never the 64 dp reference`() {
        assertEquals(63, CardOverlap.limitDp(234), "234 × 0.27 = 63.18 → 63dp, а не 64dp")
        assertEquals(51, CardOverlap.limitDp(192), "на низком экране предел пересчитан от полосы")
        assertEquals(68, CardOverlap.limitDp(252), "840dp контента: полоса 252dp")
        assertEquals(7, CardOverlap.limitDp(29), "целочисленное деление — это floor")
        assertEquals(0, CardOverlap.limitDp(0))

        assertEquals(64, VeloDimens.CARD_OVERLAP_MAX_DP, "справочный токен DESIGN.md остаётся")
        assertTrue(
            CardOverlap.limitDp(234) < VeloDimens.CARD_OVERLAP_MAX_DP,
            "связывающий предел эталона — 63dp, 64dp это его округление",
        )
    }

    @Test
    fun `the 64 dp reference is not a second limit because it would break the 73 percent floor`() {
        // 234 − 64 = 170dp = 72.6 % — ниже границы; 234 − 63 = 171dp = 73.08 %.
        assertFalse(
            keepsVisibleFloor(234, VeloDimens.CARD_OVERLAP_MAX_DP),
            "взять 64dp за предел значит нарушить E02-REQ-73",
        )
        assertTrue(keepsVisibleFloor(234, CardOverlap.limitDp(234)))
        assertEquals(171f, 234f - CardOverlap.limitDp(234), "видно 171dp карты — как в DESIGN.md")
    }

    @Test
    fun `the budget on the reference is 342 dp and its bottom is exactly the 63 dp limit`() {
        val budget = CardOverlap.budget(contentHeightDp = 780)

        assertEquals(342, budget.maxHeightDp, "бюджет высоты: 2 × (609 − 438)")
        assertEquals(438, budget.centreDp, "центр на 48dp ниже центра экрана")
        assertEquals(63, budget.limitDp)
        assertEquals(609f, budget.lowestBottomDp, 0.01f, "центр + половина бюджета = mapTop + 63")
        assertTrue(
            budget.maxHeightDp < VeloDimens.CARD_MAX_HEIGHT_DP,
            "на эталоне предел налезания срабатывает раньше потолка 360dp",
        )

        // Карточка ровно по бюджету — это разрешённый максимум, и он не обрезан.
        val full = CardPlacement.place(contentHeightDp = 780, cardHeightDp = budget.maxHeightDp)
        assertEquals(342, full.heightDp)
        assertEquals(267, full.topDp)
        assertEquals(609, full.bottomDp)
        assertEquals(63, full.overlapDp)
        assertFalse(full.clamped, "карточка по бюджету помещается целиком")
    }

    @Test
    fun `the budget on a 640 dp screen is 262 dp with a 51 dp limit, not 63`() {
        val budget = CardOverlap.budget(contentHeightDp = 640)
        val full = CardPlacement.place(contentHeightDp = 640, cardHeightDp = budget.maxHeightDp)

        assertEquals(192, BandLayout.mapHeightDp(640))
        assertEquals(51, budget.limitDp, "предел пересчитан от полосы, а не взят константой")
        assertEquals(262, budget.maxHeightDp)
        assertEquals(368, budget.centreDp)
        assertEquals(499f, budget.lowestBottomDp, 0.01f)
        assertEquals(499, full.bottomDp)
        assertEquals(448 + 51, full.bottomDp)
        assertEquals(51, full.overlapDp)
        assertTrue(full.overlapDp < CardOverlap.limitDp(234), "на низком экране 51dp, а не 63dp")
        assertTrue(keepsVisibleFloor(192, full.overlapDp), "141dp из 192dp — 73.4 %")
    }

    @Test
    fun `a card wanting 600 dp is cut at the budget instead of stretching into the map`() {
        val tall = CardPlacement.place(contentHeightDp = 780, cardHeightDp = 600)

        assertEquals(342, tall.heightDp, "содержимое растёт, карточка — нет")
        assertTrue(tall.clamped)
        assertEquals(609, tall.bottomDp)
        assertEquals(258, 600 - tall.heightDp, "недостающие 258dp содержимого обрезаются внутри карточки")
        assertEquals(
            302,
            tall.heightDp - 2 * VeloDimens.CARD_PAD_DP,
            "внутренняя площадь содержимого — высота минус поля",
        )
    }

    @Test
    fun `the rising card never draws its bottom past the limit`() {
        val rise = VeloTimings.CARD_ENTER_RISE_DP.toFloat()

        listOf(640, 780, 840, 900).forEach { content ->
            val band = BandLayout.mapHeightDp(content)
            val mapTop = content - band
            val limit = CardOverlap.limitDp(band).toFloat()
            listOf(0f, 24f, 48f).forEach { navInset ->
                listOf(false, true).forEach { railExpanded ->
                    val budget = CardOverlap.budget(content, band, navInset)
                    val where = "content=$content rail=$railExpanded navInset=$navInset"

                    // Прижатая карточка входит с подъёмом 8dp — и всё равно не глубже.
                    val rising = CardOverlap.drawnTopDp(budget, budget.maxHeightDp.toFloat(), rise)
                    assertEquals(
                        budget.lowestBottomDp,
                        rising + budget.maxHeightDp,
                        0.01f,
                        "$where: низ прижатой карточки на кадре входа",
                    )
                    assertTrue(
                        rising + budget.maxHeightDp - mapTop <= limit,
                        "$where: вход заходит за предел ${limit}dp",
                    )

                    // Низкая карточка поднимается как обычно: подъём виден.
                    val short = 196f
                    assertEquals(
                        budget.centreDp - short / 2 + rise,
                        CardOverlap.drawnTopDp(budget, short, rise),
                        0.01f,
                        "$where: низкая карточка входит снизу вверх",
                    )

                    // И тест падает, если правило нарушить: без клампа подъём уводит
                    // низ прижатой карточки за предел.
                    val unclamped = budget.centreDp - budget.maxHeightDp / 2f + rise + budget.maxHeightDp
                    assertTrue(
                        unclamped > budget.lowestBottomDp,
                        "$where: без клампа подъём действительно нарушает предел — иначе тест пустой",
                    )
                }
            }
        }
    }

    @Test
    fun `the tallest card starts below the speed band content in every state`() {
        // Цифра скорости прижата к низу своей полосы с отступом 8dp, и при
        // карточке ступень всегда B — 92dp (E02-REQ-13). Свободная зона между
        // контентом полосы скорости и верхом карточки — то, что делает сцену
        // слотом, а не клипом: карточка выходит верхом в пустую часть полосы
        // скорости, но не в саму цифру.
        (640..900).forEach { content ->
            val band = BandLayout.mapHeightDp(content)
            listOf(false, true).forEach { railExpanded ->
                val bands = BandLayout.bands(content, SpeedGeometry.B, railExpanded, stripVisible = false)
                val speedContentBottom = bands.railDp + bands.gapDp +
                    VeloDimens.SPEED_BAND_B_DP - VeloDimens.SPACING_2_DP
                val budget = CardOverlap.budget(content, band)
                val cardTop = budget.centreDp - budget.maxHeightDp / 2f

                assertTrue(
                    cardTop >= speedContentBottom,
                    "контент $content rail=$railExpanded: верх карточки $cardTop выше низа цифры $speedContentBottom",
                )
            }
        }

        // На эталоне запас — 139dp, а в худшем состоянии (640dp, развёрнутая
        // строка) — 69dp.
        assertEquals(128, 32 + 12 + VeloDimens.SPEED_BAND_B_DP - VeloDimens.SPACING_2_DP)
        assertEquals(267f, CardOverlap.budget(780).centreDp - CardOverlap.budget(780).maxHeightDp / 2f, 0.01f)
        assertEquals(69f, 237f - 168f, 0.01f)
    }

    @Test
    fun `every content height and every body keeps the bottom inside the limit and the zones`() {
        (640..900).forEach { content ->
            val band = BandLayout.mapHeightDp(content)
            val mapTop = content - band
            listOf(0f, 24f, 48f).forEach { navInset ->
                val puck = MapBand.puckZone(360f, band)
                val attribution = MapBand.attributionZone(360f, band, navInset)
                val limit = CardOverlap.limitDp(band).toFloat()
                val protectedTop = CardOverlap.protectedTopFromBandTopDp(band, navInset)

                (0..1200 step 37).forEach { wanted ->
                    val placement = CardPlacement.place(content, wanted, band, navInset)
                    val where = "content=$content navInset=$navInset height=$wanted"
                    val card = BandZone(
                        leftDp = (360f - VeloDimens.CARD_WIDTH_DP) / 2f,
                        topDp = placement.topDp - mapTop.toFloat(),
                        rightDp = (360f + VeloDimens.CARD_WIDTH_DP) / 2f,
                        bottomDp = placement.bottomDp - mapTop.toFloat(),
                    )

                    assertTrue(
                        placement.bottomDp - mapTop <= limit,
                        "$where: низ ${placement.bottomDp} глубже mapTop + $limit",
                    )
                    assertTrue(
                        placement.bottomDp - mapTop <= protectedTop,
                        "$where: низ заходит в зарезервированные зоны ($protectedTop)",
                    )
                    assertTrue(!card.intersects(puck), "$where: карточка занимает зону точки")
                    assertTrue(!card.intersects(attribution), "$where: карточка занимает атрибуцию")
                    assertTrue(
                        keepsVisibleFloor(band, placement.overlapDp),
                        "$where: видно меньше 73 % полосы",
                    )
                    assertTrue(placement.topDp >= 0, "$where: карточка ушла выше экрана")
                }
            }
        }
    }

    @Test
    fun `the puck is protected before the 27 percent when the band is very short`() {
        val content = 500
        val band = BandLayout.mapHeightDp(content)

        assertEquals(150, band)
        assertEquals(40, CardOverlap.limitDp(band))
        // Круг радиусом 56dp с центром на 62 % полосы 150dp начинается на 37dp.
        assertEquals(37f, MapBand.puckTopDp(band), 0.01f)
        assertEquals(37f, CardOverlap.maxOverlapFromBandTopDp(band, 0f), 0.01f)

        val budget = CardOverlap.budget(content)
        val full = CardPlacement.place(content, budget.maxHeightDp)
        assertEquals(37, full.overlapDp, "точка важнее процента: налезание меньше предела")
        assertEquals(content - band + 37, full.bottomDp)
    }

    @Test
    fun `a navigation inset that reaches the attribution shrinks the overlap, never covers it`() {
        val band = 192
        val mapTop = 640 - band

        // 192 − 96 − 22 = 74dp: атрибуция ниже предела, поэтому связывает 27 %.
        assertEquals(74f, MapBand.attributionTopDp(band, 96f), 0.01f)
        assertEquals(51f, CardOverlap.maxOverlapFromBandTopDp(band, 96f), 0.01f)

        // 192 − 120 − 22 = 50dp: атрибуция выше предела, и предел уступает ей.
        assertEquals(50f, MapBand.attributionTopDp(band, 120f), 0.01f)
        assertEquals(50f, CardOverlap.maxOverlapFromBandTopDp(band, 120f), 0.01f)

        val budget = CardOverlap.budget(640, band, 120f)
        val full = CardPlacement.place(640, budget.maxHeightDp, band, 120f)
        assertEquals(mapTop + 50, full.bottomDp)
        assertTrue(full.overlapDp < CardOverlap.limitDp(band), "налезание уменьшилось, а не выросло")
    }

    @Test
    fun `the rail and the strip move the card inside the stage but never its bottom`() {
        val tops = mutableSetOf<Float>()

        listOf(false, true).forEach { railExpanded ->
            listOf(false, true).forEach { strip ->
                val bands = BandLayout.bands(780, SpeedGeometry.A, railExpanded, strip)
                val budget = CardOverlap.budget(780, bands.mapDp)
                val stageTop = bands.railDp + bands.gapDp + bands.speedDp
                val where = "rail=$railExpanded strip=$strip"

                assertEquals(234, bands.mapDp, where)
                assertEquals(342, budget.maxHeightDp, "$where: бюджет высоты не зависит от полосы")
                assertEquals(63, budget.limitDp, where)
                assertTrue(bands.stageDp > 0, where)

                tops += (budget.centreDp - stageTop).toFloat()
            }
        }

        // Полоса карты не двигается (E02-REQ-98), поэтому бюджет один; но сцена
        // укорачивается, и карточка едет внутри неё: два смещения — 134 и 94dp.
        assertEquals(setOf(134f, 94f), tops)
    }

    @Test
    fun `a body that doubles with the font scale is cut at the budget on a low screen`() {
        // Четыре строки 34dp при масштабе 2.0× плюс поля 40dp — 312dp содержимого.
        val doubled = 4 * 34 * 2 + 2 * VeloDimens.CARD_PAD_DP

        val placement = CardPlacement.place(contentHeightDp = 640, cardHeightDp = doubled)

        assertEquals(262, placement.heightDp, "бюджет низкого экрана")
        assertTrue(placement.clamped)
        assertTrue(placement.heightDp < doubled, "масштаб шрифта не растягивает карточку")
        assertEquals(448 + 51, placement.bottomDp)
        assertTrue(
            keepsVisibleFloor(BandLayout.mapHeightDp(640), placement.overlapDp),
            "на том же пределе остаётся 73 % карты",
        )
    }

    @Test
    fun `the four states share one limit because the map band is 30 percent everywhere`() {
        listOf(640, 780, 900).forEach { content ->
            val limits = SpeedGeometry.entries.flatMap { geometry ->
                listOf(false, true).flatMap { rail ->
                    listOf(false, true).map { strip ->
                        CardOverlap.budget(content, BandLayout.bands(content, geometry, rail, strip).mapDp).limitDp
                    }
                }
            }

            assertEquals(1, limits.distinct().size, "предел один при content=$content")
            assertEquals(CardOverlap.limitDp(BandLayout.mapHeightDp(content)), limits.first())
        }
    }

    /**
     * Нижняя граница видимой карты: 73 % высоты полосы (E02-REQ-73).
     *
     * Сравнение целочисленное (`×100` с двух сторон), а число берётся из токена,
     * чтобы проверка следствия не завела второе 73 в тесте: 171 из 234 дают
     * 17100 ≥ 17082, а 170 из 234 (если бы пределом были справочные 64dp) — уже
     * нет.
     */
    private fun keepsVisibleFloor(bandHeightDp: Int, overlapDp: Int): Boolean =
        (bandHeightDp - overlapDp) * 100 >= bandHeightDp * VeloDimens.MAP_VISIBLE_MIN_PERCENT
}
