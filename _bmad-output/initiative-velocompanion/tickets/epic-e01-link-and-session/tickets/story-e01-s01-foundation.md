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

Gate **G1**, level **jvm** (host build, no device). Pin table (ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin and Compose plugin 2.5.0, Compose BOM 2026.12.00, JDK toolchain 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) and 29 (`:primary`).

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-01, E01-REQ-12 | `gradlew.bat --version`, then `gradlew.bat assembleDebug` with no device attached | Gradle reports 9.8.1 after the first download, and two debug APKs appear | CLI through the wrapper; `distributionSha256Sum` compared with the download log |
| E01-REQ-02, E01-REQ-04, E01-REQ-05 | `gradlew.bat projects`, then read `settings.gradle.kts` | Exactly `:primary`, `:companion`, `:protocol`; two apps use `com.android.application`, the contract uses `org.jetbrains.kotlin.jvm` | CLI + file read |
| E01-REQ-03, E01-REQ-10 | Search every `build.gradle.kts` and the convention plugins for version literals | No version literal outside `gradle/libs.versions.toml`; SDK levels, toolchain and test options come from `build-logic` | CLI search |
| E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09 | `gradlew.bat :companion:properties`, `:primary:properties`, `:protocol:build` | `minSdk` 26 and 29, `compileSdk` and `targetSdk` 36, JDK 17 toolchain and JVM target 17 in all three modules | CLI + `lint` with zero `NewApi` errors |
| E01-REQ-11 | `local.properties` present, then `git status --porcelain` | `local.properties`, `*.jks` and `debug.keystore` stay untracked | git check |
| E01-REQ-13, E01-REQ-14, E01-REQ-15 | `gradlew.bat :primary:dependencies`, `gradlew.bat :companion:dependencies` | No `project :companion` in `:primary` and none in reverse; `:protocol` sits under `implementation` | CLI |
| F-3 fact | `gradlew.bat test` and `gradlew.bat lint` on this machine | Both green through the wrapper; the triple resolves or the mismatch is written into the PR | CLI run |

Verify: on this machine `gradlew.bat assembleDebug`, `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, `gradlew.bat --version` prints 9.8.1, and a `local.properties` never appears in `git status` — that green G1 is what closes F-3.

**Done when**

- `gradlew.bat --version` prints 9.8.1 and `gradlew.bat assembleDebug` builds two debug APKs with no device.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no `NewApi` errors.
- The repository contains no `gradle` call without the `w`, and no version literal outside `gradle/libs.versions.toml`.
- `local.properties`, `debug.keystore` and `*.jks` are ignored and never staged.
- F-3 is recorded: the pinned triple is either green here or written up in the PR as a decision for the architect.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Description, Done when
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Сборка и тулчейн), Chunky story slice map
- architecture — _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md, sections Decision, Состояние машины, Verification
- policy — AGENTS.md, sections Policy, Running and verifying

## Notes

- Fact: `java` and `gradle` are absent from `PATH`; JDK 17 (Temurin 17.0.19) already sits in `~/.gradle/jdks`, `JAVA_HOME` points at JBR 21.0.10, and Android platform `android-36` with build-tools 36.0.0 is installed.
- Assumption: the first build downloads the 9.8.1 distribution (~130–150 MB) from `services.gradle.org` and needs network; the `distributionSha256Sum` comes from the same source and is attached to the PR.
- Assumption: AndroidX and `kotlinx-coroutines` versions are pinned here from the first dependency resolution; F-3 closes on a green G1 rather than on a version decision.
- Decision: 2026-12-10 — F-3 is accepted as a limitation closed by fact: a yellow lint, a version literal or a bare `gradle` call fails this story instead of being explained away.
- Extra check beyond the criteria (high risk): rerun `gradlew.bat --stop` and then `gradlew.bat assembleDebug` from a cold daemon, so the green G1 does not depend on a warm JVM.
