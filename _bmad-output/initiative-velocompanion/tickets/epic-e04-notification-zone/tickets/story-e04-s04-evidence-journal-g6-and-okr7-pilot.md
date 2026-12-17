---
tracker_id: ""
id: 4
type: story
title: "Evidence: notification journal, G6 and the OKR-7 pilot"
parent: "epic-e04-notification-zone"
covers: ["E04-REQ-121", "E04-REQ-122", "E04-REQ-123", "E04-REQ-124", "E04-REQ-125", "E04-REQ-126", "E04-REQ-127", "E04-REQ-128", "E04-REQ-129", "E04-REQ-130", "E04-REQ-131", "E04-REQ-132"]
okrs: ["OKR-6", "OKR-7"]
invariants: ["INV-6", "INV-7"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md", "docs/journal-format-v1.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "AGENTS.md"]
after: [1, 2, 3]
refined: true
hitl: true
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E04-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator) for the journal and p95 arithmetic; device for G6 and the OKR-7 pilot. -->

# Evidence: notification journal, G6 and the OKR-7 pilot

## Description

The journals carry `postedAt` and `shownAt`, the tester reads the p95 for `OKR-6` and the four-week pilot measures `OKR-7`; G6 proves the filter and the absence of overlays on two phones. The pilot and the stand runs stay open until E05 and the pilot are done.

## Requirements

- **E04-REQ-121 — Primary posted line:** WHEN the primary sends a `posted`, `missed_call` or `call` frame, it shall write a `notification_posted` line with `kind`, `notifId` and `postedAt`. (OKR-6)
- **E04-REQ-122 — Companion shown line:** WHEN a notification card reaches full opacity, the companion shall write a `notification_shown` line with `kind`, `notifId` and `shownAt`. (OKR-6)
- **E04-REQ-123 — Companion hidden line:** WHEN a notification card hides, the companion shall write a `notification_hidden` line with `notifId`, `shownAt`, `hiddenAt` and `reason`. (OKR-6)
- **E04-REQ-124 (OKR-6) — P95 band:** WHEN the tester merges the journals for a notification sample, the p95 gap from `postedAt` to `shownAt` shall be 3 s or less. (OKR-6)
- **E04-REQ-125 (OKR-7) — Pilot share:** WHEN the four-week pilot ends, the tester shall compute the share of rides with at least one command from the bars. (OKR-7)
- **E04-REQ-126 — Pilot sample:** The OKR-7 pilot shall use five to eight riders for four weeks and local session journals. (OKR-7, A-10)
- **E04-REQ-127 — Journal privacy:** The journal shall record no notification text, sender, contact name or other notification content. (INV-6, AD-14)
- **E04-REQ-128 — No telemetry:** The notification pipeline shall send no telemetry, analytics or crash report off the devices. (INV-7)
- **E04-REQ-129 — Local only:** Notification content and filter settings shall stay on the two devices. (INV-6)
- **E04-REQ-130 — G6 overlays:** The G6 evidence shall show no notification overlay over the ride data. (G6)
- **E04-REQ-131 — G6 filter:** The G6 evidence shall show that "Только звонки" passes calls and drops messages. (G6, R17)
- **E04-REQ-132 — G6 p95:** The G6 evidence shall record the p95 from `postedAt` to `shownAt` at 3 s or less. (G6, OKR-6)

## Invariants & Boundaries

- Binding invariants: `INV-6` (local only), `INV-7` (no telemetry).
- Must not change: `:protocol` and the journal's local-only nature; no notification text, sender, contact name, coordinates, keys or free text enters any journal line (ADR-014).
- Must not change: the existing journal format and golden-line tests; E04 extends the vocabulary with notification lines and their golden tests, it does not move the journal into `:protocol`.
- Must not change: `OKR-7` is a pilot outcome, not a feature; the pilot stays open until the E05 media commands exist and the 4 weeks run.
- Boundary: `postedAt` is captured on the primary when the notification appears; `shownAt` is captured on the companion when the card reaches full opacity; the merge uses the `time_sync` offset and `sessionId` (ADR-015).
- Boundary: the measurement is local journal only; there is no telemetry, analytics or crash reporting and nothing is uploaded automatically (INV-7).

## Verification

Level: **both (jvm + emulator) for the journal format and p95 arithmetic; device for G6 and the `OKR-7` pilot**. JVM proves `notification_posted`/`notification_shown`/`notification_hidden` lines, merge by `session` and `notifId`, the offset conversion, p95 arithmetic and the absence of PII; a person runs the two-phone G6 sample and the 4-week `OKR-7` pilot. These stand results are open until done and are not claimed as JVM/emulator facts.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E04-REQ-121..123 | A posted/call/missed notification on primary; a card shown and hidden on companion | One `notification_posted` line with `kind`, `notifId`, `postedAt`; one `notification_shown` line with `kind`, `notifId`, `shownAt`; one `notification_hidden` line with `notifId`, `shownAt`, `hiddenAt`, `reason` | JVM golden-line tests on both writers |
| E04-REQ-124, E04-REQ-132 | Two exported journals for a notification sample; correlated by `sessionId` and `notifId` | p95 from `postedAt` to `shownAt` is 3 s or less; the result is recorded in the G6 evidence | JVM fixture arithmetic; the real sample on two phones stays open |
| E04-REQ-125..126 | The 4-week pilot of 5–8 riders; local session journals | Share of rides with at least one command from the bars is computable; the pilot stays open until E05 commands exist and the 4 weeks finish | Pilot procedure and journals; open stand point |
| E04-REQ-127..129 | Journal export and source review | No notification text, sender, contact name, coordinates or free text in the journal; no telemetry/analytics/crash reporting; notification content and filter settings remain on the two devices | JVM privacy tests; source review |
| E04-REQ-130..131 | G6 run on two phones with `Только звонки` and a message and a call | No overlay over ride data; calls pass and messages are dropped; counts and evidence saved | Two-phone stand, screenshot/diff and logs |
| E04-REQ-132 | G6 two-phone sample | p95 from `postedAt` to `shownAt` is ≤ 3 s, with both exported journals | Two-phone stand; open until sample is run |

Verify: JVM proves the notification journal lines, merge by `session`/`notifId` with `time_sync` offset, p95 arithmetic and the absence of PII; the emulator writes the same lines; a person runs the two-phone G6 sample and the 4-week `OKR-7` pilot. Both stand results stay open until done and are not claimed as JVM or emulator facts.

**Done when**

- Primary writes `notification_posted` with `kind`, `notifId`, `postedAt`; companion writes `notification_shown` with `kind`, `notifId`, `shownAt` and `notification_hidden` with `notifId`, `shownAt`, `hiddenAt`, `reason`.
- A JVM fixture merges the journals by `session` and `notifId`, applies the `time_sync` offset and computes the p95; no notification text, sender or contact name is in any line.
- G6 on two phones shows no overlay, passes calls and drops messages under «Только звонки», and records p95 ≤ 3 s; the sample and screenshots are attached.
- The `OKR-7` pilot procedure is ready for 5–8 riders over 4 weeks; the pilot stays open until the E05 commands exist.
- `gradlew.bat test`, `assembleDebug` and `lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md, sections Requirements (Journal, privacy, OKR-6, OKR-7 and G6), Done when
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md, sections Instrumentation, Seams
- journal — docs/journal-format-v1.md, sections Line grammar, Session lifecycle and measurement
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-9, AD-14, Операционный конверт (G6)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, section Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md, section Decision
- policy — AGENTS.md, sections Policy, Running and verifying, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-17 — `postedAt` is the primary's moment when the notification appears; `shownAt` is the companion's moment when the card reaches full opacity; the merge uses `sessionId` and `time_sync` offset; the p95 `OKR-6` is measured from the local journals, as G6 and ADR-009 require.
- Decision: 2026-12-17 — `OKR-7` stays an open stand point: the pilot is 5–8 riders for 4 weeks with local journals; the commands from the bars are E05, so the pilot cannot close in E04.
- Decision: 2026-12-17 — the journal carries metadata only; no notification text, sender, contact name or other content; no telemetry, analytics or crash reporting; content and filter settings remain on the two devices (INV-6, INV-7).
- Assumption: `notification_hidden.reason` uses the fixed tokens `timer`, `swipe`, `removed` and `preempted`; the tokens are journal metadata, not user text.
- Assumption: the `filtered` line (story 1) and notification lines extend the existing journal vocabulary; the golden-line test is updated in both apps and keeps the two writers in step.
- Open stand point: G6 p95 and the `OKR-7` pilot require two phones and 4 weeks; they are reported open until the sample and the pilot actually run, even after the code is merged.
