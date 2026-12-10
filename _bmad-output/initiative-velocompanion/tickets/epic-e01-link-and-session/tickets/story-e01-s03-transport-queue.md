---
tracker_id: ""
id: 3
type: story
title: "Transport seam, loopback and priority queue"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-34", "E01-REQ-35", "E01-REQ-36", "E01-REQ-37", "E01-REQ-38", "E01-REQ-39", "E01-REQ-40"]
okrs: []
invariants: ["INV-1"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md"]
after: [2]
refined: true
hitl: false
risk: medium
---

# Transport seam, loopback and priority queue

## Description

Both apps reach the link only through `FrameTransport`, and a loopback twin carries frames between two ends with configurable delay, loss and duplicates. One send queue per side orders CONTROL before STREAM, coalesces STREAM, throttles EVENT and drops stale frames — all of it provable on the JVM before a radio exists.

## Requirements

- **E01-REQ-34 — Transport seam:** Both applications shall reach the link only through the `FrameTransport` interface.
- **E01-REQ-35 — Loopback:** WHEN a test runs without devices, the applications shall use `LoopbackFrameTransport` with configurable delay, loss and duplicates.
- **E01-REQ-36 — Control priority:** WHILE the queue holds a CONTROL frame, the sender shall transmit it before any STREAM frame.
- **E01-REQ-37 — Stream coalescing:** WHILE two frames of the same STREAM type wait, the sender shall keep only the newest.
- **E01-REQ-38 — Event throttle:** The sender shall transmit at most one EVENT message per 500 ms.
- **E01-REQ-39 — Event overflow:** WHEN the EVENT queue holds five messages, the sender shall overwrite the oldest entry with the newest update.
- **E01-REQ-40 — Stream expiry:** IF a STREAM frame waits longer than 2 s, THEN the sender shall drop it.

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link).
- Must not change: `:protocol` stays free of coroutines and `Flow`; the transport interface and its queue live in each application, never in the contract module.
- Must not change: three classes only — CONTROL, EVENT, STREAM — with the frame membership the architecture spine lists.
- Boundary: a real BLE implementation of the seam is story 5; here only the interface, the loopback twin and the queue rules.

## Verification

Gate **G1**, level **jvm**. Tests run against `LoopbackFrameTransport` with a virtual clock, so nudging a threshold is visible immediately.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-34 | Search both apps for a link entry point | Every send and receive path takes `FrameTransport`; no call site touches a GATT characteristic directly | Import and call-site scan |
| E01-REQ-35 | Two ends of `LoopbackFrameTransport` with 20 ms delay, 10% loss and duplicates | Frames arrive in order apart from the configured loss and duplicates; a test can set loss to one and see the gap | Host test |
| E01-REQ-36 | STREAM frame queued, then a CONTROL frame | CONTROL leaves first, and CONTROL fragments go out back to back | Queue test |
| E01-REQ-37 | Two `telemetry` frames queued before a send | Only the newest `telemetry` is transmitted | Queue test |
| E01-REQ-38, E01-REQ-39 | Six EVENT messages inside one 500 ms window | One logical EVENT is sent per 500 ms and the sixth overwrites the oldest of the five held | Queue test with a virtual clock |
| E01-REQ-40 | STREAM frame held while the queue is blocked for 2.1 s | The frame is dropped and the next tick arrives fresh | Queue test with a virtual clock |

Verify: a JVM test shows CONTROL jumping a queued STREAM, one newest STREAM per pair, one EVENT per 500 ms with a five-deep overwrite, and a STREAM dropped after 2 s — gate G1, no phone involved.

**Done when**

- `FrameTransport` is the only link entry point in both apps, and `LoopbackFrameTransport` supports delay, loss and duplicates.
- The three priority classes behave as the table says, proven by host tests with a virtual clock.
- The queue code lives in the applications, and `:protocol` still has no coroutine or `Flow`.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper with no new version literal.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, section Done when
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Транспортный шов и очередь), Chunky story slice map
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections Приоритеты и частота, Состояния и потоки
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, sections Decision, Verification

## Notes

- Assumption: the queue is a single actor per side fed by a channel, so the rules are testable without a dispatcher; the exact class shape stays with the builder.
- Assumption: "one EVENT message per 500 ms" counts logical messages, not fragments of one message, matching the architecture spine.
