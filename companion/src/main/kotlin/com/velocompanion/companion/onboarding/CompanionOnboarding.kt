package com.velocompanion.companion.onboarding

import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.PairingLimits
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.RuntimePermissions

/**
 * Pairing onboarding of the handlebar phone as pure values (R39..R50, INV-5).
 *
 * Six steps, one action at a time, and no dialog over anything else: the
 * composable only draws what this file computed. There is no PIN here and no
 * attempt counter — pairing itself is the Android system bond, started by the
 * rider on the **primary** phone (ADR-006), so this screen can only show the
 * waiting state and its seconds.
 *
 * Half of the states cannot be seen without two phones, so they are values and
 * are checked on the JVM: what is shown when nothing is found, when the pair is
 * lost, and when the phone that answered is a stranger.
 */

/** The six steps the rider walks through on the bars. */
enum class CompanionStep(val number: Int) {

    /** 1. Runtime permissions: scan and connect. */
    Permissions(1),

    /** 2. Bluetooth is on. */
    Bluetooth(2),

    /** 3. Connect: search for the primary. */
    Connect(3),

    /** 4. The primary was found. */
    Found(4),

    /** 5. The primary bonds: the rider confirms the code there. */
    ConfirmOnPrimary(5),

    /** 6. Connected. */
    Connected(6),
}

/** How a step looks in the list: done, current or still ahead. */
enum class StepStatus {
    Done,
    Current,
    Pending,
}

/** One row of the step list. */
data class StepView(
    val step: CompanionStep,
    val status: StepStatus,
)

/**
 * A system screen a button opens: a platform row, not a vague "something".
 *
 * The Bluetooth settings screen is the fallback when the system dialog does not
 * appear or the rider wants to pair the phones by hand — after which this app
 * finds the bonded phone and connects without a second pairing (ADR-006).
 */
enum class SystemScreen(val action: String) {

    /** `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`; data is the app's package. */
    AppSettings("android.settings.APPLICATION_DETAILS_SETTINGS"),

    /** `Settings.ACTION_BLUETOOTH_SETTINGS`. */
    BluetoothSettings("android.settings.BLUETOOTH_SETTINGS"),

    /** `BluetoothAdapter.ACTION_REQUEST_ENABLE`: the system enable request. */
    EnableBluetooth("android.bluetooth.adapter.action.REQUEST_ENABLE"),
}

/** What a button does; each value is one platform action. */
sealed interface CompanionAction {

    /** The system runtime-permission dialog for these names. */
    data class RequestPermissions(val permissions: List<String>) : CompanionAction

    /** Open a system screen. */
    data class OpenSystemScreen(val screen: SystemScreen) : CompanionAction

    /** One tap that drives permissions, Bluetooth and the search in order (R39). */
    data object Connect : CompanionAction

    /** Search again after an empty result (R50), or out of a diagnosis. */
    data object Retry : CompanionAction

    /**
     * Forget the recorded pair on this phone and re-run the handshake (ADR-006).
     *
     * The only way out of "this is another phone": without it the rider would
     * have to clear the app's data, and the primary could never record a new
     * pair, because the record is never overwritten while it exists.
     */
    data object ForgetPair : CompanionAction
}

/** A button: works, or is disabled because the step line already explains why. */
data class OnboardingButton(
    val action: CompanionAction,
    val enabled: Boolean = true,
)

/** What the current step line says — one reason per state. */
sealed interface CompanionNotice {
    data object PermissionMissing : CompanionNotice
    data object PermissionDeniedForGood : CompanionNotice
    data object BluetoothOff : CompanionNotice
    data object NoBluetoothAdapter : CompanionNotice
    data object ReadyToConnect : CompanionNotice

    /** The search is running; [seconds] is its elapsed time (R47). */
    data class Searching(val seconds: Long) : CompanionNotice

    /** Nothing was found inside the 30 s window (R49). */
    data object SearchTimedOut : CompanionNotice

    /** The scan could not start at all; the screen says so instead of waiting. */
    data object ScanFailed : CompanionNotice

    /** Found, and the primary has not bonded yet: the rider acts there (R42, R43). */
    data class WaitingForBond(val peer: PairingPeer) : CompanionNotice

    /** Bonded; the subscription and `hello` are on their way. */
    data class Bonded(val peer: PairingPeer) : CompanionNotice

    /** The OS forgot a recorded pair: pair the phones again on the primary. */
    data class BondMissing(val peer: PairingPeer) : CompanionNotice

    /** The identity check passed and the stream is open. */
    data class Connected(val peer: PairingPeer) : CompanionNotice

    /** The phone that answered is not the recorded pair (INV-20). */
    data class ForeignPeer(val peer: PairingPeer) : CompanionNotice

    /** The handshake went unanswered inside its deadline; nothing is known (R43). */
    data class NoResponse(val peer: PairingPeer) : CompanionNotice

    /** The two apps speak different schema majors (ADR-005). */
    data object VersionMismatch : CompanionNotice
}

/**
 * Everything the model needs, and nothing platform-shaped: no `Context`, no
 * coroutines, no clock — time comes in as [nowMillis] so the search seconds and
 * the 30 s timeout are testable with a virtual clock.
 */
data class CompanionOnboardingInput(
    val capabilities: PlatformCapabilities,
    /** Which permissions [PermissionGateway.missing] reports; empty — all granted. */
    val missingPermissions: List<String> = emptyList(),
    /** The system dialog was already shown: otherwise a denial cannot be "for good". */
    val permissionsAsked: Boolean = false,
    /** `shouldShowRequestPermissionRationale` is true for at least one missing one. */
    val rationaleVisible: Boolean = false,
    val bluetooth: BluetoothStatus = BluetoothStatus.ON,
    val state: CompanionPairingState = CompanionPairingState.Idle,
    val nowMillis: Long = 0L,
    /** The search could not be started; the screen says so in one line. */
    val scanFailed: Boolean = false,
    /**
     * The numbers the screen applies. Passed in rather than read from the
     * constant, so a test can shrink the search window to one second and see
     * the same branch the device takes at thirty.
     */
    val limits: PairingLimits = PairingLimits(),
)

/** What the screen draws: a floor stop or the working pairing flow. */
sealed interface CompanionOnboardingState {

    /** Device below the app's own API floor: onboarding stops (INV-11). */
    data class Unsupported(val minimumApi: Int) : CompanionOnboardingState

    data class Ready(
        val current: CompanionStep,
        val steps: List<StepView>,
        val notice: CompanionNotice,
        val buttons: List<OnboardingButton>,
        /** Elapsed seconds of the running search; `null` when it is not running. */
        val searchingSeconds: Long? = null,
    ) : CompanionOnboardingState
}

/** What the single Connect tap does next, in order. */
sealed interface ConnectStep {

    /** Ask the system for these runtime permissions. */
    data class RequestPermissions(val permissions: List<String>) : ConnectStep

    /** Show the system "enable Bluetooth" request. */
    data object EnableBluetooth : ConnectStep

    /** Permissions are granted and the adapter is on: search. */
    data object StartSearch : ConnectStep

    /** A permanent denial: the only way left is the app settings screen. */
    data object OpenAppSettings : ConnectStep

    /** Nothing can be started: no adapter or a device below the floor. */
    data object Blocked : ConnectStep
}

/** API floor of `companion`: API 26 (E01-REQ-06, INV-11). */
const val COMPANION_MIN_API: Int = 26

/** Runtime permissions of step 1: scan and connect (E01-REQ-70). */
fun requiredPermissions(capabilities: PlatformCapabilities): List<String> =
    RuntimePermissions.forBle(setOf(BleAccess.SCAN, BleAccess.CONNECT), capabilities)

/** Builds the screen state from values; the single source of truth (R39..R50). */
fun companionOnboarding(input: CompanionOnboardingInput): CompanionOnboardingState {
    if (!input.capabilities.meetsApiFloor) return CompanionOnboardingState.Unsupported(COMPANION_MIN_API)

    val permissionsGranted = input.missingPermissions.isEmpty()
    val deniedForGood = !permissionsGranted && input.permissionsAsked && !input.rationaleVisible
    val current = currentStep(input, permissionsGranted)

    return CompanionOnboardingState.Ready(
        current = current,
        steps = stepViews(current),
        notice = noticeFor(input, current, deniedForGood),
        buttons = buttonsFor(input, current, deniedForGood),
        searchingSeconds = searchingSeconds(input),
    )
}

/**
 * The next system step of the single Connect tap.
 *
 * The activity asks this after every system result, so one tap walks through
 * permissions → Bluetooth → search without the rider hunting for menus (R39,
 * R44, R45, R46).
 */
fun nextConnectStep(input: CompanionOnboardingInput): ConnectStep {
    if (!input.capabilities.meetsApiFloor) return ConnectStep.Blocked
    if (input.missingPermissions.isNotEmpty()) {
        val deniedForGood = input.permissionsAsked && !input.rationaleVisible
        return if (deniedForGood) {
            ConnectStep.OpenAppSettings
        } else {
            ConnectStep.RequestPermissions(requiredPermissions(input.capabilities))
        }
    }
    return when (input.bluetooth) {
        BluetoothStatus.NO_ADAPTER -> ConnectStep.Blocked
        BluetoothStatus.OFF -> ConnectStep.EnableBluetooth
        BluetoothStatus.ON -> ConnectStep.StartSearch
    }
}

/** Seconds the search has been running, or `null` when no search is running (R47). */
private fun searchingSeconds(input: CompanionOnboardingInput): Long? {
    val searching = input.state as? CompanionPairingState.Searching ?: return null
    return (input.nowMillis - searching.startedAtMillis).coerceAtLeast(0L) / 1_000L
}

private fun currentStep(input: CompanionOnboardingInput, permissionsGranted: Boolean): CompanionStep = when {
    !permissionsGranted -> CompanionStep.Permissions
    input.bluetooth != BluetoothStatus.ON -> CompanionStep.Bluetooth
    input.state is CompanionPairingState.Connected -> CompanionStep.Connected
    input.state is CompanionPairingState.Bonded -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.WaitingForBond -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.BondMissing -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.NoResponse -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.IdentityMismatch -> CompanionStep.Found
    input.state is CompanionPairingState.VersionMismatch -> CompanionStep.Found
    else -> CompanionStep.Connect
}

private fun stepViews(current: CompanionStep): List<StepView> =
    CompanionStep.entries.map { step ->
        val status = when {
            current == CompanionStep.Connected -> StepStatus.Done
            step.number < current.number -> StepStatus.Done
            step == current -> StepStatus.Current
            else -> StepStatus.Pending
        }
        StepView(step, status)
    }

private fun buttonsFor(
    input: CompanionOnboardingInput,
    current: CompanionStep,
    deniedForGood: Boolean,
): List<OnboardingButton> = when (current) {
    CompanionStep.Permissions -> listOf(
        // A permanent denial cannot be cured by a dialog: the OS will not show it
        // again, so the button opens the app settings screen (E01-REQ-78, R46).
        if (deniedForGood) {
            OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.AppSettings))
        } else {
            OnboardingButton(CompanionAction.RequestPermissions(requiredPermissions(input.capabilities)))
        },
    )

    CompanionStep.Bluetooth ->
        if (input.bluetooth == BluetoothStatus.OFF) {
            listOf(OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.EnableBluetooth)))
        } else {
            emptyList()
        }

    // While the search runs there is no search button at all: a button that
    // ignores taps is exactly what R48 forbids. The line shows "Ищем… N с".
    // A scan that never started is not a search: it says so and offers Retry,
    // otherwise the rider would wait 30 s for a window that does not exist.
    CompanionStep.Connect -> when {
        input.scanFailed -> listOf(OnboardingButton(CompanionAction.Retry))

        input.state is CompanionPairingState.Searching -> {
            val searching = input.state as CompanionPairingState.Searching
            if (input.nowMillis - searching.startedAtMillis >= input.limits.searchTimeoutMillis) {
                listOf(OnboardingButton(CompanionAction.Retry))
            } else {
                emptyList()
            }
        }

        else -> listOf(OnboardingButton(CompanionAction.Connect))
    }

    // A stranger on the record or an incompatible build: two real ways out.
    // "Forget pair" is what makes the next handshake possible at all — the
    // record is never overwritten while it exists (ADR-006) — and Retry is the
    // one-tap version of the same thing when the other phone is the new one.
    CompanionStep.Found -> listOf(
        OnboardingButton(CompanionAction.ForgetPair),
        OnboardingButton(CompanionAction.Retry),
    )

    CompanionStep.ConfirmOnPrimary -> when (input.state) {
        // An unanswered handshake: the record may be right and the radio wrong,
        // so both exits are here (R43, INV-5).
        is CompanionPairingState.NoResponse -> listOf(
            OnboardingButton(CompanionAction.Retry),
            OnboardingButton(CompanionAction.ForgetPair),
        )

        is CompanionPairingState.BondMissing -> listOf(
            // Fallback: the system settings screen, if the dialog on the
            // primary never appeared or the rider prefers to pair by hand.
            OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.BluetoothSettings)),
            OnboardingButton(CompanionAction.Retry),
            OnboardingButton(CompanionAction.ForgetPair),
        )

        else -> emptyList()
    }

    CompanionStep.Connected -> emptyList()
}


private fun noticeFor(
    input: CompanionOnboardingInput,
    current: CompanionStep,
    deniedForGood: Boolean,
): CompanionNotice = when (current) {
    CompanionStep.Permissions ->
        if (deniedForGood) CompanionNotice.PermissionDeniedForGood else CompanionNotice.PermissionMissing

    CompanionStep.Bluetooth ->
        if (input.bluetooth == BluetoothStatus.NO_ADAPTER) {
            CompanionNotice.NoBluetoothAdapter
        } else {
            CompanionNotice.BluetoothOff
        }

    CompanionStep.Connect -> when {
        input.scanFailed -> CompanionNotice.ScanFailed
        input.state is CompanionPairingState.Searching -> {
            val searching = input.state as CompanionPairingState.Searching
            val seconds = (input.nowMillis - searching.startedAtMillis).coerceAtLeast(0L) / 1_000L
            if (input.nowMillis - searching.startedAtMillis >= input.limits.searchTimeoutMillis) {
                CompanionNotice.SearchTimedOut
            } else {
                CompanionNotice.Searching(seconds)
            }
        }

        else -> CompanionNotice.ReadyToConnect
    }

    CompanionStep.Found -> when (val state = input.state) {
        is CompanionPairingState.IdentityMismatch -> CompanionNotice.ForeignPeer(state.peer)
        CompanionPairingState.VersionMismatch -> CompanionNotice.VersionMismatch
        else -> CompanionNotice.ReadyToConnect
    }

    CompanionStep.ConfirmOnPrimary -> when (val state = input.state) {
        is CompanionPairingState.WaitingForBond -> CompanionNotice.WaitingForBond(state.peer)
        is CompanionPairingState.BondMissing -> CompanionNotice.BondMissing(state.peer)
        is CompanionPairingState.Bonded -> CompanionNotice.Bonded(state.peer)
        is CompanionPairingState.NoResponse -> CompanionNotice.NoResponse(state.peer)
        else -> CompanionNotice.ReadyToConnect
    }

    CompanionStep.Connected ->
        (input.state as? CompanionPairingState.Connected)?.let { CompanionNotice.Connected(it.peer) }
            ?: CompanionNotice.ReadyToConnect
}
