package com.velocompanion.primary.onboarding

import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.RuntimePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Онбординг основного телефона на JVM: шаги, кнопки и special access.
 *
 * Проверяется то, что нельзя увидеть без двух телефонов: какие разрешения
 * уходят в диалог, куда ведут кнопки и что показывает строка доступа к
 * уведомлениям (E01-REQ-70..81).
 */
class PrimaryOnboardingTest {

    // --- Разрешения -------------------------------------------------------

    @Test
    fun `api 33 asks for advertise connect and notifications`() {
        val state = ready(missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE))

        assertEquals(PrimaryStep.Permissions, state.current)
        assertEquals(PrimaryNotice.PermissionMissing, state.notice)
        assertEquals(
            PrimaryAction.RequestPermissions(
                listOf(
                    RuntimePermissions.BLUETOOTH_ADVERTISE,
                    RuntimePermissions.BLUETOOTH_CONNECT,
                    RuntimePermissions.POST_NOTIFICATIONS,
                ),
            ),
            state.buttons.first().action,
        )
    }

    @Test
    fun `notification permission appears only from api 33`() {
        assertEquals(
            listOf(RuntimePermissions.BLUETOOTH_ADVERTISE, RuntimePermissions.BLUETOOTH_CONNECT),
            primaryRequiredPermissions(capabilities(requiresNotificationPermission = false)),
        )
        assertEquals(
            listOf(
                RuntimePermissions.BLUETOOTH_ADVERTISE,
                RuntimePermissions.BLUETOOTH_CONNECT,
                RuntimePermissions.POST_NOTIFICATIONS,
            ),
            primaryRequiredPermissions(capabilities(requiresNotificationPermission = true)),
        )
    }

    @Test
    fun `permanent denial leads to app settings and names it`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE),
            asked = true,
            rationale = false,
        )

        val action = state.buttons.first().action as PrimaryAction.OpenSystemScreen
        assertEquals(PrimarySystemScreen.AppSettings, action.screen)
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", action.screen.action)
        assertEquals(PrimaryNotice.PermissionDeniedForGood, state.notice)
    }

    @Test
    fun `denial that still has a dialog keeps the request button`() {
        val state = ready(
            missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE),
            asked = true,
            rationale = true,
        )

        assertIs<PrimaryAction.RequestPermissions>(state.buttons.first().action)
    }

    @Test
    fun `opening the window is disabled until permissions are granted and the step says why`() {
        val state = ready(missing = listOf(RuntimePermissions.BLUETOOTH_ADVERTISE))

        val start = state.buttons.first { it.action == PrimaryAction.StartWindow }
        assertFalse(start.enabled)
        // Причина одна — в строке шага; кнопка не повторяет её второй раз.
        assertEquals(PrimaryNotice.PermissionMissing, state.notice)
        assertEquals(PrimaryStep.Permissions, state.current)
    }

    // --- Bluetooth --------------------------------------------------------

    @Test
    fun `bluetooth off offers the system enable dialog`() {
        val state = ready(bluetooth = BluetoothStatus.OFF)

        assertEquals(PrimaryStep.Bluetooth, state.current)
        val action = state.buttons.first().action as PrimaryAction.OpenSystemScreen
        assertEquals(PrimarySystemScreen.EnableBluetooth, action.screen)
        assertEquals("android.bluetooth.adapter.action.REQUEST_ENABLE", action.screen.action)
        assertEquals(PrimaryNotice.BluetoothOff, state.notice)
    }

    @Test
    fun `missing adapter has no enable button and stops the window`() {
        val state = ready(bluetooth = BluetoothStatus.NO_ADAPTER)

        assertEquals(PrimaryNotice.NoBluetoothAdapter, state.notice)
        assertTrue(state.buttons.none { it.action == PrimaryAction.StartWindow && it.enabled })
        assertTrue(state.buttons.none { (it.action as? PrimaryAction.OpenSystemScreen)?.screen == PrimarySystemScreen.EnableBluetooth })
    }

    // --- Окно сопряжения и PIN -------------------------------------------

    @Test
    fun `window step offers opening it`() {
        val state = ready()

        assertEquals(PrimaryStep.OpenWindow, state.current)
        assertEquals(PrimaryNotice.WindowNotOpen, state.notice)
        val start = state.buttons.first { it.action == PrimaryAction.StartWindow }
        assertTrue(start.enabled)
    }

    @Test
    fun `open window marks system pairing and pin entry as current`() {
        val state = ready(pairing = PairingState.WindowOpen(pin = "123456", expiresAtMillis = 5_000L, failures = 0))

        val current = state.steps.filter { it.status == PrimaryStepStatus.Current }.map { it.step }
        assertEquals(listOf(PrimaryStep.SystemPairing, PrimaryStep.EnterPinOnCompanion), current)
        assertEquals(PrimaryNotice.SystemPairingHint, state.notice)
        val settings = state.buttons
            .map { button -> button.action }
            .filterIsInstance<PrimaryAction.OpenSystemScreen>()
            .first()
        assertEquals("android.settings.BLUETOOTH_SETTINGS", settings.screen.action)
        // Главное действие при открытом окне — системное спаривание, а не
        // повторное открытие окна (DESIGN.md: акцент у главного действия).
        val primary = state.buttons.filter { it.primary }.map { it.action }
        assertEquals(listOf(PrimaryAction.OpenSystemScreen(PrimarySystemScreen.BluetoothSettings)), primary)
    }

    @Test
    fun `closed window sends the rider back to opening it`() {
        val state = ready(pairing = PairingState.WindowClosed(failures = 3))

        assertEquals(PrimaryStep.OpenWindow, state.current)
        assertEquals(PrimaryNotice.WindowClosed(failures = 3), state.notice)
        assertTrue(state.buttons.any { it.action == PrimaryAction.StartWindow })
    }

    @Test
    fun `expired window and a lost session each have their own line`() {
        val expired = ready(pairing = PairingState.WindowExpired(failures = 1))
        assertEquals(PrimaryNotice.WindowExpired, expired.notice)

        val pairAgain = ready(pairing = PairingState.PairAgainNeeded)
        assertEquals(PrimaryNotice.PairAgain, pairAgain.notice)

        val foreign = ready(pairing = PairingState.ForeignPeer)
        assertEquals(PrimaryNotice.ForeignPeer, foreign.notice)
    }

    @Test
    fun `confirmed pair finishes every step`() {
        val state = ready(pairing = PairingState.Paired(sessionId = 1L))

        assertEquals(PrimaryStep.Paired, state.current)
        assertTrue(state.steps.all { it.status == PrimaryStepStatus.Done })
        assertTrue(state.buttons.isEmpty())
        assertEquals(PrimaryNotice.Paired, state.notice)
    }

    // --- Слушатель уведомлений отложен до E04 -----------------------------

    @Test
    fun `no onboarding action opens the notification listener settings`() {
        val state = ready()

        val screens = state.buttons
            .mapNotNull { button -> (button.action as? PrimaryAction.OpenSystemScreen)?.screen }
        // Слушатель не объявлен до E04, поэтому системный список был бы пустым,
        // а кнопка — обманом; экрана со слушателем в модели нет вовсе.
        assertTrue(screens.none { screen -> screen.action.contains("NOTIFICATION_LISTENER", ignoreCase = true) })
        assertEquals(
            listOf(PrimarySystemScreen.BluetoothSettings),
            screens,
        )
    }

    @Test
    fun `listener access is never part of the runtime permission request`() {
        val requested = primaryRequiredPermissions(capabilities(requiresNotificationPermission = true))

        assertTrue(requested.none { it.contains("notification_listener", ignoreCase = true) })
        assertTrue(requested.none { it.contains("BIND_NOTIFICATION_LISTENER_SERVICE", ignoreCase = true) })
    }

    @Test
    fun `six numbered steps are always on screen`() {
        val state = ready()

        assertEquals(6, state.steps.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), state.steps.map { it.step.number })
    }

    @Test
    fun `device below the floor stops onboarding`() {
        val state = primaryOnboarding(input(capabilities = capabilities(meetsApiFloor = false)))

        val unsupported = assertIs<PrimaryOnboardingState.Unsupported>(state)
        assertEquals(PRIMARY_MIN_API, unsupported.minimumApi)
    }

    private fun ready(
        missing: List<String> = emptyList(),
        asked: Boolean = false,
        rationale: Boolean = false,
        bluetooth: BluetoothStatus = BluetoothStatus.ON,
        pairing: PairingState = PairingState.Idle,
        capabilities: PlatformCapabilities = capabilities(),
    ): PrimaryOnboardingState.Ready = assertIs(
        primaryOnboarding(
            input(
                capabilities = capabilities,
                missing = missing,
                asked = asked,
                rationale = rationale,
                bluetooth = bluetooth,
                pairing = pairing,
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
    ) = PrimaryOnboardingInput(
        capabilities = capabilities,
        missingPermissions = missing,
        permissionsAsked = asked,
        rationaleVisible = rationale,
        bluetooth = bluetooth,
        pairing = pairing,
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
        override val supportsStrongBox: Boolean = true,
    ) : PlatformCapabilities
}
