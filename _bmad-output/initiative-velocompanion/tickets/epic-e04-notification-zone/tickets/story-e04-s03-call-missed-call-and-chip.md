---
tracker_id: ""
id: 3
type: story
title: "Calls, missed calls and the missed-call chip"
parent: "epic-e04-notification-zone"
covers: ["E04-REQ-94", "E04-REQ-95", "E04-REQ-96", "E04-REQ-97", "E04-REQ-98", "E04-REQ-99", "E04-REQ-100", "E04-REQ-101", "E04-REQ-102", "E04-REQ-103", "E04-REQ-104", "E04-REQ-105", "E04-REQ-106", "E04-REQ-107", "E04-REQ-108", "E04-REQ-109", "E04-REQ-110", "E04-REQ-111", "E04-REQ-112", "E04-REQ-113", "E04-REQ-114", "E04-REQ-115", "E04-REQ-116", "E04-REQ-117", "E04-REQ-118", "E04-REQ-119", "E04-REQ-120"]
okrs: []
invariants: ["INV-4", "INV-6", "INV-7", "INV-18", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "AGENTS.md"]
after: [1, 2]
refined: true
hitl: true
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E04-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator) + device for three dialers and two phones. -->

# Calls, missed calls and the missed-call chip

## Description

An incoming call takes the center stage outside the queue, freezes it, and returns the interrupted card after the call; a missed call stays 8 s and moves to the «!» chip until a tap or a new call. A person checks incoming, answered and missed calls on AOSP, Google and a vendor dialer.

## Requirements

- **E04-REQ-94 — Call signal:** The primary shall set `event=call` only when category is `CATEGORY_CALL` and `MODE_RINGTONE` or `fullScreenIntent` is present. (ADR-009)
- **E04-REQ-95 — Unconfirmed call:** IF the call signal is not confirmed, THEN the primary shall set `event=posted`. (ADR-009)
- **E04-REQ-96 — Missed signal:** The primary shall set `event=missed_call` for a notification with `CATEGORY_MISSED_CALL`. (R18)
- **E04-REQ-97 — Ring updates:** WHILE a call rings, the primary shall keep updates of that `notifId` as `call`. (ADR-009)
- **E04-REQ-98 — Call ended:** WHEN a ringing call ends or is removed, the primary shall send `removed`. (ADR-009)
- **E04-REQ-99 — Missed after ring:** WHEN a call is missed, the primary shall send `missed_call`. (R18)
- **E04-REQ-100 — No call log:** The primary shall classify missed calls without `READ_CALL_LOG`. (ADR-009)
- **E04-REQ-101 — Call card content:** The call card shall show "ЗВОНОК", the sender and "на основном телефоне". (DESIGN.md)
- **E04-REQ-102 — Missed card content:** The missed-call card shall show "ПРОПУЩЕННЫЙ ЗВОНОК" and the sender. (R18, DESIGN.md)
- **E04-REQ-103 — No call actions:** The call and missed-call cards shall have no answer, reject or callback buttons. (ADR-009)
- **E04-REQ-104 — Call priority:** The companion shall show `call` at priority 900 and preempt the current card within 120ms. (R14, INV-18)
- **E04-REQ-105 — Queue freeze:** WHILE a call is shown, the companion shall freeze the queue timer. (EXPERIENCE.md)
- **E04-REQ-106 — Call until end:** WHILE a call rings, the companion shall keep the call card until the call ends. (EXPERIENCE.md)
- **E04-REQ-107 — Interrupted returns:** WHEN a call ends, the companion shall return the interrupted card to the head of the queue with a fresh 3 s. (EXPERIENCE.md)
- **E04-REQ-108 — No auto-advance:** WHILE a call is shown, the companion shall not auto-advance the queue. (EXPERIENCE.md)
- **E04-REQ-109 — Missed after call:** WHEN a call becomes missed, the companion shall show the missed-call card for 8 s. (R18)
- **E04-REQ-110 — 8 s to chip:** WHEN 8 s elapse, the companion shall hide the missed-call card and show the missed chip. (R18, R32)
- **E04-REQ-111 — Chip presence:** WHILE a missed call stays unacknowledged, the companion shall show the "!" chip in the status rail. (R32)
- **E04-REQ-112 — Chip target:** The companion shall render the missed chip at 28dp with a 44dp touch target left of the clock. (R32)
- **E04-REQ-113 — Chip tap:** WHEN the rider taps the missed chip, the companion shall reopen the last missed-call card for 8 s. (R32)
- **E04-REQ-114 — Chip until:** The companion shall keep the missed chip until the rider taps it or a new call starts. (R32)
- **E04-REQ-115 — Last missed:** The companion shall keep only the last missed call and show no count. (R32)
- **E04-REQ-116 — New call:** WHEN a new call starts, the companion shall hide the missed chip; a new missed call replaces the stored one. (R32)
- **E04-REQ-117 — Chip no stage:** The missed chip shall not occupy the center stage or change the speed stage. (R32, INV-18)
- **E04-REQ-118 — Stale precedence:** WHILE ride values are stale, the companion shall hide the missed chip and keep the stale chip. (E02, R32)
- **E04-REQ-119 — Queue continues:** WHEN the missed card hides into the chip, the companion shall continue the queue. (R18, R32)
- **E04-REQ-120 — Call fact only:** The companion shall use `call` only for priority 900 and show no call duration or telecom controls. (ADR-009)

## Invariants & Boundaries

- Binding invariants: `INV-4` (notification/call in the center stage only), `INV-6` (local only), `INV-7` (no telemetry), `INV-18` (one stage item), `INV-19` (map floor).
- Must not change: E02's `CenterStageArbiter` priorities and transitions, `ResidentKind.Call`, `MissedCall` and `Notification`; E04 sends the request and the stage decides the single winner.
- Must not change: `:protocol` v2.1 `notification` layout and major; `event=call` is the existing value 5, `missed_call` value 4; no new type and no new frame (AD-5, ADR-009).
- Must not change: E02-REQ-153..155 belong to the E02 contract and are not added to E04's `covers`; this story implements their sending half, not their IDs.
- Must not change: the companion has no telephony controls, no answer/reject and no call duration; `call` is only a priority-900 fact.
- Boundary: the notification card, queue and swipe are story 2; this story adds the call/missed identity, preemption, 8 s timer and the chip.
- Boundary: `CATEGORY_CALL` + `MODE_RINGTONE` or `fullScreenIntent` is the only call signal; no `TelecomManager` role and no `READ_CALL_LOG`.

## Verification

Level: **both (jvm + emulator) + device**. JVM proves call/missed classification, the 900 preemption, queue freeze, interrupted-card return and the 8 s-to-chip path; the emulator shows the call/missed cards, the chip and the stale precedence. A person checks incoming, answered and missed calls on AOSP, Google and a vendor dialer on two phones; these stand results are not claimed as JVM or emulator facts.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E04-REQ-94..100 | A ringing call, an uncertain category-call, an answered call, a missed call | `event=call` only with `CATEGORY_CALL` and (`MODE_RINGTONE` or `fullScreenIntent`); otherwise `posted`; answered/superseded call sends `removed`; missed sends `missed_call`; no `READ_CALL_LOG` | JVM classification tests; real calls on AOSP, Google and a vendor dialer |
| E04-REQ-101..104 | A call over a visible notification card | Call card shows «ЗВОНОК», sender and «на основном телефоне», no answer/reject; takes the stage at 900 within 120ms | Emulator screenshots; JVM priority test |
| E04-REQ-105..108 | A call arrives while a notification card is counting 3 s; the call ends | Queue timer freezes, queue does not auto-advance, card returns to the head with a fresh 3 s when the call ends | JVM injected-clock test; emulator state pair |
| E04-REQ-109..113 | A call becomes missed; 8 s pass; the rider taps the chip | Missed card 8 s, then the «!» chip left of the clock; chip is 28dp with 44dp target; tap reopens the last missed card for 8 s | JVM timer test; emulator screenshots |
| E04-REQ-114..120 | A second call replaces the chip; stale values appear while the chip is shown; a new missed call replaces the last | Chip lives until tap or new call; only the last missed is stored; no count; chip is not a stage resident; stale chip wins while stale; call card carries no telecom controls | JVM state tests; emulator screenshots |

Verify: JVM proves the sender's `call`/`posted`/`missed_call` decision, preemption, queue freeze, interrupted-card return, 8 s to chip and the chip lifetime; the emulator shows the call/missed cards and the chip; a person checks incoming, answered and missed calls on AOSP, Google and a vendor dialer.

**Done when**

- `event=call` is set only on the confirmed call signal; otherwise the frame is `posted`; a missed call is `missed_call`; no `READ_CALL_LOG`.
- The call card shows only «ЗВОНОК», sender and «на основном телефоне», with no answer/reject/callback; it takes priority 900 within 120ms.
- The queue freezes under a call, the interrupted card returns to the head with a fresh 3 s, and the queue does not auto-advance while the call is shown.
- A missed call is 8 s in the center, then the «!» chip left of the clock; the chip lives until a tap or a new call, keeps only the last missed call, and does not occupy the stage or change the speed stage.
- A tap reopens the last missed card for 8 s; a new missed call replaces the stored one; the stale chip wins while values are stale.
- `gradlew.bat test`, `assembleDebug` and `lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md, sections Requirements (Call and missed call), Boundaries
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md, sections Decisions, Rules (Calls outside the queue), Instrumentation
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, section Components (Call card, Missed-call card, Missed chip)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue, #center-stage, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-4, AD-5, AD-9, AD-14
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-11 — `event=call` (5) is an additive value of the existing `event` field; the 900 priority uses it; `missed_call` (4) is the missed call; an unknown value degrades to `posted` at 800 (ADR-009, AD-5).
- Decision: 2026-12-11 — a call interrupts the current card within 120ms, freezes the queue, and the interrupted card returns to the head with a fresh 3 s; a missed call is 8 s and then the chip until a tap or a new call (PRD `OQ-13`, `EXPERIENCE.md#notification-queue`).
- Decision: 2026-12-17 — the sending half of the call (`event=call` by `CATEGORY_CALL` + `MODE_RINGTONE` or `fullScreenIntent`, `missed_call` by `CATEGORY_MISSED_CALL`, `posted` when uncertain) is implemented here; `E02-REQ-153..155` remain E02's contract and are not in E04's `covers`; E02 artifacts stay unchanged.
- Decision: 2026-12-17 — no companion access-denied card/chip exists; notifications, including calls, are simply not received while the primary listener is off.
- Assumption: the call card is not swipe-dismissible; the UX specifies the swipe for notification cards and keeps the call card until the call ends.
- Assumption: the missed chip is a single last-missed marker, not a counter (UX AS-12); the stale chip temporarily wins (UX RD-1) and the missed chip returns with the fresh frame.
- Note: on the three dialers the read-only classification may differ; the safe default is always `posted`, never a guessed `call` (ADR-009).
