---
tracker_id: ""
id: 1
type: story
title: "Companion detects tethering and guides the rider"
parent: "epic-e06-companion-internet"
covers: ["E06-REQ-01", "E06-REQ-02", "E06-REQ-03", "E06-REQ-04", "E06-REQ-05", "E06-REQ-06", "E06-REQ-07", "E06-REQ-08", "E06-REQ-09", "E06-REQ-10", "E06-REQ-11", "E06-REQ-12", "E06-REQ-13", "E06-REQ-14", "E06-REQ-15", "E06-REQ-16", "E06-REQ-17", "E06-REQ-18", "E06-REQ-19", "E06-REQ-20", "E06-REQ-21", "E06-REQ-22", "E06-REQ-23", "E06-REQ-24", "E06-REQ-25", "E06-REQ-26", "E06-REQ-27", "E06-REQ-28", "E06-REQ-29", "E06-REQ-30", "E06-REQ-31", "E06-REQ-32", "E06-REQ-33", "E06-REQ-34", "E06-REQ-35"]
okrs: ["OKR-3"]
invariants: ["INV-1", "INV-5", "INV-6", "INV-7", "INV-9", "INV-16"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "protocol/SCHEMA-v2.md", "docs/journal-format-v1.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "AGENTS.md", "companion/src/main/AndroidManifest.xml", "companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt", "companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt", "companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt", "companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt", "companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt", "companion/src/main/res/values/strings.xml", "primary/src/main/kotlin/com/velocompanion/primary/pairing/PrimaryPairingScreen.kt", "primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt", "primary/src/main/res/values/strings.xml"]
after: ["epic-e01-link-and-session"]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E06-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator). -->

# Companion detects tethering and guides the rider

## Description

The companion detects the network the primary provides, prefers Bluetooth tethering over Wi-Fi, publishes explicit states `Unknown/Off/Up/NoUpstream/Dropped` and the tile-access verdict for the map feature. The primary shows an internet-for-the-handlebars card that opens the system tethering screen, the companion keeps the read-only tethering hint, and no app raises a hotspot or calls a non-public tethering API.

## Requirements

- **E06-REQ-01 — Unknown before first report:** The companion shall publish the network state Unknown until the platform reports a network. (ADR-012)
- **E06-REQ-02 — Callback-driven state:** The companion shall update the network state only from platform network callbacks, never from a polling timer. (ADR-012, AD-10)
- **E06-REQ-03 — Validated Bluetooth:** WHEN the platform reports a validated `TRANSPORT_BLUETOOTH` network, the companion shall publish the network state Up. (R25, C-2, ADR-012)
- **E06-REQ-04 — Wi-Fi fallback:** WHEN only a validated `TRANSPORT_WIFI` network exists, the companion shall publish the network state Up. (OQ-2, ADR-012)
- **E06-REQ-05 — Off without network:** WHEN the platform reports no network with internet capability, the companion shall publish the network state Off. (A-7, ADR-012)
- **E06-REQ-06 — No upstream:** WHEN the platform reports a network without validated internet capability, the companion shall publish the network state NoUpstream. (ADR-012, A-7)
- **E06-REQ-07 — Dropped:** WHEN a network published as Up is lost, the companion shall publish the network state Dropped. (ADR-012)
- **E06-REQ-08 — Recovery:** WHEN a validated network returns after Off or Dropped, the companion shall publish the network state Up. (A-7)
- **E06-REQ-09 — Preference:** WHEN validated Bluetooth and Wi-Fi networks coexist, the companion shall report Bluetooth tethering as the preferred network. (R25, C-2, ADR-012)
- **E06-REQ-10 — Stale preference guard:** The companion shall not report Bluetooth as preferred while no validated Bluetooth network exists. (R25, ADR-012)
- **E06-REQ-11 — Wi-Fi accepted as reserve:** IF no validated Bluetooth network exists and a validated Wi-Fi network exists, THEN the companion shall accept Wi-Fi as the internet path. (OQ-2, ADR-012)
- **E06-REQ-12 — No Wi-Fi prompt while tethering up:** WHILE validated Bluetooth tethering is available, the companion shall not prompt the rider to enable Wi-Fi. (R25, ADR-012)
- **E06-REQ-13 — State for the map feature:** The companion shall expose the network state and preferred transport to the map feature. (R27, ADR-012)
- **E06-REQ-14 — Diagnostics line:** The companion diagnostics shall show the current network state and transport. (AD-12, ADR-014)
- **E06-REQ-15 — Tile access unavailable off Up:** WHILE the network state is not Up, the companion shall mark map tile access unavailable. (A-7, INV-5)
- **E06-REQ-16 — Tile access available in Up:** WHILE the network state is Up, the companion shall mark map tile access available. (R27, A-7)
- **E06-REQ-17 — No waiting state:** WHILE map tile access is unavailable, the companion shall not hold a loading or waiting state. (A-7, INV-5)
- **E06-REQ-18 — No network payloads on the wire:** The apps shall not send map tiles, map requests, or network payloads over `:protocol`. (INV-16, R27, OQ-10)
- **E06-REQ-19 — Primary no proxy:** The primary shall not fetch, proxy, or relay map tiles or HTTP for the companion. (INV-16, R27)
- **E06-REQ-20 — No runtime permission:** The companion shall observe the network state without requesting a runtime permission. (ADR-011, ADR-012)
- **E06-REQ-21 — Explicit unavailable state:** IF the platform refuses network observation, THEN the companion shall publish an explicit unavailable state and keep the ride screen reachable. (INV-5, INV-9)
- **E06-REQ-22 — No non-public APIs:** The primary and companion shall not call `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, or reflection into them. (R26, ADR-012)
- **E06-REQ-23 — No hotspot:** The primary and companion shall not start a Wi-Fi hotspot or SoftAp. (R26, ADR-012)
- **E06-REQ-24 — No radio toggle:** The companion shall not enable or disable Wi-Fi or Bluetooth radios to obtain internet. (ADR-012)
- **E06-REQ-25 — No tethering control:** The primary and companion shall not enable, disable, or otherwise control tethering. (R26, ADR-012)
- **E06-REQ-26 — Network change journal:** WHEN the network state or preferred transport changes, the companion shall write one `network` journal line. (OKR-3, AD-14)
- **E06-REQ-27 — Journal fields:** The `network` journal line shall carry the state and transport only. (OKR-3, INV-7)
- **E06-REQ-28 — Additive journal:** The `network` journal line shall extend journal format v1 additively without changing existing lines. (AD-14)
- **E06-REQ-29 — Primary card:** The primary shall show an internet-for-the-handlebars card that explains enabling Bluetooth tethering on the primary. (ADR-012)
- **E06-REQ-30 — Primary action:** WHEN the rider taps the card action, the primary shall open `Settings.ACTION_TETHER_SETTINGS`. (ADR-012)
- **E06-REQ-31 — Firmware fallback:** IF `Settings.ACTION_TETHER_SETTINGS` is unavailable, THEN the primary shall open `Settings.ACTION_WIRELESS_SETTINGS`. (ADR-012)
- **E06-REQ-32 — Card changes nothing:** The primary card shall not enable tethering or change any network setting. (R26, ADR-012)
- **E06-REQ-33 — Companion no-map instruction:** The companion shall show a tethering instruction in its no-map state that names the primary. (ADR-012, E02-REQ-63)
- **E06-REQ-34 — Instruction text:** The companion shall use the text «Тетеринг на основном телефоне» for that instruction. (DESIGN.md, E02-REQ-63)
- **E06-REQ-35 — No enabling action:** The companion shall offer no action that enables tethering or opens a tethering setting. (ADR-012, R26)

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link), `INV-5` (explicit denied state; ride screen reachable), `INV-6` (local only), `INV-7` (no telemetry), `INV-9` (ride screen persists), `INV-16` (no map data on the wire).
- Must not change: `:protocol` schema v2.1, its types, lengths and versions; no map/network frame or field is added; no tile, map request or network payload crosses the BLE link (INV-16, AD-5, ADR-015).
- Must not change: E03's map renderer, tile loading, position, puck, attribution, last frame, cache and the explicit no-map state on the map band; E06 supplies the network state and tile-access verdict only. E02's 30% map band, placeholder and «Тетеринг на основном телефоне» hint stay as they are (A-7, ADR-013).
- Must not change: E01's pairing, link, permission and journal contracts; E02's layout and settings; E04/E05 flows; existing journal v1 lines, golden lines and export (only the additive `network` event is added).
- Must not change: no runtime permission is added or requested; `companion` adds only the install-time `ACCESS_NETWORK_STATE` permission. `INTERNET`, tile HTTP, the map SDK and the keyed style URL belong to E03; `local.properties` never enters the repository.
- Must not change: versions, `VeloBuild.kt`, `stand-checks.md`, E01–E05 artifacts; this story adds no map, no renderer and no release work.
- Boundary: tethering and the network belong to the OS and the rider; the app only detects and guides. No `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, reflection, hotspot/SoftAp, radio toggle or tethering control (R25, R26, ADR-012).
- Boundary: the primary card opens a system screen and changes no setting; the companion hint offers no enabling action; Wi-Fi is only the rider's manual reserve configured outside the app (OQ-2).
- Boundary: the network state comes only from platform callbacks; no polling timer and no `bindProcessToNetwork`/HTTP proxy workaround (ADR-012, AD-10).
- Boundary: E06's tile-access verdict is consumed by E03; E06 does not draw a map loading state or a spinner (A-7, INV-5).

## Verification

Level: **both (jvm + emulator)**. G8, G10/OKR-3 and F-2 are carried by s02; JVM and the emulator prove the state machine, preference, verdict, journal, diagnostics and guidance actions.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E06-REQ-01..12 | Fake `NetworkCapabilities` and callback sequences: no report yet; validated Bluetooth; validated Wi-Fi only; no internet network; unvalidated network; Up then lost; return after Off/Dropped; Bluetooth and Wi-Fi together; Bluetooth removed | State sequence follows Unknown → Up/Off/NoUpstream → Dropped → Up; Bluetooth is preferred only while validated; Wi-Fi is accepted only with no validated Bluetooth; no Wi-Fi prompt while Bluetooth tethering is up; no polling timer | JVM `NetworkProbe` tests on fake capabilities and callbacks; source scan for a polling timer |
| E06-REQ-13..17 | Map-feature contract and diagnostics with each state; Up versus Off/Dropped/NoUpstream/Unknown | State and transport are exposed to the map feature; diagnostics shows state and transport; tile access is unavailable for every non-Up state and available in Up; no loading or waiting state is held | JVM contract tests; emulator diagnostics screenshot with Wi-Fi and airplane mode; map band shows no spinner |
| E06-REQ-18..25 | Protocol registry and golden vectors; primary graph for tile/HTTP proxy; manifest diff for runtime permissions; platform refusal path; forbidden API names; hotspot, radio and tethering calls | No network payloads over `:protocol`; no primary tile proxy; no runtime permission requested (only `ACCESS_NETWORK_STATE`); explicit unavailable state with ride screen reachable; zero matches for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, `getDeclaredMethod`; no SoftAp/hotspot, radio toggle or tethering control | JVM/manifest and source scans; `:protocol` tests; emulator ride screen reachable |
| E06-REQ-26..28 | Network state and transport changes in an open ride; exported journal; existing golden lines | One `network` line per change with state and transport only; existing v1 lines stay byte-identical; additive extension | JVM journal golden-line and `JournalMeasure` tests |
| E06-REQ-29..32 | Primary onboarding card; tap action with tether settings available and with the action unavailable; state before/after tap | Card explains enabling Bluetooth tethering on the primary; action opens `Settings.ACTION_TETHER_SETTINGS`; fallback opens `Settings.ACTION_WIRELESS_SETTINGS`; no network setting changes | JVM action test; emulator screenshot and intent check; `dumpsys` before/after |
| E06-REQ-33..35 | Companion no-map state and source scan | Hint «Тетеринг на основном телефоне» names the primary; no enabling action or tethering settings launcher in the companion | Emulator no-map screenshot; source scan |

Verify: JVM tests the network state machine and preference on fake `NetworkCapabilities`, the tile-access verdict, the diagnostics and additive `network` journal line, and both guidance actions; the emulator shows the companion diagnostics network line, the no-map tethering hint and the primary card opening the system tethering screen.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, sections Requirements, Invariants, Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Epic map E06, Requirements INIT-01 (R25..R27), OKRs (OKR-3), Invariants (INV-1, INV-5, INV-6, INV-7, INV-9, INV-16), Deferred decisions and risks (OQ-2, OQ-10, A-7)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Nav band), Layout & Spacing
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #state-patterns, #voice-and-tone
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-11, AD-12, AD-13, AD-14, Энергетический конверт, Операционный конверт (G8, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md; ADR-011; ADR-012; ADR-013; ADR-014; ADR-015
- contract — protocol/SCHEMA-v2.md, sections Registry, version 2.1
- contract — docs/journal-format-v1.md, section 2.1 Events and metrics
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-25 — network observation uses `ConnectivityManager`/`NetworkCapabilities`; `companion` declares only the install-time `ACCESS_NETWORK_STATE` permission and requests no runtime permission; `INTERNET`, tile HTTP, the map SDK and the keyed style URL stay in E03.
- Decision: 2026-12-25 — E06 supplies `NetworkState` (`Unknown / Off / Up / NoUpstream / Dropped`), the preferred transport and the tile-access verdict; E03 consumes them for tiles, last frame, cache and the explicit no-map state. E02's placeholder and 30% map band are not touched; E06 adds no map renderer or spinner (A-7, ADR-013).
- Decision: 2026-12-25 — the primary card only navigates: `Settings.ACTION_TETHER_SETTINGS` with the `Settings.ACTION_WIRELESS_SETTINGS` fallback; the companion keeps the no-map hint «Тетеринг на основном телефоне» with no enabling action; no hotspot, radio toggle, tethering control or non-public API.
- Decision: 2026-12-25 — the `network` journal line is additive to format v1 and carries state and transport only; the builder updates `docs/journal-format-v1.md`, golden-line tests and the OKR-3 measurement; this slicing PR leaves docs, scripts and code untouched.
- High-risk check beyond criteria: s02's two-phone stand (G8/F-2) for PANU on API 26–29 vendor ROMs; JVM and emulator do not prove it.
