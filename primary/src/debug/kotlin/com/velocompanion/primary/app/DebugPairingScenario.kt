package com.velocompanion.primary.app

import com.velocompanion.primary.pairing.DiagnosticIdentity
import com.velocompanion.primary.pairing.IdentityVerdict
import com.velocompanion.primary.pairing.PairingDemo
import com.velocompanion.primary.pairing.PairingPeer
import com.velocompanion.primary.pairing.PairingScreenInput
import com.velocompanion.primary.pairing.PairingScreenState
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.pairing.pairingScreen
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PlatformCapabilities

/**
 * Debug scenarios of the pairing screen: debug build only.
 *
 * The emulator has no BLE and no system bond, so "checking the link", "not
 * responding" and the data state cannot be reached by hand. A scenario builds
 * the same values the real screen lives on and hands them over through
 * [PairingDemo]; in release this class does not exist and no scenario can be
 * requested.
 */
object DebugPairingScenario {

    /** Registration in the debug provider, before the UI starts. */
    fun register() {
        PairingDemo.register { name -> scenario(name) }
    }

    private fun scenario(name: String): PairingDemo.Scenario? = when (name) {
        // The bond is confirmed and the identity exchange is running: the line
        // counts seconds next to the spinner (R43, INV-5).
        "checking" -> ready(
            pairing = PairingState.CheckingIdentity(DEMO_PEER),
            identitySeconds = CHECKING_SECONDS,
            identity = DIAGNOSED,
        )

        // The identity operation went unanswered: «Не отвечает» with two actions.
        "no_response" -> ready(
            pairing = PairingState.NoResponse(DEMO_PEER),
            identity = DIAGNOSED.copy(verdict = IdentityVerdict.Pending),
        )

        // The two builds speak different schema majors (ADR-005).
        "version" -> ready(
            pairing = PairingState.VersionMismatch(DEMO_PEER),
            identity = DIAGNOSED.copy(verdict = IdentityVerdict.VersionMismatch),
        )

        // A device found before the bond, so the step list can be photographed.
        "found" -> ready(pairing = PairingState.Found(DEMO_PEER))

        // Identity is fine and the frames are not: «связь есть, но данные не идут».
        "no_data" -> ready(
            pairing = PairingState.LinkUpNoData(DEMO_PEER, code = 133),
            identity = DIAGNOSED.copy(subscribed = false),
            events = NO_DATA_EVENTS,
            openDiagnostics = true,
        )

        // The whole journal of a good attempt, expanded for the screenshot.
        "events" -> ready(
            pairing = PairingState.Connected(DEMO_PEER),
            identity = DIAGNOSED,
            events = CONNECTED_EVENTS,
            openDiagnostics = true,
        )

        // The identity check passed: the stream is open.
        "connected" -> ready(pairing = PairingState.Connected(DEMO_PEER), identity = DIAGNOSED)

        else -> null
    }

    /** The same model the device runs, with no text faked by hand. */
    private fun ready(
        pairing: PairingState,
        nowMillis: Long? = null,
        identitySeconds: Long? = null,
        identity: DiagnosticIdentity = DiagnosticIdentity(bonded = true),
        events: List<String> = emptyList(),
        openDiagnostics: Boolean = false,
    ): PairingDemo.Scenario {
        val state = pairingScreen(
            PairingScreenInput(
                capabilities = DemoCapabilities,
                missingPermissions = emptyList(),
                permissionsAsked = true,
                rationaleVisible = false,
                bluetooth = BluetoothStatus.ON,
                state = pairing,
                pairKnown = false,
                nowMillis = nowMillis ?: 0L,
                recordedAddress = null,
                identitySeconds = identitySeconds,
                identity = identity,
                events = events,
            ),
        )
        return PairingDemo.Scenario(
            state = state as PairingScreenState.Ready,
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

    /** Seconds the frozen identity check shows; a real one would keep counting. */
    private const val CHECKING_SECONDS: Long = 3L

    /** A completed identity exchange, as the diagnostics row reads it. */
    private val DIAGNOSED: DiagnosticIdentity = DiagnosticIdentity(
        announced = true,
        identityReads = 1,
        verdict = IdentityVerdict.Ok,
        bonded = true,
        subscribed = true,
    )

    /** The journal of a good attempt: what the rider copies when it works. */
    private val CONNECTED_EVENTS: List<String> = listOf(
        "0 мс  bond",
        "120 мс  gatt connected",
        "520 мс  write announce ok",
        "700 мс  read identity ok",
        "760 мс  subscribe ok",
        "800 мс  identity ok",
    )

    /** The same attempt with the peer subscription refused. */
    private val NO_DATA_EVENTS: List<String> = listOf(
        "0 мс  bond",
        "120 мс  gatt connected",
        "520 мс  write announce ok",
        "700 мс  read identity ok",
        "800 мс  identity ok",
        "980 мс  subscribe fail",
        "5 000 мс  subscribe fail",
    )

    /** The peer for the demo lines: no real address appears on an emulator. */
    private val DEMO_PEER: PairingPeer = PairingPeer(address = "AA:BB:CC:DD:EE:FF", name = "Pixel 9")
}
