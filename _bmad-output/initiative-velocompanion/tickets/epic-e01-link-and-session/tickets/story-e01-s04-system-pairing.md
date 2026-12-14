---
tracker_id: ""
id: 4
type: story
title: "System pairing from one Connect tap"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-41", "E01-REQ-42", "R37", "R38", "R39", "R40", "R41", "R42", "R43", "R44", "R45", "R46", "R47", "R48", "R49", "R50"]
okrs: []
invariants: ["INV-12", "INV-6", "INV-20", "E01-INV-3"]
context: ["AGENTS.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md"]
after: [3, 10]
refined: true
hitl: true
risk: high
---

# System pairing from one Connect tap

## Description

The two phones pair through the Android system bond and nothing else: one Connect tap on either phone starts a search with progress, elapsed seconds, a 30 s timeout and Retry, the primary shows every found device with its name and address, and the tap on that device opens the system passkey dialog on both phones while the bars show the waiting state. Identity is checked by the peer's BLE address and `hello.deviceId` against the pairing record — no in-app code, no code window, no attempt counter — and a person runs the two-phone stand for the bond, the refusals and the restart.

## Requirements

- **E01-REQ-41 — Protected characteristics:** The `primary` shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- **E01-REQ-42 — Discovery characteristic:** The `primary` shall expose the version characteristic without encryption and with public constants only.
- **R37 — System pairing only:** The system shall pair the two devices only through the Android system bond dialog.
- **R38 — No in-app code:** The system shall not show an in-app pairing code, a code window, or an attempt counter.
- **R39 — Connect on the companion:** WHEN the rider taps Connect on the companion, the companion shall connect to the bonded primary.
- **R40 — Connect on the primary:** WHEN the rider taps Connect on the primary, the primary shall start discovery.
- **R41 — Found device shown:** WHEN discovery finds a device, the primary shall show its name and its address.
- **R42 — Pair from the result:** WHEN the rider taps a found device, the primary shall open the system bond dialog.
- **R43 — Waiting on the bars:** WHILE the primary bonds a device, the companion shall show the waiting-for-confirmation state.
- **R44 — Missing permission:** WHEN the Connect action needs a permission, the system shall request it in the system dialog.
- **R45 — Bluetooth off:** WHEN the Connect action finds Bluetooth off, the system shall show the system enable request.
- **R46 — Denied for good:** IF a permission is denied permanently, THEN the Connect action shall open the app settings screen.
- **R47 — Search progress:** WHILE a discovery runs, the companion shall show the search progress and the elapsed seconds.
- **R48 — No dead button:** WHILE a discovery runs, the companion shall not show a search button that ignores taps.
- **R49 — Search timeout:** WHEN a discovery finds nothing within 30 s, the companion shall show an explicit empty result.
- **R50 — Retry:** WHEN the rider taps Retry, the companion shall start a new discovery.

## Invariants & Boundaries

- Binding invariants: `INV-12` (encrypted link before the first frame), `INV-6` (local only), `INV-20` (one pairing ceremony), `E01-INV-3` (no per-frame AEAD, no app-level key).
- Must not change: the only authentication is the Android LE Secure Connections bond; the app derives no key, stores no `pairingKey` and sends no proof (ADR-006, 2026-12-14).
- Must not change: no in-app PIN, code window, attempt counter, `pair_request`/`pair_reply`/`pair_proof`; the system dialog is the only ceremony (R37, R38).
- Must not change: `createBond()` is called on the `primary` by the rider's tap, never by the `companion` on its own; the system dialog must appear because the rider acted.
- Boundary: identity is checked here, at session start, by the peer address from the link plus `hello.deviceId`; a mismatch answers `ack(5 peer-identity-mismatch)` and keeps the stream closed.
- Boundary: the `announce` characteristic is not a frame and carries only a name (≤ 20 bytes, at most one write per second); it is used for the found-device line and never for identity.
- Boundary: auto-connect and restore after pairing are story 5; onboarding permissions and special access are story 6; the v2 schema is story 10.

## Verification

Gate **G3**, level **both**. The JVM proves the discovery state machine and the identity check; only the stand proves the OS bond and the radio.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-41, E01-REQ-42, INV-12 | Before bond, write to a frame characteristic and try to subscribe (`CCCD`); read the version characteristic | The OS refuses both the write and the `CCCD` subscription with `GATT_INSUFFICIENT_ENCRYPTION`; the version characteristic reads fine unpaired and carries public constants only | Stand run on two phones with coincide screenshots |
| R37, R38 | Walk the whole pairing flow and search both apps and the resources for a code screen | The only dialog is the Android passkey shown by the OS on both phones; no PIN screen, no window countdown, no attempt counter exists anywhere | Stand screenshots + grep for PIN/countdown strings |
| R40, R41, R42, R43 | Tap Connect on the primary with the bars in range | Discovery starts, each found device shows its name and address on the primary, the tap opens the system bond dialog on both phones, and the bars show «ждём подтверждения на основном телефоне» for the duration | Stand run + screenshots |
| R39 | Tap Connect on the companion with a paired primary in range | The companion connects to the bonded primary without showing a code; `hello` follows the bond | Stand run |
| R44, R45, R46 | Tap Connect with a permission missing, with Bluetooth off, and with a permanent denial | The system permission dialog appears, Bluetooth off raises the system enable request, and a permanent denial opens the app settings screen instead of a dead end | Stand run on both phones |
| R47, R48, R49, R50 | Let a discovery run to 30 s with no device, then tap Retry | Progress and elapsed seconds are visible, no search button ignores taps (the action is disabled or turns into a stop), an explicit empty result appears at 30 s, and Retry starts a new discovery | JVM state-machine test + stand run |
| `INV-20`, identity | Connect from a peer whose address or `hello.deviceId` is not the recorded one | `ack(5 peer-identity-mismatch)`, no stream opens, the bars show «это не та пара», and the pairing record is untouched | JVM unit test on the identity check + stand variant |
| `announce` | Read the pre-bond characteristic and its rate | Payload is `[len][name ≤ 20]`, at most one write per second, nothing else; after bond it is ignored for identity | Stand run with an external GATT reader |

Verify: on the stand one Connect tap on the primary finds the bars, shows name and address, and opens the system passkey dialog on both phones with no in-app code anywhere; a foreign peer or a foreign `deviceId` is refused with `ack(5)`; Bluetooth-off and permission-denied paths end in system screens — with `adb` output from both phones in the PR.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones for the device rows.
- The pairing flow contains no in-app code, window or counter: a screen walk and a string grep both come out empty.
- Discovery covers progress with seconds, the 30 s timeout, the empty result and Retry, and no button ignores taps.
- The identity check answers `ack(5)` for a foreign address or `deviceId`, and the pairing record is never overwritten by a second pair.
- Bluetooth-off, missing-permission and permanent-denial paths end in system screens; no dialog blocks the ride screen (INV-5).
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Done when, Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R37..R50)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-20), section Deferred decisions and risks (OQ-14)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-6, Порядок сессии, Гейт данных, `ack`
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, section Decision
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Retired edition: the 2026-12-10 PIN-ceremony story (`e01-s04-pairing`: six-digit PIN, five-minute window, `pair_request`/`pair_reply`, `pair_proof`, three strikes) is cancelled 2026-12-14 by decision OQ-14 and INV-20 — one pairing ceremony, the Android system bond. Its build plan was removed together with the edition and remains in git history; this story starts from an empty plan.
- Decision: 2026-12-14 — pairing starts GATT-first, bond second: discovery shows the device, the tap on the primary calls `createBond()`, and the system passkey appears on both phones; the companion never calls `createBond()` itself (ADR-006).
- Assumption: the discovery must be shown on the primary with name and address, so the pre-bond `announce` characteristic carries the name; if a vendor ROM hides the address until bond, the row shows the name and the address until the OS provides it.
- Extra check beyond the criteria (high risk): pair the phones after forgetting the bond on both, and repeat the flow with a third already-bonded phone present, so the result list cannot bond the wrong device.
- Assumption: the `ack` status for a foreign peer is `5 peer-identity-mismatch` in schema v2 (story 10), so no crypto lands in this story at all.
