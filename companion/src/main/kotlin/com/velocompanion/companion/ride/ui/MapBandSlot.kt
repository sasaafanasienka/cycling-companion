package com.velocompanion.companion.ride.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velocompanion.companion.ride.MapBand
import com.velocompanion.companion.ride.MapBandState
import com.velocompanion.companion.ride.MapStyle
import com.velocompanion.companion.ride.MapStyles
import com.velocompanion.companion.ride.MapTone
import com.velocompanion.companion.ride.MapToneRule
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloType

/**
 * Слот полосы карты: её место в раскладке, раствор, зарезервированные зоны и —
 * пока рендерера нет — честная заглушка.
 *
 * Слот, а не «заглушка»: `E03` ставит сюда рендерер, и полоса не переезжает —
 * меняется только содержимое состояния (E02-REQ-62, `E02-AS-3`). Заглушка —
 * приватная ветвь этого файла, чтобы никто не принял её за отдельный экран.
 *
 * Раствор: верхние 48dp уходят в `colors.background` градиентом, в высоком
 * контрасте 24dp (E02-REQ-59, 60). Раствор рисуется в обоих состояниях и поверх
 * кадра: разрыв связи его не гасит (E02-REQ-67).
 *
 * Заглушка: `surface-sunken`, диагональная штриховка на 4 % площади, «Нет карты»
 * 24sp и «Тетеринг на основном телефоне» 16sp вторичным (E02-REQ-62, 63).
 * Спиннера нет вовсе: в модели состояния нет «загружается» (E02-REQ-66).
 *
 * Тональность карты (E02-REQ-114..118) приходит сюда швом [MapStyle]: в `E02`
 * рендерера нет, поэтому стиль применяется к заглушке — тёмная тональность
 * оставляет `surface-sunken`, светлая берёт светлую подложку карты и тёмную
 * подпись. Смена тональности — `Crossfade` ровно на 240ms (0ms при reduce
 * motion); полоса, раствор, зоны и копия не меняются, карточка не
 * пересоздаётся. `E03` заменяет ветку заглушки рендерером, получая тот же шов.
 *
 * Зоны точки положения и атрибуции зарезервированы и посчитаны [MapBand]: текст
 * заглушки заканчивается выше круга радиусом 56dp, атрибуция отсчитывается от
 * верха навигационной полосы (E02-REQ-64, 65). Сами зоны пусты — точку и текст
 * атрибуции приносит `E03`.
 *
 * Три зоны помечены тегами (`map-band`, `map-puck-zone`, `map-attribution`),
 * потому что `E02-REQ-64/65` проверяются дампом границ: пустой `Box` без
 * семантики `uiautomator` не видит.
 */
@Composable
fun MapBandSlot(
    state: MapBandState,
    bandHeightDp: Int,
    highContrast: Boolean,
    tone: MapTone,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val geometry = MapBand.geometry(bandHeightDp, highContrast)

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .testTag(MAP_BAND_TAG),
    ) {
        val bandWidthDp = maxWidth.value
        val puck = MapBand.puckZone(bandWidthDp, bandHeightDp)
        val attribution = MapBand.attributionZone(bandWidthDp, bandHeightDp, navBarInset.value)

        // Подложка, штриховка и копия принадлежат заглушке и текущему стилю
        // карты: `E03` принесёт рендерер в ту же ветку шва. Кроссфейд замечает
        // только тональность внутри полосы; её высота, зоны и раствор не
        // пересчитываются (E02-REQ-117, 118).
        Crossfade(
            targetState = tone,
            animationSpec = tween(durationMillis = MapToneRule.crossfadeMillis(reduceMotion)),
            label = "map-tone",
            modifier = Modifier.matchParentSize(),
        ) { currentTone ->
            if (state.placeholder) {
                val style = MapStyles.forTone(currentTone)
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(style.placeholderFill)),
                    )
                    Hatch(
                        strokeDp = geometry.hatchStrokeDp,
                        stepDp = MapBand.hatchStepDp(geometry.hatchStrokeDp),
                    )
                    PlaceholderCopy(
                        state = state,
                        bandHeightDp = bandHeightDp,
                        style = style,
                    )
                }
            }
        }

        // Растворение кверху: красится в цвет фона, поэтому работает и на тёмной,
        // и на светлой карте. Рисуется до текста, чтобы он не выцветал.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(geometry.fadeHeightDp.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.background, Color.Transparent),
                    ),
                ),
        )

        // Зарезервированная зона точки положения: пустая, её заполнит E03.
        Box(
            modifier = Modifier
                .offset(x = puck.leftDp.dp, y = puck.topDp.dp)
                .size(width = puck.widthDp.dp, height = puck.heightDp.dp)
                .testTag(MAP_PUCK_ZONE_TAG),
        )

        // Зарезервированная зона атрибуции: правый нижний угол над жестовой
        // полосой, кегль `nav-attribution` 11sp/14dp. Текст приходит вместе с
        // картой в E03, поэтому зона держит размер, но не текст (E02-REQ-64).
        Box(
            modifier = Modifier
                .offset(x = attribution.leftDp.dp, y = attribution.topDp.dp)
                .size(width = attribution.widthDp.dp, height = attribution.heightDp.dp)
                .testTag(MAP_ATTRIBUTION_TAG),
        )
    }
}

/**
 * Текст заглушки в своей зоне над кругом точки.
 *
 * Высота блока считается от системного масштаба шрифта
 * ([MapBand.placeholderBlockDp]), а не от константы 56dp: при 1.3× блок — 70.4dp,
 * и жёсткий резерв завёл бы текст в зарезервированный круг (E02-REQ-65). Если
 * места меньше, чем нужно тексту, блок ужимается целиком
 * ([MapBand.placeholderScale]) — так же, как цифра скорости ужимается вместо
 * обрезки.
 */
@Composable
private fun BoxScope.PlaceholderCopy(
    state: MapBandState,
    bandHeightDp: Int,
    style: MapStyle,
) {
    val type = LocalVeloTypography.current
    val fontScale = LocalDensity.current.fontScale

    val nominalBlockDp = MapBand.placeholderBlockDp(fontScale)
    val scale = MapBand.placeholderScale(nominalBlockDp, bandHeightDp)
    val blockDp = nominalBlockDp * scale
    val topDp = MapBand.placeholderTextTopDp(bandHeightDp, blockDp)

    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(
                start = VeloDimens.SCREEN_EDGE_DP.dp,
                end = VeloDimens.SCREEN_EDGE_DP.dp,
                top = topDp.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = state.title,
            style = scaled(type.mapTitle, scale),
            color = Color(style.placeholderTitle),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(VeloDimens.SPACING_2_DP.dp))
        Text(
            text = state.hint,
            style = scaled(type.mapHint, scale),
            color = Color(style.placeholderHint),
            textAlign = TextAlign.Center,
        )
    }
}

/** Кегль и межстрочный интервал, ужатые одним множителем: блок ужимается целиком. */
private fun scaled(base: TextStyle, scale: Float): TextStyle =
    if (scale >= 1f) {
        base
    } else {
        base.copy(
            fontSize = (base.fontSize.value * scale).sp,
            lineHeight = (base.lineHeight.value * scale).sp,
        )
    }

/**
 * Штриховка 4 % площади: линия толщиной из токена через шаг, посчитанный от доли
 * площади, а не «на глаз». Шаг задаёт [MapBand.hatchStepDp], поэтому токен
 * управляет рисованием, и тест проверяет ту же арифметику: 1dp даёт ≈35.4dp по x,
 * 2dp в высоком контрасте — вдвое больше, и доля остаётся 4 % (E02-REQ-60, 63).
 *
 * `clipToBounds` обязателен: линия под 45° выходит за верхнюю границу полосы, и
 * её сглаженные концы рисовались бы над полосой пунктирной каймой ровно на 30 %.
 */
@Composable
private fun Hatch(strokeDp: Float, stepDp: Float) {
    val colors = LocalVeloColors.current
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val step = stepDp.dp.toPx()
        val stroke = strokeDp.dp.toPx()
        if (step <= 0f) return@Canvas
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(
                color = colors.hairline,
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = stroke,
            )
            x += step
        }
    }
}

/** Теги зон полосы для дампа границ на эмуляторе (E02-REQ-64, 65). */
internal const val MAP_BAND_TAG = "map-band"
internal const val MAP_PUCK_ZONE_TAG = "map-puck-zone"
internal const val MAP_ATTRIBUTION_TAG = "map-attribution"
