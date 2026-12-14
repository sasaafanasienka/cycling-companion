package com.velocompanion.companion.onboarding

import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.PinSubmitResult
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.RuntimePermissions

/**
 * Онбординг доступа на руле: шесть шагов, каждый с кнопкой (E01-REQ-70..81).
 *
 * Почему отдельная модель, а не `if`-ы в Compose: на эмуляторе BLE нет, и
 * половину состояний нельзя увидеть глазами. Здесь они — значения, поэтому
 * «что показано при каждом отказе» и «куда ведёт каждая кнопка» проверяются на
 * JVM без устройств (INV-5, ADR-011).
 *
 * Модель ничего не делает: она отвечает, какой шаг текущий, какие кнопки видны,
 * включены ли они и почему нет. Диалоги и переходы выполняет Activity.
 */

/** Шесть шагов райдера, подписанных на экране (E01-REQ-80). */
enum class CompanionStep(val number: Int) {
    /** 1. Разрешения Bluetooth. */
    Permissions(1),

    /** 2. Bluetooth включён. */
    Bluetooth(2),

    /** 3. Найти основной телефон. */
    FindPhone(3),

    /** 4. Сопрячь телефоны системным спариванием. */
    PairPhones(4),

    /** 5. Ввести PIN с основного телефона. */
    EnterPin(5),

    /** 6. Пара подтверждена. */
    Confirmed(6),
}

/** Как шаг выглядит в списке: пройден, текущий или ещё впереди. */
enum class StepStatus {
    Done,
    Current,
    Pending,
}

/** Строка списка шагов: номер приходит из [CompanionStep]. */
data class StepView(
    val step: CompanionStep,
    val status: StepStatus,
)

/**
 * Системный экран, который открывает кнопка.
 *
 * Action — строка платформы (`android.settings...`), поэтому тест проверяет не
 * «что-то открылось», а ровно тот экран, который обещан райдеру.
 */
enum class SystemScreen(val action: String) {

    /** `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`; данные — пакет приложения. */
    AppSettings("android.settings.APPLICATION_DETAILS_SETTINGS"),

    /** `Settings.ACTION_BLUETOOTH_SETTINGS` — запасной путь системного спаривания. */
    BluetoothSettings("android.settings.BLUETOOTH_SETTINGS"),

    /** `BluetoothAdapter.ACTION_REQUEST_ENABLE` — системный запрос включения. */
    EnableBluetooth("android.bluetooth.adapter.action.REQUEST_ENABLE"),
}

/** Что делает кнопка; каждое значение Activity умеет превратить в одно действие. */
sealed interface CompanionAction {

    /** Системный диалог разрешений на перечисленные имена. */
    data class RequestPermissions(val permissions: List<String>) : CompanionAction

    /** Переход в системный экран (настройки приложения, Bluetooth). */
    data class OpenSystemScreen(val screen: SystemScreen) : CompanionAction

    /** `createBond()` для найденного адреса — только по нажатию райдера. */
    data class PairPhones(val address: String) : CompanionAction

    /** Повторный поиск основного телефона. */
    data object FindPhone : CompanionAction

    /** Отправить введённый PIN. */
    data object SubmitPin : CompanionAction
}

/**
 * Почему кнопка не работает, если строка шага об этом молчит (E01-REQ-78, INV-5).
 *
 * Здесь только те причины, которые добавляют к строке шага что-то новое: «нашли,
 * но система ещё не ответила» — не то же самое, что «ищу». Повторять в кнопке
 * то, что уже сказано в строке шага, значит заставлять райдера читать дважды.
 */
enum class BlockReason {

    /** Сначала найдите основной телефон на шаге 3. */
    NeedsPeer,

    /** Телефон найден, но система ещё не сказала, нужен ли bond. */
    NeedsBond,
}

/** Кнопка экрана: либо работает, либо выключена и объясняет почему. */
data class OnboardingButton(
    val action: CompanionAction,
    val enabled: Boolean = true,
    val disabledReason: BlockReason? = null,
)

/** Что показывает строка текущего шага — одна причина на состояние (E01-REQ-78). */
sealed interface CompanionNotice {
    data object PermissionMissing : CompanionNotice
    data object PermissionDeniedForGood : CompanionNotice
    data object BluetoothOff : CompanionNotice
    data object NoBluetoothAdapter : CompanionNotice
    data object Searching : CompanionNotice
    data object NotFoundYet : CompanionNotice
    data object ScanFailed : CompanionNotice
    data object PeerFound : CompanionNotice
    data object BondRequired : CompanionNotice
    data object Bonding : CompanionNotice
    data object PinEntry : CompanionNotice

    /** PIN не подошёл; [attemptsLeft] — сколько попыток осталось до закрытия окна. */
    data class WrongPin(val attemptsLeft: Int) : CompanionNotice

    /** Сопряжение идёт; [failures] — сколько отказов уже было в этом окне. */
    data class Pairing(val failures: Int) : CompanionNotice

    data object WindowClosed : CompanionNotice
    data object PairNotConfirmed : CompanionNotice
    data object PairAgain : CompanionNotice
    data object ForeignPeer : CompanionNotice
    data object Paired : CompanionNotice
}

/**
 * Вход модели: всё, что экран знает о платформе, линке и паре.
 *
 * Ни `Context`, ни корутин: значения можно составить в тесте.
 */
data class CompanionOnboardingInput(
    val capabilities: PlatformCapabilities,
    /** Каких разрешений не хватает по [PermissionGateway.missing]; пусто — все выданы. */
    val missingPermissions: List<String>,
    /** Системный диалог уже показывали: иначе отказ нельзя назвать постоянным. */
    val permissionsAsked: Boolean,
    /** `shouldShowRequestPermissionRationale` хоть для одного недостающего. */
    val rationaleVisible: Boolean,
    val bluetooth: BluetoothStatus,
    /** Адрес найденного `primary`; `null` — ещё не нашли. */
    val peerAddress: String?,
    /** Идёт поиск или подключение. */
    val searching: Boolean,
    val bond: BondStage,
    val pairing: CompanionPairingState,
    /** Итог последнего нажатия «Подтвердить PIN»; `null` — ещё не нажимали. */
    val pinResult: PinSubmitResult? = null,
    /** Поиск не удалось начать: экран говорит об этом одной строкой. */
    val scanFailed: Boolean = false,
)

/** Состояние OS-bond в терминах экрана, без транспорта (ADR-014). */
enum class BondStage {
    Unknown,
    Required,
    Bonding,
    Bonded,
}

/** Что экран рисует: остановку по порогу или рабочий онбординг. */
sealed interface CompanionOnboardingState {

    /** Устройство ниже порога приложения: онбординг останавливается (INV-11). */
    data class Unsupported(val minimumApi: Int) : CompanionOnboardingState

    data class Ready(
        val current: CompanionStep,
        val steps: List<StepView>,
        val notice: CompanionNotice,
        val buttons: List<OnboardingButton>,
        /** Поле PIN принимает ввод; `false` — окно закрыто или пара не подтверждена. */
        val pinEnabled: Boolean,
        val pinResult: PinSubmitResult?,
    ) : CompanionOnboardingState
}

/** Порог `companion`: API 26 (E01-REQ-06, INV-11). */
const val COMPANION_MIN_API: Int = 26

/** Собрать состояние экрана из значений; единственная точка правды (E01-REQ-80). */
fun companionOnboarding(input: CompanionOnboardingInput): CompanionOnboardingState {
    if (!input.capabilities.meetsApiFloor) return CompanionOnboardingState.Unsupported(COMPANION_MIN_API)

    val required = requiredPermissions(input.capabilities)
    val permissionsGranted = input.missingPermissions.isEmpty()
    val deniedForGood = !permissionsGranted && input.permissionsAsked && !input.rationaleVisible
    val current = currentStep(input, permissionsGranted)
    val buttons = buttonsFor(input, current, required, permissionsGranted, deniedForGood)
    val pinEnabled = current == CompanionStep.EnterPin && pinAccepted(input)

    return CompanionOnboardingState.Ready(
        current = current,
        steps = stepViews(current),
        notice = noticeFor(input, current, deniedForGood),
        buttons = buttons,
        pinEnabled = pinEnabled,
        pinResult = input.pinResult,
    )
}

/** Разрешения, которые обязан спросить `companion`: поиск и подключение (E01-REQ-70). */
fun requiredPermissions(capabilities: PlatformCapabilities): List<String> =
    RuntimePermissions.forBle(setOf(BleAccess.SCAN, BleAccess.CONNECT), capabilities)

private fun currentStep(input: CompanionOnboardingInput, permissionsGranted: Boolean): CompanionStep = when {
    !permissionsGranted -> CompanionStep.Permissions
    input.bluetooth != BluetoothStatus.ON -> CompanionStep.Bluetooth
    input.pairing is CompanionPairingState.Paired -> CompanionStep.Confirmed
    input.pairing is CompanionPairingState.PinEntry -> CompanionStep.EnterPin
    input.pairing is CompanionPairingState.PairingInProgress -> CompanionStep.EnterPin
    input.pairing is CompanionPairingState.WrongPin -> CompanionStep.EnterPin
    input.pairing is CompanionPairingState.WindowClosed -> CompanionStep.EnterPin
    input.pairing is CompanionPairingState.PairNotConfirmed -> CompanionStep.EnterPin
    input.pairing is CompanionPairingState.ForeignPeer -> CompanionStep.EnterPin
    input.bond == BondStage.Required || input.bond == BondStage.Bonding -> CompanionStep.PairPhones
    // Потеря bond'а при сохранённой паре: сначала спаривание, потом PIN.
    input.pairing is CompanionPairingState.PairAgainNeeded -> CompanionStep.PairPhones
    // Телефон уже найден: райдер на шаге спаривания, даже если ОС ещё не
    // ответила, нужен ли bond. Иначе экран показывал бы «найдите телефон»,
    // когда он уже найден (E01-REQ-78).
    input.peerAddress != null -> CompanionStep.PairPhones
    else -> CompanionStep.FindPhone
}

private fun stepViews(current: CompanionStep): List<StepView> =
    CompanionStep.entries.map { step ->
        val status = when {
            current == CompanionStep.Confirmed -> StepStatus.Done
            step.number < current.number -> StepStatus.Done
            step == current -> StepStatus.Current
            else -> StepStatus.Pending
        }
        StepView(step, status)
    }

private fun buttonsFor(
    input: CompanionOnboardingInput,
    current: CompanionStep,
    required: List<String>,
    permissionsGranted: Boolean,
    deniedForGood: Boolean,
): List<OnboardingButton> = when (current) {
    CompanionStep.Permissions -> listOf(
        // Отказ «навсегда» нельзя вылечить диалогом: ОС его больше не показывает,
        // поэтому кнопка ведёт в настройки приложения (E01-REQ-78).
        if (deniedForGood) {
            OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.AppSettings))
        } else {
            OnboardingButton(CompanionAction.RequestPermissions(required))
        },
        // Причина одна — в строке шага выше; кнопка молча выключена, а не
        // повторяет то же самое второй раз.
        OnboardingButton(CompanionAction.FindPhone, enabled = false),
    )

    CompanionStep.Bluetooth -> listOfNotNull(
        if (input.bluetooth == BluetoothStatus.OFF) {
            OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.EnableBluetooth))
        } else {
            null
        },
        OnboardingButton(CompanionAction.FindPhone, enabled = false),
    )

    CompanionStep.FindPhone -> listOf(
        OnboardingButton(CompanionAction.FindPhone),
        OnboardingButton(
            CompanionAction.PairPhones(input.peerAddress.orEmpty()),
            enabled = false,
            disabledReason = BlockReason.NeedsPeer,
        ),
    )

    CompanionStep.PairPhones -> listOf(
        OnboardingButton(
            CompanionAction.PairPhones(input.peerAddress.orEmpty()),
            enabled = input.bond == BondStage.Required && input.peerAddress != null,
            // Причина нужна только там, где она добавляет то, чего нет в строке
            // шага: система уже спрашивает — это сказано выше, повторять нечем.
            disabledReason = when {
                input.bond == BondStage.Bonding -> null
                input.peerAddress == null -> BlockReason.NeedsPeer
                input.bond == BondStage.Unknown -> BlockReason.NeedsBond
                else -> null
            },
        ),
        // Запасной путь: системные настройки Bluetooth, если диалог не появился.
        OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.BluetoothSettings)),
        OnboardingButton(CompanionAction.FindPhone),
    )

    CompanionStep.EnterPin -> listOf(
        OnboardingButton(
            CompanionAction.SubmitPin,
            enabled = pinAccepted(input),
        ),
        OnboardingButton(CompanionAction.FindPhone),
    )

    CompanionStep.Confirmed -> emptyList()
}

/** PIN можно отправлять: окно не закрыто и пара не отвергнута окончательно. */
private fun pinAccepted(input: CompanionOnboardingInput): Boolean = when (input.pairing) {
    is CompanionPairingState.WindowClosed,
    is CompanionPairingState.PairNotConfirmed,
    is CompanionPairingState.ForeignPeer,
    -> false

    else -> true
}

private fun noticeFor(input: CompanionOnboardingInput, current: CompanionStep, deniedForGood: Boolean): CompanionNotice = when (current) {
    CompanionStep.Permissions ->
        if (deniedForGood) CompanionNotice.PermissionDeniedForGood else CompanionNotice.PermissionMissing

    CompanionStep.Bluetooth ->
        if (input.bluetooth == BluetoothStatus.NO_ADAPTER) {
            CompanionNotice.NoBluetoothAdapter
        } else {
            CompanionNotice.BluetoothOff
        }

    CompanionStep.FindPhone -> when {
        input.pairing is CompanionPairingState.PairAgainNeeded -> CompanionNotice.PairAgain
        input.scanFailed -> CompanionNotice.ScanFailed
        input.peerAddress != null -> CompanionNotice.PeerFound
        input.searching -> CompanionNotice.Searching
        else -> CompanionNotice.NotFoundYet
    }

    CompanionStep.PairPhones -> when {
        input.pairing is CompanionPairingState.PairAgainNeeded -> CompanionNotice.PairAgain
        input.bond == BondStage.Bonding -> CompanionNotice.Bonding
        input.bond == BondStage.Unknown && input.peerAddress != null -> CompanionNotice.PeerFound
        input.peerAddress != null -> CompanionNotice.BondRequired
        else -> CompanionNotice.NotFoundYet
    }

    CompanionStep.EnterPin -> when (input.pairing) {
        is CompanionPairingState.WindowClosed -> CompanionNotice.WindowClosed
        is CompanionPairingState.PairNotConfirmed -> CompanionNotice.PairNotConfirmed
        is CompanionPairingState.ForeignPeer -> CompanionNotice.ForeignPeer
        is CompanionPairingState.PairAgainNeeded -> CompanionNotice.PairAgain
        is CompanionPairingState.WrongPin -> CompanionNotice.WrongPin(input.pairing.attemptsLeft)
        is CompanionPairingState.PairingInProgress -> CompanionNotice.Pairing(input.pairing.failures)
        else -> CompanionNotice.PinEntry
    }

    CompanionStep.Confirmed -> CompanionNotice.Paired
}
