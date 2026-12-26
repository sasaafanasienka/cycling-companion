---
title: 'G10: full companion discharge with tethering and the map'
type: feature
ticket: '5'
created: '2026-12-26'
status: in-review
baseline_revision: 'c864ea97b7277775a23fe302e8bec7e603424525'
route: full
route_source: pinned
risk: medium
review: none
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - docs/journal-format-v1.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s02-position-from-primary-and-ride-line.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E03-REQ-116, E03-REQ-117, E03-REQ-118, E03-REQ-119, E03-REQ-120, E03-REQ-121, E03-REQ-122, E03-REQ-123, E03-REQ-124; INV-1, INV-5, INV-7, INV-16; OKR-3

**Problem:** G10/OKR-3 requires a real two-phone full discharge of `companion` from 100% with the E03 map in the ride layout, the screen on, and Bluetooth tethering active, plus the shutdown time against the 4-hour Passable floor, run `network` journal lines, a `dumpsys power` record with no held wake lock, and device/Android/battery/dumpsys/journal records. No such run exists. On 2026-12-26 only companion `b9bd7568` is attached; the installed 0.7.1 (20) build predates E03 S1/S2 and contains no `libmaplibre.so`; the primary app is absent, tethering is off, and no rider/time is available for the hours-long state-changing run. JVM and emulator results cannot close it.

**Approach:** Evidence-only PR: record the actual read-only stand inventory, commands and the fact that G10/OKR-3 is NOT EXECUTED/open in a new evidence folder and this plan, leaving the HITL tasks open for a real two-phone run. Change no code, config, docs, contracts, versions or ticket state.

## Boundaries & Constraints

**Always:** INV-1 (BLE-only link), INV-5 (explicit unavailable state; ride screen reachable), INV-7 (no telemetry; evidence stays local), INV-16 (no map data on the wire). Evidence comes only from the actual stand and read-only commands; name the actual devices; G10/OKR-3 stays open until a person records the two-phone full discharge; keep the run's `network` lines; compare the shutdown time with OKR-3 Passable 4 h (Good 6 h, Excellent 8 h) and state a shortfall rather than claiming a band; JVM/emulator never close it; preserve all story `context:` paths and E03-REQ-116..124 traces.

**Never:** No source, test, manifest, resource, config, script, docs/contract or build changes. No phone state change: no install, launch, unlock, pairing/data change, airplane-mode/tethering/Bluetooth/Wi-Fi toggle, full discharge or journal edit. No edits to `tickets.toml`, story/epic files or statuses, `stand-checks.md`, `docs/journal-format-v1.md`, `:protocol`, `SCHEMA-v2.md`, versions, `VeloBuild.kt`, release/tags, closed E01/E02/E04/E05/E06 artifacts, or S1–S4 plans/evidence. No JVM/emulator substitution; no invented device, run, shutdown time, wake-lock record or OKR-3 band; do not claim old-device map support or close F-2 (S6).

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E03-REQ-116, E03-REQ-117, E03-REQ-124; OKR-3 | G10 two-phone full discharge | Companion at 100%, E03 map in the ride layout, `FLAG_KEEP_SCREEN_ON`, live link and Bluetooth tethering up; discharge to shutdown | Ride layout/map/screen/tethering stay; shutdown time recorded; screen and tethering confirmed during the run | Current stand: one phone, no primary, no E03-map build installed, tethering off, no rider/time → NOT RUN/open; record facts, no pass claim |
| E03-REQ-118, E03-REQ-123; OKR-3 | Compare with 4 h | Recorded shutdown time from the G10 run | Time compared with the Passable floor; under 4 h states the shortfall and claims no Passable; no higher band claimed without measurement | No time measured → NOT MEASURED; no band claimed |
| E03-REQ-119, E03-REQ-122; OKR-3 | Network lines and record | G10 run journal and dumps | `network` lines of the run kept; device model, Android version, battery, `dumpsys` output and journal exports recorded | Only 17 historical network lines exist (not G10); baseline inventory recorded, no G10 journal export |
| E03-REQ-120; OKR-3 | Wake lock | `dumpsys power` during the G10 run | No held wake lock | No during-run capture; baseline has 2 system wake locks, which is not a G10 record |
| E03-REQ-121 | Evidence source | JVM/emulator or real stand | Only a real stand run closes OKR-3 | Upheld: no JVM/emulator result offered |
| INV-1, INV-5, INV-7, INV-16 | Boundary audit | Evidence and plan | BLE-only link; explicit no-map state; local data; no map data on the wire | No code/config changed; no run, no telemetry, no upload |

</frozen-after-approval>

## Code Map

- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-g10-full-companion-discharge-with-tethering-and-the-map-plan.md` — this plan.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s05/summary.md` — (new) factual stand record: devices, commands, missing conditions, G10/OKR-3 NOT EXECUTED/open.
- Same new folder — raw read-only captures: `device-inventory.txt`, `companion-app.txt`, `companion-journal.txt`, `companion-network-lines-existing.txt`, `device-state.txt`.
- `_bmad-output/initiative-velocompanion/stand-checks.md` §5 — G10 procedure (100%, screen on, tethering, no held wakelock, 4 h Passable floor); read-only.
- `docs/journal-format-v1.md` §2.1 — `network` line (`state`, `transport`); read-only contract.
- `companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt` lines 181–192 — `AndroidRideWindow.setKeepScreenOn` uses `FLAG_KEEP_SCREEN_ON`; no wakelock. Read-only reference for the G10 screen-on condition.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt` lines 100–105 and 147–197 — applies `RideWindowRule`; wires `MapScreen`/`MapStyleConfig` into the ride layout (E03 map). Read-only reference.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt` line 252 — `MapBandSlot` in the ride screen; read-only reference.
- `companion/src/main/kotlin/com/velocompanion/companion/map/MapScreen.kt` and `MapRuntime.kt` — MapLibre renderer/lifecycle; read-only reference.
- `companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt` lines 267–283 — `onNetwork` writes the `network` line; read-only reference.
- `companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt` line 22 — `NETWORK("network")`; read-only reference.
- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md` — prior two-phone E06 evidence; `up · bluetooth` with Wi-Fi off and the classic bond; not a G10 run.
- S1–S4 plans/evidence in `.../epic-e03-map-and-position/tickets/` — read-only continuity (S1/S2 defined the map and `position_draw`; S4 recorded G8/G9/AS-6/OKR-2 as open).
- Do not change: any source/test/manifest/resource/build/script/docs/contract, `tickets.toml`, story/epic, `stand-checks.md`, versions, `VeloBuild.kt`, `:protocol`, S1–S4 plans/evidence, closed E01/E02/E04/E05/E06 artifacts, or any phone/pair/journal state.

## Tasks & Acceptance

**Execution:**
- [x] Read the story, epic, S1–S2 plans and E06 evidence; confirm `tickets.py find 3.5` (id 5, hitl true, risk medium); copy all traces and context; set baseline to current main.
- [x] Inventory the stand read-only (`adb devices -l`, `getprop`, packages/version, installed APK native libraries, journal counts, battery, `dumpsys power/connectivity/bluetooth_manager/wifi`, `ip -o link`) and write the raw evidence files.
- [x] Write `summary.md` and this plan recording the actual devices and that G10/OKR-3 is NOT EXECUTED/open because only one phone, no E03-map build installed, no primary app, tethering off and no rider/time are available; no JVM/emulator substitution.
- [x] Run `tickets.py trace epic-e03-map-and-position`; create the branch, commit, push and open a PR (no merge).
- [ ] OPEN — G10 full discharge on two real phones with a current E03-map build: companion from 100% with ride layout/map, `FLAG_KEEP_SCREEN_ON`, live link and Bluetooth tethering active to shutdown; record shutdown time and compare with 4 h.
- [ ] OPEN — Capture the run's `network` lines and a during-run `dumpsys power` showing no held wake lock; record device model, Android version, battery, `dumpsys` output and journal exports.
- [ ] OPEN — If the shutdown time is under 4 h, state the shortfall and do not claim Passable; if the API 33 companion is used, record the deviation from the A-8 old Android 8–10 reference.
- [ ] OPEN — Record the real result with the plan and let the owner decide closure; no claim without the run.

**Acceptance Criteria:**
- E03-REQ-116: WHEN a person runs G10 on two real phones with the E03 map and Bluetooth tethering active, THEN the companion shall discharge from 100% to shutdown. NOT MET — no run; the task stays open.
- E03-REQ-117: WHILE the G10 run is in progress, the ride layout, E03 map, screen on (`FLAG_KEEP_SCREEN_ON`) and tethering shall stay active. NOT MET — no run; the installed build lacks the E03 map.
- E03-REQ-118: WHEN the G10 shutdown time is recorded, the record shall compare it with the 4-hour OKR-3 Passable floor. NOT MET — no time measured.
- E03-REQ-119: The G10 record shall keep the run's `network` journal lines so the tethering share is visible. NOT MET — only historical lines exist, labelled as not G10.
- E03-REQ-120: The G10 `dumpsys power` record shall show no held wake lock. NOT MET — baseline only, two system locks, no during-run capture.
- E03-REQ-121: The OKR-3 result shall come only from the G10 stand run, not JVM or emulator. UPHELD — no JVM/emulator result is offered.
- E03-REQ-122: The record shall include device model, Android version, battery, `dumpsys` output and journal exports. NOT MET for G10 — baseline facts are recorded; there is no run result or G10 journal export.
- E03-REQ-123: IF the G10 shutdown time is under 4 hours, THEN the record shall state the shortfall and not claim OKR-3 Passable. NOT REACHED — no time measured; no band claimed.
- E03-REQ-124: The G10 run shall use the E03 map renderer in the ride layout. NOT MET — the installed APK has no `libmaplibre.so`; the current-main local APK with the map is not installed; no run.
- Evidence-only checks: the plan and `summary.md` record the actual stand state, commands and every open HITL blocker; only the plan and the new evidence folder change; no code/doc/contract/version/ticket change.

## Implementation Notes

- 2026-12-26 — Headless delegated build at depth 1 (`workflow.route=full`, `workflow.review=none`; CHECKPOINT 1 passed by delegation after self-review, no reviewer subagents). Branch `feat/e03-s05-g10-full-companion-discharge`; baseline `c864ea97b7277775a23fe302e8bec7e603424525` (main after PR #86–#89). Only this plan and the new `evidence/2026-12-26-s05/` folder are added/changed. No code, tests, manifests, configs, scripts, docs, contracts, `tickets.toml`, story/epic, versions, release or closed E01–E06 artifacts change. No phone state changed.
- Actual stand (2026-12-26 14:50 +03): `adb devices -l` lists only companion `b9bd7568` — Xiaomi 2201117TG (`spes`), Android 13 / API 33, arm64-v8a. Only `com.velocompanion.companion` 0.7.1 (versionCode 20) is installed; `com.velocompanion.primary` is not installed. `lastUpdateTime=2026-12-25 12:36:49`, `firstInstallTime=2026-12-16 11:48:01`. S1/S2 landed on main on 2026-12-26, so the install predates E03.
- Installed APK check: `pm path` + read-only `adb pull` to a temp file (deleted after inspection) shows **no `libmaplibre.so`**; only `libandroidx.graphics.path.so` for arm64-v8a/armeabi-v7a/x86/x86_64. SHA256 `D2EA0B...8ED616`, 12,756,806 bytes. A local debug APK built 2026-12-26 14:41:39 from current main contains `libmaplibre.so` for arm64-v8a/armeabi-v7a but is not installed. This is the E03 map/`position_draw` build gap.
- Journal check (read-only `run-as`): 27,190 lines across `journal-v1-000001.log` (14,698) and `journal-v1-000002.log` (12,492); last line `2026-12-26T11:11:32.270Z`; 17 `network` lines (4 historical `transport=bluetooth` from the 2026-12-25 E06 stand); **0 `position_draw`**. No run journal exists; the historical network lines are not G10.
- State: `bluetooth_on=1`, `airplane_mode_on=0`, `wifi_on=1`; battery AC powered, status 5, 100/100, voltage 4389, temperature 272; `mWakefulness=Dozing`, baseline `Wake Locks: size=2` (system `DreamManagerService`/`BackgroundDexOptJobService`); connectivity has one `NetworkAgentInfo` on validated Wi-Fi and 0 Bluetooth-transport agents; `mTetherOn: false`; `Stopped SoftApManagers: 0 total`; no bt-pan/PAN interface. Bluetooth tethering is not active and no live two-phone link/ride exists.
- Why not run: G10 needs two real phones, an E03-map build installed on the companion, a live primary/ride link, the classic Bluetooth-tethering path active, and a rider for the hours-long 100%→shutdown run. None is available; a discharge would change the phone state and was not started. Only read-only inventory was done. No JVM/emulator evidence was produced or used.
- `tickets.py find 3.5`: ref 3.5, id 5, hitl true, risk medium, after [1, 2]. `tickets.py trace epic-e03-map-and-position`: clean true; plan coverage 3.1–3.5 with empty missing ids/context (recorded after this plan was written).
- No Gradle/tests were run: this PR changes no code or tests, and JVM/emulator cannot close G10. All claimed facts are from the read-only captures in the evidence folder.

## Plan Change Log

- 2026-12-26 — Expanded the existing draft plan (frontmatter `blocked_at: 2026-12-25`, `blocked_reason: waits for the E03 map and the tethering stand`) into the full evidence-only plan; removed the blocked fields and set status `in-review` after self-review. No code or contract change.

## Review Triage Log

Self-review only (depth 1, no reviewer subagents; `workflow.review=none`, `lenses_ran: []`). Checked E03-REQ-116..124, INV-1/5/7/16, OKR-3; all 17 story context paths are preserved plus governing PRD/arch/UX contracts; every device/run fact was matched to the raw evidence files; confirmed only the plan and new evidence folder change; confirmed no JVM/emulator closure and no OKR-3 band claim. Findings requiring a patch: none. Remaining items are environmental (no second phone, no installed E03-map build, no tethering path, no rider/full-discharge time) and stay OPEN.

## Design Notes

- Evidence-only: no code path, test seam or build change is needed. The plan records the actual stand and leaves the G10 run to a real two-phone session; it does not substitute a JVM/emulator measurement.
- "NOT EXECUTED" is a factual status, not a pass or a failure of the feature. G10/OKR-3 is met only when a real person records the run with the shutdown time, network lines, wake-lock dumps and journal/device record; until then the plan stays `in-review` and the item stays open.
- The map-build gap is concrete: visually the old installed package has version 0.7.1/20, but its APK has no MapLibre native library and its install timestamp predates S1/S2; version alone does not prove the map is present. A future run must install the current E03-map build and record that fact.
- The 17 historical network lines include four Bluetooth lines from the E06 stand, but the tethering share of a G10 drain cannot be derived from them. They are kept only as a baseline.
- A full discharge was not started because it would change the phone state and the required conditions are absent. No OKR-3 band (Passable 4 h, Good 6 h, Excellent 8 h) is claimed.
- If the future run uses the verified API 33 companion, the record names the device and records the deviation from the A-8 Android 8–10 reference; it does not claim the old-device band. F-2 (S6) remains the separate old-device question.

## Verification

**Commands and results (2026-12-26):**
- `git status --short --branch`; `git rev-parse HEAD`; `git fetch origin`; `git rev-parse origin/main` — clean `main` at `c864ea97b7277775a23fe302e8bec7e603424525`; branch `feat/e03-s05-g10-full-companion-discharge` created; no push to main.
- `adb devices -l` — only `b9bd7568` (Xiaomi 2201117TG/`spes`, Android 13/API 33); no second phone and no emulator. `pm list packages` — only `com.velocompanion.companion`; `com.velocompanion.primary` absent. `dumpsys package` — version 0.7.1 (20), `lastUpdateTime=2026-12-25 12:36:49`.
- `pm path` + `adb pull` + `tar -tf` — installed APK has no `libmaplibre.so`; current-main local debug APK built 2026-12-26 14:41:39 has it but is not installed.
- `run-as ... wc -l` / `cat` — 27,190 journal lines, 0 `position_draw`, 17 historical `network` lines; last line `2026-12-26T11:11:32.270Z`.
- `settings get global` / `dumpsys battery` / `dumpsys power` / `dumpsys connectivity` / `dumpsys bluetooth_manager` / `dumpsys wifi` / `ip -o link` — baseline only: Wi-Fi validated, 0 Bluetooth-transport agents, `mTetherOn: false`, no bt-pan/PAN interface, battery 100% AC, two system wake locks; not a G10 during-run record.
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" find 3.5` — ref 3.5, id 5, hitl true, risk medium, after [1, 2].
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` — `clean: true`, no missing context; plan coverage 3.1–3.5 with empty `missing_ids`/`missing_context`.
- `git status --short --branch` at the end — clean tree on the feature branch.

**Manual checks:**
- Read `summary.md` and the five raw evidence files; every claimed device, build, journal and state fact matches the captured output.
- Confirm no source/test/manifest/script/docs/`tickets.toml`/story/epic/stand-checks/closed-artifact changes; only the plan and the new evidence folder.
- Confirm G10/OKR-3 is not claimed passed, no JVM/emulator result is offered as closure, and all HITL tasks remain `[ ]`.

## Open/HITL

- **G10 / OKR-3 — NOT EXECUTED / open.** Needs two real phones (primary with the app plus companion on a current E03-map build), the E06 classic Bluetooth-tethering path active with companion Wi-Fi off and `up · bluetooth`, a rider to discharge the companion from 100% in the ride layout with the E03 map and screen on, and records of the shutdown time, run `network` lines, during-run `dumpsys power` with no held wake lock, model/Android/battery/dumpsys and journal exports.
- **Known blockers now:** only companion `b9bd7568` attached; primary `39b58b73` not attached; installed 0.7.1 (20) has no `libmaplibre.so` and predates S1/S2; `com.velocompanion.primary` absent; `mTetherOn: false`, no Bluetooth network; no rider/time for the hours-long run; a full discharge would change phone state and was not started.
- **Not claimed:** OKR-3 Passable/Good/Excellent; a G10 shutdown time; a G10 wake-lock result; a G10 journal export; old-device map support or F-2 (S6); F-1 provider and Q-5 remain product-owner open. Story/epic statuses, `tickets.toml`, version and release are untouched; the plan stays `in-review`.
