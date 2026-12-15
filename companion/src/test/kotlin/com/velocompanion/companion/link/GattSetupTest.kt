package com.velocompanion.companion.link

import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.GATT_SUCCESS
import com.velocompanion.companion.pairing.IdentityStep
import com.velocompanion.companion.pairing.PairingClientFixture
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The GATT client setup order of companion (bug 1.11, E01-REQ-61/62).
 *
 * The JVM cannot run BluetoothGatt, so the transport's setup decision is a pure
 * value here. The fake link refuses a second request while the MTU exchange is
 * still outstanding, which is the behavior the real phones showed; the setup
 * must complete discovery and reach the identity exchange anyway.
 */
class GattSetupTest {

    @Test
    fun `connecting asks for the MTU exchange and nothing else yet`() {
        val setup = GattSetup()

        assertEquals(listOf<GattSetupAction>(GattSetupAction.RequestMtu), setup.onConnected())
        assertEquals(GattSetup.Phase.AwaitingMtu, setup.phase)
        assertEquals(0, setup.discoveryAttempts)
        assertFalse(setup.servicesReady)
        // A repeated connection event must not restart the setup.
        assertTrue(setup.onConnected().isEmpty())
    }

    @Test
    fun `existing bond - discovery starts from the MTU answer and finishes the setup`() {
        val setup = GattSetup()
        val link = SerializedGattLink(setup)

        link.connected()
        assertEquals(listOf<GattSetupAction>(GattSetupAction.RequestMtu), link.calls)
        assertFalse(link.servicesReady)
        assertEquals(0, link.refusedDiscoveries)

        link.answerMtu()
        assertEquals(
            listOf<GattSetupAction>(GattSetupAction.RequestMtu, GattSetupAction.DiscoverServices),
            link.calls,
        )
        assertFalse(link.servicesReady, "the services are not known before the callback")

        link.answerServices()
        assertTrue(link.servicesReady)
        assertEquals(
            listOf<GattSetupAction>(
                GattSetupAction.RequestMtu,
                GattSetupAction.DiscoverServices,
                GattSetupAction.RequestBalancedPriority,
            ),
            link.calls,
        )
        assertEquals(0, link.refusedDiscoveries)
    }

    @Test
    fun `the MTU timeout still starts discovery and a late answer changes nothing`() {
        val setup = GattSetup()
        setup.onConnected()

        assertEquals(listOf<GattSetupAction>(GattSetupAction.DiscoverServices), setup.onMtuUnavailable())
        assertTrue(setup.onMtuAnswered().isEmpty(), "a late MTU answer must not start discovery twice")
        assertEquals(listOf<GattSetupAction>(GattSetupAction.DiscoverServices), setup.onDiscoveryAttemptFailed())
    }

    @Test
    fun `a refused discovery is retried only inside its budget`() {
        val setup = GattSetup(maxDiscoveryAttempts = 2)
        setup.onConnected()
        setup.onMtuAnswered()

        assertEquals(1, setup.discoveryAttempts)
        assertEquals(listOf<GattSetupAction>(GattSetupAction.DiscoverServices), setup.onDiscoveryAttemptFailed())
        assertEquals(2, setup.discoveryAttempts)
        assertTrue(setup.onDiscoveryAttemptFailed().isEmpty())
        assertEquals(GattSetup.Phase.DiscoveryFailed, setup.phase)
        assertFalse(setup.servicesReady)
    }

    @Test
    fun `a failed discovery callback ends the setup without a priority request`() {
        val setup = GattSetup()
        setup.onConnected()
        setup.onMtuAnswered()

        assertTrue(setup.onServicesDiscovered(success = false).isEmpty())
        assertEquals(GattSetup.Phase.DiscoveryFailed, setup.phase)
        assertTrue(setup.onServicesDiscovered(success = true).isEmpty())
    }

    @Test
    fun `a duplicate discovery callback after success is ignored`() {
        val setup = GattSetup()
        setup.onConnected()
        setup.onMtuAnswered()

        assertEquals(
            listOf<GattSetupAction>(GattSetupAction.RequestBalancedPriority),
            setup.onServicesDiscovered(success = true),
        )
        assertTrue(setup.onServicesDiscovered(success = true).isEmpty())
        assertTrue(setup.onServicesDiscovered(success = false).isEmpty())
        assertEquals(GattSetup.Phase.ServicesReady, setup.phase)
    }

    @Test
    fun `disconnect resets the sequence for the next connection`() {
        val setup = GattSetup()
        setup.onConnected()
        setup.onMtuAnswered()
        setup.onServicesDiscovered(success = true)

        setup.onDisconnected()
        assertEquals(GattSetup.Phase.Idle, setup.phase)
        assertEquals(0, setup.discoveryAttempts)
        assertEquals(listOf<GattSetupAction>(GattSetupAction.RequestMtu), setup.onConnected())
    }

    @Test
    fun `fresh bond - the identity exchange completes after discovery`() {
        val fixture = PairingClientFixture()
        fixture.client.startSearch(1_000)
        val steps = fixture.client.onPeerFound(fixture.primary.peer(), bonded = false, nowMillis = 2_000)
        assertTrue(steps.isEmpty())
        assertEquals(
            CompanionPairingState.WaitingForBond(fixture.primary.peer()),
            fixture.client.state.value,
        )

        val setup = GattSetup()
        val link = SerializedGattLink(setup)
        link.connected()
        // The passkey can be confirmed before the setup has finished.
        val bondSteps = fixture.client.onBondReady(3_000)
        assertEquals(listOf<IdentityStep>(IdentityStep.WriteAnnounce), bondSteps)
        assertFalse(link.servicesReady)

        link.answerMtu()
        link.answerServices()
        assertTrue(link.servicesReady)

        assertEquals(
            listOf<IdentityStep>(IdentityStep.ReadIdentity),
            fixture.client.onAnnounceWritten(GATT_SUCCESS, 4_000),
        )
        assertTrue(fixture.client.onIdentityRead(fixture.primary.identity(), GATT_SUCCESS, 4_100).isEmpty())
        assertTrue(fixture.client.isIdentityConfirmed)
        assertNotNull(fixture.store.record)
        assertEquals(
            CompanionPairingState.Connected(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }

    @Test
    fun `existing bond - the identity exchange completes after discovery`() {
        val fixture = PairingClientFixture()
        fixture.client.startSearch(1_000)
        val steps = fixture.client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 2_000)
        assertEquals(listOf<IdentityStep>(IdentityStep.WriteAnnounce), steps)
        assertEquals(1, fixture.client.announceWrites)

        val setup = GattSetup()
        val link = SerializedGattLink(setup)
        link.connected()
        assertFalse(link.servicesReady)
        // The model has its step queued, but the transport cannot perform it
        // before the characteristics are discovered.
        fixture.client.onTick(2_500)
        assertEquals(1, fixture.client.announceWrites)

        link.answerMtu()
        link.answerServices()
        assertTrue(link.servicesReady)

        assertEquals(
            listOf<IdentityStep>(IdentityStep.ReadIdentity),
            fixture.client.onAnnounceWritten(GATT_SUCCESS, 3_000),
        )
        assertTrue(fixture.client.onIdentityRead(fixture.primary.identity(), GATT_SUCCESS, 3_100).isEmpty())
        assertTrue(fixture.client.isIdentityConfirmed)
        assertNotNull(fixture.store.record)
        assertEquals(
            CompanionPairingState.Connected(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }
}

/**
 * A phone that keeps one GATT request in flight: discovery is refused while the
 * MTU exchange is still outstanding, exactly the 0.3.7 failure.
 */
private class SerializedGattLink(private val setup: GattSetup) {

    val calls = mutableListOf<GattSetupAction>()
    var refusedDiscoveries: Int = 0
        private set
    var servicesReady: Boolean = false
        private set

    private var busy: String? = null

    fun connected(): List<GattSetupAction> = run(setup.onConnected())

    fun answerMtu() {
        check(busy == MTU) { "no MTU exchange in flight" }
        busy = null
        run(setup.onMtuAnswered())
    }

    fun answerServices(success: Boolean = true) {
        check(busy == DISCOVERY) { "no service discovery in flight" }
        busy = null
        run(setup.onServicesDiscovered(success))
    }

    private fun run(actions: List<GattSetupAction>): List<GattSetupAction> {
        var retry: List<GattSetupAction> = emptyList()
        actions.forEach { action ->
            calls += action
            when (action) {
                GattSetupAction.RequestMtu -> {
                    check(busy == null) { "$busy is still in flight" }
                    busy = MTU
                }

                GattSetupAction.DiscoverServices -> {
                    if (busy != null) {
                        refusedDiscoveries++
                        retry = setup.onDiscoveryAttemptFailed()
                    } else {
                        busy = DISCOVERY
                    }
                }

                GattSetupAction.RequestBalancedPriority -> Unit
            }
        }
        servicesReady = setup.servicesReady
        return retry
    }

    private companion object {
        const val MTU: String = "mtu"
        const val DISCOVERY: String = "discovery"
    }
}
