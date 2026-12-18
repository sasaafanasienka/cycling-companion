---
title: 'Media remote controls the active session'
type: feature
ticket: '1'
created: '2026-12-18'
status: in-review
baseline_revision: 'f43fbadaf1ac3f70a0048ce1c0a1d8254cc0c5be'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - protocol/SCHEMA-v2.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E05-REQ-01..49; INV-3, INV-5, INV-17, INV-18, INV-19; OKR-5

**Problem:** The handlebar has no media remote: the primary never binds the media session that owns the active media notification, never sends `media_metadata`, and does not apply the four transport commands with an `ack`; the companion has no media card, no player button state, and no command/pending handling.

**Approach:** On the primary, bind one framework media controller from the active media notification's `EXTRA_MEDIA_SESSION` token (same-package fallback only in `primary/media/SessionBinder.kt`), keep it open until session destruction or notification removal, send the existing `media_metadata` payload on bind/change/live link and `state=none` on end, and apply four transport commands with an `ack`. On the companion, consume `media_metadata` as a domain signal, drive the existing center-stage arbiter at priority 700 with a 328×196dp card, local no-active-player state, four commands with `commandId`, pending/`Применяется`/1.5 s handling, and the status-rail player button. No protocol, permission, dependency, audio, picker or access-UI change.

## Boundaries & Constraints

**Always:** INV-3 — no audio stream, audio focus or audio stack on `companion`; INV-5 — missing notification access is an explicit primary state from E04 and the ride screen stays reachable, with no accessory card/chip on `companion`; INV-17 — no session list or player picker anywhere, `getActiveSessions` only in `primary/media/SessionBinder.kt` as the same-package resolver and its result never enters UI, a frame or a saved list; INV-18 — one center-stage resident, the media card yields to call/notification, no strip or second surface; INV-19 — the existing 27% map clamp, puck and attribution remain; AD-5/ADR-008 — reuse `media_metadata` (0x12) and `media_command` (0x20), no new type, field, version, permission or `androidx.media`; AD-11 — `Build.VERSION` stays in `platform/`; only `gradlew.bat` builds; E01's command channel/queue and E02's stage/priorities are consumed, not rewritten; E04's listener access and filter seam are consumed; primary binding is gated by listener access and same-package match; no controller is held without an active media notification; one open controller at a time; `media_command` is applied only to the bound controller and is never resent after a rejected enqueue; `ack.ackedSeq` is the `commandId`.

**Never:** Do not start E05 s02 (8 s collapse, 56dp strip, strip expansion, player-button collapse/expand, pause form, notification/call restore-600 ms timing, strip metrics/stage A) or s03 (`tap`/`applied` journal, OKR-5 p95, G7, OKR-7 pilot). Do not change `:protocol` or `protocol/SCHEMA-v2.md`, versions, `VeloBuild.kt`, release state, manifests/permissions, `docs/journal-format-v1.md`, OKR scripts, `stand-checks.md`, E01/E02/E04 artifacts, E06/E03, the story/epic files or `tickets.toml`. Do not add telemetry, secrets, keys, player lists, access-denied UI on companion, audio focus/stream, or `androidx.media` even on primary without need. Do not mark the story/epic/ticket done.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E05-REQ-01..09 | Active media notification, second media app installed, metadata/state changes, live link, removal/destroy, listener access missing/revoked | Media notification with token / without token, same-package and foreign controllers, access flag true then false | Exactly one controller for the notification's package; token from `EXTRA_MEDIA_SESSION`; same-package resolver only when token absent; `media_metadata` sent on bind/change/live link and `state=none` on end; no bridge/frames without access; no list in UI/frames | Foreign package rejected/released; SecurityException or missing session → no bind; no stale controller after remove/destroy |
| E05-REQ-10..17 | Short and oversized player/title/artist, one truncated field, playing and paused state | Strings over 48/48/32 B and short strings; TRUNCATED frame | `media_metadata` carries state/player/title/artist; frame ≤136 B with 48/48/32 limits and code-point truncation; TRUNCATED adds `…` on the companion; companion shows all three lines | Payload rejects malformed UTF-8; no crash on overlong input |
| E05-REQ-18..24 | Empty title with active session; no session; player-button tap | `state=playing/paused`, empty title, then no session, then tap | «Неизвестный трек» with active buttons; no-player card only after tap for 3 s with disabled buttons; player button visible in rail; no permanent no-player card | Button taps while disabled/without session send nothing |
| E05-REQ-25..40 | Each of four taps, pending/ack/non-ok/timeout/rejected queue, dependency and API scan | Active card, command tap, ack ok/non-ok, no ack for 1.5 s, rejected outbound enqueue | One `media_command` with wire value and `commandId`; one pending command; tapped button blocked with «Применяется» until ack or 1.5 s; non-ok ack/timeout unblock without resend; rejected enqueue not retried; only four commands; no audio/`androidx.media`/picker on companion | Unknown command/non-ok ack/no session/transport failure → no playback change; no second send |
| E05-REQ-41..49 | Full card over map, higher-priority call/notification, session end, geometry | Media active; notification/call arrives; `state=none` | Card at priority 700 in the existing center stage, 328×196dp, three 64dp buttons with 12dp gaps, haptic on press; overlap ≤27%, puck/attribution visible; call/notification preempts; `state=none` hides the card | Higher-priority resident wins and media content is not painted as a second item |

</frozen-after-approval>

## Story coverage

- Covers: `E05-REQ-01`, `E05-REQ-02`, `E05-REQ-03`, `E05-REQ-04`, `E05-REQ-05`, `E05-REQ-06`, `E05-REQ-07`, `E05-REQ-08`, `E05-REQ-09`, `E05-REQ-10`, `E05-REQ-11`, `E05-REQ-12`, `E05-REQ-13`, `E05-REQ-14`, `E05-REQ-15`, `E05-REQ-16`, `E05-REQ-17`, `E05-REQ-18`, `E05-REQ-19`, `E05-REQ-20`, `E05-REQ-21`, `E05-REQ-22`, `E05-REQ-23`, `E05-REQ-24`, `E05-REQ-25`, `E05-REQ-26`, `E05-REQ-27`, `E05-REQ-28`, `E05-REQ-29`, `E05-REQ-30`, `E05-REQ-31`, `E05-REQ-32`, `E05-REQ-33`, `E05-REQ-34`, `E05-REQ-35`, `E05-REQ-36`, `E05-REQ-37`, `E05-REQ-38`, `E05-REQ-39`, `E05-REQ-40`, `E05-REQ-41`, `E05-REQ-42`, `E05-REQ-43`, `E05-REQ-44`, `E05-REQ-45`, `E05-REQ-46`, `E05-REQ-47`, `E05-REQ-48`, `E05-REQ-49`.
- Invariants: `INV-3`, `INV-5`, `INV-17`, `INV-18`, `INV-19`.
- OKRs: `OKR-5` (commands and `ack`; measurement/journal/G7 in s03).

## Code Map

- `primary/.../notifications/PrimaryNotificationListener.kt` — pass a media token, a media flag and removal to the existing process bridge; replay active media notifications on listener connect; keep E04 title/text/icon/call extraction intact.
- `primary/.../notifications/PrimaryNotificationBridge.kt` — additive default no-op media sink methods and a connected-listener media replay hook.
- `primary/.../platform/NotificationListenerAccess.kt` — guarded `Notification.EXTRA_MEDIA_SESSION` token extraction and media-notification classification (API floor remains in `platform/`).
- `primary/.../platform/AndroidPlatform.kt` — add `AndroidAppLabel` (package → application label, fallback package name) for the `player` field.
- `primary/.../media/MediaSessionPorts.kt` (new) — pure controller/callback/transport/resolver ports and metadata facts; no Android imports.
- `primary/.../media/PrimaryMediaBridge.kt` (new) — pure one-controller binder, package match, access gate, own-package ignore, metadata frames on bind/change/live link, `state=none` on remove/destroy, four commands + `ack`; no `getActiveSessions`.
- `primary/.../media/SessionBinder.kt` (new) — Android framework controller wrapper and the sole `getActiveSessions` same-package resolver; no result exposure.
- `primary/.../app/PrimaryPairingGraph.kt` — lazily create the media bridge only with listener access, forward bridge sink calls, handle incoming `media_command`, send current metadata on a new ready live link, drop the bridge on access loss and stop.
- `companion/.../media/MediaModels.kt` (new) — `MediaPlayback`, `MediaRemoteCommand` (1..4), `MediaMetadata`, `MediaSignal`, `MediaCardUi`, copy and ellipsis rules; no Android.
- `companion/.../ride/RideFrameSource.kt` — additive default `media` flow and `sendMediaCommand` seam.
- `companion/.../ride/CompanionRideFeed.kt` — emit `media_metadata`/`ack` signals (with TRUNCATED flag) and route command frames through the link.
- `companion/.../ride/RideSession.kt` — consume media signals, request Media resident at 700 via the existing arbiter, 3 s no-player state, commandId/pending/ack/1.5 s timeout, queue rejection without resend, player-button tap, clear at ride end.
- `companion/.../ride/RideUiState.kt` — additive `media: MediaCardUi?` and `RideActions.onMediaCommand`.
- `companion/.../ride/ui/MediaCard.kt` (new) — 328×196dp card, three 64dp buttons with 12dp gaps, play/pause/prev/next glyphs, haptic, «Применяется», disabled states, test tags.
- `companion/.../ui/RideActivity.kt` — add the `ResidentKind.Media` branch to the existing `cardContent` hook; add the debug media option.
- `companion/.../app/RideGraph.kt` — wire `onPlayerClick`/`onMediaCommand` and the frame-source command sender.
- `companion/.../app/CompanionPairingGraph.kt` + `companion/.../pairing/PairingClient.kt` — install/clear the live media command sink; shared `nextSeq()` for the command frame.
- `companion/.../ui/theme/VeloTokens.kt` + `Theme.kt` and their primary mirrors — track typography, media card/button/gap dimensions, 1.5 s and 3 s timings; update both copies for parity.
- `companion/src/debug/.../DebugRideInitializer.kt` + `RideSourceProvider.kt` — `demo_media` debug-only scenarios (card, paused, unknown, none, long, preempt, pending) through real protocol payloads; no release code.
- Tests: primary `PrimaryMediaBridgeTest`, `PrimaryMediaSourceTest`; companion `MediaCardUiTest`, `MediaRideSessionTest`, `CompanionRideFeedMediaTest`, `MediaSourceAuditTest`, `MediaCardGeometryTest`; extend existing sources only where the additive seam requires it.
- Do not change: `:protocol/**`, `protocol/SCHEMA-v2.md`, manifests/permissions, `CenterStageArbiter`, `ResidentKind`, `CenterStageSlot`, `CardOverlap`, `MediaStripBand`, `NotificationQueue`, E04 filter/queue/card logic, journal/OKR code, versions, `VeloBuild.kt`, tickets/story/epic.

## Tasks & Acceptance

**Execution:**
- [x] `primary/.../platform/NotificationListenerAccess.kt`, `AndroidPlatform.kt`, `notifications/PrimaryNotificationListener.kt`, `PrimaryNotificationBridge.kt` — listener media extraction, access-gated bridge seam and active-media replay.
- [x] `primary/.../media/MediaSessionPorts.kt`, `PrimaryMediaBridge.kt`, `SessionBinder.kt` — pure binding/command/metadata bridge and the one Android resolver.
- [x] `primary/.../app/PrimaryPairingGraph.kt` — bridge lifecycle with access, outgoing metadata/ack frames, incoming `media_command`, live-link send.
- [x] `companion/.../media/MediaModels.kt` — display/truncation/no-player/pending models and the four command values.
- [x] `companion/.../ride/RideFrameSource.kt`, `CompanionRideFeed.kt`, `RideSession.kt`, `RideUiState.kt`, `ui/RideActivity.kt`, `app/RideGraph.kt`, `app/CompanionPairingGraph.kt`, `pairing/PairingClient.kt` — companion signal path, stage, timers, commands and wiring.
- [x] `companion/.../ride/ui/MediaCard.kt`, `StatusRailBand.kt` player tag, `ui/theme/VeloTokens.kt`, `Theme.kt` + primary mirrors — card geometry, glyphs, haptic and tokens.
- [x] `companion/src/debug/.../DebugRideInitializer.kt`, `RideSourceProvider.kt` — debug-only media scenarios and ack simulation.
- [x] Tests listed in the Code Map — every matrix row and E05-REQ-01..49 — JVM green.
- [x] Emulator Pixel_9 — install debug companion, capture card/paused/unknown/no-player/pending/preempt screenshots and card/map bounds; record evidence or leave the point open.

**Acceptance Criteria:**
- E05-REQ-01..09: WHEN an active media notification arrives, the primary shall bind one controller from `EXTRA_MEDIA_SESSION` only for the notification's package, fall back to the same-package resolver only without a token, send `media_metadata` on bind/change/live link and `state=none` on notification removal or session destruction, and send no media frames while listener access is missing or revoked; companion shall show no session list.
- E05-REQ-10..17: WHEN metadata or playback state changes, the primary shall send `media_metadata` with state 1/2/3, player/title/artist, 48/48/32-byte limits and `TRUNCATED`; the companion shall show the three fields and append «…» to a truncated field.
- E05-REQ-18..24: IF an active session has an empty title, THEN the companion shall show «Неизвестный трек» with active buttons; without a session, a player-button tap shall show «Нет активного плеера» for 3 s with disabled buttons and shall not show a card before the tap; the player button shall be visible in the rail.
- E05-REQ-25..40: WHEN the rider taps one of four commands, the companion shall send `media_command` with the protocol value and `commandId`, block it with «Применяется» until ack or 1.5 s, send no second command while pending, unblock on non-ok ack/timeout without resending, and not resend a rejected enqueue; the primary shall apply via transport controls and ack; only four commands exist; companion has no audio stack or `androidx.media`.
- E05-REQ-41..49: WHEN the media session is active, the companion shall show the full card in the center stage at priority 700 with 328×196dp, three 64dp buttons and 12dp gaps; it shall yield to call/notification, meet the 27% map floor with puck/attribution visible, provide haptic feedback, and hide the card on `state=none`.

## Implementation Notes

- Baseline `f43fbadaf1ac3f70a0048ce1c0a1d8254cc0c5be`; branch `feat/e05-s01-media-remote-controls-the-active-session`.
- Primary: `PrimaryMediaBridge` is the pure owner of the one bound controller (token/package validation, same-package fallback through the injected resolver, metadata frames on bind/change/live link, `state=none` on removal/destroy, four commands + `ack` with `ackedSeq = commandId`). `SessionBinder.kt` is the only main source with `getActiveSessions`; it filters to the notification package and returns at most one controller. The listener reads `EXTRA_MEDIA_SESSION` through `platform/` and replays already-active media notifications; the graph creates the bridge lazily only while listener access is enabled, drops it on access loss, handles incoming `media_command` through `PrimaryMediaBridge.handleIncomingCommand` (which answers a non-ok `ack` even when the bridge is absent), and sends current metadata on a new ready live link.
- Companion: `MediaModels` owns the four command values, the unknown-track/no-player/pending card model and the truncation ellipsis rule. `CompanionRideFeed` exposes current metadata as conflated state (so a ride screen opened while a session is already active receives it) plus one-shot acks; `RideSession` uses the existing Media resident at priority 700, the 3 s local no-player state, one pending command with 1.5 s timeout, and keeps `displayedMedia` through the resident's exit. The player button is always in the rail; s01 only opens the no-player card when there is no session. `MediaCard` is 328×196dp with three 64dp buttons, 12dp gaps, haptic on press and «Применяется» while pending. Theme tokens were added to both copies for `checkAppCopyParity`.
- Follow-up PR #65 fix (E05-REQ-33): `PrimaryMediaBridge.handleIncomingCommand` is the single dispatcher for an incoming valid `media_command`; with a bridge it delegates to `onCommand`, without one it emits a non-ok `ack` (`ackedSeq = commandId`) and no `media_metadata`. `onCommand` itself answers non-ok when listener access is missing. The graph passes `activeMediaBridge` and never calls `mediaBridge()` from this path, so no bridge is created without access. The old test asserting silence was replaced; new tests cover no bridge, no access and unknown-command-no-bridge.
- The companion uses the existing outbound `Channel`; `trySend` false is a rejected enqueue and the command is not queued again. The primary's existing `Channel` is likewise the frame sink; no queue or protocol code was rewritten. `PairingClient.nextSeq()` was added only to build the media command on the shared frame sequence counter.
- Debug-only `demo_media=card|paused|unknown|none|long|preempt|pending` scenarios live in `companion/src/debug`; the release build has no such factory. The debug command sink simulates the primary's ack (10 s delay in `pending` to hold the 1.5 s pending state for a screenshot).
- JVM verification: `.\gradlew.bat test` green — `:protocol` 85, `:primary` 288, `:companion` 621 tests, 0 failures/errors/skips. `.\gradlew.bat assembleDebug` green (both APKs); `.\gradlew.bat assembleRelease` green; `.\gradlew.bat lint` green; `.\gradlew.bat check` green, including `checkAppCopyParity` and `checkPlatformGuard`. `.\gradlew.bat :companion:dependencies` (6710 lines) has 0 matches for `androidx.media`.
- New JVM coverage: `PrimaryMediaBridgeTest` (fake resolver/controllers: token, package mismatch, fallback, one controller, change/live-link/removal/destroy, access, own package, limits/TRUNCATED, four commands/acks, unbound/unknown/refused, and the no-bridge/no-access non-ok ack paths), `PrimaryMediaSourceTest` (only SessionBinder calls `getActiveSessions`, listener/platform token path, access-gated bridge, graph's no-bridge command ack, no androidx.media/MediaBrowser), `MediaCardUiTest`, `CompanionRideFeedMediaTest` (including current-metadata replay), `MediaRideSessionTest` (priority 700, unknown, paused, no-player 3 s, pending/ack/timeout/rejection, notification/call preemption, state none), `MediaCardGeometryTest` (328×196dp, 64dp buttons, 12dp gaps, 27% clamp/map floor), `MediaSourceAuditTest` (no media-session/audio APIs, no access UI, card only through the ride hook).
- Emulator (Pixel_9, Android 17/API 37, 945×2185, density 420, serial emulator-5554): debug companion installed and scenarios captured through `CompanionRideFeed`/real payloads. Evidence in `screenshots/`: playing, paused, unknown track, truncated long, no-player, no-player-gone, pending, preempted-by-notification, restored, before/after state-none, plus UI dumps and `e05-s01-media-bounds.txt`. Outer card `stage-card` [42,1030][903,1545] = 861×515 px = 328.0×196.2dp; map band [0,1571][945,2185]; card bottom 1545 < map top 1571 → overlap 0 px (limit 165 px); puck [326,1805][620,2099] and attribution [672,2065][924,2102] are clear; buttons 168×168 px = 64dp with 32 px (12.19dp) gaps; player-toggle [498,116][624,226]. The no-player dump shows transport buttons `enabled="false"`. The `long` UI semantics shows the wire-limited strings plus the appended ellipsis.
- Open: emulator proves the companion card/states with a debug simulated primary; the real primary listener/media binding was not exercised with real third-party players. F-4, the three-player G7 stand, OKR-5 p95 and OKR-7 pilot remain s03. Haptic is implemented and source-audited, not measured on a device. s02 timers/strip/player-toggle form are intentionally absent.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full diff, the new tests and the emulator evidence manually). No intent_gap or bad_plan loopback was needed.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Metadata emitted before the ride screen subscribed was lost; opening the screen with an already-active paused session showed no card | medium | patch | `CompanionRideFeed` now keeps the current metadata in a conflated state merged with one-shot acks; `CompanionRideFeedMediaTest` proves the current metadata is replayed to a later collector. |
| Clearing `media_metadata` or the no-player timer dropped the card content immediately, so the 180ms exit painted the blank E02 stub instead of the card | low | patch | `RideSession` keeps `displayedMedia` while the Media resident is painted (including its exit) and clears it when the stage leaves Media. |
| The primary media source audit test initially matched the word `forEach` in the controller release path | false | rejected | Changed the audit to the resolver-specific `sessions.forEach` check; the resolver still exposes no list. |
| Follow-up PR #65 review: a valid `media_command` was silently ignored when no media bridge existed (no listener access or no media notification yet) or when the bridge had no access; the companion waited 1.5 s with no `ack` (E05-REQ-33) | high | patch | `PrimaryMediaBridge.handleIncomingCommand` now answers a non-ok `ack` with `ackedSeq = commandId` when `bridge` is null; `PrimaryPairingGraph.handleMediaCommand` passes `activeMediaBridge` and never calls `mediaBridge()`; `PrimaryMediaBridge.onCommand` answers non-ok when `!hasAccess()` without touching a player or sending `media_metadata`. New tests cover no bridge, no access and unknown-command-no-bridge; the old test asserting silence was replaced; `PrimaryMediaSourceTest` asserts the graph uses the no-bridge helper without creating a bridge. |

## Design Notes

- Primary binding is owned by one pure `PrimaryMediaBridge`; the Android `SessionBinder` only constructs a framework controller and implements the same-package resolver. The resolver is the only code path calling `getActiveSessions`, filters by the notification package, returns at most one controller and never stores or exposes a list.
- Access is a predicate on the bridge and a lazy graph factory: no bridge object while listener access is false; access loss releases the controller without emitting a media frame. Primary ignores its own package. A media notification update with the same key/token reuses the controller; a different media notification replaces it and the old key's later removal cannot clear the new binding.
- Metadata is sent on bind, on metadata/playback callbacks, and on a new ready live link. While a session is active, any playback state other than `STATE_PLAYING` is encoded as paused, so the companion keeps the card; `state=none` is reserved for session/notification end. `MediaMetadataPayload` retains the code-point truncation and TRUNCATED bit; the frame carries exactly one global bit, so the companion appends «…» to non-empty fields whose byte length is within three bytes of their field limit (the maximum a truncation can leave); this is the only deterministic attribution available from the frame.
- Primary commands map 1..4 to the four transport controls, reject unknown commands/no controller/failed transport with a non-ok `ack` (`ackedSeq = commandId`) and never touch an unbound player. A valid incoming command is answered non-ok even when no bridge exists (no listener access or no media notification yet) or the bridge has no access: E05-REQ-33 requires the ack in every unapplied case, while E05-REQ-09 forbids only `media_metadata` and creating the bridge. Companion keeps one pending command id, blocks all transport buttons while pending, never resends on ack/non-ok/timeout, and treats a rejected `sendMediaCommand` as final.
- Companion visibility is the existing Media resident at 700; content is local `MediaCardUi` derived from `media_metadata` (or the 3 s no-player local state). The card never coexists with another resident; `state=none` dismisses Media and clears a displaced copy. s02 timers, strip and player-toggle collapse/expand are deliberately absent; the player button only produces the s01 no-player state.
- `media_metadata` and `media_command` are existing v2.1 frames; no protocol, queue or stage code is rewritten. The graph's existing outbound channel is the queue; a false `trySend` is a rejection, not a retry instruction.

## Verification

**Commands (all through `gradlew.bat`):**
- `.\gradlew.bat test` — BUILD SUCCESSFUL; XML counts: `:protocol` 85, `:primary` 288, `:companion` 621 tests, 0 failures, 0 errors, 0 skipped.
- `.\gradlew.bat assembleDebug` — BUILD SUCCESSFUL; both debug APKs built.
- `.\gradlew.bat lint` — BUILD SUCCESSFUL (lintDebug green for both apps).
- `.\gradlew.bat check` — BUILD SUCCESSFUL, including `checkAppCopyParity` and `checkPlatformGuard`.
- `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL; both release APKs built (debug-only media scenarios absent from release).
- `.\gradlew.bat :companion:dependencies` — output 6710 lines, 0 matches for `androidx.media`.
- E05-REQ-33 contract check: `PrimaryMediaBridgeTest` covers a valid command with no bridge, without listener access, with no bound controller, with an unknown command and with a refused transport — each answers an `ack` with `ackedSeq = commandId` and a non-ok status, with no `media_metadata`; `PrimaryMediaSourceTest` proves the graph uses the no-bridge helper with `activeMediaBridge` and never calls `mediaBridge()` to answer a command.
- Emulator Pixel_9 (Android 17/API 37, 945×2185, density 420, serial emulator-5554): debug companion installed; evidence in `_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/screenshots/` — playing/paused/unknown/truncated/no-player/no-player-gone/pending/preempted/restored/before-state-none/after-state-none screenshots, matching UI dumps, and `e05-s01-media-bounds.txt`. Outer card 861×515 px = 328.0×196.2dp; map band top 1571 px, card bottom 1545 px → overlap 0 px (limit 165 px); puck [326,1805][620,2099] and attribution [672,2065][924,2102] clear; buttons 168×168 px = 64dp, gaps 32 px = 12.19dp; no-player buttons `enabled="false"`; long metadata UI text shows the appended ellipsis.

**Manual checks (emulator, final debug APK):**
- Card shows Spotify / Плот / Земфира; playing shows the pause glyph, paused shows the play glyph; empty title shows «Неизвестный трек» with enabled buttons; long fields show the wire-limited text plus «…».
- Player-button tap with no session shows «Нет активного плеера» for 3 s with disabled buttons; the notification card preempts the media card and the media card returns through the existing arbiter; `state=none` hides the card.
- Tapping the middle transport shows «Применяется» with disabled buttons; the JVM tests cover ack/non-ok/timeout/rejection and no second send.

**Open / not claimed:**
- No HITL in s01; real third-party players, F-4, the three-player G7 stand, OKR-5 p95 and the OKR-7 pilot belong to s03.
- The emulator run proves the companion card/states with the debug simulated primary. The real primary listener/media binding was JVM-tested with fakes and source-audited, not exercised with real players on a phone.
- Haptic is implemented and source-audited (`performHapticFeedback` on the transport click); it was not measured on a device.
- s02 collapse/strip/timers and player-toggle form switching are intentionally absent.
