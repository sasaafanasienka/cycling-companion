package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.link.LinkStartFailure
import com.velocompanion.primary.link.LinkStartResult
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

/** The seven steps the rider walks through on the main phone. */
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

    /** 7. Data flows: the peer's frame `CCCD` subscription is in place. */
    Data(7),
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
 * Что показывает свёрнутая строка «Диагностика» на этом телефоне (INV-5).
 *
 * Тот же смысл, что на руле, но факты свои: вместо состояния поиска — состояние
 * рекламы. Вопрос «работает или нет?» должен иметь ответ на самом телефоне, без
 * `logcat` и без второго телефона: версия Android, адаптер, разрешения, реклама,
 * адрес из записи пары, код последней ошибки от системы.
 */
data class PairingDiagnostics(
    val androidVersion: String,
    val bluetooth: BluetoothStatus,
    val permissions: DiagnosticPermissions,
    val radio: DiagnosticRadio,
    /** Адрес из записи пары; `null` — пары ещё нет. */
    val recordedAddress: String?,
    val lastErrorCode: Int? = null,
    val lastErrorCause: LinkStartFailure? = null,
    /** Чем кончился identity-обмен — по одному скриншоту (R43). */
    val identity: DiagnosticIdentity = DiagnosticIdentity(),
    /** Последние восемь событий линка с монотонными миллисекундами (INV-5). */
    val events: List<String> = emptyList(),
)

/**
 * Факты identity-обмена для строки «Identity» (R43, INV-5).
 *
 * Владелец присылает один скриншот вместо `logcat`, поэтому значения — это
 * ровно те вопросы, по которым видно место обрыва: дошло ли объявление
 * (`ANNOUNCE`), сколько раз руль прочитал `IDENTITY`, каким был вердикт, есть ли
 * системный bond и подписался ли пир на кадры. «Подписки нет» и «identity не
 * сошлась» — два разных факта: рукопожатие больше не висит на нотификациях.
 */
data class DiagnosticIdentity(
    /** `true` — объявление пира с `deviceId` дошло до этого телефона. */
    val announced: Boolean = false,
    /** Сколько раз пир прочитал `IDENTITY`. */
    val identityReads: Int = 0,
    /** Вердикт, который отдаёт `IDENTITY`; `null`-состояние — `Pending`. */
    val verdict: IdentityVerdict = IdentityVerdict.Pending,
    /** `true` — ОС подтвердила системный bond с этим телефоном. */
    val bonded: Boolean = false,
    /** `true` — руль подписался на характеристику кадров: данные пойдут. */
    val subscribed: Boolean = false,
)

/**
 * Строка «Identity» одной строкой текста.
 *
 * Собирается здесь, а не в composable, чтобы её можно было проверить на JVM:
 * это единственное место, где владелец читает причину обрыва.
 */
fun identityDiagnosticsText(identity: DiagnosticIdentity): String = buildString {
    append(verdictWord(identity.verdict))
    append(" · объявление: ").append(if (identity.announced) "есть" else "нет")
    append(" · чтений ").append(identity.identityReads)
    append(" · bond: ").append(if (identity.bonded) "есть" else "нет")
    append(" · подписка на кадры: ").append(if (identity.subscribed) "есть" else "нет")
}

/** Вердикт identity словами, без кодов на экране. */
private fun verdictWord(verdict: IdentityVerdict): String = when (verdict) {
    IdentityVerdict.Ok -> "сошлась"
    IdentityVerdict.PeerMismatch -> "чужой телефон"
    IdentityVerdict.VersionMismatch -> "версии несовместимы"
    IdentityVerdict.Pending -> "нет ответа"
}

/** Разрешения для диагностики: выданы все или перечислены недостающие. */
data class DiagnosticPermissions(val missing: List<DiagnosticPermission>) {
    val granted: Boolean get() = missing.isEmpty()
}

/** Недостающее разрешение словами райдера, а не именем из `Manifest`. */
enum class DiagnosticPermission { BLUETOOTH, LOCATION, NOTIFICATIONS, OTHER }

/** Состояние радио одной строкой: реклама, связь, отказ или ничего. */
enum class DiagnosticRadio {

    /** Ничего не запущено: райдер ещё не нажал «Подключиться». */
    IDLE,

    /** Реклама идёт и мы ждём руль (`LinkState.Connecting`). */
    ADVERTISING,

    /** Связь есть. */
    LINK_UP,

    /** Реклама была и остановилась: разрыв или таймаут. */
    STOPPED,

    /** Система отказала в рекламе; причина — в [PairingDiagnostics.lastErrorCause]. */
    REFUSED,
}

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

    /**
     * `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`: the rider opens
     * the system screen themselves (E01-REQ-87/89). The restricted request
     * permission and action are never declared or called (E01-INV-4).
     */
    BatteryOptimization("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"),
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

/**
 * Rider-facing copy and navigation of the «Интернет для руля» card
 * (E06-REQ-29..32, ADR-012).
 *
 * The card explains what to enable on the primary and only offers one system
 * screen: the tethering settings, or the wireless settings on a ROM that does
 * not have the first one. It never enables tethering, toggles a radio or changes
 * a network setting; the rider does that on the system screen.
 */
object TetheringGuidance {

    const val TITLE: String = "Интернет для руля"

    const val TEXT: String =
        "Включите Bluetooth-тетеринг в системных настройках основного телефона — руль получит интернет для карты. Приложение только открывает настройки и само ничего не включает."

    const val ACTION_LABEL: String = "Открыть настройки тетеринга"

    /** Same value as `Settings.ACTION_TETHER_SETTINGS`. */
    const val ACTION_TETHER_SETTINGS: String = "android.settings.TETHER_SETTINGS"

    /** Same value as `Settings.ACTION_WIRELESS_SETTINGS`, the firmware fallback. */
    const val ACTION_WIRELESS_SETTINGS: String = "android.settings.WIRELESS_SETTINGS"

    /**
     * The one action the card offers, or `null` when the ROM has neither screen.
     *
     * [launch] tries to open an action and reports whether the system accepted
     * it; the pure function keeps the order (tethering, else wireless) testable
     * on the JVM and never changes a setting itself.
     */
    fun openSettings(launch: (String) -> Boolean): String? {
        if (launch(ACTION_TETHER_SETTINGS)) return ACTION_TETHER_SETTINGS
        if (launch(ACTION_WIRELESS_SETTINGS)) return ACTION_WIRELESS_SETTINGS
        return null
    }
}

/** What the current step line says — one reason per state. */
sealed interface PairingNotice {
    data object PermissionMissing : PairingNotice
    data object PermissionDeniedForGood : PairingNotice
    data object BluetoothOff : PairingNotice
    data object NoBluetoothAdapter : PairingNotice
    data object ReadyToConnect : PairingNotice
    data object Searching : PairingNotice
    data object SearchTimedOut : PairingNotice

    /**
     * The OS refused to advertise; [cause] is what the screen names.
     *
     * A refusal is not a search that found nothing: the radio never came up, so
     * the line says why and offers Retry instead of counting seconds (R41, R42).
     */
    data class AdvertisingRefused(val cause: LinkStartFailure) : PairingNotice

    data class Found(val peer: PairingPeer) : PairingNotice
    data class Bonding(val peer: PairingPeer) : PairingNotice
    /** Bonded and checking; [seconds] — since when. */
    data class CheckingIdentity(val peer: PairingPeer, val seconds: Long? = null) : PairingNotice
    data class BondFailed(val peer: PairingPeer) : PairingNotice
    data class Connected(val peer: PairingPeer) : PairingNotice

    /**
     * The link is up and identity is confirmed, but the peer never subscribed to
     * frames (INV-5). [code] is the GATT status of the refusal, or `null` when the
     * subscription simply never happened. Never says "handshake": the pair is fine.
     */
    data class LinkUpNoData(val peer: PairingPeer, val code: Int? = null) : PairingNotice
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
     * The OS refused to advertise, with its code; `null` — the last attempt was
     * accepted. A value instead of a `Boolean` because «слишком много реклам»,
     * an internal failure and a too-large packet need three different answers.
     */
    val advertiseRefusal: LinkStartResult.Refused? = null,
    /** What the transport is doing right now; the diagnostics line shows it. */
    val linkStage: LinkState = LinkState.Idle,
    /** The address the pair record holds, for the diagnostics line; `null` — no pair. */
    val recordedAddress: String? = null,
    /**
     * Seconds of the running identity check; `null` — nothing is being checked.
     *
     * A value rather than a flag, because the screen shows the seconds and the
     * spinner only while this is non-null: an error state has no progress at all.
     */
    val identitySeconds: Long? = null,
    /** Facts of the identity exchange for the diagnostics row (R43, INV-5). */
    val identity: DiagnosticIdentity = DiagnosticIdentity(),
    /** The last eight link events, oldest first; empty until the link did something. */
    val events: List<String> = emptyList(),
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
        /** Facts for the collapsible «Диагностика» block; never blocks anything. */
        val diagnostics: PairingDiagnostics,
        /**
         * `true` while the identity exchange is running: the screen draws the
         * indeterminate spinner next to the seconds and nothing else.
         */
        val identityInProgress: Boolean = false,
        /** Seconds of the identity check, or `null` when it is not running. */
        val identitySeconds: Long? = null,
        /**
         * The terminal battery step: only opens the system screen and explains
         * vendor settings as text (E01-REQ-87/89); it never blocks pairing or
         * the ride screen.
         */
        val batteryAction: PairingAction = PairingAction.OpenSystemScreen(
            PairingSystemScreen.BatteryOptimization,
        ),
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

/**
 * Runtime permissions of step 1: advertise, connect, notifications and location.
 *
 * Location is asked here because the ride stream on `primary` uses
 * `LocationManager` and the location foreground-service type (E01-REQ-63..69,
 * 82). Denial does not block pairing or the ride screen: the stream degrades to
 * speed 0 and frozen distance with an explicit no-fix state (INV-5).
 */
fun primaryRequiredPermissions(capabilities: PlatformCapabilities): List<String> =
    RuntimePermissions.forBle(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT), capabilities) +
        RuntimePermissions.forNotifications(capabilities) +
        listOf(
            RuntimePermissions.ACCESS_FINE_LOCATION,
            RuntimePermissions.ACCESS_COARSE_LOCATION,
        )

/** Builds the screen state from values; the single source of truth. */
fun pairingScreen(input: PairingScreenInput): PairingScreenState {
    if (!input.capabilities.meetsApiFloor) return PairingScreenState.Unsupported(PRIMARY_MIN_API)

    val permissionsGranted = input.missingPermissions.isEmpty()
    val deniedForGood = !permissionsGranted && input.permissionsAsked && !input.rationaleVisible
    val current = currentStep(input, permissionsGranted)
    // Progress belongs to the checking state and nowhere else: an error state with
    // a spinner is a screen that claims work it is not doing.
    val identitySeconds = if (input.state is PairingState.CheckingIdentity) input.identitySeconds else null

    return PairingScreenState.Ready(
        current = current,
        steps = stepViews(
            current = current,
            connected = input.state is PairingState.Connected,
            dataMissing = input.state is PairingState.LinkUpNoData,
        ),
        notice = noticeFor(input, current, deniedForGood),
        buttons = buttonsFor(input, current, deniedForGood),
        searchingSeconds = searchingSeconds(input),
        diagnostics = diagnosticsFor(input),
        identityInProgress = identitySeconds != null,
        identitySeconds = identitySeconds,
    )
}

/**
 * Facts for the «Диагностика» line (INV-5): no platform call, no formatting.
 *
 * Every value is one the model already was given, so the block cannot disagree
 * with the screen above it, and a JVM test reads it without a radio.
 */
fun diagnosticsFor(input: PairingScreenInput): PairingDiagnostics = PairingDiagnostics(
    androidVersion = input.capabilities.androidVersion,
    bluetooth = input.bluetooth,
    permissions = DiagnosticPermissions(
        missing = input.missingPermissions.map(::diagnosticPermission).distinct(),
    ),
    radio = when {
        input.advertiseRefusal != null -> DiagnosticRadio.REFUSED
        input.linkStage is LinkState.Connecting -> DiagnosticRadio.ADVERTISING
        input.linkStage is LinkState.Live -> DiagnosticRadio.LINK_UP
        input.linkStage is LinkState.Lost -> DiagnosticRadio.STOPPED
        else -> DiagnosticRadio.IDLE
    },
    recordedAddress = input.recordedAddress,
    lastErrorCode = input.advertiseRefusal?.code,
    lastErrorCause = input.advertiseRefusal?.cause,
    identity = input.identity,
    events = input.events,
)

/** Имя разрешения платформы — в слово, которое райдер поймёт в диагностике. */
fun diagnosticPermission(name: String): DiagnosticPermission = when (name) {
    RuntimePermissions.BLUETOOTH_SCAN,
    RuntimePermissions.BLUETOOTH_ADVERTISE,
    RuntimePermissions.BLUETOOTH_CONNECT,
    -> DiagnosticPermission.BLUETOOTH

    RuntimePermissions.ACCESS_FINE_LOCATION,
    RuntimePermissions.ACCESS_COARSE_LOCATION,
    -> DiagnosticPermission.LOCATION
    RuntimePermissions.POST_NOTIFICATIONS -> DiagnosticPermission.NOTIFICATIONS
    else -> DiagnosticPermission.OTHER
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
    // A refused advertise is not a search: seconds next to "реклама не идёт"
    // would claim progress that does not exist.
    if (input.advertiseRefusal != null) return null
    val state = input.state as? PairingState.Searching ?: return null
    return (input.nowMillis - state.startedAtMillis).coerceAtLeast(0L) / 1_000L
}

private fun currentStep(input: PairingScreenInput, permissionsGranted: Boolean): PairingStep = when {
    !permissionsGranted -> PairingStep.Permissions
    input.bluetooth != BluetoothStatus.ON -> PairingStep.Bluetooth
    input.state is PairingState.Connected -> PairingStep.Connected
    // The link is up and the pair is ours; only the frames are missing. That is
    // its own step, so «Подключено» is never the open step next to the data error.
    input.state is PairingState.LinkUpNoData -> PairingStep.Data
    input.state is PairingState.Found -> PairingStep.FoundDevice
    input.state is PairingState.Bonding -> PairingStep.Bond
    input.state is PairingState.CheckingIdentity -> PairingStep.Bond
    input.state is PairingState.BondFailed -> PairingStep.FoundDevice
    input.state is PairingState.IdentityMismatch -> PairingStep.FoundDevice
    input.state is PairingState.VersionMismatch -> PairingStep.FoundDevice
    input.state is PairingState.NoResponse -> PairingStep.Bond
    else -> PairingStep.Connect
}

private fun stepViews(
    current: PairingStep,
    connected: Boolean,
    dataMissing: Boolean,
): List<PairingStepView> =
    PairingStep.entries.map { step ->
        val status = when {
            connected -> PairingStepStatus.Done
            // The link is up but its data is not: «Подключено» has not happened
            // in the rider's sense yet, and the open step is «Данные идут».
            dataMissing && step == PairingStep.Connected -> PairingStepStatus.Pending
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

    // The refusal wins over the window: while advertising is refused the state
    // still counts the search, and «Ищем…» would be a lie.
    PairingStep.Connect -> when {
        input.advertiseRefusal != null ->
            PairingNotice.AdvertisingRefused(input.advertiseRefusal.cause)

        else -> when (val state = input.state) {
            is PairingState.Searching ->
                if (input.nowMillis - state.startedAtMillis >= input.limits.searchTimeoutMillis) {
                    PairingNotice.SearchTimedOut
                } else {
                    PairingNotice.Searching
                }

            else -> PairingNotice.ReadyToConnect
        }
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
        is PairingState.CheckingIdentity -> PairingNotice.CheckingIdentity(state.peer, input.identitySeconds)
        is PairingState.NoResponse -> PairingNotice.NoResponse(state.peer)
        is PairingState.Connected -> PairingNotice.Connected(state.peer)
        else -> PairingNotice.ReadyToConnect
    }

    PairingStep.Connected -> when (val state = input.state) {
        is PairingState.Connected -> PairingNotice.Connected(state.peer)
        else -> PairingNotice.ReadyToConnect
    }

    PairingStep.Data -> when (val state = input.state) {
        is PairingState.LinkUpNoData -> PairingNotice.LinkUpNoData(state.peer, state.code)
        else -> PairingNotice.ReadyToConnect
    }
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
    // A refused advertise is not a search either: the radio never came up, so
    // Retry is the one real action and it is offered at once.
    PairingStep.Connect -> when {
        input.advertiseRefusal != null -> listOf(PairingButton(PairingAction.Retry, primary = true))

        else -> when (val state = input.state) {
            is PairingState.Searching ->
                if (input.nowMillis - state.startedAtMillis >= input.limits.searchTimeoutMillis) {
                    listOf(PairingButton(PairingAction.Retry, primary = true))
                } else {
                    emptyList()
                }

            else -> listOf(PairingButton(PairingAction.Connect, primary = true))
        }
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

    // A silent peer gets the same two exits as a failed bond: one fresh identity
    // window on the live link, or start over from the record. Both are real
    // actions, no dead button (R48).
    PairingStep.Bond -> when (input.state) {
        is PairingState.NoResponse -> buildList {
            add(PairingButton(PairingAction.Retry, primary = true))
            add(PairingButton(PairingAction.ForgetPair))
        }

        is PairingState.BondFailed -> buildList {
            add(PairingButton(PairingAction.Pair, primary = true))
            add(PairingButton(PairingAction.ForgetPair))
        }

        else -> emptyList()
    }

    PairingStep.Connected -> emptyList()

    // The data state: the pair is fine, so reconnecting (which makes the bars
    // write its `CCCD` again) is the one real retry here, next to forgetting.
    PairingStep.Data ->
        if (input.state is PairingState.LinkUpNoData) {
            buildList {
                add(PairingButton(PairingAction.Retry, primary = true))
                add(PairingButton(PairingAction.ForgetPair))
            }
        } else {
            emptyList()
        }
}


