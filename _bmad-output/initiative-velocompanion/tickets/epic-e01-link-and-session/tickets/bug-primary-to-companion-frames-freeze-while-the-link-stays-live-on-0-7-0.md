---
id: 17
type: bug
title: "Primary-to-companion frames freeze while the link stays live on 0.7.0"
parent: epic-e01-link-and-session
covers: []
invariants: ["INV-1", "INV-5", "INV-8", "INV-9", "INV-12", "INV-13", "INV-20"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-ride-telemetry-and-time-sync-freeze-while-the-link-is-live.md", "_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s01-media-remote-controls-the-active-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s04-media-widget-followups.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "protocol/SCHEMA-v2.md", "docs/journal-format-v1.md"]
after: []
refined: true
hitl: true
risk: high
severity: P1
---

# Primary-to-companion frames freeze while the link stays live on 0.7.0

## Description

On 0.7.0 a ride keeps `link_state=live` on both phones while primary→companion frames stop arriving: the companion stops drawing telemetry and stops receiving media metadata, shows the stale chip, and the media widget stays frozen on the previous player while another player is playing or paused. The expected behavior is that a live link keeps carrying telemetry and media metadata and the widget follows the active player; a genuinely stopped link must report lost/stale and recover without a Bluetooth reset or a manual Connect tap. A person runs the two-phone stand and monitors both journals and the widget.

## Affected Components

- `primary` frame production and outbound path: `PrimaryPairingGraph`, `RideStreamer`, `RideSessionController`, `BlePrimaryTransport`, `FrameQueue`.
- `companion` receive, draw and journal path: `BleCompanionTransport`, `CompanionRideFeed`, `RideSession`.
- E05 media metadata path: `PrimaryMediaBridge` → `CompanionRideFeed` → the media card/strip; the freeze prevents metadata updates from reaching it.

## Reproduction

### Environment

- `primary`: Xiaomi 2203129G, Android 14, serial `39b58b73`; `com.velocompanion.primary` 0.7.0 (versionCode 19), debug.
- `companion`: Redmi 2201117TG, Android 13, serial `b9bd7568`; `com.velocompanion.companion` 0.7.0 (versionCode 19), debug.
- Live check on 2026-12-24 with Yandex Music and Spotify; both apps installed on `main` `a1578f5` (release 0.7.0). No code was changed and no release was made for the run.

### Steps

1. Open both apps on 0.7.0, start a ride with an active link and open the ride screen on the companion.
2. Confirm `link_state=live` on both phones at 16:03:37–38Z; the active session is `03d3cb6d50cfe55e`.
3. Play music (Yandex Music and Spotify) and keep both apps open and the ride running for more than five minutes; monitor the companion `draw` and `media_metadata` output and the media widget.
4. After the last `draw` at 16:09:13.121Z, change playback/track in Spotify and waiting; expected: media metadata updates and the widget switches to the active player.
5. Wait at least a couple more minutes and check `link_state`, `lost`/`closed` lines and whether the link recovers by itself.
6. Reset Bluetooth on both phones to recover; observe whether the primary app in the background reconnects/advertises by itself, then bring it to the foreground and press «Подключиться» if needed.

### Actual

- Last companion `draw` is at **16:09:13.121Z** (5 m 35 s after `live`); after that no primary→companion frames arrive. The companion shows «УСТАРЕЛО · 73 с» and later «УСТАРЕЛО · 248 с».
- The media widget stays frozen on the previous Yandex Music track while Spotify is playing or paused and should have updated it. No new media metadata reaches the companion.
- `link_state` remains `live` on both phones without `lost`/`closed` for at least a couple of minutes after the last frame; the link does not recover by itself.
- Only a Bluetooth reset on both phones restores the link. After the reset, with the primary app in the background (Spotify was in the foreground), the primary app does not reconnect or advertise by itself; bringing the primary app to the foreground and pressing «Подключиться» restores the link about 33 s later at **16:13:26Z** with a new session `1c5cf3a2ea79d5c5`.
- The companion's stale marking works as designed; the defect is that a live link stops carrying frames and the media widget is frozen.

### Expected

While both apps are open and `link_state=live` during a ride, `telemetry`/`draw` and `media_metadata` must keep flowing for the whole ride; media play/pause and track changes must update the companion widget. If the link truly stops carrying frames, the system must report the lost/stale state and recover under the existing E01 auto-connect rules; the run must not remain `live` with frozen data indefinitely.

## Cause Hypothesis

The likely location is the `primary`→`companion` frame delivery path on a live BLE link: the GATT connection and `link_state` stay live, but no telemetry or media metadata arrives for minutes. This points to a stall in primary frame production/queue/notification delivery or in the app-side session/stream interactions, not to a lost bond or a disconnected GATT link. The earlier 0.6.0 bug 15 fixed a `RideStreamer`/`RideSessionController` lock inversion; this is a new 0.7.0 case with a similar visible failure and must be diagnosed separately. The 0.7.0 E05 media-notification routing/media bridge changes are adjacent to the media metadata part. No thread dump or logcat was captured in the handoff, so the exact cause is unproven; the fix must confirm or refute it.

## Acceptance Criteria

- **BUG-01 — Frames continue:** WHEN a ride runs on a live two-phone link, the primary shall deliver telemetry and media metadata to the companion for at least 10 minutes.
- **BUG-02 — Widget follows media:** WHEN the active player changes playback or track while the link is live, the companion shall update the media widget.
- **BUG-03 — No silent live stall:** IF primary→companion frames stop while the link claims live, THEN the system shall restore them or report the link lost without a Bluetooth reset.
- **BUG-04 — No regressions:** The fix shall keep the system bond, identity check, automatic link restore and E04 notification/call delivery unchanged.
- **BUG-05 — Regression tests:** WHEN the test suite runs, new regression tests for the affected frame-delivery path shall fail without the fix and pass with it.
- **BUG-06 — No-change proof:** IF the reproduction passes on current code, THEN the implementer shall record proof in `Notes` (superseding BUG-01 to BUG-03).

## Verification

- **JVM:** new regression tests must fail on the current code and pass after the fix. Exercise the affected primary frame-delivery/session interaction (and the E05 media metadata path where applicable), not only a sequential happy path; existing telemetry, `time_sync`, journal and identity tests stay green. If the stall needs the real BLE stack, record why JVM cannot cover it and add the closest loopback regression.
- **Two-phone stand (HITL):** On 0.7.0 debug, pair and start a ride; keep both apps open and the ride screen visible; run for at least 10 minutes (15 preferred) with Yandex Music and Spotify active. Monitor `draw`, `media_metadata`, `link_state` and the media widget; change play/pause and track at intervals. After the fix, the observed failure point (5 m 35 s after `live`) must be passed with frames and widget still live, and a later media change must update the widget.
- **Extra high-risk check:** Repeat a 15-minute live ride after a cold restart of both apps (no re-pair) with media changes, one notification and one call; telemetry, media metadata, notifications and calls continue, and a genuinely lost link shows the lost state and recovers under the existing auto-connect rules. Also record separately whether automatic restore after a Bluetooth reset works while the primary app is in the background (the 2026-12-24 run required foregrounding and a Connect tap).

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Requirements, Done when, Notes
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md; `story-e01-s08-telemetry-stream.md`
- story — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/tickets/story-e05-s01-media-remote-controls-the-active-session.md; `story-e05-s04-media-widget-followups.md`
- journal — docs/journal-format-v1.md, sections Line grammar, Session lifecycle and measurement
- prior bug — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-ride-telemetry-and-time-sync-freeze-while-the-link-is-live.md (closed; similar symptom, not reopened)
- stand — _bmad-output/initiative-velocompanion/stand-checks.md, sections 2026-12-17 — E04 and 2026-12-18 — bug 15 / bug 16
- contract — protocol/SCHEMA-v2.md
- policy — AGENTS.md

## Notes

- Decision: 2026-12-24 — new P1 bug opened from the 0.7.0 live check; it is a separate reproducible case from closed bug 15/bug 16 and the accepted E04 stand observation. No closed E01/E02/E04 artifact, bug 15/16 file/plan/evidence or `stand-checks.md` entry is edited or reopened; E01 epic file and status are not changed in this PO pass.
- Decision: 2026-12-24 — this bug leads the E01 open build order; `after = []` and it is independent of the closed bug 15/16.
- Note: after the Bluetooth reset both phones, the primary app was in the background (Spotify foreground) and did not reconnect or advertise by itself; bringing it to the foreground and pressing «Подключиться» restored the link about 33 s later at 16:13:26Z with new session `1c5cf3a2ea79d5c5`. This background auto-recovery observation is recorded separately from the frame freeze and needs its own check.
- Note: the freeze affects telemetry and media metadata while `link_state` stays `live`; the companion stale chip is honest, but the widget remains frozen on the previous player. Session timestamps and IDs are from the 2026-12-24 run; no separate log files were archived in the repo for this ticket.
- Note: the 0.6.0 bug 15 fix (PR #60, verification on 2026-12-18) was PASS; this ticket does not claim that fix failed or reopen it. The cause of this 0.7.0 stall is unproven without a thread dump/logcat and must be diagnosed on the stand.
