package com.velocompanion.companion.map

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Границы E03 s01 (E03-REQ-10, 20..22, 25..27, 38, 39, 43..48, 55): рендерер
 * только в `:companion`, три модуля, нет WebView, нет БД в кэше, ключ не лежит
 * в исходниках/ресурсах, INTERNET есть только у `companion`, в `:protocol` и
 * `:primary` нет карты/тайлов, предзагрузка регионов не вызывается, спиннера
 * карты нет.
 */
class MapSourceAuditTest {

    private val androidNamespace = "http://schemas.android.com/apk/res/android"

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

    private fun permissions(manifestPath: String): List<String> {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(projectFile(manifestPath))
        val nodes = document.getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { index ->
            (nodes.item(index) as Element).getAttributeNS(androidNamespace, "name")
        }
    }

    @Test
    fun `the build keeps exactly three modules and pins MapLibre only in companion`() {
        val settings = projectFile("settings.gradle.kts").readText(Charsets.UTF_8)
        val included = Regex("""include\(([^)]*)\)""").findAll(settings)
            .flatMap { match -> Regex("\"([^\"]+)\"").findAll(match.groupValues[1]).map { it.groupValues[1] } }
            .toList()
        assertEquals(
            listOf(":protocol", ":primary", ":companion"),
            included,
            "E03-REQ-21: the three-module structure stays",
        )

        val catalog = projectFile("gradle/libs.versions.toml").readText(Charsets.UTF_8)
        assertTrue(catalog.contains("maplibre = \"13.8.0\""), "the renderer version is pinned in the catalog")
        assertTrue(catalog.contains("org.maplibre.gl:android-sdk"), "the catalog declares MapLibre Native")

        val companionBuild = projectFile("companion/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(companionBuild.contains("libs.maplibre.android"), "companion uses the MapLibre dependency")
        listOf("primary/build.gradle.kts", "protocol/build.gradle.kts").forEach { path ->
            val text = projectFile(path).readText(Charsets.UTF_8)
            assertFalse(text.contains("maplibre", ignoreCase = true), "$path must not depend on the map renderer")
        }
    }

    @Test
    fun `MapLibre classes appear only in companion production sources and no WebView is used`() {
        val mapImports = productionKotlin("companion").filter { it.readText().contains("org.maplibre") }
        assertTrue(mapImports.isNotEmpty(), "companion contains the MapLibre renderer")
        assertTrue(
            mapImports.all { it.path.replace('\\', '/').contains("/companion/map/") },
            "MapLibre usage stays in the companion map package: ${mapImports.map { it.name }}",
        )
        listOf("primary", "protocol").forEach { module ->
            productionKotlin(module).forEach { file ->
                val text = file.readText(Charsets.UTF_8)
                assertFalse(text.contains("org.maplibre"), "${file.name} must not use MapLibre (E03-REQ-20)")
                assertFalse(text.contains("MapView"), "${file.name} must not host a map view")
            }
        }
        (productionKotlin("companion") + productionKotlin("primary") + productionKotlin("protocol")).forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            assertFalse(text.contains("WebView"), "${file.name} must not use WebView (E03-REQ-48)")
            assertFalse(text.contains("android.webkit"), "${file.name} must not use android.webkit")
        }
    }

    @Test
    fun `INTERNET belongs to the companion and the manifest adds only the guarded fallback location`() {
        val companion = permissions("companion/src/main/AndroidManifest.xml")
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
            companion.toSet(),
            "E03 s01 adds install-time INTERNET; s03 adds only the own-GNSS location/foreground declarations (E03-REQ-44, 45, 88)",
        )
        val file = projectFile("primary/src/main/AndroidManifest.xml")
        assertFalse(permissions("primary/src/main/AndroidManifest.xml").any { it.contains("INTERNET") }, "primary must not declare INTERNET")
        val companionSources = productionKotlin("companion").joinToString("\n") { it.readText(Charsets.UTF_8) }
        assertFalse(
            companionSources.contains("\"android.permission.INTERNET\"") ||
                companionSources.contains("Manifest.permission.INTERNET"),
            "INTERNET must not be requested at runtime (E03-REQ-45)",
        )
    }

    @Test
    fun `no style key, provider key literal or hidden api key lives in sources or resources`() {
        val sources = projectFile("companion/src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .toList()
        sources.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            listOf("apiKey", "MAPBOX_API_KEY", "mapStyleKey", "?key=", "&key=").forEach { token ->
                assertFalse(text.contains(token), "${file.name} must not carry a provider key literal (`$token`, E03-REQ-10)")
            }
        }
        val styleSource = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/map/MapStyleSource.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(
            styleSource.contains("https://tiles.openfreemap.org/styles/liberty"),
            "dev uses the keyless OpenFreeMap Liberty street style (owner decision 2026-12-27)",
        )
        assertFalse(
            styleSource.contains("demotiles.maplibre.org"),
            "the land-only MapLibre demo style is no longer the dev source",
        )
        assertTrue(
            styleSource.contains("OpenStreetMap contributors"),
            "the dev attribution credits the Liberty data",
        )
        val mapSources = projectFile("companion/src/main/kotlin/com/velocompanion/companion/map")
            .listFiles().orEmpty().filter { it.extension == "kt" }
        val httpLiterals = mapSources.filter { it.name != "MapStyleSource.kt" }
            .flatMap { file -> Regex("https?://[^\\s\"]+").findAll(file.readText()).map { it.value }.toList() }
        assertTrue(httpLiterals.isEmpty(), "map code has no hard-coded provider URLs: $httpLiterals")

        val companionBuild = projectFile("companion/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(companionBuild.contains("velocompanion.mapStyleUrl"), "prod style URL comes from local.properties")
        assertTrue(companionBuild.contains("VELOCOMPANION_MAP_STYLE_URL"), "prod style URL may come from the environment")
        assertTrue(companionBuild.contains("buildConfigField(\"String\", \"MAP_STYLE_URL\""))
    }

    @Test
    fun `the file cache uses no database and the map has no spinner or region preload`() {
        val mapSources = productionKotlin("companion").filter { it.path.replace('\\', '/').contains("/companion/map/") }
        val forbidden = listOf(
            "android.database",
            "androidx.room",
            "SupportSQLite",
            "SQLiteDatabase",
            "openOrCreateDatabase",
            "createOfflineRegion",
            "CircularProgressIndicator",
            "ProgressBar",
        )
        mapSources.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            forbidden.forEach { token ->
                assertFalse(text.contains(token), "${file.name} must not contain `$token` (E03-REQ-38, 39, 43, 46)")
            }
        }
        val screen = mapSources.first { it.name == "MapScreen.kt" }.readText(Charsets.UTF_8)
        assertTrue(screen.contains("setPrefetchesTiles(false)"), "tile preloading is disabled")
        assertTrue(screen.contains("setAllGesturesEnabled(false)"), "map gestures are off in the ride layout")
        assertTrue(screen.contains("setCompassEnabled(false)"), "no compass control")
        assertTrue(screen.contains("setAttributionEnabled(false)"), "the map draws its own attribution, no library control")

        val slot = projectFile(
            "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt",
        ).readText(Charsets.UTF_8)
        assertFalse(slot.contains("CircularProgressIndicator"), "no spinner is shown in the map band")
        assertFalse(slot.contains("ProgressBar"), "no loading bar is shown in the map band")
        assertFalse(slot.contains("onClick"), "the map band has no controls or actions")
        assertFalse(slot.contains("clickable"), "the map band has no gesture/click targets")
        assertFalse(slot.contains("draggable"), "the map band has no drag handle")
        assertFalse(slot.contains("RoundedCornerShape"), "the map band adds no corner radius")
        assertFalse(slot.contains("shadow"), "the map band adds no shadow")
        assertFalse(slot.contains("border("), "the map band adds no border")
    }

    @Test
    fun `protocol and primary carry no map, tile or renderer vocabulary`() {
        val forbidden = listOf(
            "MapLibre",
            "maplibre",
            "TileCache",
            "MapAvailability",
            "MapStyle",
            "MapScreen",
            "styleUrl",
            "HttpURLConnection",
            "OkHttp",
            "okhttp",
        )
        val tileWord = Regex("\\b[Tt]iles?\\b")
        listOf("protocol", "primary").forEach { module ->
            productionKotlin(module).forEach { file ->
                val text = file.readText(Charsets.UTF_8)
                forbidden.forEach { token ->
                    assertFalse(text.contains(token), "${module}/${file.name} must not contain `$token` (E03-REQ-26, 27)")
                }
                assertFalse(tileWord.containsMatchIn(text), "${module}/${file.name} must not carry map tiles")
            }
        }
        // Notification rendering in `primary` legitimately talks about icon glyphs;
        // only `:protocol` must stay free of map glyph/sprite vocabulary.
        productionKotlin("protocol").forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            listOf("glyph", "sprite").forEach { token ->
                assertFalse(text.contains(token), "protocol/${file.name} must not contain `$token` (E03-REQ-26)")
            }
        }
    }
}
