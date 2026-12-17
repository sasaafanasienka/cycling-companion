---
title: 'Ride telemetry and time_sync freeze while the link is live'
type: bugfix
ticket: '15'
created: '2026-12-17'
status: done
baseline_revision: '042d4cb1709f76534d2bf1fcaa9ee54e550e5fbf'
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
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - docs/journal-format-v1.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/stability-checkpoints.txt
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/final-state.txt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** BUG-01, BUG-02, BUG-03, BUG-04, BUG-05, BUG-06, BUG-07; INV-5, INV-8, INV-9, INV-12, INV-20

**Problem:** after a clean pair on 0.6.0 the link stays `live` and notifications still travel, but primary stops sending `telemetry` (`draw`) after 151 s and stops answering `time_sync` after about 182 s. The likely cause is an app-side lock inversion: a `RideStreamer` tick holds its `synchronized(lock)` while calling `send` → `PrimaryPairingGraph.onStreamFrame` → `RideSessionController.isStreamingOn`, while `RideSessionController.sync`/`end` hold the controller lock and call `RideStreamer.isActive`/`duplicateNow`/`end` (the streamer lock).

**Approach:** make `RideStreamer` build telemetry/position/`ride_control(end)` frames under its lock into a FIFO outbox and perform every `send` only after releasing that lock, drained by one thread at a time. The controller lock stays outer to the streamer lock; the streamer never calls external code (and never needs the controller lock) while holding its lock. Keep the 1 Hz cadence, immediate duplicate with `gapBefore`, `ride_session` ordering, End ride ordering, journal and protocol behavior unchanged.

## Boundaries & Constraints

**Always:** `telemetry`/`position` are 20 bytes, never fragmented, one pair per tick; the reconnect duplicate is emitted immediately by `duplicateNow` with `gapBefore=true`; `ride_session` is queued by the controller before the first telemetry and before the duplicate; `end` queues `ride_control(end)` before stopping, and no stream frame follows; journal format and events stay byte-for-byte the same; `:protocol` is untouched; no new dependencies; JVM tests deterministic and fast.

**Never:** fix bug 16 (RPA/auto-connect) or change pairing/identity/transport logic; change `:protocol` frames, queue priorities, app UI behavior, journal format, versions or release metadata; call `send` under the streamer lock; mark this ticket or E01 done; edit the bug file, `tickets.toml` or the epic file.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| BUG-03 | tick and sync concurrent | streamer active; tick inside `send` on thread A, `RideSessionController.sync` on thread B | both finish within the test timeout; no thread is BLOCKED on the other's lock | test fails with a timeout message if either thread hangs |
| BUG-06 | old code vs fixed code | same two-thread scenario | old `RideStreamer` deadlocks and the test fails; fixed streamer completes | deadlock bounded by an explicit deadline, not an unbounded join |
| BUG-01, BUG-02 | cadence and reconnect | virtual clock, 3 s live session; duplicate at +500 ms | one telemetry+position per second; duplicate pair sent immediately with `gapBefore=true` | no session — no frames |
| BUG-01 | `ride_session` ordering | new session or reconnect, v2.1 peer | `ride_session` precedes the first telemetry and the reconnect duplicate | refused announcement stays pending and retries |
| BUG-02 | End ride | `end(notifyPeer=true)` from active stream | `ride_control(end)` queued before the stream stops; no telemetry/position follows | ended ride does not restart by itself |
| BUG-04, BUG-05 | notification/tel and stale/lost | link live vs genuinely lost | notification path and graph gating untouched; no state is faked | no behavior change outside the streamer |
| INV-5, INV-8, INV-9, INV-12, INV-20 | error and safety states | missing permission or lost link | existing explicit denied/lost behavior and one-bond identity remain untouched | no new blocking dialog or second pairing path |

</frozen-after-approval>

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/session/RideStreamer.kt` — the only class to change: `lock`, `active`, `job`, `start`, `duplicateNow`, `end`, `emitLocked`. Lines 65, 70, 88, 101, 146–147 currently call `send` while holding `lock`; the tick also holds `lock` across `send`. Build frames under `lock`, append them to a FIFO outbox, and drain with `send` outside the lock.
- `primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt` — lock order reference, no change planned: `@Synchronized sync` (line 98), `isStreamingOn` (line 79), `end` (line 151) hold the controller monitor while calling `streamer.isActive`/`start`/`duplicateNow`/`end`; `announcer.flush()` queues `ride_session` before calling the streamer. Keep controller → streamer as the only cross-lock order.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — `onStreamFrame` (478–490) still gates every stream frame with `rideSession.isStreamingOn(link)`; `syncRideSession` (503–518) is the production caller of `RideSessionController.sync`. Do not change pairing, gating or identity code here.
- `primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionAnnouncer.kt` — unchanged; its `flush()` enqueues `ride_session` before the first telemetry/duplicate (covered by existing tests).
- `primary/src/test/kotlin/com/velocompanion/primary/session/RideStreamerTest.kt` — existing cadence, duplicate, end and 20-byte/fragmentation tests to keep green; a focused no-send-under-lock test may be added here.
- `primary/src/test/kotlin/com/velocompanion/primary/session/RideSessionControllerTest.kt` — existing session lifecycle and loopback ordering tests; the new deterministic two-thread regression fits here beside the controller tests (or in a sibling test file).
- `primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalLoopbackTest.kt` — journal golden/lifecycle proof; must stay green.
- `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/` — sanitized stand evidence: telemetry last `draw` 14:37:02.404Z (151 s after `live`), last `time_sync` 14:37:33.183Z (~182 s), notifications still shown, GATT/services alive, 0 EATT/GATT errors.

## Tasks & Acceptance

**Execution:**
- [x] `primary/src/main/kotlin/com/velocompanion/primary/session/RideStreamer.kt` — replace the under-lock `send` calls with build-under-lock + FIFO outbox + single-drainer `send` outside the lock, for `start`, tick, `duplicateNow` and `end`; keep the public API and frame-building logic unchanged.
- [x] `primary/src/test/kotlin/com/velocompanion/primary/session/RideStreamLockDeadlockTest.kt` — add a deterministic two-thread test: thread A inside a stream send that calls `controller.isStreamingOn(link)`, thread B in `controller.sync` on a new link; assert both complete within a short deadline; prove it fails on the baseline commit.
- [x] `primary/src/test/kotlin/com/velocompanion/primary/session/RideStreamerTest.kt` — existing cadence/duplicate/end tests kept green; the new controller-level regression covers the no-send-under-lock property, so no additional streamer test was needed.
- [x] Run the focused JVM tests, then `.\gradlew.bat test`, `assembleDebug`, `lint`, `check`, `assembleRelease`; record results in Implementation Notes and Verification.
- [x] Update this plan to `in-review` after review; commit, push the branch and open a PR to `main` (never merge, never push `main`); leave the working tree clean.

**Acceptance Criteria:**
- BUG-03: WHEN a `telemetry`/`position` tick and a session sync run on different threads, the system shall complete both without either thread waiting for the other's lock indefinitely.
- BUG-06: WHEN the test suite runs on the baseline `RideStreamer`, the new regression test shall fail or time out; with the fix it shall pass deterministically and quickly.
- BUG-01/BUG-02: WHILE a session is live, the streamer shall keep emitting one telemetry+position pair per second, duplicate immediately after reconnect with `gapBefore=true`, and send no stream frame after `ride_control(end)`.
- BUG-01: WHEN a v2.1 session starts or reconnects, the controller shall queue `ride_session` before the first telemetry and before the duplicate.
- BUG-04/BUG-05: no notification, identity, stale/lost or journal behavior shall change.
- BUG-07: the two-phone probe shall be reported honestly; if the stand cannot run, the plan records that it was not run and does not claim success.

## Implementation Notes

- 2026-12-17 — Plan started at baseline `042d4cb1709f76534d2bf1fcaa9ee54e550e5fbf` on branch `fix/e01-bug15-stream-lock` (created from `main`). The only code under change is `RideStreamer` plus JVM tests; `:protocol`, journal, UI, pairing and bug 16 remain untouched.
- 2026-12-17 — `RideStreamer` now builds each telemetry+position pair and the `ride_control(end)` frame under `lock` into a FIFO `ArrayDeque`, then calls `send` only after releasing the lock. A single thread (`draining`) drains the queue in build order; concurrent `start`/tick/`duplicateNow`/`end` calls append and return or let the active drainer deliver their frames. The public API, frame construction, the shared sequence counter, metrics, journal hooks and the controller's `isStreamingOn` gate are unchanged.
- 2026-12-17 — Lock order proof in code: the ticker holds `RideStreamer.lock` only while measuring/building; every `send` (which can reach `PrimaryPairingGraph.onStreamFrame` → `RideSessionController.isStreamingOn`) runs with the streamer lock released. The controller still holds its monitor while calling `isActive`/`start`/`duplicateNow`/`end`, so the only cross-lock direction is controller → streamer. The prior streamer → controller direction existed only inside `send` under the lock and is gone.
- 2026-12-17 — JVM regression `RideStreamLockDeadlockTest`: an armed real ticker is blocked inside a stream `send` (the callback calls `isStreamingOn` like the graph), a second thread runs `controller.sync` for a new link, then the send is released. Waits use explicit deadlines (1–2 s) and helper threads are daemons. On the fixed streamer the test passes. Verified against the baseline in a detached worktree at `042d4cb1709f76534d2bf1fcaa9ee54e550e5fbf`: the same test failed with `AssertionError: session sync did not finish: a telemetry send and sync deadlocked` (1 test failed, build 19 s), proving the old lock inversion and that the regression catches it. The temporary worktree was removed afterwards.
- 2026-12-17 — Verification on the fixed branch: `:primary:testDebugUnitTest` focused session/streamer/journal tests green; full `test` green (primary 251, companion 558, protocol 85 tests; 0 failures/skipped); `assembleDebug` green; `lint` green; `check` green; `assembleRelease` green. All through `gradlew.bat`.
- 2026-12-17 — Two-phone HITL stand: NOT RUN. The lead stopped all adb/stand actions before this builder issued any adb command. No APK was installed, no app was restarted, no Bluetooth/pair state was changed or queried, and no journal/logcat/checkpoint was pulled. Phones were left untouched by this session; their current state is unverified here. JVM tests are green; the stand result is not claimed as passed.
- 2026-12-17 — Note: the focused-test form `gradlew.bat test --tests ...` fails on this build (AGP 9 exposes `--tests` only on variant tasks); the working form is `:primary:testDebugUnitTest --tests ...`. The Verification section below was corrected to the working form.

## Design Notes

The streamer's lock remains the state lock for `active`/`job`/metrics and the lock under which a tick snapshot and its two frames are built. Sends are moved to a FIFO `ArrayDeque<Frame>`: one thread at a time (a `draining` flag under the same lock) takes the whole queue as a batch after releasing the lock and calls `send` for each frame. Build order is therefore send order, a telemetry/position pair cannot interleave with another emission, and no external code runs while `lock` is held. `start`/`duplicateNow`/`end` drain after releasing the lock; `end` queues the control frame before setting `active=false` and draining, so the ordering guarantee is kept. The controller's monitor is still held by a sync/end caller while it calls into the streamer and the streamer's drained `send` may acquire that same (reentrant on the sync thread) monitor via `isStreamingOn`; since the streamer lock is no longer held across `send`, the two-lock cycle that could deadlock is gone and the only remaining order is controller → streamer.

Residual race (not a requirement change but worth the stand watch): a tick `send` that was already in flight when `sync` switches to a new link may finish after the switch, so the ordinary tick pair can precede the reconnect duplicate on the wire. `ride_session` still precedes both (the controller flushes it before `duplicateNow`), and the duplicate still follows immediately in the same drain; on the baseline that same race was a deadlock rather than an ordering. The new test deliberately does not assert duplicate-before-in-flight-tick. This is the open ordering point for the two-phone check.

## Verification

**Commands:**
- `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.session.RideSessionControllerTest" --tests "com.velocompanion.primary.session.RideStreamerTest" --tests "com.velocompanion.primary.session.RideStreamLockDeadlockTest" --tests "com.velocompanion.primary.session.RideSessionAnnouncerTest" --tests "com.velocompanion.primary.journal.PrimaryJournalLoopbackTest"` — PASS on the branch; focused session/streamer/announcer/journal/regression tests green. (The root `test --tests` form is rejected by AGP 9; use the variant task.)
- `.\gradlew.bat test` — PASS; 894 JVM tests (primary 251, companion 558, protocol 85), 0 failures, 0 skipped. Covers 1 Hz, duplicate/gapBefore, ride_session ordering, End ride, journal golden lines and loopback.
- `.\gradlew.bat assembleDebug` — PASS; both debug APKs build.
- `.\gradlew.bat lint` — PASS; no lint failures.
- `.\gradlew.bat check` — PASS; unit tests plus guard/parity checks green.
- `.\gradlew.bat assembleRelease` — PASS; both release APKs build.
- Baseline proof (separate detached worktree at `042d4cb1709f76534d2bf1fcaa9ee54e550e5fbf`, only the new test added): `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.session.RideStreamLockDeadlockTest"` — FAILED as required with the deadlock assertion; the fixed tree PASSES the same test.

## Review

Inline quick-lens pass on 2026-12-17 against the staged diff including untracked files (delegation depth 1 has no reviewer subagents; `lenses_ran: ["quick"]`). Scope: the streamer outbox/drain change, the new regression test and this plan. No unmet requirement, invariant, OKR or legacy acceptance criterion was found. Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. The one ordering nuance (an in-flight tick may precede the reconnect duplicate) is documented under Design Notes as a residual race, not a requirement breach: `ride_session` still precedes both and the duplicate still follows in the same drain; the explicit user requirement is that the duplicate stays immediate and `ride_session` stays before the first telemetry/duplicate. The root `test --tests` command form in the plan was corrected to the working variant-task form.

## Review Triage Log

Inline quick-lens pass on 2026-12-17 (delegation depth 1, no reviewer subagents; lens run in this session against the diff with untracked files; `lenses_ran: ["quick"]`). Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. No patch or deferral was needed.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| — | none | — | — | — |

## Manual checks

- **Two-phone HITL stand (required by the ticket, `hitl: true`): NOT RUN.** The lead stopped all adb/stand actions before this builder issued any adb command. No APK was installed, no app was force-stopped/restarted, no Bluetooth or pairing state was changed or queried, and no journal/logcat/UI checkpoint was pulled. Phones were not touched by this session; their current state is unverified here. JVM does not substitute for the stand.
- **What must run when phones are allowed again:** install the fresh debug build with `adb install -r` (do not clear app data unless a clean pair needs it), bring both apps to `link_state=live` following `pair-fix/summary.md` if the RPA pair is stale (bug 16 is not fixed here), open «Экран поездки» on `companion`, and monitor at least 180–300 s. Success requires `draw` count/timestamps and `time_sync` replies to keep advancing, `link_state` not `lost`, GATT connections and both foreground services alive, notifications/calls still shown, and zero EATT/GATT errors. Save summary, timings, journals/logcat excerpts (no PII/serials) under `C:\DIY\cycling-companion-stand-evidence\bug15\`.
- **High-risk extra check from the ticket:** repeat a 3–5 minute live ride after restarting both apps without re-pairing, with one notification and one call; not run either.

## Stand evidence (2026-12-18)

- Fixes build 0.6.0 (versionCode 17, debug; PR #60/#61 merged into `main` at `e277c2d`) was installed with `adb install -r` on both phones: **Success**; data and pair preserved, no uninstall/`pm clear`. **Bug 15 PASS.**
- Fresh live session `b558418c08634661`, companion on `RideActivity`; 300 s monitoring 20:37:44Z–20:43:10Z: `draw` 24→337 (~61/min, ~1/s), `time_sync` 4→15 (~every 30 s), `link_state=live` throughout, GATT connections and both foreground services alive, **0** EATT/GATT errors. After the window the link stayed live >12 minutes (20:47:51Z draw=625/time_sync=25). The old stall at 151 s did not recur.
- Notifications: 4 shell notifications after `allow_listener` were delivered (primary `notification_posted` notifIds 1/3/5/7; companion `notification_shown` same ids) while `draw`/`time_sync` kept advancing. The mid-test notification check was blocked by the system unbinding `PrimaryNotificationListener` after `install -r` (special access stayed enabled; after re-issuing `allow_listener` Live listeners=11) — a separate system observation, not a bug 15/16 failure.
- Evidence: [summary](evidence/2026-12-18-bug15-16/summary.md), [checkpoints](evidence/2026-12-18-bug15-16/stability-checkpoints.txt), [notifications](evidence/2026-12-18-bug15-16/notification-evidence.txt), [GATT errors](evidence/2026-12-18-bug15-16/gatt-errors-evidence.txt), [install primary](evidence/2026-12-18-bug15-16/install-primary.log), [install companion](evidence/2026-12-18-bug15-16/install-companion.log).
- The earlier Manual checks note «NOT RUN» is superseded by this stand evidence for bug 15; the code map, Implementation Notes and Verification sections are unchanged.
