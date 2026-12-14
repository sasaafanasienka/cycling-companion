package com.velocompanion.companion.app

import com.velocompanion.companion.onboarding.BondStage
import com.velocompanion.companion.onboarding.CompanionOnboardingInput
import com.velocompanion.companion.onboarding.CompanionOnboardingState
import com.velocompanion.companion.onboarding.OnboardingDemo
import com.velocompanion.companion.onboarding.companionOnboarding
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.PinSubmitResult
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities

/**
 * Debug-сценарии экрана сопряжения: только debug-сборка.
 *
 * На эмуляторе нет BLE, поэтому состояния «PIN введён» и «PIN не подошёл» руками
 * не получить. Сценарий собирает те же значения, из которых живёт настоящий
 * экран, и передаёт их через [OnboardingDemo]; в release этого класса нет и
 * сценария не существует.
 */
object DebugOnboardingScenario {

    /** Регистрация в debug-провайдере до старта UI. */
    fun register() {
        OnboardingDemo.register { name -> scenario(name) }
    }

    private fun scenario(name: String): OnboardingDemo.Scenario? = when (name) {
        // PIN введён, нажат, ответа ещё нет: строка шага — приглашение ввести PIN,
        // исход нажатия — строка рядом с кнопкой.
        "pin" -> enterPin(
            pairing = CompanionPairingState.PinEntry,
            result = PinSubmitResult.Sent,
        )

        // PIN не подошёл: одна причина — в строке шага, вместе со счётчиком.
        "wrong_pin" -> enterPin(
            pairing = CompanionPairingState.WrongPin(attemptsLeft = 2),
            result = null,
        )

        else -> null
    }

    /** Состояние считает та же модель, что и на устройстве, — без подделки текста. */
    private fun enterPin(
        pairing: CompanionPairingState,
        result: PinSubmitResult?,
    ): OnboardingDemo.Scenario {
        val state = companionOnboarding(
            CompanionOnboardingInput(
                capabilities = DemoCapabilities,
                missingPermissions = emptyList(),
                permissionsAsked = true,
                rationaleVisible = false,
                bluetooth = BluetoothStatus.ON,
                peerAddress = DEMO_PEER_ADDRESS,
                searching = false,
                bond = BondStage.Bonded,
                pairing = pairing,
                pinResult = result,
            ),
        )
        return OnboardingDemo.Scenario(
            state = state as CompanionOnboardingState.Ready,
            pairing = pairing,
            pinInput = DEMO_PIN,
        )
    }

    /** Возможности эмулятора, на котором снимаются скриншоты: API 31+ и не ниже порога. */
    private object DemoCapabilities : PlatformCapabilities {
        override val requiresBleRuntimePermissions: Boolean = true
        override val requiresLocationForScan: Boolean = false
        override val supportsLeAdvertising: Boolean = true
        override val supportsStrongBox: Boolean = true
        override val requiresNotificationPermission: Boolean = false
        override val meetsApiFloor: Boolean = true
    }

    /** Шесть цифр для показа в поле; значение не секрет, потому что демонстрационное. */
    private const val DEMO_PIN: String = "123456"

    /** Адрес пира для подписи шагов; настоящий адрес на эмуляторе не появится. */
    private const val DEMO_PEER_ADDRESS: String = "AA:BB:CC:DD:EE:FF"
}
