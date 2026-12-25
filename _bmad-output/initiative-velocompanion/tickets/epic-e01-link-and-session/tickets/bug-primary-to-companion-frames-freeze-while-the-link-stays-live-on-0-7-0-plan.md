---
title: 'Primary-to-companion frames freeze while the link stays live on 0.7.0'
type: bugfix
ticket: '17'
created: '2026-12-24'
status: done
baseline_revision: '26defbd0bd3422efd02867b51d9945e005ead737'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: ['quick']
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-ride-telemetry-and-time-sync-freeze-while-the-link-is-live.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s01-media-remote-controls-the-active-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s04-media-widget-followups.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - protocol/SCHEMA-v2.md
  - docs/journal-format-v1.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** BUG-01, BUG-02, BUG-03, BUG-04, BUG-05, BUG-06; INV-1, INV-5, INV-8, INV-9, INV-12, INV-13, INV-20

**Problem:** on 0.7.0 a live link stops delivering primary→companion frames while `link_state=live` on both phones; telemetry and media metadata stop, the stale chip is honest, but no lost state or recovery happens. The 2026-12-24 stack trace showed the primary `writeLoop` inside `BluetoothGattServer.notifyCharacteristicChanged` when the Bluetooth process died; frames stop when the Bluetooth stack blocks or silently drops notifications, and the app has no bound, no stall detection and no crashed-writer recovery.

**Approach:** bound the primary sender's wait for the transport and turn a timeout into `LinkLossReason.LINK_ERROR` so the existing auto-advertise/auto-connect path recovers; catch Bluetooth exceptions in the primary notification writer so a dead stack does not kill the app; add a companion frame-flow watchdog that reports a live-but-silent link lost so the existing auto-connect schedule reconnects. No protocol change.

## Boundaries & Constraints

**Always:** the bond, identity gate, one-bond rule, `ride_session` ordering, journal/`link_state` vocabulary and existing auto-connect schedule stay unchanged; a lost/live decision must come from a real absence of frame progress, never a timer while frames flow; `:protocol`, SCHEMA-v2, versions/`VeloBuild.kt`, manifests, E01/E02/E04 closed artifacts, `stand-checks.md`, E05 stories and the bug/epic/`tickets.toml` are untouched; JVM tests are deterministic and fast.

**Never:** change protocol frames, queue priorities or 20-byte budget; add a second pairing path, a new bond or a new permission; fake `live`; use `clear data`/forget pair; edit bug 15/16 files or plans; close the ticket or run `tickets.py mark`; merge the PR.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| BUG-03 | sender cannot hand a frame to the transport | identity confirmed, transport `send` never returns | `GatedSender.send` returns a timeout outcome within the bound instead of hanging; graph reports link loss | lost `reason=link_error`; existing auto path retries |
| BUG-03 | notification writer meets a dead stack | `notifyCharacteristicChanged` throws | writer records link loss and returns; app process stays alive | no uncaught coroutine exception |
| BUG-03 | live link delivers no frames | companion sees no frame for the stall window while ride session is live | companion transport reports lost; auto-connect reconnects | no silent eternal live; ride-end disarms |
| BUG-01, BUG-02 | healthy ride | frames keep arriving | watchdog/clock resets on every frame; link stays live; widget keeps updating | no false lost |
| BUG-04 | normal pair/identity/reconnect | unchanged inputs | no regression in bond/identity/hello/journal | existing tests stay green |
| BUG-05 | JVM regression | receiver transport never accepts | old `GatedSender` hangs until outer timeout; fixed returns timeout outcome | bounded test, virtual time |

</frozen-after-approval>

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/pairing/GatedSender.kt` — `send` awaits `transport.send` without a bound; add `SendOutcome.TimedOut` and a bounded wait (constructor default 5 s) around the transport call.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — `startSender` (around 767–780) is the single graph sender; on timeout call a new `link.reportDeliveryStalled()`. Do not change `onStreamFrame` gating, pairing or `enqueue`.
- `primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt` — `writeLoop`/`notifyFrame` (655–695) call Bluetooth with no exception handling; `stop` (299–319) calls stack APIs unguarded. Add a public `reportDeliveryStalled()` → `markLost(LINK_ERROR, GATT_FAILURE)`, catch non-cancellation exceptions in the writer and treat them as loss, and make teardown best-effort.
- `companion/src/main/kotlin/com/velocompanion/companion/link/FrameFlowWatchdog.kt` — **new** pure clock-driven watchdog: track the last frame on a live link, report a stall after the window, reset on link down or frame; the graph checks the ride/session gate.
- `companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt` — state collector (640–690), incoming collector (693–706), `tickAuto` (813–823): arm/disarm and feed the watchdog; on a stall only while the link is live, `rideEnded=false` and the feed's session state is `Live`, call `link.reportFramesStalled()`. `RideControlPayload START/END` re-arms/disarms.
- `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt` — `markLost` (1205–1236); add public `reportFramesStalled()` → `markLost(LINK_ERROR, GATT_FAILURE)` only while live; make `stop` teardown best-effort.
- `primary/src/test/kotlin/com/velocompanion/primary/pairing/GatedSenderTest.kt` — add the never-accepting transport regression; baseline-compatible (no reference to the new outcome enum).
- `companion/src/test/kotlin/com/velocompanion/companion/link/FrameFlowWatchdogTest.kt` — **new** virtual-clock tests for stall, reset, link-down, re-arm.
- Existing companion `AutoConnectSupervisorTest` and primary `RideStreamerTest`/`RideSessionControllerTest` stay green; no changes to their source.

## Tasks & Acceptance

**Execution:**
- [x] `primary/.../pairing/GatedSender.kt` — add the bounded send and timeout outcome — one hung transport must not freeze the graph sender forever.
- [x] `primary/.../app/PrimaryPairingGraph.kt` — map timeout to `reportDeliveryStalled()` — turns a stall into the existing lost/auto-advertise path.
- [x] `primary/.../link/BlePrimaryTransport.kt` — catch writer stack failures and add `reportDeliveryStalled()`; best-effort teardown — the app survives Bluetooth process death and can auto-recover.
- [x] `companion/.../link/FrameFlowWatchdog.kt` — add the pure watchdog — stall detection is testable on the JVM.
- [x] `companion/.../app/CompanionPairingGraph.kt` + `BleCompanionTransport.kt` — wire watchdog, report stalled frames as lost, best-effort teardown — live-but-silent link recovers via existing auto-connect.
- [x] Add regression tests; run focused tests, then `.\gradlew.bat test`, `assembleDebug`, `lint`, `check`; record actual counts.
- [x] Review inline (no reviewer subagents at this depth), move this plan to `in-review`, commit, push branch, open PR to `main`; never merge or push `main`.

**Acceptance Criteria:**
- BUG-01: WHEN a ride runs on a live two-phone link, the primary shall keep delivering telemetry and media metadata; the sender/watchdog shall not break healthy delivery.
- BUG-02: WHEN the active player changes while live, media metadata shall still reach the companion widget.
- BUG-03: IF primary→companion frames stop while the link claims live, THEN the system shall report `lost` within the bounded window and use existing auto-advertise/auto-connect to restore frames without a Bluetooth reset or manual Connect.
- BUG-04: WHEN the fix is in place, bond/identity/auto-connect/notification/call behavior and journals shall remain unchanged.
- BUG-05: WHEN the JVM suite runs, the new sender regression shall fail on baseline `26defbd` and pass with the fix; companion watchdog tests shall cover the stall/edge states, and the BLE-stack limitation shall be recorded.
- BUG-06: the 2026-12-24 logcat/journal evidence and the limits of the run shall be recorded honestly; no claim of a completed 10–15-minute HITL unless actually run.

## Implementation Notes

- 2026-12-24 — Started at baseline `26defbd0bd3422efd02867b51d9945e005ead737` on branch `fix/e01-bug17-link-freeze`. Version files, `:protocol`, manifests, tickets and E01/E02/E04/E05 artifacts were not edited.
- 2026-12-24 — Read-only diagnosis on the connected phones (no install, no clear data, no bond/pair change, no Bluetooth reset). Pulled logcat and both app journals. Companion journal: session `03d3cb6d50cfe55e`, 245 `draw` lines from 16:05:08.200Z to 16:09:13.121Z, then no frame and no `lost` until the user's reset produced `connecting` at 16:10:55.078Z; recovery at 16:13:27Z with new session `1c5cf3a2ea79d5c5`. Primary journal: `live` 16:03:37.947Z, `session_start` 16:03:38.443Z, media `applied` cmd 1/2/3 at 16:08:09/34/36Z, no loss recorded before the app died.
- 2026-12-24 — Primary crash at 16:10:51Z, 98 s after the last companion frame: `com.android.bluetooth` pid 3891 died at 16:10:51.475; DropBox `data_app_crash` shows `android.os.DeadSystemRuntimeException` from `BluetoothGattServer.notifyCharacteristicChanged` → `BlePrimaryTransport.notifyFrame` → `writeLoop`. So the trigger is a stalled/dying Bluetooth stack (the accepted MIUI observation), and the app-side defects are: unbounded wait for the transport (blocked writer wedges the one sender and the outbound queue silently drops), no stall detection on either end, and an uncaught stack exception killing the primary process and with it automatic advertisement.
- 2026-12-24 — Implemented the bounded `GatedSender.send` (5 s default; `SendOutcome.TimedOut`); graph maps timeout to `BlePrimaryTransport.reportDeliveryStalled()` → `Lost(LINK_ERROR)`. Primary writer catches non-cancellation exceptions and reports loss; primary/companion start/stop/connect and companion markLost stack calls are guarded. Companion adds `FrameFlowWatchdog` and reports a silent live ride link lost after 10 s, gated on a live link, a live feed session and `!rideEnded`; it requires at least one frame on the current link, so an ended or never-streaming link cannot cause a reconnect loop. `START` re-arms, `END` disarms.
- 2026-12-24 — `checkAppCopyParity` rejected the new companion-only file until it was declared; added `FrameFlowWatchdog.kt` to `AppCopyParity.COMPANION_ONLY`. Then `check` passed.
- 2026-12-24 — Baseline proof in a detached worktree at `26defbd...` with only the new `GatedSenderTest.kt` copied in: `:primary:testDebugUnitTest --tests com.velocompanion.primary.pairing.GatedSenderTest` → 6 tests completed, 1 failed: `a transport that never accepts does not hold the sender forever` (AssertionError). The fixed tree passes the same test. The companion watchdog test cannot compile on baseline because the new seam does not exist there; its stall/edge cases are covered on the fixed tree, and the real Bluetooth lock/drop cannot be driven from JVM.
- 2026-12-24 — Focused tests: primary `GatedSenderTest` and companion `FrameFlowWatchdogTest` green. Full `test`: primary 309, companion 670, protocol 85 = 1064 tests, 0 failures, 0 errors, 0 skipped. `assembleDebug`, `lint`, `check` green (recorded after the final code edit).
- 2026-12-25 — Live verification on both phones (debug builds from `main` `80edbbc`, 0.7.0/19): link `live` from 07:11:42Z; 10 consecutive minutes (07:16:36–07:26:15Z) sampled every 30 s — companion `draw` every second, `link_state=live` with no `lost`/`connecting`, primary/companion pids 14790/27027 unchanged, no FATAL/DeadSystem in logcat, media widget/metadata updated. During the run 4× `MEDIA_NEXT` (keyevent 87); after the run the companion title matched current Yandex metadata; the link lived until manual Bluetooth reset at 07:27:06Z (>15 min). The original silent freeze did not reproduce naturally; the Bluetooth-stack failure and auto-recovery path were verified below, plus the JVM watchdog/timeout tests.
- 2026-12-25 — Bluetooth reset at 07:27:06Z after >10 minutes with primary in background: primary survived the failure (`lost reason=link_error` 07:27:10.718Z, `closed` 07:27:10.959Z, pid alive, no crash) but did not advertise by itself until returning to the app — the normal AD-10 rule (auto-advertise stops after 10 minutes in background), not a defect; after foreground + «Повторить» the link came up at 07:29:45Z.
- 2026-12-25 — Bluetooth reset at 07:30:12Z within the 10-minute background window (primary background, Yandex foreground): primary `lost reason=link_error` 07:30:14.646Z, `closed` 07:30:14.693Z, `connecting` 07:30:18.098Z, `live` 07:30:49.000Z; companion `connecting` from 07:30:19.714Z, `live` 07:30:50.757Z; frames resumed 07:30:51Z; pids alive, no FATAL/DeadSystem in logcat; after recovery the widget showed the current track; no manual «Подключиться» was required.
- 2026-12-25 — HITL verification **PASS** for the recorded run. Caveat: the exact original silent freeze did not reproduce; the Bluetooth-stack failure path, background auto-restore inside the AD-10 window and the JVM tests were verified. This supersedes the 2026-12-24 NOT RUN note; E01 epic and closed artifacts were not edited.

## Plan Change Log

## Review Triage Log

Inline quick-lens self-review on 2026-12-24 (delegation depth 1 has no reviewer subagents; user authorized a good-faith self-review instead; `lenses_ran: ["quick"]`). Scope: the full diff since `26defbd` plus the new files and this plan. Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. No patch or deferral.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| — | none | — | — | — |

## Review

Inline quick-lens self-review on 2026-12-24 against the diff including untracked files. Checked: (1) timeout returns a value and does not leave the sender cancelled; (2) companion watchdog cannot fire on a link without a frame, an ended ride or a missed `END` reconnect; (3) cancellation is rethrown in both writer catches; (4) new companion-only file is declared in `AppCopyParity`; (5) no protocol, SCHEMA-v2, version, manifest or ticket-file edits. No unmet requirement, invariant or acceptance criterion found. Residual limits are recorded below: real Bluetooth-stack behavior and the 10–15-minute two-phone HITL were not exercised, and queued outbound frames are not flushed on loss (existing reconnect race).

## Design Notes

- Primary bound: wrapping the whole `transport.send` wait in `GatedSender` keeps the seam (send returns Accepted when queued, not delivered) and catches a writer stuck inside `notifyCharacteristicChanged`; after the 16-slot outgoing queue fills, the next send times out. 5 s is longer than any healthy queue handoff and shorter than the 8 s needed to fill the queue at 2 frames/s. The outcome is a value, not an exception.
- Companion watchdog: only frames reset the clock; the timer runs only while the link is `Live`, a ride session is `Live` and the ride is not ended. This avoids reconnecting during a quiet ended ride. `LINK_ERROR` reuses the existing journal vocabulary; no new reason.
- Writer exception handling catches non-cancellation `RuntimeException`/stack failures from `notifyCharacteristicChanged`, records lost and returns; the blocked binder call cannot be cancelled, but the app no longer crashes and the graph can re-advertise once the stack answers. Teardown calls are best-effort for the same reason.
- Residual: frames already queued in the graph outbound channel are not flushed on loss (existing reconnect race); no protocol or queue semantics change in this fix. The real BLE lock/drop behaviour cannot be reproduced on the JVM; the primary regression uses the transport seam, companion uses a virtual clock.

## Verification

**Commands:**
- `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.pairing.GatedSenderTest"` — PASS, 6 tests, 0 failures.
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.link.FrameFlowWatchdogTest"` — PASS, 6 tests, 0 failures.
- `.\gradlew.bat test` — PASS after the final edit: primary 309, companion 670, protocol 85 = 1064 tests, 0 failures/errors/skipped.
- `.\gradlew.bat assembleDebug` — PASS; both debug APKs built.
- `.\gradlew.bat lint` — PASS; no lint failures.
- `.\gradlew.bat check` — PASS; includes tests and `checkAppCopyParity`.
- Baseline proof (detached worktree at `26defbd...`, only the new test file): `:primary:testDebugUnitTest --tests "com.velocompanion.primary.pairing.GatedSenderTest"` — 6 tests, 1 failed (`a transport that never accepts does not hold the sender forever`, AssertionError). The fixed tree passes the same test.

**Manual checks:**
- 2026-12-24 diagnostics were read-only: `adb logcat -d` and `adb exec-out run-as ... cat files/journal/...` on both phones; no APK installed, no clear data, no bond/pair or Bluetooth state changed, no music account touched. The authoritative evidence is the primary crash stack and the two journals' timeline (Implementation Notes).
- Two-phone 10–15-minute live ride (HITL): **PASS, 2026-12-25.** Link `live` from 07:11:42Z; 10 minutes sampled (07:16:36–07:26:15Z), `draw` every second, pids stable, widget updated after 4× `MEDIA_NEXT`, link >15 minutes live before reset; see Implementation Notes for full facts. Caveat: the exact original silent freeze did not reproduce naturally; the Bluetooth-stack failure and auto-recovery path were verified instead.
- Extra high-risk check (cold restart, 15-minute ride, notification + call, and background auto-restore after a Bluetooth reset): **PARTIAL / recorded as run.** Background auto-restore after a Bluetooth reset inside the 10-minute AD-10 window passed at 07:30:12Z with no manual «Подключиться»; after >10 minutes background the missing auto-advertise was the expected AD-10 rule and foreground + «Повторить» restored the link. A separate 15-minute cold-restart sample with notification + call was not run and is not claimed.
