import com.android.build.api.dsl.ApplicationExtension
import java.io.File
import java.util.Properties

plugins {
    id("velocompanion.android.app")
    id("velocompanion.android.compose")
}

velocompanion {
    namespace = "com.velocompanion.companion"
    applicationId = "com.velocompanion.companion"
    minSdk = 26
}

// Prod keyed style URL (E03-REQ-09, ADR-013) come only from the machine-local
// `local.properties` (never committed) or the environment; absent -> BuildConfig
// holds an empty string and the map reports the explicit `NoKey` state. Dev
// builds ignore these fields and use the public MapLibre demo style.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun localOrEnv(name: String, env: String): String =
    (localProperties.getProperty(name) ?: System.getenv(env) ?: "").trim()

fun javaString(value: String): String =
    "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "") + "\""

val prodMapStyleUrl = localOrEnv("velocompanion.mapStyleUrl", "VELOCOMPANION_MAP_STYLE_URL")
val prodMapAttribution = localOrEnv("velocompanion.mapAttribution", "VELOCOMPANION_MAP_ATTRIBUTION")

// The emulator here is x86_64 while the shipped ABIs are arm64-v8a/armeabi-v7a.
// Only an explicit `-Pvelo.mapAbi=x86_64` adds that ABI to debug universal/split
// artifacts for local emulator evidence; default and release artifacts never do.
val emulatorMapAbi = (project.findProperty("velo.mapAbi") as String?)?.trim()?.takeIf { it.isNotEmpty() }

extensions.configure<ApplicationExtension> {
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        buildConfigField("String", "MAP_STYLE_URL", javaString(prodMapStyleUrl))
        buildConfigField("String", "MAP_ATTRIBUTION", javaString(prodMapAttribution))
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }
    buildTypes {
        getByName("debug") {
            if (emulatorMapAbi != null) {
                ndk {
                    abiFilters += emulatorMapAbi
                }
            }
        }
    }
    // One APK per ABI keeps the measured growth per ABI within the 6 MB budget;
    // the universal APK keeps the established `companion-debug.apk` output name
    // used by `scripts/release.ps1`.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            if (emulatorMapAbi != null) {
                include(emulatorMapAbi)
            }
            isUniversalApk = true
        }
    }
    packaging {
        jniLibs {
            // Store native libs compressed in the APK: the MapLibre .so is ~12.5 MB
            // (arm64) uncompressed but ~4.4 MB compressed, fitting ≤6 MB per ABI.
            useLegacyPackaging = true
        }
    }
    lint {
        // E03-REQ-55 deliberately ships native map libraries only for arm64-v8a
        // and armeabi-v7a; the ChromeOS x86_64 hint does not apply to this app.
        disable += "ChromeOsAbiSupport"
    }
}

dependencies {
    // Контракт виден только через implementation (E01-REQ-15).
    implementation(project(":protocol"))
    // MapLibre Native renderer lives only in `:companion` (E03-REQ-04, 20-22).
    implementation(libs.maplibre.android)
}

// With ABI splits AGP 9 names the universal artifact `companion-universal-debug.apk`.
// The existing release script reads `companion-debug.apk`; keep that established
// deliverable name as a copy of the universal APK without touching release flow.
val copyUniversalDebugApk = tasks.register("copyUniversalDebugApk") {
    group = "build"
    description = "Copies the universal debug APK to the established companion-debug.apk name."
    val apkDir = layout.buildDirectory.dir("outputs/apk/debug")
    doLast {
        val dir = apkDir.get().asFile
        val universal = File(dir, "companion-universal-debug.apk")
        if (universal.isFile) {
            universal.copyTo(File(dir, "companion-debug.apk"), overwrite = true)
        }
    }
}
tasks.matching { it.name == "assembleDebug" }.configureEach {
    finalizedBy(copyUniversalDebugApk)
}
