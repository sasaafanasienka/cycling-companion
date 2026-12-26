package com.velocompanion.companion.network

import com.velocompanion.companion.platform.RuntimePermissions
import com.velocompanion.companion.ride.RideCopy
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Boundary checks of E06 s01 (E06-REQ-18..25, 33..35): the companion observes
 * only, the apps contain no tethering/radio/hotspot/reflection call, the
 * companion adds no runtime permission (E03 adds only the install-time
 * `INTERNET` for its own map HTTP), the primary has no
 * map/HTTP path, `:protocol` carries no network/tile vocabulary, and the
 * companion's no-map hint stays read-only text.
 */
class NetworkSourceAuditTest {

    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"

    private fun projectFile(relative: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
        }
    }

    private fun productionKotlin(module: String): List<File> =
        projectFile("$module/src/main").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()

    private fun permissionNames(manifestPath: String): List<String> {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(projectFile(manifestPath))
        val nodes = document.getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { index ->
            (nodes.item(index) as Element).getAttributeNS(androidNamespace, "name")
        }
    }

    @Test
    fun `no production source calls a tethering, radio, hotspot or reflection API`() {
        // Built from parts so this test itself does not leave a literal hit for
        // the G8 grep over the repository.
        val forbidden = listOf(
            "Bluetooth" + "Pan",
            "Tethering" + "Manager",
            "BluetoothProfile." + "PAN",
            "getDeclared" + "Method",
            "java.lang.reflect",
            "Class." + "forName",
            "setWifiEnabled",
            "startSoftAp",
            "startLocalOnlyHotspot",
            "WifiManager",
            "bindProcessToNetwork",
        )
        (productionKotlin("companion") + productionKotlin("primary")).forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.forEach { token ->
                assertFalse(text.contains(token), "${file.name} must not contain `$token` (E06-REQ-22..25)")
            }
        }
    }

    @Test
    fun `network observation is callback driven and has no polling timer`() {
        val networkDir = projectFile("companion/src/main/kotlin/com/velocompanion/companion/network")
        val sources = networkDir.listFiles().orEmpty().filter { it.extension == "kt" }
        assertTrue(sources.isNotEmpty(), "the network package must exist")
        val polling = listOf(
            "ScheduledExecutorService",
            "java.util.Timer",
            "postDelayed",
            "Handler(",
            "while (true)",
            "Thread.sleep",
            "delay(",
            "scheduleAtFixedRate",
            "onTick",
        )
        sources.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            polling.forEach { token ->
                assertFalse(text.contains(token), "${file.name} must not poll (`$token`, E06-REQ-02)")
            }
        }

        val monitor = sources.first { it.name == "AndroidNetworkMonitor.kt" }.readText(Charsets.UTF_8)
        assertTrue(monitor.contains("registerNetworkCallback"), "observation comes from a platform network callback")
        assertTrue(monitor.contains("ConnectivityManager.NetworkCallback"))
        assertTrue(monitor.contains("onAvailable"))
        assertTrue(monitor.contains("onCapabilitiesChanged"))
        assertTrue(monitor.contains("onLost"))
        assertTrue(monitor.contains("NET_CAPABILITY_INTERNET"))
        assertTrue(monitor.contains("NET_CAPABILITY_VALIDATED"))
        assertTrue(monitor.contains("TRANSPORT_BLUETOOTH"))
        assertTrue(monitor.contains("TRANSPORT_WIFI"))
    }

    @Test
    fun `companion declares only the network state, map internet and guarded fallback location permissions`() {
        val permissions = permissionNames("companion/src/main/AndroidManifest.xml")
        assertEquals(
            setOf(
                "android.permission.BLUETOOTH",
                "android.permission.BLUETOOTH_ADMIN",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.BLUETOOTH_SCAN",
                "android.permission.BLUETOOTH_CONNECT",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
                "android.permission.FOREGROUND_SERVICE_LOCATION",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.INTERNET",
            ),
            permissions.toSet(),
            "E06 adds only ACCESS_NETWORK_STATE; E03 s01 adds INTERNET for map HTTP; s03 adds only own-GNSS location/foreground declarations (E03-REQ-44, 88)",
        )
        assertTrue(
            permissions.contains("android.permission.INTERNET"),
            "INTERNET belongs to the companion's own tile HTTP (E03-REQ-44)",
        )
        assertFalse(permissions.any { it.contains("ACCESS_WIFI_STATE") })

        val runtime = listOf(
            RuntimePermissions.BLUETOOTH_SCAN,
            RuntimePermissions.BLUETOOTH_ADVERTISE,
            RuntimePermissions.BLUETOOTH_CONNECT,
            RuntimePermissions.ACCESS_FINE_LOCATION,
            RuntimePermissions.ACCESS_COARSE_LOCATION,
            RuntimePermissions.POST_NOTIFICATIONS,
        )
        assertFalse(
            runtime.any { it == "android.permission.ACCESS_NETWORK_STATE" },
            "network observation needs no runtime permission",
        )
    }

    @Test
    fun `primary does not gain internet, network observation or a tile proxy`() {
        val permissions = permissionNames("primary/src/main/AndroidManifest.xml")
        assertFalse(permissions.any { it.contains("INTERNET") })
        assertFalse(permissions.any { it.contains("ACCESS_NETWORK_STATE") })

        val forbidden = listOf(
            "HttpURLConnection",
            "OkHttp",
            "okhttp",
            "MapLibre",
            "maplibre",
            "java.net",
            "http://",
            "https://",
            "proxy",
        )
        val tileWords = Regex("\\b[Tt]iles?\\b")
        productionKotlin("primary").forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.forEach { token ->
                assertFalse(text.contains(token), "primary/${file.name} must not contain `$token` (E06-REQ-19)")
            }
            assertFalse(tileWords.containsMatchIn(text), "primary/${file.name} must not carry map tiles (E06-REQ-19)")
        }
    }

    @Test
    fun `protocol production sources carry no network, tile or http vocabulary`() {
        val forbidden = listOf("http", "Http", "network", "Network")
        val tileWords = Regex("\\b[Tt]iles?\\b")
        productionKotlin("protocol").forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.forEach { token ->
                assertFalse(
                    text.contains(token),
                    "protocol/${file.name} must not contain `$token` (E06-REQ-18, INV-16)",
                )
            }
            assertFalse(tileWords.containsMatchIn(text), "protocol/${file.name} must not carry map tiles (INV-16)")
        }
    }

    @Test
    fun `the companion graph wires the probe to the monitor, the journal and the diagnostics`() {
        val graph = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(graph.contains("private val networkProbe = CompanionRideRuntime.network"))
        assertTrue(graph.contains("private val networkMonitor = AndroidNetworkMonitor(appContext, networkProbe)"))
        assertTrue(graph.contains("companionJournal.onNetwork(snapshot.state.wire, snapshot.transport.wire)"))
        assertTrue(graph.contains("networkProbe.setListener(networkListener)"))
        assertTrue(graph.contains("networkMonitor.start()"))
        assertTrue(graph.contains("networkMonitor.stop()"))
        assertTrue(graph.contains("val network: StateFlow<NetworkSnapshot>"))

        val runtime = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(
            runtime.contains("val network: NetworkProbe"),
            "the map feature reads the state and the tile-access verdict from the process runtime (E06-REQ-13)",
        )

        val activity = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(activity.contains("R.string.diag_network"))
        assertTrue(activity.contains("networkDiagnosticsText(diagnostics.network)"))
        assertTrue(activity.contains("network = network"))
    }

    @Test
    fun `the companion no-map hint names the primary and stays read-only`() {
        assertEquals("Тетеринг на основном телефоне", RideCopy.MAP_TETHERING_HINT)

        val leafSources = projectFile("companion/src/main/kotlin").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it to it.readText(Charsets.UTF_8) }
        leafSources.forEach { (file, text) ->
            listOf(
                "ACTION_TETHER_SETTINGS",
                "android.settings.TETHER_SETTINGS",
                "ACTION_WIRELESS_SETTINGS",
                "android.settings.WIRELESS_SETTINGS",
            ).forEach { token ->
                assertFalse(
                    text.contains(token),
                    "companion/${file.name} must offer no tethering-settings action (E06-REQ-35)",
                )
            }
        }

        val band = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt",
        ).readText(Charsets.UTF_8)
        assertFalse(band.contains("clickable"), "the no-map hint has no enabling action")
        assertFalse(band.contains("Button("), "the no-map hint has no button")
        assertFalse(band.contains("onClick"))
    }
}
