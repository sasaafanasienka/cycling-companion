package com.velocompanion.companion.ride

import org.junit.Test
import kotlin.test.assertEquals

/**
 * Хук содержимого карточки (E02-REQ-47, 48, 53, 54).
 *
 * Слот решает размер и переходы, вид приносит содержимое. Тест подставляет своё
 * содержимое и проверяет, что оно выбрано ровно для полноразмерного жильца и что
 * сам выбор ничего не меняет ни в ступени, ни в полосах: содержимое — лист, а не
 * второй источник истины для размера.
 */
class StageSlotTest {

    @Test
    fun `a full-size resident draws the content its kind brings`() {
        val card = resident(ResidentKind.Notification)
        val drawn = mutableListOf<Resident>()

        val chosen = StageSlotRule.pick(
            resident = card,
            card = { drawn += it; CARD },
            metrics = { METRICS },
        )

        assertEquals(CARD, chosen)
        assertEquals(listOf(card), drawn, "содержимое получило того же жильца")
    }

    @Test
    fun `an inline resident draws the metrics and never the card content`() {
        var cardCalls = 0
        var metricsCalls = 0

        val chosen = StageSlotRule.pick(
            resident = Resident.Metrics,
            card = { cardCalls += 1; CARD },
            metrics = { metricsCalls += 1; METRICS },
        )

        assertEquals(METRICS, chosen)
        assertEquals(0, cardCalls, "хук карточки не вызывается для компактного жильца")
        assertEquals(1, metricsCalls)
    }

    @Test
    fun `the content follows the size class, not the kind`() {
        val fixtures = listOf(
            ResidentKind("test_card", priority = 800, sizeClass = SizeClass.FullSize),
            ResidentKind("test_inline", priority = 700, sizeClass = SizeClass.Inline),
        )

        (ResidentKind.CANONICAL + fixtures).forEach { kind ->
            val expected = if (kind.sizeClass == SizeClass.FullSize) StageContent.Card else StageContent.Metrics
            val invoked = mutableListOf<String>()

            StageSlotRule.pick(
                resident = resident(kind),
                card = { invoked += CARD; CARD },
                metrics = { invoked += METRICS; METRICS },
            )

            assertEquals(expected, StageSlotRule.content(resident(kind)), "${kind.id}: что рисует слот")
            assertEquals(listOf(if (expected == StageContent.Card) CARD else METRICS), invoked, "${kind.id}: одна ветка")
        }
    }

    @Test
    fun `the card content is a leaf and never moves the stage`() {
        val card = resident(ResidentKind.Call)
        val inline = resident(ResidentKind.Metrics)

        // Один и тот же жилец с разным содержимым даёт ту же ступень: размер
        // решает класс размера, а содержимое — только то, что внутри карточки.
        listOf(CARD, "другое содержимое").forEach { content ->
            assertEquals(content, StageSlotRule.pick(card, card = { content }, metrics = { METRICS }))
            assertEquals(StageContent.Card, StageSlotRule.content(card))
        }
        assertEquals(SpeedStage.B, SpeedStageRule.stage(card))
        assertEquals(SpeedStage.A, SpeedStageRule.stage(inline), "компактный жилец остаётся на A")
    }

    private fun resident(kind: ResidentKind): Resident = Resident(
        kind = kind,
        priority = kind.priority,
        sizeClass = kind.sizeClass,
        source = ResidentSource.NotificationPipeline,
    )

    private companion object {

        const val CARD = "card-content"
        const val METRICS = "metrics-content"
    }
}
