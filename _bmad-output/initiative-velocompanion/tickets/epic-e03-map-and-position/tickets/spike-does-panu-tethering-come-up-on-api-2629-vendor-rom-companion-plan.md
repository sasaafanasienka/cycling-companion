---
title: 'Does PANU tethering come up on API 26–29 vendor-ROM companions?'
type: feature
ticket: '6'
created: '2026-12-26'
status: in-review
baseline_revision: 'aba74869065eb389c26cd8c2716a8fed0987d36d'
route: full
route_source: pinned
risk: medium
review: none
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s04-evidence-g8-g9-and-as6.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** `covers: []` — S6 is a spike with no `E03-REQ`; it traces to the spike's own Acceptance Criteria (AC1 PANU result, AC2 network observations, AC3 support consequence, AC4 owner sign-off) in `spike-does-panu-tethering-come-up-on-api-2629-vendor-rom-companion.md`. The epic's INV-5 is a boundary through the existing no-map path, not a new requirement of this spike.

**Problem:** E06 could not answer F-2 on 2026-12-25: no API 26–29 device was on the stand, and the API 33/34 pair run does not answer it. The answer decides whether an API 26–29 companion can be supported for the map path or must show an explicit no-map state.

**Approach:** Keep this PR evidence-only: record the actual read-only stand inventory and the open status in a new evidence folder and this plan; leave F-2, its support consequence and the owner sign-off open until a person runs the PANU check on an API 26–29 vendor-ROM companion plus a modern primary. Change no code, contracts, ticket state or device state; never substitute JVM, emulator or API 33 results.

## Boundaries & Constraints

**Always:** Evidence only from the actual stand and read-only commands; name the actual devices and commands; preserve the spike's `context:` and its ACs. A PANU answer requires the real API 26–29 vendor-ROM companion and a modern primary, classic pairing, system Bluetooth tethering on the primary and «Доступ да інтэрнэту» on the companion, repeated with the app's LE-first flow and companion Wi-Fi off and on; capture raw `dumpsys`, the companion network state and `network` journal lines for tethering on and off; the owner gives a dated sign-off in the spike Notes. Until then API 26–29 companions are not claimed supported for maps; E03's existing no-map state for every companion without a validated network is unchanged.

**Never:** change any source, tests, manifests, build/config, scripts, docs, `docs/journal-format-v1.md`, `stand-checks.md`, `tickets.toml`, the spike/epic/story files or their statuses, closed E01/E02/E04/E05/E06 artifacts, `:protocol`, `SCHEMA-v2.md`, versions, `VeloBuild.kt`, tags or release; install builds, launch apps, toggle Bluetooth/Wi-Fi/airplane mode/tethering, alter pairing or journals, or erase data; use JVM, emulator or API 33 as F-2 evidence; add non-public APIs, reflection or PANU workarounds; invent a PANU answer, support decision, network capture or owner sign-off; mark the spike/epic done or merge.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| S6-AC1 — PANU result | API 26–29 vendor-ROM companion + modern primary; classic pairing; system Bluetooth tethering on the primary, «Доступ да інтэрнэту» on the companion; repeats with the LE-first flow and Wi-Fi off/on | Raw output records whether PANU comes up without non-public APIs | Current stand: only the API 33 phone `b9bd7568`, no modern primary, tethering off (`mTetherOn: false`), no API 26–29 device → NOT RUN/open; no yes/no claim |
| S6-AC2 — Network observations | API 26–29 vendor-ROM companion + modern primary; tethering on and off | Companion network state (`dumpsys` and journal `network` lines) captured for both states | NOT CAPTURED for F-2. Baseline only: active Wi-Fi, no Bluetooth network, no bt-pan interface, 17 historical `network` lines predating this session; they are not tethering on/off evidence |
| S6-AC3 — Support consequence | A recorded PANU answer and E03 reference | Ticket states whether API 26–29 companions can be supported for maps or need an explicit no-map state | NOT DECIDED/open. Old devices are not claimed supported; the existing E03 no-map rule for any companion without a validated network is unchanged; no old-device no-map decision is recorded |
| S6-AC4 — Owner sign-off | Owner confirms answer and consequence | Dated sign-off in the spike Notes | NONE. No sign-off exists or is claimed; the spike file is not edited |
| S6 boundary — No code / no non-public APIs | Evidence files and plan only | No code or device-state change; no PANU workaround; no JVM/emulator/API 33 substitution | Evidence-only PR; no code path changed; read-only inventory used; all HITL items stay open |

</frozen-after-approval>

## Code Map

- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/spike-does-panu-tethering-come-up-on-api-2629-vendor-rom-companion.md` — spike contract (read; not edited): description, approach, AC1–AC4 and `context:`.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/spike-does-panu-tethering-come-up-on-api-2629-vendor-rom-companion-plan.md` — this plan; the draft's `blocked_at`/`blocked_reason` are removed and it ends `in-review`; open HITL tasks stay unchecked.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s06/summary.md` — (new) readable record: actual devices, commands, NOT RUN/open status, why, and unblock steps.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s06/device-inventory.txt` — (new) `adb devices -l`, `adb version`, getprop, absence of the E06 primary.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s06/device-state.txt` — (new) settings, battery, connectivity summary, `mTetherOn`, interfaces.
- `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s06/companion-app-and-journal.txt` — (new) packages/version, journal counts, historical `network` line.
- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md` — prior record: no API 26–29 device attached on 2026-12-25; F-2 unanswered.
- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md` — prior API 33/34 stand run; its record says it does not answer or close F-2.
- `_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md` — read-only: tethering is OS/user-owned, PANU/F-2 boundary and no non-public APIs.
- `_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md` — read-only: companion API floor 26 and guarded paths.
- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md` — read-only: E06-REQ-42..43, the source of F-2.
- No source paths change; no source edits in this spike.

## Tasks & Acceptance

**Execution:**
- [x] Read the spike, epic and context; confirm `tickets.py find 3.6` (id 6, type spike, covers `[]`, hitl true, risk medium) and copy the spike `context:`; baseline `main` at the expected SHA (see Implementation Notes).
- [x] Inventory the stand read-only (`adb devices -l`, getprop, packages/version, settings, battery, connectivity summary, Bluetooth tethering state, interfaces, journal counts) and save the raw files under `evidence/2026-12-26-s06/`.
- [x] Write `summary.md` and this plan recording F-2 as NOT RUN/open because no API 26–29 vendor-ROM device, no modern primary, no tethering and no human operator are present; no JVM/emulator/API 33 substitution.
- [x] Run `tickets.py trace epic-e03-map-and-position`; create the branch, commit, push and open the PR (no merge).
- [ ] OPEN — PANU run on an API 26–29 vendor-ROM companion + modern primary: classic pairing, system Bluetooth tethering on the primary, «Доступ да інтэрнэту» on the companion; record whether PANU comes up without non-public APIs.
- [ ] OPEN — Repeat with the app's LE-first flow and companion Wi-Fi off and on; capture raw `dumpsys`, the companion network state and new `network` journal lines for tethering on and off.
- [ ] OPEN — Record the support consequence for API 26–29 companions (support for maps or explicit no-map) with an E03 reference.
- [ ] OPEN — Owner signs off the answer and consequence with a date in the spike Notes.

**Acceptance Criteria:**
- Spike AC1 (PANU result): NOT MET — no API 26–29 vendor-ROM companion was available, the primary is absent and tethering is off; the PANU check was not run. It will be met only by the real API 26–29 vendor-ROM + modern-primary stand run with raw output and no non-public APIs.
- Spike AC2 (network observations): NOT MET — no tethering-on/off run exists, so there is no raw `dumpsys` and no new `network` journal lines for tethering on and off; the baseline snapshot is not a substitute.
- Spike AC3 (support consequence): NOT MET — no answer and no support decision; API 26–29 companions are not claimed supported for maps and no old-device no-map decision is recorded.
- Spike AC4 (owner sign-off): NOT MET — no dated owner sign-off in the spike Notes.
- Evidence-only PR: MET — `summary.md` and the plan record the actual devices, commands and open status; no JVM, emulator or API 33 result is used as F-2 evidence.

## Implementation Notes

- 2026-12-26 — Headless delegated build at depth 1 (`workflow.route=full`, `workflow.review=none`; CHECKPOINT 1 passed by delegation after self-review). Branch `feat/e03-s06-panu-spike-evidence`; baseline `aba74869065eb389c26cd8c2716a8fed0987d36d` (main after PR #86–#90). The plan file was expanded in place from its 7-line draft (title/ticket/status `draft`/blocked fields); `blocked_at`/`blocked_reason` removed. Only this plan and the new evidence folder `.../tickets/evidence/2026-12-26-s06/` change. No code, tests, manifests, configs, scripts, `docs/journal-format-v1.md`, `stand-checks.md`, `tickets.toml`, spike/epic/story files or statuses, versions, release or closed artifacts change. No device state changed.
- Actual stand (2026-12-26 14:57:52 +03:00): `adb devices -l` shows exactly one phone, `b9bd7568` — Xiaomi 2201117TG (`spes`), Android 13 / API 33, arm64-v8a. `adb -s 39b58b73 get-state` returns `error: device '39b58b73' not found`; the modern primary from the E06 2026-12-25 run is absent. No device on API 26–29 is attached and no emulator is attached.
- Installed apps: only `com.velocompanion.companion` 0.7.1 (versionCode 20), `lastUpdateTime=2026-12-25 12:36:49`; `com.velocompanion.primary` is not installed. Settings: `bluetooth_on=1`, `airplane_mode_on=0`, `wifi_on=1`; battery AC powered, status 5, 100/100.
- Tethering/network baseline: `dumpsys bluetooth_manager` → `mTetherOn: false`; `dumpsys connectivity` → 491 lines, active default network 111, 1 `NetworkAgentInfo` line, 0 Bluetooth transports, 0 lines mentioning `TRANSPORT_BLUETOOTH`/`BluetoothTethering`; `ip -o link` → no bt-pan/PAN interface.
- Read-only journal check: 27,190 lines in two logs, last line `2026-12-26T11:11:32.270Z`; 22,420 `draw`, 0 `position_draw`; 17 historical `network` lines, latest `...event=network|state=up|transport=wifi` at `2026-12-26T11:11:32.270Z`. No new `network` line appeared during this session; these are not tethering on/off F-2 observations.
- Prior E06 context: the 2026-12-25 API 33/34 two-phone run saw PANU fail on that pair (BNEP error `0x3`, no Bluetooth network), and its record states that this does not answer or close F-2 because no API 26–29 device was attached. This S6 record does not convert that observation into an API 26–29 answer.
- Why not run: F-2 requires an API 26–29 vendor-ROM companion and a modern primary, classic pairing, system Bluetooth tethering on the primary, «Доступ да інтэрнэту» on the companion, repeats with the LE-first flow and Wi-Fi on/off, raw `dumpsys` and journal capture, and a human operator. None of that is available in this session; changing pairing or radio/tethering settings is outside the read-only scope and was not attempted. No non-public API or PANU workaround was used.
- `adb shell "run-as com.velocompanion.companion wc -l files/journal/journal-v1-*.log"` did not expand the wildcard through adb (`No such file or directory`); the same command with the two explicit journal file names returned 14,698 + 12,492 = 27,190 lines. The evidence file records the explicit form.
- Verification after the plan edit: `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` — `clean: true`, no `missing_context`; `plan_coverage` includes 3.1–3.6, each with empty `missing_ids` and `missing_context`. No JVM/emulator test is added or used because this spike is HITL-only and forbids code.

## Plan Change Log

- 2026-12-26 — Plan expanded from the backlog draft (title/ticket/status `draft`, `blocked_at: 2026-12-25`, `blocked_reason: waits for an API 26-29 vendor-ROM device on the stand`). The blocked gate is replaced by an evidence record and open HITL tasks; the plan ends `in-review` and keeps F-2, its support consequence and the owner sign-off open. No code, contract or ticket-store change is proposed.

## Review Triage Log

Self-review only (no reviewer subagents at depth 1; `workflow.review=none`, `lenses_ran: []`). Checked the spike's AC1–AC4 against the plan and evidence, copied all 13 spike `context:` paths, verified the device/stand facts from the raw commands, confirmed the evidence folder is new and S1–S5 evidence is untouched, confirmed no PANU answer or support/sign-off is claimed, and confirmed JVM/emulator/API 33 are not used as closure. Findings requiring a patch: none. Remaining items are environmental (missing API 26–29 device, modern primary, tethering, operator) and stay OPEN.

## Design Notes

- Evidence-only: F-2 is a hardware/vendor-ROM question and no code path in this repository can answer it; non-public APIs and PANU workarounds are forbidden by ADR-012.
- The API 33/34 PANU observation of 2026-12-25 is not evidence about API 26–29 vendor ROMs; it is recorded only as prior context saying F-2 remains open.
- The support consequence cannot be written into the spike Notes from this record (the spike file is frozen and not edited); a future run with the owner must record it.
- Keep old-device support unclaimed. E03's existing no-map state for every companion without a validated network is unchanged by this spike.

## Verification

**Commands and results (2026-12-26):**
- `git status --short --branch`; `git rev-parse HEAD`; `git fetch origin`; `git rev-parse origin/main` — clean `main` at `aba74869065eb389c26cd8c2716a8fed0987d36d` before the branch; branch created; no push to main.
- `tickets.py find 3.6` — id 6, type spike, `covers: []`, `hitl: true`, `risk: medium`, `after: []`, `blocked_at`/`blocked_reason` present in the ticket store (not edited); plan path matches this file.
- `adb devices -l` — only `b9bd7568` (Xiaomi 2201117TG/spes, Android 13/API 33); `adb -s 39b58b73 get-state` — not found. `pm list packages` — only `com.velocompanion.companion`; `com.velocompanion.primary` absent. Settings, battery, connectivity summary, `mTetherOn: false`, `ip -o link` and journal counts as above; raw outputs in the evidence files.
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` (after this plan edit) — `clean: true`; no `missing_context`; `plan_coverage` includes 3.1–3.6, each with empty `missing_ids`/`missing_context`.
- `git status --short --branch` at the end — clean working tree, branch only.

**Manual checks:**
- Read `summary.md` and the three raw evidence files; every claimed device fact matches the captured output.
- Confirm no code/test/manifest/script/docs/`tickets.toml`/spike/epic/story/stand-checks/closed-artifact changes; only the plan and the new evidence folder.
- Confirm F-2, the support consequence and the owner sign-off remain open, and no JVM/emulator/API 33 result is offered as closure.

## Open/HITL

- **F-2 PANU result — NOT RUN/open.** Needs an API 26–29 vendor-ROM companion + modern primary, classic pairing, system Bluetooth tethering on the primary and «Доступ да інтэрнэту» on the companion; record whether PANU comes up without non-public APIs.
- **Network observations — NOT CAPTURED/open.** Needs raw `dumpsys`, the companion network state and `network` journal lines for tethering on and off, with repeats of the LE-first flow and companion Wi-Fi off/on.
- **Support consequence — NOT DECIDED/open.** Needs the owner/product answer whether API 26–29 companions can be supported for maps or need the explicit no-map state, with an E03 reference.
- **Owner sign-off — ABSENT/open.** Needs a dated confirmation in the spike Notes.
- **Not claimed:** F-2 yes/no, API 26–29 map support, an old-device support decision, network captures or owner sign-off. S1–S5 HITL items (G8/G9/AS-6/OKR-2/G10) and F-1/Q-5 are not touched. Spike/epic/story statuses, `tickets.toml`, version and release are untouched; the plan stays `in-review`.
