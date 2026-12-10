---
tracker_id: ""
id: 1
type: story
title: "Build shell: pinned wrapper, version catalog and three modules"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-01", "E01-REQ-02", "E01-REQ-03", "E01-REQ-04", "E01-REQ-05", "E01-REQ-06", "E01-REQ-07", "E01-REQ-08", "E01-REQ-09", "E01-REQ-10", "E01-REQ-11", "E01-REQ-12", "E01-REQ-13", "E01-REQ-14", "E01-REQ-15"]
okrs: []
invariants: ["E01-INV-1", "E01-INV-2", "INV-2"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md", "_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md"]
after: []
refined: true
hitl: false
risk: high
---

# Build shell: pinned wrapper, version catalog and three modules

## Description

The repository gains the build shell every later gate needs: `gradlew`/`gradlew.bat` on Gradle 9.8.1, Kotlin DSL settings, one version catalog, `build-logic` convention plugins and the three modules of ADR-001 with empty apps. A green G1 through the wrapper is also the fact that closes F-3: the 9.8.1 / 9.4.1 / 2.5.0 triple either resolves on this machine or the mismatch is written up for the architect.

## Requirements

- **E01-REQ-01 — Pinned wrapper:** The wrapper shall declare Gradle 9.8.1 with a non-empty `distributionSha256Sum`.
- **E01-REQ-02 — Three modules:** `settings.gradle.kts` shall include exactly `:primary`, `:companion` and `:protocol`.
- **E01-REQ-03 — Version catalog:** WHEN a module declares a dependency, the build shall take its version from `gradle/libs.versions.toml`.
- **E01-REQ-04 — App plugins:** `:primary` and `:companion` shall apply the `com.android.application` plugin.
- **E01-REQ-05 — Contract plugin:** `:protocol` shall apply the `org.jetbrains.kotlin.jvm` plugin.
- **E01-REQ-06 — Companion floor:** `:companion` shall declare `minSdk` 26.
- **E01-REQ-07 — Primary floor:** `:primary` shall declare `minSdk` 29.
- **E01-REQ-08 — SDK ceiling:** Both applications shall declare `compileSdk` 36 and `targetSdk` 36.
- **E01-REQ-09 — Toolchain:** Every module shall compile with a JDK 17 toolchain and JVM target 17.
- **E01-REQ-10 — Shared configuration:** The build shall apply `compileSdk`, `minSdk`, toolchain and test options through the `build-logic` convention plugins.
- **E01-REQ-11 — Secrets excluded:** The build shall keep `local.properties`, `debug.keystore` and `*.jks` out of version control.
- **E01-REQ-12 — Empty build:** WHEN a developer runs `gradlew.bat assembleDebug`, the build shall produce two debug APKs without a connected device.
- **E01-REQ-13 — No app coupling:** `:primary` shall not declare a dependency on `:companion`.
- **E01-REQ-14 — No reverse coupling:** `:companion` shall not declare a dependency on `:primary`.
- **E01-REQ-15 — Implementation-only contract:** Both applications shall consume `:protocol` through `implementation`, never through `api`.

## Invariants & Boundaries

- Binding invariants: `E01-INV-1` (wrapper only), `E01-INV-2` (contract purity), `INV-2` (versioned frames).
- Must not change: no fourth Gradle module, no Kotlin version applied twice, no `android.*` reachable from `:protocol`.
- Must not change: `:primary` and `:companion` stay empty shells; no ride, BLE or journal code lands here.
- Boundary: the version byte and the frame catalog are story 2; this story only pins the modules that will host them.

## Verification

Gate **G1**, level **jvm** (host build, no device). The gate command is `gradlew.bat check`: it is a superset of `test` and `lint` and the only command that runs `:protocol:checkProtocolPurity` (the ADR-003 purity guard) and `checkDebugAarMetadata` (the `minCompileSdk` check of every dependency). `assembleDebug`, `test` and `lint` stay listed as the individual facts behind it, not as a replacement for it.

Pin table (ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin and Compose plugin 2.5.0, Compose BOM 2026.06.01, JDK toolchain 17 pinned by `jvmToolchain(17)` in the convention and provisioned through the foojay toolchain resolver (`.java-version` is only a hint for local version managers, not a build input), Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) and 29 (`:primary`). The BOM line is a recorded deviation from ADR-002's 2026.12.00: that BOM resolves Compose 1.13.x and material3 1.5.0, whose AAR metadata requires `compileSdk` 37, and 37 is deferred by the ADR (see Notes, Decision 2026-12-10).

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-01, E01-REQ-12 | `gradlew.bat --version`, then `gradlew.bat assembleDebug` with no device attached | Gradle reports 9.8.1 after the first download, and two debug APKs appear | CLI through the wrapper; `distributionSha256Sum` compared with the download log |
| E01-REQ-02, E01-REQ-04, E01-REQ-05 | `gradlew.bat projects`, then read `settings.gradle.kts` | Exactly `:primary`, `:companion`, `:protocol`; two apps use `com.android.application`, the contract uses `org.jetbrains.kotlin.jvm` | CLI + file read |
| E01-REQ-03, E01-REQ-10 | Search every `build.gradle.kts` and the convention plugins for version literals | No version literal outside `gradle/libs.versions.toml` (one documented exception: the settings-only toolchain-resolver plugin version, which cannot read the catalog); SDK levels, toolchain and test options come from `build-logic` | CLI search |
| E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09 | `gradlew.bat :primary:assembleDebug :companion:assembleDebug`, then read `primary/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml` and the companion copy (or `aapt2 dump badging <apk>`) | `primary` merges to `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36" />`, `companion` to `...minSdkVersion="26" android:targetSdkVersion="36"`; Kotlin classes are `major=61` (JVM 17) and `gradlew.bat -q javaToolchains` lists the Temurin 17 toolchain | CLI + merged manifest + `aapt2 dump badging` |
| E01-REQ-11 | `local.properties` present, then `git status --porcelain` | `local.properties`, `*.jks`, `keystore.properties` and `debug.keystore` stay untracked | git check |
| E01-REQ-13, E01-REQ-14, E01-REQ-15 | `gradlew.bat :primary:dependencies`, `gradlew.bat :companion:dependencies` | No `project :companion` in `:primary` and none in reverse; `:protocol` sits under `implementation` | CLI |
| F-3 fact | `gradlew.bat check`, then `gradlew.bat assembleDebug`, `test` and `lint` separately | All green through the wrapper; `check` executes `:protocol:checkProtocolPurity`; the triple resolves or the mismatch is written into the PR | CLI run |

Verify: on this machine `gradlew.bat check` is green and runs `:protocol:checkProtocolPurity`, `gradlew.bat assembleDebug` produces two debug APKs, `gradlew.bat test` and `gradlew.bat lint` are green on their own, `gradlew.bat --version` prints 9.8.1, and a `local.properties` never appears in `git status` — that green G1 is what closes F-3.

**Done when**

- `gradlew.bat --version` prints 9.8.1 and `gradlew.bat assembleDebug` builds two debug APKs with no device.
- `gradlew.bat check` is green through the wrapper and actually executes `:protocol:checkProtocolPurity`; `gradlew.bat test` and `gradlew.bat lint` are green on their own, with no `NewApi` errors. The purity guard is part of G1, not a task next to it.
- JDK 17 is reproducible off this machine: the pin is `jvmToolchain(17)` in the convention plugin, and `settings.gradle.kts` applies the foojay toolchain resolver, so a clone without JDK 17 provisions it instead of failing at `jvmToolchain(17)`. `.java-version` only tells jenv/asdf/mise which JDK shell tooling should use — Gradle does not read it, and editing it changes nothing in the build.
- The repository contains no `gradle` call without the `w`, and no version literal outside `gradle/libs.versions.toml` apart from the documented settings-plugin exception.
- `local.properties`, `debug.keystore`, `*.jks` and `keystore.properties` are ignored and never staged.
- F-3 is recorded: the pinned triple is green here, and the two pinned-version substitutions (Compose BOM, `androidx.core`) are written into Notes as dated decisions for the architect.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Description, Done when
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Сборка и тулчейн), Chunky story slice map
- architecture — _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md, sections Decision, Состояние машины, Verification
- policy — AGENTS.md, sections Policy, Running and verifying

## Notes

- Fact: `java` and `gradle` are absent from `PATH`; on this machine JDK 17 (Temurin 17.0.19) sits in `~/.gradle/jdks` and `JAVA_HOME` points at JBR 21.0.10, but the build no longer depends on either: the pin is `jvmToolchain(17)` in the convention plugin and the foojay resolver provisions the JDK on a clean machine (verified on a fresh `GRADLE_USER_HOME`: JDK 17.0.21.1 was fetched from `api.foojay.io` and `:companion:assembleDebug` finished green). `.java-version` is a hint for jenv/asdf/mise only — Gradle never reads it, and changing it does not change the build. Android platform `android-36` with build-tools 36.0.0 is installed.
- Assumption: the first build downloads the 9.8.1 distribution (~130–150 MB) from `services.gradle.org` and needs network; the `distributionSha256Sum` comes from the same source and is attached to the PR.
- Assumption: AndroidX versions are pinned here from the first dependency resolution, and the catalog holds only what the build uses; `kotlinx-coroutines` is pinned by the story that first depends on it (s03), JUnit and `kotlin-test` are already wired as `:protocol` test dependencies for s02. F-3 closes on a green G1 rather than on a version decision.
- Decision: 2026-12-10 — F-3 is accepted as a limitation closed by fact: a yellow lint, a version literal or a bare `gradle` call fails this story instead of being explained away.
- Decision: 2026-12-10 — G1 runs `gradlew.bat check`, not only `test` + `lint`. `check` is a superset and is the only entry point that executes `:protocol:checkProtocolPurity` (ADR-003, E01-INV-2) and `checkDebugAarMetadata`; the purity guard therefore sits inside the gate rather than beside it. `assembleDebug`, `test` and `lint` remain listed as its component facts.
- Decision: 2026-12-10 — Compose BOM **2026.06.01** and `androidx.core` **1.18.0** replace ADR-002's 2026.12.00 / latest: AAR metadata of Compose 1.13.x, material3 1.5.0 and core 1.19.x declares `minCompileSdk=37`, and `compileSdk` 37 is explicitly deferred by ADR-002. 2026.06.01 is the **newest BOM whose AAR metadata was actually checked against `compileSdk` 36** (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35); the BOMs between it and 2026.12.00 (2026.08.00, 2026.09.00, 2026.11.01) were not checked, so this is the newest verified one, not the newest existing one. The choice is a dated deviation for the architect, recorded here instead of a silent substitution.
- Decision: 2026-12-10 — AGP 9.4.1 refuses `org.jetbrains.kotlin.android` unless both `android.builtInKotlin=false` and `android.newDsl=false` are set. That pair is what keeps KGP 2.5.0 the only Kotlin compiler in the build; AGP 9.4.1's built-in Kotlin would add KGP 2.2.10. Both options are deprecated and removed in AGP 10 — a second decision for the architect, not something a later story should discover.
- Decision: 2026-12-10 — the catalog only holds entries the build actually uses (project rule recorded in ADR-002): the unused `kotlinx-coroutines`, `lifecycle` and `datastore` pins were dropped, and JUnit plus `kotlin-test` are wired as `:protocol` test dependencies so s02 lands tests against a ready harness.
- Decision: 2026-12-10 — JDK 17 is reproducible from the repository, not from this machine's `~/.gradle/jdks`: the pin is `jvmToolchain(17)` in `build-logic`, and `settings.gradle.kts` applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, so a clean clone provisions the toolchain. `.java-version` is only a hint for jenv/asdf/mise; Gradle does not read it and it carries no build meaning. That plugin version is the one documented exception to "versions live only in the catalog", because settings plugins resolve before the catalog exists.
- Extra check beyond the criteria (high risk): rerun `gradlew.bat --stop` and then `gradlew.bat assembleDebug` from a cold daemon, so the green G1 does not depend on a warm JVM.
