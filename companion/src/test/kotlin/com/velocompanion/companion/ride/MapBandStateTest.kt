package com.velocompanion.companion.ride

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Состояния полосы карты (E02-REQ-62..68): что относится к `E02`, а что ждёт
 * `E03`, сказано правилом [MapBandRule], а не комментарием в разметке.
 *
 * Четыре состояния контракта — нет данных о позиции, нет интернета, связь
 * потеряна, версии несовместимы — заканчиваются одним из двух явных состояний.
 * Карта не рисуется ни в одном: рендерера в `E02` нет (ADR-013).
 */
class MapBandStateTest {

    @Test
    fun `the placeholder copy is verbatim from EXPERIENCE`() {
        val state = MapBandRule.stateFor()

        assertEquals("Нет карты", state.title)
        assertEquals("Тетеринг на основном телефоне", state.hint)
        assertEquals(MapBandContent.Placeholder, state.content)
        assertTrue(state.placeholder)
    }

    @Test
    fun `the band has exactly two content states and no loading one`() {
        // Спиннер не «показывается не дольше 2 с», а не существует: третьего
        // состояния в модели нет, поэтому его нельзя отрисовать (E02-REQ-66).
        assertEquals(
            listOf(MapBandContent.Placeholder, MapBandContent.LastFrame),
            MapBandContent.entries,
        )
    }

    @Test
    fun `no renderer means an explicit placeholder, never a map`() {
        val noRenderer = MapBandRule.stateFor(hasRenderer = false, hasLastFrame = false)

        assertEquals(MapBandContent.Placeholder, noRenderer.content)
        // В E02 рендерера нет, поэтому это единственное состояние экрана (E02-REQ-62).
        assertEquals(MapBandRule.stateFor(), noRenderer)
    }

    @Test
    fun `a kept frame is the other state and it is reachable only with a renderer`() {
        val lastFrame = MapBandRule.stateFor(hasRenderer = true, hasLastFrame = true)
        assertEquals(MapBandContent.LastFrame, lastFrame.content)
        assertFalse(lastFrame.placeholder)

        assertEquals(
            MapBandContent.Placeholder,
            MapBandRule.stateFor(hasRenderer = false, hasLastFrame = true).content,
            "кадр без рендерера нарисовать нечем — полоса честно показывает заглушку",
        )
        assertEquals(
            MapBandContent.Placeholder,
            MapBandRule.stateFor(hasRenderer = true, hasLastFrame = false).content,
        )
    }

    @Test
    fun `no own position can enter the band`() {
        // Позиции нет ни полем состояния, ни входом правила: зона точки
        // зарезервирована всегда, точку рисует E03, а своя позиция — только
        // minimal-fallback из s07 (E02-REQ-68, INV-14).
        val fields = MapBandState::class.java.declaredFields
            .map { it.name }
            .filterNot { it.startsWith("$") }
            .sorted()

        assertEquals(listOf("content", "hint", "title"), fields)
        assertTrue(MapBand.puckZone(360f, 234).topDp > 0f, "зона точки зарезервирована и без позиции")
    }
}
