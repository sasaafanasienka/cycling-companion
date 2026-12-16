package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.link.LinkStartFailure
import com.velocompanion.primary.link.LinkStartResult
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.RuntimePermissions
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The pairing screen of `primary` on the JVM: steps, notices, buttons and the
 * single-tap Connect flow (R37..R52).
 *
 * What cannot be seen without two phones is checked here: which permissions go
 * into the system dialog, where the buttons lead, that no button is dead while
 * the search runs, and that the empty result appears after thirty seconds.
 */
class PrimaryPairingScreenTest {

    private val peer = PairingPeer(address = "AA:BB:CC:DD:EE:01", name = "Pixel на руле")

    @Test
    fun `a missing permission asks for advertise connect and notifications`() {
        val state = ready(missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE))

        assertEquals(PairingStep.Permissions, state.current)
        assertEquals(PairingNotice.PermissionMissing, state.notice)
        assertEquals(
            PairingAction.RequestPermissions(
                listOf(
                    RuntimePermissions.BLUETOOTH_ADVERTISE,
                    RuntimePermissions.BLUETOOTH_CONNECT,
                    RuntimePermissions.POST_NOTIFICATIONS,
                    RuntimePermissions.ACCESS_FINE_LOCATION,
                    RuntimePermissions.ACCESS_COARSE_LOCATION,
                ),
            ),
            state.buttons.single().action,
        )
    }

    @Test
    fun `a permanent denial leads to the app settings`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE),
            asked = true,
            rationale = false,
        )

        val action = assertIs<PairingAction.OpenSystemScreen>(state.buttons.single().action)
        assertEquals(PairingSystemScreen.AppSettings, action.screen)
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", action.screen.action)
        assertEquals(PairingNotice.PermissionDeniedForGood, state.notice)
    }

    @Test
    fun `bluetooth off offers the system enable request`() {
        val state = ready(bluetooth = BluetoothStatus.OFF)

        assertEquals(PairingStep.Bluetooth, state.current)
        val action = assertIs<PairingAction.OpenSystemScreen>(state.buttons.single().action)
        assertEquals(PairingSystemScreen.EnableBluetooth, action.screen)
        assertEquals("android.bluetooth.adapter.action.REQUEST_ENABLE", action.screen.action)
    }

    @Test
    fun `a missing adapter stops the flow without a dead button`() {
        val state = ready(bluetooth = BluetoothStatus.NO_ADAPTER)

        assertEquals(PairingStep.Bluetooth, state.current)
        assertEquals(PairingNotice.NoBluetoothAdapter, state.notice)
        assertTrue(state.buttons.isEmpty())
    }

    @Test
    fun `an idle screen offers the single connect action`() {
        val state = ready()

        assertEquals(PairingStep.Connect, state.current)
        assertEquals(PairingNotice.ReadyToConnect, state.notice)
        assertEquals(listOf(PairingButton(PairingAction.Connect, primary = true)), state.buttons)
    }

    @Test
    fun `while the search runs there is no button, only seconds`() {
        val state = ready(
            pairing = PairingState.Searching(startedAtMillis = 1_000),
            nowMillis = 13_000,
        )

        assertEquals(PairingStep.Connect, state.current)
        assertEquals(PairingNotice.Searching, state.notice)
        assertEquals(12L, state.searchingSeconds)
        assertTrue(state.buttons.isEmpty(), "no button that ignores taps (R48)")
    }

    @Test
    fun `after thirty seconds the result is explicitly empty and Retry appears`() {
        val state = ready(
            pairing = PairingState.Searching(startedAtMillis = 1_000),
            nowMillis = 31_000,
        )

        assertEquals(PairingNotice.SearchTimedOut, state.notice)
        assertEquals(30L, state.searchingSeconds)
        assertEquals(listOf(PairingButton(PairingAction.Retry, primary = true)), state.buttons)
    }

    @Test
    fun `the found phone is shown with its name and address and pairs on a tap`() {
        val state = ready(pairing = PairingState.Found(peer))

        assertEquals(PairingStep.FoundDevice, state.current)
        assertEquals(PairingNotice.Found(peer), state.notice)
        assertEquals(listOf(PairingButton(PairingAction.Pair, primary = true)), state.buttons)
    }

    @Test
    fun `a known pair also offers Forget pair on the found step`() {
        val state = ready(pairing = PairingState.Found(peer), pairKnown = true)

        assertEquals(
            listOf(
                PairingButton(PairingAction.Pair, primary = true),
                PairingButton(PairingAction.ForgetPair),
            ),
            state.buttons,
        )
    }

    @Test
    fun `bonding is a wait with no buttons and bonded is the identity check`() {
        val bonding = ready(pairing = PairingState.Bonding(peer))
        assertEquals(PairingStep.Bond, bonding.current)
        assertEquals(PairingNotice.Bonding(peer), bonding.notice)
        assertTrue(bonding.buttons.isEmpty())

        val bonded = ready(pairing = PairingState.CheckingIdentity(peer))
        assertEquals(PairingStep.Bond, bonded.current)
        assertEquals(PairingNotice.CheckingIdentity(peer), bonded.notice)
        assertTrue(bonded.buttons.isEmpty())
    }

    // --- the progress of the handshake (R43, INV-5) -----------------------

    @Test
    fun `a running identity check shows a spinner and the growing seconds`() {
        val state = ready(pairing = PairingState.CheckingIdentity(peer), identitySeconds = 4L)

        assertTrue(state.identityInProgress)
        assertEquals(4L, state.identitySeconds)
        assertEquals(PairingNotice.CheckingIdentity(peer, 4L), state.notice)
    }

    @Test
    fun `an error state has no spinner even when seconds are handed in`() {
        val state = ready(pairing = PairingState.NoResponse(peer), identitySeconds = 6L)

        assertFalse(state.identityInProgress)
        assertNull(state.identitySeconds)
        assertEquals(PairingNotice.NoResponse(peer), state.notice)
    }

    @Test
    fun `the diagnostics row names the identity facts`() {
        val identity = DiagnosticIdentity(
            announced = true,
            identityReads = 1,
            verdict = IdentityVerdict.Ok,
            bonded = true,
            subscribed = false,
        )
        val state = ready(pairing = PairingState.CheckingIdentity(peer), identity = identity)

        assertEquals(identity, state.diagnostics.identity)
        assertEquals(
            "сошлась · объявление: есть · чтений 1 · bond: есть · подписка на кадры: нет",
            identityDiagnosticsText(state.diagnostics.identity),
        )
    }

    @Test
    fun `the journal lines reach the diagnostics block`() {
        val state = ready(
            pairing = PairingState.Connected(peer),
            events = listOf("0 мс  bond", "800 мс  identity ok"),
        )

        assertEquals(listOf("0 мс  bond", "800 мс  identity ok"), state.diagnostics.events)
    }

    @Test
    fun `the data state has its own sentence and asks to reconnect`() {
        val state = ready(pairing = PairingState.LinkUpNoData(peer, code = 133))

        assertEquals(PairingStep.Data, state.current)
        assertEquals(PairingNotice.LinkUpNoData(peer, 133), state.notice)
        assertFalse(state.identityInProgress)
        assertEquals(
            listOf(
                PairingButton(PairingAction.Retry, primary = true),
                PairingButton(PairingAction.ForgetPair),
            ),
            state.buttons,
        )
        assertEquals(
            PairingStepStatus.Pending,
            state.steps.first { it.step == PairingStep.Connected }.status,
            "«данные не идут» не закрывает «Подключено»",
        )
        assertEquals(
            PairingStepStatus.Current,
            state.steps.first { it.step == PairingStep.Data }.status,
        )
        assertFalse(state.steps.all { it.status == PairingStepStatus.Done }, "«данные не идут» — не готово")
    }

    @Test
    fun `a failed bond lets the rider pair again`() {
        val state = ready(pairing = PairingState.BondFailed(peer))

        assertEquals(PairingStep.FoundDevice, state.current)
        assertEquals(PairingNotice.BondFailed(peer), state.notice)
        assertEquals(listOf(PairingButton(PairingAction.Pair, primary = true)), state.buttons)
    }

    @Test
    fun `a foreign phone says so and offers only to forget the pair`() {
        val state = ready(pairing = PairingState.IdentityMismatch(peer), pairKnown = true)

        assertEquals(PairingStep.FoundDevice, state.current)
        assertEquals(PairingNotice.IdentityMismatch(peer), state.notice)
        assertEquals(
            listOf(PairingButton(PairingAction.ForgetPair, primary = true)),
            state.buttons,
            "another phone is never paired over the record (ADR-006)",
        )
    }

    @Test
    fun `a connected link finishes every step`() {
        val state = ready(pairing = PairingState.Connected(peer))

        assertEquals(PairingStep.Connected, state.current)
        assertEquals(PairingNotice.Connected(peer), state.notice)
        assertTrue(state.steps.all { it.status == PairingStepStatus.Done })
        assertTrue(state.buttons.isEmpty())
    }

    @Test
    fun `seven numbered steps are always on screen`() {
        val state = ready()

        assertEquals(7, state.steps.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), state.steps.map { it.step.number })
    }

    @Test
    fun `a device below the floor stops the screen`() {
        val state = pairingScreen(input(capabilities = capabilities(meetsApiFloor = false)))

        val unsupported = assertIs<PairingScreenState.Unsupported>(state)
        assertEquals(PRIMARY_MIN_API, unsupported.minimumApi)
    }

    @Test
    fun `one tap walks permissions then bluetooth then the search`() {
        val missing = input(missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE))
        assertEquals(
            ConnectStep.RequestPermissions(
                listOf(
                    RuntimePermissions.BLUETOOTH_ADVERTISE,
                    RuntimePermissions.BLUETOOTH_CONNECT,
                    RuntimePermissions.POST_NOTIFICATIONS,
                    RuntimePermissions.ACCESS_FINE_LOCATION,
                    RuntimePermissions.ACCESS_COARSE_LOCATION,
                ),
            ),
            nextConnectStep(missing),
        )

        val deniedForGood = input(
            missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE),
            asked = true,
            rationale = false,
        )
        assertEquals(ConnectStep.OpenAppSettings, nextConnectStep(deniedForGood))

        assertEquals(ConnectStep.EnableBluetooth, nextConnectStep(input(bluetooth = BluetoothStatus.OFF)))
        assertEquals(ConnectStep.StartSearch, nextConnectStep(input()))
        assertEquals(ConnectStep.Blocked, nextConnectStep(input(bluetooth = BluetoothStatus.NO_ADAPTER)))
        assertEquals(
            ConnectStep.Blocked,
            nextConnectStep(input(capabilities = capabilities(meetsApiFloor = false))),
        )
    }

    @Test
    fun `the search timeout of the screen matches the pairing limits`() {
        assertEquals(PairingLimits.DEFAULT_SEARCH_TIMEOUT_MILLIS, 30_000L)
        val justBefore = ready(
            pairing = PairingState.Searching(startedAtMillis = 0),
            nowMillis = PairingLimits.DEFAULT_SEARCH_TIMEOUT_MILLIS - 1,
        )
        assertEquals(PairingNotice.Searching, justBefore.notice)
        assertFalse(justBefore.buttons.any { it.action == PairingAction.Retry })
    }

    @Test
    fun `the screen applies the limits it was given and not the shipped constant`() {
        val state = ready(
            pairing = PairingState.Searching(startedAtMillis = 0),
            nowMillis = 1_000,
            limits = PairingLimits(searchTimeoutMillis = 1_000),
        )

        assertEquals(PairingNotice.SearchTimedOut, state.notice)
        assertEquals(listOf(PairingButton(PairingAction.Retry, primary = true)), state.buttons)
    }

    @Test
    fun `a silent peer is a state with retry and forget pair`() {
        val state = ready(pairing = PairingState.NoResponse(peer))

        assertEquals(PairingStep.Bond, state.current)
        assertEquals(PairingNotice.NoResponse(peer), state.notice)
        assertEquals(
            listOf(
                PairingButton(PairingAction.Retry, primary = true),
                PairingButton(PairingAction.ForgetPair),
            ),
            state.buttons,
            "both actions work: retry repeats the handshake, forget returns to the start",
        )
    }

    @Test
    fun `an incompatible build is a state that offers a way out`() {
        val state = ready(pairing = PairingState.VersionMismatch(peer))

        assertEquals(PairingStep.FoundDevice, state.current)
        assertEquals(PairingNotice.VersionMismatch(peer), state.notice)
        assertEquals(listOf(PairingButton(PairingAction.ForgetPair, primary = true)), state.buttons)
    }

    // --- Advertising refusals (R41, R42) -----------------------------------

    @Test
    fun `a refused advertise says why and offers retry instead of counting seconds`() {
        val state = ready(
            pairing = PairingState.Searching(startedAtMillis = 0L),
            nowMillis = 2_000L,
            advertiseRefusal = refusal(LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS, code = 2),
        )

        assertEquals(
            PairingNotice.AdvertisingRefused(LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS),
            state.notice,
        )
        assertEquals(PairingStep.Connect, state.current)
        assertEquals(listOf(PairingButton(PairingAction.Retry, primary = true)), state.buttons)
        assertNull(state.searchingSeconds, "реклама не идёт — секунды поиска были бы ложью")
    }

    @Test
    fun `an internal advertise failure is a different cause than too many advertisers`() {
        val state = ready(advertiseRefusal = refusal(LinkStartFailure.ADVERTISE_INTERNAL_ERROR, code = 4))

        assertEquals(
            PairingNotice.AdvertisingRefused(LinkStartFailure.ADVERTISE_INTERNAL_ERROR),
            state.notice,
        )
    }

    // --- Diagnostics (INV-5) ----------------------------------------------

    @Test
    fun `the diagnostics line names the advertising state, the address and the code`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE),
            linkStage = LinkState.Connecting,
            recordedAddress = "AA:BB:CC:DD:EE:01",
            advertiseRefusal = refusal(LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS, code = 2),
        )

        val diagnostics = state.diagnostics
        assertEquals("Android 14 (API 34)", diagnostics.androidVersion)
        assertEquals(BluetoothStatus.ON, diagnostics.bluetooth)
        assertEquals(listOf(DiagnosticPermission.BLUETOOTH), diagnostics.permissions.missing)
        assertEquals(DiagnosticRadio.REFUSED, diagnostics.radio)
        assertEquals("AA:BB:CC:DD:EE:01", diagnostics.recordedAddress)
        assertEquals(2, diagnostics.lastErrorCode)
    }

    @Test
    fun `an idle screen advertises nothing and has no error`() {
        val state = ready(linkStage = LinkState.Idle)

        assertTrue(state.diagnostics.permissions.granted)
        assertEquals(DiagnosticRadio.IDLE, state.diagnostics.radio)
        assertNull(state.diagnostics.lastErrorCode)
        assertNull(state.diagnostics.recordedAddress)
    }

    @Test
    fun `the battery step opens only the system battery settings screen`() {
        val state = ready()

        assertEquals(
            PairingAction.OpenSystemScreen(PairingSystemScreen.BatteryOptimization),
            state.batteryAction,
        )
        assertEquals(
            "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS",
            (state.batteryAction as PairingAction.OpenSystemScreen).screen.action,
        )
    }

    private fun refusal(cause: LinkStartFailure, code: Int? = null): LinkStartResult.Refused =
        LinkStartResult.Refused(cause, code)

    private fun ready(
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        pairing: PairingState = PairingState.Idle,
        pairKnown: Boolean = false,
        nowMillis: Long = 0L,
        advertiseRefusal: LinkStartResult.Refused? = null,
        linkStage: LinkState = LinkState.Idle,
        recordedAddress: String? = null,
        limits: PairingLimits = PairingLimits(),
        capabilities: PlatformCapabilities = capabilities(),
        identitySeconds: Long? = null,
        identity: DiagnosticIdentity = DiagnosticIdentity(),
        events: List<String> = emptyList(),
    ): PairingScreenState.Ready = assertIs(
        pairingScreen(
            input(
                capabilities = capabilities,
                missing = missing,
                asked = asked,
                rationale = rationale,
                bluetooth = bluetooth,
                pairing = pairing,
                pairKnown = pairKnown,
                nowMillis = nowMillis,
                advertiseRefusal = advertiseRefusal,
                linkStage = linkStage,
                recordedAddress = recordedAddress,
                limits = limits,
                identitySeconds = identitySeconds,
                identity = identity,
                events = events,
            ),
        ),
    )

    private fun input(
        capabilities: PlatformCapabilities = capabilities(),
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        pairing: PairingState = PairingState.Idle,
        pairKnown: Boolean = false,
        nowMillis: Long = 0L,
        advertiseRefusal: LinkStartResult.Refused? = null,
        linkStage: LinkState = LinkState.Idle,
        recordedAddress: String? = null,
        limits: PairingLimits = PairingLimits(),
        identitySeconds: Long? = null,
        identity: DiagnosticIdentity = DiagnosticIdentity(),
        events: List<String> = emptyList(),
    ) = PairingScreenInput(
        capabilities = capabilities,
        missingPermissions = missing,
        permissionsAsked = asked,
        rationaleVisible = rationale,
        bluetooth = bluetooth,
        state = pairing,
        pairKnown = pairKnown,
        nowMillis = nowMillis,
        advertiseRefusal = advertiseRefusal,
        linkStage = linkStage,
        recordedAddress = recordedAddress,
        limits = limits,
        identitySeconds = identitySeconds,
        identity = identity,
        events = events,
    )

    private fun capabilities(
        requiresBleRuntimePermissions: Boolean = true,
        requiresNotificationPermission: Boolean = true,
        meetsApiFloor: Boolean = true,
    ): PlatformCapabilities = FakeCapabilities(
        requiresBleRuntimePermissions = requiresBleRuntimePermissions,
        requiresNotificationPermission = requiresNotificationPermission,
        meetsApiFloor = meetsApiFloor,
    )

    private data class FakeCapabilities(
        override val requiresBleRuntimePermissions: Boolean,
        override val requiresNotificationPermission: Boolean,
        override val meetsApiFloor: Boolean,
        override val requiresLocationForScan: Boolean = false,
        override val supportsLeAdvertising: Boolean = true,
        override val androidVersion: String = "Android 14 (API 34)",
    ) : PlatformCapabilities
}
