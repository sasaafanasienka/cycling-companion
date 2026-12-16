---
tracker_id: ""
id: 14
type: story
title: "Ride session id frame: schema v2.1 with eleven types"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-17", "E01-REQ-108"]
okrs: []
invariants: ["INV-2", "INV-20", "E01-INV-3"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "protocol/SCHEMA-v2.md"]
after: [8, 10]
refined: true
hitl: false
risk: high
---

# Ride session id frame: schema v2.1 with eleven types

## Description

Additive protocol change inside major 2: schema v2.1 adds the CONTROL frame `ride_session` (`0x22`, 12 bytes = 4-byte header + `[sessionId:u64]` little-endian). At the ride-session start `primary` generates one random 64-bit `sessionId` and sends it before the first `telemetry`; on every later live link during the same ride it resends the same value before the reconnect duplicate. New builds advertise the `hello` range 2.0..2.1, old v2.0 builds accept major 2 and drop `0x22` as an unknown type, and the registry grows to eleven types with an 18th golden vector. The companion stores the negotiated id for the journal story 1.9; this story writes no journal lines.

## Requirements

- **E01-REQ-17 — Eleven types:** `protocol/SCHEMA-v2.md` shall define exactly eleven frame types with the registry type bytes (the ten v2.0 types plus `ride_session` `0x22`, ADR-015).
- **E01-REQ-108 — Ride session announcement:** WHEN a ride session starts or a live link returns mid-ride, the primary shall send `ride_session` carrying the current 64-bit `sessionId` before any telemetry.

## Invariants & Boundaries

- Binding invariants: `INV-2` (versioned frames), `INV-20` (one pairing ceremony), `E01-INV-3` (no per-frame AEAD, no app-level key).
- Binding decisions: ADR-015 (`ride_session` is the only source of the per-ride `sessionId`; never derived), ADR-004 (fixed sizes, CONTROL queue), ADR-005 (additive minor within major 2).
- Must not change: the ten v2.0 frame layouts, lengths and semantics (existing frames stay at version `0x20`); `hello` stays 19 bytes; `:protocol` stays pure (no Android, I/O, clocks, randomness or journal); the 17 v2.0 golden vectors remain valid; type bytes `0x30`–`0x32` stay retired.
- Must not change: `ride_session` is a deterministic wire frame carrying a 64-bit value, not a security token; authentication stays the system bond (INV-12, INV-20); no app key, PIN or proof is added.
- Must not change: the journal format, journal writers, `docs/journal-format-v1.md`, the `session` hex form and the `first_frame`/`session_start` marks are story 1.9; this story only carries the id and exposes the primary's session id and the companion's adopted id.
- Boundary: the primary sends `ride_session` only after identity is confirmed and the link is `Live`; it is not part of the identity exchange and does not gate `hello` or `time_sync`.
- Boundary: `ride_session` is `primary → companion` only and needs no `ack`; a repeat of the same value is idempotent.
- Boundary: no app version bump, no release and no new dependency.

## Verification

Gate **G2**, level **jvm**. All checks are JVM/loopback; no physical stand is required.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-17 | Registry and `protocol/SCHEMA-v2.md` | Exactly eleven frame types; `ride_session` is type `0x22`, CONTROL, fixed 12 bytes; no `0x30`–`0x32` type; schema version 2.1 |
| E01-REQ-17 | Encode/decode `ride_session` | Byte layout is a 4-byte header with version `0x21` plus `[sessionId:u64]` little-endian; golden vector 18 matches byte for byte; round-trip preserves id 0 and `0xFFFF_FFFF_FFFF_FFFF`; length is always 12 |
| E01-REQ-17 | A v2.0 receiver gets `ride_session`; a v2.1 receiver gets v2.0 frames | The v2.0 receiver drops `0x22` as `UnknownType` with the `unknown_type` counter; the v2.1 receiver decodes both v2.0 (`0x20`) and v2.1 (`0x21`) frames; the 17 v2.0 vectors still pass |
| E01-REQ-17 | `hello` negotiation | New builds advertise range 2.0..2.1; a v2.0 peer negotiates effective 2.0 and receives no `ride_session`; two v2.1 builds negotiate 2.1; a pair of v2.0 builds still negotiates 2.0 |
| E01-REQ-108 | A ride session starts on `primary` | A random 64-bit id (injected generator in tests) is created once; `ride_session` is queued after identity confirmation and before the first `telemetry` |
| E01-REQ-108 | Mid-ride reconnect | Same id, no new id; on the new `Live` link `ride_session(current)` is sent before the reconnect duplicate `telemetry` and `position` |
| E01-REQ-108 | Cold-started `primary` mid-ride; new ride on the same link | A new process or a new ride generates a new random id; `ride_control(start)` while a session is already active creates no new id; `ride_control(end)` closes the session; the old id is never reused within the process |
| E01-REQ-108 | CONTROL queue refusal, pre-identity, repeat | A refused `ride_session` stays pending and retries on the next link state or tick, never lost; nothing is sent before identity is confirmed or before `Live`; a repeated same value is a no-op; `ride_session` is CONTROL and is not displaced by STREAM/EVENT |
| E01-REQ-108 | Cold-started `companion` mid-ride | After identity and the new live link the companion receives `ride_session` with the primary's current id and exposes the same id; a v2.0 primary sends none and the companion streams/displays without inventing an id |
| Purity / sizes | `:protocol` sources and hello/time_sync | No Android imports, randomness, clocks or I/O in `:protocol`; `hello` stays 19 bytes; the ten v2.0 frame lengths are unchanged |

Verify: `:protocol:test` passes 18 golden vectors and the eleven-type registry; the v2.0/v2.1 compatibility matrix and `hello` negotiation pass; a loopback ride sends `ride_session` before the first telemetry and before the reconnect duplicate, keeps one id across a reconnect and a companion cold start, and creates a new id on a new ride or a cold-started primary.

**Done when**

- `protocol/SCHEMA-v2.md` defines schema v2.1 with eleven types and `ride_session` (`0x22`, 12 bytes, CONTROL); the 18th golden vector and round-trip/boundary tests pass.
- `hello` advertises 2.0..2.1, a v2.0 receiver drops `0x22` as `unknown_type`, and the 17 v2.0 vectors remain valid.
- `primary` generates a random 64-bit id at ride-session start and sends `ride_session` before the first telemetry and before every reconnect duplicate; a refused CONTROL send is retried, not dropped; nothing is sent before identity or `Live`.
- A mid-ride reconnect and a companion cold start keep the same id; a new ride or a cold-started primary gets a new id; no code derives the id from the pair record, telemetry, `time_sync` or a local counter.
- The companion decodes and exposes the adopted id for story 1.9; journal code and format stay out of this story and out of `:protocol`.
- `gradlew.bat test`, `gradlew.bat lint` and the purity check are green through the wrapper; no new literal version and no app version bump.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Requirements (Каталог кадров v2 / Журнал и замер OKR), Done when (G2)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections Каталог кадров v2, Журнал сессии: два писателя, один формат, Операционный конверт (G2)
- protocol — protocol/SCHEMA-v2.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md, sections Requirements, Verification
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s09-journal-okr.md, sections Requirements, Verification
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s10-protocol-v2.md, sections Requirements, Verification

## Notes

- Decision: 2026-12-16 — ADR-015: `primary` generates the per-ride `sessionId` as a random 64-bit number (`SecureRandom` in app code, not in `:protocol`) at actual streamer start; it is not derived from the pair record, telemetry, `time_sync`, a clock or a local counter; it is not a secret (no auth semantics).
- Decision: 2026-12-16 — additive schema v2.1: `ride_session` type `0x22` at version `0x21`, 12 bytes, CONTROL, `primary → companion`; the ten v2.0 layouts are unchanged; `hello` range is 2.0..2.1; registry 11, vectors 18; v2.0 receivers drop `0x22` as unknown; a v2.1 primary sends only when the negotiated range includes 2.1.
- Decision: 2026-12-16 — order: on session start `ride_session` goes before the first `telemetry`; on every new `Live` while active it goes before the reconnect duplicate `telemetry`/`position`; a refused CONTROL enqueue stays pending and retries; a repeated value is a no-op; it does not gate `hello`/`time_sync`.
- Decision: 2026-12-16 — `ride_control(start)` while a session is active creates nothing; `ride_control(end)` closes the session; the next ride creates a new id; a cold-started primary starts a new ride with a new id.
- Boundary: E01-REQ-109 (the companion tags journal lines and never derives an id), the `session` 16-hex journal form and the `first_frame`/`session_start` marks are story 1.9; this story provides the id and the companion's adoption point.
- Extra check beyond the criteria (high risk): build from a clean checkout after the protocol/hello change and verify the 17 v2.0 golden vectors and both app builds remain green so shipped 0.4.x peers do not break.
