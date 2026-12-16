package com.velocompanion.companion.ride.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.CardOverlap
import com.velocompanion.companion.ride.MetricColumns
import com.velocompanion.companion.ride.Resident
import com.velocompanion.companion.ride.RideUiState
import com.velocompanion.companion.ride.StageContent
import com.velocompanion.companion.ride.StagePhase
import com.velocompanion.companion.ride.StagePresentation
import com.velocompanion.companion.ride.StageSlotRule
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import kotlin.math.floor

/**
 * Центральная сцена — слот с одним жильцом (INV-18, E02-REQ-27, 37).
 *
 * Рисуется от [StagePhase], а не от флагов: пока идёт выход, виден проигравший и
 * он гаснет свои 180ms (120ms у звонка); после выхода входит победитель за
 * 120ms с подъёмом 8dp. Поэтому смена жильца — это последовательный кроссфейд
 * 180 + 120ms, а не мгновенная подмена: сцена ни одного кадра не остаётся без
 * жильца (E02-REQ-33, 34, 37).
 *
 * Метрики стоят внизу сцены, в 12dp над полосой карты. Карточка центрируется на
 * 48dp ниже центра экрана, а её высота ограничена бюджетом `CardPlacement`:
 * центр и предел приходят сюда готовыми числами, слот не пересчитывает проценты
 * (E02-REQ-69, 74).
 *
 * Слот владеет размером, входом, выходом и возвратом, но не содержимым карточки:
 * его приносит вид через [cardContent], поэтому `E04` и `E05` добавляют карточку,
 * не трогая ни эту функцию, ни геометрию (E02-REQ-47, 48, 54). По умолчанию
 * рисуется каркас `E02-AS-2`, чтобы слот оставался проверяемым сам по себе.
 */
@Composable
fun CenterStageSlot(
    state: RideUiState,
    cardBudget: CardOverlap.CardBudget,
    screenWidthDp: Float,
    fontScale: Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    cardContent: @Composable (Resident) -> Unit = { CenterCardStub(highContrast = state.highContrast) },
    onCardPlaced: ((topDp: Float, heightDp: Float, riseDp: Float) -> Unit)? = null,
) {
    val phase = state.phase
    val progress = remember { Animatable(1f) }

    LaunchedEffect(phase) {
        when (phase) {
            is StagePhase.Exiting -> {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) 0 else StagePresentation.exitMillis(phase),
                        easing = LinearEasing,
                    ),
                )
            }

            is StagePhase.Entering -> {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) 0 else StagePresentation.enterMillis(phase),
                        easing = LinearEasing,
                    ),
                )
            }

            is StagePhase.Steady -> progress.snapTo(1f)
        }
    }

    val painted = StagePresentation.painted(phase, progress.value)

    Box(modifier = modifier.alpha(painted.alpha)) {
        when (StageSlotRule.content(painted.resident)) {
            StageContent.Metrics -> MetricsRow(
                metrics = state.metrics,
                columns = MetricColumns.forWidth(screenWidthDp, fontScale),
                stale = state.stale,
                highContrast = state.highContrast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp)
                    .padding(bottom = VeloDimens.METRICS_GAP_ABOVE_MAP_DP.dp),
            )

            // Размещение и подъём — забота слота, содержимое — забота вида:
            // слот держит центр и бюджет высоты, поэтому длинный текст не может
            // ни сдвинуть карточку, ни растянуть её в зону точки (E02-REQ-74).
            StageContent.Card -> ClampedCard(
                budget = cardBudget,
                riseDp = painted.riseDp,
                onPlaced = onCardPlaced,
            ) {
                cardContent(painted.resident)
            }
        }
    }
}

/**
 * Карточка центральной сцены в рамках бюджета налезания.
 *
 * Центр карточки прибит к `budget.centreDp`, а высота измеряется под потолком
 * `budget.maxHeightDp`; поэтому карточка симметрично растёт вокруг центра, пока не
 * упрётся в предел, и дальше не растёт — лишнее содержимое обрезается
 * `clipToBounds` внутри её полосы, а не рисуется поверх точки положения
 * (E02-REQ-69, 74; INV-19).
 *
 * Вход карточки — подъём 8dp снизу вверх (E02-REQ-34), и он мог бы увести
 * прижатую карточку глубже предела на первых кадрах. Поэтому верх нарисованной
 * карточки считается по [CardOverlap.drawnTopDp]: место плюс подъём, но не ниже
 * «предел минус высота». Карточка с запасом поднимается как обычно, прижатая —
 * только проявляется, и низ не выходит за предел ни на одном кадре
 * (E02-REQ-69, 73).
 *
 * Своя `Layout`, а не `align + offset`: чтобы центр остался на месте, верх нужно
 * сдвинуть на половину **измеренной** высоты, а её до измерения не знает никто.
 * `testTag` тут же, потому что `E02-REQ-69..74` проверяются дампом границ — это
 * единственный узел, чьи границы и есть нарисованная карточка.
 *
 * **Сцена — слот, а не клип.** Карточка выше полосы сцены и выходит верхом в
 * свободную нижнюю часть полосы скорости: по DESIGN.md её центр на 48dp ниже
 * центра экрана, а высота до 360dp, и 242dp сцены её не вмещают. Клип срезал бы
 * верх карточки (то есть её содержимое), поэтому выбран не он, а явная свободная
 * зона: цифра скорости прижата к низу своей полосы, а самая высокая карточка
 * начинается на 139dp ниже неё на эталоне и не ближе чем на 69dp в худшем
 * состоянии (640dp с развёрнутой строкой). Это проверяется тестом
 * `the tallest card starts below the speed band content in every state`.
 */
@Composable
private fun ClampedCard(
    budget: CardOverlap.CardBudget,
    riseDp: Float,
    onPlaced: ((topDp: Float, heightDp: Float, riseDp: Float) -> Unit)?,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(
                modifier = Modifier
                    .clipToBounds()
                    .testTag(CARD_TAG),
            ) {
                content()
            }
        },
    ) { measurables, constraints ->
        val density = this.density
        // Бюджет высоты — целыми пикселями вниз и с пикселем запаса: иначе
        // округление при постановке полос карты, которые ставятся целыми
        // пикселями от верха контента, сдвинуло бы низ карточки глубже предела
        // (E02-REQ-69, 70). Запас — свойство отрисовки, а не второй предел: сам
        // предел живёт только в `CardOverlap`.
        val widthPx = VeloDimens.CARD_WIDTH_DP.dp.toPx().toInt().coerceAtMost(constraints.maxWidth)
        val heightBudgetPx = (budget.maxHeightDp.dp.toPx().toInt() - PIXEL_GUARD).coerceAtLeast(0)
        val card = measurables.first().measure(
            Constraints(
                minWidth = 0,
                maxWidth = widthPx,
                minHeight = 0,
                maxHeight = heightBudgetPx,
            ),
        )
        // Верх — по тому же правилу, что проверяет
        // `CardOverlap.drawnTopDp`: измеренная высота переводится в dp, правило
        // возвращает верх, пиксель берётся вниз. Поэтому низ нарисованной
        // карточки на кадре входа не может оказаться глубже предела — это
        // арифметика одного правила, а не совпадение.
        val cardHeightDp = card.height / density
        val topDp = CardOverlap.drawnTopDp(budget, cardHeightDp, riseDp)
        onPlaced?.invoke(topDp, cardHeightDp, riseDp)
        val yPx = floor(topDp * density).toInt()
        layout(constraints.maxWidth, constraints.maxHeight) {
            card.place(
                x = (constraints.maxWidth - card.width) / 2,
                y = yPx,
            )
        }
    }
}

/**
 * Каркас полноразмерной карточки — только для проверки слота (E02-AS-2): 328dp,
 * радиус 28dp, `surface-over-map` α 0.92 (в высоком контрасте 0.98, E02-REQ-129),
 * рамка 1dp (2dp в высоком контрасте) hairline, тень 0 8dp 24dp 45 % чёрного
 * (E02-REQ-38..43).
 *
 * Содержимое карточек приходит в `E04` и `E05` через тот же запрос жильца; здесь
 * карточка пустая намеренно — она доказывает геометрию и материал, а не текст,
 * которого в этой истории нет. Вход и подъём ведёт сцена, поэтому у карточки нет
 * своей анимации: одно движение, один набор чисел.
 *
 * @param lines высота задаётся содержимым: столько строк-заполнителей рисует
 *   каркас. Ноль — сегодняшняя пустая карточка 196dp. Заполнитель существует
 *   ровно для одного: `E02-REQ-74` — «текст растёт, карточка нет» — доказывается
 *   только карточкой, которой есть куда расти; строки рисуются кеглем темы и
 *   обрезаются по высоте карточки, а сам текст карточки, его отправитель, иконка
 *   и мета остаются за `E04`.
 */
@Composable
fun CenterCardStub(
    modifier: Modifier = Modifier,
    lines: Int = 0,
    highContrast: Boolean = false,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val shape = RoundedCornerShape(VeloDimens.CARD_CORNER_DP.dp)
    val scrim = VeloOpacity.cardScrim(highContrast)
    val borderDp = if (highContrast) VeloDimens.LINE_HIGH_CONTRAST_DP else VeloDimens.CARD_BORDER_DP

    Box(
        modifier = modifier
            .width(VeloDimens.CARD_WIDTH_DP.dp)
            .then(
                if (lines > 0) {
                    Modifier
                } else {
                    Modifier.height(VeloDimens.CARD_STUB_HEIGHT_DP.dp)
                },
            )
            .shadow(
                elevation = VeloDimens.CARD_SHADOW_ELEVATION_DP.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
                spotColor = Color.Black.copy(alpha = VeloOpacity.CARD_SHADOW_ALPHA),
            )
            .background(
                color = colors.surfaceOverMap.copy(alpha = scrim),
                shape = shape,
            )
            .border(
                width = borderDp.dp,
                color = colors.hairline,
                shape = shape,
            )
            .padding(VeloDimens.CARD_PAD_DP.dp)
            .semantics { contentDescription = CARD_STUB_DESCRIPTION },
    ) {
        if (lines > 0) {
            // Тело каркаса — отдельные однострочные строки, а не один абзац:
            // абзац сам обрезается по целым строкам и потому останавливается
            // чуть выше бюджета, а нам нужен текст, который честно не влезает.
            // Тогда высоту карточки задаёт предел налезания, а лишние строки
            // обрезаются по её площади (E02-REQ-74).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                Column {
                    repeat(lines) { index ->
                        Text(
                            text = SCAFFOLD_ROWS[index % SCAFFOLD_ROWS.size],
                            style = type.metricValue,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private const val CARD_STUB_DESCRIPTION = "Тестовая карточка центральной сцены"

/** Пиксельный запас отрисовки: низ карточки не может оказаться глубже dp-предела. */
private const val PIXEL_GUARD = 1

/** Тег карточки для дампа границ: `E02-REQ-69..74` проверяются её прямоугольником. */
internal const val CARD_TAG = "stage-card"

/**
 * Строки-заполнители каркаса, а не микрокопия продукта: контракт текста карточки
 * (отправитель, 4 строки, мета) — `E04`. Здесь важно только одно — строк больше,
 * чем помещается в предел налезания, поэтому карточка упирается в предел, а не
 * подстраивается под текст.
 */
private val SCAFFOLD_ROWS: List<String> = listOf(
    "Каркас E02-AS-2: текст",
    "растёт, а карточка — нет.",
    "Строк больше, чем влезает",
    "в предел налезания, и",
    "карточка обрезает лишнее,",
    "а не растягивается вниз.",
)
