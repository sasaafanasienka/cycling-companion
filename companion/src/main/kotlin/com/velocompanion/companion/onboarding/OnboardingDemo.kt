package com.velocompanion.companion.onboarding

import com.velocompanion.companion.pairing.CompanionPairingState

/**
 * Debug-проводка экрана онбординга (ADR-014, тот же приём, что у экрана поездки).
 *
 * На эмуляторе нет BLE, поэтому состояния «PIN введён» и «PIN не подошёл» руками
 * не получить. Debug-сборка регистрирует здесь сценарий и показывает экран в
 * этом состоянии; release не регистрирует ничего, и сценария не существует:
 * [scenario] возвращает `null`, а экран рисует настоящее состояние.
 */
object OnboardingDemo {

    /** Один снимок экрана: состояние шагов, состояние сопряжения и текст в поле PIN. */
    data class Scenario(
        val state: CompanionOnboardingState,
        val pairing: CompanionPairingState,
        val pinInput: String = "",
    )

    private var factory: ((String) -> Scenario?)? = null

    /** Вызывается из debug-провайдера до старта UI. */
    fun register(factory: (String) -> Scenario?) {
        this.factory = factory
    }

    /** Сценарий по имени из `am start --es demo <name>`; `null` — настоящий экран. */
    fun scenario(name: String): Scenario? = factory?.invoke(name)
}
