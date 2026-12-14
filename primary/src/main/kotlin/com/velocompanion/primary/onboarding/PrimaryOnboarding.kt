package com.velocompanion.primary.onboarding

import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.RuntimePermissions

/**
 * Онбординг доступа на основном телефоне: шесть шагов и отдельная строка
 * special access (E01-REQ-70..81).
 *
 * Та же причина, что и на руле: половину состояний нельзя увидеть без двух
 * телефонов, поэтому шаги, кнопки и причины отказов — значения, проверяемые на
 * JVM. Экран рисует их и не решает ничего сам (INV-5, ADR-011).
 */

/** Шесть шагов райдера на основном телефоне. */
enum class PrimaryStep(val number: Int) {
    /** 1. Разрешения: объявление сервиса, подключение, уведомления. */
    Permissions(1),

    /** 2. Bluetooth включён. */
    Bluetooth(2),

    /** 3. Открыть окно сопряжения с PIN. */
    OpenWindow(3),

    /** 4. Сопрячь телефоны в настройках Bluetooth. */
    SystemPairing(4),

    /** 5. Ввести PIN на телефоне на руле. */
    EnterPinOnCompanion(5),

    /** 6. Пара подтверждена. */
    Paired(6),
}

/** Как шаг выглядит в списке: пройден, текущий или ещё впереди. */
enum class PrimaryStepStatus {
    Done,
    Current,
    Pending,
}

/** Строка списка шагов. */
data class PrimaryStepView(
    val step: PrimaryStep,
    val status: PrimaryStepStatus,
)

/**
 * Системный экран, который открывает кнопка: строка платформы, а не «что-то».
 *
 * Экрана доступа к уведомлениям здесь нет: слушатель не объявлен до E04, и
 * системный список был бы пустым (решение 2026-12-13). Значения — только те,
 * которые ведут туда, где приложение действительно что-то значит.
 */
enum class PrimarySystemScreen(val action: String) {

    /** `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`. */
    AppSettings("android.settings.APPLICATION_DETAILS_SETTINGS"),

    /** `Settings.ACTION_BLUETOOTH_SETTINGS` — системное спаривание. */
    BluetoothSettings("android.settings.BLUETOOTH_SETTINGS"),

    /** `BluetoothAdapter.ACTION_REQUEST_ENABLE`. */
    EnableBluetooth("android.bluetooth.adapter.action.REQUEST_ENABLE"),
}

/** Что делает кнопка. */
sealed interface PrimaryAction {

    /** Системный диалог runtime-разрешений. */
    data class RequestPermissions(val permissions: List<String>) : PrimaryAction

    /** Переход в системный экран. */
    data class OpenSystemScreen(val screen: PrimarySystemScreen) : PrimaryAction

    /** Открыть окно сопряжения: PIN на пять минут (E01-REQ-43). */
    data object StartWindow : PrimaryAction
}

/** Кнопка экрана: работает или выключена; причину называет строка шага (E01-REQ-78). */
data class PrimaryButton(
    val action: PrimaryAction,
    val enabled: Boolean = true,
    /** Главное действие шага: акцентная кнопка. Остальные — контурные (DESIGN.md). */
    val primary: Boolean = false,
)

/** Что показывает строка текущего шага — одна причина на состояние (E01-REQ-78). */
sealed interface PrimaryNotice {
    data object PermissionMissing : PrimaryNotice
    data object PermissionDeniedForGood : PrimaryNotice
    data object BluetoothOff : PrimaryNotice
    data object NoBluetoothAdapter : PrimaryNotice
    data object WindowNotOpen : PrimaryNotice
    data object WindowExpired : PrimaryNotice
    data class WindowClosed(val failures: Int) : PrimaryNotice
    data object SystemPairingHint : PrimaryNotice
    data object EnterPinOnCompanion : PrimaryNotice
    data object PairAgain : PrimaryNotice
    data object ForeignPeer : PrimaryNotice
    data object Paired : PrimaryNotice
}

/**
 * Вход модели: значения платформы и окна.
 *
 * Ни `Context`, ни корутин: тест составляет это руками. Доступа к уведомлениям
 * здесь нет: слушатель не объявлен до E04, и строка, ведущая в пустой системный
 * список, была бы обманом (решение 2026-12-13).
 */
data class PrimaryOnboardingInput(
    val capabilities: PlatformCapabilities,
    val missingPermissions: List<String>,
    val permissionsAsked: Boolean,
    val rationaleVisible: Boolean,
    val bluetooth: BluetoothStatus,
    val pairing: PairingState,
)

/** Что экран рисует: остановку по порогу или рабочий онбординг. */
sealed interface PrimaryOnboardingState {

    /** Устройство ниже порога приложения: онбординг останавливается (INV-11). */
    data class Unsupported(val minimumApi: Int) : PrimaryOnboardingState

    data class Ready(
        val current: PrimaryStep,
        val steps: List<PrimaryStepView>,
        val notice: PrimaryNotice,
        val buttons: List<PrimaryButton>,
    ) : PrimaryOnboardingState
}

/** Порог `primary`: API 29 (E01-REQ-07, INV-11). */
const val PRIMARY_MIN_API: Int = 29

/** Разрешения шага 1: объявление, подключение и уведомления (E01-REQ-71). */
fun primaryRequiredPermissions(capabilities: PlatformCapabilities): List<String> =
    RuntimePermissions.forBle(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT), capabilities) +
        RuntimePermissions.forNotifications(capabilities)

/** Собрать состояние экрана из значений; единственная точка правды. */
fun primaryOnboarding(input: PrimaryOnboardingInput): PrimaryOnboardingState {
    if (!input.capabilities.meetsApiFloor) return PrimaryOnboardingState.Unsupported(PRIMARY_MIN_API)

    val required = primaryRequiredPermissions(input.capabilities)
    val permissionsGranted = input.missingPermissions.isEmpty()
    val deniedForGood = !permissionsGranted && input.permissionsAsked && !input.rationaleVisible
    val currentSteps = currentSteps(input, permissionsGranted)
    val current = currentSteps.minByOrNull { step -> step.number } ?: PrimaryStep.OpenWindow

    return PrimaryOnboardingState.Ready(
        current = current,
        steps = stepViews(currentSteps),
        notice = noticeFor(input, current, deniedForGood),
        buttons = buttonsFor(input, current, required, deniedForGood),
    )
}

/**
 * Какие шаги «сейчас».
 *
 * Пока окно открыто, райдер делает два дела сразу: спаривает телефоны в
 * настройках Bluetooth и вводит PIN на руле. Врать, что «сейчас» только одно из
 * них, значит снова заставлять догадываться.
 */
private fun currentSteps(
    input: PrimaryOnboardingInput,
    permissionsGranted: Boolean,
): Set<PrimaryStep> = when {
    !permissionsGranted -> setOf(PrimaryStep.Permissions)
    input.bluetooth != BluetoothStatus.ON -> setOf(PrimaryStep.Bluetooth)
    input.pairing is PairingState.Paired -> setOf(PrimaryStep.Paired)
    input.pairing is PairingState.WindowOpen ->
        setOf(PrimaryStep.SystemPairing, PrimaryStep.EnterPinOnCompanion)

    else -> setOf(PrimaryStep.OpenWindow)
}

private fun stepViews(current: Set<PrimaryStep>): List<PrimaryStepView> {
    val active = if (current.any { it == PrimaryStep.Paired }) {
        emptySet()
    } else {
        current
    }
    val firstActive = active.minOfOrNull { it.number } ?: Int.MAX_VALUE
    return PrimaryStep.entries.map { step ->
        val status = when {
            active.isEmpty() -> PrimaryStepStatus.Done
            step in active -> PrimaryStepStatus.Current
            step.number < firstActive -> PrimaryStepStatus.Done
            else -> PrimaryStepStatus.Pending
        }
        PrimaryStepView(step, status)
    }
}

private fun buttonsFor(
    input: PrimaryOnboardingInput,
    current: PrimaryStep,
    required: List<String>,
    deniedForGood: Boolean,
): List<PrimaryButton> = when (current) {
    PrimaryStep.Permissions -> listOf(
        if (deniedForGood) {
            PrimaryButton(PrimaryAction.OpenSystemScreen(PrimarySystemScreen.AppSettings), primary = true)
        } else {
            PrimaryButton(PrimaryAction.RequestPermissions(required), primary = true)
        },
        PrimaryButton(
            PrimaryAction.StartWindow,
            enabled = false,
        ),
    )

    PrimaryStep.Bluetooth -> listOfNotNull(
        if (input.bluetooth == BluetoothStatus.OFF) {
            PrimaryButton(PrimaryAction.OpenSystemScreen(PrimarySystemScreen.EnableBluetooth), primary = true)
        } else {
            null
        },
        PrimaryButton(
            PrimaryAction.StartWindow,
            enabled = false,
        ),
    )

    PrimaryStep.OpenWindow -> listOf(
        PrimaryButton(PrimaryAction.StartWindow, primary = true),
        PrimaryButton(PrimaryAction.OpenSystemScreen(PrimarySystemScreen.BluetoothSettings)),
    )

    // Окно открыто: главное действие райдера — системное спаривание, PIN он
    // вводит на руле, а окно можно только переоткрыть.
    PrimaryStep.SystemPairing -> listOf(
        PrimaryButton(PrimaryAction.OpenSystemScreen(PrimarySystemScreen.BluetoothSettings), primary = true),
        PrimaryButton(PrimaryAction.StartWindow),
    )

    PrimaryStep.EnterPinOnCompanion -> listOf(
        PrimaryButton(PrimaryAction.OpenSystemScreen(PrimarySystemScreen.BluetoothSettings), primary = true),
        PrimaryButton(PrimaryAction.StartWindow),
    )

    PrimaryStep.Paired -> emptyList()
}

private fun noticeFor(
    input: PrimaryOnboardingInput,
    current: PrimaryStep,
    deniedForGood: Boolean,
): PrimaryNotice = when (current) {
    PrimaryStep.Permissions ->
        if (deniedForGood) PrimaryNotice.PermissionDeniedForGood else PrimaryNotice.PermissionMissing

    PrimaryStep.Bluetooth ->
        if (input.bluetooth == BluetoothStatus.NO_ADAPTER) {
            PrimaryNotice.NoBluetoothAdapter
        } else {
            PrimaryNotice.BluetoothOff
        }

    PrimaryStep.OpenWindow -> when (input.pairing) {
        is PairingState.WindowExpired -> PrimaryNotice.WindowExpired
        is PairingState.WindowClosed -> PrimaryNotice.WindowClosed(input.pairing.failures)
        PairingState.PairAgainNeeded -> PrimaryNotice.PairAgain
        PairingState.ForeignPeer -> PrimaryNotice.ForeignPeer
        else -> PrimaryNotice.WindowNotOpen
    }

    PrimaryStep.SystemPairing -> PrimaryNotice.SystemPairingHint
    PrimaryStep.EnterPinOnCompanion -> PrimaryNotice.EnterPinOnCompanion
    PrimaryStep.Paired -> PrimaryNotice.Paired
}
