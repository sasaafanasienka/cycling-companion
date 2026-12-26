---
title: 'Evidence: G8 map, G9 fallback and the AS-6 performance run'
type: feature
ticket: '4'
created: '2026-12-26'
status: in-review
baseline_revision: '944071eca9b2e08e7b6ca887005495557eec7b15'
route: full
route_source: pinned
risk: high
review: none
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - docs/journal-format-v1.md
  - scripts/journal-okr.ps1
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E03-REQ-96, E03-REQ-97, E03-REQ-98, E03-REQ-99, E03-REQ-100, E03-REQ-101, E03-REQ-102, E03-REQ-103, E03-REQ-104, E03-REQ-105, E03-REQ-106, E03-REQ-107, E03-REQ-108, E03-REQ-109, E03-REQ-110, E03-REQ-111, E03-REQ-112, E03-REQ-113, E03-REQ-114, E03-REQ-115; INV-5, INV-7, INV-9, INV-14, INV-15; OKR-2, OKR-3

**Problem:** G8 map, G9 fallback, AS-6 (fps and map power on the reference old A-8 device) and OKR-2 (`position_draw` p95) are HITL evidence with no code substitute; JVM and emulator do not close them. In this session only one real phone is attached, the primary app/second phone is absent, no A-8 Android 8–10 device is attached, and no human rider performed the airplane-mode, tethering, movement or 30-minute runs.

**Approach:** Keep this PR evidence-only: record the actual stand inventory, commands and the fact that G8/G9/AS-6/OKR-2 are NOT RUN/open in a new evidence folder and this plan, leaving all HITL items open for a real two-phone/old-device run. Change no code, contracts or ticket state, and never substitute JVM/emulator results.

## Boundaries & Constraints

**Always:** INV-5 (explicit unavailable state, ride screen reachable), INV-7 (no telemetry; local evidence only), INV-9 (ride screen persists), INV-14 (own fix only in rider-confirmed fallback), INV-15 (sources never merged). Record only facts observed from attached devices/read-only commands; name the actual devices; G8/G9/AS-6/OKR-2 stay open until a real run is recorded with the plan; the >300 m return is checked visually and the no-ownFix→metrics path by source/test audit; AS-6 uses the reference old Android 8–10 device or a recorded deviation; OKR-2 uses `position_draw` lines from a ride journal and `scripts/journal-okr.ps1`; everything is on-device/manual export. Preserve the story's `context:` and all E03-REQ-96..115 traces.

**Never:** change any source, tests, manifests, build/config, scripts, `docs/journal-format-v1.md`, `stand-checks.md`, `tickets.toml`, story/epic files or statuses, closed E01/E02/E04/E05/E06 artifacts, `:protocol`, `SCHEMA-v2.md`, versions, `VeloBuild.kt`, tags or release; install builds, toggle airplane mode/tethering/Bluetooth, alter pairing or journals, or erase data; use JVM/emulator as HITL evidence; invent devices, runs, screenshots, p95, fps or power; claim G10/OKR-3 (S5) or F-2 (S6). No source code at all.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E03-REQ-96..102 | G9 two-phone fallback run | Live ride on two real phones; link lost >5 s; rider taps fallback; own fix; link returns; >300 m return | Own fix moves, metrics stay stale; own fix stops and primary resumes on return; no >300 m animation; no ownFix→metrics path; mode stays rider-controlled; evidence recorded | Current stand: one companion b9bd7568 (Android 13/API 33), no primary/second phone, no A-8, no rider action. Record NOT RUN/open with facts; no pass claim |
| E03-REQ-103..107 | G8 map run | Two real phones; Bluetooth tethering Up; airplane mode; network returns | «Нет карты» with last frame/cache, no waiting state; return loads tiles; tethering is the network path; screenshots, journal network lines, dumpsys | No second phone/primary app, no tethering run. Record NOT RUN/open; E06 evidence is not an E03 map pass |
| E03-REQ-108..111 | AS-6 measure/record/decision | Reference old A-8 Android 8–10 device; moving and stationary; 30-minute map run | fps in motion ≥15 and map power ≤0.45 W over 30 min recorded; if either fails, raster fallback selected; decision in E03 Notes | No Android 8–10 device attached (only API 33); no motion or 30-minute run. Record NOT RUN/open; no A-8 result |
| E03-REQ-112..113 | OKR-2 p95 | Ride journal from the stand with `position_draw` lines | p95 from `position_draw` via `journal-okr.ps1` ≤2000 ms or recorded shortfall; no JVM sample | No current sample: installed 0.7.1 (20) last updated 2026-12-25 predates `position_draw`; existing 27,190 journal lines have 0 `position_draw`; single phone, no ride. Record NOT MEASURED/open |
| E03-REQ-114..115 | Evidence record / HITL only | Evidence files; JVM/emulator runs | Evidence and plan record the actual inventory and missing runs; JVM/emulator never accepted as closure | Record facts and open status; no inference from green JVM/emulator tests |
| INV-5, INV-7, INV-9, INV-14, INV-15 | Boundary audit | Evidence files, plan, device data | Explicit states; no telemetry/uploads; ride screen persists; fallback only by tap; sources never merged; device data read-only | Evidence-only; no code path or device state changed |

</frozen-after-approval>

## Code Map

- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s04-evidence-g8-g9-and-as6.md` — story contract (read; not edited).
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s04/summary.md` — (new) factual HITL evidence: devices found, commands, NOT RUN/open status.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s04/device-inventory.txt`, `companion-app-and-journal.txt`, `device-state.txt` — (new) raw read-only adb outputs.
- `scripts/journal-okr.ps1` + `docs/journal-format-v1.md` §§3.1, 4 — OKR-2 arithmetic/procedure for a future real sample; not run (no sample).
- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md`, `.../2026-12-25-stand-run/summary.md` — prior two-phone context (primary 39b58b73 + companion b9bd7568, 2026-12-25); primary not attached now; not E03 G8 closure.
- No source paths change; no source edits in this story.

## Tasks & Acceptance

**Execution:**
- [x] Read story/epic/context and S1–S3 plans; confirm ticket 3.4 (`tickets.py find 3.4`), copy traces and context, set baseline.
- [x] Inventory the stand read-only (`adb devices -l`, getprop, package list/version, settings, battery, connectivity filtered, app journal counts) and write the raw files.
- [x] Write `summary.md` and this plan recording G8/G9/AS-6/OKR-2 as NOT RUN/open because the second phone/primary app, A-8 old device, tethering, movement and human rider are absent; no JVM/emulator substitution.
- [x] Run `tickets.py trace epic-e03-map-and-position`; create branch, commit, push and open PR (no merge).
- [ ] OPEN — G9 on two real phones: live ride, link lost >5 s, rider tap fallback, own fix, stale metrics, link return, >300 m check, mode stays rider-controlled, no-ownFix→metrics audit; record screenshots/journal/dumpsys.
- [ ] OPEN — G8 on two real phones over Bluetooth tethering: airplane mode → «Нет карты» with last frame/cache, no wait; network return → tiles load; record screenshots/journal network lines/dumpsys.
- [ ] OPEN — AS-6 on the reference old A-8 Android 8–10 device (or recorded deviation): moving fps trace and 30-minute map-power measurement; record the raster-fallback decision in E03 Notes.
- [ ] OPEN — OKR-2 from `position_draw` lines of a current-build ride journal via `journal-okr.ps1`; record p95 ≤2000 ms or the shortfall.

**Acceptance Criteria:**
- E03-REQ-96..102: NOT MET — the G9 two-phone run was not performed because only one phone/companion is attached, with no primary app, live ride or rider action. It will be met only by the real two-phone run recorded with screenshots/journal/source audit/dumpsys.
- E03-REQ-103..107: NOT MET — the G8 map run was not performed; no second phone, tethering path or airplane-mode/return run exists for E03. It will be met only by the real two-phone tethering run with evidence.
- E03-REQ-108..111: NOT MET — no reference old A-8 device, motion or 30-minute map-power measurement; no raster decision is claimed.
- E03-REQ-112..113: NOT MET — no current-build ride journal with `position_draw` lines; existing logs have 0 such lines, so no p95 or shortfall can be computed.
- E03-REQ-114: MET for this evidence-only PR — `summary.md` and the plan record the actual devices, commands and open status; the HITL runs themselves remain open. E03-REQ-115: MET — no JVM/emulator result is used to close any HITL item.
- High-risk check (not run): with two phones, a network loss with the BLE link alive must show no-map while a BLE drop with network alive keeps the last map frame; record it on the future stand run.

## Implementation Notes

- 2026-12-26 — Headless delegated build at depth 1 (`workflow.route=full`, `workflow.review=none`; CHECKPOINT 1 passed by delegation after self-review). Branch `feat/e03-s04-evidence-g8-g9-and-as6`; baseline `944071eca9b2e08e7b6ca887005495557eec7b15` (main after PR #86/#87/#88). Only this plan and the new evidence folder `.../tickets/evidence/2026-12-26-s04/` are added. No code, tests, manifests, configs, scripts, `docs/journal-format-v1.md`, `stand-checks.md`, `tickets.toml`, story/epic files/statuses, versions, release or closed artifacts change. No device state changed.
- Actual stand (2026-12-26): `adb devices -l` shows only `b9bd7568` — Xiaomi 2201117TG (`spes`), Android 13 / API 33, arm64-v8a. Only `com.velocompanion.companion` 0.7.1 (versionCode 20) is installed, `lastUpdateTime=2026-12-25 12:36:49`; `com.velocompanion.primary` is not installed. Settings: `bluetooth_on=1`, `airplane_mode_on=0`, `wifi_on=1`; battery AC-powered/status 5/100%. Connectivity's active default network is validated Wi-Fi; 0 lines mention `TRANSPORT_BLUETOOTH` or `BluetoothTethering`. Prior E06 evidence (2026-12-25) used also primary `39b58b73` (Xiaomi 2203129G, Android 14/API 34); it is not attached now.
- Read-only journal check: 27,190 lines in two existing logs, last line `2026-12-26T11:11:32.270Z`; 22,420 `draw`, 0 `position_draw`. The installed 0.7.1 (20) build predates the S2 `position_draw` change on main.
- Why not run: G8/G9 require two real phones, a live pair/ride and human rider actions (airplane mode, tethering, link loss, fallback tap, movement); AS-6 requires the A-8 Android 8–10 reference device, motion and a 30-minute map-power measurement; OKR-2 requires a current-build ride journal with `position_draw` lines. None was available in this session. Read-only inventory was chosen to avoid changing the phone's pair/data/state. No boot/emulator/JVM evidence was produced.
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` — `clean: true`, no `missing_context`; `plan_coverage` after this plan lists 3.1, 3.2, 3.3 and 3.4, each with empty `missing_ids`/`missing_context`.
- Matrix test audit: the I/O & Edge-Case Matrix rows are HITL evidence scenarios. No JVM/emulator test is added or used because this story forbids code and those tools cannot close G8/G9/AS-6/OKR-2; the raw evidence files cover only the recorded current-stand outcome (NOT RUN/open).

## Plan Change Log

- 2026-12-26 — Plan created without prior plan. The story is HITL-only, so the plan defines the evidence record and leaves all real-run tasks open; no code or contract change is proposed.

## Review Triage Log

Self-review only (no reviewer subagents at depth 1; `workflow.review=none`, `lenses_ran: []`). Checked the story/epic covers E03-REQ-96..115, INV-5/7/9/14/15, OKR-2/OKR-3; copied all 20 story context paths; verified the device facts from raw commands; confirmed the evidence folder is new and S1/S2/S3 evidence is untouched; confirmed JVM/emulator are not used as closure. Findings requiring a patch: none. Remaining items are environmental (missing second phone, A-8 device, rider) and stay OPEN.

## Design Notes

- Evidence-only: no code path, test seam or build change is needed. S2 already defines `position_draw` and the journal arithmetic; S1/S2/S3 JVM/emulator work is not re-run here because it cannot close S4.
- NOT RUN is a factual status, not a pass or a failure of the feature. A requirement is met only when a real human run record exists on two phones (and the A-8 device for AS-6); until then the plan stays `in-review` and the item open.
- The AS-6 raster decision cannot be written into E03 Notes from this record because no measurement was made and the epic is frozen; the future run must record it there.
- The story permits naming the actual device and recording an A-8 deviation when only the API 33 companion is available, but that still needs a current build and a real motion/30-minute run; this record states the actual device and does not claim the A-8 band.

## Verification

**Commands and results (2026-12-26):**
- `git status --short --branch`; `git rev-parse HEAD`; `git fetch origin`; `git rev-parse origin/main` — clean `main` at `944071eca9b2e08e7b6ca887005495557eec7b15` before the branch; branch created; no push to main.
- `adb devices -l` — only `b9bd7568` (Xiaomi 2201117TG/spes, Android 13/API 33). `adb shell pm list packages` — only `com.velocompanion.companion`; `com.velocompanion.primary` absent. Read-only properties/settings/battery/connectivity and journal counts as above; raw outputs in the evidence files.
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` — `clean: true`; plan coverage for 3.1–3.3 has no missing ids/context; 3.4 plan present and traced.
- `git status --short --branch` at the end — clean working tree, branch only.

**Manual checks:**
- Read `summary.md` and the three raw evidence files; every claimed device fact matches the captured output.
- Confirm no code/test/manifest/script/docs/`tickets.toml`/story/epic/stand-checks/closed-artifact changes; only the plan and the new evidence folder.
- Confirm HITL items remain open and no JVM/emulator result is offered as closure.

## Open/HITL

- **G8 map — NOT RUN/open.** Needs two real phones with the E06 working Bluetooth-tethering path, airplane mode → «Нет карты» with last frame/cache, no waiting state, network return loads tiles, plus the distinguishable network-loss vs BLE-drop check.
- **G9 — NOT RUN/open.** Needs two real phones, rider-tapped minimal fallback, moving own fix, stale metrics, return that stops own fix and resumes primary, no >300 m animation, no ownFix→metrics path, rider-controlled mode.
- **AS-6 — NOT RUN/open.** Needs the reference old A-8 Android 8–10 device (or owner-accepted A-8 deviation), fps in motion ≥15 fps, map power ≤0.45 W over 30 minutes, raster-fallback decision in E03 Notes.
- **OKR-2 — NOT MEASURED/open.** Needs a current-build ride journal with `position_draw` lines, `journal-okr.ps1` p95 ≤2000 ms or recorded shortfall; no JVM/emulator sample.
- **Not claimed:** G10/OKR-3 (S5) and F-2 (S6); F-1 provider and Q-5 remain product-owner open. Story/epic statuses, `tickets.toml`, version and release are untouched; the plan stays `in-review`.
