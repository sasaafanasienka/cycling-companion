package com.velocompanion.companion.ride

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Правило ступени и подгонка скорости (V1, E02-REQ-12..25, 157, 158).
 *
 * Метрика в тесте линейная: ширина пары «цифра + отступ + единица» — это кегль,
 * умноженный на число знаков и на долю em, плюс отступ и ширина единицы. Этого
 * достаточно, чтобы доказать порядок подгонки: 148sp → ужимание → 60sp →
 * геометрия B, и что ниже 60sp кегль не опускается.
 */
class SpeedStageTest {

    @Test
    fun `metrics keep stage A and every full-size resident takes stage B`() {
        assertEquals(SpeedStage.A, SpeedStageRule.stage(resident(ResidentKind.Metrics)))
        assertEquals(SpeedStage.B, SpeedStageRule.stage(resident(ResidentKind.Notification)))
        assertEquals(SpeedStage.B, SpeedStageRule.stage(resident(ResidentKind.Call)))
        assertEquals(SpeedStage.B, SpeedStageRule.stage(resident(ResidentKind.MissedCall)))
        assertEquals(SpeedStage.B, SpeedStageRule.stage(resident(ResidentKind.Media)))
    }

    @Test
    fun `a short value in a wide band stays at 148 sp`() {
        val plan = SpeedStageRule.plan(SpeedStage.A, availableWidthDp = 500f, measure = linearMeasure(digits = 2))
        assertEquals(148f, plan.valueSp)
        assertEquals(Velocity.UNIT_A, plan.unitSp)
        assertEquals(SpeedStage.A, plan.stage)
        assertEquals(SpeedGeometry.A, plan.geometry)
    }

    @Test
    fun `three digits that do not fit shrink the value and never drop below 60 sp`() {
        val plan = SpeedStageRule.plan(SpeedStage.A, availableWidthDp = 320f, measure = linearMeasure(digits = 3))

        assertTrue(plan.valueSp < 148f, "значение ужалось: ${plan.valueSp}")
        assertTrue(plan.valueSp >= SPEED_MIN_SP, "ниже 60sp не опускается: ${plan.valueSp}")
        assertEquals(SpeedStage.A, plan.stage)
        assertEquals(SpeedGeometry.A, plan.geometry, "ужимание по ширине оставляет геометрию A")
        assertEquals(Velocity.UNIT_A, plan.unitSp, "единица ступени A остаётся 20sp")
    }

    @Test
    fun `a value that does not fit even at 60 sp takes stage B geometry and keeps 60 sp`() {
        val plan = SpeedStageRule.plan(SpeedStage.A, availableWidthDp = 120f, measure = linearMeasure(digits = 3))

        assertEquals(60f, plan.valueSp)
        assertEquals(SpeedGeometry.B, plan.geometry)
        assertEquals(Velocity.UNIT_COMPACT, plan.unitSp)
        assertEquals(SpeedStage.A, plan.stage, "ступень остаётся A: её сменил бы только жилец")
    }

    @Test
    fun `stage B always renders 60 sp in a 92 dp band`() {
        val plan = SpeedStageRule.plan(SpeedStage.B, availableWidthDp = 1000f, measure = linearMeasure(digits = 3))

        assertEquals(60f, plan.valueSp)
        assertEquals(Velocity.UNIT_COMPACT, plan.unitSp)
        assertEquals(SpeedStage.B, plan.stage)
        assertEquals(SpeedGeometry.B, plan.geometry)
        assertEquals(92, SpeedStageRule.bandHeightDp(plan.geometry))
    }

    @Test
    fun `a 1_3x font scale shrinks the value instead of clipping it`() {
        val normal = SpeedStageRule.plan(SpeedStage.A, 328f, linearMeasure(digits = 3, scale = 1.0f))
        val scaled = SpeedStageRule.plan(SpeedStage.A, 328f, linearMeasure(digits = 3, scale = 1.3f))

        assertTrue(scaled.valueSp < normal.valueSp, "крупный системный шрифт ужимает сильнее")
        assertTrue(scaled.valueSp >= SPEED_MIN_SP)
        assertEquals(SpeedStage.A, scaled.stage)
    }

    @Test
    fun `a condensed face exercises the cascade at 1_3x on the reference width`() {
        // Узкая гарнитура (≈0.47 em на цифру) при 148sp ещё влезает на 360dp,
        // поэтому каскад проверяется системным шкалом 1.3× — там ужимание
        // обязательно, но не ниже 60sp и без обрезки.
        val atNominal = SpeedStageRule.plan(SpeedStage.A, 328f, condensedMeasure(scale = 1f))
        assertEquals(148f, atNominal.valueSp, "«104» в condensed влезает при 148sp")

        val scaled = SpeedStageRule.plan(SpeedStage.A, 328f, condensedMeasure(scale = 1.3f))
        assertTrue(scaled.valueSp < 148f, "при 1.3× кегль ужимается: ${scaled.valueSp}")
        assertTrue(scaled.valueSp >= SPEED_MIN_SP)
        assertEquals(SpeedGeometry.A, scaled.geometry)
    }

    @Test
    fun `zero fits at 148 sp as a single digit`() {
        val plan = SpeedStageRule.plan(SpeedStage.A, availableWidthDp = 328f, measure = linearMeasure(digits = 1))

        assertEquals(148f, plan.valueSp)
        assertEquals(SpeedGeometry.A, plan.geometry)
        assertEquals("0", RideFormat.speed(0))
    }

    @Test
    fun `the band height follows the geometry, not the stage`() {
        assertEquals(260, SpeedStageRule.bandHeightDp(SpeedGeometry.A))
        assertEquals(92, SpeedStageRule.bandHeightDp(SpeedGeometry.B))
    }

    private fun resident(kind: ResidentKind) = Resident(
        kind = kind,
        priority = kind.priority,
        sizeClass = kind.sizeClass,
        source = ResidentSource.NotificationPipeline,
    )

    private fun linearMeasure(digits: Int, scale: Float = 1f): (Float, Float) -> Float = { valueSp, unitSp ->
        valueSp * digits * EM_PER_DIGIT * scale + GAP_DP + unitSp * EM_PER_UNIT * scale
    }

    /** Метрика узкой гарнитуры: `sans-serif-condensed` ≈ 0.47 em на цифру (замер на эмуляторе). */
    private fun condensedMeasure(scale: Float = 1f): (Float, Float) -> Float = { valueSp, unitSp ->
        valueSp * DIGITS * CONDENSED_EM_PER_DIGIT * scale + GAP_DP + unitSp * CONDENSED_EM_PER_UNIT * scale
    }

    private object Velocity {
        const val UNIT_A = com.velocompanion.companion.ui.theme.VeloType.SPEED_UNIT_SP
        const val UNIT_COMPACT = com.velocompanion.companion.ui.theme.VeloType.SPEED_UNIT_COMPACT_SP
    }

    private companion object {
        const val EM_PER_DIGIT = 0.62f
        const val EM_PER_UNIT = 2.2f
        const val GAP_DP = 8f
        const val DIGITS = 3
        const val CONDENSED_EM_PER_DIGIT = 0.47f
        const val CONDENSED_EM_PER_UNIT = 2.0f
    }
}
