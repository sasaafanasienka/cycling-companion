---
tracker_id: ""
id: 8
type: story
title: "Telemetry and position stream with End ride in the notification"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-63", "E01-REQ-64", "E01-REQ-65", "E01-REQ-66", "E01-REQ-67", "E01-REQ-68", "E01-REQ-69", "E01-REQ-105", "E01-REQ-106", "E01-REQ-107"]
okrs: []
invariants: ["INV-13", "INV-5"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md"]
after: [5, 7]
refined: true
hitl: true
risk: high
---

# Telemetry and position stream with End ride in the notification

## Description

While a session is live the primary sends one `telemetry` and one `position` frame per second, duplicates both immediately after a reconnect, and stops both when the rider taps End ride in the foreground-service notification. A person taps End ride in the shade, confirms the companion closes its session, and reads the 1 Hz rhythm from both journals.

## Requirements

- **E01-REQ-63 — Frame rate:** WHILE a session is active, the `primary` shall send one `telemetry` frame per second.
- **E01-REQ-64 — Position rate:** WHILE a session is active, the `primary` shall send one `position` frame per second.
- **E01-REQ-65 — Duplicate on reconnect:** WHEN the link comes back, the `primary` shall send `telemetry` and `position` before the next tick.
- **E01-REQ-66 — Ride end, stream:** WHEN the `primary` receives or issues `ride_control(end)`, it shall stop the `telemetry` stream.
- **E01-REQ-67 — Ride end, position:** WHEN the `primary` receives or issues `ride_control(end)`, it shall stop the `position` stream.
- **E01-REQ-68 — Single source:** The `companion` shall take speed, distance and elapsed time only from `telemetry` frames.
- **E01-REQ-69 — No fragmentation of stream:** The `primary` shall never fragment a `telemetry` or `position` frame.
- **E01-REQ-105 — End ride action:** The `primary` shall offer an `End ride` action in its foreground-service notification while a session is active.
- **E01-REQ-106 — End ride command:** WHEN the rider taps `End ride`, the `primary` shall send `ride_control` with `action=end` before it stops the stream.
- **E01-REQ-107 — Companion closes the session:** WHEN the `companion` receives `ride_control(end)`, it shall close its journal session for that `sessionId`.

## Invariants & Boundaries

- Binding invariants: `INV-13` (primary owns ride metrics), `INV-5` (denied state keeps the ride screen reachable).
- Must not change: the companion computes no speed, distance or elapsed time of its own; it renders what `telemetry` carries.
- Must not change: `telemetry` and `position` are exactly 20 bytes and never fragmented, so a default MTU of 23 still carries them.
- Must not change: the service envelope — types, wakelocks, channels, the second service — is story 7; here the notification gains only the End ride action.
- Boundary: the on-screen End ride button and the ride screen layout are E02; this story adds the notification action only.

## Verification

Gate **OKR-4** (first frame and its rhythm), level **both**. Loopback proves the tick, the duplicate and the stop; the stand proves the real rate and the shade action.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-63, E01-REQ-64 | A live session on loopback with a virtual clock, then 30 minutes on the stand | One `telemetry` and one `position` per second; the journal's per-minute rate never drops below 60 frames | Loopback test + journal `telemetry_rate` |
| E01-REQ-65 | Break and restore the link mid-session | `telemetry` and `position` follow the reconnect before the next tick, with no up-to-1 s hole | Loopback test + journal |
| E01-REQ-66, E01-REQ-67, E01-REQ-106, E01-REQ-107 | Tap End ride in the primary notification | `ride_control(action=end)` is sent before the stop, no frame follows, and both journals close the `sessionId` | Device run + journal files |
| E01-REQ-105 | Read the notification during a session | An `End ride` action is present and works without opening the app | Device run |
| E01-REQ-68 | Feed divergent values on the companion and inspect the rendered state | Speed, distance and elapsed time change only when a `telemetry` frame arrives | Host test on the state holder |
| E01-REQ-69 | Send a `telemetry` frame at `attPayload` 20 | The frame fits in one write and is never split; a fragmenter attempt is rejected | Loopback test with MTU 23 |

Verify: on the stand a ride streams one frame per second for 30 minutes, End ride from the shade ends it in both journals with no frame afterwards, and the first frame after a verified pair lands inside the OKR-4 band — with `adb` output from both phones and both journal files in the PR.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones plus both journal files.
- The stream is 1 Hz with an immediate duplicate after a reconnect, and neither stream type is ever fragmented.
- End ride from the notification stops both streams and closes the `sessionId` on both devices.
- The companion reads speed, distance and elapsed time only from `telemetry`.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Done when, Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Поток телеметрии и позиции), Journeys and flows (E01-UJ-2)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections `telemetry` (0x01), Приоритеты и частота, Орган конца поездки в E01
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, section Орган конца поездки в E01

## Notes

- Assumption: the immediate duplicate after a reconnect is sent by the stream ticker, not by the link supervisor, so one component owns the 1 Hz cadence.
- Decision: 2026-12-10 — End ride lives in the primary service notification and sends `ride_control(end)`; the ride screen in E02 is not extended and does not need to duplicate the action.
- Extra check beyond the criteria (high risk): leave the session running across a screen-off period of 10 minutes and confirm the rate stays at 1 Hz, so the stream is not silently throttled by Doze.
