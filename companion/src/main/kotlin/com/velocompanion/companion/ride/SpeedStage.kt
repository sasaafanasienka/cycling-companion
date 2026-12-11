package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloType

/**
 * Ступень скорости: A — 148sp, пока центр свободен, B — 60sp, пока его занимает
 * полноразмерная карточка (E02-REQ-12, 13).
 *
 * Ступень меняется только жильцом сцены и шириной значения, а не скоростью, не
 * временем и не размером экрана: два источника истины для кегля запрещены
 * (E02-INV-2, E02-REQ-14).
 */
enum class SpeedStage {
    A,
    B,
}

/**
 * Геометрия полосы скорости: 260dp на ступени A и 92dp на ступени B.
 *
 * Отличается от [SpeedStage], потому что тесная ширина может потребовать
 * геометрии B при кегле ступени A: значение ужимается до 60sp и остаётся на нём,
 * но полоса принимает размер B (E02-REQ-157, E02-AS-6).
 */
enum class SpeedGeometry {
    A,
    B,
}

/** Готовый план отрисовки: кегль цифры, кегль единицы, ступень и геометрия. */
data class SpeedPlan(
    val valueSp: Float,
    val unitSp: Float,
    val stage: SpeedStage,
    val geometry: SpeedGeometry,
)

/** Нижняя граница кегля: ниже 60sp цифра не опускается никогда (E02-REQ-19). */
const val SPEED_MIN_SP: Float = VeloType.SPEED_COMPACT_SP

/**
 * Правило ступени и подгонки.
 *
 * Порядок ровно такой, как в DESIGN.md («Подгонка скорости»): 148sp; ужимание по
 * ширине до 60sp; геометрия ступени B на 60sp. Обрезка, многоточие и перенос
 * запрещены (E02-REQ-23, 25, 157, 158) — поэтому результат несёт конкретный
 * кегль, а не флаг «не влезло».
 */
object SpeedStageRule {

    fun stage(resident: Resident): SpeedStage =
        if (resident.sizeClass == SizeClass.FullSize) SpeedStage.B else SpeedStage.A

    /**
     * @param availableWidthDp ширина, которую цифра делит с единицей.
     * @param measure ширина пары «цифра + отступ + единица» в dp для данных кеглей;
     *   в Compose это `TextMeasurer`, в тесте — линейная метрика.
     */
    fun plan(
        stage: SpeedStage,
        availableWidthDp: Float,
        measure: (valueSp: Float, unitSp: Float) -> Float,
    ): SpeedPlan {
        if (stage == SpeedStage.B) {
            return SpeedPlan(
                valueSp = SPEED_MIN_SP,
                unitSp = VeloType.SPEED_UNIT_COMPACT_SP,
                stage = SpeedStage.B,
                geometry = SpeedGeometry.B,
            )
        }

        val nominal = VeloType.SPEED_PRIMARY_SP
        val unit = VeloType.SPEED_UNIT_SP
        if (measure(nominal, unit) <= availableWidthDp) {
            return SpeedPlan(nominal, unit, SpeedStage.A, SpeedGeometry.A)
        }
        if (measure(SPEED_MIN_SP, unit) > availableWidthDp) {
            // Шире, чем помещается даже на 60sp: геометрия B, кегль остаётся 60sp.
            return SpeedPlan(SPEED_MIN_SP, VeloType.SPEED_UNIT_COMPACT_SP, SpeedStage.A, SpeedGeometry.B)
        }

        var fits = SPEED_MIN_SP
        var tooWide = nominal
        repeat(BISECTION_STEPS) {
            val middle = (fits + tooWide) / 2f
            if (measure(middle, unit) <= availableWidthDp) {
                fits = middle
            } else {
                tooWide = middle
            }
        }
        return SpeedPlan(
            valueSp = fits.coerceAtLeast(SPEED_MIN_SP),
            unitSp = unit,
            stage = SpeedStage.A,
            geometry = SpeedGeometry.A,
        )
    }

    fun bandHeightDp(geometry: SpeedGeometry): Int = when (geometry) {
        SpeedGeometry.A -> VeloDimens.SPEED_BAND_A_DP
        SpeedGeometry.B -> VeloDimens.SPEED_BAND_B_DP
    }

    private const val BISECTION_STEPS = 17
}
