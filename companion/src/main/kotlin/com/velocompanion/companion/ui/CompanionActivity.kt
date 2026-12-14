package com.velocompanion.companion.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.R
import com.velocompanion.companion.app.CompanionPairingGraph
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.link.BondRequestResult
import com.velocompanion.companion.link.CompanionBondState
import com.velocompanion.companion.onboarding.BlockReason
import com.velocompanion.companion.onboarding.BondStage
import com.velocompanion.companion.onboarding.CompanionAction
import com.velocompanion.companion.onboarding.CompanionNotice
import com.velocompanion.companion.onboarding.CompanionOnboardingInput
import com.velocompanion.companion.onboarding.CompanionOnboardingState
import com.velocompanion.companion.onboarding.CompanionStep
import com.velocompanion.companion.onboarding.OnboardingButton
import com.velocompanion.companion.onboarding.OnboardingDemo
import com.velocompanion.companion.onboarding.PermissionAskedStore
import com.velocompanion.companion.onboarding.StepStatus
import com.velocompanion.companion.onboarding.StepView
import com.velocompanion.companion.onboarding.SystemScreen
import com.velocompanion.companion.onboarding.companionOnboarding
import com.velocompanion.companion.pairing.PinSubmitResult
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.ride.RideSourceProvider
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VelocompanionTheme

/**
 * Онбординг `companion`: шесть шагов сопряжения, каждый с работающей кнопкой
 * (E01-REQ-70..81).
 *
 * Экран ничего не угадывает: шаг, кнопки, причины отказов и исход PIN приходят
 * из `onboarding/CompanionOnboarding.kt`, а Activity только показывает системные
 * диалоги по нажатию (`registerForActivityResult`) и перечитывает состояние в
 * `onResume` (E01-REQ-73). Диалогов поверх экрана нет (INV-5, E01-REQ-77), а
 * экран поездки остаётся одной кнопкой (E01-REQ-76).
 *
 * Темы две быть не может: экран живёт в [VelocompanionTheme], той же тёмной
 * палитре, что и экран поездки (DESIGN.md), иначе продукт выглядел бы как два.
 */
class CompanionActivity : ComponentActivity() {

    private lateinit var graph: CompanionPairingGraph
    private lateinit var askedStore: PermissionAskedStore

    private var missingPermissions by mutableStateOf(emptyList<String>())
    private var rationaleVisible by mutableStateOf(false)
    private var permissionsAsked by mutableStateOf(false)
    private var bluetoothStatus by mutableStateOf(BluetoothStatus.NO_ADAPTER)
    private var pinInput by mutableStateOf("")
    private var pinResult by mutableStateOf<PinSubmitResult?>(null)
    private var bondResult by mutableStateOf<BondRequestResult?>(null)

    /**
     * Системный диалог разрешений — единственный способ их выдать (E01-REQ-70).
     *
     * Результат не решает судьбу экрана: он только отмечает, что диалог был, и
     * перечитывает состояние. Отказ остаётся строкой с причиной и действием.
     */
    private val permissionLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            askedStore.markAsked()
            refreshPlatform()
        }

    /** `ACTION_REQUEST_ENABLE`: райдер сам подтверждает включение адаптера. */
    private val enableBluetoothLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPlatform()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = CompanionPairingGraph(this)
        askedStore = PermissionAskedStore(this)
        // Debug-сценарий приходит из `am start --es demo <name>`: он же задаёт
        // текст в поле PIN, чтобы скриншот показывал введённые цифры.
        intent.getStringExtra(EXTRA_DEMO)?.let { name ->
            pinInput = OnboardingDemo.scenario(name)?.pinInput.orEmpty()
        }
        refreshPlatform()
        graph.start()
        setContent {
            VelocompanionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LocalVeloColors.current.background,
                ) {
                    val pairing by graph.client.state.collectAsState()
                    val bond by graph.bond.collectAsState()
                    val peer by graph.peerAddress.collectAsState()
                    val stage by graph.linkStage.collectAsState()
                    val refusal by graph.linkRefusal.collectAsState()
                    // Debug-сценарий: на эмуляторе нет BLE, и состояния PIN
                    // иначе не увидеть. В release сценария не существует.
                    val demo = remember { intent.getStringExtra(EXTRA_DEMO)?.let(OnboardingDemo::scenario) }
                    val state = demo?.state ?: companionOnboarding(
                        CompanionOnboardingInput(
                            capabilities = graph.platformCapabilities,
                            missingPermissions = missingPermissions,
                            permissionsAsked = permissionsAsked,
                            rationaleVisible = rationaleVisible,
                            bluetooth = bluetoothStatus,
                            peerAddress = peer,
                            searching = stage is LinkState.Connecting,
                            bond = bondStage(bond),
                            pairing = pairing,
                            pinResult = pinResult,
                            scanFailed = refusal != null,
                        ),
                    )
                    OnboardingScreen(
                        state = state,
                        pin = pinInput,
                        onPinChange = { value -> pinInput = value.filter { it.isDigit() }.take(PIN_DIGITS) },
                        bondResult = bondResult,
                        onAction = ::perform,
                        onOpenRide = if (RideSourceProvider.isAvailable) {
                            { openRide() }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Возврат из системных настроек — тот случай, когда разрешение могли
        // включить руками (E01-REQ-73): состояние пересчитывается здесь.
        if (::graph.isInitialized) refreshPlatform()
    }

    /**
     * Экран поездки — вторая поверхность оболочки (E02). Сопряжение не
     * заменяется и не перестраивается: кнопка только открывает её.
     */
    private fun openRide() {
        startActivity(Intent(this, RideActivity::class.java))
    }

    private fun refreshPlatform() {
        graph.refresh()
        missingPermissions = graph.missingPermissions()
        rationaleVisible = missingPermissions.any { shouldShowRequestPermissionRationale(it) }
        permissionsAsked = askedStore.asked()
        bluetoothStatus = graph.bluetoothStatus()
    }

    /** Каждое действие модели — одно действие системы, и только по нажатию. */
    private fun perform(action: CompanionAction) {
        when (action) {
            is CompanionAction.RequestPermissions ->
                permissionLauncher.launch(action.permissions.toTypedArray())

            is CompanionAction.OpenSystemScreen -> openSystemScreen(action.screen)

            is CompanionAction.PairPhones -> {
                val result = graph.requestBond()
                bondResult = if (result is BondRequestResult.Requested) null else result
            }

            CompanionAction.FindPhone -> {
                pinResult = null
                bondResult = null
                graph.rescan()
                refreshPlatform()
            }

            CompanionAction.SubmitPin -> {
                val result = graph.submitPin(pinInput)
                pinResult = result
                if (result == PinSubmitResult.Sent) pinInput = ""
            }
        }
    }

    private fun openSystemScreen(screen: SystemScreen) {
        val intent = when (screen) {
            SystemScreen.AppSettings -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )

            SystemScreen.BluetoothSettings -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemScreen.EnableBluetooth -> Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        }
        if (screen == SystemScreen.EnableBluetooth) {
            enableBluetoothLauncher.launch(intent)
        } else {
            // Системного экрана может не быть на прошивке без Bluetooth: это не
            // повод падать, состояние на экране остаётся.
            runCatching { startActivity(intent) }
        }
    }

    private fun bondStage(state: CompanionBondState): BondStage = when (state) {
        CompanionBondState.Unknown -> BondStage.Unknown
        CompanionBondState.Bonding -> BondStage.Bonding
        CompanionBondState.Bonded -> BondStage.Bonded
        is CompanionBondState.Required -> BondStage.Required
    }

    private companion object {
        /** Имя debug-сценария: `am start ... --es demo pin`. */
        const val EXTRA_DEMO: String = "demo"

        /** Шесть цифр PIN (E01-REQ-43). */
        const val PIN_DIGITS: Int = 6
    }
}

@Composable
private fun OnboardingScreen(
    state: CompanionOnboardingState,
    pin: String,
    onPinChange: (String) -> Unit,
    bondResult: BondRequestResult?,
    onAction: (CompanionAction) -> Unit,
    onOpenRide: (() -> Unit)?,
) {
    val colors = LocalVeloColors.current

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
            is CompanionOnboardingState.Unsupported -> Text(
                text = stringResource(R.string.unsupported_device),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.danger,
            )

            is CompanionOnboardingState.Ready -> {
                StepsSection(state.steps)
                // Одна причина на состояние: строка шага. Кнопка ниже уточняет
                // только свой отказ, если он у неё есть (E01-REQ-78).
                Text(
                    text = noticeText(state.notice),
                    style = MaterialTheme.typography.bodyLarge,
                    color = noticeColor(state.notice),
                )
                if (state.current == CompanionStep.EnterPin) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = onPinChange,
                        label = { Text(stringResource(R.string.pairing_pin_field)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.hairline,
                            focusedLabelColor = colors.accent,
                            unfocusedLabelColor = colors.textSecondary,
                            cursorColor = colors.accent,
                        ),
                    )
                }
                state.buttons.forEach { button -> ActionButton(button, onAction) }
                state.pinResult?.let { result -> PinResultLine(result) }
            }
        }

        // Исход нажатия «Сопрячь телефоны»: единственная строка про эту кнопку.
        bondResult?.let { result ->
            Text(
                text = stringResource(bondResultText(result)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.danger,
            )
        }
        onOpenRide?.let { openRide ->
            Spacer(Modifier.height(VeloDimens.SPACING_2_DP.dp))
            OutlinedButton(
                onClick = openRide,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp),
                border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
            ) {
                Text(text = stringResource(R.string.ride_open))
            }
        }
    }
}

/** Список шагов с номерами: райдер видит, где он и что дальше (E01-REQ-80). */
@Composable
private fun StepsSection(steps: List<StepView>) {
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
                color = if (view.status == StepStatus.Current) colors.accent else colors.textMuted,
            )
        }
    }
}

/** Кнопка и, если она выключена, причина рядом с ней (E01-REQ-78). */
@Composable
private fun ActionButton(button: OnboardingButton, onAction: (CompanionAction) -> Unit) {
    val colors = LocalVeloColors.current
    val minHeight = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp)

    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp)) {
        if (isPrimaryAction(button.action)) {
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
        button.disabledReason?.let { reason ->
            Text(
                text = stringResource(blockReasonText(reason)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun PinResultLine(result: PinSubmitResult) {
    val colors = LocalVeloColors.current
    Text(
        text = stringResource(pinResultText(result)),
        style = MaterialTheme.typography.bodyMedium,
        color = if (result == PinSubmitResult.Sent) colors.textSecondary else colors.danger,
    )
}

/** Главное действие шага акцентное, остальное — контурное (DESIGN.md). */
private fun isPrimaryAction(action: CompanionAction): Boolean = when (action) {
    is CompanionAction.RequestPermissions -> true
    is CompanionAction.OpenSystemScreen -> action.screen != SystemScreen.BluetoothSettings
    is CompanionAction.PairPhones -> true
    CompanionAction.SubmitPin -> true
    CompanionAction.FindPhone -> false
}

@Composable
private fun stepColor(status: StepStatus): Color {
    val colors = LocalVeloColors.current
    return when (status) {
        StepStatus.Done -> colors.textSecondary
        StepStatus.Current -> colors.text
        StepStatus.Pending -> colors.textMuted
    }
}

@Composable
private fun noticeColor(notice: CompanionNotice): Color {
    val colors = LocalVeloColors.current
    val isProblem = when (notice) {
        CompanionNotice.PermissionDeniedForGood,
        CompanionNotice.ScanFailed,
        CompanionNotice.WindowClosed,
        CompanionNotice.PairNotConfirmed,
        CompanionNotice.PairAgain,
        CompanionNotice.ForeignPeer,
        -> true

        is CompanionNotice.WrongPin -> true
        else -> false
    }
    return if (isProblem) colors.danger else colors.text
}

private fun stepTitle(step: CompanionStep): Int = when (step) {
    CompanionStep.Permissions -> R.string.step_permissions
    CompanionStep.Bluetooth -> R.string.step_bluetooth
    CompanionStep.FindPhone -> R.string.step_find_phone
    CompanionStep.PairPhones -> R.string.step_pair_phones
    CompanionStep.EnterPin -> R.string.step_enter_pin
    CompanionStep.Confirmed -> R.string.step_confirmed
}

private fun stepStatusText(status: StepStatus): Int = when (status) {
    StepStatus.Done -> R.string.step_status_done
    StepStatus.Current -> R.string.step_status_current
    StepStatus.Pending -> R.string.step_status_pending
}

@Composable
private fun noticeText(notice: CompanionNotice): String = when (notice) {
    CompanionNotice.PermissionMissing -> stringResource(R.string.notice_permission_missing)
    CompanionNotice.PermissionDeniedForGood -> stringResource(R.string.notice_permission_denied_for_good)
    CompanionNotice.BluetoothOff -> stringResource(R.string.notice_bluetooth_off)
    CompanionNotice.NoBluetoothAdapter -> stringResource(R.string.notice_no_adapter)
    CompanionNotice.Searching -> stringResource(R.string.notice_searching)
    CompanionNotice.NotFoundYet -> stringResource(R.string.notice_not_found)
    CompanionNotice.ScanFailed -> stringResource(R.string.notice_scan_failed)
    CompanionNotice.PeerFound -> stringResource(R.string.notice_peer_found)
    CompanionNotice.BondRequired -> stringResource(R.string.notice_bond_required)
    CompanionNotice.Bonding -> stringResource(R.string.notice_bonding)
    CompanionNotice.PinEntry -> stringResource(R.string.notice_pin_entry)
    is CompanionNotice.WrongPin -> stringResource(R.string.notice_wrong_pin, notice.attemptsLeft)
    is CompanionNotice.Pairing -> stringResource(R.string.notice_pairing, notice.failures)
    CompanionNotice.WindowClosed -> stringResource(R.string.notice_window_closed)
    CompanionNotice.PairNotConfirmed -> stringResource(R.string.notice_not_confirmed)
    CompanionNotice.PairAgain -> stringResource(R.string.notice_pair_again)
    CompanionNotice.ForeignPeer -> stringResource(R.string.notice_foreign_peer)
    CompanionNotice.Paired -> stringResource(R.string.notice_paired)
}

private fun actionLabel(action: CompanionAction): Int = when (action) {
    is CompanionAction.RequestPermissions -> R.string.action_request_permissions
    is CompanionAction.OpenSystemScreen -> when (action.screen) {
        SystemScreen.AppSettings -> R.string.action_open_app_settings
        SystemScreen.BluetoothSettings -> R.string.action_open_bluetooth_settings
        SystemScreen.EnableBluetooth -> R.string.action_enable_bluetooth
    }

    is CompanionAction.PairPhones -> R.string.action_pair_phones
    CompanionAction.FindPhone -> R.string.action_find_phone
    CompanionAction.SubmitPin -> R.string.action_submit_pin
}

private fun blockReasonText(reason: BlockReason): Int = when (reason) {
    BlockReason.NeedsPeer -> R.string.block_needs_peer
    BlockReason.NeedsBond -> R.string.block_needs_bond
}

private fun pinResultText(result: PinSubmitResult): Int = when (result) {
    PinSubmitResult.Sent -> R.string.pin_result_sent
    PinSubmitResult.NoLink -> R.string.pin_result_no_link
    PinSubmitResult.MissingPermissions -> R.string.pin_result_missing_permissions
    PinSubmitResult.InvalidPin -> R.string.pin_result_invalid
    PinSubmitResult.NotAccepted -> R.string.pin_result_not_accepted
}

private fun bondResultText(result: BondRequestResult): Int = when (result) {
    BondRequestResult.NoPeer -> R.string.bond_refused_no_peer
    BondRequestResult.MissingPermissions -> R.string.bond_refused_no_permission
    BondRequestResult.Refused -> R.string.bond_refused
    BondRequestResult.Requested -> R.string.notice_bonding
}
