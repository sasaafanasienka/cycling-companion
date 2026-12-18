---
tracker_id: ""
id: 3
type: story
title: "Evidence: command journal, G7 and the OKR-7 pilot"
parent: "epic-e05-media-remote"
covers: ["E05-REQ-73", "E05-REQ-74", "E05-REQ-75", "E05-REQ-76", "E05-REQ-77", "E05-REQ-78", "E05-REQ-79", "E05-REQ-80", "E05-REQ-81", "E05-REQ-82"]
okrs: ["OKR-5", "OKR-7"]
invariants: ["INV-3"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "docs/journal-format-v1.md", "docs/notification-evidence-g6-and-okr7.md", "scripts/journal-okr.ps1", "scripts/okr7-pilot.ps1", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s04-evidence-journal-g6-and-okr7-pilot-plan.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "protocol/SCHEMA-v2.md", "AGENTS.md"]
after: [1, 2]
refined: true
hitl: true
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E05-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator) for the journal and OKR-5 arithmetic; device/HITL for G7 and the OKR-7 pilot. -->

# Evidence: command journal, G7 and the OKR-7 pilot

## Description

The journals emit companion `tap` and primary `applied` lines with `cmdId` for OKR-5, and the G7 run proves three players × four commands at p95 ≤ 500 ms. A person runs the G7 stand check and the four-week, 5–8 rider OKR-7 pilot; both stay open until performed.

## Requirements

- **E05-REQ-73 — Tap journal:** WHEN the rider sends a transport command in an open ride, the companion shall write one `tap` journal line with that `cmdId`. (OKR-5, OKR-7)
- **E05-REQ-74 — Applied journal:** WHEN the primary applies a media command in an open ride, it shall write one `applied` journal line with the same `cmdId`. (OKR-5)
- **E05-REQ-75 — Additive journal:** The `tap` and `applied` events shall extend journal format v1 additively without changing existing lines. (OKR-5, OKR-7)
- **E05-REQ-76 — OKR-5 arithmetic:** The OKR-5 measurement shall compute nearest-rank p95 from companion `tap` to primary `applied` with the same `cmdId` and `time_sync` offset. (OKR-5, ADR-008)
- **E05-REQ-77 — G7 three players:** The G7 stand check shall run three popular players through four commands and record p95 ≤ 500 ms by journal. (OKR-5, G7)
- **E05-REQ-78 — G7 audio focus:** The G7 stand check shall show no audio-focus request for the companion in `dumpsys audio`. (INV-3, R24)
- **E05-REQ-79 — G7 dependencies:** The G7 check shall show no `androidx.media` dependency in the companion build. (INV-3, R24)
- **E05-REQ-80 — OKR-7 pilot:** The OKR-7 pilot shall run 5–8 riders for 4 weeks and count rides with at least one companion `tap`. (OKR-7, A-10)
- **E05-REQ-81 — OKR-7 evidence only:** The OKR-7 result shall come only from the four-week rider journals, not JVM or emulator tests. (OKR-7)
- **E05-REQ-82 — Lines metadata only:** The `tap` and `applied` lines shall contain `cmdId` and v1 metadata only, never title, artist, or player text. (journal-format-v1)

## Invariants & Boundaries

- Binding invariants: `INV-3` (no audio across devices).
- Must not change: existing journal v1 lines, event order, golden lines, file ring or export; `tap` and `applied` are additive (journal-format-v1).
- Must not change: journal lines stay local metadata only; no title, artist, player text, notification text, coordinates, keys or free text enter a line (INV-6, INV-7).
- Must not change: `:protocol` v2.1 frames and `cmdId`/`commandId` semantics; no new frame or version change.
- Must not change: E01/E02/E04 artifacts, `docs/journal-format-v1.md` in this slicing PR (the builder updates it), versions, `VeloBuild.kt` or the release.
- Must not change: G7 and the OKR-7 pilot stay open HITL stand items; no JVM fixture, script or emulator result closes them.
- Boundary: `tap` and `applied` are ride-scoped like other ride facts; no line carries `session=none`.
- Boundary: the OKR-7 pilot counts rides with a primary `session_start` and at least one companion `tap`; the enrollment count and weeks are tester declarations, not journal evidence.
- Boundary: this story adds no audio-focus, dependency or session-list behavior; it checks the existing contract.

## Verification

Level: **both (jvm + emulator) for the journal and OKR-5 arithmetic; device for G7 and the OKR-7 pilot**. A person runs the stand checks; JVM proves format and arithmetic only.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E05-REQ-73..76, E05-REQ-82 | A rider command in an open ride; primary applies it; two exported journals are merged by `session` with the lowest-RTT `time_sync` offset | Companion writes one `tap` with `cmdId`; primary writes one `applied` with the same `cmdId`; lines contain `cmdId` and v1 metadata only; nearest-rank p95 computes from matching tap/applied pairs; existing v1 lines stay byte-identical | JVM golden-line and `JournalMeasure` tests; script fixture |
| E05-REQ-77..79 | Two-phone stand with three popular players, four commands each; companion `dumpsys audio`; companion dependency graph | p95 from `tap` to `applied` is ≤ 500 ms; `dumpsys audio` shows no audio-focus request; no `androidx.media` in the companion dependency graph | Person on two real phones; `dumpsys audio`; `gradlew.bat :companion:dependencies`; grep |
| E05-REQ-80..81 | 5–8 riders use the E05 build for 4 weeks with local journals; tester declares rider count and weeks | Share of rides with at least one companion `tap` is computed only from the rider journals; JVM/emulator fixtures do not close the pilot | Person runs the pilot; `scripts/okr7-pilot.ps1`; enrollment list outside the journals |

Verify: JVM tests the `tap`/`applied` lines, additive v1 format, `cmdId` pairing and the nearest-rank p95; a person runs three players × four commands and the four-week 5–8 rider pilot, which stay open until done.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md, sections Requirements, OKRs, Done when, Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections OKRs (OKR-5, OKR-7), Requirements INIT-04, Epic map E05
- contract — docs/journal-format-v1.md, sections 2.1 Events and metrics, 3.1 Merge and OKR arithmetic, 4 Tester export and measurement procedure
- procedure — docs/notification-evidence-g6-and-okr7.md, sections OKR-7 — four-week pilot, Scripts and where they live
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-8, AD-14, Frame catalog v2, Операционный конверт (G7)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md, sections Decision (Задержка и бюджет OKR-5), Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision (Журнал)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
- handoff — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s04-evidence-journal-g6-and-okr7-pilot-plan.md, sections Story coverage, Verification (open OKR-7)
- evidence — _bmad-output/initiative-velocompanion/stand-checks.md, section 2026-12-17 — E04: итог стенда и новые наблюдения
- contract — protocol/SCHEMA-v2.md, sections ack, media_command, media_metadata
- tooling — scripts/journal-okr.ps1, scripts/okr7-pilot.ps1
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-18 — `tap` carries the media_command `cmdId` on the companion and is written when the rider sends a command in an open ride; `applied` is written on the primary when that command is applied in an open ride; both are ride-scoped and never carry `session=none`.
- Decision: 2026-12-18 — the `tap`/`applied` additions are additive to journal v1: existing lines, event order, file ring, export and golden lines stay byte-identical; the builder updates `docs/journal-format-v1.md`, golden-line tests, `JournalMeasure` and the OKR-5 measurement script. This slicing PR leaves those files untouched.
- Decision: 2026-12-18 — OKR-5 p95 uses companion `tap` and primary `applied` paired by `cmdId` after converting companion time with the session's lowest-RTT `time_sync` offset; OKR-7 counts rides with a primary `session_start` and at least one companion `tap`.
- Decision: 2026-12-18 — the G7 check runs three popular players through play/pause/next/previous and also checks `dumpsys audio` and the companion dependency graph; the OKR-7 pilot uses 5–8 riders for 4 weeks with local journals only (A-10).
- Open question: G7 — do three popular players expose `EXTRA_MEDIA_SESSION` and active media notifications on Android 13+ (F-4)? The stand run in this story answers it; it does not block implementation.
- Open question: OKR-7 — the 4-week, 5–8 rider pilot remains open until it is actually run; no JVM, emulator or script result closes it.
- Assumption: the existing `scripts/journal-okr.ps1` and `JournalMeasure` accept the `tap`/`applied` events after the builder's additive change; the script is the tester's local tool and does not upload or alter files.
