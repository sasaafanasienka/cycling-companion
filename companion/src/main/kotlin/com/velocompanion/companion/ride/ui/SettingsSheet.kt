package com.velocompanion.companion.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.ride.LinkIndicator
import com.velocompanion.companion.ride.MapTone
import com.velocompanion.companion.ride.RideActions
import com.velocompanion.companion.ride.RideSettings
import com.velocompanion.companion.ride.RideSettingsCopy
import com.velocompanion.companion.ride.RideUiState
import com.velocompanion.companion.ride.StatusRailRules
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.LocalVeloTypography
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloOpacity
import kotlin.math.roundToInt

/**
 * Единственная шторка настроек экрана поездки (E02-REQ-112..125).
 *
 * Один уровень снизу: радиус верха 24dp, фон `surface`, скрим 55 % чёрным,
 * строки 56dp. Открывается только тапом по часам в статус-строке; закрывается
 * свайпом вниз или тапом по скриму (`onDismissRequest` Material3). Рядов ровно
 * пять: три настройки (карта, высокий контраст, яркость) и две строки только для
 * чтения (фильтр уведомлений и связь). Профиля экрана и переключателя профилей
 * нет и быть не может (E02-REQ-123).
 *
 * Фильтр и связь не кликабельны и не имеют переключателей: фильтр живёт на
 * `primary` (ADR-009), поэтому строка лишь показывает значение из `verdict`
 * последнего кадра и подсказку «меняется на основном телефоне»; связь — дубль
 * статус-строки для разбора (E02-REQ-124, 125).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideSettingsSheet(
    state: RideUiState,
    actions: RideActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVeloColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { actions.onCloseSettings?.invoke() },
        modifier = modifier,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.text,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim.copy(alpha = VeloOpacity.SETTINGS_SCRIM_ALPHA),
        shape = RoundedCornerShape(
            topStart = VeloDimens.SETTINGS_SHEET_RADIUS_DP.dp,
            topEnd = VeloDimens.SETTINGS_SHEET_RADIUS_DP.dp,
        ),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = VeloDimens.SPACING_2_DP.dp),
        ) {
            MapToneRow(
                selected = state.mapTone,
                onSelect = { actions.onMapToneSelected?.invoke(it) },
            )
            HighContrastRow(
                checked = state.highContrast,
                onCheckedChange = { actions.onHighContrastChange?.invoke(it) },
            )
            BrightnessRow(
                percent = state.brightnessPercent,
                onChange = { actions.onBrightnessChange?.invoke(it) },
            )
            FilterReadOnlyRow(verdict = state.filterVerdict)
            LinkReadOnlyRow(link = state.rail.link, frameAgeSeconds = state.frameAgeSeconds)
        }
    }
}

@Composable
private fun MapToneRow(
    selected: MapTone,
    onSelect: (MapTone) -> Unit,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(VeloDimens.SETTINGS_ROW_DP.dp)
            .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = RideSettingsCopy.MAP_TONE_LABEL,
            style = type.mapHint,
            color = colors.text,
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MapTone.entries.forEachIndexed { index, tone ->
                if (index > 0) Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
                val isSelected = tone == selected
                Box(
                    modifier = Modifier
                        .height(VeloDimens.ACTION_DP.dp)
                        .clip(RoundedCornerShape(VeloDimens.SPACING_2_DP.dp))
                        .background(if (isSelected) colors.accent else colors.surfaceSunken)
                        .border(
                            width = VeloDimens.CARD_BORDER_DP.dp,
                            color = if (isSelected) colors.accent else colors.hairline,
                            shape = RoundedCornerShape(VeloDimens.SPACING_2_DP.dp),
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(tone) },
                        )
                        .padding(horizontal = VeloDimens.SPACING_3_DP.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = RideSettingsCopy.mapToneLabel(tone),
                        style = type.status,
                        color = if (isSelected) colors.onAccent else colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HighContrastRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(VeloDimens.SETTINGS_ROW_DP.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = RideSettingsCopy.HIGH_CONTRAST_LABEL,
            style = type.mapHint,
            color = colors.text,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (checked) RideSettingsCopy.HIGH_CONTRAST_ON else RideSettingsCopy.HIGH_CONTRAST_OFF,
            style = type.status,
            color = colors.textSecondary,
        )
        Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
        SettingsSwitch(checked = checked)
    }
}

/** Визуальный переключатель; цель нажатия — вся строка 56dp, поэтому палец в перчатке не промахивается. */
@Composable
private fun SettingsSwitch(checked: Boolean) {
    val colors = LocalVeloColors.current
    val shape = RoundedCornerShape(SWITCH_HEIGHT_DP.dp / 2)
    Box(
        modifier = Modifier
            .size(width = SWITCH_WIDTH_DP.dp, height = SWITCH_HEIGHT_DP.dp)
            .clip(shape)
            .background(if (checked) colors.accent else colors.surfaceSunken)
            .border(
                width = VeloDimens.CARD_BORDER_DP.dp,
                color = if (checked) colors.accent else colors.hairline,
                shape = shape,
            ),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = if (checked) SWITCH_THUMB_TRAVEL_DP.dp else SWITCH_PAD_DP.dp)
                .size(SWITCH_THUMB_DP.dp)
                .clip(CircleShape)
                .background(if (checked) colors.onAccent else colors.textSecondary),
        )
    }
}

@Composable
private fun BrightnessRow(
    percent: Int,
    onChange: (Int) -> Unit,
) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(VeloDimens.SETTINGS_ROW_DP.dp)
            .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = RideSettingsCopy.BRIGHTNESS_LABEL,
            style = type.mapHint,
            color = colors.text,
        )
        Spacer(Modifier.width(VeloDimens.SPACING_3_DP.dp))
        Slider(
            value = RideSettings.sanitizeBrightness(percent).toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = RideSettings.BRIGHTNESS_MIN_PERCENT.toFloat()..RideSettings.BRIGHTNESS_MAX_PERCENT.toFloat(),
            steps = BRIGHTNESS_STEPS,
            modifier = Modifier
                .weight(1f)
                .height(VeloDimens.ACTION_DP.dp),
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.hairline,
                activeTickColor = colors.onAccent,
                inactiveTickColor = colors.textSecondary,
            ),
        )
        Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
        Text(
            text = RideSettingsCopy.brightnessLabel(percent),
            style = type.status,
            color = colors.text,
            textAlign = TextAlign.End,
            modifier = Modifier.width(BRIGHTNESS_LABEL_WIDTH_DP.dp),
        )
    }
}

@Composable
private fun FilterReadOnlyRow(verdict: Int?) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(VeloDimens.SETTINGS_ROW_DP.dp)
            .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = RideSettingsCopy.FILTER_LABEL,
            style = type.mapHint,
            color = colors.text,
        )
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = RideSettingsCopy.filterLabel(verdict),
                style = type.status,
                color = colors.text,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
            Text(
                text = RideSettingsCopy.FILTER_HINT,
                style = type.chip,
                color = colors.textSecondary,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun LinkReadOnlyRow(link: LinkIndicator, frameAgeSeconds: Long?) {
    val colors = LocalVeloColors.current
    val type = LocalVeloTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(VeloDimens.SETTINGS_ROW_DP.dp)
            .padding(horizontal = VeloDimens.SCREEN_EDGE_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = RideSettingsCopy.LINK_LABEL,
            style = type.mapHint,
            color = colors.text,
        )
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(VeloDimens.LINK_DOT_DP.dp)
                .clip(CircleShape)
                .background(Color(StatusRailRules.dotColor(link))),
        )
        Spacer(Modifier.width(VeloDimens.SPACING_2_DP.dp))
        Text(
            text = RideSettingsCopy.linkLine(link, frameAgeSeconds),
            style = type.status,
            color = colors.text,
            maxLines = 1,
            textAlign = TextAlign.End,
        )
    }
}

private const val BRIGHTNESS_STEPS = 15
private const val BRIGHTNESS_LABEL_WIDTH_DP = 44
private const val SWITCH_WIDTH_DP = 52
private const val SWITCH_HEIGHT_DP = 32
private const val SWITCH_THUMB_DP = 24
private const val SWITCH_PAD_DP = 4
private const val SWITCH_THUMB_TRAVEL_DP = 24
