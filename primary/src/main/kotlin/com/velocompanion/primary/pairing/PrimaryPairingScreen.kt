package com.velocompanion.primary.pairing

import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.RuntimePermissions

/**
 * The pairing screen of `primary` as pure values (R37..R52, INV-5).
 *
 * Same reason as everywhere else in this app: half of the states cannot be seen
 * without two phones, so steps, buttons and refusal reasons are computed here and
 * the composable only draws them. There is one action on the screen at a time —
 * a step line and a button — and never a dialog over the data (INV-5).
 *
 * The whole flow starts from **one tap** on "Connect" ([nextConnectStep]): the
 * app asks for the missing permissions with the system dialog, asks the system
 * to enable Bluetooth, and only then starts advertising and waits.
 */

/** The six steps the rider walks through on the main phone. */
enum class PairingStep(val number: Int) {

    /** 1. Runtime permissions: advertise, connect, notifications. */
    Permissions(1),

    /** 2. Bluetooth is on. */
    Bluetooth(2),

    /** 3. Connect: advertise and wait for the handlebar phone. */
    Connect(3),

    /** 4. A phone on the bars was found; show it and pair it. */
    FoundDevice(4),

    /** 5. The system passkey dialog on both phones. */
    Bond(5),

    /** 6. Identity confirmed: connected. */
    Connected(6),
}

/** How a step looks in the list: done, current or still ahead. */
enum class PairingStepStatus {
    Done,
    Current,
    Pending,
}

/** One row of the step list. */
data class PairingStepView(
    val step: PairingStep,
    val status: PairingStepStatus,
)

/**
 * A system screen a button opens: a platform row, not a vague "something".
 *
 * The notification-listener screen is not here on purpose: the listener is
 * declared with the notification pipeline (E04), and a button leading into an
 * empty system list would be a lie.
 */
enum class PairingSystemScreen(val action: String) {

    /** `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`. */
    AppSettings("android.settings.APPLICATION_DETAILS_SETTINGS"),

    /** `BluetoothAdapter.ACTION_REQUEST_ENABLE`. */
    EnableBluetooth("android.bluetooth.adapter.action.REQUEST_ENABLE"),
}

/** What a button does. */
sealed interface PairingAction {

    /** One tap that drives permissions, Bluetooth and the search in order. */
    data object Connect : PairingAction

    /** Search again after an empty result (R50). */
    data object Retry : PairingAction

    /** Pair the found phone: `createBond()` on our side (R42). */
    data object Pair : PairingAction

    /** Forget the recorded pair so another phone may be recorded (ADR-006). */
    data object ForgetPair : PairingAction

    /** The system runtime-permission dialog. */
    data class RequestPermissions(val permissions: List<String>) : PairingAction

    /** Open a system screen. */
    data class OpenSystemScreen(val screen: PairingSystemScreen) : PairingAction
}

/**
 * A button that works.
 *
 * There is no enabled flag on purpose: a button that exists and ignores taps is
 * what R48 forbids, so a step either offers an action or offers none at all.
 */
data class PairingButton(
    val action: PairingAction,
    /** The step's main action is the accent button; the rest are outlined. */
    val primary: Boolean = false,
)

/** What the current step line says — one reason per state. */
sealed interface PairingNotice {
    data object PermissionMissing : PairingNotice
    data object PermissionDeniedForGood : PairingNotice
    data object BluetoothOff : PairingNotice
    data object NoBluetoothAdapter : PairingNotice
    data object ReadyToConnect : PairingNotice
    data object Searching : PairingNotice
    data object SearchTimedOut : PairingNotice
    data class Found(val peer: PairingPeer) : PairingNotice
    data class Bonding(val peer: PairingPeer) : PairingNotice
    data class CheckingIdentity(val peer: PairingPeer) : PairingNotice
    data class BondFailed(val peer: PairingPeer) : PairingNotice
    data class Connected(val peer: PairingPeer) : PairingNotice
    data class IdentityMismatch(val peer: PairingPeer) : PairingNotice
    data class NoResponse(val peer: PairingPeer) : PairingNotice
    data class VersionMismatch(val peer: PairingPeer) : PairingNotice
}

/**
 * Everything the model needs, and nothing platform-shaped: no `Context`, no
 * coroutines, no clock. The test builds this by hand.
 */
data class PairingScreenInput(
    val capabilities: PlatformCapabilities,
    val missingPermissions: List<String>,
    val permissionsAsked: Boolean,
    val rationaleVisible: Boolean,
    val bluetooth: BluetoothStatus,
    val state: PairingState,
    val pairKnown: Boolean,
    val nowMillis: Long,
    /**
     * The numbers the screen applies; passed in, so a test can shrink the search
     * window to one second and hit the same branch the device hits at thirty.
     */
    val limits: PairingLimits = PairingLimits(),
)

/** What the screen draws: a floor stop or the working pairing flow. */
sealed interface PairingScreenState {

    /** Device below the app's own API floor: onboarding stops (INV-11). */
    data class Unsupported(val minimumApi: Int) : PairingScreenState

    data class Ready(
        val current: PairingStep,
        val steps: List<PairingStepView>,
        val notice: PairingNotice,
        val buttons: List<PairingButton>,
        /** Elapsed seconds of the running search; `null` when it is not running. */
        val searchingSeconds: Long? = null,
    ) : PairingScreenState
}

/** What the single Connect tap does next, in order. */
sealed interface ConnectStep {

    /** Ask the system for these runtime permissions. */
    data class RequestPermissions(val permissions: List<String>) : ConnectStep

    /** Show the system "enable Bluetooth" request. */
    data object EnableBluetooth : ConnectStep

    /** Permissions are granted and the adapter is on: advertise and wait. */
    data object StartSearch : ConnectStep

    /** A permanent denial: the only way left is the app settings screen. */
    data object OpenAppSettings : ConnectStep

    /** Nothing can be started: no adapter or a device below the floor. */
    data object Blocked : ConnectStep
}

/** API floor of `primary` (E01-REQ-07, INV-11). */
const val PRIMARY_MIN_API: Int = 29

/** Runtime permissions of step 1: advertise, connect and notifications. */
fun primaryRequiredPermissions(capabilities: PlatformCapabilities): List<String> =
    RuntimePermissions.forBle(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT), capabilities) +
        RuntimePermissions.forNotifications(capabilities)

/** Builds the screen state from values; the single source of truth. */
fun pairingScreen(input: PairingScreenInput): PairingScreenState {
    if (!input.capabilities.meetsApiFloor) return PairingScreenState.Unsupported(PRIMARY_MIN_API)

    val permissionsGranted = input.missingPermissions.isEmpty()
    val deniedForGood = !permissionsGranted && input.permissionsAsked && !input.rationaleVisible
    val current = currentStep(input, permissionsGranted)

    return PairingScreenState.Ready(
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
 * permissions → Bluetooth → advertising without the rider hunting for menus.
 */
fun nextConnectStep(input: PairingScreenInput): ConnectStep {
    if (!input.capabilities.meetsApiFloor) return ConnectStep.Blocked
    if (input.missingPermissions.isNotEmpty()) {
        val deniedForGood = input.permissionsAsked && !input.rationaleVisible
        return if (deniedForGood) {
            ConnectStep.OpenAppSettings
        } else {
            ConnectStep.RequestPermissions(primaryRequiredPermissions(input.capabilities))
        }
    }
    return when (input.bluetooth) {
        BluetoothStatus.NO_ADAPTER -> ConnectStep.Blocked
        BluetoothStatus.OFF -> ConnectStep.EnableBluetooth
        BluetoothStatus.ON -> ConnectStep.StartSearch
    }
}

/** Elapsed seconds of the rider-facing search, or null when it is not running. */
private fun searchingSeconds(input: PairingScreenInput): Long? {
    val state = input.state as? PairingState.Searching ?: return null
    return (input.nowMillis - state.startedAtMillis).coerceAtLeast(0L) / 1_000L
}

private fun currentStep(input: PairingScreenInput, permissionsGranted: Boolean): PairingStep = when {
    !permissionsGranted -> PairingStep.Permissions
    input.bluetooth != BluetoothStatus.ON -> PairingStep.Bluetooth
    input.state is PairingState.Connected -> PairingStep.Connected
    input.state is PairingState.Found -> PairingStep.FoundDevice
    input.state is PairingState.Bonding -> PairingStep.Bond
    input.state is PairingState.Bonded -> PairingStep.Bond
    input.state is PairingState.BondFailed -> PairingStep.FoundDevice
    input.state is PairingState.IdentityMismatch -> PairingStep.FoundDevice
    input.state is PairingState.VersionMismatch -> PairingStep.FoundDevice
    input.state is PairingState.NoResponse -> PairingStep.Bond
    else -> PairingStep.Connect
}

private fun stepViews(current: PairingStep): List<PairingStepView> =
    PairingStep.entries.map { step ->
        val status = when {
            current == PairingStep.Connected -> PairingStepStatus.Done
            step.number < current.number -> PairingStepStatus.Done
            step == current -> PairingStepStatus.Current
            else -> PairingStepStatus.Pending
        }
        PairingStepView(step, status)
    }

private fun noticeFor(
    input: PairingScreenInput,
    current: PairingStep,
    deniedForGood: Boolean,
): PairingNotice = when (current) {
    PairingStep.Permissions ->
        if (deniedForGood) PairingNotice.PermissionDeniedForGood else PairingNotice.PermissionMissing

    PairingStep.Bluetooth ->
        if (input.bluetooth == BluetoothStatus.NO_ADAPTER) {
            PairingNotice.NoBluetoothAdapter
        } else {
            PairingNotice.BluetoothOff
        }

    PairingStep.Connect -> when (val state = input.state) {
        is PairingState.Searching ->
            if (input.nowMillis - state.startedAtMillis >= input.limits.searchTimeoutMillis) {
                PairingNotice.SearchTimedOut
            } else {
                PairingNotice.Searching
            }

        else -> PairingNotice.ReadyToConnect
    }

    PairingStep.FoundDevice -> when (val state = input.state) {
        is PairingState.Found -> PairingNotice.Found(state.peer)
        is PairingState.BondFailed -> PairingNotice.BondFailed(state.peer)
        is PairingState.IdentityMismatch -> PairingNotice.IdentityMismatch(state.peer)
        is PairingState.VersionMismatch -> PairingNotice.VersionMismatch(state.peer)
        else -> PairingNotice.ReadyToConnect
    }

    PairingStep.Bond -> when (val state = input.state) {
        is PairingState.Bonding -> PairingNotice.Bonding(state.peer)
        is PairingState.Bonded -> PairingNotice.CheckingIdentity(state.peer)
        is PairingState.NoResponse -> PairingNotice.NoResponse(state.peer)
        is PairingState.Connected -> PairingNotice.Connected(state.peer)
        else -> PairingNotice.ReadyToConnect
    }

    PairingStep.Connected ->
        (input.state as? PairingState.Connected)?.let { PairingNotice.Connected(it.peer) }
            ?: PairingNotice.ReadyToConnect
}

private fun buttonsFor(
    input: PairingScreenInput,
    current: PairingStep,
    deniedForGood: Boolean,
): List<PairingButton> = when (current) {
    PairingStep.Permissions -> listOf(
        if (deniedForGood) {
            PairingButton(PairingAction.OpenSystemScreen(PairingSystemScreen.AppSettings), primary = true)
        } else {
            PairingButton(
                PairingAction.RequestPermissions(primaryRequiredPermissions(input.capabilities)),
                primary = true,
            )
        },
    )

    PairingStep.Bluetooth ->
        if (input.bluetooth == BluetoothStatus.OFF) {
            listOf(PairingButton(PairingAction.OpenSystemScreen(PairingSystemScreen.EnableBluetooth), primary = true))
        } else {
            emptyList()
        }

    // While the search runs there is no button at all: a button that ignores taps
    // is exactly what R48 forbids. The line shows "Searching… N s" instead.
    PairingStep.Connect -> when (val state = input.state) {
        is PairingState.Searching ->
            if (input.nowMillis - state.startedAtMillis >= input.limits.searchTimeoutMillis) {
                listOf(PairingButton(PairingAction.Retry, primary = true))
            } else {
                emptyList()
            }

        else -> listOf(PairingButton(PairingAction.Connect, primary = true))
    }

    // Another phone is never paired over the existing record: the rider has to
    // forget the pair first, so the only action here is that one.
    PairingStep.FoundDevice -> when (input.state) {
        // Another phone is never paired over the existing record, and an
        // incompatible build must not become one: forgetting the pair is the
        // only way on, so it is offered even when the record is unknown here —
        // the handlebar phone holds its own copy.
        is PairingState.IdentityMismatch,
        is PairingState.VersionMismatch,
        -> listOf(PairingButton(PairingAction.ForgetPair, primary = true))

        else -> buildList {
            add(PairingButton(PairingAction.Pair, primary = true))
            if (input.pairKnown) add(PairingButton(PairingAction.ForgetPair))
        }
    }

    // A silent peer gets the same two exits as a failed bond: try the bond again
    // (the link may simply need the rider to look at both phones) or start over.
    PairingStep.Bond -> when (input.state) {
        is PairingState.BondFailed,
        is PairingState.NoResponse,
        -> buildList {
            add(PairingButton(PairingAction.Pair, primary = true))
            add(PairingButton(PairingAction.ForgetPair))
        }

        else -> emptyList()
    }

    PairingStep.Connected -> emptyList()
}


