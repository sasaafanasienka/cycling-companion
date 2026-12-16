package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity

/**
 * Полоса плеера 328 × 56dp — отдельная полоса, а не жилец центральной сцены
 * (E02-REQ-49).
 *
 * Полоса, её материал и её место в раскладке — этой истории; трек, исполнитель и
 * play/pause приезжают из `E05` через [content]. Сцена при этом ничего не знает о
 * содержимом: она резервирует 56dp и зазор 12dp до карты и поднимает метрики на
 * 68dp, пока полоса видна (E02-REQ-50).
 *
 * `content` по умолчанию пуст: пока `E05` не пришла, включать полосу некому, а
 * проверочный прогон на эмуляторе показывает именно полосу без содержимого, а не
 * выдуманный трек.
 *
 * Материал тот же, что у карточки: `surface-over-map` α 0.92 (в высоком
 * контрасте 0.98, E02-REQ-129) и рамка 1dp (2dp в высоком контрасте) в
 * `hairline`. Тени нет — она у карточки существует потому, что та налезает
 * на карту и может оказаться над светлой подложкой; полоса живёт в своей осевой
 * линии, над картой не висит и тенью только шумела бы (DESIGN, `media-strip`).
 */
@Composable
fun MediaStripBand(
    modifier: Modifier = Modifier,
    highContrast: Boolean = false,
    content: @Composable () -> Unit = {},
) {
    val colors = LocalVeloColors.current
    val shape = RoundedCornerShape(VeloDimens.MEDIA_STRIP_CORNER_DP.dp)
    val scrim = VeloOpacity.cardScrim(highContrast)
    val borderDp = if (highContrast) VeloDimens.LINE_HIGH_CONTRAST_DP else VeloDimens.CARD_BORDER_DP

    Box(
        modifier = modifier.padding(bottom = VeloDimens.MEDIA_STRIP_GAP_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(VeloDimens.CARD_WIDTH_DP.dp)
                .fillMaxHeight()
                .background(
                    color = colors.surfaceOverMap.copy(alpha = scrim),
                    shape = shape,
                )
                .border(
                    width = borderDp.dp,
                    color = colors.hairline,
                    shape = shape,
                ),
        ) {
            content()
        }
    }
}
