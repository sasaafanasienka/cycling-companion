package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.MetricColumns
import com.velocompanion.companion.ride.RideCopy
import com.velocompanion.companion.ride.RideFormat
import com.velocompanion.companion.ride.RideMetrics
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens

/**
 * Строка метрик — штатный жилец центральной сцены (E02-REQ-76..82).
 *
 * Три равные колонки с 1dp разделителями: время, дистанция, средняя. Средняя —
 * производная от дистанции и времени, поэтому помечена как производная в
 * семантике, а не в UI (E02-REQ-81). При ширине ниже 340dp остаются две колонки,
 * и средняя уходит первой (E02-REQ-82).
 */
@Composable
fun MetricsRow(
    metrics: RideMetrics,
    columns: MetricColumns,
    stale: Boolean,
    modifier: Modifier = Modifier,
    highContrast: Boolean = false,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current

    val time = metrics.elapsedMillis?.let { RideFormat.elapsed(it) } ?: RideCopy.NO_DATA
    val distance = metrics.distanceMeters?.let { RideFormat.distance(it) } ?: RideCopy.NO_DATA
    val average = metrics.averageKmh?.let { RideFormat.average(it) } ?: RideCopy.NO_DATA

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VeloDimens.METRICS_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetricCell(
            label = RideCopy.LABEL_TIME,
            value = time,
            awaiting = metrics.elapsedMillis == null,
            stale = stale,
            modifier = Modifier.weight(1f),
        )
        MetricDivider(highContrast)
        MetricCell(
            label = RideCopy.LABEL_DISTANCE,
            value = distance,
            awaiting = metrics.distanceMeters == null,
            stale = stale,
            modifier = Modifier.weight(1f),
        )
        if (columns == MetricColumns.Three) {
            MetricDivider(highContrast)
            MetricCell(
                label = RideCopy.LABEL_AVERAGE,
                value = average,
                awaiting = metrics.averageKmh == null,
                stale = stale,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = RideCopy.TALKBACK_AVERAGE_DERIVED },
            )
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    awaiting: Boolean,
    stale: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    // Прочерк «—» никогда не получает stale-цвет или штриховку (E02-REQ-159,
    // 160): даже если сцена помечена stale, ожидающее значение остаётся
    // приглушённым и без декора. Цвет и штриховка — только у живого значения.
    val showStale = stale && !awaiting
    val valueColor = when {
        awaiting -> colors.textMuted
        showStale -> colors.stale
        else -> colors.text
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = label, style = type.metricLabel, color = colors.textSecondary)
        Spacer(Modifier.height(VeloDimens.SPACING_1_DP.dp))
        Text(
            text = value,
            style = type.metricValue,
            color = valueColor,
            maxLines = 1,
            modifier = if (showStale) {
                // Штриховка — часть строки значения, а не отдельный элемент:
                // метрики и их размеры не двигаются (E02-REQ-103, 107).
                Modifier.drawWithContent {
                    drawContent()
                    drawStaleHatch(colors.stale)
                }
            } else {
                Modifier
            },
        )
    }
}

@Composable
private fun MetricDivider(highContrast: Boolean) {
    val colors = LocalVeloColors.current
    val widthDp = if (highContrast) {
        VeloDimens.LINE_HIGH_CONTRAST_DP
    } else {
        VeloDimens.METRIC_DIVIDER_DP
    }
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(DIVIDER_HEIGHT_DP.dp)
            .background(colors.hairline),
    )
}

private const val DIVIDER_HEIGHT_DP = 40
