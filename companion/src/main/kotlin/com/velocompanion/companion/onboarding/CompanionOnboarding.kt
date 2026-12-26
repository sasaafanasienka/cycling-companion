package com.velocompanion.companion.onboarding

import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.link.AutoConnectBlockReason
import com.velocompanion.companion.link.AutoConnectMode
import com.velocompanion.companion.link.AutoConnectPhase
import com.velocompanion.companion.link.AutoConnectSnapshot
import com.velocompanion.companion.link.LinkStartFailure
import com.velocompanion.companion.link.LinkStartResult
import com.velocompanion.companion.network.NetworkObservation
import com.velocompanion.companion.network.NetworkSnapshot
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.IdentityVerdict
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

/** The seven steps the rider walks through on the bars. */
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

    /** 6. Identity confirmed and the link is connected. */
    Connected(6),

    /** 7. Data flows: the frame `CCCD` subscription is in place. */
    Data(7),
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
 * Что показывает свёрнутая строка «Диагностика» (R39..R50, INV-5).
 *
 * Вопрос райдера — «ищет или не ищет?» — раньше решался только `logcat` и
 * догадками. Здесь те же факты, что видит код: версия Android, адаптер,
 * разрешения, состояние поиска, адрес из записи пары и код последней ошибки.
 * Это значения, а не текст на экране: строки собирает `CompanionActivity`, а
 * проверяются они на JVM.
 *
 * Блок свёрнут по умолчанию и открывается мелкой строкой: он не мешает
 * сопряжению и никогда не становится диалогом.
 */
data class PairingDiagnostics(
    val androidVersion: String,
    val bluetooth: BluetoothStatus,
    val permissions: DiagnosticPermissions,
    /** Что делает радио: поиск, связь, отказ или ничего. */
    val radio: DiagnosticRadio,
    /** Адрес из записи пары; `null` — пары ещё нет. */
    val recordedAddress: String?,
    /** Код последней ошибки от платформы; `null` — ошибок не было. */
    val lastErrorCode: Int? = null,
    val lastErrorCause: LinkStartFailure? = null,
    /** Чем кончился identity-обмен — по одному скриншоту (R43). */
    val identity: DiagnosticIdentity = DiagnosticIdentity(),
    /** Автоподключение: режим, следующее время повтора и номер попытки. */
    val autoConnect: AutoConnectDiagnostics = AutoConnectDiagnostics(),
    /** Последние восемь событий линка с монотонными миллисекундами (INV-5). */
    val events: List<String> = emptyList(),
    /** Сеть руля: состояние, предпочитаемый транспорт, доступность наблюдения (E06-REQ-14). */
    val network: NetworkSnapshot = NetworkSnapshot(),
)

/** Auto-connect facts for the diagnostics row: next retry time and mode. */
data class AutoConnectDiagnostics(
    val active: Boolean = false,
    val phase: AutoConnectPhase = AutoConnectPhase.Inactive,
    val mode: AutoConnectMode? = null,
    val retryInSeconds: Long? = null,
    val attempt: Int = 0,
    val scanWindowsUsed: Int = 0,
)

/** One line for «Диагностика»: mode, next retry and attempt, no platform jargon. */
fun autoConnectDiagnosticsText(diagnostics: AutoConnectDiagnostics): String {
    if (!diagnostics.active) return "автоподключение не запущено"
    val phaseText = when (val phase = diagnostics.phase) {
        is AutoConnectPhase.Connecting -> "подключаемся"
        is AutoConnectPhase.Waiting -> "ждём повтора"
        is AutoConnectPhase.Scanning -> "окно скана"
        is AutoConnectPhase.Connected -> "подключено"
        is AutoConnectPhase.Blocked -> "заблокировано"
        is AutoConnectPhase.Stopped -> "остановлено"
        is AutoConnectPhase.NeedsPairing -> "нужно сопряжение"
        AutoConnectPhase.Inactive -> "не запущено"
    }
    val modeText = when (diagnostics.mode) {
        AutoConnectMode.AUTO_CONNECT -> "autoConnect"
        AutoConnectMode.SCAN -> "скан"
        null -> "нет"
    }
    return buildString {
        append(phaseText)
        append(" · режим: ").append(modeText)
        diagnostics.retryInSeconds?.let { append(" · повтор через ").append(it).append(" с") }
        append(" · попытка ").append(diagnostics.attempt)
        append(" · окон скана ").append(diagnostics.scanWindowsUsed)
    }
}

/**
 * Факты identity-обмена для строки «Identity» (R43, INV-5).
 *
 * Владелец присылает один скриншот вместо `logcat`, поэтому значения — это
 * ровно те четыре вопроса, по которым видно место обрыва: ушло ли объявление
 * (`ANNOUNCE`) и сколько раз, ответило ли чтение (`IDENTITY`), каким был вердикт,
 * есть ли системный bond и приняла ли ОС подписку на кадры. Рукопожатие больше
 * не висит на нотификациях, поэтому «подписки нет» и «identity не сошлась» —
 * два разных факта, а не одно «не ответил».
 */
data class DiagnosticIdentity(
    /** Сколько записей `ANNOUNCE` реально ушло за этот запуск, с повторами. */
    val announceWrites: Int = 0,
    /** Сколько чтений `IDENTITY` завершилось. */
    val identityReads: Int = 0,
    /** Вердикт последнего чтения; `null` — чтения ещё не было. */
    val verdict: IdentityVerdict? = null,
    /** `true` — ОС подтвердила системный bond с этим телефоном. */
    val bonded: Boolean = false,
    /** `true` — подписка на характеристику кадров принята: данные пойдут. */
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
    append(" · объявлений ").append(identity.announceWrites)
    append(" · чтений ").append(identity.identityReads)
    append(" · bond: ").append(if (identity.bonded) "есть" else "нет")
    append(" · подписка на кадры: ").append(if (identity.subscribed) "есть" else "нет")
}

/** Вердикт identity словами, без кодов на экране. */
private fun verdictWord(verdict: IdentityVerdict?): String = when (verdict) {
    IdentityVerdict.Ok -> "сошлась"
    IdentityVerdict.PeerMismatch -> "чужой телефон"
    IdentityVerdict.VersionMismatch -> "версии несовместимы"
    IdentityVerdict.Pending, null -> "нет ответа"
}

/**
 * Строка «Сеть» в диагностике: состояние и предпочитаемый транспорт
 * (E06-REQ-14, AD-12). Токены те же, что в журнале `network`, поэтому
 * скриншот диагностики, экспорт журнала и G8 говорят на одном языке.
 * Явный отказ платформы в наблюдении добавляет причину, а не прячется за
 * `unknown` (E06-REQ-21).
 */
fun networkDiagnosticsText(network: NetworkSnapshot): String = buildString {
    append("состояние: ").append(network.state.wire)
    append(" · транспорт: ").append(network.transport.wire)
    val unavailable = network.observation as? NetworkObservation.Unavailable
    if (unavailable != null) {
        append(" · наблюдение недоступно: ").append(unavailable.reason)
    }
}

/** Разрешения для диагностики: выданы все или перечислены недостающие. */
data class DiagnosticPermissions(val missing: List<DiagnosticPermission>) {
    val granted: Boolean get() = missing.isEmpty()
}

/** Недостающее разрешение словами райдера, а не именем из `Manifest`. */
enum class DiagnosticPermission { BLUETOOTH, LOCATION, NOTIFICATIONS, OTHER }

/** Состояние радио одной строкой, без платформенных типов на экране. */
enum class DiagnosticRadio {

    /** Ничего не запущено: райдер ещё не нажал «Подключиться». */
    IDLE,

    /** Скан идёт (`LinkState.Connecting`). */
    SEARCHING,

    /** Связь есть. */
    LINK_UP,

    /** Скан был и остановился: разрыв, таймаут или отказ. */
    STOPPED,

    /** Платформа отказала в поиске; причина — в [PairingDiagnostics.lastErrorCause]. */
    REFUSED,
}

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

    /**
     * `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`: the system screen
     * where the rider allows background work themselves (E01-REQ-87/89). The app
     * never calls the restricted request action and never declares its permission.
     */
    BatteryOptimization("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"),
}

/** What a button does; each value is one platform action. */
sealed interface CompanionAction {
    /** The system runtime-permission dialog for these names. */
    data class RequestPermissions(val permissions: List<String>) : CompanionAction

    /** Open a system screen. */
    data class OpenSystemScreen(val screen: SystemScreen) : CompanionAction

    /** One tap that drives permissions, Bluetooth and the search in order (R39). */
    data object Connect : CompanionAction

    /** Immediate autoConnect attempt while the schedule is waiting (R52). */
    data object ConnectNow : CompanionAction

    /** Search again after an empty result (R50), or out of a diagnosis. */
    data object Retry : CompanionAction

    /**
     * Write the frame subscription again (INV-5).
     *
     * The data state has its own action because the pair is not the problem
     * there: tearing the link down would cost a whole reconnection to fix a
     * `CCCD` write.
     */
    data object Resubscribe : CompanionAction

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

    /** The system did not let the scan start at all; the screen says so instead of waiting. */
    data object ScanRefused : CompanionNotice

    /** The system throttles scanning (five starts in 30 s): retry needs about half a minute. */
    data object ScanThrottled : CompanionNotice

    /** Found, and the primary has not bonded yet: the rider acts there (R42, R43). */
    data class WaitingForBond(val peer: PairingPeer) : CompanionNotice

    /** Bonded and checking; [seconds] — since when (R43). */
    data class CheckingIdentity(val peer: PairingPeer, val seconds: Long? = null) : CompanionNotice

    /** The OS forgot a recorded pair: pair the phones again on the primary. */
    data class BondMissing(val peer: PairingPeer) : CompanionNotice

    /** The identity check passed and the stream is open. */
    data class Connected(val peer: PairingPeer) : CompanionNotice

    /**
     * The link is up and identity is confirmed, but frames do not flow (INV-5).
     *
     * [code] is the GATT status of the refused subscription, or `null` when it
     * simply never happened. This sentence never says "handshake": the pair is
     * fine and only the data is missing.
     */
    data class LinkUpNoData(val peer: PairingPeer, val code: Int? = null) : CompanionNotice

    /** The phone that answered is not the recorded pair (INV-20). */
    data class ForeignPeer(val peer: PairingPeer) : CompanionNotice

    /** The identity operation went unanswered inside its window (R43). */
    data class NoResponse(val peer: PairingPeer) : CompanionNotice

    /** The two apps speak different schema majors (ADR-005). */
    data object VersionMismatch : CompanionNotice

    /** Auto-connect: one attempt is in flight (E01-REQ-52). */
    data object AutoConnecting : CompanionNotice

    /** Auto-connect: waiting for the next autoConnect/scan retry (E01-REQ-53/54). */
    data class AutoRetrying(
        val seconds: Long,
        val mode: AutoConnectMode,
        val attempt: Int,
    ) : CompanionNotice

    /** Auto-connect: the bounded scan fallback is running (E01-REQ-54). */
    data class AutoScanning(val seconds: Long) : CompanionNotice

    /** Auto-connect: the link is up. */
    data object AutoConnected : CompanionNotice

    /** A record exists but the OS bond was forgotten; the app never bonds itself (INV-20). */
    data object AutoNeedsPairing : CompanionNotice

    /** The ride ended: retries stopped until a new ride/foreground. */
    data object AutoStopped : CompanionNotice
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
    /**
     * The search could not be started, or the OS refused it after the start.
     *
     * A value with the platform code instead of a `Boolean`: «не удалось» is the
     * one thing the screen must not say, because throttling and a plain refusal
     * need different words (R47, R49). `null` — the last attempt was accepted.
     */
    val scanRefusal: LinkStartResult.Refused? = null,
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
     * The numbers the screen applies. Passed in rather than read from the
     * constant, so a test can shrink the search window to one second and see
     * the same branch the device takes at thirty.
     */
    val limits: PairingLimits = PairingLimits(),
    /**
     * The auto-connect supervisor snapshot (R51, R52). The default `Inactive`
     * keeps the onboarding pairing flow exactly as s04/s06 left it.
     */
    val autoConnect: AutoConnectSnapshot = AutoConnectSnapshot(),
    /** Сеть руля для строки диагностики (E06-REQ-14); значение, а не платформенный вызов. */
    val network: NetworkSnapshot = NetworkSnapshot(),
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
         * The one-line auto-connect state shown after pairing: «Подключаемся…»,
         * «Связи нет. Повторяем через N с», «Подключено». `null` — the onboarding
         * pairing steps are what the rider sees.
         */
        val autoConnectNotice: CompanionNotice? = null,
        /** `false` while auto-connect owns the link: the seven onboarding steps are hidden. */
        val showSteps: Boolean = true,
        /**
         * The terminal battery step: the rider opens the system battery settings
         * themselves; the app only explains where vendor settings live
         * (E01-REQ-87/89). It never blocks pairing or the ride screen.
         */
        val batteryAction: CompanionAction = CompanionAction.OpenSystemScreen(
            SystemScreen.BatteryOptimization,
        ),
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

/** Runtime permissions of step 1: scan, connect and (on 33+) notifications. */
fun requiredPermissions(capabilities: PlatformCapabilities): List<String> =
    RuntimePermissions.forBle(setOf(BleAccess.SCAN, BleAccess.CONNECT), capabilities) +
        RuntimePermissions.forNotifications(capabilities)

/**
 * E03-REQ-78/88: own-GNSS fallback permission names (fine + coarse location).
 *
 * They ride along with the existing onboarding permission dialog but are not
 * part of [requiredPermissions] or the pairing gate: a denied optional fallback
 * permission must never block BLE pairing. The ride screen itself requests no
 * permission (E02 audit); the shared platform contract stays untouched.
 */
fun fallbackLocationPermissions(): List<String> = listOf(
    RuntimePermissions.ACCESS_FINE_LOCATION,
    RuntimePermissions.ACCESS_COARSE_LOCATION,
)

/** Builds the screen state from values; the single source of truth (R39..R50). */
fun companionOnboarding(input: CompanionOnboardingInput): CompanionOnboardingState {
    if (!input.capabilities.meetsApiFloor) return CompanionOnboardingState.Unsupported(COMPANION_MIN_API)

    val permissionsGranted = input.missingPermissions.isEmpty()
    val deniedForGood = !permissionsGranted && input.permissionsAsked && !input.rationaleVisible
    val current = currentStep(input, permissionsGranted)
    // Progress belongs to the checking state and nowhere else: an error state with
    // a spinner is a screen that claims work it is not doing.
    val identitySeconds =
        if (input.state is CompanionPairingState.CheckingIdentity) input.identitySeconds else null

    val autoPhase = input.autoConnect.phase
    val autoActive = autoPhase !is AutoConnectPhase.Inactive
    // A diagnosis in the identity exchange outranks the schedule: the rider must
    // see «это другой телефон» / «не отвечает» and the way out, not a countdown.
    val diagnosis = input.state is CompanionPairingState.IdentityMismatch ||
        input.state is CompanionPairingState.NoResponse ||
        input.state is CompanionPairingState.VersionMismatch ||
        input.state is CompanionPairingState.LinkUpNoData ||
        input.state is CompanionPairingState.BondMissing
    val autoNotice = if (autoActive && !diagnosis && permissionsGranted &&
        input.bluetooth == BluetoothStatus.ON
    ) {
        autoNoticeFor(input, autoPhase)
    } else {
        null
    }
    val baseButtons = buttonsFor(input, current, deniedForGood)
    val buttons = if (autoNotice != null) autoButtonsFor(autoPhase, baseButtons) else baseButtons

    return CompanionOnboardingState.Ready(
        current = current,
        steps = stepViews(
            current = current,
            connected = input.state is CompanionPairingState.Connected,
            dataMissing = input.state is CompanionPairingState.LinkUpNoData,
        ),
        notice = autoNotice ?: noticeFor(input, current, deniedForGood),
        buttons = buttons,
        searchingSeconds = searchingSeconds(input),
        diagnostics = diagnosticsFor(input),
        identityInProgress = identitySeconds != null,
        identitySeconds = identitySeconds,
        autoConnectNotice = autoNotice,
        showSteps = !autoActive,
    )
}

private fun autoNoticeFor(input: CompanionOnboardingInput, phase: AutoConnectPhase): CompanionNotice? =
    when (phase) {
        is AutoConnectPhase.Connecting -> CompanionNotice.AutoConnecting
        is AutoConnectPhase.Waiting -> CompanionNotice.AutoRetrying(
            seconds = input.autoConnect.retryInSeconds(input.nowMillis) ?: 0L,
            mode = phase.mode,
            attempt = input.autoConnect.attempt,
        )
        is AutoConnectPhase.Scanning -> CompanionNotice.AutoScanning(
            seconds = (input.nowMillis - phase.startedAtMillis).coerceAtLeast(0L) / 1_000L,
        )
        is AutoConnectPhase.Connected -> when (input.state) {
            is CompanionPairingState.Idle, is CompanionPairingState.Searching ->
                CompanionNotice.AutoConnected
            else -> null
        }
        is AutoConnectPhase.NeedsPairing -> CompanionNotice.AutoNeedsPairing
        is AutoConnectPhase.Stopped -> CompanionNotice.AutoStopped
        is AutoConnectPhase.Blocked -> when (phase.reason) {
            AutoConnectBlockReason.BLUETOOTH_OFF -> CompanionNotice.BluetoothOff
            AutoConnectBlockReason.NO_ADAPTER -> CompanionNotice.NoBluetoothAdapter
            AutoConnectBlockReason.PERMISSIONS -> CompanionNotice.PermissionMissing
        }
        AutoConnectPhase.Inactive -> null
    }

private fun autoButtonsFor(
    phase: AutoConnectPhase,
    base: List<OnboardingButton>,
): List<OnboardingButton> = when (phase) {
    is AutoConnectPhase.Waiting,
    is AutoConnectPhase.Scanning,
    -> listOf(OnboardingButton(CompanionAction.ConnectNow))

    is AutoConnectPhase.NeedsPairing -> listOf(
        // The pairing itself stays on the primary (INV-20); the bars phone can
        // open the system Bluetooth screen or forget a stale record.
        OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.BluetoothSettings)),
        OnboardingButton(CompanionAction.ForgetPair),
    )

    is AutoConnectPhase.Connecting,
    is AutoConnectPhase.Connected,
    is AutoConnectPhase.Stopped,
    -> emptyList()

    is AutoConnectPhase.Blocked -> base
    AutoConnectPhase.Inactive -> base
}

/**
 * Facts for the «Диагностика» line (INV-5).
 *
 * No platform call and no formatting: every value is already a fact the model
 * was given, so the block cannot disagree with the screen it sits under, and a
 * JVM test can read it without a radio.
 */
fun diagnosticsFor(input: CompanionOnboardingInput): PairingDiagnostics = PairingDiagnostics(
    androidVersion = input.capabilities.androidVersion,
    bluetooth = input.bluetooth,
    permissions = DiagnosticPermissions(
        missing = input.missingPermissions.map(::diagnosticPermission).distinct(),
    ),
    radio = when {
        input.scanRefusal != null -> DiagnosticRadio.REFUSED
        input.linkStage is LinkState.Connecting -> DiagnosticRadio.SEARCHING
        input.linkStage is LinkState.Live -> DiagnosticRadio.LINK_UP
        input.linkStage is LinkState.Lost -> DiagnosticRadio.STOPPED
        else -> DiagnosticRadio.IDLE
    },
    recordedAddress = input.recordedAddress,
    lastErrorCode = input.scanRefusal?.code,
    lastErrorCause = input.scanRefusal?.cause,
    identity = input.identity,
    autoConnect = AutoConnectDiagnostics(
        active = input.autoConnect.phase !is AutoConnectPhase.Inactive,
        phase = input.autoConnect.phase,
        mode = input.autoConnect.nextMode,
        retryInSeconds = input.autoConnect.retryInSeconds(input.nowMillis),
        attempt = input.autoConnect.attempt,
        scanWindowsUsed = input.autoConnect.scanWindowsUsed,
    ),
    events = input.events,
    network = input.network,
)

/** Имя разрешения платформы — в слово, которое райдер поймёт в диагностике. */
fun diagnosticPermission(name: String): DiagnosticPermission = when (name) {
    RuntimePermissions.BLUETOOTH_SCAN,
    RuntimePermissions.BLUETOOTH_ADVERTISE,
    RuntimePermissions.BLUETOOTH_CONNECT,
    -> DiagnosticPermission.BLUETOOTH

    RuntimePermissions.ACCESS_FINE_LOCATION -> DiagnosticPermission.LOCATION
    RuntimePermissions.POST_NOTIFICATIONS -> DiagnosticPermission.NOTIFICATIONS
    else -> DiagnosticPermission.OTHER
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
    // A refused scan is not a search: counting seconds next to "система не дала"
    // would claim progress that does not exist.
    if (input.scanRefusal != null) return null
    val searching = input.state as? CompanionPairingState.Searching ?: return null
    return (input.nowMillis - searching.startedAtMillis).coerceAtLeast(0L) / 1_000L
}

/**
 * The scan refusal line: throttling asks for half a minute, anything else says
 * the system did not let the search start (R47, R49).
 *
 * The platform code never becomes rider text — it belongs to the diagnostics
 * block, where a number is exactly what a developer or a rider on the phone
 * wants to read.
 */
private fun scanRefusalNotice(refusal: LinkStartResult.Refused): CompanionNotice =
    when (refusal.cause) {
        LinkStartFailure.SCAN_THROTTLED -> CompanionNotice.ScanThrottled
        else -> CompanionNotice.ScanRefused
    }

private fun currentStep(input: CompanionOnboardingInput, permissionsGranted: Boolean): CompanionStep = when {
    !permissionsGranted -> CompanionStep.Permissions
    input.bluetooth != BluetoothStatus.ON -> CompanionStep.Bluetooth
    input.state is CompanionPairingState.Connected -> CompanionStep.Connected
    // The link is up and the pair is ours; only the frames are missing. That is
    // its own step, so «Подключено» is never the open step next to the data error.
    input.state is CompanionPairingState.LinkUpNoData -> CompanionStep.Data
    input.state is CompanionPairingState.CheckingIdentity -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.WaitingForBond -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.BondMissing -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.NoResponse -> CompanionStep.ConfirmOnPrimary
    input.state is CompanionPairingState.IdentityMismatch -> CompanionStep.Found
    input.state is CompanionPairingState.VersionMismatch -> CompanionStep.Found
    else -> CompanionStep.Connect
}

private fun stepViews(
    current: CompanionStep,
    connected: Boolean,
    dataMissing: Boolean,
): List<StepView> =
    CompanionStep.entries.map { step ->
        val status = when {
            connected -> StepStatus.Done
            // The link is up but its data is not: «Подключено» has not happened
            // in the rider's sense yet, and the open step is «Данные идут».
            dataMissing && step == CompanionStep.Connected -> StepStatus.Pending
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
    // A scan the OS refused is not a search: it says so and offers Retry,
    // otherwise the rider would wait 30 s for a window that does not exist.
    CompanionStep.Connect -> when {
        input.scanRefusal != null -> listOf(OnboardingButton(CompanionAction.Retry))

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
        // An operation that never answered: the record may be right and the
        // radio wrong, so both exits are here (R43, INV-5).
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

    // The data state has its own one action: the pair is fine and the `CCCD`
    // write is what failed, so reconnecting would only cost a whole attempt.
    CompanionStep.Connected -> emptyList()

    CompanionStep.Data ->
        if (input.state is CompanionPairingState.LinkUpNoData) {
            listOf(
                OnboardingButton(CompanionAction.Resubscribe),
                OnboardingButton(CompanionAction.ForgetPair),
            )
        } else {
            emptyList()
        }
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
        input.scanRefusal != null -> scanRefusalNotice(input.scanRefusal)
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
        is CompanionPairingState.CheckingIdentity ->
            CompanionNotice.CheckingIdentity(state.peer, input.identitySeconds)

        is CompanionPairingState.NoResponse -> CompanionNotice.NoResponse(state.peer)
        else -> CompanionNotice.ReadyToConnect
    }

    CompanionStep.Connected -> when (val state = input.state) {
        is CompanionPairingState.Connected -> CompanionNotice.Connected(state.peer)
        else -> CompanionNotice.ReadyToConnect
    }

    CompanionStep.Data -> when (val state = input.state) {
        is CompanionPairingState.LinkUpNoData -> CompanionNotice.LinkUpNoData(state.peer, state.code)
        else -> CompanionNotice.ReadyToConnect
    }
}
