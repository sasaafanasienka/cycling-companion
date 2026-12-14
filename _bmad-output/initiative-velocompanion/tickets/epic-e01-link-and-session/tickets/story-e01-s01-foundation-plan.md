---
title: 'Build shell: pinned wrapper, version catalog and three modules'
type: feature
ticket: 1
created: '2026-12-10'
status: built
baseline_revision: '2e8e6b010b026f32e636847b04f0564803c4b4d6'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 2
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
  - _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2

**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.

**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.

## Boundaries & Constraints

**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.

**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |

</frozen-after-approval>

## Code Map

- `_bmad-output/arch-velocompanion/arch-velocompanion.md` §"Скелет репозитория" — the normative file tree and the exact `settings.gradle.kts` / `libs.versions.toml` shapes to copy.
- `_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md` §"Состояние машины" — JDK 17 in `~/.gradle/jdks`, SDK android-36 + build-tools 36.0.0 present, no 9.8.1 distribution cached.
- `_bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md` §Verification — the purity scan lives in `check`, not in review.
- `.gitignore` — already ignores `build/`, `.idea/`, `*.log`; add the Android/Gradle set without duplicating `build/`.
- Nothing else in the repo is buildable yet: no `settings.gradle.kts`, no `gradle/`, no source tree. Do not touch `_bmad/`, `_bmad-output/` or `.agents/` except this plan.

## Tasks & Acceptance

**Execution:**
- [ ] `gradle/wrapper/gradle-wrapper.properties`, `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` — generate with the pinned 9.8.1 distribution, add the published `distributionSha256Sum` — E01-REQ-01.
- [ ] `gradle/libs.versions.toml` — the single version source: `agp`, `kotlin`, `composeBom`, `androidxCore`, `activityCompose`, plus plugin and library aliases *(as planned — superseded by F-3 below: the `coroutines`, `lifecycle` and `datastore` aliases were dropped, and `junit` + `kotlin-test` added for s02)* — E01-REQ-03.
- [ ] `settings.gradle.kts` — `pluginManagement { includeBuild("build-logic") }`, `dependencyResolutionManagement` with `FAIL_ON_PROJECT_REPOS`, `include(":protocol", ":primary", ":companion")` — E01-REQ-02.
- [ ] `build.gradle.kts` — root declares the catalog plugins `apply false` and nothing else — no literal versions.
- [ ] `gradle.properties` — JVM args, parallel/caching, `android.useAndroidX=true`, `kotlin.code.style=official` — build hygiene.
- [ ] `build-logic/settings.gradle.kts`, `build-logic/build.gradle.kts` — included build with `kotlin-dsl`, AGP and KGP from the same catalog.
- [ ] `build-logic/src/main/kotlin/.../VeloAndroidAppPlugin.kt`, `VeloKotlinJvmPlugin.kt`, `VeloComposePlugin.kt`, `VeloAppExtension.kt` — `compileSdk` 36, `targetSdk` 36, Build-Tools 36.0.0, toolchain 17, `testOptions.unitTests.isReturnDefaultValues`, `minSdk`/`namespace` from the extension, purity scan task in `check` for `:protocol` — E01-REQ-05, E01-REQ-09, E01-REQ-10, E01-INV-2.
- [ ] `primary/build.gradle.kts`, `companion/build.gradle.kts`, `protocol/build.gradle.kts` — convention plugins, `minSdk`+`namespace` parameters, `implementation(project(":protocol"))` for both apps, Compose dependencies for the apps — E01-REQ-04..08, E01-REQ-13..15.
- [ ] `primary/src/main/AndroidManifest.xml`, `companion/src/main/AndroidManifest.xml` and one Compose activity each under `src/main/kotlin/com/velocompanion/{primary,companion}/` — E01-REQ-12.
- [ ] `local.properties` — `sdk.dir` for this machine, untracked — E01-REQ-11.
- [ ] `.gitignore` — add `local.properties`, `.gradle/`, `*.jks`, `debug.keystore`, `.cxx/`, `.kotlin/`, `captures/`, `*.apk` — E01-REQ-11.

**Acceptance Criteria:**
- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
- F-3: WHEN `gradlew.bat check` runs, it shall be green and shall execute `:protocol:checkProtocolPurity`; `test` and `lint` shall be green on their own, and a red result is recorded as a deviation instead of a silent downgrade.

## Design Notes

Convention plugins are plain `Plugin<Project>` classes registered through `gradlePlugin {}` in `build-logic`, not precompiled script plugins, because `minSdk`/`namespace`/`applicationId` must arrive as a parameter. The parameter is an extension whose setter writes straight through to AGP, so the value lands before AGP freezes its DSL:

```kotlin
velocompanion {
    namespace = "com.velocompanion.primary"
    applicationId = "com.velocompanion.primary"
    minSdk = 29
}
```

`:protocol` purity is enforced by a `checkProtocolPurity` task registered by the JVM convention plugin, wired into `check`: it strips comments (nested block comments included) and string/char literals, then matches `protocol/src/main` against the ADR-003 table as regular expressions — `android.`, `androidx.`, `java.io.`, `java.net.`, `java.nio.file.`, `java.nio.channels.`, `java.time.`, `java.text.`, `java.util.logging.`, `org.slf4j.`, `timber.log.`, `kotlinx.coroutines.`, `kotlinx.serialization.`, `kotlin.reflect.`, gson/moshi, `System.currentTimeMillis(`, `System.nanoTime(`, `SystemClock.`, `Instant.now(`, `Thread.sleep(`, `kotlin.random.`, `java.util.Random`, `Random(`, `SecureRandom.getInstance(`, `SecureRandom()`, `android.util.Log`, and `suspend\s+fun`. Fully-qualified uses are caught without an import, and a mention inside a comment or a string neither fails the build nor hides a real violation beside it. On an empty module it passes trivially, which is the point — the guard exists before the code does.

`:primary` and `:companion` stay empty shells: one `ComponentActivity` with a `setContent { Text(stringResource(...)) }` placeholder, no DI graph, no permissions, no services.

## Verification

**Commands:**
- `.\gradlew.bat --version` — expected: `Gradle 9.8.1` and the download log matching `distributionSha256Sum`.
- `.\gradlew.bat projects` — expected: exactly `:primary`, `:companion`, `:protocol`.
- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL` and `:protocol:checkProtocolPurity` listed among the executed tasks (the gate command: superset of `test` + `lint`, the only entry point that runs the purity guard and `checkDebugAarMetadata`).
- `.\gradlew.bat assembleDebug` — expected: `BUILD SUCCESSFUL`, two debug APKs on disk.
- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL`.
- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL` or only warnings listed and justified in the report.
- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` — expected: still green from a cold daemon (extra check for high risk).
- `.\gradlew.bat -q javaToolchains` — expected: the Temurin 17 toolchain, provisioned by the foojay resolver rather than only found in a warm `~/.gradle/jdks`.
- `%LOCALAPPDATA%\Android\Sdk\build-tools\36.0.0\aapt2.exe dump badging <apk>` — expected: `compileSdkVersion='36'`, `minSdkVersion:'29'`/`'26'`, `targetSdkVersion:'36'`, `versionCode='1'`, `versionName='0.1.0'`, `name='com.velocompanion.primary'`/`'com.velocompanion.companion'`.
- `git status --porcelain` with `local.properties` present — expected: no `local.properties`, no `*.jks`, no `build/`.

**Observed 2026-12-10 (host build, no device):**
- `.\gradlew.bat --version` → `Gradle 9.8.1`, distribution downloaded on the first run from `services.gradle.org`; measured `sha256 = dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, identical to the published `.sha256` and to `distributionSha256Sum`.
- `.\gradlew.bat projects` → root `velocompanion` with exactly `:companion`, `:primary`, `:protocol`; `build-logic` is an included build, not a fourth module.
- `.\gradlew.bat check` → `BUILD SUCCESSFUL`, and the task graph contains `> Task :protocol:checkProtocolPurity`.
- `.\gradlew.bat assembleDebug` → `BUILD SUCCESSFUL`; `primary-debug.apk` (29 179 724 B, `sha256=d117ed97e1e174bbbab16003a1c6afa13b7c72ee3a3a13a6d47095d6c2d50e3b`) and `companion-debug.apk` (11 468 868 B, `sha256=0a4d8b1d852faace021a9babf7e47290e98099a41b0ae5658720f131962abaab`) under each module's `build/outputs/apk/debug/`.
- `.\gradlew.bat test` → `BUILD SUCCESSFUL`; every test task is `NO-SOURCE` (`:protocol:test`, `:primary:testDebugUnitTest`, `:companion:testDebugUnitTest`) — the shell has no code yet; the first real tests arrive in s02, and JUnit + `kotlin-test` are already on `:protocol`'s test classpath for it.
- `.\gradlew.bat lint` → `BUILD SUCCESSFUL`, SARIF `results: 0` for both apps.
- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` → green from a cold daemon.
- `.\gradlew.bat -q javaToolchains` → `Eclipse Temurin JDK 17`; on the clean home (below) it reads `Detected by: Auto-provisioned by Gradle`.
- **Clean-environment proof of the toolchain resolver (F-1):** with `GRADLE_USER_HOME` pointed at an empty temp directory, `.\gradlew.bat :companion:assembleDebug` downloaded the 9.8.1 distribution and then fetched **JDK 17.0.21.1** from `https://api.foojay.io/disco/v3.0/...` into `<clean home>/jdks/eclipse_adoptium-17-amd64-windows.2`, ending `BUILD SUCCESSFUL in 11m 12s`. A later `.\gradlew.bat -q javaToolchains` in that same clean home lists `Eclipse Temurin JDK 17 (17.0.21.1+2) … Detected by: Auto-provisioned by Gradle`. The build no longer depends on this machine having JDK 17 pre-seeded in `~/.gradle/jdks`.
- `aapt2 dump badging` → `package: name='com.velocompanion.primary' versionCode='1' versionName='0.1.0' … compileSdkVersion='36'`, `minSdkVersion:'29'`, `targetSdkVersion:'36'`; the companion reports the same with `minSdkVersion:'26'`.
- Merged manifests (`build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`) → `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36" />` and `<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />`.
- Compiled classes are `major=61` (Java 17) while the daemon runs on JBR 21.
- `:primary:dependencies --configuration api` → `No dependencies`; no `project ':companion'` in `:primary` and no `project ':primary'` in `:companion`; `project ':protocol'` appears on `debugCompileClasspath` of both apps.
- Purity guard proved both ways, including the two loopholes found in round 2: an interpolated template (`"now=${System.currentTimeMillis()}"`) and a callable reference (`System::currentTimeMillis`, `System::nanoTime`) fail with `file:line`; a temporary source calling `System.currentTimeMillis()`, `Random()` and `SecureRandom.getInstance(…)` fails with all three rules named; the same tokens inside `//`, `/* */`, plain strings, raw strings and `$ident` interpolations pass (exit 0). All temporary sources were deleted afterwards.
- `git status --porcelain` lists no `local.properties`, no `*.jks`/`debug.keystore`/`keystore.properties`, no `build/`; `git check-ignore -v local.properties` → `.gitignore:49`.

## Implementation Notes

- 2026-12-10 — AGP 9.4.1 hard-rejects `org.jetbrains.kotlin.android` twice over: first "no longer required since AGP 9.0", then, with only `android.builtInKotlin=false`, "not compatible with AGP's 9.0 new DSL". The build therefore sets **both** `android.builtInKotlin=false` and `android.newDsl=false`, which is the only combination that keeps KGP 2.5.0 as the single Kotlin version (ADR-002). AGP 9.4.1's built-in Kotlin carries KGP 2.2.10, i.e. a second compiler in one build, so the built-in path was not taken. Both options are reported deprecated and slated for removal in AGP 10 — this is the F-3-shaped fact to hand to the architect.
- 2026-12-10 — Compose BOM 2026.12.00 is unusable with `compileSdk` 36: it resolves Compose 1.13.1 and material3 1.5.0, whose AAR metadata requires `minCompileSdk=37` (`androidx.core` 1.19.x likewise). `compileSdk` 37 is explicitly deferred by ADR-002, so the catalog pins **Compose BOM 2026.06.01** — the newest BOM whose AAR metadata was actually checked against `compileSdk` 36 (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35); BOMs 2026.08.00, 2026.09.00 and 2026.11.01 were never checked, so this is the newest verified one, not the newest existing one — and **core-ktx 1.18.0**, the newest core checked against 36 (`minCompileSdk` 36). `activity-compose` 1.13.0 is used by the Compose convention and checked against 36. *(Superseded: this entry originally also listed lifecycle 2.11.1 and datastore-preferences 1.3.0 as pins; both left the catalog in F-3.)*
- 2026-12-10 — Convention plugins are ordinary `Plugin<Project>` classes registered through `gradlePlugin {}`, not the precompiled script plugins the spine sketches, because `minSdk`/`namespace` must arrive as a typed parameter: `VeloAppExtension`'s setters write straight into AGP's DSL while the module script is still being evaluated, which avoids an `afterEvaluate` race with AGP's DSL freeze. Plugin ids match the spine: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.
- 2026-12-10 — `buildTools` went into `libs.versions.toml` rather than a constant in `build-logic`, so that no dotted version literal survives outside the catalog; only SDK levels (36/36) and the toolchain (17) stay in `VeloBuild`.
- 2026-12-10 — Lint first reported `RedundantLabel`, `DataExtractionRules`, `MissingApplicationIcon` per app; all three were fixed, not justified: activity labels dropped, a stub vector icon added, and both apps now lint at zero findings. *(Superseded on INV-6: the first fix excluded backup twice, through `data_extraction_rules` for API 31+ and `backup_rules` for API 26–30. Both XML files were deleted in the fix round — the final state is one mechanism, `android:allowBackup="false"`, with the `DataExtractionRules` lint warning suppressed by `tools:ignore` and explained in the manifest comment. See F-13 below.)*
- 2026-12-10 — The wrapper was generated by the official 9.8.1 distribution (`gradle wrapper --gradle-version 9.8.1 --distribution-type bin`) so that no cached 8.14.3/9.4.1 distribution was ever used to build the project; afterwards every command went through `gradlew.bat`. `gradlew` needs `git add --chmod=+x` at commit time, since it is created on Windows.
- 2026-12-10 — Not done here, on purpose: `gradle/verification-metadata.xml` — that debt is **`VM-1`, owned by s02** (the first story that adds an external test dependency), as ADR-002 and the spine now record; the purity scan covers `:protocol` only, wired into `check`; `AGENTS.md` "Running and verifying" still says no wrapper exists and needs a `bmad-project-context` refresh once this lands.
- 2026-12-10 — Review: this run had no subagents, so no independent lens ran (`lenses_ran: []`). The self-review against the acceptance criteria is in `## Review Triage Log`; the standalone Quick-lens prompt for a fresh session sits in `story-e01-s01-foundation-plan.quick.md`.

### Fix round after review `changes_requested` (2026-12-10)

- **F-1 (major)** — `settings.gradle.kts` now applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, so JDK 17 is provisioned, not merely inherited from this machine's `~/.gradle/jdks`; the pin itself is `jvmToolchain(17)` in the convention plugin, and `.java-version` is only a hint for jenv/asdf/mise (Gradle does not read it, and changing it does not change the build). Proved on an empty `GRADLE_USER_HOME`: Gradle pulled JDK 17.0.21.1 from `api.foojay.io` and `:companion:assembleDebug` finished green in 11m 12s. Its version is the one documented literal outside the catalog, because settings plugins resolve before the version catalog exists.
- **F-2 (major)** — `gradlew.bat check` is now the gate command in the story's Verification, its `Done when`, and here: it is the only entry point that runs `:protocol:checkProtocolPurity` and `checkDebugAarMetadata`. Confirmed by the executed task list (`> Task :protocol:checkProtocolPurity`) rather than by assumption.
- **F-3 (minor)** — unused catalog entries removed: `kotlinx-coroutines`, `lifecycle` and `datastore` versions plus the five library aliases nobody resolved. The catalog now holds only what the build uses; the story that first depends on coroutines pins them.
- **F-4 (minor)** — `versionCode` 1 and `versionName` `0.1.0` come from a single source (`VeloBuild`, one value for both apps, since they ship as a pair), and `applicationId` is declared explicitly in each module beside `namespace` and validated by the convention plugin. `aapt2 dump badging` confirms `versionCode='1' versionName='0.1.0'` and `name='com.velocompanion.primary'` / `'com.velocompanion.companion'`.
- **F-5 (minor)** — `.gitattributes` added (`gradlew text eol=lf`, `*.sh text eol=lf`, `*.bat text eol=crlf`, `*.jar binary`); the commit still needs `git update-index --add --chmod=+x gradlew`, which is the orchestrator's step.
- **F-6 (minor)** — the purity scan was rebuilt: comments (nested block comments included) and string/char literals are stripped, the token list now covers the whole ADR-003 table (I/O, `java.time`, `java.text`, randomness, loggers, serialization, reflection, coroutines, `Thread.sleep`) and `suspend` is matched as `suspend\s+fun`. Proven both ways with temporary sources: a real violation fails (exit 1, three rules named with file:line), the same tokens inside comments and a string pass (exit 0).
- **F-7 (minor)** — the plan and the story state plainly that every test task is `NO-SOURCE` today and that s02 brings the first real tests; JUnit 4.13.2 and `kotlin-test` 2.5.0 are wired as `:protocol` `testImplementation` so s02 has a harness instead of a build task.
- **F-8 (minor)** — the story's pin table and `Done when` now say Compose BOM 2026.06.01, with a dated Decision in the ticket's Notes; APK sizes and hashes are rewritten from the final tree (`primary-debug.apk` 29 179 724 B / `d117ed97…c50e3b`, `companion-debug.apk` 11 468 868 B / `0a4d8b1d…2abaab`).
- **F-10 (minor)** — the E01-REQ-06/07/08/09 check method is now the merged manifest plus `aapt2 dump badging`, with the expected strings written out, instead of `:primary:properties`, which prints none of them.
- **F-11 (nit)** — one source per value: `VeloBuild.SDK_LEVEL` feeds both `compileSdk` and `targetSdk`; `jvmToolchain(17)` is the only JVM-target declaration (the explicit `compilerOptions.jvmTarget` is gone) and `compileOptions` derives from `JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)`.
- **F-12 (nit)** — the root `plugins { … apply false }` block is kept and labelled as IDE-only: it feeds Android Studio's type-safe accessors and changes nothing for modules, whose plugins come from `build-logic`.
- **F-13 (nit)** — INV-6 is expressed once: `android:allowBackup="false"`, with `dataExtractionRules`/`fullBackupContent` and their two XML files removed as redundant, and the lint suppression (`tools:ignore="DataExtractionRules"`) explained in the manifest comment.
- **F-14 (nit)** — the theme difference is now explained where it is declared: `primary` is light (phone in the pocket, viewed in shade), `companion` is dark on purpose (handlebar in sunlight — less glare, less OLED draw, contrast carried by INV-10), and both hand over to `VelocompanionTheme` in E02.
- **F-15 (nit)** — the placeholder text moved to `strings.xml` (`shell_placeholder`) and is read through `stringResource`; the adaptive-icon question is recorded below as a UX-story note instead of being half-done here.
- **F-16 (nit)** — `build-logic` documents the embedded-Kotlin ceiling: conventions compile with Gradle's Kotlin 2.4.10, modules with KGP 2.5.0, so convention code must stay inside the embedded language level.
- **F-18 (nit)** — `.gitignore` gained `keystore.properties`, `signing.properties`, `*.iml` and `.externalNativeBuild/`, per the AGENTS.md rule about keys and the passwords next to them.
- Still open for other owners: `gradle/verification-metadata.xml` — debt `VM-1`, owned by s02 (the first story that adds an external dependency), not by this one — the adaptive launcher icon and the real theme (UX/E02), and `AGENTS.md` "Running and verifying", which still says no wrapper exists and needs a `bmad-project-context` refresh.

### Fix round after `accept_with_nits` (2026-12-10)

- **N-4 (nit, but a real hole)** — two ways past the purity guard, both proved by the reviewer, are closed: string templates are no longer stripped wholesale — the body of `${…}` (brace-balanced, nested included) is fed back into the scanned text, and simple `$ident` names are preserved — so `fun tmpl(): String = "now=${System.currentTimeMillis()}"` now fails; and method references gained their own rules, `::\s*currentTimeMillis\b` and `::\s*nanoTime\b`, so `fun ref(): () -> Long = System::currentTimeMillis` fails too. Re-proved after the change: both probes exit 1 with `TempLoopholes.kt:4/6/8` and the matching rule; the clean probe (comments, block comments, plain strings, raw strings, `$ident`, a harmless `${if (true) 1 else 2}`) exits 0. Temporary sources deleted; the tree is back to 36 entries under `git status --porcelain -uall`.
- **N-3 (nit)** — `.java-version` no longer claims to pin anything: the pin is `jvmToolchain(17)` in the convention plus the foojay resolver, and `.java-version` is a hint for jenv/asdf/mise only. Fixed in the story (pin table, `Done when`, Notes fact, Notes decision) and in F-1 above.
- **N-5 (nit)** — "last BOM under API 36" replaced by "the newest BOM whose AAR metadata was actually checked against `compileSdk` 36", in the story's Decision, in the plan's implementation note, and in the `gradle/libs.versions.toml` comments for both `composeBom` and `androidxCore`. The unchecked BOMs between 2026.06.01 and 2026.12.00 (2026.08.00, 2026.09.00, 2026.11.01) are named. ADR-002 is the architect's file and was left alone.
- **N-6 (nit)** — the plan's older entries were rewritten in place instead of contradicting the fix log: the BOM/AndroidX note no longer lists `lifecycle 2.11.1` and `datastore-preferences 1.3.0` as pins (marked superseded), the lint note now describes INV-6 as it ended up (one `allowBackup="false"`, the two XML files deleted, `tools:ignore` explained), and `verification-metadata` is recorded as debt **`VM-1` in s02** in both places. `activity-compose` stays in the catalog: it is used by the Compose convention.

## Plan Change Log

## Review Triage Log

- 2026-12-10 — review round 1 (independent reviewer, `changes_requested`): F-1 `high` → patch (toolchain resolver + `.java-version` + clean-home proof); F-2 `high` → patch (`check` in the gate, story and plan); F-3 `medium` → patch (dead catalog entries removed); F-4 `medium` → patch (`versionCode`/`versionName`/`applicationId`); F-5 `medium` → patch (`.gitattributes` + commit-time chmod note); F-6 `medium` → patch (full ADR-003 token table, `suspend\s+fun`, comment/string stripping, proved both ways); F-7 `medium` → patch (NO-SOURCE stated; JUnit + `kotlin-test` wired); F-8 `medium` → patch (story aligned with the catalog, dated Decision, APK sizes and hashes refreshed); F-10 `medium` → patch (merged manifest + `aapt2 dump badging` as the check method); F-11, F-12, F-13, F-14, F-15, F-16, F-18 `low` → patch. Not this change's problem: F-9 and F-17 (ADR-002 wording on `distributionType` and the legacy variant API) go to the architect.
- 2026-12-10 — earlier headless pass: no independent lens available, self-review only against E01-REQ-01..15 and E01-INV-1/2, no findings. That limitation is now closed by review round 1 above.
- 2026-12-10 — review round 2 (`accept_with_nits`, all 16 round-1 items confirmed closed): N-4 `medium` → patch (string interpolation and method references are now caught; re-proved both ways); N-3 `low` → patch (`.java-version` described as a version-manager hint, not a pin); N-5 `low` → patch ("newest verified BOM/core", not "newest under API 36", in story, plan and catalog comments); N-6 `low` → patch (stale plan entries rewritten in place, `VM-1` ownership corrected, `activity-compose` confirmed as intentionally kept).

