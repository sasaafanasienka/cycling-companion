package com.velocompanion.primary.app

import com.velocompanion.primary.pairing.DiagnosticHandshake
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
 * The emulator has no BLE and no system bond, so "checking the link" and "not
 * responding" cannot be reached by hand. A scenario builds the same values the
 * real screen lives on and hands them over through [PairingDemo]; in release this
 * class does not exist and no scenario can be requested.
 */
object DebugPairingScenario {

    /** Registration in the debug provider, before the UI starts. */
    fun register() {
        PairingDemo.register { name -> scenario(name) }
    }

    private fun scenario(name: String): PairingDemo.Scenario? = when (name) {
        // The bond is confirmed and the handshake is running: the line counts
        // seconds next to the spinner (R43, INV-5).
        "checking" -> ready(
            pairing = PairingState.Bonded(DEMO_PEER),
            handshakeSeconds = CHECKING_SECONDS,
            handshake = DEMO_HANDSHAKE,
        )

        // The handshake went unanswered: «Не отвечает» with two real actions.
        "no_response" -> ready(pairing = PairingState.NoResponse(DEMO_PEER))

        // The two builds speak different schema majors (ADR-005).
        "version" -> ready(pairing = PairingState.VersionMismatch(DEMO_PEER))

        // A device found before the bond, so the step list can be photographed.
        "found" -> ready(pairing = PairingState.Found(DEMO_PEER))

        else -> null
    }

    /** The same model the device runs, with no text faked by hand. */
    private fun ready(
        pairing: PairingState,
        nowMillis: Long? = null,
        handshakeSeconds: Long? = null,
        handshake: DiagnosticHandshake = DiagnosticHandshake(bonded = true),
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
                handshakeSeconds = handshakeSeconds,
                handshake = handshake,
            ),
        )
        return PairingDemo.Scenario(
            state = state as PairingScreenState.Ready,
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
