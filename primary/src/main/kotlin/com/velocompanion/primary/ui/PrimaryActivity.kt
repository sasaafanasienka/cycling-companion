package com.velocompanion.primary.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.velocompanion.primary.R
import com.velocompanion.primary.app.PrimaryPairingGraph
import com.velocompanion.primary.onboarding.PermissionAskedStore
import com.velocompanion.primary.onboarding.PrimaryAction
import com.velocompanion.primary.onboarding.PrimaryButton
import com.velocompanion.primary.onboarding.PrimaryNotice
import com.velocompanion.primary.onboarding.PrimaryOnboardingInput
import com.velocompanion.primary.onboarding.PrimaryOnboardingState
import com.velocompanion.primary.onboarding.PrimaryStep
import com.velocompanion.primary.onboarding.PrimaryStepStatus
import com.velocompanion.primary.onboarding.PrimaryStepView
import com.velocompanion.primary.onboarding.PrimarySystemScreen
import com.velocompanion.primary.onboarding.primaryOnboarding
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.ui.theme.LocalVeloColors
import com.velocompanion.primary.ui.theme.VeloDimens
import com.velocompanion.primary.ui.theme.VelocompanionTheme
import kotlinx.coroutines.delay

/**
 * Онбординг `primary`: шесть шагов, крупный PIN с таймером (E01-REQ-70..81).
 *
 * Экран ничего не угадывает: шаг, кнопки и причины отказов приходят из
 * `onboarding/PrimaryOnboarding.kt`. Activity показывает системные диалоги по
 * нажатию и перечитывает состояние в `onResume`. Диалогов поверх экрана нет
 * (INV-5). Строки доступа к уведомлениям здесь нет: слушатель объявится вместе
 * с конвейером в E04 (решение 2026-12-13).
 *
 * Тема та же, что на руле и в экране поездки: [VelocompanionTheme], тёмная
 * палитра DESIGN.md — один продукт не может выглядеть как два.
 */
class PrimaryActivity : ComponentActivity() {

    private lateinit var graph: PrimaryPairingGraph
    private lateinit var askedStore: PermissionAskedStore

    private var missingPermissions by mutableStateOf(emptyList<String>())
    private var rationaleVisible by mutableStateOf(false)
    private var permissionsAsked by mutableStateOf(false)
    private var bluetoothStatus by mutableStateOf(BluetoothStatus.NO_ADAPTER)

    /** Системный диалог разрешений — единственный способ их выдать (E01-REQ-71). */
    private val permissionLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            askedStore.markAsked()
            refreshPlatform()
        }

    /** `ACTION_REQUEST_ENABLE`: райдер сам подтверждает включение адаптера. */
    private val bluetoothLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPlatform()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = PrimaryPairingGraph(this)
        askedStore = PermissionAskedStore(this)
        refreshPlatform()
        graph.start()
        setContent {
            VelocompanionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LocalVeloColors.current.background,
                ) {
                    val pairing by graph.coordinator.state.collectAsState()
                    val state = primaryOnboarding(
                        PrimaryOnboardingInput(
                            capabilities = graph.platformCapabilities,
                            missingPermissions = missingPermissions,
                            permissionsAsked = permissionsAsked,
                            rationaleVisible = rationaleVisible,
                            bluetooth = bluetoothStatus,
                            pairing = pairing,
                        ),
                    )
                    PrimaryOnboardingScreen(
                        state = state,
                        pairing = pairing,
                        remainingWindowMillis = { graph.remainingWindowMillis() },
                        onAction = ::perform,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Возврат из настроек — тот случай, когда разрешение включили руками
        // (E01-REQ-73): разрешения и адаптер читаются заново.
        if (::graph.isInitialized) refreshPlatform()
    }

    override fun onDestroy() {
        graph.stop()
        super.onDestroy()
    }

    private fun refreshPlatform() {
        graph.refresh()
        missingPermissions = graph.missingPermissions()
        rationaleVisible = missingPermissions.any { shouldShowRequestPermissionRationale(it) }
        permissionsAsked = askedStore.asked()
        bluetoothStatus = graph.bluetoothStatus()
    }

    /** Каждое действие модели — одно действие системы, и только по нажатию. */
    private fun perform(action: PrimaryAction) {
        when (action) {
            is PrimaryAction.RequestPermissions ->
                permissionLauncher.launch(action.permissions.toTypedArray())

            is PrimaryAction.OpenSystemScreen -> openSystemScreen(action.screen)

            PrimaryAction.StartWindow -> {
                graph.startPairing()
                refreshPlatform()
            }
        }
    }

    private fun openSystemScreen(screen: PrimarySystemScreen) {
        val intent = when (screen) {
            PrimarySystemScreen.AppSettings -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )

            PrimarySystemScreen.BluetoothSettings -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            PrimarySystemScreen.EnableBluetooth -> Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        }
        if (screen == PrimarySystemScreen.EnableBluetooth) {
            bluetoothLauncher.launch(intent)
        } else {
            // Экран мог не открыться на прошивке без нужного действия: состояние
            // на экране остаётся, падать не за что.
            runCatching { startActivity(intent) }
        }
    }
}

@Composable
private fun PrimaryOnboardingScreen(
    state: PrimaryOnboardingState,
    pairing: PairingState,
    remainingWindowMillis: () -> Long,
    onAction: (PrimaryAction) -> Unit,
) {
    val colors = LocalVeloColors.current

    // Таймер окна живёт здесь: он же решает, показывать PIN или «окно истекло».
    var remaining by remember(pairing) {
        mutableLongStateOf(if (pairing is PairingState.WindowOpen) remainingWindowMillis() else 0L)
    }
    LaunchedEffect(pairing) {
        while (pairing is PairingState.WindowOpen && remaining > 0L) {
            delay(TIMER_TICK_MILLIS)
            remaining = remainingWindowMillis()
        }
    }
    val windowExpired = pairing is PairingState.WindowOpen && remaining <= 0L

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Edge-to-edge на новых API: инсеты снаружи прокрутки, иначе при
            // скролле заголовок уезжает под часы.
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(VeloDimens.SCREEN_EDGE_DP.dp),
        verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_3_DP.dp),
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.onboarding_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )

        when (state) {
            is PrimaryOnboardingState.Unsupported -> Text(
                text = stringResource(R.string.unsupported_device),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.danger,
            )

            is PrimaryOnboardingState.Ready -> {
                StepsSection(state.steps)
                // Одна причина на состояние: строка шага. Кнопка ниже уточняет
                // только свой отказ, если он у неё есть (E01-REQ-78).
                val notice = if (windowExpired) PrimaryNotice.WindowExpired else state.notice
                Text(
                    text = noticeText(notice),
                    style = MaterialTheme.typography.bodyLarge,
                    color = noticeColor(notice),
                )
                if (pairing is PairingState.WindowOpen && !windowExpired) {
                    WindowSection(pairing, remaining)
                }
                state.buttons.forEach { button -> ActionButton(button, onAction) }
            }
        }
    }
}

/** Крупный PIN и таймер: райдер должен успеть прочитать и ввести (E01-REQ-43, E01-REQ-44). */
@Composable
private fun WindowSection(pairing: PairingState.WindowOpen, remainingMillis: Long) {
    val colors = LocalVeloColors.current
    Text(
        text = stringResource(R.string.pairing_pin_label),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
    )
    Text(
        text = pairing.pin,
        style = MaterialTheme.typography.displayLarge,
        color = colors.accent,
    )
    Text(
        text = stringResource(R.string.window_remaining, formatRemaining(remainingMillis)),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.text,
    )
}

/** Список шагов с номерами: райдер видит, где он и что дальше. */
@Composable
private fun StepsSection(steps: List<PrimaryStepView>) {
    val colors = LocalVeloColors.current
    steps.forEach { view ->
        Row(horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp)) {
            Text(
                text = "${view.step.number}.",
                style = MaterialTheme.typography.bodyMedium,
                color = stepColor(view.status),
            )
            Text(
                text = stringResource(stepTitle(view.step)),
                style = MaterialTheme.typography.bodyMedium,
                color = stepColor(view.status),
            )
            Text(
                text = stringResource(stepStatusText(view.status)),
                style = MaterialTheme.typography.bodySmall,
                color = if (view.status == PrimaryStepStatus.Current) colors.accent else colors.textMuted,
            )
        }
    }
}

/** Кнопка и, если она выключена, причина рядом с ней (E01-REQ-78). */
@Composable
private fun ActionButton(button: PrimaryButton, onAction: (PrimaryAction) -> Unit) {
    val colors = LocalVeloColors.current
    val minHeight = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp)

    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp)) {
        if (button.primary) {
            Button(
                onClick = { onAction(button.action) },
                enabled = button.enabled,
                modifier = minHeight,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                    disabledContainerColor = colors.surfaceSunken,
                    disabledContentColor = colors.textMuted,
                ),
            ) {
                Text(text = stringResource(actionLabel(button.action)))
            }
        } else {
            OutlinedButton(
                onClick = { onAction(button.action) },
                enabled = button.enabled,
                modifier = minHeight,
                border = BorderStroke(
                    VeloDimens.CARD_BORDER_DP.dp,
                    if (button.enabled) colors.hairline else colors.surfaceSunken,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.text,
                    disabledContentColor = colors.textMuted,
                ),
            ) {
                Text(text = stringResource(actionLabel(button.action)))
            }
        }
    }
}

/** Главное действие шага акцентное, остальное — контурное (DESIGN.md). */
@Composable
private fun stepColor(status: PrimaryStepStatus): Color {
    val colors = LocalVeloColors.current
    return when (status) {
        PrimaryStepStatus.Done -> colors.textSecondary
        PrimaryStepStatus.Current -> colors.text
        PrimaryStepStatus.Pending -> colors.textMuted
    }
}

@Composable
private fun noticeColor(notice: PrimaryNotice): Color {
    val colors = LocalVeloColors.current
    val isProblem = when (notice) {
        PrimaryNotice.PermissionDeniedForGood,
        PrimaryNotice.WindowExpired,
        PrimaryNotice.PairAgain,
        PrimaryNotice.ForeignPeer,
        -> true

        is PrimaryNotice.WindowClosed -> true
        else -> false
    }
    return if (isProblem) colors.danger else colors.text
}

private fun stepTitle(step: PrimaryStep): Int = when (step) {
    PrimaryStep.Permissions -> R.string.step_permissions
    PrimaryStep.Bluetooth -> R.string.step_bluetooth
    PrimaryStep.OpenWindow -> R.string.step_open_window
    PrimaryStep.SystemPairing -> R.string.step_system_pairing
    PrimaryStep.EnterPinOnCompanion -> R.string.step_enter_pin
    PrimaryStep.Paired -> R.string.step_paired
}

private fun stepStatusText(status: PrimaryStepStatus): Int = when (status) {
    PrimaryStepStatus.Done -> R.string.step_status_done
    PrimaryStepStatus.Current -> R.string.step_status_current
    PrimaryStepStatus.Pending -> R.string.step_status_pending
}

@Composable
private fun noticeText(notice: PrimaryNotice): String = when (notice) {
    PrimaryNotice.PermissionMissing -> stringResource(R.string.notice_permission_missing)
    PrimaryNotice.PermissionDeniedForGood -> stringResource(R.string.notice_permission_denied_for_good)
    PrimaryNotice.BluetoothOff -> stringResource(R.string.notice_bluetooth_off)
    PrimaryNotice.NoBluetoothAdapter -> stringResource(R.string.notice_no_adapter)
    PrimaryNotice.WindowNotOpen -> stringResource(R.string.notice_window_not_open)
    PrimaryNotice.WindowExpired -> stringResource(R.string.notice_window_expired)
    is PrimaryNotice.WindowClosed -> stringResource(R.string.notice_window_closed, notice.failures)
    PrimaryNotice.SystemPairingHint -> stringResource(R.string.notice_system_pairing)
    PrimaryNotice.EnterPinOnCompanion -> stringResource(R.string.notice_enter_pin)
    PrimaryNotice.PairAgain -> stringResource(R.string.notice_pair_again)
    PrimaryNotice.ForeignPeer -> stringResource(R.string.notice_foreign_peer)
    PrimaryNotice.Paired -> stringResource(R.string.notice_paired)
}

private fun actionLabel(action: PrimaryAction): Int = when (action) {
    is PrimaryAction.RequestPermissions -> R.string.action_request_permissions
    is PrimaryAction.OpenSystemScreen -> when (action.screen) {
        PrimarySystemScreen.AppSettings -> R.string.action_open_app_settings
        PrimarySystemScreen.BluetoothSettings -> R.string.action_open_bluetooth_settings
        PrimarySystemScreen.EnableBluetooth -> R.string.action_enable_bluetooth
    }

    PrimaryAction.StartWindow -> R.string.action_start_window
}

private fun formatRemaining(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return if (seconds < 10L) "$minutes:0$seconds" else "$minutes:$seconds"
}

/** Тик таймера окна: раз в секунду, чтобы цифры не дёргались. */
private const val TIMER_TICK_MILLIS: Long = 1_000L
