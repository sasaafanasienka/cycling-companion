package com.velocompanion.companion.onboarding

import com.velocompanion.companion.ble.LinkLossReason
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.link.LinkStartFailure
import com.velocompanion.companion.link.LinkStartResult
import com.velocompanion.companion.network.NetworkObservation
import com.velocompanion.companion.network.NetworkSnapshot
import com.velocompanion.companion.network.NetworkState
import com.velocompanion.companion.network.NetworkTransport
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.IdentityVerdict
import com.velocompanion.companion.pairing.PairingLimits
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.RuntimePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Companion onboarding on the JVM: every refusal and every button is a value.
 *
 * The emulator has no BLE, so "what is shown while searching", "what the rider
 * reads after 30 s" and "what the screen says to a stranger" are checked here and
 * not by eye on the stand (R39..R50, INV-5).
 */
class CompanionOnboardingTest {

    // --- Permissions -------------------------------------------------------

    @Test
    fun `api 31 asks for scan and connect`() {
        val state = ready(missing = listOf(RuntimePermissions.BLUETOOTH_SCAN))

        assertEquals(CompanionStep.Permissions, state.current)
        assertEquals(CompanionNotice.PermissionMissing, state.notice)
        assertEquals(
            CompanionAction.RequestPermissions(
                listOf(RuntimePermissions.BLUETOOTH_SCAN, RuntimePermissions.BLUETOOTH_CONNECT),
            ),
            state.buttons.single().action,
        )
        assertTrue(state.buttons.single().enabled)
    }

    @Test
    fun `older api asks for location instead of bluetooth permissions`() {
        val state = ready(
            missing = listOf(RuntimePermissions.ACCESS_FINE_LOCATION),
            capabilities = capabilities(requiresBleRuntimePermissions = false, requiresLocationForScan = true),
        )

        assertEquals(
            CompanionAction.RequestPermissions(listOf(RuntimePermissions.ACCESS_FINE_LOCATION)),
            state.buttons.single().action,
        )
    }

    @Test
    fun `permanent denial leads to app settings and names it`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_SCAN),
            asked = true,
            rationale = false,
        )

        val action = state.buttons.single().action
        assertEquals(CompanionAction.OpenSystemScreen(SystemScreen.AppSettings), action)
        assertEquals(
            "android.settings.APPLICATION_DETAILS_SETTINGS",
            (action as CompanionAction.OpenSystemScreen).screen.action,
        )
        assertEquals(CompanionNotice.PermissionDeniedForGood, state.notice)
    }

    @Test
    fun `denial that still has a dialog keeps the request button`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_SCAN),
            asked = true,
            rationale = true,
        )

        assertIs<CompanionAction.RequestPermissions>(state.buttons.single().action)
        assertEquals(CompanionNotice.PermissionMissing, state.notice)
    }

    @Test
    fun `both apps agree on the permission names per api level`() {
        assertEquals(
            emptyList(),
            RuntimePermissions.forBle(
                setOf(BleAccess.SCAN),
                capabilities(requiresBleRuntimePermissions = false, requiresLocationForScan = false),
            ),
        )
        assertEquals(
            listOf(RuntimePermissions.ACCESS_FINE_LOCATION),
            RuntimePermissions.forBle(
                setOf(BleAccess.SCAN),
                capabilities(requiresBleRuntimePermissions = false, requiresLocationForScan = true),
            ),
        )
        assertEquals(
            listOf(RuntimePermissions.BLUETOOTH_SCAN, RuntimePermissions.BLUETOOTH_CONNECT),
            RuntimePermissions.forBle(setOf(BleAccess.SCAN, BleAccess.CONNECT), capabilities()),
        )
    }

    // --- Bluetooth --------------------------------------------------------

    @Test
    fun `bluetooth off offers the system enable request`() {
        val state = ready(bluetooth = BluetoothStatus.OFF)

        assertEquals(CompanionStep.Bluetooth, state.current)
        assertEquals(CompanionNotice.BluetoothOff, state.notice)
        val action = state.buttons.single().action as CompanionAction.OpenSystemScreen
        assertEquals(SystemScreen.EnableBluetooth, action.screen)
        assertEquals("android.bluetooth.adapter.action.REQUEST_ENABLE", action.screen.action)
    }

    @Test
    fun `missing adapter is an honest text and no button at all`() {
        val state = ready(bluetooth = BluetoothStatus.NO_ADAPTER)

        assertEquals(CompanionStep.Bluetooth, state.current)
        assertEquals(CompanionNotice.NoBluetoothAdapter, state.notice)
        assertTrue(state.buttons.isEmpty(), "кнопки, которая ничего не делает, нет (R48)")
    }

    // --- Search: seconds, timeout, retry (R47..R50) ------------------------

    @Test
    fun `while the search runs there is no search button and the seconds are shown`() {
        val state = ready(
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = 7_000L,
        )

        assertEquals(CompanionStep.Connect, state.current)
        assertEquals(CompanionNotice.Searching(seconds = 7), state.notice)
        assertEquals(7L, state.searchingSeconds)
        assertTrue(state.buttons.isEmpty(), "кнопка, игнорирующая нажатия, запрещена (R48)")
    }

    @Test
    fun `thirty seconds without a device gives an empty result and retry`() {
        val state = ready(
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = PairingLimits.DEFAULT_SEARCH_TIMEOUT_MILLIS,
        )

        assertEquals(CompanionNotice.SearchTimedOut, state.notice)
        assertEquals(listOf(OnboardingButton(CompanionAction.Retry)), state.buttons)
        assertEquals(30L, state.searchingSeconds)
    }

    @Test
    fun `one second before the timeout the search is still running`() {
        val state = ready(
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = PairingLimits.DEFAULT_SEARCH_TIMEOUT_MILLIS - 1_000L,
        )

        assertIs<CompanionNotice.Searching>(state.notice)
        assertEquals(29L, state.searchingSeconds)
        assertTrue(state.buttons.isEmpty())
    }

    @Test
    fun `the screen applies the limits it was given and not the shipped constant`() {
        val state = ready(
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = 1_000L,
            limits = PairingLimits(searchTimeoutMillis = 1_000),
        )

        assertEquals(CompanionNotice.SearchTimedOut, state.notice)
        assertEquals(listOf(OnboardingButton(CompanionAction.Retry)), state.buttons)
        assertEquals(1L, state.searchingSeconds)
    }

    @Test
    fun `connect is the only action before the search starts`() {
        val state = ready()

        assertEquals(CompanionStep.Connect, state.current)
        assertEquals(CompanionNotice.ReadyToConnect, state.notice)
        assertEquals(listOf(OnboardingButton(CompanionAction.Connect)), state.buttons)
    }

    @Test
    fun `a scan that could not start says so instead of searching forever`() {
        val state = ready(scanRefusal = refusal(LinkStartFailure.SCAN_REFUSED))

        assertEquals(CompanionNotice.ScanRefused, state.notice)
        assertEquals(CompanionStep.Connect, state.current)
        assertEquals(listOf(OnboardingButton(CompanionAction.Retry)), state.buttons)
    }

    @Test
    fun `a scan that never started is not a search and offers retry at once`() {
        val state = ready(
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = 2_000L,
            scanRefusal = refusal(LinkStartFailure.SCAN_REFUSED),
        )

        assertEquals(CompanionNotice.ScanRefused, state.notice)
        assertEquals(CompanionStep.Connect, state.current)
        assertEquals(listOf(OnboardingButton(CompanionAction.Retry)), state.buttons)
        assertNull(state.searchingSeconds, "отказ — не поиск: секунды не считаются")
    }

    @Test
    fun `a throttled scan asks for half a minute and keeps retry`() {
        val state = ready(
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = 3_000L,
            scanRefusal = refusal(LinkStartFailure.SCAN_THROTTLED, code = 6),
        )

        assertEquals(CompanionNotice.ScanThrottled, state.notice)
        assertEquals(listOf(OnboardingButton(CompanionAction.Retry)), state.buttons)
        assertEquals(6, state.diagnostics.lastErrorCode)
    }

    // --- Diagnostics (INV-5) ----------------------------------------------

    @Test
    fun `the diagnostics line names the facts the rider asks about`() {
        val state = ready(
            bluetooth = BluetoothStatus.ON,
            missing = listOf(RuntimePermissions.ACCESS_FINE_LOCATION),
            state = CompanionPairingState.Searching(startedAtMillis = 0L),
            nowMillis = 2_000L,
            linkStage = LinkState.Connecting,
            recordedAddress = "AA:BB:CC:DD:EE:01",
        )

        val diagnostics = state.diagnostics
        assertEquals("Android 14 (API 34)", diagnostics.androidVersion)
        assertEquals(BluetoothStatus.ON, diagnostics.bluetooth)
        assertEquals(listOf(DiagnosticPermission.LOCATION), diagnostics.permissions.missing)
        assertEquals(DiagnosticRadio.SEARCHING, diagnostics.radio)
        assertEquals("AA:BB:CC:DD:EE:01", diagnostics.recordedAddress)
        assertNull(diagnostics.lastErrorCause)
        assertNull(diagnostics.lastErrorCode)
    }

    @Test
    fun `diagnostics keep the refused code and the stopped radio`() {
        val state = ready(
            linkStage = LinkState.Lost(LinkLossReason.CONNECTION_FAILED),
            scanRefusal = refusal(LinkStartFailure.SCAN_THROTTLED, code = 6),
        )

        assertEquals(DiagnosticRadio.REFUSED, state.diagnostics.radio)
        assertEquals(LinkStartFailure.SCAN_THROTTLED, state.diagnostics.lastErrorCause)
        assertEquals(6, state.diagnostics.lastErrorCode)
    }

    @Test
    fun `granted permissions read as granted`() {
        val state = ready(linkStage = LinkState.Idle)

        assertTrue(state.diagnostics.permissions.granted)
        assertEquals(DiagnosticRadio.IDLE, state.diagnostics.radio)
    }

    // --- Found, waiting, connected (R39..R43) -----------------------------

    @Test
    fun `a found phone waits for the primary and offers no dead button`() {
        val state = ready(state = CompanionPairingState.WaitingForBond(PEER))

        assertEquals(CompanionStep.ConfirmOnPrimary, state.current)
        assertEquals(CompanionNotice.WaitingForBond(PEER), state.notice)
        assertTrue(state.buttons.isEmpty())
        assertEquals(StepStatus.Done, step(state, CompanionStep.Found).status)
        assertEquals(StepStatus.Current, step(state, CompanionStep.ConfirmOnPrimary).status)
    }

    @Test
    fun `a bonded phone is checking identity`() {
        val state = ready(state = CompanionPairingState.CheckingIdentity(PEER))

        assertEquals(CompanionStep.ConfirmOnPrimary, state.current)
        assertEquals(CompanionNotice.CheckingIdentity(PEER), state.notice)
    }

    @Test
    fun `a lost bond sends the rider back to the primary with two real actions`() {
        val state = ready(state = CompanionPairingState.BondMissing(PEER))

        assertEquals(CompanionStep.ConfirmOnPrimary, state.current)
        assertEquals(CompanionNotice.BondMissing(PEER), state.notice)
        assertEquals(
            listOf(
                OnboardingButton(CompanionAction.OpenSystemScreen(SystemScreen.BluetoothSettings)),
                OnboardingButton(CompanionAction.Retry),
                OnboardingButton(CompanionAction.ForgetPair),
            ),
            state.buttons,
        )
    }

    @Test
    fun `an unanswered handshake offers retry and forget pair`() {
        val state = ready(state = CompanionPairingState.NoResponse(PEER))

        assertEquals(CompanionStep.ConfirmOnPrimary, state.current)
        assertEquals(CompanionNotice.NoResponse(PEER), state.notice)
        assertEquals(
            listOf(
                OnboardingButton(CompanionAction.Retry),
                OnboardingButton(CompanionAction.ForgetPair),
            ),
            state.buttons,
        )
    }

    @Test
    fun `connected finishes every step and leaves one line`() {
        val state = ready(state = CompanionPairingState.Connected(PEER))

        assertEquals(CompanionStep.Connected, state.current)
        assertEquals(CompanionNotice.Connected(PEER), state.notice)
        assertTrue(state.steps.all { it.status == StepStatus.Done })
        assertTrue(state.buttons.isEmpty())
    }

    // --- the progress of the handshake (R43, INV-5) -----------------------

    @Test
    fun `a running identity check shows a spinner and the growing seconds`() {
        val state = ready(
            state = CompanionPairingState.CheckingIdentity(PEER),
            identitySeconds = 3L,
        )

        assertTrue(state.identityInProgress)
        assertEquals(3L, state.identitySeconds)
        assertEquals(CompanionNotice.CheckingIdentity(PEER, 3L), state.notice)
    }

    @Test
    fun `an error state has no spinner even when seconds are handed in`() {
        // A stale number must not leave a spinning wheel under «Не отвечает».
        val state = ready(
            state = CompanionPairingState.NoResponse(PEER),
            identitySeconds = 6L,
        )

        assertFalse(state.identityInProgress)
        assertNull(state.identitySeconds)
        assertEquals(CompanionNotice.NoResponse(PEER), state.notice)
    }

    @Test
    fun `the diagnostics row names the identity facts`() {
        val identity = DiagnosticIdentity(
            announceWrites = 2,
            identityReads = 1,
            verdict = IdentityVerdict.PeerMismatch,
            bonded = true,
            subscribed = false,
        )
        val state = ready(
            state = CompanionPairingState.CheckingIdentity(PEER),
            identitySeconds = 1L,
            identity = identity,
        )

        assertEquals(identity, state.diagnostics.identity)
        assertEquals(
            "чужой телефон · объявлений 2 · чтений 1 · bond: есть · подписка на кадры: нет",
            identityDiagnosticsText(state.diagnostics.identity),
        )
    }

    @Test
    fun `the identity line names every verdict without a code on the screen`() {
        assertEquals(
            "нет ответа · объявлений 0 · чтений 0 · bond: нет · подписка на кадры: нет",
            identityDiagnosticsText(DiagnosticIdentity()),
        )
        assertEquals(
            "сошлась · объявлений 1 · чтений 1 · bond: есть · подписка на кадры: есть",
            identityDiagnosticsText(
                DiagnosticIdentity(
                    announceWrites = 1,
                    identityReads = 1,
                    verdict = IdentityVerdict.Ok,
                    bonded = true,
                    subscribed = true,
                ),
            ),
        )
        assertEquals(
            "версии несовместимы · объявлений 1 · чтений 0 · bond: есть · подписка на кадры: нет",
            identityDiagnosticsText(
                DiagnosticIdentity(
                    announceWrites = 1,
                    verdict = IdentityVerdict.VersionMismatch,
                    bonded = true,
                ),
            ),
        )
    }

    @Test
    fun `the journal lines reach the diagnostics block`() {
        val state = ready(
            state = CompanionPairingState.Connected(PEER),
            events = listOf("0 мс  bond", "800 мс  identity ok"),
        )

        assertEquals(listOf("0 мс  bond", "800 мс  identity ok"), state.diagnostics.events)
    }

    @Test
    fun `the data state has its own sentence and its own action`() {
        val state = ready(state = CompanionPairingState.LinkUpNoData(PEER, code = 133))

        assertEquals(CompanionStep.Data, state.current)
        assertEquals(CompanionNotice.LinkUpNoData(PEER, 133), state.notice)
        assertFalse(state.identityInProgress)
        assertEquals(
            listOf(
                OnboardingButton(CompanionAction.Resubscribe),
                OnboardingButton(CompanionAction.ForgetPair),
            ),
            state.buttons,
        )
        assertEquals(StepStatus.Pending, step(state, CompanionStep.Connected).status)
        assertEquals(StepStatus.Current, step(state, CompanionStep.Data).status)
        assertFalse(state.steps.all { it.status == StepStatus.Done }, "«данные не идут» — не готово")
    }

    // --- Refusals: identity and versions (INV-20, ADR-005) ----------------

    @Test
    fun `another phone is named and offers the way out of the loop`() {
        val state = ready(state = CompanionPairingState.IdentityMismatch(PEER))

        assertEquals(CompanionStep.Found, state.current)
        assertEquals(CompanionNotice.ForeignPeer(PEER), state.notice)
        assertEquals(
            listOf(
                OnboardingButton(CompanionAction.ForgetPair),
                OnboardingButton(CompanionAction.Retry),
            ),
            state.buttons,
        )
    }

    @Test
    fun `an incompatible build says so instead of pretending`() {
        val state = ready(state = CompanionPairingState.VersionMismatch)

        assertEquals(CompanionNotice.VersionMismatch, state.notice)
        assertEquals(CompanionStep.Found, state.current)
    }

    // --- The single tap: permissions, then Bluetooth, then search ----------

    @Test
    fun `one tap asks for permissions first`() {
        val input = input(missing = listOf(RuntimePermissions.BLUETOOTH_SCAN))

        assertEquals(
            ConnectStep.RequestPermissions(
                listOf(RuntimePermissions.BLUETOOTH_SCAN, RuntimePermissions.BLUETOOTH_CONNECT),
            ),
            nextConnectStep(input),
        )
    }

    @Test
    fun `one tap turns bluetooth on next`() {
        val input = input(bluetooth = BluetoothStatus.OFF)

        assertEquals(ConnectStep.EnableBluetooth, nextConnectStep(input))
    }

    @Test
    fun `one tap starts the search when everything is ready`() {
        assertEquals(ConnectStep.StartSearch, nextConnectStep(input()))
    }

    @Test
    fun `a permanent denial ends in app settings`() {
        val input = input(missing = listOf(RuntimePermissions.BLUETOOTH_SCAN), asked = true, rationale = false)

        assertEquals(ConnectStep.OpenAppSettings, nextConnectStep(input))
    }

    @Test
    fun `no adapter blocks the tap instead of opening a dead end`() {
        val input = input(bluetooth = BluetoothStatus.NO_ADAPTER)

        assertEquals(ConnectStep.Blocked, nextConnectStep(input))
    }

    // --- Shape of the screen ----------------------------------------------

    @Test
    fun `seven numbered steps are always on screen`() {
        val state = ready()

        assertEquals(7, state.steps.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), state.steps.map { it.step.number })
        assertEquals(CompanionStep.Connect, state.steps.first { it.status == StepStatus.Current }.step)
        assertEquals(2, state.steps.count { it.status == StepStatus.Done })
    }

    @Test
    fun `device below the floor stops onboarding`() {
        val state = companionOnboarding(input(capabilities = capabilities(meetsApiFloor = false)))

        val unsupported = assertIs<CompanionOnboardingState.Unsupported>(state)
        assertEquals(COMPANION_MIN_API, unsupported.minimumApi)
    }

    @Test
    fun `api 33 also asks for the ongoing notification permission`() {
        val state = ready(
            missing = listOf(RuntimePermissions.POST_NOTIFICATIONS),
            capabilities = capabilities(requiresNotificationPermission = true),
        )

        assertEquals(CompanionStep.Permissions, state.current)
        assertEquals(
            CompanionAction.RequestPermissions(
                listOf(
                    RuntimePermissions.BLUETOOTH_SCAN,
                    RuntimePermissions.BLUETOOTH_CONNECT,
                    RuntimePermissions.POST_NOTIFICATIONS,
                ),
            ),
            state.buttons.single().action,
        )
    }

    @Test
    fun `the battery step opens only the system battery settings screen`() {
        val state = ready()

        assertEquals(
            CompanionAction.OpenSystemScreen(SystemScreen.BatteryOptimization),
            state.batteryAction,
        )
        assertEquals(
            "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS",
            (state.batteryAction as CompanionAction.OpenSystemScreen).screen.action,
        )
    }

    @Test
    fun `the diagnostics row shows the network state and preferred transport`() {
        val ready = ready(
            network = NetworkSnapshot(
                state = NetworkState.UP,
                transport = NetworkTransport.BLUETOOTH,
            ),
        )

        assertEquals(NetworkState.UP, ready.diagnostics.network.state)
        assertEquals(NetworkTransport.BLUETOOTH, ready.diagnostics.network.transport)
        assertEquals(
            "состояние: up · транспорт: bluetooth",
            networkDiagnosticsText(ready.diagnostics.network),
        )

        val unavailable = NetworkSnapshot(
            state = NetworkState.UNKNOWN,
            transport = NetworkTransport.NONE,
            observation = NetworkObservation.Unavailable("система не дала наблюдать за сетью"),
        )
        assertEquals(
            "состояние: unknown · транспорт: none · наблюдение недоступно: система не дала наблюдать за сетью",
            networkDiagnosticsText(unavailable),
        )
    }

    private fun step(
        state: CompanionOnboardingState.Ready,
        step: CompanionStep,
    ): StepView = state.steps.first { it.step == step }

    private fun ready(
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        state: CompanionPairingState = CompanionPairingState.Idle,
        nowMillis: Long = 0L,
        scanRefusal: LinkStartResult.Refused? = null,
        linkStage: LinkState = LinkState.Idle,
        recordedAddress: String? = null,
        limits: PairingLimits = PairingLimits(),
        capabilities: PlatformCapabilities = capabilities(),
        identitySeconds: Long? = null,
        identity: DiagnosticIdentity = DiagnosticIdentity(),
        events: List<String> = emptyList(),
        network: NetworkSnapshot = NetworkSnapshot(),
    ): CompanionOnboardingState.Ready = assertIs(
        companionOnboarding(
            input(
                capabilities = capabilities,
                missing = missing,
                asked = asked,
                rationale = rationale,
                bluetooth = bluetooth,
                state = state,
                nowMillis = nowMillis,
                scanRefusal = scanRefusal,
                linkStage = linkStage,
                recordedAddress = recordedAddress,
                limits = limits,
                identitySeconds = identitySeconds,
                identity = identity,
                events = events,
                network = network,
            ),
        ),
    )

    private fun input(
        capabilities: PlatformCapabilities = capabilities(),
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        state: CompanionPairingState = CompanionPairingState.Idle,
        nowMillis: Long = 0L,
        scanRefusal: LinkStartResult.Refused? = null,
        linkStage: LinkState = LinkState.Idle,
        recordedAddress: String? = null,
        limits: PairingLimits = PairingLimits(),
        identitySeconds: Long? = null,
        identity: DiagnosticIdentity = DiagnosticIdentity(),
        events: List<String> = emptyList(),
        network: NetworkSnapshot = NetworkSnapshot(),
    ) = CompanionOnboardingInput(
        capabilities = capabilities,
        missingPermissions = missing,
        permissionsAsked = asked,
        rationaleVisible = rationale,
        bluetooth = bluetooth,
        state = state,
        nowMillis = nowMillis,
        scanRefusal = scanRefusal,
        linkStage = linkStage,
        recordedAddress = recordedAddress,
        limits = limits,
        identitySeconds = identitySeconds,
        identity = identity,
        events = events,
        network = network,
    )

    private fun refusal(cause: LinkStartFailure, code: Int? = null): LinkStartResult.Refused =
        LinkStartResult.Refused(cause, code)

    private fun capabilities(
        requiresBleRuntimePermissions: Boolean = true,
        requiresLocationForScan: Boolean = false,
        requiresNotificationPermission: Boolean = false,
        meetsApiFloor: Boolean = true,
    ): PlatformCapabilities = FakeCapabilities(
        requiresBleRuntimePermissions = requiresBleRuntimePermissions,
        requiresLocationForScan = requiresLocationForScan,
        requiresNotificationPermission = requiresNotificationPermission,
        meetsApiFloor = meetsApiFloor,
    )

    private data class FakeCapabilities(
        override val requiresBleRuntimePermissions: Boolean,
        override val requiresLocationForScan: Boolean,
        override val requiresNotificationPermission: Boolean,
        override val meetsApiFloor: Boolean,
        override val supportsLeAdvertising: Boolean = true,
        override val androidVersion: String = "Android 14 (API 34)",
    ) : PlatformCapabilities

    private companion object {
        val PEER: PairingPeer = PairingPeer(address = "AA:BB:CC:DD:EE:FF", name = "Pixel 9")
    }
}
