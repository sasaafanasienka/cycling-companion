---
tracker_id: ""
id: 5
type: story
title: "Auto-connect, link state, hello and time sync"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-52", "E01-REQ-53", "E01-REQ-54", "E01-REQ-55", "E01-REQ-56", "E01-REQ-57", "E01-REQ-58", "E01-REQ-59", "E01-REQ-60", "E01-REQ-61", "E01-REQ-62"]
okrs: ["OKR-1"]
invariants: ["INV-1", "INV-2"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md"]
after: [4]
refined: true
hitl: true
risk: high
---

# Auto-connect, link state, hello and time sync

## Description

The companion brings the paired link up on its own, recovers from a gap with backoff steps instead of a scan loop, and shows the link state and the age of the last frame while `hello` and `time_sync` keep versions and clocks aligned. A person walks out of range and back on the stand, and the ride continues with no rider action.

## Requirements

- **E01-REQ-52 — Auto-connect:** WHEN the `companion` starts, it shall connect to the paired `primary` without rider action.
- **E01-REQ-53 — Backoff:** IF the link drops, THEN the `companion` shall reconnect with backoff steps of 1, 2, 4, 8 and 15 s.
- **E01-REQ-54 — No scan loop:** WHILE reconnecting, the `companion` shall rely on `autoConnect` and scan at most 10 s in any 60 s.
- **E01-REQ-55 — Link state:** WHILE a session is active, the `companion` shall show the link state and the age of the last frame.
- **E01-REQ-56 — Lost without a dialog:** IF the link drops, THEN the `companion` shall show the lost state without a blocking dialog.
- **E01-REQ-57 — Hello exchange:** WHEN the link connects, both devices shall exchange `hello` with `protoMin`, `protoMax`, role, capability bits and `deviceId`.
- **E01-REQ-58 — Effective version:** WHEN both ranges overlap, the devices shall use the lowest shared major as the effective version.
- **E01-REQ-59 — Time sync cadence:** WHILE a session is live, the `companion` shall exchange `time_sync` every 30 s and after each reconnect.
- **E01-REQ-60 — Offset choice:** WHEN four `time_sync` exchanges complete, the `companion` shall take the offset from the lowest round-trip time.
- **E01-REQ-61 — MTU request:** WHEN the `companion` connects, it shall request MTU 247 once and set `attPayload` to `mtu − 3`.
- **E01-REQ-62 — Radio priority:** WHILE the link is up, both devices shall request `CONNECTION_PRIORITY_BALANCED`.

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link), `INV-2` (versioned frames).
- Must not change: `hello` stays exactly 19 bytes; version negotiation uses the lowest shared major and never re-defines a field.
- Must not change: the lost state is a card line, never a dialog, and the ride screen stays one back press away.
- Boundary: the real BLE implementation of `FrameTransport` lands here, behind the seam story 3 created.
- Boundary: the foreground services and their notifications are story 7; here the link is supervised inside whatever process the app already runs.

## Verification

Gate **OKR-1** (first band evidence), level **both**. Loopback proves the state machine and the timers; the stand proves `autoConnect` and the radio behaviour.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-52, E01-REQ-53, E01-REQ-54 | Start the companion with a paired primary in range, then break the link and restore it | Connection comes up with no tap; reconnect attempts follow 1, 2, 4, 8, 15 s; scanning stays under 10 s in any 60 s | Loopback state test + stand run |
| E01-REQ-55, E01-REQ-56 | Frames stop arriving while the session is active | The card shows the lost state and the age of the last frame; no dialog covers the ride screen | Stand screenshot + `dumpsys` |
| E01-REQ-57, E01-REQ-58 | Two builds with overlapping ranges, then two that share no major | `hello` carries version range, role, caps and `deviceId`; the effective version is the lowest shared major; no overlap shows the version-mismatch state | JVM negotiation test + stand with two builds |
| E01-REQ-59, E01-REQ-60 | A 70-second live session with one forced reconnect | `time_sync` runs every 30 s and right after the reconnect; the adopted offset comes from the lowest RTT of four exchanges | Loopback with a virtual clock + journal |
| E01-REQ-61, E01-REQ-62 | Connect on the stand and read the GATT log | MTU 247 is requested once and `attPayload` becomes `mtu − 3`; `CONNECTION_PRIORITY_BALANCED` is requested on both sides | Device log |

Verify: on the stand the companion reconnects after a walk out of range with no rider action, shows the lost state and the last-frame age, and the journal shows backoff steps 1/2/4/8/15 s with `time_sync` after the reconnect — with `adb` output from both phones in the PR.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones.
- The effort proves no scan loop: the reconnect path is `autoConnect` plus one bounded scan window.
- `hello` and `time_sync` are covered by JVM tests, and the effective-version rule is proven with two builds.
- The lost state is visible on the card while the ride screen stays reachable.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Outcome, Done when
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Связка, состояние и часы), Journeys and flows (E01-UJ-2, E01-UJ-3)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections Состояния и потоки, MTU и фрагментация, AD-10
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision

## Notes

- Assumption: the link supervisor exposes `LinkSnapshot(state, age)` as `StateFlow`, so the card and the journal read one source.
- Decision: 2026-12-10 — the age of the last frame is shown as a number of seconds on the card; the stale marking of ride values stays E02 (INV-8, G4).
- Extra check beyond the criteria (high risk): leave both phones connected for 30 minutes with the screen on and confirm no reconnect happens on its own, so `OKR-1` is not undermined by a flapping radio.
