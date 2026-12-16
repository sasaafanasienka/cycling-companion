---
tracker_id: ""
id: 9
type: story
title: "Session journals and the OKR-1 and OKR-4 measurement"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-90", "E01-REQ-91", "E01-REQ-92", "E01-REQ-93", "E01-REQ-94", "E01-REQ-95", "E01-REQ-96", "E01-REQ-97", "E01-REQ-102", "E01-REQ-103", "E01-REQ-104", "E01-REQ-109"]
okrs: ["OKR-1", "OKR-4"]
invariants: ["INV-7", "INV-6", "E01-INV-5"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md"]
after: [7, 8, 14]
refined: true
hitl: true
risk: medium
---

# Session journals and the OKR-1 and OKR-4 measurement

## Description

Both phones write their own journal in one line format keyed by `sessionId`, rotate it as a ring, count the drops, and let the tester export the file by hand. One sample of 20 rides and 20 cold starts then yields both bands: the share of rides without a manual reconnect and the p95 gap from `session_start` to `first_frame`.

## Requirements

- **E01-REQ-90 — Journal format:** The `primary` shall write session lines as `ts|event|key=value` into a rotating ring of three 2 MB files.
- **E01-REQ-91 — Metadata only:** The journal shall record frame types, identifiers, delays, link states and drop counters.
- **E01-REQ-92 — Manual export:** WHEN the tester exports a journal, the application shall share its own journal file through a share intent.
- **E01-REQ-93 — Reconnect event:** The `primary` shall write one `reconnect` event for each manual reconnection in a ride.
- **E01-REQ-94 — Session start mark:** WHEN a cold start begins, the `primary` shall write a `session_start` mark for the new `sessionId`.
- **E01-REQ-95 — Drop counters:** The `primary` shall record the `unknown_type`, `bad_version`, `oversize` and `fragment_timeout` counters.
- **E01-REQ-96 (OKR-1) — Passable band:** WHEN the ride log holds 20 rides, the record shall show at least 80% without a manual reconnection.
- **E01-REQ-97 (OKR-4) — Cold-start band:** WHEN the log holds 20 cold starts, the p95 gap from `session_start` to `first_frame` shall not exceed 4 s.
- **E01-REQ-102 — Companion journal:** The `companion` shall write its own journal in the same `ts|event|key=value` format and rotation as the `primary`.
- **E01-REQ-103 — One session id:** Both applications shall tag every journal line of one ride with the same `sessionId`.
- **E01-REQ-104 (OKR-4) — First frame mark:** WHEN the first `telemetry` frame arrives, the `companion` shall write a `first_frame` mark for that `sessionId`.
- **E01-REQ-109 — Companion adopts the session id:** WHEN the companion receives `ride_session`, it shall tag every ride journal line with that 64-bit `sessionId` and never derive one itself.

## Invariants & Boundaries

- Binding invariants: `INV-7` (no telemetry), `INV-6` (local only), `E01-INV-5` (journal outside the contract).
- Must not change: `:protocol` holds no journal format, writer or file access; the format lives in one specification and in a golden-line test in both apps.
- Must not change: no line carries PIN, key, `proof`, `tag`, notification text, contact names or coordinates; export is manual and local.
- Boundary: the ride events themselves come from stories 4, 5, 7 and 8; this story adds the writers, the format, the counters, the export and the measurement.
- Boundary: the `ride_session` CONTROL frame, the schema v2.1 registry and the `hello` range are story 1.14 (`e01-s11-ride-session-frame`); this story consumes the negotiated 64-bit id and never derives one from the pair record, telemetry, clocks or a local counter.
- Boundary: `session` is written as the 16-lowercase-hex form of the received id; `session=none` is only for link-level lines outside a ride and those lines are not merged.
- Boundary: no analytics, no crash reporting, no upload — the two files leave the phones only by the tester's share action.

## Verification

Gate **OKR-1** (with the `OKR-4` band on the same sample), level **both**. The format is proven on the JVM; the numbers come only from the stand.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-90, E01-REQ-91, E01-REQ-95, E01-REQ-102 | A recorded session on both phones | One line per event with time, monotonic stamp, device, `session` as 16 hex digits and `k=v` pairs; three-file ring of 2 MB each; drop counters appear when a bad frame is injected | Golden-line test + journal read |
| E01-REQ-92 | Tester taps export | The app shares its own journal file through a share intent, with no upload target added | Device run |
| E01-REQ-93, E01-REQ-94, E01-REQ-103, E01-REQ-104 | A cold start, then a manual reconnect in the same ride | `session_start` on the primary, `first_frame` on the companion, one `reconnect` for the manual action, and one `session` across both files | Two journal files merged by `session` |
| E01-REQ-103, E01-REQ-109 | A mid-ride reconnect and a companion cold start mid-ride | Both files keep one 16-hex `session`; `session_start` appears once on the primary and `first_frame` at most once per session per companion process; reconnect lines carry the same `session` | Loopback/JVM test + merged journal |
| E01-REQ-103, E01-REQ-109 | A cold-started primary mid-ride | The companion closes the old session (`ride_end` under the old `session`) and opens the new one; the new id is never derived from the pair record, telemetry, clocks or a local counter | Loopback/JVM test |
| E01-REQ-103, E01-REQ-109 | A v2.0 primary sends no `ride_session` | The companion displays and streams the ride, writes no ride-scoped journal lines and invents no id | Loopback/JVM test |
| E01-REQ-109 | A duplicate `ride_session` with the same id, then a different id while a session is open | The same id is a no-op; a different id closes the previous session (`ride_end`) and opens the new one | JVM test |
| Link-level lines | A line outside any ride (e.g. bond or identity event) | The line carries `session=none` and is excluded from the ride merge | Golden-line test |
| E01-REQ-96 (OKR-1) | 20 rides on the stand | At least 80% of rides carry no `reconnect` event | Merged journal record |
| E01-REQ-97 (OKR-4) | 20 cold starts on the stand | p95 from `session_start` to `first_frame` at 4 s or less, recomputed through the `time_sync` offset | Merged journal record |
| PII check | A ride with an incoming notification and a pair handshake | No notification text, contact name, coordinate, PIN, key or tag appears in either file | Test scan of both files |

Verify: two files per ride merge by `session` (the 16-hex id adopted from `ride_session`), 20 rides show at least 80% without a manual reconnect, and 20 cold starts show p95 from `session_start` to `first_frame` at 4 s or less — the PR carries both bands plus the merged files.

**Done when**

- Each requirement above passes at its level, and the PR carries 20 ride records and 20 cold-start records with both journal files per ride.
- One golden line is byte-identical in the primary and the companion module, and the PII scan finds nothing.
- The `session` field is the 16-lowercase-hex id adopted from `ride_session`; `session=none` appears only on link-level lines outside a ride, and the companion writes no ride lines without an id.
- Same `session` in both files across a mid-ride reconnect and a companion cold start; a new ride or a cold-started primary gets a new id; no id is derived locally.
- The two OKR bands are written into the PR with the arithmetic: the share without a reconnect and the p95 gap recomputed through the `time_sync` offset.
- `:protocol` still contains no journal code, and the format lives in one specification (`docs/journal-format-v1.md`).
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections OKRs, Done when
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Журнал и замер OKR), Instrumentation
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections Журнал сессии: два писателя, один формат, Контракт индекса (`docs/journal-format-v1.md`)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md, sections Decision, Verification
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s11-ride-session-frame.md, sections Requirements, Verification
- policy — AGENTS.md, sections Policy, Corrections verified against the architecture spine

## Notes

- Assumption: the journal line is `wall|mono|device|session|event|k=v…` as the architecture spine writes it; the `ts|event|key=value` wording of the requirement is satisfied by that line, and the format specification states it once for both apps.
- Decision: 2026-12-10 — one sample serves both bands: 20 rides and 20 cold starts, `OKR-4` read from the companion's `first_frame.sinceStart`, `OKR-1` from the primary's `reconnect` count.
- Extra check beyond the criteria (medium risk, named anyway): rotate the ring past its three files and confirm the export still yields a readable, ordered file set, so a long session cannot silently lose the ride's start.
- Decision: 2026-12-16 — The per-ride `sessionId` is generated by `primary` at ride-session start as a random 64-bit value and announced to `companion` in the new CONTROL frame `ride_session` (`0x22`, schema v2.1, 12 bytes = header + payload `[sessionId:u64]` little-endian). `primary` writes `session_start` with that id and sends `ride_session` before the first `telemetry` and before every reconnect duplicate `telemetry`/`position`; `companion` adopts the received value as the journal `session` field (16 lowercase hex digits) and never derives one from the pair record, telemetry, `time_sync` or a local counter. Reconnect and `companion` cold start mid-ride keep the same id; a new ride or a cold-started `primary` gets a new id. This requires story `e01-s11-ride-session-frame` (protocol v2.1) before this story (ADR-015).
- Decision: 2026-12-16 — `session=none` is used only for link-level lines outside a ride; ride-scoped lines always carry `session=<id>`. If `ride_session` is absent (old `primary` v2.0), the `companion` still displays the ride but writes no ride-scoped journal lines. `first_frame` is the first `telemetry` of the session on the `companion`; OKR-4 uses the earliest `first_frame` per session converted by the `time_sync` offset.
