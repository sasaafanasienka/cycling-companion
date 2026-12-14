---
tracker_id: ""
id: 10
type: story
title: "Protocol schema v2: ten types without the pairing frames"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-16", "E01-REQ-17", "R37", "R38"]
okrs: []
invariants: ["INV-2", "INV-20", "E01-INV-3"]
context: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md"]
after: [2]
refined: true
hitl: false
risk: high
---

# Protocol schema v2: ten types without the pairing frames

## Description

`:protocol` moves to major 2 (`0x20`): `pair_request`, `pair_reply` and `pair_proof` and the whole app-level crypto layer are deleted, the registry shrinks to ten types (5 CONTROL, 3 EVENT, 2 STREAM), `protocol/SCHEMA-v2.md` becomes the canonical registry and the 17 mandatory golden vectors are reissued for v2. The two apps stop referencing the deleted payload types, and G2 stays green on the new schema without a device.

## Requirements

- **E01-REQ-16 — Version byte:** WHEN `:protocol` encodes a frame, it shall write the schema version into byte 0 as major and minor nibbles.
- **E01-REQ-17 — Ten types:** `protocol/SCHEMA-v2.md` shall define exactly ten frame types with the registry type bytes.
- **R37 — System pairing only:** The system shall pair the two devices only through the Android system bond dialog.
- **R38 — No in-app code:** The system shall not show an in-app pairing code, a code window, or an attempt counter.

## Invariants & Boundaries

- Binding invariants: `INV-2` (versioned frames), `INV-20` (one pairing ceremony), `E01-INV-3` (no per-frame cipher and no app-level key).
- Must not change: the four-byte header `version, type, seq, flags`, little-endian fields, the fixed sizes of ADR-004 (`telemetry` and `position` exactly 20 bytes, the small frames at most 20, bulk at most 180) and the fragmentation rules of `attPayload − 6`.
- Must not change: `hello` stays 19 bytes; `ack` keeps its 7 bytes with statuses 0..5 where 5 is `peer-identity-mismatch`.
- Must not change: `:protocol` still imports no `android.*`/`androidx.*`, no logger, no clock, no randomness source and holds no journal.
- Boundary: the ten types are `telemetry`, `position`, `ack`, `hello`, `time_sync`, `notification`, `icon`, `media_metadata`, `media_command`, `ride_control`; CONTROL is `hello`, `time_sync`, `ack`, `media_command`, `ride_control`, EVENT is `notification`, `icon`, `media_metadata`, STREAM is `telemetry`, `position`.
- Boundary: the queue code in the apps keeps its three classes; only the type membership loses the deleted frames (story 3's rules do not change).
- Boundary: the vector 11 additivity case (`notification` with `event = call`) encodes and decodes here; the UI behaviour of that event is E02/E04's.

## Verification

Gate **G2**, level **jvm**. The 17 mandatory vectors of schema v2 replace the v1 set.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-16 | Encode one fixed input per type | Byte 0 is `0x20` for every type; `Version` reports major 2 / minor 0 | Golden vectors 1–10 |
| E01-REQ-17 | Read `protocol/SCHEMA-v2.md` and the registry enum | Exactly ten type bytes, no `0x30`/`0x31`/`0x32` anywhere; `SCHEMA-v1.md` remains as a history file and no code reads it | Registry test + grep |
| R37, R38 | Search `:protocol` and both apps for the ceremony | No `pair_request`, `pair_reply`, `pair_proof`, `pairingKey`, PIN, window or attempt counter; the app modules compile after the payload types are removed | grep + full build |
| E01-INV-3 | Search `:protocol` for crypto | No HKDF, PBKDF2, HMAC, ECDH or key-confirmation class; nothing derives or wraps a pairing key | grep + purity scanner |
| E01-REQ-16, E01-REQ-32 | Feed a v1 frame (`0x10`), an unknown type `0x7F`, a frame above 180 bytes and a `0x00` first byte | `UnsupportedVersion` for v1 (no silent parse, version-mismatch state), `UnknownType` with `unknown_type`, `Oversize` with `oversize`, discard for `0x00` | Vectors 13–16 |
| Additivity | `notification` with `event = call (5)` next to `event = posted (1)` | Exactly one byte differs, length and layout unchanged; a reader that does not know 5 shows the posted form and counts `unknown_event` | Vector 11 |
| Fragmentation | `media_metadata` at MTU 23 | Ten fragments, `FRAGMENT_START` on each, reassembly by `(type, messageId)`; a lost fragment is rejected whole | Vector 12 + lost-fragment test |
| UTF-8 | A string cut on a CJK/emoji boundary | Truncation lands on a code point, the result is valid UTF-8 | Vector 17 |

Verify: `gradlew.bat :protocol:test` is green with the 17 v2 vectors, a v1 frame is refused as `UnsupportedVersion`, the registry has exactly ten types and no pairing frame, and the purity scanner still fails on one `android.` import — G2 on schema v2.

**Done when**

- `protocol/SCHEMA-v2.md` is the canonical registry with exactly ten types, and `SCHEMA-v1.md` stays as history only.
- The 17 v2 golden vectors pass, including the v1 rejection, the additivity case and the ten-fragment `media_metadata`.
- The three pairing frames and the crypto classes are gone from `:protocol`, and both apps compile without them.
- The purity scanner and `lint` are green; `gradlew.bat test` is green through the wrapper, with no version literal added.
- Nothing in the schema reuses a type byte: `0x30`–`0x32` stay retired.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Requirements (Каталог кадров v2), Done when
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R37, R38)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-20)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections Frame catalog v2, Приоритеты и частота, Операционный конверт (G2, 17 векторов)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, section Decision

## Notes

- Decision: 2026-12-14 — major 2 without a compatibility path: v1 never shipped, so a v1 frame is refused as `UnsupportedVersion` and the companion shows the version-mismatch state instead of parsing it (ADR-005, AD-6).
- Decision: 2026-12-14 — the type bytes `0x30`, `0x31`, `0x32` are retired and never reused; the registry keeps the gap so a future type cannot inherit a pairing meaning.
- Assumption: `protocol/SCHEMA-v1.md` stays in the repository as the v1 record of the built story 1.2; nothing at runtime reads it and the canonical file is `SCHEMA-v2.md`.
- Extra check beyond the criteria (high risk): build both apps from a clean checkout after the deletion, so no stale import or generated file keeps the removed payload classes alive.
