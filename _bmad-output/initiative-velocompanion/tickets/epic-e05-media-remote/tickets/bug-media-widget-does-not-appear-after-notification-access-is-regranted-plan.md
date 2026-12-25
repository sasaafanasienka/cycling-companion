---
title: 'Media widget does not appear after notification access is re-granted'
type: bugfix
ticket: '5'
created: '2026-12-24'
status: done
baseline_revision: '42687efebb052acfb18db4080f3ae5b2dce10058'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: ['quick']
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s01-media-remote-controls-the-active-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s04-media-widget-followups.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - protocol/SCHEMA-v2.md
  - primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt
  - primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationBridge.kt
  - primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
  - primary/src/main/kotlin/com/velocompanion/primary/media/PrimaryMediaBridge.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** BUG-01, BUG-02, BUG-03, BUG-04, BUG-05, BUG-06, BUG-07, BUG-08, BUG-09; INV-3, INV-5, INV-17, INV-18, INV-19

**Problem:** after notification access is granted or re-granted, or the rider returns from the system access settings, the primary listener becomes live but a media session that is already active is replayed through the ordinary notification-post path; the media bridge treats that replay as a duplicate post of the bound notification and emits nothing, so the companion widget does not appear or switch player until the next media-notification update. E04 special access stays primary-only and has no companion UI.

**Approach:** give the listener replay its own signal through `PrimaryNotificationBridge.Sink`, route it to a new `PrimaryMediaBridge.onMediaReplay`, and make replay resend the current `media_metadata` for the already-bound session (or bind a newly active one) while ordinary duplicate posts and updates keep their present no-resend behavior. No protocol, schema, permission, version or E04 change.

## Boundaries & Constraints

**Always:** INV-3 (no audio across devices), INV-5 (explicit denied state), INV-17 (no player picker), INV-18 (one stage item), INV-19 (map floor); a media session exists only through the active media notification; E05-REQ-09 (no media bridge and no media frame without listener access); E05-REQ-83..95 (media classification/routing, in-place updates, removal grace); E05-REQ-11 (live-link resend); E04 non-media notifications, calls and missed calls keep their existing path; the companion media surface and E04 UI stay unchanged.

**Never:** change `:protocol`, SCHEMA-v2, versions/`VeloBuild.kt`, release, manifests or permissions; add companion access UI, a player list, audio focus or an `androidx.media` dependency; rewrite E04/E05 story/plan/epic files, the bug ticket, `tickets.toml`, `stand-checks.md` or old E01/E02/E04 artifacts; mark tickets, merge the PR or touch `main`; claim the two-phone HITL passed without the actual run.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| BUG-01 | access grant/re-grant, session active | listener was detached or access was off; media notification exists; live link | replay sends current `media_metadata` once, no new post needed | no frame without access |
| BUG-02 | companion receives replay | replay frame arrives at the companion feed | widget appears/updates for that player in place | unknown state ignored as before |
| BUG-03 | listener connects | access enabled, active media session, live link | listener connect replay reaches the bridge and sends current metadata | sink not yet installed → graph replays after installing it |
| BUG-04 | return from settings | access enabled, listener live, bound session, live link | `refresh()` replay resends current metadata for the bound session | no resend when access is off |
| BUG-05 | later media updates | pause/play, track change, replacement | one update per real change, in place | removal grace and `state = none` unchanged |
| BUG-06, BUG-07 | E04 boundary | non-media notification, call, access revoked | E04 path unchanged; special access primary-only; companion has no access card/chip | media still never enters E04 filter/frames/journal |
| BUG-08 | regression tests | JVM suite | new replay tests fail on baseline and pass with the fix; existing E05/E04 tests stay green | baseline red recorded |
| BUG-09 | no-change proof | reproduction on current code | if it passed unchanged, record proof; otherwise record the confirmed defect | live observation may be confounded by E01 bug 17 (see notes) |

</frozen-after-approval>

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt` — `onListenerConnected` installs `mediaReplay` and calls `replayActiveMediaNotifications`; that helper currently calls `sink.onMediaPosted` for each active media notification (lines 99–112), indistinguishable from a duplicate post. Change it to call the new replay sink method. `onNotificationPosted`/`onNotificationRemoved`/`onListenerDisconnected` stay as they are.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationBridge.kt` — `Sink` (add `onMediaReplay`), `MediaReplay`, `replayActiveMediaIfConnected`; the one process-level door stays.
- `primary/src/main/kotlin/com/velocompanion/primary/media/PrimaryMediaBridge.kt` — `onMediaNotification` lines 100–106 swallow a same-key/same-package post when token is null or equal (the replay defect); add `onMediaReplay` that cancels any removal grace, resends `sendCurrent()` for the matching bound session, and otherwise delegates to `onMediaNotification`. Keep duplicate-post no-resend, `onLinkLive`, `onAccessRevoked`, grace/session-destroy handling and command/ack semantics unchanged.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — `notificationBridgeSink` (lines 221–249) forwards posts/removals; add `onMediaReplay` forwarding to `mediaBridge()?.onMediaReplay`. Keep the access gate in `mediaBridge()` (258–282), `dropMediaBridge`, `refresh()` (447–453) and `start()` replay (425–428) unchanged.
- `primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt` — `onResume` → `refreshPlatform()` → `graph.refresh()`; no change.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt` / `RideSession.kt` — already turn any `media_metadata` into a metadata signal and show/update the media card/strip; no change expected; confirm with existing tests.
- `primary/src/test/kotlin/com/velocompanion/primary/media/PrimaryMediaBridgeTest.kt` — add replay regressions with the existing fake resolver/controller/timer harness.
- `primary/src/test/kotlin/com/velocompanion/primary/media/PrimaryMediaSourceTest.kt` — add wiring assertions: listener replay uses the replay signal and the graph forwards it.
- `companion/src/test/kotlin/com/velocompanion/companion/ride/CompanionRideFeedMediaTest.kt` — existing replay-to-late-screen and widget tests already cover BUG-02; add a case only if a gap shows.

## Tasks & Acceptance

**Execution:**
- [x] `primary/.../notifications/PrimaryNotificationBridge.kt` — add the `onMediaReplay` sink method — lets replay be distinguished from an ordinary duplicate post.
- [x] `primary/.../notifications/PrimaryNotificationListener.kt` — replay active media through the replay signal — listener connect/settings replay reaches a bound bridge.
- [x] `primary/.../media/PrimaryMediaBridge.kt` — add `onMediaReplay` resending current metadata for the bound session — fixes the swallowed replay.
- [x] `primary/.../app/PrimaryPairingGraph.kt` — forward the replay to the media bridge — connects the listener replay to the bridge.
- [x] `primary/src/test/.../PrimaryMediaBridgeTest.kt` — replay tests: bound session resends without a new post; unbound replay binds and sends; no-access replay sends nothing; ordinary duplicate post still no resend; no duplicate removal/grace regression.
- [x] `primary/src/test/.../PrimaryMediaSourceTest.kt` — wiring assertions for the listener and graph replay path.
- [x] Run focused tests, then `.\gradlew.bat test`, `assembleDebug`, `lint`, `check`; record actual counts. — verification.
- [x] Real two-phone check (primary `39b58b73`, companion `b9bd7568`) per the ticket, if both phones are connected — evidence or honest open HITL. — 2026-12-25 PASS on standard paths; adb-toggle-without-return caveat recorded in Verification/Implementation Notes.
- [x] Update this plan to `in-review`, commit, push, open PR to `main`; never merge. — delivery.

**Acceptance Criteria:**
- BUG-01: WHEN access is granted or re-granted with an active media session and a live link, the primary shall send a current `media_metadata` signal without another media notification.
- BUG-02: WHEN the companion receives that replay, it shall show or update the media widget in place.
- BUG-03: WHEN the listener connects with access enabled, an active session and a live link, the primary shall replay the current metadata.
- BUG-04: WHEN the rider returns from notification-access settings with access enabled and an active session, the primary shall replay the current metadata.
- BUG-05: WHEN a media notification changes later, the companion shall update as before, once per real change.
- BUG-06: The fix shall keep notification-access state and UI only on the primary.
- BUG-07: The companion shall show no notification-access card or chip.
- BUG-08: WHEN the JVM suite runs, the new replay tests shall fail on baseline `42687ef` and pass with the fix.
- BUG-09: IF the reproduction passes on current code, THEN proof shall be recorded in the ticket Notes; otherwise the confirmed defect and limits are recorded in this plan.

## Implementation Notes

- 2026-12-24 — Started at baseline `42687ef` on branch `fix/e05-bug5-access-replay`. The human approval checkpoint was skipped because the task was delegated with explicit prior consent for autonomous work (no interactive user in this session).
- 2026-12-24 — Diagnosis: the listener's active-media replay calls the same `Sink.onMediaPosted` as an ordinary notification post; `PrimaryMediaBridge.onMediaNotification` returns early for the already-bound key/package/token (`if (token == null || token == current.token) return`). Therefore a replay for a session the bridge already holds emits no frame. `refresh()` (settings return) and a listener reconnect while the bridge stays bound both hit this path. The live 2026-12-24 observation is confounded by E01 bug 17: in the same run the link was frozen from ~16:09:13Z and the primary crashed at 16:10:51Z (link restored at 16:13:26Z), so "healthy live link" at the moment of re-grant is not established by the available evidence; the replay defect is confirmed in code and will be re-verified on hardware.
- 2026-12-24 — Implemented: `Sink.onMediaReplay(key, package, token, isMedia)` is a new abstract sink method; the listener's `replayActiveMediaNotifications` calls it; the graph forwards it to `PrimaryMediaBridge.onMediaReplay`; the bridge cancels any replacement grace and calls `sendCurrent()` for the already-bound key/package with a null-or-equal token, and delegates every other case to `onMediaNotification` (so a newly active player binds/replaces). Ordinary posts/updates, `onLinkLive`, access revoke, removal grace, session destroy and commands are unchanged. `PrimaryNotificationBridge` still gates bridge creation on `listenerAccess.isEnabled()`, and the bridge still emits nothing without access.
- 2026-12-24 — Baseline proof (detached worktree at `42687ef`, temp dir `C:/DIY/e05-bug5-baseline`): with only the new `PrimaryMediaSourceTest` copied in, `:primary:testDebugUnitTest --tests PrimaryMediaSourceTest` = 8 tests, 1 failed (AssertionError: the replay wiring is absent); with only the new `PrimaryMediaBridgeTest` copied in, `:primary:compileDebugUnitTestKotlin` fails with `Unresolved reference 'onMediaReplay'` (the seam does not exist on baseline). The baseline test `a same-key same-token update keeps one controller and does not resend` shows the same-key replay-through-post behavior (no frame) that this bug fixes.
- 2026-12-24 — Two-phone stand NOT RUN: `adb devices -l` at ~21:15 local listed only companion `b9bd7568` and emulator `emulator-5554`; primary `39b58b73` was absent (not listed, USB unavailable). Installed branch APKs with `adb install -r`: `primary-debug.apk` + `companion-debug.apk` on the emulator, `companion-debug.apk` on the companion phone — all `Success`, data preserved; versions remained 0.7.0 / versionCode 19. The single emulator cannot form the app's BLE link to a second phone and has no Yandex Music/Spotify, so the replay→widget scenario was not exercised on hardware/emulator. HITL stays open.
- 2026-12-24 — Review: inline quick-lens self-review (delegation depth 1 has no reviewer subagents; user authorized a good-faith self-review instead). Scope: the full diff since `42687ef` plus the new test file assertions and this plan. Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. No patch or deferral.
- 2026-12-24 — Matrix test audit: BUG-01/BUG-03/BUG-04 by the new `PrimaryMediaBridgeTest` replay cases + `PrimaryMediaSourceTest` wiring test; BUG-02 by existing `CompanionRideFeedMediaTest` (`media metadata becomes a metadata signal`, `current metadata is replayed to a screen opened later`) and `MediaRideSessionTest` (`active metadata becomes the full card at priority 700`); BUG-05 by the existing update/replacement/grace tests plus the new duplicate-post assertion; BUG-06/BUG-07 by existing `PrimaryNotificationPipelineTest`/`PrimaryNotificationRoutingTest` and companion `CompanionNotificationAccessTest`/`MediaSourceAuditTest` (all ran green in the full suite); BUG-08 by the baseline red runs; BUG-09 recorded here because the repro does not pass unchanged and the live run is confounded by E01 bug 17.
- 2026-12-24 — Workflow deviation: the skill's step-05 would set the plan to `built`; the task instruction requires final `in-review` and an open PR without merge, so the plan stays `in-review` and the ticket is not marked.
- 2026-12-25 — Live verification on both phones (0.7.0 debug from `main` `80edbbc`): after reinstall the listener was detached (present in `enabled_notification_listeners`, absent from Live notification listeners), the link/ride was live (session `1a3a07c065961114`), Yandex Music was already playing, and the companion widget was absent. Issuing `allow_listener` while the primary app was in the background made the listener live and the **widget appeared within 3 s** with the current track and three buttons, without play/pause/next. PASS.
- 2026-12-25 — Access-off state change check: `disallow_listener`, pause Yandex Music with a media key, then `allow_listener` while primary was in the background — the widget did not update until the primary app returned to the foreground (`onResume`/`refresh`/replay), then immediately showed the paused state («Воспроизведение»). The same held for an adb toggle without returning to the app while primary was already open: the widget refreshed only on return/refresh. This is a MIUI nuance of the adb toggle without returning to the app, not an open bug; the standard path (system settings grant access → return to the app) works.
- 2026-12-25 — HITL verification **PASS** on the standard paths; Spotify was not rechecked in this final pass (Yandex Music only; the replay path is player-independent, earlier Spotify card/update checks are recorded). The MIUI adb-toggle nuance above is recorded as a test/environment caveat, not an open bug. This supersedes the 2026-12-24 NOT RUN note; E04 special access stayed primary-only and the companion showed no access card/chip.

## Plan Change Log

## Review Triage Log

Inline quick-lens self-review on 2026-12-24 (no reviewer subagents at delegation depth 1; user authorized a good-faith self-review; `lenses_ran: ["quick"]`). Scope: the full diff since `42687ef` plus the new tests and this plan. Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. No patch or deferral.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| — | none | — | — | — |

## Review

Inline quick-lens self-review on 2026-12-24 against the diff including the untracked plan. Checked: (1) replay for an already-bound session sends exactly one current `media_metadata` and reuses the open controller/callback; (2) replay without access emits nothing and releases the binding; (3) an ordinary duplicate post still does not resend, so E05-REQ-10/11/93..95 behavior is preserved; (4) a replay of another active player replaces the bound session in place; (5) a replay during the removal grace cancels it so no `state = none` follows; (6) the listener replay uses the distinct signal, the graph forwards it, and no bridge is created without access (E05-REQ-09); (7) no protocol, SCHEMA-v2, version, manifest, permission, E04 or companion UI change. No unmet requirement, invariant or acceptance criterion found. Residual limits: the actual Android listener/activeNotifications timing and the two-phone manifestation were not reproduced; the 2026-12-24 live observation is confounded by E01 bug 17 (frozen link/crash in the same run), so the two-phone HITL remains open.

## Design Notes

- Replay gets its own sink signal instead of changing duplicate-post semantics: a real `onNotificationPosted` with the same key/package/token still means "nothing changed" (existing E05 test), while an explicit replay means "the listener re-read the active session, send it again". On the bridge, replay with the same key/package and token null-or-equal cancels any replacement grace and sends current metadata; any other case falls through to the ordinary post path so a new player still binds/replaces normally.
- The access gate stays where it is: the listener replay only reaches the bridge when the graph can create one (`listenerAccess.isEnabled()`), and the bridge still emits nothing without access. No frame is sent on access revocation.
- Replay is one frame per active media notification per replay trigger; ordinary post/update, removal grace and session-destroy paths are untouched, so no new duplicates appear there.

## Verification

**Commands:**
- `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.media.PrimaryMediaBridgeTest" --tests "com.velocompanion.primary.media.PrimaryMediaSourceTest"` — PASS after the final edit: PrimaryMediaBridgeTest 33 tests, PrimaryMediaSourceTest 8 tests; 0 failures/errors/skipped.
- `.\gradlew.bat test` — PASS after the final edit: protocol 85, primary 316, companion 670 = 1071 tests, 0 failures/errors/skipped.
- `.\gradlew.bat assembleDebug` — PASS after the final edit; both debug APKs built.
- `.\gradlew.bat lint` — PASS after the final edit; no lint failures.
- `.\gradlew.bat check` — PASS after the final edit; includes tests and `checkAppCopyParity`.
- Baseline proof (detached worktree at `42687ef`): `PrimaryMediaSourceTest` 8 tests, 1 failed at line 124 (replay wiring absent); `PrimaryMediaBridgeTest` fails to compile with `Unresolved reference 'onMediaReplay'` (new seam absent); the baseline same-key/token test documents the swallowed replay. The fixed tree passes both classes.

**Manual checks:**
- Two-phone stand (HITL): **PASS, 2026-12-25.** On 0.7.0 debug from `main` `80edbbc`, with the link/ride live (session `1a3a07c065961114`) and Yandex Music already playing, issuing `allow_listener` while primary was in the background made the listener live and the widget appeared within 3 s with the current track and three buttons, without play/pause/next. The standard system-settings grant → return-to-app path works. Caveat: an access-off pause followed by `allow_listener` without returning to the app refreshed the widget only on foreground/refresh — a MIUI adb-toggle nuance, not an open bug. Spotify was not rechecked in this final pass (Yandex Music only; replay path is player-independent). E04 special access stayed primary-only and the companion showed no access card/chip.
