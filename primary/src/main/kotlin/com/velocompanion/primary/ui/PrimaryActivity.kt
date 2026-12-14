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
import com.velocompanion.primary.pairing.ConnectStep
import com.velocompanion.primary.pairing.PairingAction
import com.velocompanion.primary.pairing.PairingButton
import com.velocompanion.primary.pairing.PairingNotice
import com.velocompanion.primary.pairing.PairingScreenInput
import com.velocompanion.primary.pairing.PairingScreenState
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.pairing.PairingStep
import com.velocompanion.primary.pairing.PairingStepStatus
import com.velocompanion.primary.pairing.PairingStepView
import com.velocompanion.primary.pairing.PairingSystemScreen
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
                    val input = PairingScreenInput(
                        capabilities = graph.platformCapabilities,
                        missingPermissions = missingPermissions,
                        permissionsAsked = permissionsAsked,
                        rationaleVisible = rationaleVisible,
                        bluetooth = bluetoothStatus,
                        state = pairing,
                        pairKnown = pairKnown,
                        nowMillis = nowMillis,
                    )
                    PairingScreen(
                        state = pairingScreen(input),
                        onAction = ::perform,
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
    )

    /** Every model action is one system action, and only on tap. */
    private fun perform(action: PairingAction) {
        when (action) {
            PairingAction.Connect, PairingAction.Retry -> advanceConnect()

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
}

@Composable
private fun PairingScreen(
    state: PairingScreenState,
    onAction: (PairingAction) -> Unit,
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
                // refusal, if it has one.
                Text(
                    text = noticeText(state.notice, state.searchingSeconds),
                    style = MaterialTheme.typography.bodyLarge,
                    color = noticeColor(state.notice),
                )
                state.buttons.forEach { button -> ActionButton(button, onAction) }
            }
        }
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

        is PairingNotice.IdentityMismatch,
        is PairingNotice.BondFailed,
        is PairingNotice.NoResponse,
        is PairingNotice.VersionMismatch,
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
    is PairingNotice.Found -> stringResource(R.string.notice_found_on_bars, peerLabel(notice.peer), notice.peer.address)
    is PairingNotice.Bonding -> stringResource(R.string.notice_bonding)
    is PairingNotice.CheckingIdentity -> stringResource(R.string.notice_checking_identity)
    is PairingNotice.BondFailed -> stringResource(R.string.notice_bond_failed)
    is PairingNotice.Connected -> stringResource(R.string.notice_connected, peerLabel(notice.peer), notice.peer.address)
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
    }
}

/** Tick of the screen clock: seconds, the search timeout and the handshake deadline. */
private const val TIMER_TICK_MILLIS: Long = 250L
