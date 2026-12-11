---
tracker_id: ""
id: 2
type: story
title: "Center-stage seam: one resident request, the size class and the media strip"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-47", "E02-REQ-48", "E02-REQ-49", "E02-REQ-50", "E02-REQ-51", "E02-REQ-52", "E02-REQ-53", "E02-REQ-54", "E02-REQ-55", "E02-REQ-153", "E02-REQ-154", "E02-REQ-155", "E02-REQ-156"]
okrs: []
invariants: ["INV-18", "E02-INV-5"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md"]
after: [1]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Center-stage seam: one resident request, the size class and the media strip

## Description

Every center-stage item arrives through one resident request — kind, priority, size class and source — so a new kind from `E04` or `E05` takes the stage without the stage learning where it came from. The size class decides the full-size set, an unknown kind is ignored, the media strip keeps its own 328x56dp band above the map, and the call signal rides on the existing `event` field so the `Call` resident at 900 is real on the wire.

## Requirements

- **E02-REQ-47 — One request model:** The companion shall route every center-stage item through one resident request. (E02-INV-5)
- **E02-REQ-48 — Slot knows no source:** The companion shall keep resident detection outside the center stage. (E02-INV-5)
- **E02-REQ-49 — Strip outside the stage:** The companion shall render the media strip in its own 328dp by 56dp band, 12dp above the map band.
- **E02-REQ-50 — Strip with metrics:** WHILE the strip is visible, the companion shall raise the metrics row by 68dp and keep it visible.
- **E02-REQ-51 — Strip hides:** WHEN a full-size card enters the center stage, the companion shall hide the strip within 120ms.
- **E02-REQ-52 — Unknown kind:** IF a resident request carries an unknown kind, THEN the companion shall ignore it and keep the current resident.
- **E02-REQ-53 — Full-size class:** The companion shall classify only cards, calls, and the full media card as full-size residents.
- **E02-REQ-54 — New kind:** WHEN a new resident kind arrives, the companion shall route it through the same request model.
- **E02-REQ-55 — Metrics resident:** The companion shall render the metrics row as a resident with priority 100 and no source pipeline.
- **E02-REQ-153 — Call signal:** WHEN a call rings on the primary, the primary shall set `event` to call (5) in the notification frame. (ADR-009)
- **E02-REQ-154 — Missed signal:** WHEN a call is missed on the primary, the primary shall set `event` to missed_call (4) in the notification frame. (ADR-009)
- **E02-REQ-155 — No guessing:** IF the primary has no reliable call signal, THEN the primary shall send the notification frame with `event` posted.
- **E02-REQ-156 — Safe default priority:** WHEN a notification frame carries `event` posted, the companion shall place the card at priority 800. (ADR-009)

## Invariants & Boundaries

- Binding invariants: `INV-18` (one item in the center stage), `E02-INV-5` (the stage accepts every resident without detecting its source).
- Must not change: the resident model and the priority numbers from story 1; this story adds the request route and the size class to that model.
- Must not change: the `:protocol` v1 layout, its sizes and its major version; `call (5)` and `missed_call (4)` are values of the existing `event` byte (ADR-009, AD-5).
- Must not change: the metrics row keeps priority 100 and no source pipeline (`E02-REQ-55`).
- Boundary: the notification queue, its 3 s and the missed-call 8 s belong to `E04`; only the request crosses into the stage.
- Boundary: the media card, its 8 s and the transport commands belong to `E05`; this story reserves the strip band and the rule that the strip never takes the stage.
- Boundary: the sender that stamps `event` on the primary is the notification pipeline of `E04`; this story adds the value to the wire vocabulary, the reader mapping and the safe default of 800.

## Verification

Gate V2, level **both**. The JVM tests route residents of every kind through one request and map the `event` byte off golden frames. The emulator screenshot proves the strip band: 328x56dp, 12dp above the map, with the speed still at 148sp.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-47, E02-REQ-48, E02-REQ-54 | A notification, a call and a test-only third kind offered to the stage | Each arrives as one request; the stage renders it without knowing its source, and the third kind needs no change to the stage | JVM seam test |
| E02-REQ-52 | A request with an unknown kind | The request is ignored and the current resident stays | JVM negative test |
| E02-REQ-53 | A card, a call, the full media card, the strip and the chip | Only the card, the call and the full media card count as full-size; the strip and the chip do not | JVM class test |
| E02-REQ-49, E02-REQ-50, E02-REQ-51 | The strip visible, then a full-size card | The strip sits in its own 328x56dp band 12dp above the map, the metrics row rises 68dp and stays visible, and the strip hides within 120ms when a card enters | JVM layout test and an emulator screenshot |
| E02-REQ-55 | Nothing higher is active | The metrics row is a resident at priority 100 with no source pipeline | JVM test |
| E02-REQ-153, E02-REQ-154, E02-REQ-156 | A `notification` frame carrying `event` 5, then 4, then 1 | 5 becomes the call resident at 900, 4 becomes the missed-call card at 800, 1 becomes the notification card at 800 | JVM mapping test on golden frames |
| E02-REQ-155 | A ringing call that the primary cannot confirm | The frame carries `event` posted and the card lands at 800 | JVM resolver test with a fake call state |

Verify: the JVM proves one request model, the full-size class, the ignored unknown kind and the mapping of `event` 4 and 5; the emulator shows the 328x56dp strip above the map with the speed still at 148sp.

**Done when**

- One request type carries kind, priority, size class and source, and the stage reads none of the source.
- The stage renders a test-only third kind with no change to its own code and ignores a request with an unknown kind.
- The strip band is 328x56dp and 12dp above the map; it hides within 120ms under a full-size card and never changes the speed stage.
- `NotificationEvent` carries `call (5)` with no layout or major change, and the reader maps 4 and any other value to 800 and 5 to 900.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Шов расширения сцены; Признак звонка на проводе), Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Seams (шов центральной сцены), Open questions (E02-OQ-1)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, section Components
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections Center Stage, Media Player
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-8, AD-9, AD-14
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- policy — AGENTS.md, section Conventions that differ from defaults

## Notes

- Decision: 2026-12-11 — the stage stays extensible by contract, not by widget: `E04` and `E05` send requests and the stage decides size, entry and return. The third kind in the seam test is a fixture, not a product kind.
- Decision: 2026-12-11 — `call (5)` is written where a call is observed, in `E04`'s notification listener; this story adds the value, the resolver and the fallback of 800, so a reader that does not know the value behaves exactly as before (ADR-009).
- Assumption: the live sender is out of reach here because `E04` owns the notification pipeline; the wire vocabulary and the reader mapping are what this story proves and hands over.
- Assumption: the 3 s and 8 s timers belong to the source that creates the resident, so the stage never counts them (`E02-REQ-46`).
- Decision: 2026-12-11 — the 120ms of `E02-REQ-51` is the strip's own dismissal clock, started when the stage accepts the full-size card, and it is not the card's entry duration: a swap entry lasts 120ms (`STAGE_ENTER_MS`) and an entry with no departing resident lasts 180ms (`CARD_ENTER_MS`, `E02-REQ-34`). No number is shared between the two rules.
- Note: the event constants sit in `:protocol` beside the `notification` payload (the `NotificationEvent` object in `protocol/src/main/kotlin/com/velocompanion/protocol/payload/NotificationPayload.kt`), which already carries `posted`, `updated`, `removed` and `missed_call`; `call (5)` joins them without touching the layout.
