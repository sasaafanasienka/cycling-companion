package com.velocompanion.companion.onboarding

import com.velocompanion.companion.pairing.CompanionPairingState

/**
 * Debug wiring of the pairing screen (ADR-014, the same trick as the ride screen).
 *
 * The emulator has no BLE, so "searching with seconds", "waiting for the primary"
 * and "this is another phone" cannot be reached by hand. A debug build registers
 * a scenario here and shows the screen in that state; release registers nothing,
 * so [scenario] returns `null` and the screen draws the real thing.
 */
object OnboardingDemo {

    /**
     * One screen snapshot: the computed state, the pairing state behind it and,
     * for the seconds to freeze at a readable value, the clock the screen uses.
     *
     * [openDiagnostics] exists only for a screenshot: the diagnostics block is
     * collapsed by default and there is no way to tap it on a headless run, so a
     * demo scenario may start it open.
     */
    data class Scenario(
        val state: CompanionOnboardingState,
        val pairing: CompanionPairingState,
        val nowMillis: Long? = null,
        val openDiagnostics: Boolean = false,
    )

    private var factory: ((String) -> Scenario?)? = null

    /** Called from the debug provider before the UI starts. */
    fun register(factory: (String) -> Scenario?) {
        this.factory = factory
    }

    /** The scenario for `am start --es demo <name>`; `null` — the real screen. */
    fun scenario(name: String): Scenario? = factory?.invoke(name)
}
