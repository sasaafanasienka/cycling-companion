---
title: 'Companion detects tethering and guides the rider'
type: feature
ticket: '1'
created: '2026-12-25'
status: done
baseline_revision: 'b04fec81e5443e6c89d0b6e986e8dfe917ce64c2'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - protocol/SCHEMA-v2.md
  - docs/journal-format-v1.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - companion/src/main/AndroidManifest.xml
  - companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt
  - companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt
  - companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt
  - companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt
  - companion/src/main/res/values/strings.xml
  - primary/src/main/kotlin/com/velocompanion/primary/pairing/PrimaryPairingScreen.kt
  - primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
  - primary/src/main/res/values/strings.xml
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E06-REQ-01, E06-REQ-02, E06-REQ-03, E06-REQ-04, E06-REQ-05, E06-REQ-06, E06-REQ-07, E06-REQ-08, E06-REQ-09, E06-REQ-10, E06-REQ-11, E06-REQ-12, E06-REQ-13, E06-REQ-14, E06-REQ-15, E06-REQ-16, E06-REQ-17, E06-REQ-18, E06-REQ-19, E06-REQ-20, E06-REQ-21, E06-REQ-22, E06-REQ-23, E06-REQ-24, E06-REQ-25, E06-REQ-26, E06-REQ-27, E06-REQ-28, E06-REQ-29, E06-REQ-30, E06-REQ-31, E06-REQ-32, E06-REQ-33, E06-REQ-34, E06-REQ-35; INV-1, INV-5, INV-6, INV-7, INV-9, INV-16; OKR-3

**Problem:** The companion does not observe the network the primary provides, has no explicit network/tile-access state for the map, writes no network fact to the journal, and the primary does not guide the rider to Bluetooth tethering. E03 needs the state/verdict, and G10/OKR-3 needs the tethering share visible.

**Approach:** A pure, callback-driven `NetworkProbe` publishes `Unknown/Off/Up/NoUpstream/Dropped`, prefers validated Bluetooth over Wi-Fi and derives the tile-access verdict, with an explicit unavailable observation. An Android monitor feeds it from platform callbacks using only the install-time `ACCESS_NETWORK_STATE`; the process-wide probe is the seam E03 consumes. The companion shows the state and transport in diagnostics and writes one additive `network` line (state + transport) per change. The primary onboarding shows «Интернет для руля» and opens tethering settings or the wireless fallback; the companion keeps the existing read-only no-map hint.

## Boundaries & Constraints

**Always:** INV-1 (BLE-only link), INV-5 (explicit denied state; ride screen reachable), INV-6 (local only), INV-7 (no telemetry), INV-9 (ride screen persists), INV-16 (no map data on the wire). State changes only from platform network callbacks; no polling timer. Only validated Bluetooth/Wi-Fi networks with internet capability form the path; preference Bluetooth → Wi-Fi → none; Bluetooth is reported only while a validated Bluetooth network exists; tile access is a two-value verdict derived from state, with no loading state. `ACCESS_NETWORK_STATE` is install-time only; no runtime permission is requested. The `network` journal line carries state and transport only, is additive to format v1 and leaves existing lines, golden lines and export byte-identical. Primary guidance only navigates to a system screen; companion guidance is text only. E02's map band, placeholder and «Тетеринг на основном телефоне» hint stay as they are.

**Never:** No hotspot/SoftAp, tethering control, radio toggle, non-public tethering API or reflection into it; no `INTERNET`, tile HTTP, map SDK or style URL; no primary HTTP/tile proxy; no map renderer, tile loading, position, puck, attribution, last frame, cache or no-map rendering on the band (E03); no `:protocol`/schema/version change; no polling; no new E01–E05 artifacts, `stand-checks.md`, `VeloBuild.kt` or versions; no ticket/story/tree marking, PR merge or release; G8, G10/OKR-3, F-2 and real-phone acceptance stay HITL in s02.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E06-REQ-01..12 | Callback sequence | No report; validated Bluetooth; validated Wi-Fi only; internet-less network; unvalidated internet network; Up then lost; return after Off/Dropped; both transports; Bluetooth removed | Unknown → Up/Off/NoUpstream → Dropped → Up; Bluetooth preferred only while validated; Wi-Fi accepted with no validated Bluetooth; no Wi-Fi prompt while tethering is up; no polling | Observation refusal → explicit unavailable + Unknown, no crash, no timer |
| E06-REQ-13..17 | Map seam and diagnostics | Each state; Up versus Off/Dropped/NoUpstream/Unknown | State and preferred transport exposed via the process runtime; diagnostics shows state and transport; tile access available only in Up and unavailable otherwise; no loading value | Explicit unavailable shown without blocking the screen |
| E06-REQ-18..25 | Boundaries | Protocol registry/tests; companion manifest; primary graph; platform refusal; forbidden API/toggle names | No network payload on the wire; no primary proxy/HTTP; only `ACCESS_NETWORK_STATE` added, no runtime permission; explicit unavailable with ride screen reachable; zero forbidden tethering/reflection/radio/hotspot calls | Source and manifest scans fail the build |
| E06-REQ-26..28 | Journal | State/transport changes in and out of a ride; exported journal; existing golden lines | One `network` line per change with `state` and `transport` only; existing v1 lines byte-identical; additive extension | Invalid tokens rejected; no PII or extra fields |
| E06-REQ-29..32 | Primary card | Onboarding card; tap with tether screen available and unavailable; settings before/after | Card explains enabling Bluetooth tethering on the primary; action opens tether settings, else wireless settings; no network setting is changed | Missing both screens leaves the card state, no crash |
| E06-REQ-33..35 | Companion hint | No-map state and source scan | Hint «Тетеринг на основном телефоне» names the primary; no enabling action or tethering-settings launcher in the companion | Source scan fails the build |

</frozen-after-approval>

## Code Map

- `companion/.../network/NetworkState.kt` (new) — pure `NetworkState`, `NetworkTransport`, `TileAccess`, `NetworkObservation`, `NetworkFacts`, `NetworkSnapshot`; no Android imports.
- `companion/.../network/NetworkProbe.kt` (new) — pure state machine and listener; only callbacks/report mutate it; state transitions and preference tested on JVM.
- `companion/.../network/AndroidNetworkMonitor.kt` (new) — `ConnectivityManager`/`NetworkCallback` observer, one initial report at registration, no timers; maps capabilities to facts.
- `companion/.../journal/JournalFormat.kt` — `JournalEvent.NETWORK`; `NetworkJournalTokens` fixed state/transport tokens.
- `companion/.../journal/CompanionJournal.kt` — `onNetwork(state, transport)` writes current session id or `session=none`.
- `companion/.../ride/CompanionRideFeed.kt` — `CompanionRideRuntime.network` process-wide probe, the seam E03 reads; no feed behavior change.
- `companion/.../app/CompanionPairingGraph.kt` — owns/starts/stops the monitor, attaches the journal listener, exposes `network`; journaling lives here.
- `companion/.../onboarding/CompanionOnboarding.kt` — network in `CompanionOnboardingInput`/`PairingDiagnostics`; `networkDiagnosticsText`.
- `companion/.../ui/CompanionActivity.kt` — collect the probe, pass it to the input, add the diagnostics row.
- `companion/src/main/AndroidManifest.xml` — only `ACCESS_NETWORK_STATE`.
- `companion/src/main/res/values/strings.xml` — `diag_network` label.
- `primary/.../pairing/PrimaryPairingScreen.kt` — `TetheringGuidance` copy, action constants, `settingsAction(canHandle)` fallback choice.
- `primary/.../ui/PrimaryActivity.kt` — `TetheringCard` in the onboarding screen and the one navigation action; uses `TetheringGuidance`.
- `primary/.../journal/JournalFormat.kt` — `NETWORK` vocabulary parity and tokens; no primary writer.
- `docs/journal-format-v1.md` — additive `network` row/paragraph and the OKR-3/G10 note.
- Companion tests: `network/NetworkProbeTest.kt`, `network/NetworkSourceAuditTest.kt`, `journal/NetworkJournalTest.kt`, `journal/JournalGoldenLineTest.kt`, `journal/JournalMeasureTest.kt`, onboarding diagnostics tests.
- Primary tests: `pairing/TetheringGuidanceTest.kt`, `journal/JournalGoldenLineTest.kt`.
- Do not change: `:protocol`, `SCHEMA-v2.md`, E02 map/band/placeholder, `MapBandState`, E01/E02/E04/E05 story/plan/epic files, `stand-checks.md`, versions and `VeloBuild.kt`, `center`/media/notification logic.

## Tasks & Acceptance

**Execution:**
- [x] Companion model/monitor: network state machine, preference, tile verdict, unavailable observation, Android callback observer, manifest permission; JVM state-machine and source-audit tests.
- [x] Companion wiring: process runtime seam, graph monitor/journal listener lifecycle, diagnostics row and text, journal event/tokens/writer; tests.
- [x] Primary guidance: card copy/constants/fallback in `PrimaryPairingScreen.kt`, card and action in `PrimaryActivity.kt`; tests.
- [x] Journal docs and contract tests: `docs/journal-format-v1.md`, golden/measure tests in both modules.
- [x] Verification: targeted tests, full `test`, `assembleDebug`, `lint`, `check`; emulator diagnostics/hint/card checks if an emulator is available.

**Acceptance Criteria:**
- E06-REQ-01..12: WHEN callbacks report validated Bluetooth/Wi-Fi, the companion shall publish Up with Bluetooth preferred when validated and Wi-Fi accepted otherwise; WHEN no report exists it shall publish Unknown; WHEN no internet-capable network exists, Off (or Dropped after Up); WHEN an internet network is unvalidated, NoUpstream; without polling.
- E06-REQ-13..17: the companion shall expose state and preferred transport through the runtime seam and diagnostics, mark tile access available only in Up, and never hold a loading state.
- E06-REQ-18..25: the apps shall not add network payloads to `:protocol`, proxy tiles on the primary, request a runtime permission, raise a hotspot, toggle radios, call non-public tethering APIs or reflect into them; a refused observation shall be explicit and non-blocking.
- E06-REQ-26..28: every state/transport change shall write one `network` line with `state` and `transport` only; existing v1 lines and export stay byte-identical.
- E06-REQ-29..32: the primary card shall explain Bluetooth tethering and open `ACTION_TETHER_SETTINGS`, falling back to `ACTION_WIRELESS_SETTINGS`, changing no setting.
- E06-REQ-33..35: the companion's no-map hint shall be «Тетеринг на основном телефоне», with no enabling action or tethering-settings launcher.
- Open/HITL: G8, G10/OKR-3, F-2 and real-phone acceptance remain for s02; the emulator is not a real phone.

## Implementation Notes

- 2026-12-25 — Headless delegated build at depth 1: no human checkpoint and no reviewer subagent available; the plan is approved by the delegation prompt and review is a self-review pass (`lenses_ran: []`). Branch `feat/e06-s01-network`, baseline `b04fec81e5443e6c89d0b6e986e8dfe917ce64c2`. Only E06 s01 production/test/docs/evidence/plan files changed; no `:protocol`, `SCHEMA-v2.md`, versions, `VeloBuild.kt`, `stand-checks.md`, E01–E05 story/plan/epic files, `tickets.toml` or ticket status was edited.
- Network model: `network/NetworkState.kt` (`NetworkState`, `NetworkTransport`, `TileAccess`, `NetworkObservation`, `NetworkFacts`, `NetworkSnapshot`) and `network/NetworkProbe.kt`. `NetworkFacts` counts Bluetooth and Wi-Fi transports only (the story's preference chain). Validated Bluetooth+internet gives Up/`bluetooth`; validated Wi-Fi without validated Bluetooth gives Up/`wifi`; validated Bluetooth and Wi-Fi together prefer Bluetooth; removing Bluetooth while Wi-Fi stays validated keeps Up/`wifi`; no validated network with an internet-capable path gives NoUpstream; no internet-capable path gives Off, or Dropped after Up; validated return gives Up. `TileAccess` is derived and has only AVAILABLE/UNAVAILABLE; `suggestWifiReserve` is false while Up and true otherwise; an unavailable observation is explicit and keeps the ride screen reachable.
- Android monitor: `network/AndroidNetworkMonitor.kt` registers `registerNetworkCallback` with `NET_CAPABILITY_INTERNET` (not default-only, so Bluetooth tethering is visible while Wi-Fi is the default) and maps Bluetooth/Wi-Fi/INTERNET/VALIDATED. One `activeNetwork == null` check at registration turns the no-network case into Off without a timer; registration and that read catch `SecurityException`/`RuntimeException` into `NetworkObservation.Unavailable`. Manifest adds only install-time `ACCESS_NETWORK_STATE`; no `INTERNET`, no runtime permission. Source audit forbids the non-public tethering/reflection/radio/hotspot APIs; the network package has no polling timer (`NetworkSourceAuditTest`).
- Wiring: `CompanionRideRuntime.network` is the process-wide probe seam for E03. `CompanionPairingGraph` sets the transition listener before starting the monitor, writes `companionJournal.onNetwork(state.wire, transport.wire)` once per state/transport change, and stops the listener/monitor in `stop()`. `CompanionActivity` collects the flow, passes it into `CompanionOnboardingInput`, and shows the diagnostics row «Сеть» via `networkDiagnosticsText` (`состояние: … · транспорт: …`, with the explicit unavailable reason). `CompanionRideFeed` gained only the `network` field on its existing runtime object.
- Journal: `NETWORK("network")` and `NetworkJournalTokens` added to both `JournalFormat.kt` copies; `CompanionJournal.onNetwork` validates the fixed pair and writes only `state` and `transport`, using the open session id or `session=none`. The primary writer never emits it. `docs/journal-format-v1.md` documents the row, the tokens, the device-level scope, the additive guarantee and the OKR-3/G10 note; no `JournalMeasure` arithmetic changed. New/updated tests: golden line in both modules, `NetworkJournalTest`, additive merge tests in both `JournalMeasureTest`s.
- Primary guidance: `TetheringGuidance` in `PrimaryPairingScreen.kt` holds the «Интернет для руля» copy and action names; `PrimaryActivity.kt` renders the card in the existing onboarding screen and `openTetheringSettings()` calls `TetheringGuidance.openSettings(::launchSystemScreen)`, which tries `android.settings.TETHER_SETTINGS`, then `android.settings.WIRELESS_SETTINGS` if the first launch fails. `ACTION_TETHER_SETTINGS` is a hidden/platform-constant action (not a public `Settings` field), so the literal action string is used in a public implicit `Intent`; no reflection and no non-public API call. The emulator opened `com.android.settings/.Settings$TetherSettingsActivity`; the fallback is covered by the JVM `TetheringGuidanceTest`.
- Scope note: E06's transports are Bluetooth tethering and the rider's Wi-Fi reserve. The API-37 AVD's default network was cellular; with only that network the probe reported `off/none` (not an E06 path), and after connecting `AndroidWifi` it reported `up/wifi`. This is documented in the evidence; cellular use for tiles, if ever desired, is an E03/product decision outside this story.
- Emulator evidence (see the evidence folder's `summary.md`): Pixel_9 AVD, Android 17 (API 37), port `emulator-5556`, no physical phone used. Companion diagnostics showed `up · wifi`, `dropped · none` in airplane mode, and recovery via `no_upstream · none` → `up · wifi`; the pulled journal had one `network` line per change with only the two tokens; the ride screen showed «Нет карты» / «Тетеринг на основном телефоне» with no tethering action; the primary card opened the system tethering screen and `wifi_on`, `bluetooth_on`, `airplane_mode_on` were unchanged before/after. This is an emulator check, not G8/G10/F-2.
- Decision: 2026-12-25 — 6.1 закрыта как `done` в составе закрытия E06 по решению владельца: сетевой слой и инструкции приняты. Условия G8, открытые ограничения F-2/G10-OKR-3, UX Q-5 и follow-up-тикеты 2–4 записаны в эпике и плане 6.2; релиз отложен до E03, версия остаётся 0.7.1 / 20.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; read the complete diff and ran the plan's verification commands). Verdict counts after fixes: high 0, medium 1, low 2, false 0, maybe-false 0.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| The first primary-card implementation resolved the settings action with `Intent.resolveActivity`, and lint then reported a new `QueryPermissionsNeeded` warning. | medium | patch | Replaced resolution with `TetheringGuidance.openSettings(launch)`: it tries the tethering screen, a failed launch returns `false`, then it tries the wireless fallback; `launchSystemScreen` catches `ActivityNotFoundException`/`SecurityException`. Final lint: primary 1 pre-existing `UseKtx` warning, companion 0 issues. |
| `Settings.ACTION_TETHER_SETTINGS` is a hidden platform constant, so referencing it from Kotlin does not compile. | low | keep | The literal action string `android.settings.TETHER_SETTINGS` is sent as a public implicit `Intent`; no reflection or hidden method call. The emulator opened the TetherSettingsActivity; fallback is tested on the JVM. |
| The probe tracks only Bluetooth and Wi-Fi paths; the AVD's cellular-only default network reported `off/none`. | low | keep | Explicit story scope: the internet path is the primary's Bluetooth tethering and the rider's Wi-Fi reserve. Recorded as a scope note and in the emulator evidence for E03/product; no requirement change. |

## Design Notes

- Network semantics are pure values: `NetworkFacts` is the reduced platform capability; `NetworkProbe` keys reported networks by handle, stores the facts, and recomputes the snapshot. A transition listener is called only when state or preferred transport changes, so journaling never relies on a conflated `StateFlow` and never polls. `StateFlow` remains for the screen, diagnostics and E03.
- The Android monitor registers one `NetworkCallback` for internet-capable networks (not default-only, because Bluetooth tethering must be seen while Wi-Fi is the default). Existing matching networks arrive through `onAvailable`; for the no-network case the monitor makes one `activeNetwork == null` check at startup and reports an empty set, after which only callbacks update the probe. A missing manager or a refused registration/read becomes the explicit `Unavailable` observation.
- Tile access is derived, not stored: the only values are `AVAILABLE` and `UNAVAILABLE`; it is available exactly in `Up`. No waiting/loading member exists.
- The probe is the process-wide `CompanionRideRuntime.network` seam so E03 can collect the state/verdict without `:protocol` or E02 map changes. E06 does not draw a map or change the placeholder/hint.
- The journal event is device-level: it records with the open session id or `session=none`; values are fixed tokens and only two metrics. The graph attaches a synchronous listener while its monitor is running; the initial Unknown snapshot is not a transition and no line is written for it or when only observation availability changes.
- Primary guidance is one card in the existing onboarding screen; the view only calls the pure `openSettings(launch)` fallback order (tether, else wireless) and the launch helper starts the chosen system intent. No network setting is touched. The tethering action is a hidden platform constant, hence the action string; reflection is never used.
- Existing notification/journal/media behavior and all E01–E05 tests stay unchanged; the network files avoid forbidden API identifiers in production source so the stand grep stays at zero.

## Verification

**Commands:**
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.network.*" --tests "com.velocompanion.companion.journal.NetworkJournalTest" --tests "com.velocompanion.companion.journal.JournalGoldenLineTest" --tests "com.velocompanion.companion.journal.JournalMeasureTest" --tests "com.velocompanion.companion.onboarding.CompanionOnboardingTest"` — BUILD SUCCESSFUL (then the final full run repeated all of them).
- `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.pairing.TetheringGuidanceTest" --tests "com.velocompanion.primary.journal.JournalGoldenLineTest" --tests "com.velocompanion.primary.journal.JournalMeasureTest"` — BUILD SUCCESSFUL (then the final full run repeated all of them).
- `.\gradlew.bat test` — BUILD SUCCESSFUL.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`, `.\gradlew.bat check` — BUILD SUCCESSFUL; `check` includes `checkAppCopyParity`, `checkPlatformGuard` and `checkProtocolPurity`.
- Emulator: Pixel_9 AVD (Android 17/API 37, `emulator-5556`) debug builds; companion diagnostics up/wifi, airplane dropped/none, recovery, journal lines, no-map hint; primary card opens the system tethering screen and settings values stay unchanged. Evidence in `tickets/evidence/2026-12-25/` (`summary.md`, screenshots, UI dumps, journal lines).

**Results (2026-12-25, final tree):**
- `.\gradlew.bat test` — BUILD SUCCESSFUL; XML counts: `:protocol` 85, `:primary` 322, `:companion` 699 tests; 0 failures, 0 errors, 0 skipped (total 1106).
- `.\gradlew.bat assembleDebug` — BUILD SUCCESSFUL; both debug APKs produced.
- `.\gradlew.bat lint` — BUILD SUCCESSFUL; primary 0 errors / 1 pre-existing `UseKtx` warning (`AndroidNotificationIconRenderer.kt`), companion 0 issues (`No issues found.`).
- `.\gradlew.bat check` — BUILD SUCCESSFUL; includes `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`.
- New/updated JVM coverage: `NetworkProbeTest` (15 tests), `NetworkSourceAuditTest` (7), `NetworkJournalTest` (4), `TetheringGuidanceTest` (4), plus golden-line and additive-merge assertions in both modules' `JournalGoldenLineTest`/`JournalMeasureTest` and the diagnostics assertion in `CompanionOnboardingTest`.
- Emulator evidence: see `tickets/evidence/2026-12-25/summary.md`. `up/wifi` diagnostics, `dropped/none` in airplane mode, recovery `no_upstream/none` → `up/wifi`; journal excerpt with one `network` line per change; `Нет карты` / `Тетеринг на основном телефоне` with no action; primary card `Интернет для руля` tapped → `com.android.settings/.Settings$TetherSettingsActivity`; `wifi_on=1`, `bluetooth_on=1`, `airplane_mode_on=0` before and after. No physical phone was touched.
- Open / not claimed (HITL in E06 s02): real Bluetooth tethering / PANU on two phones, G8, real-radio airplane mode, `dumpsys wifi` SoftAp check, F-2, G10/OKR-3 full discharge, real-phone acceptance. The emulator is not a real phone; no story/epic status, release, merge or main push was done.
