---
id: 5
type: bug
title: "Media widget does not appear after notification access is re-granted"
parent: epic-e05-media-remote
covers: []
invariants: ["INV-3", "INV-5", "INV-17", "INV-18", "INV-19"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md", "_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s01-media-remote-controls-the-active-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s04-media-widget-followups.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "protocol/SCHEMA-v2.md", "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt", "primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationBridge.kt", "primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt", "primary/src/main/kotlin/com/velocompanion/primary/media/PrimaryMediaBridge.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt"]
after: []
refined: true
hitl: true
risk: high
severity: P2
---

# Media widget does not appear after notification access is re-granted

## Description

On 0.7.0, after notification access is granted or re-granted while Yandex Music or Spotify is already playing and the link is live, the listener becomes live but the companion media widget does not appear or switch to the active player until the next media-notification update. The expected behavior is that granting or re-granting access, connecting the listener, or returning from the system access settings immediately replays the current `media_metadata`, so the companion shows or updates the widget without a new play/pause or track change. E04 special access remains primary-only; the companion shows no access card or chip. A person runs the two-phone stand.

## Affected Components

- `primary` listener/replay path: `PrimaryNotificationListener` (`onListenerConnected`, active-media replay), `PrimaryNotificationBridge` (`mediaReplay`, `replayActiveMediaIfConnected`), `PrimaryPairingGraph` (`refresh`, `mediaBridge`), `PrimaryMediaBridge` current-metadata send.
- `companion` media path: `CompanionRideFeed` media signals, `RideSession` and the media card/strip.
- E04 special-access state and its primary-only UI are unchanged; this bug is in the E05 media replay, not in granting access.

## Reproduction

### Environment

- `primary`: Xiaomi 2203129G, Android 14, serial `39b58b73`; `com.velocompanion.primary` 0.7.0 (versionCode 19), debug.
- `companion`: Redmi 2201117TG, Android 13, serial `b9bd7568`; `com.velocompanion.companion` 0.7.0 (versionCode 19), debug.
- Live check on 2026-12-24 around 19:06–19:15 local (16:06–16:15Z), sessions `03d3cb6d50cfe55e` and `1c5cf3a2ea79d5c5`; media apps Yandex Music and Spotify.
- Known MIUI behavior, not the defect: after `adb install -r` (primary updated to 0.7.0) and/or a Bluetooth reset, `enabled_notification_listeners` contains `com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener` but `Live notification listeners` does not, so the listener is detached until access is re-granted.

### Steps

1. Open both apps on 0.7.0, start a ride with a live link and open the ride screen on the companion. Start playback in Yandex Music on the primary and confirm its media notification is active (`category=transport`, `EXTRA_MEDIA_SESSION`).
2. Normal settings path: while the primary app is running and the link is live, revoke and re-grant notification access for `com.velocompanion.primary` in the system notification-access settings; return to the primary app.
3. Alternative path: while the primary app is running and the link is live, run `adb shell cmd notification disallow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener` and then `allow_listener` for the same component. Confirm the listener appears in `Live notification listeners` and access is enabled.
4. Observe the companion while Yandex Music is still playing: expected is that the media widget appears with the current player/track; actual is that the widget stays absent.
5. Send `input keyevent 85` (play/pause); the next media-notification update makes the widget appear.
6. Repeat with Spotify already playing (or after a re-toggle): the widget switches to Spotify only after a Spotify notification update.
7. Check that the primary shows access as enabled and the companion shows no notification-access card or chip.

### Actual

- After re-granting access, the listener is live and access is enabled, and Yandex Music's active media notification is present, but the companion has no media widget. The widget appears only after `input keyevent 85` updates the media notification.
- With Spotify, the widget switches to Spotify only after a Spotify notification update; the active session is not replayed immediately.
- The MIUI detach after `adb install -r` or Bluetooth reset is a known environment behavior; the defect is that after access is actually re-granted and the listener is live, the current media session is not replayed.
- Special access stays primary-only; there is no companion access-denied card/chip in this scenario.

### Expected

When access is granted or re-granted, the listener connects, or the rider returns from notification-access settings with access enabled, an active media session and a live link, the primary sends the current `media_metadata` immediately. The companion then shows or updates the media card/strip for that session without waiting for another play/pause or track-change notification. The normal settings path and the adb `allow_listener` path must both produce this replay. E04 special access remains primary-only and its UI is unchanged.

## Cause Hypothesis

The likely location is the E05 replay path for an access transition:

- `PrimaryNotificationListener.onListenerConnected` installs `PrimaryNotificationBridge.mediaReplay` and calls `replayActiveMediaNotifications`, which hands active media notifications to `sink.onMediaPosted`;
- `PrimaryPairingGraph.refresh()` (called on return from settings) asks `replayActiveMediaIfConnected` only when listener access is enabled;
- the graph creates its media bridge lazily in `mediaBridge()` on a media callback and checks `listenerAccess.isEnabled()` before creating it.

Possible causes to confirm: the replay runs before the graph sink or access state is ready, the replay path never reaches the media bridge, the bridge is not created because the access check is stale, or the active media enumeration does not yield the active notification at that moment. The defect is not MIUI's known listener detach and does not call for an E04 access-UI change. No logcat or thread dump was captured in the handoff, so the exact cause is unproven; the fix must confirm or refute it.

## Acceptance Criteria

- **BUG-01 — Replay on access grant:** WHEN access is granted or re-granted with an active media session and live link, the primary shall send current `media_metadata` without another media notification.
- **BUG-02 — Widget appears:** WHEN the companion receives that replay, the companion shall show or update the media widget for the active session.
- **BUG-03 — Listener connect replay:** WHEN the listener connects with access enabled, an active media session and a live link, the primary shall replay the current `media_metadata`.
- **BUG-04 — Settings return replay:** WHEN the rider returns from notification-access settings with access enabled and an active media session, the primary shall replay the current `media_metadata`.
- **BUG-05 — Later updates:** WHEN a media notification changes later, the companion shall update the media widget as before.
- **BUG-06 — E04 primary-only:** The fix shall keep special-access state only on the primary.
- **BUG-07 — No companion access UI:** The companion shall show no notification-access card or chip.
- **BUG-08 — Regression tests:** WHEN the test suite runs, new JVM regression tests for the replay path shall fail without the fix and pass with it.
- **BUG-09 — No-change proof:** IF the reproduction passes on current code, THEN the implementer shall record proof in `Notes` (superseding BUG-01 to BUG-05).

## Verification

- **JVM:** new regression tests for the access-grant/listener-connect/settings-return replay path with an active media session and a live link must fail on the current code and pass after the fix; the graph/bridge replay seam must be exercised with fake notifications/session facts. Existing E05 media tests and E04 special-access tests stay green. If the Android listener lifecycle cannot be reproduced in JVM, test the closest replay seam and record the limitation in the plan.
- **Two-phone stand (HITL):** On 0.7.0 debug, with the link live and Yandex Music or Spotify already playing, re-grant access through both the normal system-settings path and `adb allow_listener` while the primary app is running; confirm the listener is live and the companion media widget appears/updates immediately, without `input keyevent 85` or a new track change. Repeat with both players and after `adb install -r` or a Bluetooth reset that detaches the listener. Confirm E04 notifications/calls still work and the companion has no access card/chip.
- **Extra check:** revoke and re-grant access twice in one live session; the widget must recover on each grant without a new media update, and the currently playing player must be shown (no stale previous player).

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md, sections Requirements, Done when, Notes
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Requirements INIT-04, Epic map E05
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, Components (Media card, Media strip); `EXPERIENCE.md#media-player`, #state-patterns
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md; `ADR-014-di-state-and-test-seams.md`
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md, Notes (2026-12-17)
- story — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s01-media-remote-controls-the-active-session.md; `story-e05-s04-media-widget-followups.md`
- stand — _bmad-output/initiative-velocompanion/stand-checks.md, section 2026-12-18 — bug 15 / bug 16 (MIUI listener detach observation)
- contract — protocol/SCHEMA-v2.md, section media_metadata
- policy — AGENTS.md

## Notes

- Decision: 2026-12-24 — new P2 bug opened in E05 from the 0.7.0 live check. E04 special access remains primary-only and its artifacts are not reopened; the E05 stories/epic and statuses are unchanged; only this bug ticket is added to E05.
- Note: the MIUI detach after `adb install -r` and/or Bluetooth reset (listener in `enabled_notification_listeners` but not in `Live notification listeners`) is known environment behavior, not this defect; the defect starts after access is actually re-granted and the listener is live.
- Note: in the same 2026-12-24 run, E01 bug 17 is the separate primary→companion frame freeze; this bug is the missing immediate media replay after access re-grant with a healthy live link. Session/time context: `03d3cb6d50cfe55e` and `1c5cf3a2ea79d5c5`, 19:06–19:15 local (16:06–16:15Z); after `allow_listener` the card appeared only after `input keyevent 85`.
- Note: the normal settings path (grant/re-grant access, return to the app) must be tested in addition to the adb toggle; the user-visible behavior is the same expected immediate replay.
- Assumption: the cause is in the replay/access transition rather than the media bridge's normal post/update path, because the widget appears on the next media update; no logcat was captured and the fix must confirm or refute it.
