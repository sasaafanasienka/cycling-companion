package com.velocompanion.companion.app

import com.velocompanion.companion.onboarding.CompanionOnboardingInput
import com.velocompanion.companion.onboarding.CompanionOnboardingState
import com.velocompanion.companion.onboarding.DiagnosticHandshake
import com.velocompanion.companion.onboarding.OnboardingDemo
import com.velocompanion.companion.onboarding.companionOnboarding
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities

/**
 * Debug scenarios of the pairing screen: debug build only.
 *
 * The emulator has no BLE, so "searching with seconds", "waiting for the
 * primary", "connected" and "this is another phone" cannot be reached by hand.
 * A scenario builds the same values the real screen lives on and hands them over
 * through [OnboardingDemo]; in release this class does not exist and no scenario
 * can be requested.
 */
object DebugOnboardingScenario {

    /** Registration in the debug provider, before the UI starts. */
    fun register() {
        OnboardingDemo.register { name -> scenario(name) }
    }

    private fun scenario(name: String): OnboardingDemo.Scenario? = when (name) {
        // The search is running: the step line counts seconds and there is no
        // search button at all (R47, R48).
        "searching" -> ready(
            pairing = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = SEARCHING_SECONDS * 1_000L,
        )

        // Found, and the ball is on the primary: the rider pairs there (R43).
        "waiting" -> ready(pairing = CompanionPairingState.WaitingForBond(DEMO_PEER))

        // The bond is confirmed and the handshake is running: the line counts
        // seconds next to the spinner (R43, INV-5).
        "checking" -> ready(
            pairing = CompanionPairingState.Bonded(DEMO_PEER),
            handshakeSeconds = CHECKING_SECONDS,
            handshake = DEMO_HANDSHAKE,
        )

        // The identity check passed: the stream is open.
        "connected" -> ready(pairing = CompanionPairingState.Connected(DEMO_PEER))

        // Another phone answered under the recorded pair (INV-20).
        "identity" -> ready(pairing = CompanionPairingState.IdentityMismatch(DEMO_PEER))

        // The handshake went unanswered: the way out of "checking your phone…".
        "no_response" -> ready(pairing = CompanionPairingState.NoResponse(DEMO_PEER))

        // The two builds speak different schema majors (ADR-005).
        "version" -> ready(pairing = CompanionPairingState.VersionMismatch)

        else -> null
    }

    /** The same model the device runs, with no text faked by hand. */
    private fun ready(
        pairing: CompanionPairingState,
        nowMillis: Long? = null,
        handshakeSeconds: Long? = null,
        handshake: DiagnosticHandshake = DiagnosticHandshake(bonded = true),
    ): OnboardingDemo.Scenario {
        val state = companionOnboarding(
            CompanionOnboardingInput(
                capabilities = DemoCapabilities,
                missingPermissions = emptyList(),
                permissionsAsked = true,
                rationaleVisible = false,
                bluetooth = BluetoothStatus.ON,
                state = pairing,
                nowMillis = nowMillis ?: 0L,
                handshakeSeconds = handshakeSeconds,
                handshake = handshake,
            ),
        )
        return OnboardingDemo.Scenario(
            state = state as CompanionOnboardingState.Ready,
            pairing = pairing,
            nowMillis = nowMillis,
        )
    }

    /** Emulator capabilities: API 31+ and above the app's own floor. */
    private object DemoCapabilities : PlatformCapabilities {
        override val requiresBleRuntimePermissions: Boolean = true
        override val requiresLocationForScan: Boolean = false
        override val supportsLeAdvertising: Boolean = true
        override val requiresNotificationPermission: Boolean = false
        override val meetsApiFloor: Boolean = true
        override val androidVersion: String = "Android (демонстрация)"
    }

    /** Seconds the frozen search shows; a real search would keep counting. */
    private const val SEARCHING_SECONDS: Long = 7L

    /** Seconds the frozen handshake shows; a real one would keep counting. */
    private const val CHECKING_SECONDS: Long = 3L

    /**
     * The 0.3.4 failure signature: two `hello` went out, the bond exists, the
     * subscription is in place and the peer never answered. This is exactly what
     * the rider's screenshot has to say.
     */
    private val DEMO_HANDSHAKE: DiagnosticHandshake = DiagnosticHandshake(
        helloCount = 2,
        acknowledged = false,
        bonded = true,
        subscribed = true,
    )

    /** The peer for the demo lines: no real address appears on an emulator. */
    private val DEMO_PEER: PairingPeer = PairingPeer(address = "AA:BB:CC:DD:EE:FF", name = "Pixel 9")
}
