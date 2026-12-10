---
tracker_id: ""
id: 2
type: story
title: "Frame contract v1: thirteen types, codec and golden vectors"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-16", "E01-REQ-17", "E01-REQ-18", "E01-REQ-19", "E01-REQ-20", "E01-REQ-21", "E01-REQ-22", "E01-REQ-23", "E01-REQ-24", "E01-REQ-25", "E01-REQ-26", "E01-REQ-27", "E01-REQ-28", "E01-REQ-29", "E01-REQ-30", "E01-REQ-31", "E01-REQ-32", "E01-REQ-33"]
okrs: []
invariants: ["INV-2", "E01-INV-2"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md"]
after: [1]
refined: true
hitl: false
risk: high
---

# Frame contract v1: thirteen types, codec and golden vectors

## Description

`:protocol` gains the canonical registry `protocol/SCHEMA-v1.md`, the `Frame`/`FrameCodec` pair, the payload layouts of the thirteen types and the bulk fragmenter with its reassembly. Golden vectors pin the bytes, so every later story writes and reads frames through a contract that is already proven on the JVM without a phone.

## Requirements

- **E01-REQ-16 — Version byte:** WHEN `:protocol` encodes a frame, it shall write the schema version into byte 0 as major and minor nibbles.
- **E01-REQ-17 — Thirteen types:** `protocol/SCHEMA-v1.md` shall define exactly thirteen frame types with the registry type bytes.
- **E01-REQ-18 — Telemetry size:** `:protocol` shall encode every `telemetry` frame in exactly 20 bytes.
- **E01-REQ-19 — Position size:** `:protocol` shall encode every `position` frame in exactly 20 bytes.
- **E01-REQ-20 — Small frames:** `:protocol` shall cap `ack`, `hello`, `time_sync`, `media_command` and `ride_control` at 20 bytes.
- **E01-REQ-21 — Message ceiling:** `:protocol` shall reject every frame or assembled message longer than 180 bytes.
- **E01-REQ-22 — Bulk fragmentation:** WHEN a bulk message exceeds the negotiated ATT payload, `:protocol` shall split it into chunks of `attPayload − 6` bytes.
- **E01-REQ-23 — Fragment identity:** `:protocol` shall mark every fragment of one message with a shared `messageId` and an increasing `fragmentIndex`.
- **E01-REQ-24 — Reassembly key:** WHEN a fragment arrives, the receiver shall assemble fragments by frame type and `messageId`.
- **E01-REQ-25 — Fragment timeout:** IF a fragmented message waits 400 ms without its next fragment, THEN the receiver shall discard the whole message.
- **E01-REQ-26 — No partial payload:** IF a message stays incomplete, THEN the `companion` shall not render any part of that message.
- **E01-REQ-27 — Unknown type:** WHEN the receiver decodes an unknown type, it shall return `UnknownType` and increment the `unknown_type` counter.
- **E01-REQ-28 — Unknown major:** WHEN the receiver decodes an unknown major version, it shall discard the frame and send at most one `hello` per 5 s.
- **E01-REQ-29 — Missing version:** IF byte 0 is outside `0x1x`, THEN the receiver shall discard the frame before any business logic runs.
- **E01-REQ-30 — Version mismatch:** IF the version ranges do not overlap, THEN the `companion` shall show the version-mismatch state and keep the ride screen reachable.
- **E01-REQ-31 — Malformed input:** WHEN the receiver decodes malformed bytes, it shall return a `DecodeResult` value and never throw into the GATT callback.
- **E01-REQ-32 — Oversize frame:** WHEN a frame is longer than its declared maximum, the receiver shall discard it and increment the `oversize` counter.
- **E01-REQ-33 — UTF-8 truncation:** WHEN `:protocol` truncates a bulk string, it shall cut at a character boundary.

## Invariants & Boundaries

- Binding invariants: `INV-2` (versioned frames), `E01-INV-2` (contract purity).
- Must not change: `:protocol` imports no `android.*`/`androidx.*`, no logger, no clock and no randomness source; time, bytes and `SecureRandom` arrive as arguments.
- Must not change: the four-byte header `version, type, seq, flags`, little-endian fields, and the frozen 19-byte `hello`.
- Boundary: `pair_proof` is defined here as a registry type with its 28-byte payload; the handshake that uses it is story 4.

## Verification

Gate **G2**, level **jvm** (`:protocol:test`). The mandatory vector set of the contract: one hex dump per type, `pair_proof` at 28 bytes of payload and 32 bytes with the header, round-trip for every type, length bounds at 0, 20, 21 and a synthetic 180/181 pair that checks only the length gate rather than a real frame shape, bad first bytes `0x00`/`0x20`/`0xFF`, unknown type `0x7F`, unknown major `0x20`, fragmentation of the widest valid bulk frame — 136 bytes, ten fragments at `attPayload` 20 — and a lost fragment, UTF-8 truncation of Cyrillic and emoji. Fragment chunks are `attPayload − 6` bytes — four header bytes plus the two-byte `[messageId][fragmentIndex]` header sit inside the frame — so at MTU 23 a fragment carries 14 data bytes and one message holds at most 16 fragments; the 180-byte ceiling stays a gate above the widest valid frame, never a target shape.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-16, E01-REQ-17 | Encode one fixed input per type; read `SCHEMA-v1.md` | Byte 0 is `0x10`; the registry lists exactly thirteen type bytes and the codec knows each one | Golden hex vectors per type |
| E01-REQ-18, E01-REQ-19, E01-REQ-20, E01-REQ-21 | Encode the smallest and largest input per type; add a synthetic 181-byte frame | `telemetry` and `position` are exactly 20 bytes, the five small frames at most 20, and the synthetic 181 bytes are rejected by the length gate | Length assertions |
| E01-REQ-22, E01-REQ-23, E01-REQ-24 | The widest valid bulk frame, 136 bytes (`media_metadata` at 48/48/32), at `attPayload` 20, then reassemble | Ten fragments of 14 data bytes share one `messageId` with an increasing `fragmentIndex`, and reassembly by type and `messageId` returns the original | Loopback in test |
| E01-REQ-17, E01-REQ-21, E01-REQ-32 | `media_metadata` filled to its caps of 48/48/32 bytes for player, title and artist | Payload 132 bytes including `state` and the three length bytes and a frame of 136 bytes; a longer `media_metadata` frame is rejected as oversize | Length assertions and a negative decode |
| E01-REQ-25, E01-REQ-26 | Drop one fragment of a two-fragment message and wait 400 ms | The whole message is discarded and no partial payload is returned | Negative test with a fake clock |
| E01-REQ-27, E01-REQ-28, E01-REQ-31, E01-REQ-32 | Unknown type `0x7F`, unknown major `0x20`, truncated bytes, a frame above the declared maximum | `UnknownType`, `UnsupportedVersion`, `Malformed` and `Oversize` come back as values; no exception reaches the caller; counters increment | Table-driven decode test |
| E01-REQ-29 | First byte `0x00`, `0x20`, `0xFF` | The frame is discarded before any business logic runs | Decode test |
| E01-REQ-33 | Strings that end mid-character in Cyrillic and in an emoji | Truncation lands on a character boundary and the result is valid UTF-8 | Encoding test |
| E01-INV-2 | Import scan of `protocol/src/main` | Zero `android.*`/`androidx.*` imports; the scan fails the build when one appears | `check` scanner |

Verify: `gradlew.bat :protocol:test` is green on a machine with no device and the purity scanner in `check` fails on a single `android.` import, so G2 is the fact that pins the thirteen-type registry.

**Done when**

- `protocol/SCHEMA-v1.md` carries the thirteen types, their direction, size and offsets, and the codec matches it byte for byte.
- `:protocol:test` holds hex vectors for all thirteen types plus the fragmentation, versioning, oversize and UTF-8 cases listed above.
- Round-trip `decode(encode(x)) == x` holds for every type, and no decode path throws.
- The purity scanner runs in `check` and fails on a platform import in `protocol/src/main`.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper with no new version literal.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Done when, Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Каталог кадров v1), Chunky story slice map
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections Frame catalog v1, Общий заголовок, MTU и фрагментация, Версии и неизвестные кадры
- architecture — _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md, section Decision (`media_metadata` поля 48/48/32)

## Notes

- Assumption: fragment data per chunk follows the architecture spine (4-byte header plus 2-byte `[messageId][fragmentIndex]`, so 14 data bytes at MTU 23), one message holds at most 16 fragments, and the whole-message ceiling stays 180 bytes.
- Decision: 2026-12-10 — `E01-REQ-22` reads `attPayload − 6` and the `− 2` wording is retired: four header bytes plus the two-byte fragment header sit inside the frame, so MTU 23 gives 14 data bytes per fragment. Requirement, contract, ADR-004 and the implementation now say one thing.
- Decision: 2026-12-10 — the bulk ceiling is pinned by the widest valid payload: `media_metadata` at 48/48/32 bytes is a 132-byte payload, a 136-byte frame and ten fragments at MTU 23. The 180/181 case is synthetic: it exercises the length gate only, because no valid v1 frame reaches it.
- Decision: 2026-12-10 — the golden-vector table in the contract is normative: a vector that is hard to write is a registry bug, not a test to relax.
- Extra check beyond the criteria (high risk): decode a frame captured from a hex dump of a real `telemetry` write on the stand in story 8 and compare it with the vector, so the JVM contract and the wire agree.
