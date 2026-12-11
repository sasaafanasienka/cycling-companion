---
tracker_id: ""
id: 4
type: story
title: "Pairing by PIN with a proof-gated stream"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-41", "E01-REQ-42", "E01-REQ-43", "E01-REQ-44", "E01-REQ-45", "E01-REQ-46", "E01-REQ-47", "E01-REQ-48", "E01-REQ-49", "E01-REQ-50", "E01-REQ-51", "E01-REQ-98", "E01-REQ-99", "E01-REQ-100", "E01-REQ-101"]
okrs: []
invariants: ["INV-12", "INV-6", "E01-INV-3"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md"]
after: [3]
refined: true
hitl: true
risk: high
---

# Pairing by PIN with a proof-gated stream

## Description

Two phones pair once: the primary shows a six-digit PIN and opens a five-minute window, the OS runs the encrypted passkey bond, and `pair_request`/`pair_reply` derive a `pairingKey` that the Keystore wraps. Every later session is opened by one `pair_proof` right after `hello`, and the stream stays closed until the tag verifies — a person runs the two-phone stand for bond, wrong PIN and restart without a PIN.

## Requirements

- **E01-REQ-41 — Protected characteristics:** The `primary` shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- **E01-REQ-42 — Discovery characteristic:** The `primary` shall expose the version characteristic without encryption and with public constants only.
- **E01-REQ-43 — Six-digit PIN:** WHEN the rider starts pairing, the `primary` shall generate a six-digit PIN and show it on screen.
- **E01-REQ-44 — Five-minute window:** WHEN the rider starts pairing, the `primary` shall keep the pairing window open for 5 minutes.
- **E01-REQ-45 — PIN bound into the key:** `:protocol` shall derive `pairingKey` from the PIN, both ephemeral P-256 keys and both `deviceId` values.
- **E01-REQ-46 — Keystore wrapping:** The `primary` shall store `pairingKey` wrapped by a non-exportable `AndroidKeyStore` AES/GCM key.
- **E01-REQ-47 — Wrong PIN:** IF the `pair_request` proof does not match, THEN the `primary` shall answer with `pair_reply(status=1)`.
- **E01-REQ-48 — Three strikes:** WHEN the third pairing or proof attempt fails, the `primary` shall close the pairing window.
- **E01-REQ-49 — Pair once:** WHEN a `pair_proof` tag verifies against the stored `pairingKey`, the `primary` shall start the stream without asking for a PIN.
- **E01-REQ-50 — Lost bond:** IF the OS bond is missing, THEN the `companion` shall show the pair-again state while the `primary` sends no frame.
- **E01-REQ-51 — PIN hygiene:** The system shall not write the PIN, `pairingKey` or `proof` to the journal or to any log.
- **E01-REQ-98 — Proof frame:** `:protocol` shall define the `pair_proof` frame as type `0x32` with a 28-byte payload.
- **E01-REQ-99 — Proof after hello:** WHEN the link connects, the `companion` shall send one `pair_proof` immediately after `hello`.
- **E01-REQ-100 — Stream gated by the proof:** WHILE the pair is unconfirmed, the `primary` shall send no `telemetry` or `position` frame.
- **E01-REQ-101 — Bad proof:** IF the `pair_proof` tag does not verify, THEN the `primary` shall reject the session and keep the stream closed.

## Invariants & Boundaries

- Binding invariants: `INV-12` (encrypted link before the first frame), `INV-6` (local only), `E01-INV-3` (no per-frame AEAD).
- Must not change: `hello` stays frozen at 19 bytes; the proof rides in `pair_proof` (`0x32`), never in `hello` and never as a grown fixed frame.
- Must not change: no per-frame cipher in `:protocol`, no PIN compared as a string, no key in `SharedPreferences` in the clear.
- Must not change: while the pair is unconfirmed the `primary` sends none of the five gated frames — `telemetry`, `position`, `notification`, `media_metadata` and `icon`; `icon` is gated like `media_metadata`, because cover art reveals what the rider is playing.
- Boundary: the checks run in one order — peer identity, then the tag, then the `sessionId` — and no later check runs when an earlier one fails.
- Boundary: `pair_proof` fragments only when `attPayload` is below 32 bytes, and its tag is verified only on the reassembled message.
- Boundary: the onboarding explanation of the two pairing steps is story 6; here the PIN screen and the window belong to the primary app.

## Verification

Gate **G3**, level **both**. JVM proves the primitives and the gate logic; only the stand proves the OS bond and the radio.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-41, INV-12 | No OS bond yet: start both apps and let the companion subscribe on its own, then bond the phones through the OS settings | The app never writes a frame before the bond — `send()` returns `NotConnected` first — and the OS refuses the CCCD write on the subscribe with `GATT_INSUFFICIENT_ENCRYPTION`; the companion screen shows «Система отклонила запись до шифрования — нужно спаривание» and the app raises no pairing dialog; after the OS bond the screen moves on and the link carries frames | Stand check with two phones: companion screenshots before and after the bond plus the OS Bluetooth settings; `dumpsys` does not expose the ATT status, so it is not the evidence |
| E01-REQ-42 | An external GATT client (nRF Connect) scans by service UUID `5f0c1e01-9d7a-4f2e-8b41-2c5a1d3e7a10` and connects without bonding | The discovery characteristic read returns exactly the public ASCII `velocompanion/1.0`; writing `00` to the frame characteristic fails with `GATT_INSUFFICIENT_ENCRYPTION` (8) | Stand check with two phones and nRF Connect; scanning by device name finds nothing, because the advertisement carries the adapter name |
| E01-REQ-43, E01-REQ-44 | Rider starts pairing | A six-digit PIN appears on the primary, `pair_request` is accepted for 5 minutes and refused as `not-ready` after | Device run, with a clock check |
| E01-REQ-45, E01-REQ-98 | Fixed PIN, ephemeral keys and device ids in `:protocol:test` | HKDF (RFC 5869) and PBKDF2 vectors match; `pair_proof` encodes to 32 bytes with a 28-byte payload and the field offsets of the registry | Golden vectors |
| E01-REQ-47, E01-REQ-101 | Wrong PIN, then a `pair_proof` with a corrupted tag | `pair_reply(status=1)` and `ack(status=5)`; no `telemetry` or `position` leaves the primary | Unit test on `PairingCoordinator` + device run |
| E01-REQ-101 | A `pair_proof` whose `sessionId` is below the stored value, then one equal to it with a valid tag and a fresh `nonce` | `<` gives `ack(6 replay)` and the pair is invalidated; `==` gives an idempotent `ack(0)` with the record untouched and the failure counter unchanged | JVM unit test on `PairingCoordinator` — the stand cannot show it without a second phone |
| E01-REQ-101 | `hello` with a foreign `deviceId`, and a connection from an address absent from the pairing record | The companion issues no tag, the primary answers `ack(7 peer-identity-mismatch)`, the record stays intact, and the attempt counts toward the three | JVM unit test on `PairingCoordinator`; the stand variant needs a second phone |
| E01-REQ-101 | A `pair_proof` with a valid tag presented by a peer whose address or `deviceId` is not the recorded one | The answer is `ack(7)`, never `ack(0)`: peer identity is checked before the tag, and the record is untouched | JVM unit test on `PairingCoordinator` |
| E01-REQ-101 | A `pair_proof` with a corrupted tag **and** a stale `sessionId` | The answer is `ack(5)`, never `ack(6)`: the tag is verified before the `sessionId` | JVM unit test — the order is proven without a radio, so no stand row is claimed for it |
| E01-REQ-46, E01-REQ-51 | Inspect app files and the journal after a successful pair | `pairingKey` exists only wrapped by the Keystore, and no line holds the PIN, the key, the `proof` or the `tag` | Device file check + journal grep |
| E01-REQ-48 | Three failed attempts inside one window | The window closes, a new `pair_request` gets `pair_reply(status=2)`, and only the rider on the primary can reopen it | Device run |
| E01-REQ-49, E01-REQ-99, E01-REQ-100 | Reboot both phones, start both apps | `hello`, then one `pair_proof`, then `ack(ok)`, then the stream; no PIN is asked, exactly one confirmation per link, and no confirmation and no frames before `ack(0)` | Device run + journal |
| E01-REQ-50 | Remove the OS bond, keep the app data | The companion shows the pair-again state and the primary stays silent | Device run |
| E01-REQ-98 fragment case | `pair_proof` at `attPayload` 20 | Two fragments, reassembled before the tag check; a lost fragment is rejected whole | JVM fragment test |

Verify: on the stand with two phones, before the bond the companion's subscribe is refused by the OS and its screen says so, the discovery characteristic answers only public constants to an outside reader, a wrong PIN and a bad tag both leave the stream silent, a restart streams without a PIN, and three failures close the window; a repeated proof with the same `sessionId` recovers with `ack(0)` instead of forcing a new PIN pairing — G3, with `adb` output from both phones in the PR and the peer-identity and ordering rows proved on the JVM.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones for the device rows.
- `pairingKey` derivation, `proof`, `pair_proof` and the three-strike counter are covered by `:protocol:test` and `PairingCoordinator` unit tests.
- The check order peer identity → tag → `sessionId`, the `ack(7)` peer mismatch and the idempotent `==` repeat are covered by JVM tests, and the PR names which rows needed the second phone.
- The stream is provably closed until the tag verifies, on loopback and on the stand.
- The journal records `pair_result` and `pair_proof_result` without PIN, key, `proof` or `tag`.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Done when, Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Сопряжение и шифрование), Journeys and flows (E01-UJ-1, E01-UJ-4)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-6, Порядок сессии и гейт данных, pair_proof
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md, section Decision
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Assumption: PBKDF2-HMAC-SHA256 runs 210 000 iterations with a 16-byte per-pair salt, as the architecture assumption AS-2 states; the count is written into `SCHEMA-v1.md`.
- Assumption: the `ack` status codes are the registry ones — 2 `not-ready`/`window-closed`, 5 `proof-rejected`, 6 `replay`, 7 `peer-identity-mismatch` — and the companion shows "пара не подтверждена" after three negative `ack`s instead of retrying.
- Decision: 2026-12-11 — replaces the 2026-12-10 note: a stale `sessionId` no longer invalidates the pair by itself. The checks run in one order — peer identity, then the tag, then the `sessionId`; `<` yields `ack(6 replay)` and invalidates the pair, `==` with a valid tag yields an idempotent `ack(0)` with the record untouched and the failure counter unmoved, `>` is accepted and stored; refusals 5, 6 and 7 count toward the three, an idempotent repeat does not. A lost `ack(ok)` therefore costs one repeat, not a re-pair by PIN (ADR-006, "Проверка и гейт").
- Decision: 2026-12-11 — `E01-REQ-100` names two frames while AD-6's data gate covers five; this story enforces the five-type gate at the pair check and owns only the `telemetry` and `position` producers, the `notification`, `media_metadata` and `icon` pipelines land in E04 and E05.
- Extra check beyond the criteria (high risk): pair with a phone whose clock is wrong by hours, so nothing in the handshake depends on wall time — only monotonic values and the stored `sessionId` matter.
