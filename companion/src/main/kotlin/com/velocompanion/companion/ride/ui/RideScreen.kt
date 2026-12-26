package com.velocompanion.companion.ride.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.velocompanion.companion.ride.BandLayout
import com.velocompanion.companion.ride.CardOverlap
import com.velocompanion.companion.ride.Resident
import com.velocompanion.companion.ride.RideActions
import com.velocompanion.companion.ride.RideCopy
import com.velocompanion.companion.ride.RideFormat
import com.velocompanion.companion.ride.RideUiState
import com.velocompanion.companion.ride.SpeedPlan
import com.velocompanion.companion.ride.SpeedStage
import com.velocompanion.companion.ride.SpeedStageRule
import com.velocompanion.companion.ride.SpeedValue
import com.velocompanion.companion.media.MediaMotion
import com.velocompanion.companion.media.MediaStripLayout
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloTimings
import com.velocompanion.companion.ui.theme.VeloType

/**
 * Экран поездки: четыре полосы сверху вниз — статус, скорость, центральная сцена,
 * карта (E02-REQ-01..06).
 *
 * Полосы не прокручиваются, не складываются и не перетаскиваются: в файле нет ни
 * одного контейнера прокрутки или жеста перетаскивания (E02-REQ-04). Раскладка
 * edge-to-edge: строка статуса начинается ниже системной, карта продолжается под
 * системной навигацией (E02-REQ-03), а поля экрана — 16dp (E02-REQ-05).
 *
 * Ширина экрана и ширина контента разведены: подгонка скорости меряется по
 * контенту (экран минус поля), а колонки метрик — по экрану, иначе эталон 360dp
 * теряет среднюю (E02-REQ-82).
 */
@Composable
fun RideScreen(
    state: RideUiState,
    actions: RideActions,
    modifier: Modifier = Modifier,
    cardContent: @Composable (Resident) -> Unit = { CenterCardStub(highContrast = state.highContrast) },
    onDrawn: () -> Unit = {},
    onOverlap: ((cardBottomDp: Int, navTopDp: Int, bandHeightDp: Int) -> Unit)? = null,
    /**
     * Рендерер карты E03 и её атрибуция. Слот полосы не меняет раскладку:
     * карта заполняет уже отведённые 30%, пока доступность `Ready`; иначе
     * остаётся заглушка E02. По умолчанию пусто — E02-предпросмотр без карты.
     */
    mapAttribution: String = "",
    mapAvailable: Boolean = false,
    mapContent: (@Composable () -> Unit)? = null,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    val density = LocalDensity.current
    val reduceMotion = rememberReduceMotion()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Every applied state that reaches composition is reported once after it is
    // applied, so a frame whose only changed value is hidden (e.g. metrics under
    // a full-size card) is still one drawn frame in the journal (E02-REQ-146).
    SideEffect { onDrawn() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // Теги зон (`map-band`, `map-puck-zone`, `map-attribution`) видны
            // `uiautomator` только с этим флагом: ими `E02-REQ-64/65` проверяются
            // дампом границ, а не скриншотом «на глаз». Экспериментальный API и
            // его opt-in живут в одном именованном модификаторе.
            .exposeTestTagsAsResourceIds()
            .background(colors.background),
    ) {
        val screenWidthDp = maxWidth.value
        val contentHeight = maxHeight - topInset
        val availableForSpeed = (maxWidth - (VeloDimens.SCREEN_EDGE_DP * 2).dp).value
        val measurer = rememberTextMeasurer()
        val plan = remember(state.stage, state.speed, availableForSpeed) {
            SpeedStageRule.plan(state.stage, availableForSpeed) { valueSp, unitSp ->
                measureSpeedWidth(
                    measurer = measurer,
                    speed = state.speed,
                    valueStyle = scaledTextStyle(type.speedPrimary, valueSp),
                    unitStyle = scaledTextStyle(
                        if (unitSp >= VeloType.SPEED_UNIT_SP) type.speedUnit else type.speedUnitCompact,
                        unitSp,
                    ),
                    density = density,
                )
            }
        }
        val bands = BandLayout.bands(
            contentHeightDp = contentHeight.value.toInt(),
            geometry = plan.geometry,
            railExpanded = state.rail.expanded,
            stripVisible = state.stripVisible,
            railRowCount = state.rail.rowCount,
            railHasDegradation = state.rail.showsDegradationRow,
        )
        // E05-REQ-102..104: one progress grows the strip band by 68dp while the
        // centre stage shrinks by the same amount, so the map never moves and
        // the metrics row lifts exactly 68dp with the stage. Zero under reduce
        // motion. The final geometry is unchanged from E02.
        val stripProgress by animateFloatAsState(
            targetValue = if (state.stripVisible) 1f else 0f,
            animationSpec = tween(
                durationMillis = MediaMotion.durationMs(
                    VeloTimings.MEDIA_STRIP_APPEAR_MS,
                    reduceMotion,
                ),
                easing = LinearEasing,
            ),
            label = "media-strip-band",
        )
        val stageNoStripDp = bands.stageDp + bands.stripDp
        val stripSlidePx = with(density) { VeloDimens.MEDIA_STRIP_GAP_DP.dp.toPx() }
        val stageTopDp = bands.railDp + bands.gapDp + bands.speedDp
        // Бюджет карточки — из одного правила `CardOverlap`: центр на 48dp ниже
        // центра экрана и высота не больше той, что оставляет предел
        // `floor(0.27 × band)` над зарезервированными зонами (E02-REQ-69, 71, 72).
        // Слоту он передаётся в координатах сцены: центр минус её верх, предел
        // высоты и низ карточки смещаются вместе.
        val cardBudget = CardOverlap
            .budget(
                contentHeightDp = contentHeight.value.toInt(),
                bandHeightDp = bands.mapDp,
                navBarInsetDp = navInset.value,
            )
            .let { budget -> budget.copy(centreDp = budget.centreDp - stageTopDp) }

        // Значения снимаются до входа в Column: DSL-маркер ColumnScope не даёт
        // читать `maxWidth` внешнего BoxWithConstraints изнутри.
        val speedStyle = speedDigitStyle(plan, type.speedPrimary, type.speedCompact, plan.stage)
        val unitStyle = if (plan.stage == SpeedStage.B) type.speedUnitCompact else type.speedUnit
        val railHeight = bands.railDp.dp
        val gapHeight = bands.gapDp.dp
        val speedHeight = bands.speedDp.dp
        val stageHeight = MediaStripLayout.stageHeightDp(stageNoStripDp, stripProgress).dp
        val stripHeight = MediaStripLayout.stripHeightDp(stripProgress).dp
        val mapHeight = bands.mapDp.dp
        val mapTopDp = contentHeight.value.toInt() - bands.mapDp
        val fontScale = density.fontScale

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset),
        ) {
            StatusRailBand(
                state = state.rail,
                actions = actions,
                highContrast = state.highContrast,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(railHeight),
            )
            Spacer(Modifier.height(gapHeight))
            SpeedBand(
                speed = state.speed,
                plan = plan,
                reduceMotion = reduceMotion,
                stale = state.stale,
                digitStyle = speedStyle,
                unitStyle = unitStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(speedHeight)
                    .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp),
            )
            CenterStageSlot(
                state = state,
                cardBudget = cardBudget,
                screenWidthDp = screenWidthDp,
                fontScale = fontScale,
                reduceMotion = reduceMotion,
                // Единственная точка, где вид жильца превращается в содержимое
                // карточки. Сегодня это каркас E02-AS-2 для любого вида; E04 и
                // E05 добавляют ветку здесь, а не в слоте (E02-REQ-54).
                cardContent = cardContent,
                onCardPlaced = { topDp, heightDp, riseDp ->
                    if (riseDp <= 0f) {
                        val cardBottom = stageTopDp + topDp + heightDp
                        onOverlap?.invoke(
                            kotlin.math.floor(cardBottom).toInt(),
                            mapTopDp,
                            bands.mapDp,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(stageHeight)
                    .zIndex(1f),
            )
            // Полоса плеера: 56dp и зазор 12dp уже вычтены из высоты сцены, а
            // содержимое приносит E05 через `MediaStripBand.content`
            // (E02-REQ-49, 50). E05-REQ-103: the band's height, opacity and
            // 8dp slide follow the same progress, so it appears and disappears
            // instead of cutting; the map stays put below it.
            if (state.stripVisible || stripProgress > 0f) {
                MediaStripBand(
                    highContrast = state.highContrast,
                    onClick = actions.onMediaStripTap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stripHeight)
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = stripProgress
                            translationY = (1f - stripProgress) * stripSlidePx
                        },
                ) {
                    state.mediaStrip?.let { strip ->
                        MediaStripContent(
                            strip = strip,
                            onCommand = { command -> actions.onMediaCommand?.invoke(command) },
                        )
                    }
                }
            }
            MapBandSlot(
                state = state.map,
                bandHeightDp = bands.mapDp,
                highContrast = state.highContrast,
                tone = state.mapTone,
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mapHeight),
                attribution = mapAttribution,
                showMap = mapAvailable,
                mapContent = mapContent,
                puck = state.mapPosition.puck,
                positionUpdated = state.mapPosition.positionUpdated,
            )
        }
        if (state.settingsVisible) {
            RideSettingsSheet(state = state, actions = actions)
        }
    }
}

/**
 * Кегль цифры из плана подгонки: базовый токен ступени, ужатый по ширине.
 * Трекинг масштабируется вместе с кеглем, чтобы шаг цифр не «плыл».
 */
private fun speedDigitStyle(
    plan: SpeedPlan,
    primary: TextStyle,
    compact: TextStyle,
    stage: SpeedStage,
): TextStyle = scaledTextStyle(if (stage == SpeedStage.B) compact else primary, plan.valueSp)

/**
 * Токен кегля, ужатый до нужного размера: трекинг масштабируется вместе с
 * кеглем, семейство и вес остаются токенными. Одна функция на измерение и на
 * отрисовку — иначе подгонка мерила бы один шрифт, а рисовала другой.
 */
private fun scaledTextStyle(base: TextStyle, sizeSp: Float): TextStyle {
    val tracking = base.letterSpacing.value * (sizeSp / base.fontSize.value)
    return base.copy(
        fontSize = sizeSp.sp,
        letterSpacing = tracking.sp,
    )
}

/**
 * Ширина пары «цифра + отступ + единица» в dp. Меряется теми же стилями, что и
 * рисуются (семейство, вес, `tnum`, трекинг), поэтому condensed-цифры дают ту же
 * ширину, что на экране, и подгонка не может разойтись с отрисовкой.
 */
private fun measureSpeedWidth(
    measurer: TextMeasurer,
    speed: SpeedValue,
    valueStyle: TextStyle,
    unitStyle: TextStyle,
    density: Density,
): Float {
    val digits = when (speed) {
        is SpeedValue.Digits -> RideFormat.speed(speed.kmh)
        SpeedValue.NoData -> RideCopy.NO_DATA
    }
    val valueWidth = measurer.measure(AnnotatedString(digits), style = valueStyle).size.width
    val unitWidth = measurer.measure(AnnotatedString(RideCopy.SPEED_UNIT), style = unitStyle).size.width
    val gap = with(density) { VeloDimens.SPACING_2_DP.dp.toPx() }
    return with(density) { (valueWidth + unitWidth + gap).toDp().value }
}
