package com.velocompanion.primary.pairing

/**
 * Debug wiring of the pairing screen (ADR-014, the same trick as the ride screen).
 *
 * The emulator has no BLE and no system bond, so "checking the link", "not
 * responding" and the handshake diagnostics cannot be reached by hand. A debug
 * build registers a scenario here and shows the screen in that state; release
 * registers nothing, so [scenario] returns `null` and the screen draws the real
 * thing.
 */
object PairingDemo {

    /**
     * One screen snapshot: the computed state and, for the seconds to freeze at a
     * readable value, the clock the screen uses.
     *
     * [openDiagnostics] exists only for a screenshot: the diagnostics block is
     * collapsed by default and there is no way to tap it on a headless run, so a
     * demo scenario may start it open.
     */
    data class Scenario(
        val state: PairingScreenState,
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
