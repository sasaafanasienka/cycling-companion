package com.velocompanion.companion.ui

import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.velocompanion.companion.R
import com.velocompanion.companion.app.CompanionPairingGraph
import com.velocompanion.companion.link.LinkStartFailure
import com.velocompanion.companion.onboarding.CompanionAction
import com.velocompanion.companion.onboarding.CompanionNotice
import com.velocompanion.companion.onboarding.CompanionOnboardingInput
import com.velocompanion.companion.onboarding.CompanionOnboardingState
import com.velocompanion.companion.onboarding.CompanionStep
import com.velocompanion.companion.onboarding.ConnectStep
import com.velocompanion.companion.onboarding.DiagnosticPermission
import com.velocompanion.companion.onboarding.DiagnosticPermissions
import com.velocompanion.companion.onboarding.DiagnosticRadio
import com.velocompanion.companion.onboarding.OnboardingButton
import com.velocompanion.companion.onboarding.OnboardingDemo
import com.velocompanion.companion.onboarding.PairingDiagnostics
import com.velocompanion.companion.onboarding.PermissionAskedStore
import com.velocompanion.companion.onboarding.StepStatus
import com.velocompanion.companion.onboarding.StepView
import com.velocompanion.companion.onboarding.SystemScreen
import com.velocompanion.companion.onboarding.autoConnectDiagnosticsText
import com.velocompanion.companion.onboarding.companionOnboarding
import com.velocompanion.companion.onboarding.fallbackLocationPermissions
import com.velocompanion.companion.onboarding.identityDiagnosticsText
import com.velocompanion.companion.onboarding.networkDiagnosticsText
import com.velocompanion.companion.onboarding.nextConnectStep
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.ride.RideSourceProvider
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VelocompanionTheme
import kotlinx.coroutines.delay

/**
 * Pairing shell of `companion`: one screen, one tap, no code of its own
 * (R39..R50, INV-5).
 *
 * The screen guesses nothing: steps, buttons, the search seconds and every
 * refusal reason come from `onboarding/CompanionOnboarding.kt`, and the Activity
 * only shows system dialogs on a tap (`registerForActivityResult`) and re-reads
 * the platform in `onResume`. There is no PIN field and no dialog over anything
 * else — the only code the rider sees is the Android passkey, drawn by the OS on
 * both phones (R37, R38).
 *
 * One tap on "Подключиться" walks permissions → Bluetooth → search by itself
 * ([nextConnectStep]), so the rider never hunts for a system menu (R44, R45,
 * R46). While the search runs the screen shows "Ищем… N с" and no search button
 * at all (R47, R48); after 30 s it shows the explicit empty result and Retry
 * (R49, R50).
 *
 * The ride screen stays one button away (E02) and pairing never blocks it.
 */
class CompanionActivity : ComponentActivity() {

    private lateinit var graph: CompanionPairingGraph
    private lateinit var askedStore: PermissionAskedStore

    private var missingPermissions by mutableStateOf(emptyList<String>())
    private var rationaleVisible by mutableStateOf(false)
    private var permissionsAsked by mutableStateOf(false)
    private var bluetoothStatus by mutableStateOf(BluetoothStatus.NO_ADAPTER)

    /**
     * The system permission dialog is the only way to grant them (E01-REQ-70).
     *
     * The result does not decide the screen's fate: it only records that the
     * dialog was shown and re-reads the state. A refusal stays a line with a
     * reason and an action.
     */
    private val permissionLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            askedStore.markAsked()
            refreshPlatform()
        }

    /** `ACTION_REQUEST_ENABLE`: the rider confirms turning the adapter on. */
    private val enableBluetoothLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPlatform()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = CompanionPairingGraph(this)
        askedStore = PermissionAskedStore(this)
        graph.start()
        refreshPlatform()
        setContent {
            VelocompanionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LocalVeloColors.current.background,
                ) {
                    val pairing by graph.client.state.collectAsState()
                    val refusal by graph.linkRefusal.collectAsState()
                    val linkStage by graph.linkStage.collectAsState()
                    val autoConnect by graph.autoConnect.collectAsState()
                    val network by graph.network.collectAsState()
                    // The seconds of the search and the 30 s timeout are values,
                    // so the clock ticks here rather than inside the model.
                    var nowMillis by remember { mutableLongStateOf(graph.nowMillis()) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            nowMillis = graph.nowMillis()
                            delay(TICK_MILLIS)
                        }
                    }
                    // A debug scenario replaces the whole state: on the emulator
                    // there is no radio, so these states cannot be reached alive.
                    // In release no scenario exists.
                    val demo = remember { intent.getStringExtra(EXTRA_DEMO)?.let(OnboardingDemo::scenario) }
                    val state = demo?.state ?: companionOnboarding(
                        CompanionOnboardingInput(
                            capabilities = graph.platformCapabilities,
                            missingPermissions = missingPermissions,
                            permissionsAsked = permissionsAsked,
                            rationaleVisible = rationaleVisible,
                            bluetooth = bluetoothStatus,
                            state = pairing,
                            nowMillis = demo?.nowMillis ?: nowMillis,
                            scanRefusal = refusal,
                            linkStage = linkStage,
                            recordedAddress = graph.recordedAddress(),
                            identitySeconds = graph.identitySeconds(),
                            identity = graph.identityDiagnostics(),
                            events = graph.linkEvents(),
                            autoConnect = autoConnect,
                            network = network,
                        ),
                    )
                    OnboardingScreen(
                        state = state,
                        onAction = ::perform,
                        openDiagnostics = demo?.openDiagnostics == true,
                        onOpenRide = if (RideSourceProvider.isAvailable) {
                            { openRide() }
                        } else {
                            null
                        },
                        onExportJournal = {
                            graph.exportJournal(getString(R.string.journal_export_chooser))
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Returning from a system screen is exactly when a permission may have
        // been granted by hand: the state is recomputed here.
        if (::graph.isInitialized) refreshPlatform()
    }

    override fun onDestroy() {
        if (::graph.isInitialized) graph.stop()
        super.onDestroy()
    }

    /**
     * The ride screen is the shell's second surface (E02). Pairing is neither
     * replaced nor rebuilt: the button only opens it.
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

    /** Every action of the model is one system action, and only on a tap. */
    private fun perform(action: CompanionAction) {
        when (action) {
            is CompanionAction.RequestPermissions ->
                requestOnboardingPermissions(action.permissions)

            is CompanionAction.OpenSystemScreen -> openSystemScreen(action.screen)

            CompanionAction.Connect -> startConnect()

            CompanionAction.ConnectNow -> {
                graph.connectNow()
                refreshPlatform()
            }

            CompanionAction.Retry -> {
                graph.retry()
                refreshPlatform()
            }

            // The pair is fine and only the frame `CCCD` is missing: the same
            // operation is written again instead of a whole reconnection (INV-5).
            CompanionAction.Resubscribe -> {
                graph.resubscribe()
                refreshPlatform()
            }

            // The way out of "this is another phone": the record goes, the
            // handshake starts over on the live link (ADR-006).
            CompanionAction.ForgetPair -> {
                graph.forgetPair()
                refreshPlatform()
            }
        }
    }

    /**
     * The single Connect tap: ask for what is missing, turn Bluetooth on, and
     * only then start the search (R39, R44, R45, R46).
     */
    private fun startConnect() {
        refreshPlatform()
        when (val step = nextConnectStep(currentInput())) {
            is ConnectStep.RequestPermissions -> requestOnboardingPermissions(step.permissions)
            ConnectStep.EnableBluetooth -> openSystemScreen(SystemScreen.EnableBluetooth)
            ConnectStep.OpenAppSettings -> openSystemScreen(SystemScreen.AppSettings)
            ConnectStep.StartSearch -> {
                graph.connect()
                refreshPlatform()
            }

            ConnectStep.Blocked -> Unit
        }
    }

    /**
     * E01 onboarding still owns every runtime request (E02 audit). The own-GNSS
     * fallback adds the two location names to the same dialog without making
     * them part of the required/missing list, so pairing is never gated on an
     * optional fallback permission (E03-REQ-88).
     */
    private fun requestOnboardingPermissions(permissions: List<String>) {
        permissionLauncher.launch(
            (permissions + fallbackLocationPermissions()).distinct().toTypedArray(),
        )
    }

    private fun currentInput(): CompanionOnboardingInput = CompanionOnboardingInput(
        capabilities = graph.platformCapabilities,
        missingPermissions = missingPermissions,
        permissionsAsked = permissionsAsked,
        rationaleVisible = rationaleVisible,
        bluetooth = bluetoothStatus,
        state = graph.client.state.value,
        nowMillis = graph.nowMillis(),
        scanRefusal = graph.linkRefusal.value,
        linkStage = graph.linkStage.value,
        recordedAddress = graph.recordedAddress(),
        identitySeconds = graph.identitySeconds(),
        identity = graph.identityDiagnostics(),
        events = graph.linkEvents(),
        autoConnect = graph.autoConnect.value,
        network = graph.network.value,
    )

    private fun openSystemScreen(screen: SystemScreen) {
        val intent = when (screen) {
            SystemScreen.AppSettings -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )

            SystemScreen.BluetoothSettings -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemScreen.EnableBluetooth -> Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            SystemScreen.BatteryOptimization ->
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        if (screen == SystemScreen.EnableBluetooth) {
            enableBluetoothLauncher.launch(intent)
        } else {
            // A ROM without Bluetooth may not have the screen: that is not a
            // reason to crash, the state stays on the screen.
            runCatching { startActivity(intent) }
        }
    }

    private companion object {
        /** Name of the debug scenario: `am start ... --es demo waiting`. */
        const val EXTRA_DEMO: String = "demo"

        /** How often the search seconds are recomputed: a quarter of a second. */
        const val TICK_MILLIS: Long = 250L
    }
}

@Composable
private fun OnboardingScreen(
    state: CompanionOnboardingState,
    onAction: (CompanionAction) -> Unit,
    openDiagnostics: Boolean = false,
    onOpenRide: (() -> Unit)?,
    onExportJournal: (() -> Unit)? = null,
) {
    val colors = LocalVeloColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Edge-to-edge on newer APIs: insets outside the scroll, or the
            // title slides under the clock while scrolling.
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
            text = stringResource(
                if (state is CompanionOnboardingState.Ready && !state.showSteps) {
                    R.string.onboarding_intro_auto
                } else {
                    R.string.onboarding_intro
                },
            ),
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
                if (state.showSteps) StepsSection(state.steps)
                // One reason per state: the step line. A button below only
                // clarifies its own refusal, if it has one. While the identity
                // exchange or the auto-connect attempt runs the same line carries
                // the spinner and the seconds.
                NoticeLine(
                    notice = state.notice,
                    inProgress = state.identityInProgress ||
                        state.notice is CompanionNotice.AutoConnecting ||
                        state.notice is CompanionNotice.AutoScanning,
                )
                state.buttons.forEach { button -> ActionButton(button, onAction) }
                BatteryStep(state.batteryAction, onAction)
            }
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

        // The last row of the screen and the smallest text on it: the
        // diagnostics block is a fact sheet, not a second control panel.
        (state as? CompanionOnboardingState.Ready)?.let {
            DiagnosticsBlock(it.diagnostics, openDiagnostics, onExportJournal)
        }
    }
}

/**
 * The one line that explains the current state (INV-5).
 *
 * While the handshake runs it is preceded by an indeterminate spinner and its
 * text counts the seconds: «Сопряжено. Проверяем связь… N с». The spinner exists
 * only for that state — [CompanionOnboardingState.Ready.handshakeInProgress] is
 * `false` in every error, so a failure never keeps a spinning wheel on screen.
 */
@Composable
private fun NoticeLine(notice: CompanionNotice, inProgress: Boolean) {
    val colors = LocalVeloColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp),
    ) {
        if (inProgress) {
            CircularProgressIndicator(
                modifier = Modifier.size(SPINNER_DP.dp),
                strokeWidth = SPINNER_STROKE_DP.dp,
                color = colors.accent,
            )
        }
        Text(
            text = noticeText(notice),
            style = MaterialTheme.typography.bodyLarge,
            color = noticeColor(notice),
        )
    }
}

/**
 * The collapsible «Диагностика» block (INV-5).
 *
 * Collapsed by default and one small text row, so it never competes with the
 * step line or the action; opening it lists facts only — no dialogs, no toasts,
 * nothing that covers the ride screen. It answers «ищет или не ищет?», «где
 * оборвался identity-обмен?» and «что вообще делала связь?» without logcat, which
 * is exactly what the two-phone stand could not do.
 *
 * The last eight link events are the journal of the attempt: they say which
 * operation was reached and with which code, and «Скопировать журнал» puts the
 * same text on the clipboard so the rider can paste one message instead of
 * explaining the screen.
 */
@Composable
private fun DiagnosticsBlock(
    diagnostics: PairingDiagnostics,
    startOpen: Boolean = false,
    onExportJournal: (() -> Unit)? = null,
) {
    val colors = LocalVeloColors.current
    var open by remember { mutableStateOf(startOpen) }
    var copied by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp)) {
        Text(
            text = stringResource(R.string.diagnostics_toggle),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(vertical = VeloDimens.SPACING_1_DP.dp),
        )
        if (open) {
            DiagnosticRow(stringResource(R.string.diag_android), diagnostics.androidVersion)
            DiagnosticRow(stringResource(R.string.diag_bluetooth), bluetoothText(diagnostics.bluetooth))
            DiagnosticRow(stringResource(R.string.diag_permissions), permissionsText(diagnostics.permissions))
            DiagnosticRow(stringResource(R.string.diag_search), radioText(diagnostics.radio))
            DiagnosticRow(
                stringResource(R.string.diag_network),
                networkDiagnosticsText(diagnostics.network),
            )
            DiagnosticRow(stringResource(R.string.diag_identity), identityDiagnosticsText(diagnostics.identity))
            DiagnosticRow(
                stringResource(R.string.diag_auto),
                autoConnectDiagnosticsText(diagnostics.autoConnect),
            )
            DiagnosticRow(
                stringResource(R.string.diag_address),
                diagnostics.recordedAddress ?: stringResource(R.string.diag_address_none),
            )
            DiagnosticRow(stringResource(R.string.diag_error), errorText(diagnostics))
            if (diagnostics.events.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.diag_events),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                diagnostics.events.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                    )
                }
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText(CLIP_LABEL, diagnostics.events.joinToString("\n")),
                        )
                        copied = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                ) {
                    Text(
                        text = stringResource(
                            if (copied) R.string.action_log_copied else R.string.action_copy_log,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            onExportJournal?.let { export ->
                OutlinedButton(
                    onClick = export,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                ) {
                    Text(
                        text = stringResource(R.string.action_export_journal),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    val colors = LocalVeloColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp)) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun bluetoothText(status: BluetoothStatus): String = when (status) {
    BluetoothStatus.ON -> stringResource(R.string.diag_bluetooth_on)
    BluetoothStatus.OFF -> stringResource(R.string.diag_bluetooth_off)
    BluetoothStatus.NO_ADAPTER -> stringResource(R.string.diag_bluetooth_no_adapter)
}

@Composable
private fun permissionsText(permissions: DiagnosticPermissions): String {
    if (permissions.granted) return stringResource(R.string.diag_permissions_granted)
    val names = permissions.missing.map { permissionText(it) }.joinToString(", ")
    return stringResource(R.string.diag_permissions_missing, names)
}

@Composable
private fun permissionText(permission: DiagnosticPermission): String = when (permission) {
    DiagnosticPermission.BLUETOOTH -> stringResource(R.string.diag_permission_bluetooth)
    DiagnosticPermission.LOCATION -> stringResource(R.string.diag_permission_location)
    DiagnosticPermission.NOTIFICATIONS -> stringResource(R.string.diag_permission_notifications)
    DiagnosticPermission.OTHER -> stringResource(R.string.diag_permission_other)
}

@Composable
private fun radioText(radio: DiagnosticRadio): String = when (radio) {
    DiagnosticRadio.IDLE -> stringResource(R.string.diag_search_idle)
    DiagnosticRadio.SEARCHING -> stringResource(R.string.diag_search_searching)
    DiagnosticRadio.LINK_UP -> stringResource(R.string.diag_search_link_up)
    DiagnosticRadio.STOPPED -> stringResource(R.string.diag_search_stopped)
    DiagnosticRadio.REFUSED -> stringResource(R.string.diag_search_refused)
}

/** The code first: it is the fact the rider or a developer can quote. */
@Composable
private fun errorText(diagnostics: PairingDiagnostics): String {
    val cause = diagnostics.lastErrorCause ?: return stringResource(R.string.diag_error_none)
    val causeText = failureText(cause)
    val code = diagnostics.lastErrorCode ?: return causeText
    return stringResource(R.string.diag_error_with_code, code, causeText)
}

@Composable
private fun failureText(cause: LinkStartFailure): String = when (cause) {
    LinkStartFailure.SCAN_REFUSED -> stringResource(R.string.diag_cause_scan_refused)
    LinkStartFailure.SCAN_THROTTLED -> stringResource(R.string.diag_cause_scan_throttled)
    LinkStartFailure.PERMISSION_DENIED -> stringResource(R.string.diag_cause_permission)
    LinkStartFailure.BLUETOOTH_OFF -> stringResource(R.string.diag_cause_bluetooth_off)
    LinkStartFailure.NO_ADAPTER -> stringResource(R.string.diag_cause_no_adapter)
    LinkStartFailure.NO_LE_ADVERTISER -> stringResource(R.string.diag_cause_no_advertiser)
    LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS -> stringResource(R.string.diag_cause_too_many_advertisers)
    LinkStartFailure.ADVERTISE_INTERNAL_ERROR -> stringResource(R.string.diag_cause_advertise_failed)
    LinkStartFailure.ADVERTISE_DATA_TOO_LARGE -> stringResource(R.string.diag_cause_advertise_too_large)
    LinkStartFailure.START_FAILED -> stringResource(R.string.diag_cause_failed)
}

/** Step list with numbers: the rider sees where they are and what is next. */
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

/** A button; the step's main action is accent, the rest outlined (DESIGN.md). */
@Composable
private fun ActionButton(button: OnboardingButton, onAction: (CompanionAction) -> Unit) {
    val colors = LocalVeloColors.current
    val size = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp)

    if (isPrimaryAction(button.action)) {
        Button(
            onClick = { onAction(button.action) },
            enabled = button.enabled,
            modifier = size,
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
            modifier = size,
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

/**
 * The onboarding battery step (E01-REQ-87/89).
 *
 * Vendor instructions are text only: the button opens the system battery screen
 * and the app never changes optimisation settings itself or asks for the
 * restricted battery permission.
 */
@Composable
private fun BatteryStep(action: CompanionAction, onAction: (CompanionAction) -> Unit) {
    val colors = LocalVeloColors.current
    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp)) {
        Text(
            text = stringResource(R.string.battery_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.battery_text),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        ActionButton(OnboardingButton(action, enabled = true), onAction)
    }
}

/** The step's main action is accent, everything else outlined (DESIGN.md). */
private fun isPrimaryAction(action: CompanionAction): Boolean = when (action) {
    is CompanionAction.RequestPermissions -> true
    is CompanionAction.OpenSystemScreen -> action.screen != SystemScreen.BluetoothSettings &&
        action.screen != SystemScreen.BatteryOptimization

    CompanionAction.Connect -> true
    CompanionAction.ConnectNow -> false
    CompanionAction.ForgetPair -> true
    CompanionAction.Resubscribe -> true
    CompanionAction.Retry -> false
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
        CompanionNotice.SearchTimedOut,
        CompanionNotice.ScanRefused,
        CompanionNotice.ScanThrottled,
        CompanionNotice.VersionMismatch,
        CompanionNotice.AutoNeedsPairing,
        -> true

        is CompanionNotice.BondMissing -> true
        is CompanionNotice.ForeignPeer -> true
        is CompanionNotice.NoResponse -> true
        is CompanionNotice.LinkUpNoData -> true
        else -> false
    }
    return if (isProblem) colors.danger else colors.text
}

private fun stepTitle(step: CompanionStep): Int = when (step) {
    CompanionStep.Permissions -> R.string.step_permissions
    CompanionStep.Bluetooth -> R.string.step_bluetooth
    CompanionStep.Connect -> R.string.step_connect
    CompanionStep.Found -> R.string.step_found
    CompanionStep.ConfirmOnPrimary -> R.string.step_confirm
    CompanionStep.Connected -> R.string.step_connected
    CompanionStep.Data -> R.string.step_data
}

private fun stepStatusText(status: StepStatus): Int = when (status) {
    StepStatus.Done -> R.string.step_status_done
    StepStatus.Current -> R.string.step_status_current
    StepStatus.Pending -> R.string.step_status_pending
}

/** The peer's own name, or the neutral one when the OS gave nothing readable. */
@Composable
private fun peerLabel(peer: PairingPeer): String =
    peer.name.ifBlank { stringResource(R.string.peer_unnamed) }

@Composable
private fun noticeText(notice: CompanionNotice): String = when (notice) {
    CompanionNotice.PermissionMissing -> stringResource(R.string.notice_permission_missing)
    CompanionNotice.PermissionDeniedForGood -> stringResource(R.string.notice_permission_denied_for_good)
    CompanionNotice.BluetoothOff -> stringResource(R.string.notice_bluetooth_off)
    CompanionNotice.NoBluetoothAdapter -> stringResource(R.string.notice_no_adapter)
    CompanionNotice.ReadyToConnect -> stringResource(R.string.notice_ready_to_connect)
    is CompanionNotice.Searching -> stringResource(R.string.notice_searching, notice.seconds)
    CompanionNotice.SearchTimedOut -> stringResource(R.string.notice_search_timed_out)
    CompanionNotice.ScanRefused -> stringResource(R.string.notice_scan_refused)
    CompanionNotice.ScanThrottled -> stringResource(R.string.notice_scan_throttled)
    is CompanionNotice.WaitingForBond ->
        stringResource(R.string.notice_waiting_for_bond, peerLabel(notice.peer))

    is CompanionNotice.CheckingIdentity -> notice.seconds?.let {
        stringResource(R.string.notice_checking_connection_seconds, it)
    } ?: stringResource(R.string.notice_checking_connection)
    is CompanionNotice.NoResponse ->
        stringResource(R.string.notice_no_response, peerLabel(notice.peer))

    is CompanionNotice.BondMissing ->
        stringResource(R.string.notice_bond_missing, peerLabel(notice.peer))

    is CompanionNotice.Connected -> stringResource(R.string.notice_connected, peerLabel(notice.peer))
    is CompanionNotice.LinkUpNoData -> notice.code?.let { code ->
        stringResource(R.string.notice_link_up_no_data_code, peerLabel(notice.peer), code)
    } ?: stringResource(R.string.notice_link_up_no_data, peerLabel(notice.peer))
    is CompanionNotice.ForeignPeer ->
        stringResource(R.string.notice_foreign_peer, peerLabel(notice.peer))

    CompanionNotice.VersionMismatch -> stringResource(R.string.notice_version_mismatch)
    CompanionNotice.AutoConnecting -> stringResource(R.string.notice_auto_connecting)
    is CompanionNotice.AutoRetrying ->
        stringResource(R.string.notice_auto_retrying, notice.seconds, notice.attempt)
    is CompanionNotice.AutoScanning -> stringResource(R.string.notice_auto_scanning, notice.seconds)
    CompanionNotice.AutoConnected -> stringResource(R.string.notice_auto_connected)
    CompanionNotice.AutoNeedsPairing -> stringResource(R.string.notice_auto_needs_pairing)
    CompanionNotice.AutoStopped -> stringResource(R.string.notice_auto_stopped)
}

private fun actionLabel(action: CompanionAction): Int = when (action) {
    is CompanionAction.RequestPermissions -> R.string.action_request_permissions
    is CompanionAction.OpenSystemScreen -> when (action.screen) {
        SystemScreen.AppSettings -> R.string.action_open_app_settings
        SystemScreen.BluetoothSettings -> R.string.action_open_bluetooth_settings
        SystemScreen.EnableBluetooth -> R.string.action_enable_bluetooth
        SystemScreen.BatteryOptimization -> R.string.action_open_battery_settings
    }

    CompanionAction.Connect -> R.string.action_connect
    CompanionAction.ConnectNow -> R.string.action_connect_now
    CompanionAction.Retry -> R.string.action_retry
    CompanionAction.Resubscribe -> R.string.action_resubscribe
    CompanionAction.ForgetPair -> R.string.action_forget_pair
}

/** Size of the identity spinner: the step line stays the biggest thing. */
private val SPINNER_DP: Int = 18
private val SPINNER_STROKE_DP: Int = 2

/** Clipboard label of the copied journal; it is not user-visible text. */
private const val CLIP_LABEL: String = "velocompanion link log"

