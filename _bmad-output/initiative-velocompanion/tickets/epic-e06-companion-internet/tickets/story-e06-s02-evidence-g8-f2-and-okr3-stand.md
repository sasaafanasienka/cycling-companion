---
tracker_id: ""
id: 2
type: story
title: "Evidence: G8, F-2 and the OKR-3 battery run"
parent: "epic-e06-companion-internet"
covers: ["E06-REQ-36", "E06-REQ-37", "E06-REQ-38", "E06-REQ-39", "E06-REQ-40", "E06-REQ-41", "E06-REQ-42", "E06-REQ-43", "E06-REQ-44", "E06-REQ-45", "E06-REQ-46", "E06-REQ-47", "E06-REQ-48"]
okrs: ["OKR-3"]
invariants: ["INV-1", "INV-5", "INV-7", "INV-16"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "protocol/SCHEMA-v2.md", "docs/journal-format-v1.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/initiative-velocompanion/stand-checks.md", "AGENTS.md", "companion/src/main/AndroidManifest.xml", "companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt", "companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt", "primary/src/main/kotlin/com/velocompanion/primary/pairing/PrimaryPairingScreen.kt", "primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt"]
after: [1]
refined: true
hitl: true
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E06-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: device (HITL); G8, G10/OKR-3 and F-2 stay open until a person runs them on two real phones. -->

# Evidence: G8, F-2 and the OKR-3 battery run

## Description

A person runs the G8 network check and the G10 battery run on two real phones with Bluetooth tethering enabled, records the companion's Up/Off/Dropped states, the absence of SoftAp and non-public APIs, and compares the full discharge time with the OKR-3 floor of four hours. The stand also answers F-2 about PANU on API 26–29 vendor ROMs; G8, G10, OKR-3 and F-2 stay open until recorded.

## Requirements

- **E06-REQ-36 — G8 tethering Up:** The G8 stand check shall show the companion network state Up after the rider enables Bluetooth tethering on the primary. (G8, OKR-3)
- **E06-REQ-37 — G8 airplane mode:** The G8 stand check shall show the companion network state Off or Dropped in airplane mode. (G8, A-7)
- **E06-REQ-38 — G8 SoftAp:** The G8 stand check shall show no application-started SoftAp in `adb shell dumpsys wifi`. (R26, ADR-012)
- **E06-REQ-39 — G8 API scan:** The G8 check shall report zero matches for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, and `getDeclaredMethod`. (R26, ADR-012)
- **E06-REQ-40 — G8 guidance on phones:** The G8 stand check shall open the tethering settings from the primary card and show the companion instruction. (ADR-012)
- **E06-REQ-41 — G8 evidence only:** The G8 result shall come from the two-phone stand run, not JVM or emulator tests. (G8)
- **E06-REQ-42 — F-2 stand question:** The E06 stand check shall answer whether PANU comes up on API 26–29 vendor ROMs without non-public APIs. (F-2, ADR-012)
- **E06-REQ-43 — F-2 stays open:** The F-2 question shall stay open until the stand records its answer. (F-2)
- **E06-REQ-44 — G10 run:** The G10 battery run shall discharge the companion from 100% with the screen on, the ride layout, and tethering active. (OKR-3, G10)
- **E06-REQ-45 — OKR-3 comparison:** The G10 run shall record the shutdown time and compare it with the OKR-3 Passable floor of 4 hours. (OKR-3)
- **E06-REQ-46 — G10 network share:** The G10 run shall keep the `network` journal lines so the tethering share of the drain is visible. (OKR-3, G10)
- **E06-REQ-47 — OKR-3 evidence only:** The OKR-3 result shall come only from the G10 stand run, not JVM or emulator tests. (OKR-3)
- **E06-REQ-48 — Stand record:** A person shall record the E06 stand results with the story plan, including `dumpsys` output and journal exports. (G8, G10)

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link), `INV-5` (explicit denied state; ride screen reachable), `INV-7` (no telemetry), `INV-16` (no map data on the wire).
- Must not change: E01–E05 artifacts and history, `stand-checks.md`, `docs/journal-format-v1.md`, scripts, `:protocol` / `SCHEMA-v2.md` v2.1, versions, `VeloBuild.kt` or the release; the stand run records evidence, it does not rewrite those documents.
- Must not change: E03's map renderer, tile loading, position, puck, attribution, last frame, cache and the explicit no-map state; the G8 map part (tiles load in Up, «нет карты» with last frame/cache in Off) is verified in E03 after E06 (Decision 2026-12-25, ADR-013, A-7).
- Must not change: no reflection, non-public API or PANU workaround is added to make F-2 pass; G8 and F-2 are observations, not a reason to change the implementation contract (ADR-012).
- Boundary: the stand is two real phones (A-8: old Android 8–10 `companion` plus a modern `primary`); JVM, emulator and script fixtures do not close G8, G10, OKR-3 or F-2.
- Boundary: the G8 stand records the network state transitions and the tile-access availability; the actual tile fetch and map render stay E03's verification.
- Boundary: the G10 run records the full discharge time and keeps the `network` journal lines; the result is compared with the OKR-3 Passable floor of 4 hours, not declared from a calculation.

## Verification

Level: **device (HITL)**. A person runs the G8 and G10 checks on the two-phone stand and records the results with the plan; JVM and the emulator do not close G8, G10, OKR-3 or F-2.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E06-REQ-36..41, E06-REQ-48 | Two real phones with the pair live; rider enables Bluetooth tethering on the primary; then airplane mode on the companion; tap the primary card; open the companion no-map state; grep the sources | Companion diagnostics/journal shows Up with Bluetooth preferred, then Off or Dropped; `dumpsys wifi` shows no application SoftAp; grep reports zero matches for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, `getDeclaredMethod`; the primary card opens the system tethering screen; the companion hint is visible; `dumpsys` output and journal exports are recorded with the plan | Person on two real phones; `adb shell dumpsys wifi`; `grep`; journal export |
| E06-REQ-42..43 | Stand with an API 26–29 vendor-ROM companion and a modern primary; rider enables Bluetooth tethering on the primary | The stand records whether PANU comes up without non-public APIs; the answer is written with the plan; F-2 stays open until that record exists | Person on the A-8 stand; `dumpsys`/journal; F-2 record |
| E06-REQ-44..47 | Companion charged to 100% with the ride layout open, screen on, link live and tethering active; discharge to shutdown | Shutdown time is recorded and compared with 4 hours Passable; the `network` journal lines show tethering active; the OKR-3 result is taken only from the stand run | Person on two real phones; full discharge; journal export; `dumpsys power` check for held wakelocks |

Verify: A person runs the G8 and G10 checks on two real phones and records `dumpsys` output, journal exports and the F-2 answer with the plan; JVM and the emulator do not close G8, G10, OKR-3 or F-2.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, sections Requirements, OKRs, Done when, Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Epic map E06, Requirements INIT-01 (R25..R27), OKRs (OKR-3), Deferred decisions and risks (A-7, A-8), Invariants (INV-1, INV-5, INV-7, INV-16)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-12, AD-13, Энергетический конверт, Операционный конверт (G8, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md; ADR-012; ADR-013; ADR-014; ADR-015
- contract — protocol/SCHEMA-v2.md, sections Registry, version 2.1
- contract — docs/journal-format-v1.md, section 2.1 Events and metrics
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
- evidence — _bmad-output/initiative-velocompanion/stand-checks.md
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-25 — G8, G10/OKR-3 and F-2 are HITL stand items; the story marks them open until a person runs the two-phone stand and records `dumpsys` output, journal exports and the F-2 answer with the plan. JVM and the emulator do not close them (A-8, F-2).
- Decision: 2026-12-25 — the G8 map part (tiles load in Up, «нет карты» with last frame and cache in Off, no endless loading) is verified in E03 after E06; E06's G8 part is the network state transitions, the tile-access availability, the SoftAp check, the API scan and the guidance on phones.
- Open question: F-2 — does PANU come up on `companion` (API 26–29, vendor ROMs) without non-public APIs? The stand in this story answers it; no code or assumption closes it before that.
- Open question: HITL — G8, G10 and OKR-3 have not been run yet; the results stay open until the stand records them.
- Assumption: the A-8 stand (old Android 8–10 `companion` plus a modern `primary`) is available; if not, G8, G10, OKR-3 and F-2 remain open.
- High-risk check beyond criteria: the F-2 stand answer on the API 26–29 vendor-ROM companion; if PANU does not come up without non-public APIs, E06 records it honestly and E03 shows the no-map state.
