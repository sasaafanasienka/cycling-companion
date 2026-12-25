package com.velocompanion.primary.ui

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.velocompanion.primary.R
import com.velocompanion.primary.app.PrimaryPairingGraph
import com.velocompanion.primary.link.LinkStartFailure
import com.velocompanion.primary.notifications.NotificationAccessState
import com.velocompanion.primary.notifications.NotificationFilter
import com.velocompanion.primary.notifications.NotificationsSectionCopy
import com.velocompanion.primary.notifications.NotificationsSectionState
import com.velocompanion.primary.notifications.notificationsSectionState
import com.velocompanion.primary.onboarding.PermissionAskedStore
import com.velocompanion.primary.pairing.ConnectStep
import com.velocompanion.primary.pairing.DiagnosticPermission
import com.velocompanion.primary.pairing.DiagnosticPermissions
import com.velocompanion.primary.pairing.DiagnosticRadio
import com.velocompanion.primary.pairing.PairingAction
import com.velocompanion.primary.pairing.PairingButton
import com.velocompanion.primary.pairing.PairingDemo
import com.velocompanion.primary.pairing.PairingDiagnostics
import com.velocompanion.primary.pairing.PairingNotice
import com.velocompanion.primary.pairing.PairingScreenInput
import com.velocompanion.primary.pairing.PairingScreenState
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.pairing.PairingStep
import com.velocompanion.primary.pairing.PairingStepStatus
import com.velocompanion.primary.pairing.PairingStepView
import com.velocompanion.primary.pairing.PairingSystemScreen
import com.velocompanion.primary.pairing.TetheringGuidance
import com.velocompanion.primary.pairing.identityDiagnosticsText
import com.velocompanion.primary.pairing.nextConnectStep
import com.velocompanion.primary.pairing.pairingScreen
import com.velocompanion.primary.pairing.PairingPeer
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.ui.theme.LocalVeloColors
import com.velocompanion.primary.ui.theme.VeloDimens
import com.velocompanion.primary.ui.theme.VelocompanionTheme
import kotlinx.coroutines.delay

/**
 * Pairing screen of `primary` (R37..R52, INV-5).
 *
 * The screen guesses nothing: the step, the buttons and the refusal reasons come
 * from `pairing/PrimaryPairingScreen.kt`. The Activity shows the system dialogs
 * on tap and re-reads the state on `onResume`. No dialogs over the screen
 * (INV-5), and no in-app code: the six-digit code the rider sees is the Android
 * system passkey, shown by the OS on both phones after `createBond()`.
 *
 * The theme is the same as the ride screen and the handlebar: [VelocompanionTheme]
 * with the dark palette of DESIGN.md — one product cannot look like two.
 */
class PrimaryActivity : ComponentActivity() {

    private lateinit var graph: PrimaryPairingGraph
    private lateinit var askedStore: PermissionAskedStore

    private var missingPermissions by mutableStateOf(emptyList<String>())
    private var rationaleVisible by mutableStateOf(false)
    private var permissionsAsked by mutableStateOf(false)
    private var bluetoothStatus by mutableStateOf(BluetoothStatus.NO_ADAPTER)
    private var pairKnown by mutableStateOf(false)
    private var notificationListenerEnabled by mutableStateOf(false)

    /** The system permission dialog — the only way to grant them (R44). */
    private val permissionLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            askedStore.markAsked()
            refreshPlatform()
            // One tap keeps driving the flow: if the rider granted everything,
            // continue with Bluetooth and the search.
            if (missingPermissions.isEmpty()) advanceConnect()
        }

    /** `ACTION_REQUEST_ENABLE`: the rider confirms turning the adapter on (R45). */
    private val bluetoothLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPlatform()
            if (bluetoothStatus == BluetoothStatus.ON) advanceConnect()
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
                    val refusal by graph.linkRefusal.collectAsState()
                    val linkStage by graph.linkStage.collectAsState()
                    val notificationSettings by graph.notificationSettings.collectAsState()
                    val notifications = notificationsSectionState(
                        listenerEnabled = notificationListenerEnabled,
                        settings = notificationSettings,
                    )
                    // The clock drives two things: the seconds and the empty result
                    // of the search (R47, R49), and the handshake deadline that
                    // reports a silent peer instead of "checking your phone…"
                    // forever (R43). It keeps ticking, because the second one can
                    // expire while the state itself no longer changes.
                    var nowMillis by remember { mutableLongStateOf(graph.nowMillis()) }
                    LaunchedEffect(pairing) {
                        nowMillis = graph.nowMillis()
                        while (true) {
                            delay(TIMER_TICK_MILLIS)
                            nowMillis = graph.nowMillis()
                        }
                    }
                    // A debug scenario replaces the whole state: on the emulator
                    // there is no radio, so these states cannot be reached alive.
                    // In release no scenario exists.
                    val demo = remember { intent.getStringExtra(EXTRA_DEMO)?.let(PairingDemo::scenario) }
                    val input = PairingScreenInput(
                        capabilities = graph.platformCapabilities,
                        missingPermissions = missingPermissions,
                        permissionsAsked = permissionsAsked,
                        rationaleVisible = rationaleVisible,
                        bluetooth = bluetoothStatus,
                        state = pairing,
                        pairKnown = pairKnown,
                        nowMillis = demo?.nowMillis ?: nowMillis,
                        advertiseRefusal = refusal,
                        linkStage = linkStage,
                        recordedAddress = graph.recordedAddress(),
                        identitySeconds = graph.identitySeconds(),
                        identity = graph.identityDiagnostics(),
                        events = graph.linkEvents(),
                    )
                    PairingScreen(
                        state = demo?.state ?: pairingScreen(input),
                        notifications = notifications,
                        onOpenListenerSettings = ::openListenerSettings,
                        onOpenTetheringSettings = ::openTetheringSettings,
                        onSelectFilter = graph::setNotificationFilter,
                        onAddFavourite = graph::addFavourite,
                        onRemoveFavourite = graph::removeFavourite,
                        startOpen = demo?.openDiagnostics == true,
                        onAction = ::perform,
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
        // Coming back from settings is when a permission was granted by hand
        // (R46): permissions and the adapter are read again.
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
        pairKnown = graph.pairKnown()
        notificationListenerEnabled = graph.notificationListenerEnabled()
    }

    private fun currentInput(): PairingScreenInput = PairingScreenInput(
        capabilities = graph.platformCapabilities,
        missingPermissions = missingPermissions,
        permissionsAsked = permissionsAsked,
        rationaleVisible = rationaleVisible,
        bluetooth = bluetoothStatus,
        state = graph.coordinator.state.value,
        pairKnown = pairKnown,
        nowMillis = graph.nowMillis(),
        advertiseRefusal = graph.linkRefusal.value,
        linkStage = graph.linkStage.value,
        recordedAddress = graph.recordedAddress(),
        identitySeconds = graph.identitySeconds(),
        identity = graph.identityDiagnostics(),
        events = graph.linkEvents(),
    )

    /** Every model action is one system action, and only on tap. */
    private fun perform(action: PairingAction) {
        when (action) {
            PairingAction.Connect -> advanceConnect()

            // Retry out of a diagnosis is not a second Connect: on a live link it
            // repeats the handshake, and with no link it reopens the radio.
            PairingAction.Retry -> {
                graph.retry()
                refreshPlatform()
            }

            PairingAction.Pair -> {
                graph.requestBond()
                refreshPlatform()
            }

            PairingAction.ForgetPair -> {
                graph.forgetPair()
                refreshPlatform()
            }

            is PairingAction.RequestPermissions ->
                permissionLauncher.launch(action.permissions.toTypedArray())

            is PairingAction.OpenSystemScreen -> openSystemScreen(action.screen)
        }
    }

    /**
     * The single Connect tap: ask what is missing, turn Bluetooth on, advertise.
     * Each system result calls back here, so the rider taps once.
     */
    private fun advanceConnect() {
        when (val step = nextConnectStep(currentInput())) {
            is ConnectStep.RequestPermissions -> permissionLauncher.launch(step.permissions.toTypedArray())
            ConnectStep.EnableBluetooth -> bluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            ConnectStep.StartSearch -> {
                graph.connect()
                refreshPlatform()
            }

            ConnectStep.OpenAppSettings -> openSystemScreen(PairingSystemScreen.AppSettings)
            ConnectStep.Blocked -> refreshPlatform()
        }
    }

    private fun openSystemScreen(screen: PairingSystemScreen) {
        val intent = when (screen) {
            PairingSystemScreen.AppSettings -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )

            PairingSystemScreen.EnableBluetooth -> Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            PairingSystemScreen.BatteryOptimization ->
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        if (screen == PairingSystemScreen.EnableBluetooth) {
            bluetoothLauncher.launch(intent)
        } else {
            // A ROM without the action must not crash: the screen state stays.
            try {
                startActivity(intent)
            } catch (missingScreen: android.content.ActivityNotFoundException) {
                // Nothing to open; the explicit state on the screen remains.
            }
        }
    }

    /** Special access lives in the system list, not in a runtime dialog (E04-REQ-05..07, 11). */
    private fun openListenerSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (missingScreen: android.content.ActivityNotFoundException) {
            // A ROM without the screen keeps the explicit denied state on ours.
        }
    }

    /**
     * The «Интернет для руля» card action (E06-REQ-30, 31).
     *
     * Only navigation: the system tethering screen if this ROM has it, otherwise
     * the wireless settings screen. The action is a plain implicit intent with
     * the platform's action string; if the ROM does not handle it, the launch
     * reports `false` and the fallback is tried. The card changes no setting
     * itself; a ROM without either screen leaves the card state and changes
     * nothing.
     */
    private fun openTetheringSettings() {
        TetheringGuidance.openSettings(::launchSystemScreen)
    }

    /** Try to open one system screen; an absent or guarded screen is a value, not a crash. */
    private fun launchSystemScreen(action: String): Boolean = try {
        startActivity(Intent(action))
        true
    } catch (missingScreen: android.content.ActivityNotFoundException) {
        false
    } catch (denied: SecurityException) {
        false
    }

    private companion object {
        /** Name of the debug scenario: `am start ... --es demo checking`. */
        const val EXTRA_DEMO: String = "demo"
    }
}

@Composable
private fun PairingScreen(
    state: PairingScreenState,
    notifications: NotificationsSectionState,
    onOpenListenerSettings: () -> Unit,
    onOpenTetheringSettings: () -> Unit,
    onSelectFilter: (NotificationFilter) -> Unit,
    onAddFavourite: (String) -> Boolean,
    onRemoveFavourite: (String) -> Unit,
    startOpen: Boolean = false,
    onAction: (PairingAction) -> Unit,
    onExportJournal: (() -> Unit)? = null,
) {
    val colors = LocalVeloColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Edge-to-edge on newer APIs: insets outside the scroll, otherwise the
            // title slides under the clock while scrolling.
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(VeloDimens.SCREEN_EDGE_DP.dp),
        verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_3_DP.dp),
    ) {
        Text(
            text = stringResource(R.string.pairing_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.pairing_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )

        when (state) {
            is PairingScreenState.Unsupported -> Text(
                text = stringResource(R.string.unsupported_device),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.danger,
            )

            is PairingScreenState.Ready -> {
                StepsSection(state.steps)
                // One reason per state: the step line. A button adds only its own
                // refusal, if it has one. While the identity exchange runs the
                // same line carries the spinner and the seconds.
                NoticeLine(
                    notice = state.notice,
                    inProgress = state.identityInProgress,
                    searchingSeconds = state.searchingSeconds,
                )
                state.buttons.forEach { button -> ActionButton(button, onAction) }
                BatteryStep(state.batteryAction, onAction)
                TetheringCard(onOpenSettings = onOpenTetheringSettings)
                NotificationsSection(
                    state = notifications,
                    onOpenListenerSettings = onOpenListenerSettings,
                    onSelectFilter = onSelectFilter,
                    onAddFavourite = onAddFavourite,
                    onRemoveFavourite = onRemoveFavourite,
                )
            }
        }

        // The last row and the smallest text on the screen: a fact sheet for the
        // rider, not a second control panel (INV-5).
        (state as? PairingScreenState.Ready)?.let {
            DiagnosticsBlock(it.diagnostics, startOpen, onExportJournal)
        }
    }
}

/**
 * The one line that explains the current state (INV-5).
 *
 * While the handshake runs it is preceded by an indeterminate spinner and its
 * text counts the seconds: «Сопряжено. Проверяем связь… N с». The spinner exists
 * only for that state — [PairingScreenState.Ready.handshakeInProgress] is
 * `false` in every error, so a failure never keeps a spinning wheel on screen.
 */
@Composable
private fun NoticeLine(notice: PairingNotice, inProgress: Boolean, searchingSeconds: Long?) {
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
            text = noticeText(notice, searchingSeconds),
            style = MaterialTheme.typography.bodyLarge,
            color = noticeColor(notice),
        )
    }
}

/**
 * The collapsible «Диагностика» block (INV-5).
 *
 * Collapsed by default, one small text row; opening it lists facts only. It
 * answers «реклама идёт или нет?», «где оборвался identity-обмен?» and «что
 * вообще делала связь?» on the phone itself, which is the question the two-phone
 * stand could not answer without logcat.
 *
 * The last eight link events are the journal of the attempt; «Скопировать
 * журнал» puts the same text on the clipboard, so the rider pastes one message
 * instead of explaining the screen.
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
            DiagnosticRow(stringResource(R.string.diag_advertising), radioText(diagnostics.radio))
            DiagnosticRow(stringResource(R.string.diag_identity), identityDiagnosticsText(diagnostics.identity))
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
    DiagnosticRadio.IDLE -> stringResource(R.string.diag_radio_idle)
    DiagnosticRadio.ADVERTISING -> stringResource(R.string.diag_radio_advertising)
    DiagnosticRadio.LINK_UP -> stringResource(R.string.diag_radio_link_up)
    DiagnosticRadio.STOPPED -> stringResource(R.string.diag_radio_stopped)
    DiagnosticRadio.REFUSED -> stringResource(R.string.diag_radio_refused)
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

/**
 * The onboarding battery step (E01-REQ-87/89).
 *
 * Vendor instructions are text only: the outlined button opens the system
 * battery screen, while the app never changes optimisation settings itself and
 * never declares the restricted battery permission (E01-INV-4).
 */
/**
 * The «Интернет для руля» card (E06-REQ-29..32, ADR-012).
 *
 * A title, an explanation of Bluetooth tethering on the primary and one
 * outlined navigation button — the same shape as the battery step, so it is not
 * a second control panel and never a dialog (INV-5).
 */
@Composable
private fun TetheringCard(onOpenSettings: () -> Unit) {
    val colors = LocalVeloColors.current
    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp)) {
        Text(
            text = TetheringGuidance.TITLE,
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
        )
        Text(
            text = TetheringGuidance.TEXT,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp),
            border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
        ) {
            Text(text = TetheringGuidance.ACTION_LABEL)
        }
    }
}

@Composable
private fun BatteryStep(action: PairingAction, onAction: (PairingAction) -> Unit) {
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
        ActionButton(PairingButton(action, primary = false), onAction)
    }
}

/** Steps with numbers: the rider sees where they are and what comes next. */
@Composable
private fun StepsSection(steps: List<PairingStepView>) {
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
                color = if (view.status == PairingStepStatus.Current) colors.accent else colors.textMuted,
            )
        }
    }
}

/** The button and, when disabled, its reason next to it. */
@Composable
private fun ActionButton(button: PairingButton, onAction: (PairingAction) -> Unit) {
    val colors = LocalVeloColors.current
    val size = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp)

    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp)) {
        if (button.primary) {
            Button(
                onClick = { onAction(button.action) },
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
                modifier = size,
                border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.text,
                ),
            ) {
                Text(text = stringResource(actionLabel(button.action)))
            }
        }
    }
}

/** The step's main action is accent; the rest are outlined (DESIGN.md). */
@Composable
private fun stepColor(status: PairingStepStatus): Color {
    val colors = LocalVeloColors.current
    return when (status) {
        PairingStepStatus.Done -> colors.textSecondary
        PairingStepStatus.Current -> colors.text
        PairingStepStatus.Pending -> colors.textMuted
    }
}

@Composable
private fun noticeColor(notice: PairingNotice): Color {
    val colors = LocalVeloColors.current
    val isProblem = when (notice) {
        PairingNotice.PermissionDeniedForGood,
        PairingNotice.SearchTimedOut,
        PairingNotice.BluetoothOff,
        PairingNotice.NoBluetoothAdapter,
        -> true

        is PairingNotice.AdvertisingRefused,
        is PairingNotice.IdentityMismatch,
        is PairingNotice.BondFailed,
        is PairingNotice.NoResponse,
        is PairingNotice.VersionMismatch,
        is PairingNotice.LinkUpNoData,
        -> true
        else -> false
    }
    return if (isProblem) colors.danger else colors.text
}

private fun stepTitle(step: PairingStep): Int = when (step) {
    PairingStep.Permissions -> R.string.step_permissions
    PairingStep.Bluetooth -> R.string.step_bluetooth
    PairingStep.Connect -> R.string.step_connect
    PairingStep.FoundDevice -> R.string.step_found
    PairingStep.Bond -> R.string.step_bond
    PairingStep.Connected -> R.string.step_connected
    PairingStep.Data -> R.string.step_data
}

private fun stepStatusText(status: PairingStepStatus): Int = when (status) {
    PairingStepStatus.Done -> R.string.step_status_done
    PairingStepStatus.Current -> R.string.step_status_current
    PairingStepStatus.Pending -> R.string.step_status_pending
}

@Composable
private fun peerLabel(peer: PairingPeer): String =
    peer.name.ifBlank { stringResource(R.string.peer_unnamed) }

@Composable
private fun noticeText(notice: PairingNotice, searchingSeconds: Long?): String = when (notice) {
    PairingNotice.PermissionMissing -> stringResource(R.string.notice_permission_missing)
    PairingNotice.PermissionDeniedForGood -> stringResource(R.string.notice_permission_denied_for_good)
    PairingNotice.BluetoothOff -> stringResource(R.string.notice_bluetooth_off)
    PairingNotice.NoBluetoothAdapter -> stringResource(R.string.notice_no_adapter)
    PairingNotice.ReadyToConnect -> stringResource(R.string.notice_ready_to_connect)
    PairingNotice.Searching -> stringResource(R.string.notice_searching, searchingSeconds ?: 0L)
    PairingNotice.SearchTimedOut -> stringResource(R.string.notice_search_timed_out)
    is PairingNotice.AdvertisingRefused -> when (notice.cause) {
        LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS -> stringResource(R.string.notice_advertise_too_many)
        LinkStartFailure.ADVERTISE_DATA_TOO_LARGE -> stringResource(R.string.notice_advertise_too_large)
        else -> stringResource(R.string.notice_advertise_failed)
    }
    is PairingNotice.Found -> stringResource(R.string.notice_found_on_bars, peerLabel(notice.peer), notice.peer.address)
    is PairingNotice.Bonding -> stringResource(R.string.notice_bonding)
    is PairingNotice.CheckingIdentity -> notice.seconds?.let {
        stringResource(R.string.notice_checking_connection_seconds, it)
    } ?: stringResource(R.string.notice_checking_connection)
    is PairingNotice.BondFailed -> stringResource(R.string.notice_bond_failed)
    is PairingNotice.Connected -> stringResource(R.string.notice_connected, peerLabel(notice.peer), notice.peer.address)
    is PairingNotice.LinkUpNoData -> notice.code?.let { code ->
        stringResource(R.string.notice_link_up_no_data_code, code)
    } ?: stringResource(R.string.notice_link_up_no_data)
    is PairingNotice.IdentityMismatch -> stringResource(R.string.notice_identity_mismatch)
    is PairingNotice.NoResponse -> stringResource(R.string.notice_no_response, peerLabel(notice.peer))
    is PairingNotice.VersionMismatch -> stringResource(R.string.notice_version_mismatch)
}

private fun actionLabel(action: PairingAction): Int = when (action) {
    PairingAction.Connect -> R.string.action_connect
    PairingAction.Retry -> R.string.action_retry
    PairingAction.Pair -> R.string.action_pair
    PairingAction.ForgetPair -> R.string.action_forget_pair
    is PairingAction.RequestPermissions -> R.string.action_request_permissions
    is PairingAction.OpenSystemScreen -> when (action.screen) {
        PairingSystemScreen.AppSettings -> R.string.action_open_app_settings
        PairingSystemScreen.EnableBluetooth -> R.string.action_enable_bluetooth
        PairingSystemScreen.BatteryOptimization -> R.string.action_open_battery_settings
    }
}

/**
 * The «Уведомления» section on the existing pairing/onboarding screen
 * (E04-REQ-03..05, 08, 12..24).
 *
 * It is not a separate screen: the access state and its single system-settings
 * action, the three filters and the local favourites list live here and remain
 * reachable after onboarding completes. No runtime dialog is opened from it.
 */
@Composable
private fun NotificationsSection(
    state: NotificationsSectionState,
    onOpenListenerSettings: () -> Unit,
    onSelectFilter: (NotificationFilter) -> Unit,
    onAddFavourite: (String) -> Boolean,
    onRemoveFavourite: (String) -> Unit,
) {
    val colors = LocalVeloColors.current
    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp)) {
        Text(
            text = state.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
        )
        Text(
            text = state.accessText,
            style = MaterialTheme.typography.bodyLarge,
            color = if (state.access is NotificationAccessState.Denied) colors.danger else colors.text,
        )
        state.accessReason?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        if (state.access is NotificationAccessState.Denied) {
            Button(
                onClick = onOpenListenerSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text(text = state.accessActionLabel)
            }
        } else {
            OutlinedButton(
                onClick = onOpenListenerSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp),
                border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
            ) {
                Text(text = state.accessActionLabel)
            }
        }

        Text(
            text = NotificationsSectionCopy.FILTER_LABEL,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        state.filters.forEach { filter ->
            FilterChoiceRow(
                filter = filter,
                selected = filter == state.filter,
                onSelect = onSelectFilter,
            )
        }

        FavouritesEditor(
            favourites = state.favourites,
            onAddFavourite = onAddFavourite,
            onRemoveFavourite = onRemoveFavourite,
        )
        state.emptyFavouritesHint?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun FilterChoiceRow(
    filter: NotificationFilter,
    selected: Boolean,
    onSelect: (NotificationFilter) -> Unit,
) {
    val colors = LocalVeloColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onSelect(filter) },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_1_DP.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.accent,
                unselectedColor = colors.hairline,
            ),
        )
        Text(
            text = filter.label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.text,
        )
    }
}

@Composable
private fun FavouritesEditor(
    favourites: List<String>,
    onAddFavourite: (String) -> Boolean,
    onRemoveFavourite: (String) -> Unit,
) {
    val colors = LocalVeloColors.current
    var input by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp)) {
        Text(
            text = NotificationsSectionCopy.FAVOURITES_LABEL,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Text(
            text = NotificationsSectionCopy.FAVOURITES_HINT,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                label = { Text(text = NotificationsSectionCopy.FAVOURITE_INPUT_LABEL) },
                singleLine = true,
            )
            Button(
                onClick = {
                    if (onAddFavourite(input)) input = ""
                },
                enabled = input.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                    disabledContainerColor = colors.surfaceSunken,
                    disabledContentColor = colors.textMuted,
                ),
            ) {
                Text(text = NotificationsSectionCopy.ACTION_ADD_FAVOURITE)
            }
        }
        favourites.forEach { entry ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VeloDimens.SPACING_2_DP.dp),
            ) {
                Text(
                    text = entry,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.text,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { onRemoveFavourite(entry) },
                    modifier = Modifier.defaultMinSize(minHeight = VeloDimens.ACTION_DP.dp),
                    border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                ) {
                    Text(text = NotificationsSectionCopy.ACTION_REMOVE_FAVOURITE)
                }
            }
        }
    }
}

/** Tick of the screen clock: seconds, the search timeout and the identity window. */
private const val TIMER_TICK_MILLIS: Long = 250L

/** Size of the identity spinner: the step line stays the biggest thing. */
private val SPINNER_DP: Int = 18
private val SPINNER_STROKE_DP: Int = 2

/** Clipboard label of the copied journal; it is not user-visible text. */
private const val CLIP_LABEL: String = "velocompanion link log"
