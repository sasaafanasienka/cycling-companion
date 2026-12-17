---
id: 15
type: bug
title: "Ride telemetry and time_sync freeze while the link is live"
parent: epic-e01-link-and-session
covers: []
invariants: ["INV-5", "INV-8", "INV-9", "INV-12", "INV-20"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "docs/journal-format-v1.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/summary.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/stability-checkpoints.txt", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/final-state.txt"]
after: []
refined: true
hitl: true
risk: high
severity: P1
---

# Ride telemetry and time_sync freeze while the link is live

## Description

On 0.6.0, after a clean re-pair on two phones, the link stays `link_state=live` and the GATT connections and foreground services stay alive, but ride telemetry stops reaching the companion after 151 s and `time_sync` responses stop about 182 s after `live`. The companion correctly marks the frozen values stale; the expected behaviour is that telemetry and `time_sync` keep flowing while the link is live, with notifications and calls unaffected. A person runs the two-phone stand and monitors both journals.

## Reproduction

### Environment

- `primary`: Xiaomi 2203129G, Android 14, `com.velocompanion.primary` 0.6.0 (versionCode 17), debug.
- `companion`: Xiaomi/Redmi 2201117TG, Android 13 (API 33), `com.velocompanion.companion` 0.6.0 (versionCode 17), debug.
- Clean re-pair before the run: duplicate system bonds for the phones were removed by the rider (primary 3/3, companion 6/6; other paired devices untouched); both apps used «Забыть пару»; the fresh system pair completed with matching code 596730 and two system prompts on the companion. After pairing each side held one LE RPA record and one BR/EDR record for the other phone; both app pair records were created with `schema_version=2` and the `device_id` values agreed.
- No app data was cleared, no code changed, no release was made; the run is on `main` `9a95ce9`.

### Steps

1. Open both apps after the clean pair and confirm «Подключено» on each phone.
2. On `primary` confirm `link_state=live` at 14:34:30.473Z (session `1164d80f20fc7cfa`); on `companion` confirm `live` at 14:34:31.453Z, `first_frame` at 14:34:32.324Z and `time_sync` from 14:34:32Z.
3. On `companion` open «Экран поездки» (RideActivity) at 17:35:54 local. The first `draw` is at 14:35:54.956Z with latency 218 ms; `draw` lines begin arriving once per second.
4. Optional: send one shell notification at 17:36:24 local; `primary` writes `notification_posted|notifId=4` at 14:36:24.642Z and `companion` writes `notification_shown|notifId=4` at 14:36:29.489Z.
5. Keep both apps open and foreground, with the ride screen visible, and monitor the journals from 14:37:09Z to 14:40:38Z (209 s). Do not touch the apps, do not restart, and do not change Bluetooth.
6. Expected: `draw` and `time_sync` continue for the whole monitored window while `link_state` stays `live`; notifications and calls still reach the companion.

### Actual

- `draw` count at the checkpoints is **68 → 68 → 68 → 68**. The last `draw` is at **14:37:02.404Z**; telemetry stops 151 s after `live`.
- The last `time_sync` is at **14:37:33.183Z**. `primary` continues to receive companion `time_sync` requests at 17:38:02, 17:38:32, 17:39:02, 17:39:32 and 17:40:02 local, but answers stop about 182 s after `live`.
- The link is not dead: GATT connections and both foreground services stay alive throughout the 209 s window; `link_state` remains `live` and no `lost` line is written.
- Notifications still travel: `primary` writes `notification_posted` for notifIds 6–13 at 14:39:53Z and 14 at 14:40:26Z; `companion` writes `notification_shown` for notifIds 6–14 at 14:39:54Z–14:40:44Z.
- In this clean-pair window there are **0** occurrences of `gatt_indication_confirmation_eatt_timeout`, `Service Changed notification timed out`, `gatt_ind_ack_eatt_timeout` and `bta_gattc_enqueue: already has a pending command` on both phones.
- The companion shows stale values as expected; the defect is that the live link stops carrying telemetry and `time_sync` replies.

### Expected

After a clean pair, with both apps open and the link live, `telemetry` frames and `draw` must continue and `time_sync` requests must receive answers and journal lines for at least 3 minutes (5 preferred). Notifications and calls must keep arriving; the stale state and the lost state must appear only when frames are genuinely absent or the link is down.

## Cause Hypothesis

The likely location is an app-side lock inversion between `RideStreamer` and `RideSessionController` through `PrimaryPairingGraph`:

- a `RideStreamer` tick holds its `synchronized(lock)` and calls `send` → `PrimaryPairingGraph.onStreamFrame` → `RideSessionController.isStreamingOn` (`@Synchronized`);
- `PrimaryPairingGraph.syncRideSession` (called by the 250 ms identity ticker, link-state collectors and subscriptions) holds the `RideSessionController` lock and calls `RideStreamer.isActive` / `duplicateNow` (`synchronized(lock)`).

A deadlock would stop telemetry and then the `time_sync` collector, while the notification pipeline continues over the same outbound path, which matches the observed data. This is a hypothesis, not proof: no thread dump was obtained (`debuggerd -b` needs root), so the fix must confirm or refute it with a regression test. The clean pair rules out the earlier EATT/GATT/RPA-duplicate errors (0 in this window); if the lock order is not the cause, the MIUI LE-scan restart at 17:37:02–17:37:04 is a fact to investigate, not a proven cause.

## Acceptance Criteria

- **BUG-01 — Telemetry continues:** WHEN a clean-paired link is live, the primary shall keep telemetry drawing on the companion for at least 3 minutes.
- **BUG-02 — Time sync continues:** WHILE the link stays live, the companion shall complete `time_sync` exchanges and journal them.
- **BUG-03 — No app-side stall:** WHILE a ride session is live, the primary shall not block telemetry ticks or `time_sync` replies behind another session operation.
- **BUG-04 — Notifications and calls unaffected:** WHEN a notification or call arrives while the link is live, the companion shall render it as before.
- **BUG-05 — State honesty:** IF the link truly drops, THEN the companion shall still show stale values and the lost state.
- **BUG-06 — Regression tests:** WHEN the test suite runs, new JVM regression tests shall fail on current code and pass after the fix.
- **BUG-07 — No-change proof:** IF the reproduction passes on current code, THEN the implementer shall record proof in `Notes` (superseding BUG-01 to BUG-03).

## Verification

- **JVM:** new regression tests must fail on the current code and pass after the fix. They must exercise the concurrent telemetry-tick/session-sync path (the `RideStreamer`/`RideSessionController` interaction), not only a sequential happy path; existing telemetry, `time_sync` and journal tests stay green.
- **Two-phone stand (HITL):** clean pair, open both apps, open the ride screen and monitor at least 3 minutes (5 preferred). `draw` timestamps/count and `time_sync` replies must keep advancing; send a shell notification and a real call and confirm the card/chip still work. The failure was at 151 s for telemetry and ~182 s for `time_sync`, so the window must cover at least 3 minutes without a stall.
- **Extra high-risk check:** repeat a 3–5 minute live ride after both apps have been restarted (no re-pair) with one notification and one call; the stall must not recur and notifications/calls must still work.

## References

- parent — `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md`, sections Done when, Notes
- contract — `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md`
- architecture — `_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md`; `ADR-006-link-encryption-and-pin-bound-pairing.md`; `ADR-007-primary-owns-ride-metrics.md`; `ADR-014-di-state-and-test-seams.md`; `ADR-015-ride-session-id-and-journal-key.md`
- story — `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md`; `story-e01-s05-auto-connect.md`; `story-e01-s08-telemetry-stream.md`
- journal — `docs/journal-format-v1.md`, sections Line grammar, Session lifecycle and measurement
- stand — `_bmad-output/initiative-velocompanion/stand-checks.md`
- evidence — [summary](evidence/2026-12-17-link-stability/summary.md), [checkpoints](evidence/2026-12-17-link-stability/stability-checkpoints.txt), [final state](evidence/2026-12-17-link-stability/final-state.txt)

## Notes

- Decision: 2026-12-17 — new P1 bug opened from the clean re-pair on 0.6.0; it is new work, not a reopening of E01's closed stories or accepted open stand points. E01 is returned to `in-progress` while these two P1 bugs are open.
- Decision: 2026-12-17 — build order: bug 15 (this deadlock) before bug 16 (RPA auto-connect); both have `after = []` and are independent.
- High-risk extra check: the second 3–5 minute live ride after an app restart (no re-pair) with one notification and one call; see Verification.
- Assumption: the `RideStreamer`/`RideSessionController` lock inversion is unproven; no thread dump was obtainable, and the fix must confirm or refute it. The clean pair left one LE RPA and one BR/EDR record per side and showed zero EATT/GATT errors, so the old duplicate-bond/EATT explanation does not explain this run.
- Note: the companion's stale rendering worked; this is not a stale-marker defect. The notifications that arrived after the telemetry stop are the evidence that the link itself stayed alive.
