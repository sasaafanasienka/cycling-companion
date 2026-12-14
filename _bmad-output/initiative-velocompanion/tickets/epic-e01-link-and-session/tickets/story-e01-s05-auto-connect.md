---
tracker_id: ""
id: 5
type: story
title: "Auto-connect and auto-restore after pairing"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-52", "E01-REQ-53", "E01-REQ-54", "E01-REQ-55", "E01-REQ-56", "E01-REQ-57", "E01-REQ-58", "E01-REQ-59", "E01-REQ-60", "E01-REQ-61", "E01-REQ-62", "R51", "R52"]
okrs: ["OKR-1"]
invariants: ["INV-1", "INV-2", "INV-20"]
context: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md"]
after: [4]
refined: true
hitl: true
risk: high
---

# Auto-connect and auto-restore after pairing

## Description

Once the pair exists, the companion brings the link up on its own and restores it after a drop: `autoConnect` to the recorded address first, then retries on the 1/2/4/8/15 s schedule with jitter, and after three failures or 30 s without a link one bounded 10 s scan window as a fallback. The link state and the age of the last frame stay on screen, `hello` and `time_sync` keep versions and clocks aligned, and a person checks the whole thing on the two-phone stand: out of range, restart, Bluetooth off, a missing permission, and a long stay in the background.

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
- **R51 — Auto connect:** WHEN both apps are open and Bluetooth is on, the companion shall connect to the bonded primary without a tap.
- **R52 — Auto restore:** WHILE both apps are open, the companion shall restore a dropped link to the primary without a tap.

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link), `INV-2` (versioned frames), `INV-20` (one pairing ceremony — this story never re-pairs).
- Must not change: the reconnect path is `connectGatt(address, autoConnect = true)` to the recorded address; a scan never runs together with a connect attempt, one attempt is in flight at a time.
- Must not change: the schedule is 1, 2, 4, 8, 15 s with ±20 % jitter and a 15 s ceiling; a scan window is 10 s, at most once per 60 s, at most three windows in a row, and only after three failures or 30 s without a link.
- Must not change: 30 s of stable link reset the schedule to 1 s; a ride end or more than 10 minutes in the background stops the attempts.
- Must not change: Bluetooth off means no attempts and the «Bluetooth выключен» state; a missing permission is requested from the Connect action; a permanent denial leads to app settings (R44..R46 are story 4's paths, repeated here only as the reconnect preconditions).
- Must not change: no automatic `createBond()` — a lost OS bond shows «нужно сопряжение» and the pairing flow stays on the primary (INV-20, ADR-006).
- Boundary: the foreground services and their notifications are story 7; here the supervisor runs inside the process the app already has.
- Boundary: `hello` stays 19 bytes and the effective version is the lowest shared major; `time_sync` is CONTROL and is not throttled.

## Verification

Gate **OKR-1**, level **both**. Loopback with a virtual clock proves the schedule and the scan budget; the stand proves the radio and the lifecycle.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-52, R51 | Start both apps with a recorded pair and Bluetooth on | The companion connects with no tap and no scan; the first frame follows the identity check | JVM state test + stand run |
| E01-REQ-53, R52 | Break the link and keep it broken for 90 s | Attempts land on 1, 2, 4, 8, 15 s with ±20 % jitter, one in flight at a time, ceiling 15 s | Loopback test with a virtual clock + journal |
| E01-REQ-54 | Count scanning during a 5-minute outage | After three failures or 30 s without a link at most one 10 s window per 60 s, at most three in a row, then back to `autoConnect`; total scan time never above 10 s per 60 s | Loopback test + `dumpsys bluetooth_manager` on the stand |
| Reset and lifecycle | Keep the link stable for 30 s, then drop it; separately, send the app to the background for 10 minutes | The schedule restarts at 1 s after 30 s stable; background longer than 10 minutes stops the attempts and they resume when the app returns | Loopback with a virtual clock + stand run |
| E01-REQ-55, E01-REQ-56 | Frames stop arriving while the session is active | The card shows the lost state and the age of the last frame, no dialog covers the ride screen | Stand screenshots |
| E01-REQ-57, E01-REQ-58 | Two builds with overlapping ranges, then two sharing no major | `hello` carries version range, role, caps and `deviceId`; the effective version is the lowest shared major; a v1 frame is refused as a version mismatch | JVM negotiation test + stand with two builds |
| E01-REQ-59, E01-REQ-60 | A 70 s live session with one forced reconnect | `time_sync` every 30 s and right after the reconnect; the adopted offset comes from the lowest RTT of four exchanges | Loopback with a virtual clock + journal |
| E01-REQ-61, E01-REQ-62 | Connect on the stand and read the GATT log | MTU 247 is requested once and `attPayload` becomes `mtu − 3`; `CONNECTION_PRIORITY_BALANCED` is requested on both sides | Device log |
| Bluetooth off / no permission | Turn Bluetooth off, then revoke a BLE permission and tap Connect | No connect attempts while Bluetooth is off and the «Bluetooth выключен» state is shown; Connect raises the system enable request or the permission dialog, and a permanent denial opens app settings | Stand run on both phones |
| `INV-20`, lost bond | Forget the pair in the OS while the apps run | The companion shows «нужно сопряжение» and never calls `createBond()` itself; the primary offers the pairing path | Stand run + grep for `createBond` in the companion source |

Verify: on the stand the companion reconnects after a walk out of range and after a restart of both apps with no tap, the journal shows 1/2/4/8/15 s with jitter and a scan budget under 10 s per 60 s, and Bluetooth-off and permission paths end in system screens — with `adb` output from both phones in the PR.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones.
- The schedule, the jitter, the three-failure/30 s scan rule, the three-window cap and the 1 s reset are proven with a virtual clock, and the stand shows the same behaviour.
- The scan budget never exceeds 10 s in any 60 s window, and no scan ever runs together with a connect attempt.
- Long background (over 10 minutes) and ride end stop the attempts; returning to the app resumes them.
- Bluetooth-off and permission paths end in system screens; a lost bond never triggers an automatic bond (INV-20).
- `hello` and `time_sync` are covered by JVM tests, and the effective-version rule is proven with two builds.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Outcome, Done when
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R51, R52)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-20)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-6, AD-10, Автоподключение, Состояния и потоки, MTU и фрагментация
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, section Потеря bond'а
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md, section Decision

## Notes

- Retired edition: the 2026-12-10 version of this story carried the PIN-era `pair_proof` handshake and a plain backoff without jitter or a scan policy; rewritten 2026-12-14 with OQ-14/INV-20, the `autoConnect` schedule and the scan reserve from ADR-010.
- Decision: 2026-12-14 — `time_sync` stays here: the frame survived the schema change and its cadence (30 s and after each reconnect) did not change.
- Assumption: the link supervisor exposes `LinkSnapshot(state, age)` as `StateFlow`, so the card and the journal read one source; jitter is applied per attempt and never pushes a step above 15 s.
- Assumption: `autoConnect` covers the common case on the stand; the scan fallback exists for the vendor ROMs where `autoConnect` returns a link that never comes up, and it is measured rather than assumed.
- Extra check beyond the criteria (high risk): leave both phones connected for 30 minutes with the screen on and confirm no reconnect happens on its own, so `OKR-1` is not undermined by a flapping radio.
- Companion side of the bond is ready for auto-connect: CompanionPairingGraph exposes linkStage/peer/bond, PairingClient resets to Idle on link loss, and the transport never reconnects on its own yet (story 5 owns connectGatt(autoConnect=true), the 1/2/4/8/15 s backoff and the 10 s scan window).
