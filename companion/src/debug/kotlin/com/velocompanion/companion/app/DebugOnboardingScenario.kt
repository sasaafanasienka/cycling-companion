package com.velocompanion.companion.app

import com.velocompanion.companion.onboarding.CompanionOnboardingInput
import com.velocompanion.companion.onboarding.CompanionOnboardingState
import com.velocompanion.companion.onboarding.DiagnosticIdentity
import com.velocompanion.companion.onboarding.OnboardingDemo
import com.velocompanion.companion.onboarding.companionOnboarding
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.IdentityVerdict
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities

/**
 * Debug scenarios of the pairing screen: debug build only.
 *
 * The emulator has no BLE, so "searching with seconds", "waiting for the
 * primary", "connected" and the data state cannot be reached by hand. A scenario
 * builds the same values the real screen lives on and hands them over through
 * [OnboardingDemo]; in release this class does not exist and no scenario can be
 * requested.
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

        // The bond is confirmed and the identity exchange is running: the line
        // counts seconds next to the spinner (R43, INV-5).
        "checking" -> ready(
            pairing = CompanionPairingState.CheckingIdentity(DEMO_PEER),
            identitySeconds = CHECKING_SECONDS,
            identity = DIAGNOSED,
        )

        // The identity check passed: the stream is open.
        "connected" -> ready(pairing = CompanionPairingState.Connected(DEMO_PEER), identity = DIAGNOSED)

        // The pair is ours and the frames are not: «связь есть, но данные не идут».
        "no_data" -> ready(
            pairing = CompanionPairingState.LinkUpNoData(DEMO_PEER, code = 133),
            identity = DIAGNOSED.copy(subscribed = false),
            events = NO_DATA_EVENTS,
            openDiagnostics = true,
        )

        // The whole journal of a good attempt, expanded for the screenshot.
        "events" -> ready(
            pairing = CompanionPairingState.Connected(DEMO_PEER),
            identity = DIAGNOSED,
            events = CONNECTED_EVENTS,
            openDiagnostics = true,
        )

        // Another phone answered under the recorded pair (INV-20).
        "identity" -> ready(
            pairing = CompanionPairingState.IdentityMismatch(DEMO_PEER),
            identity = DIAGNOSED.copy(verdict = IdentityVerdict.PeerMismatch),
        )

        // The identity operation went unanswered: «Не отвечает» with two exits.
        "no_response" -> ready(
            pairing = CompanionPairingState.NoResponse(DEMO_PEER),
            identity = DIAGNOSED.copy(verdict = null),
        )

        // The two builds speak different schema majors (ADR-005).
        "version" -> ready(
            pairing = CompanionPairingState.VersionMismatch,
            identity = DIAGNOSED.copy(verdict = IdentityVerdict.VersionMismatch),
        )

        else -> null
    }

    /** The same model the device runs, with no text faked by hand. */
    private fun ready(
        pairing: CompanionPairingState,
        nowMillis: Long? = null,
        identitySeconds: Long? = null,
        identity: DiagnosticIdentity = DiagnosticIdentity(bonded = true),
        events: List<String> = emptyList(),
        openDiagnostics: Boolean = false,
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
                identitySeconds = identitySeconds,
                identity = identity,
                events = events,
            ),
        )
        return OnboardingDemo.Scenario(
            state = state as CompanionOnboardingState.Ready,
            pairing = pairing,
            nowMillis = nowMillis,
            openDiagnostics = openDiagnostics,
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

    /** Seconds the frozen identity check shows; a real one would keep counting. */
    private const val CHECKING_SECONDS: Long = 3L

    /** A completed identity exchange, as the diagnostics row reads it. */
    private val DIAGNOSED: DiagnosticIdentity = DiagnosticIdentity(
        announceWrites = 2,
        identityReads = 1,
        verdict = IdentityVerdict.Ok,
        bonded = true,
        subscribed = true,
    )

    /** The journal of a good attempt: what the rider copies when it works. */
    private val CONNECTED_EVENTS: List<String> = listOf(
        "0 мс  bond",
        "120 мс  gatt connected",
        "340 мс  services discovered",
        "520 мс  write announce ok",
        "700 мс  read identity ok",
        "760 мс  subscribe ok",
        "800 мс  identity ok",
    )

    /** The same attempt with the frame subscription refused by the OS. */
    private val NO_DATA_EVENTS: List<String> = listOf(
        "0 мс  bond",
        "120 мс  gatt connected",
        "340 мс  services discovered",
        "520 мс  write announce ok",
        "700 мс  read identity ok",
        "800 мс  identity ok",
        "980 мс  subscribe fail (133)",
        "5 000 мс  subscribe fail (133)",
    )

    /** The peer for the demo lines: no real address appears on an emulator. */
    private val DEMO_PEER: PairingPeer = PairingPeer(address = "AA:BB:CC:DD:EE:FF", name = "Pixel 9")
}
