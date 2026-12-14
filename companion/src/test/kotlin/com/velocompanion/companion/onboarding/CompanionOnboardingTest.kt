package com.velocompanion.companion.onboarding

import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.PinSubmitResult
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
 * Онбординг руля на JVM: каждый отказ и каждая кнопка — значение.
 *
 * На эмуляторе нет BLE, поэтому «что видно при отказе» и «куда ведёт кнопка»
 * проверяются здесь, а не глазами на стенде (E01-REQ-70..81).
 */
class CompanionOnboardingTest {

    // --- Разрешения -------------------------------------------------------

    @Test
    fun `api 31 asks for scan and connect`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_SCAN),
            capabilities = capabilities(),
        )

        assertEquals(CompanionStep.Permissions, state.current)
        assertEquals(CompanionNotice.PermissionMissing, state.notice)
        assertEquals(
            CompanionAction.RequestPermissions(
                listOf(RuntimePermissions.BLUETOOTH_SCAN, RuntimePermissions.BLUETOOTH_CONNECT),
            ),
            state.buttons.first().action,
        )
        assertTrue(state.buttons.first().enabled)
    }

    @Test
    fun `older api asks for location instead of bluetooth permissions`() {
        val state = ready(
            missing = listOf(RuntimePermissions.ACCESS_FINE_LOCATION),
            capabilities = capabilities(requiresBleRuntimePermissions = false, requiresLocationForScan = true),
        )

        assertEquals(
            CompanionAction.RequestPermissions(listOf(RuntimePermissions.ACCESS_FINE_LOCATION)),
            state.buttons.first().action,
        )
    }

    @Test
    fun `permanent denial leads to app settings and names it`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_SCAN),
            asked = true,
            rationale = false,
        )

        val action = state.buttons.first().action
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

        assertIs<CompanionAction.RequestPermissions>(state.buttons.first().action)
        assertEquals(CompanionNotice.PermissionMissing, state.notice)
    }

    @Test
    fun `both apps agree on the permission names per api level`() {
        assertEquals(emptyList(), RuntimePermissions.forBle(setOf(BleAccess.SCAN), capabilities(requiresBleRuntimePermissions = false, requiresLocationForScan = false)))
        assertEquals(
            listOf(RuntimePermissions.ACCESS_FINE_LOCATION),
            RuntimePermissions.forBle(setOf(BleAccess.SCAN), capabilities(requiresBleRuntimePermissions = false, requiresLocationForScan = true)),
        )
        assertEquals(
            listOf(RuntimePermissions.BLUETOOTH_SCAN, RuntimePermissions.BLUETOOTH_CONNECT),
            RuntimePermissions.forBle(setOf(BleAccess.SCAN, BleAccess.CONNECT), capabilities()),
        )
        assertEquals(emptyList(), RuntimePermissions.forNotifications(capabilities()))
        assertEquals(
            listOf(RuntimePermissions.POST_NOTIFICATIONS),
            RuntimePermissions.forNotifications(capabilities(requiresNotificationPermission = true)),
        )
    }

    // --- Bluetooth --------------------------------------------------------

    @Test
    fun `bluetooth off offers the system enable dialog`() {
        val state = ready(bluetooth = BluetoothStatus.OFF)

        assertEquals(CompanionStep.Bluetooth, state.current)
        assertEquals(CompanionNotice.BluetoothOff, state.notice)
        val action = state.buttons.first().action as CompanionAction.OpenSystemScreen
        assertEquals(SystemScreen.EnableBluetooth, action.screen)
        assertEquals("android.bluetooth.adapter.action.REQUEST_ENABLE", action.screen.action)
    }

    @Test
    fun `missing adapter is an honest text with no enable button`() {
        val state = ready(bluetooth = BluetoothStatus.NO_ADAPTER)

        assertEquals(CompanionNotice.NoBluetoothAdapter, state.notice)
        assertTrue(state.buttons.none { it.action == CompanionAction.OpenSystemScreen(SystemScreen.EnableBluetooth) })
        assertFalse(state.buttons.first().enabled)
    }

    // --- Поиск и спаривание -----------------------------------------------

    @Test
    fun `pair button stays disabled until the primary is found`() {
        val state = ready(searching = true)

        assertEquals(CompanionStep.FindPhone, state.current)
        assertEquals(CompanionNotice.Searching, state.notice)
        val find = state.buttons.first { it.action == CompanionAction.FindPhone }
        assertTrue(find.enabled)
        val pair = state.buttons.first { it.action is CompanionAction.PairPhones }
        assertFalse(pair.enabled)
        assertEquals(BlockReason.NeedsPeer, pair.disabledReason)
    }

    @Test
    fun `found primary enables bonding and keeps the settings fallback`() {
        val state = ready(
            peerAddress = PEER,
            bond = BondStage.Required,
            pairing = CompanionPairingState.BondRequired(encryptionRequired = true),
        )

        assertEquals(CompanionStep.PairPhones, state.current)
        assertEquals(CompanionNotice.BondRequired, state.notice)
        val pair = state.buttons.first { it.action is CompanionAction.PairPhones }
        assertTrue(pair.enabled)
        assertEquals(CompanionAction.PairPhones(PEER), pair.action)
        assertNull(pair.disabledReason)
        val settings = state.buttons.first { it.action is CompanionAction.OpenSystemScreen }
        assertEquals(
            "android.settings.BLUETOOTH_SETTINGS",
            (settings.action as CompanionAction.OpenSystemScreen).screen.action,
        )
    }

    @Test
    fun `a found phone moves to pairing even before the system answers`() {
        val state = ready(peerAddress = PEER, bond = BondStage.Unknown)

        assertEquals(CompanionStep.PairPhones, state.current)
        assertEquals(CompanionNotice.PeerFound, state.notice)
        val pair = state.buttons.first { it.action is CompanionAction.PairPhones }
        assertFalse(pair.enabled)
        assertEquals(BlockReason.NeedsBond, pair.disabledReason)
    }

    @Test
    fun `bonding disables the button while the system dialog runs`() {
        val state = ready(peerAddress = PEER, bond = BondStage.Bonding)

        val pair = state.buttons.first { it.action is CompanionAction.PairPhones }
        assertFalse(pair.enabled)
        // Строка шага уже говорит, что система спрашивает подтверждение.
        assertEquals(CompanionNotice.Bonding, state.notice)
        assertNull(pair.disabledReason)
    }

    // --- PIN --------------------------------------------------------------

    @Test
    fun `pin entry enables submission`() {
        val state = ready(peerAddress = PEER, bond = BondStage.Bonded, pairing = CompanionPairingState.PinEntry)

        assertEquals(CompanionStep.EnterPin, state.current)
        assertTrue(state.pinEnabled)
        val submit = state.buttons.first { it.action == CompanionAction.SubmitPin }
        assertTrue(submit.enabled)
    }

    @Test
    fun `every pin result reaches the screen`() {
        val results = listOf(
            PinSubmitResult.Sent,
            PinSubmitResult.NoLink,
            PinSubmitResult.MissingPermissions,
            PinSubmitResult.InvalidPin,
            PinSubmitResult.NotAccepted,
        )
        results.forEach { result ->
            val state = ready(
                peerAddress = PEER,
                bond = BondStage.Bonded,
                pairing = CompanionPairingState.PinEntry,
                pinResult = result,
            )
            assertEquals(result, state.pinResult)
        }
    }

    @Test
    fun `wrong pin keeps the field and shows the attempt counter`() {
        val state = ready(
            peerAddress = PEER,
            bond = BondStage.Bonded,
            pairing = CompanionPairingState.WrongPin(attemptsLeft = 2),
        )

        assertEquals(CompanionStep.EnterPin, state.current)
        assertTrue(state.pinEnabled)
        assertEquals(CompanionNotice.WrongPin(attemptsLeft = 2), state.notice)
    }

    @Test
    fun `pairing in progress reports the failure count once`() {
        val state = ready(
            peerAddress = PEER,
            bond = BondStage.Bonded,
            pairing = CompanionPairingState.PairingInProgress(failures = 1),
        )

        assertEquals(CompanionNotice.Pairing(failures = 1), state.notice)
    }

    @Test
    fun `a scan that could not start says so instead of searching forever`() {
        val state = ready(searching = false, scanFailed = true)

        assertEquals(CompanionNotice.ScanFailed, state.notice)
        assertEquals(CompanionStep.FindPhone, state.current)
    }

    @Test
    fun `closed window explains itself and disables the pin button`() {
        val state = ready(
            peerAddress = PEER,
            bond = BondStage.Bonded,
            pairing = CompanionPairingState.WindowClosed,
        )

        assertEquals(CompanionNotice.WindowClosed, state.notice)
        assertFalse(state.pinEnabled)
        // Причина — в строке шага, второй раз под кнопкой её нет.
        assertFalse(state.buttons.first { it.action == CompanionAction.SubmitPin }.enabled)
        assertNull(state.buttons.first { it.action == CompanionAction.SubmitPin }.disabledReason)
    }

    @Test
    fun `lost bond sends the rider back to system pairing`() {
        val state = ready(peerAddress = PEER, pairing = CompanionPairingState.PairAgainNeeded)

        assertEquals(CompanionStep.PairPhones, state.current)
        assertEquals(CompanionNotice.PairAgain, state.notice)
    }

    @Test
    fun `confirmed pair finishes every step`() {
        val state = ready(peerAddress = PEER, bond = BondStage.Bonded, pairing = CompanionPairingState.Paired(7L))

        assertEquals(CompanionStep.Confirmed, state.current)
        assertTrue(state.steps.all { it.status == StepStatus.Done })
        assertTrue(state.buttons.isEmpty())
        assertEquals(CompanionNotice.Paired, state.notice)
    }

    @Test
    fun `six numbered steps are always on screen`() {
        val state = ready()

        assertEquals(6, state.steps.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), state.steps.map { it.step.number })
        // Разрешения выданы, адаптер включён — райдер стоит на поиске телефона.
        assertEquals(CompanionStep.FindPhone, state.steps.first { it.status == StepStatus.Current }.step)
        assertEquals(2, state.steps.count { it.status == StepStatus.Done })
    }

    @Test
    fun `device below the floor stops onboarding`() {
        val state = companionOnboarding(input(capabilities = capabilities(meetsApiFloor = false)))

        val unsupported = assertIs<CompanionOnboardingState.Unsupported>(state)
        assertEquals(COMPANION_MIN_API, unsupported.minimumApi)
    }

    private fun ready(
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        peerAddress: String? = null,
        searching: Boolean = false,
        bond: BondStage = BondStage.Unknown,
        pairing: CompanionPairingState = CompanionPairingState.Idle,
        pinResult: PinSubmitResult? = null,
        scanFailed: Boolean = false,
        capabilities: PlatformCapabilities = capabilities(),
    ): CompanionOnboardingState.Ready = assertIs(
        companionOnboarding(
            input(
                capabilities = capabilities,
                missing = missing,
                asked = asked,
                rationale = rationale,
                bluetooth = bluetooth,
                peerAddress = peerAddress,
                searching = searching,
                bond = bond,
                pairing = pairing,
                pinResult = pinResult,
                scanFailed = scanFailed,
            ),
        ),
    )

    private fun input(
        capabilities: PlatformCapabilities = capabilities(),
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        peerAddress: String? = null,
        searching: Boolean = false,
        bond: BondStage = BondStage.Unknown,
        pairing: CompanionPairingState = CompanionPairingState.Idle,
        pinResult: PinSubmitResult? = null,
        scanFailed: Boolean = false,
    ) = CompanionOnboardingInput(
        capabilities = capabilities,
        missingPermissions = missing,
        permissionsAsked = asked,
        rationaleVisible = rationale,
        bluetooth = bluetooth,
        peerAddress = peerAddress,
        searching = searching,
        bond = bond,
        pairing = pairing,
        pinResult = pinResult,
        scanFailed = scanFailed,
    )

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
        override val supportsStrongBox: Boolean = true,
    ) : PlatformCapabilities

    private companion object {
        const val PEER: String = "AA:BB:CC:DD:EE:FF"
    }
}
