package com.velocompanion.companion.onboarding

import com.velocompanion.companion.link.AutoConnectBlockReason
import com.velocompanion.companion.link.AutoConnectMode
import com.velocompanion.companion.link.AutoConnectPhase
import com.velocompanion.companion.link.AutoConnectSnapshot
import com.velocompanion.companion.link.AutoConnectStopReason
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.RuntimePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The auto-connect screen states after pairing (R51, R52, E01-REQ-52..56).
 *
 * The emulator cannot reach a real BLE retry, so the visible states — connecting,
 * the retry countdown, scan, connected, blocked — are values proved on the JVM.
 */
class AutoConnectOnboardingTest {

    private val now = 100_000L
    private val peer = PairingPeer(address = "AA:BB:CC:DD:EE:01", name = "Pixel 9")

    private fun ready(
        auto: AutoConnectSnapshot,
        state: CompanionPairingState = CompanionPairingState.Idle,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        missing: List<String> = emptyList(),
        asked: Boolean = false,
    ): CompanionOnboardingState.Ready {
        val result = companionOnboarding(
            CompanionOnboardingInput(
                capabilities = DemoCapabilities,
                missingPermissions = missing,
                permissionsAsked = asked,
                rationaleVisible = false,
                bluetooth = bluetooth,
                state = state,
                nowMillis = now,
                autoConnect = auto,
            ),
        )
        return assertIs(result)
    }

    @Test
    fun `connecting shows podklyuchaemsya and hides the onboarding steps`() {
        val state = ready(
            AutoConnectSnapshot(
                phase = AutoConnectPhase.Connecting,
                attempt = 1,
                attemptInFlight = true,
                nextMode = AutoConnectMode.AUTO_CONNECT,
                nextAttemptAtMillis = now + 1_000L,
            ),
        )

        assertEquals(CompanionNotice.AutoConnecting, state.notice)
        assertFalse(state.showSteps)
        assertTrue(state.buttons.isEmpty(), "no tap is needed while an attempt is in flight")
    }

    @Test
    fun `the retry state shows seconds, attempt and the immediate action`() {
        val state = ready(
            AutoConnectSnapshot(
                phase = AutoConnectPhase.Waiting(AutoConnectMode.AUTO_CONNECT, now + 4_000L),
                attempt = 2,
                failures = 1,
                nextMode = AutoConnectMode.AUTO_CONNECT,
                nextAttemptAtMillis = now + 4_000L,
            ),
        )

        val notice = assertIs<CompanionNotice.AutoRetrying>(state.notice)
        assertEquals(4L, notice.seconds)
        assertEquals(AutoConnectMode.AUTO_CONNECT, notice.mode)
        assertEquals(2, notice.attempt)
        assertEquals(listOf(CompanionAction.ConnectNow), state.buttons.map { it.action })
        assertFalse(state.showSteps)
    }

    @Test
    fun `the scan fallback shows its own seconds and mode in diagnostics`() {
        val state = ready(
            AutoConnectSnapshot(
                phase = AutoConnectPhase.Scanning(now - 3_000L),
                attempt = 2,
                scanWindowsUsed = 1,
                nextMode = AutoConnectMode.SCAN,
                nextAttemptAtMillis = now + 7_000L,
            ),
        )

        assertEquals(CompanionNotice.AutoScanning(seconds = 3L), state.notice)
        assertEquals(listOf(CompanionAction.ConnectNow), state.buttons.map { it.action })
        assertEquals(AutoConnectMode.SCAN, state.diagnostics.autoConnect.mode)
        assertEquals(7L, state.diagnostics.autoConnect.retryInSeconds)
        assertTrue(autoConnectDiagnosticsText(state.diagnostics.autoConnect).contains("режим: скан"))
        assertTrue(autoConnectDiagnosticsText(state.diagnostics.autoConnect).contains("повтор через 7 с"))
    }

    @Test
    fun `connected is shown without a tap and keeps the connected peer`() {
        val state = ready(
            auto = AutoConnectSnapshot(
                phase = AutoConnectPhase.Connected(now - 2_000L),
                attempt = 1,
            ),
            state = CompanionPairingState.Connected(peer),
        )

        assertEquals(CompanionNotice.Connected(peer), state.notice)
        assertFalse(state.showSteps)
        assertTrue(state.buttons.isEmpty())
    }

    @Test
    fun `a connected link with the identity still idle says podklyucheno`() {
        val state = ready(
            AutoConnectSnapshot(
                phase = AutoConnectPhase.Connected(now - 2_000L),
                attempt = 1,
            ),
        )

        assertEquals(CompanionNotice.AutoConnected, state.notice)
        assertTrue(state.buttons.isEmpty())
    }

    @Test
    fun `a lost bond asks for pairing and never offers an automatic bond`() {
        val state = ready(AutoConnectSnapshot(phase = AutoConnectPhase.NeedsPairing))

        assertEquals(CompanionNotice.AutoNeedsPairing, state.notice)
        assertEquals(
            listOf(
                CompanionAction.OpenSystemScreen(SystemScreen.BluetoothSettings),
                CompanionAction.ForgetPair,
            ),
            state.buttons.map { it.action },
        )
        assertFalse(state.buttons.any { it.action == CompanionAction.Connect || it.action == CompanionAction.ConnectNow })
    }

    @Test
    fun `bluetooth off shows the explicit state and the enable action`() {
        val state = ready(
            auto = AutoConnectSnapshot(phase = AutoConnectPhase.Blocked(AutoConnectBlockReason.BLUETOOTH_OFF)),
            bluetooth = BluetoothStatus.OFF,
        )

        assertEquals(CompanionNotice.BluetoothOff, state.notice)
        assertEquals(
            listOf(CompanionAction.OpenSystemScreen(SystemScreen.EnableBluetooth)),
            state.buttons.map { it.action },
        )
        assertFalse(state.showSteps)
    }

    @Test
    fun `missing permission shows the request action`() {
        val state = ready(
            auto = AutoConnectSnapshot(phase = AutoConnectPhase.Blocked(AutoConnectBlockReason.PERMISSIONS)),
            missing = listOf(RuntimePermissions.BLUETOOTH_SCAN),
            asked = false,
        )

        assertEquals(CompanionNotice.PermissionMissing, state.notice)
        val action = assertIs<CompanionAction.RequestPermissions>(state.buttons.single().action)
        assertTrue(RuntimePermissions.BLUETOOTH_SCAN in action.permissions)
    }

    @Test
    fun `ride end stops with an explicit state and no dead button`() {
        val state = ready(
            AutoConnectSnapshot(phase = AutoConnectPhase.Stopped(AutoConnectStopReason.RIDE_ENDED)),
        )

        assertEquals(CompanionNotice.AutoStopped, state.notice)
        assertTrue(state.buttons.isEmpty())
    }

    @Test
    fun `the diagnostics line names the auto-connect mode and the next retry`() {
        val text = autoConnectDiagnosticsText(
            AutoConnectDiagnostics(
                active = true,
                phase = AutoConnectPhase.Waiting(AutoConnectMode.AUTO_CONNECT, now + 4_000L),
                mode = AutoConnectMode.AUTO_CONNECT,
                retryInSeconds = 4,
                attempt = 2,
                scanWindowsUsed = 1,
            ),
        )

        assertEquals(
            "ждём повтора · режим: autoConnect · повтор через 4 с · попытка 2 · окон скана 1",
            text,
        )
        assertEquals("автоподключение не запущено", autoConnectDiagnosticsText(AutoConnectDiagnostics()))
    }

    private object DemoCapabilities : PlatformCapabilities {
        override val requiresBleRuntimePermissions: Boolean = true
        override val requiresLocationForScan: Boolean = false
        override val supportsLeAdvertising: Boolean = true
        override val requiresNotificationPermission: Boolean = false
        override val meetsApiFloor: Boolean = true
        override val androidVersion: String = "Android (демонстрация)"
    }
}
