package com.velocompanion.companion.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The network state machine of E06 (E06-REQ-01..17): callback sequences on
 * reduced platform capabilities, no Android classes and no timer.
 */
class NetworkProbeTest {

    private val bluetooth = NetworkFacts(bluetooth = true, internet = true, validated = true)
    private val wifi = NetworkFacts(wifi = true, internet = true, validated = true)
    private val unvalidatedBluetooth = NetworkFacts(bluetooth = true, internet = true, validated = false)
    private val unvalidatedWifi = NetworkFacts(wifi = true, internet = true, validated = false)
    private val wifiWithoutInternet = NetworkFacts(wifi = true, internet = false, validated = false)
    private val bluetoothWithoutInternet = NetworkFacts(bluetooth = true, internet = false, validated = false)

    private fun NetworkProbe.state(): NetworkState = snapshot.value.state

    private fun NetworkProbe.transport(): NetworkTransport = snapshot.value.transport

    @Test
    fun `before the first report the state is unknown and tiles are unavailable`() {
        val probe = NetworkProbe()

        assertEquals(NetworkState.UNKNOWN, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
        assertTrue(probe.snapshot.value.observationAvailable)
        assertTrue(probe.snapshot.value.suggestWifiReserve)
    }

    @Test
    fun `the first report without any network is off`() {
        val probe = NetworkProbe()

        probe.onNetworkReport(emptyMap())

        assertEquals(NetworkState.OFF, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
    }

    @Test
    fun `a validated bluetooth network is up and preferred`() {
        val probe = NetworkProbe()

        probe.onNetworkAvailable(1L, bluetooth)

        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.BLUETOOTH, probe.transport())
        assertEquals(TileAccess.AVAILABLE, probe.snapshot.value.tileAccess)
        assertTrue(probe.snapshot.value.bluetoothTetheringUp)
        assertFalse(probe.snapshot.value.suggestWifiReserve)
    }

    @Test
    fun `only a validated wifi network is accepted as up with the wifi reserve`() {
        val probe = NetworkProbe()

        probe.onNetworkAvailable(1L, wifi)

        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.WIFI, probe.transport())
        assertEquals(TileAccess.AVAILABLE, probe.snapshot.value.tileAccess)
        assertFalse(probe.snapshot.value.bluetoothTetheringUp)
        assertFalse(probe.snapshot.value.suggestWifiReserve)
    }

    @Test
    fun `a network without internet capability is off`() {
        val probe = NetworkProbe()

        probe.onNetworkReport(mapOf(1L to wifiWithoutInternet, 2L to bluetoothWithoutInternet))

        assertEquals(NetworkState.OFF, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
    }

    @Test
    fun `an unvalidated internet network is no upstream`() {
        val probe = NetworkProbe()

        probe.onNetworkReport(mapOf(1L to unvalidatedWifi, 2L to unvalidatedBluetooth))

        assertEquals(NetworkState.NO_UPSTREAM, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
        assertFalse(probe.snapshot.value.bluetoothTetheringUp)
    }

    @Test
    fun `up then lost is dropped and a returning validated network is up again`() {
        val probe = NetworkProbe()
        probe.onNetworkAvailable(1L, bluetooth)

        probe.onNetworkLost(1L)
        assertEquals(NetworkState.DROPPED, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
        assertTrue(probe.snapshot.value.suggestWifiReserve)

        probe.onNetworkAvailable(2L, wifi)
        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.WIFI, probe.transport())
    }

    @Test
    fun `a validated network returning after off is up`() {
        val probe = NetworkProbe()
        probe.onNetworkReport(emptyMap())
        assertEquals(NetworkState.OFF, probe.state())

        probe.onNetworkAvailable(1L, wifi)

        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.WIFI, probe.transport())
    }

    @Test
    fun `bluetooth and wifi together prefer bluetooth and dropping it keeps wifi up`() {
        val probe = NetworkProbe()
        probe.onNetworkReport(mapOf(1L to wifi, 2L to bluetooth))

        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.BLUETOOTH, probe.transport(), "validated Bluetooth is preferred over Wi-Fi")
        assertFalse(probe.snapshot.value.suggestWifiReserve, "no Wi-Fi prompt while tethering is up")

        probe.onNetworkLost(2L)

        assertEquals(NetworkState.UP, probe.state(), "Wi-Fi is accepted as the reserve")
        assertEquals(NetworkTransport.WIFI, probe.transport())

        probe.onNetworkLost(1L)
        assertEquals(NetworkState.DROPPED, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
    }

    @Test
    fun `bluetooth is never preferred without a validated bluetooth network`() {
        val probe = NetworkProbe()
        probe.onNetworkReport(mapOf(1L to unvalidatedBluetooth, 2L to wifi))

        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.WIFI, probe.transport(), "an unvalidated Bluetooth network is not a stale preference")

        probe.onNetworkLost(2L)

        assertEquals(NetworkState.NO_UPSTREAM, probe.state())
        assertEquals(NetworkTransport.NONE, probe.transport())
        assertFalse(probe.snapshot.value.bluetoothTetheringUp)
    }

    @Test
    fun `a capabilities change re-evaluates the preference`() {
        val probe = NetworkProbe()
        probe.onNetworkAvailable(1L, wifi)
        probe.onNetworkAvailable(2L, unvalidatedBluetooth)
        assertEquals(NetworkTransport.WIFI, probe.transport())

        probe.onCapabilitiesChanged(2L, bluetooth)

        assertEquals(NetworkState.UP, probe.state())
        assertEquals(NetworkTransport.BLUETOOTH, probe.transport())

        probe.onCapabilitiesChanged(2L, unvalidatedBluetooth)
        assertEquals(NetworkTransport.WIFI, probe.transport())
    }

    @Test
    fun `a listener sees one transition per state or transport change, never observation changes`() {
        val probe = NetworkProbe()
        val seen = mutableListOf<Pair<NetworkState, NetworkTransport>>()
        probe.setListener { seen += it.state to it.transport }

        probe.onNetworkReport(emptyMap())
        probe.onNetworkAvailable(1L, bluetooth)
        probe.onNetworkAvailable(2L, wifi)
        probe.onNetworkLost(1L)
        probe.onNetworkLost(2L)
        probe.onObservationUnavailable("нет доступа")

        assertEquals(
            listOf(
                NetworkState.OFF to NetworkTransport.NONE,
                NetworkState.UP to NetworkTransport.BLUETOOTH,
                NetworkState.UP to NetworkTransport.WIFI,
                NetworkState.DROPPED to NetworkTransport.NONE,
            ),
            seen,
            "an unchanged state/transport pair and a refused observation write no network line",
        )
        assertEquals(NetworkState.DROPPED, probe.state())
    }

    @Test
    fun `tile access has only available and unavailable, and only up is available`() {
        assertEquals(
            listOf(TileAccess.AVAILABLE, TileAccess.UNAVAILABLE),
            TileAccess.entries,
            "there is no loading or waiting tile-access value",
        )
        val probe = NetworkProbe()
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)

        probe.onNetworkReport(emptyMap())
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
        probe.onNetworkAvailable(1L, unvalidatedWifi)
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
        probe.onNetworkAvailable(2L, bluetooth)
        assertEquals(TileAccess.AVAILABLE, probe.snapshot.value.tileAccess)
        probe.onNetworkLost(2L)
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess, "Wi-Fi was never validated")
        probe.onNetworkLost(1L)
        assertEquals(TileAccess.UNAVAILABLE, probe.snapshot.value.tileAccess)
    }

    @Test
    fun `a refused observation is explicit and keeps the screen state honest`() {
        val probe = NetworkProbe()

        probe.onObservationUnavailable("система не дала наблюдать за сетью")

        val snapshot = probe.snapshot.value
        assertFalse(snapshot.observationAvailable)
        val unavailable = assertIs<NetworkObservation.Unavailable>(snapshot.observation)
        assertEquals("система не дала наблюдать за сетью", unavailable.reason)
        assertEquals(NetworkState.UNKNOWN, snapshot.state)
        assertEquals(NetworkTransport.NONE, snapshot.transport)
        assertEquals(TileAccess.UNAVAILABLE, snapshot.tileAccess)
    }

    @Test
    fun `observation availability can recover without inventing a network state`() {
        val probe = NetworkProbe()
        probe.onObservationUnavailable("нет доступа")

        probe.onObservationAvailable()

        assertTrue(probe.snapshot.value.observationAvailable)
        assertEquals(NetworkState.UNKNOWN, probe.snapshot.value.state)
    }
}
