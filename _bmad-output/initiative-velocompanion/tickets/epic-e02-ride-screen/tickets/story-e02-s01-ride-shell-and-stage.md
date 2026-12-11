---
tracker_id: ""
id: 1
type: story
title: "Ride shell and stage: four bands, two speed stages and one resident"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-01", "E02-REQ-02", "E02-REQ-03", "E02-REQ-04", "E02-REQ-05", "E02-REQ-06", "E02-REQ-07", "E02-REQ-08", "E02-REQ-09", "E02-REQ-10", "E02-REQ-11", "E02-REQ-12", "E02-REQ-13", "E02-REQ-14", "E02-REQ-15", "E02-REQ-16", "E02-REQ-17", "E02-REQ-18", "E02-REQ-19", "E02-REQ-20", "E02-REQ-21", "E02-REQ-22", "E02-REQ-23", "E02-REQ-24", "E02-REQ-25", "E02-REQ-26", "E02-REQ-27", "E02-REQ-28", "E02-REQ-29", "E02-REQ-30", "E02-REQ-31", "E02-REQ-32", "E02-REQ-33", "E02-REQ-34", "E02-REQ-35", "E02-REQ-36", "E02-REQ-37", "E02-REQ-38", "E02-REQ-39", "E02-REQ-40", "E02-REQ-41", "E02-REQ-42", "E02-REQ-43", "E02-REQ-44", "E02-REQ-45", "E02-REQ-46", "E02-REQ-76", "E02-REQ-77", "E02-REQ-78", "E02-REQ-79", "E02-REQ-80", "E02-REQ-81", "E02-REQ-82", "E02-REQ-83", "E02-REQ-84", "E02-REQ-85", "E02-REQ-86", "E02-REQ-87", "E02-REQ-88", "E02-REQ-89", "E02-REQ-90", "E02-REQ-91", "E02-REQ-92", "E02-REQ-93", "E02-REQ-94", "E02-REQ-95", "E02-REQ-96", "E02-REQ-97", "E02-REQ-98", "E02-REQ-99", "E02-REQ-100", "E02-REQ-157", "E02-REQ-158"]
okrs: []
invariants: ["INV-4", "INV-9", "INV-13", "INV-18", "E02-INV-2", "E02-INV-3"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#speed-stages", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "AGENTS.md"]
after: []
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Ride shell and stage: four bands, two speed stages and one resident

## Description

The ride screen appears whole and without a link: four bands, the dark theme on DESIGN.md tokens, the speed at 148sp or 60sp, exactly one center-stage resident by priority, the metrics row as the default resident, and a status rail with link dot, frame age, batteries, GPS and clock. Frames come from a fake source and the loopback transport, so the stage rule, the arbitration and the band arithmetic are proven on the JVM and on the emulator before any phone is in the loop.

## Requirements

- **E02-REQ-01 — One ride layout:** The companion shall render one ride layout with a status rail, a speed band, a center stage, and a map band. (R8)
- **E02-REQ-02 — Portrait only:** WHILE the ride layout is visible, the companion shall keep the window in portrait orientation. (A-9)
- **E02-REQ-03 — Edge to edge:** The companion shall draw the ride layout edge to edge and start the status rail below the system status bar.
- **E02-REQ-04 — No scrolling:** The companion shall not scroll, collapse, or drag any of the four ride layout bands.
- **E02-REQ-05 — Screen margin:** The companion shall inset every ride layout element by 16dp from the screen edge.
- **E02-REQ-06 — Band gap:** The companion shall separate the speed band from the center stage by 12dp.
- **E02-REQ-07 — Theme tokens:** The companion shall render every ride layout colour and text size from the Velocompanion theme tokens. (R10)
- **E02-REQ-08 — Single accent:** The companion shall use the accent token only for the speed unit, active controls, and the route line.
- **E02-REQ-09 — Dark theme:** The companion shall use the dark theme regardless of the system light theme. (R10)
- **E02-REQ-10 — No overlays:** IF the ride layout is visible, THEN the companion shall draw no dialog, toast, snackbar, or overlay above its bands. (INV-9)
- **E02-REQ-11 — Speed not tappable:** The companion shall not react to a tap on the speed value.
- **E02-REQ-12 — Stage A:** WHILE no full-size card holds the center stage and the value fits, the companion shall render the speed at 148sp in a 260dp band. (R30)
- **E02-REQ-13 — Stage B:** WHILE a full-size card occupies the center stage, the companion shall render the speed value at 60sp in a 92dp band. (R30)
- **E02-REQ-14 — Resident decides stage:** The companion shall derive the speed stage only from the center-stage resident and the value width. (E02-INV-2)
- **E02-REQ-15 — Strip keeps stage A:** WHILE only the media strip is visible, the companion shall keep the speed at stage A.
- **E02-REQ-16 — Chip keeps stage A:** WHILE only the missed-call chip is visible, the companion shall keep the speed at stage A.
- **E02-REQ-17 — Discrete swap:** WHEN the speed stage changes, the companion shall swap the value by opacity crossfade within 120ms.
- **E02-REQ-18 — Reduce motion:** WHILE the system reports reduce motion, the companion shall change the speed stage without motion.
- **E02-REQ-19 — Speed floor:** The companion shall never render the speed value below 60sp. (R30)
- **E02-REQ-20 — Unit accent:** WHILE the speed value is visible, the companion shall render the unit "км/ч" in the accent token.
- **E02-REQ-21 — Unit size:** The companion shall render the unit at 20sp on stage A and at 14sp on stage B.
- **E02-REQ-22 — Tabular digits:** The companion shall render the speed digits with tabular figures and without leading zeros.
- **E02-REQ-23 — One line:** The companion shall keep the speed value on one line and never clip a digit.
- **E02-REQ-24 — Three digits:** WHEN the speed reaches 100 km/h or more, the companion shall render three digits without shortening the number.
- **E02-REQ-25 — Width fit:** IF three digits exceed the value measure, THEN the companion shall shrink the value and never clip a digit.
- **E02-REQ-26 — Zero:** WHEN the ride starts or the speed is zero, the companion shall render the digit 0 alone.
- **E02-REQ-157 — Stage B by width:** IF the value still does not fit at 60sp, THEN the companion shall apply stage B geometry and keep 60sp.
- **E02-REQ-158 — No clipping:** The companion shall never clip, truncate, or ellipsize a speed value.
- **E02-REQ-27 — One resident:** The companion shall render at most one resident in the center stage at any time. (INV-18)
- **E02-REQ-28 — Priority order:** The companion shall order center-stage residents as call 900, notification 800, media 700, and metrics 100. (ADR-009)
- **E02-REQ-29 — Call preempts:** WHEN a call resident arrives, the companion shall replace the current resident within 120ms.
- **E02-REQ-30 — Notification hides media:** WHEN a notification resident arrives while media is shown, the companion shall hide the full card and the strip. (INV-18, ADR-008)
- **E02-REQ-31 — One transition:** The companion shall run no more than one center-stage transition at a time.
- **E02-REQ-32 — Loser never partial:** WHILE a resident holds the center stage, the companion shall not render the losing resident partially or beside it.
- **E02-REQ-33 — Sequential swap:** WHEN one resident replaces another, the companion shall exit the loser for 180ms and then enter the winner for 120ms (`STAGE_ENTER_MS`).
- **E02-REQ-34 — Card entry without a loser:** WHEN a resident enters the center stage with no departing resident, the companion shall fade it in over 180ms with an 8dp rise (`CARD_ENTER_MS`).
- **E02-REQ-35 — Return in previous size:** WHEN the last higher resident leaves, the companion shall restore the previous resident after 600ms in its previous size.
- **E02-REQ-36 — Metrics by default:** WHILE nothing higher is active, the companion shall render the metrics row in the center stage.
- **E02-REQ-37 — Stage never empty:** The companion shall never render the center stage empty.
- **E02-REQ-38 — Card width:** The companion shall render a full-size card 328dp wide with a 28dp corner radius.
- **E02-REQ-39 — Card material:** The companion shall fill a card with the surface-over-map token at 0.92 opacity and a 1dp hairline border.
- **E02-REQ-40 — Card centre:** The companion shall place the card centre 48dp below the screen centre.
- **E02-REQ-41 — Card max height:** The companion shall cap the card height at 360dp.
- **E02-REQ-42 — Card floor:** The companion shall keep the card bottom no deeper than the overlap limit below the map top.
- **E02-REQ-43 — Card shadow:** The companion shall draw a card shadow of 0 8dp 24dp at 45% black.
- **E02-REQ-44 — Forbidden in stage:** The companion shall not render a dialog, confirmation, banner, or connection error in the center stage. (INV-4)
- **E02-REQ-45 — Settings over call:** WHILE a call resident is shown, the companion shall not open the settings sheet.
- **E02-REQ-46 — Resident shape:** The companion shall describe every resident with a kind, a priority, a size class, and a source.
- **E02-REQ-76 — Three values:** WHILE the metrics row is visible, the companion shall show elapsed time, distance, and average speed.
- **E02-REQ-77 — Labels:** The companion shall label the metrics ВРЕМЯ, ДИСТАНЦИЯ, and СРЕДНЯЯ at 12sp in the secondary text token.
- **E02-REQ-78 — Time format:** The companion shall show the elapsed time as H:MM or HH:MM in 24-hour form.
- **E02-REQ-79 — Distance format:** The companion shall show the distance in kilometres with one decimal and full units.
- **E02-REQ-80 — Average derived:** The companion shall compute the average speed as distance divided by elapsed from primary frames. (AD-7)
- **E02-REQ-81 — Derived marked:** The companion shall mark the average speed as derived in the accessibility semantics.
- **E02-REQ-82 — Two columns:** WHILE the screen width is below 340dp, the companion shall show two columns and drop the average first.
- **E02-REQ-83 — Values from primary:** The companion shall take speed, distance, and elapsed time only from telemetry frames. (INV-13)
- **E02-REQ-84 — No own metrics:** The companion shall not compute distance, speed, or elapsed time from its own sensors. (E02-INV-3)
- **E02-REQ-85 — Metrics hidden:** WHILE a full-size card occupies the center stage, the companion shall hide the metrics row entirely.
- **E02-REQ-86 — Rail height:** The companion shall render the status rail 32dp high and expand it to 72dp while the link is down.
- **E02-REQ-87 — Link dot:** The companion shall show the link state as an 8dp dot: green for live frames, amber for stale, red for no link.
- **E02-REQ-88 — Frame age:** WHILE the last frame is 3 s old or older, the companion shall show the frame age in whole seconds.
- **E02-REQ-89 — Batteries:** The companion shall show both battery levels as P nn and C nn. (R13)
- **E02-REQ-90 — Battery danger:** WHEN a battery level is below 15%, the companion shall render that level in the danger token.
- **E02-REQ-91 — GPS:** The companion shall show the GPS state as no fix, 2D, or 3D. (R13)
- **E02-REQ-92 — Clock and settings:** The companion shall show the clock and open the settings sheet on a tap on the clock.
- **E02-REQ-93 — Player button:** WHILE no media pipeline is present, the companion shall not render the 44dp player button.
- **E02-REQ-94 — Chip slot:** The companion shall reserve a 28dp missed-call chip slot with a 44dp touch target left of the clock.
- **E02-REQ-95 — Chip absent:** WHILE no missed call is pending, the companion shall not render the chip in the status rail.
- **E02-REQ-96 — Rail taps:** The companion shall react to taps on the status rail only on the clock, the player button, and the chip.
- **E02-REQ-97 — Expanded rail:** WHILE the link is down, the companion shall show "Связи нет · N с" and one 48dp button "Минимальный + свой GPS".
- **E02-REQ-98 — Rail eats stage:** WHILE the status rail is expanded, the companion shall keep the map band at 30% and take the extra 40dp from the center stage. (E02-INV-1)
- **E02-REQ-99 — Rail never covered:** The companion shall keep the status rail visible and uncovered in every state.
- **E02-REQ-100 — Version mismatch:** WHILE the link reports incompatible versions, the companion shall show "Версии несовместимы" in the status rail.

## Invariants & Boundaries

- Binding invariants: `INV-4` (a notification lives in the center stage only), `INV-9` (a link drop leaves the screen usable and opens no dialog), `INV-13` (speed, distance and elapsed time come from the primary), `INV-18` (one item in the center stage), `E02-INV-2` (the speed stage follows the resident kind), `E02-INV-3` (the companion computes no ride metric).
- Must not change: the pairing screen in `CompanionActivity` and `CompanionPairingGraph`; the ride screen is a second surface the shell opens, not a replacement for pairing.
- Must not change: `:protocol` and its frame catalog; the screen consumes frames and adds no field.
- Boundary: the map band is a reserved empty band here; its 30%, fade, placeholder and zones are story 3.
- Boundary: the settings sheet opens from the clock in story 6; this story places the clock and leaves it unwired, so it draws no target and opens nothing.
- Boundary: the fallback button in the expanded rail is placed but not wired; its handler and the `minimal-fallback` mode arrive in story 7.
- Boundary: stale marking is story 5 and the awaiting-data dash is story 7; this story renders the zero state that `E02-REQ-135` names before the first frame.
- Waits on the stand: `OKR-4` and `OKR-2` are measured in story 8 and closed on two phones (`E02-AS-5`).

## Verification

Gates V1 and V2, level **both**. The JVM tests cover the stage rule, the arbitration, the band arithmetic, the metric formats and every rail state, including which rail targets are actually wired: the clock and the fallback button are laid out but carry no handler until s06 and s07, so the rail keeps the clock as plain text and draws no fallback button. The emulator screenshots cover what only a rendered screen shows: both stages, a three-digit value, the zero, the four bands and the dark theme under a light system theme.

| Case / ID | Input / Condition | Expected Observable Output | State | Check Method |
| --- | --- | --- | --- | --- |
| E02-REQ-12, E02-REQ-13 | The metrics row in the stage, then a full-size card | 148sp in a 260dp band, then 60sp in a 92dp band, swapped inside 120ms | delivered | JVM stage test and one emulator screenshot per stage |
| E02-REQ-14, E02-REQ-15, E02-REQ-16, E02-REQ-157 | Chip visible, a value too wide for 148sp | The stage follows the resident kind only: the chip keeps stage A; a value that does not fit shrinks, then takes stage B geometry at 60sp | partial: the rule is delivered and proven on the compact residents that exist; the strip that `E02-REQ-15` names arrives in s02 | JVM stage-rule test |
| E02-REQ-19, E02-REQ-24, E02-REQ-25, E02-REQ-26, E02-REQ-158 | 104 km/h, 0 km/h, a 1.3x font scale | Three digits without shortening, `0` alone at ride start, never below 60sp, no clipped or ellipsized digit | delivered | Emulator screenshots and a JVM fit test |
| E02-REQ-17, E02-REQ-18, E02-REQ-20, E02-REQ-21, E02-REQ-22, E02-REQ-23 | A stage swap with reduce motion on, the unit, tabular digits | Opacity crossfade within 120ms, no motion with reduce motion, the unit in the accent at 20sp and 14sp, tabular figures without leading zeros, one line | delivered | JVM animation test and an emulator screenshot |
| E02-REQ-27, E02-REQ-28, E02-REQ-29 | Metrics 100, media 700, notification 800, call 900 arriving in turn | Exactly one resident; the call replaces the current one within 120ms | delivered | JVM arbitration test on an injected clock |
| E02-REQ-30 | A notification resident arrives while a media card holds the stage | The media card loses the stage and is never drawn beside the notification; the strip band that s02 lays out is hidden by the same request | partial: the media card loses the stage; the strip band lands in s02 | JVM arbitration test |
| E02-REQ-31, E02-REQ-32, E02-REQ-33, E02-REQ-34, E02-REQ-35 | One resident replaces another, then the higher one leaves | On a swap the loser exits for 180ms and the winner enters for 120ms (`STAGE_ENTER_MS`); an entry with no departing resident — the return after 600ms — fades in over 180ms (`CARD_ENTER_MS`) with an 8dp rise; the previous resident returns in its previous size; never two transitions at once | delivered | JVM arbitration test |
| E02-REQ-36, E02-REQ-37, E02-REQ-46 | Nothing higher is active | The metrics row holds the stage, the stage is never empty, and every resident carries kind, priority, size class and source | delivered | JVM test |
| E02-REQ-38, E02-REQ-39, E02-REQ-40, E02-REQ-41, E02-REQ-42, E02-REQ-43 | A test-only full-size card | 328dp wide, 28dp radius, `surface-over-map` at 0.92 with a 1dp hairline, centre 48dp below the screen centre, height capped at 360dp, bottom no deeper than the overlap limit (27% of the band, 63dp at the 780dp reference), shadow 0 8dp 24dp at 45% black | delivered | JVM measurement test and an emulator screenshot |
| E02-REQ-01, E02-REQ-02, E02-REQ-03, E02-REQ-04, E02-REQ-05, E02-REQ-06 | Light system theme, gesture bar, 780dp content height | Four bands edge to edge, the rail below the system status bar, 16dp margins, a 12dp gap, portrait, no scroll and no drag | delivered | Emulator screenshots |
| E02-REQ-07, E02-REQ-08, E02-REQ-09 | Any state | Every colour and size from the theme tokens, the accent only on the unit, active controls and the route line, the dark theme under a light system theme | delivered | Theme test and an emulator screenshot |
| E02-REQ-10, E02-REQ-11, E02-REQ-44 | A tap on the speed, a call resident shown, a link drop | No reaction on the speed, no dialog, toast, snackbar or overlay above the bands, no connection error in the stage | delivered | JVM interaction test |
| E02-REQ-45 | A call resident shown, the rider tries to open settings | No settings sheet opens while a call holds the stage | vacuous until s06: there is no sheet to open yet, and the rule is re-proven in s06 with the call resident present | deferred to s06 |
| E02-REQ-76, E02-REQ-77, E02-REQ-78, E02-REQ-79, E02-REQ-80, E02-REQ-81, E02-REQ-82 | 1:12 and 24,8 km at 360dp width, then at 320dp | `1:12`, `24,8 км`, the average from distance over elapsed and marked derived in semantics, two columns below a 340dp screen width with the average dropped first | delivered | JVM format test |
| E02-REQ-83, E02-REQ-84, E02-REQ-85 | Frames only, then a full-size card | Values change only with a frame; a card hides the metrics row entirely | delivered | JVM test and an emulator screenshot |
| E02-REQ-86, E02-REQ-87, E02-REQ-88, E02-REQ-89, E02-REQ-90, E02-REQ-91 | Live, stale and no-link states, `P 84` and `C 61`, `C 12` | 32dp rail, 8dp dot in green, amber or red, frame age in whole seconds from 3 s, batteries as `P nn` and `C nn` with the danger token below 15%, GPS as no fix, 2D or 3D | delivered | JVM state test and an emulator screenshot |
| E02-REQ-92 | A tap on the clock with no handler yet | The clock is shown as text and is not a target; no settings sheet opens | placed, not wired (s06): the sheet and the clock action arrive in s06 | JVM rail test (`targets exist only where a handler is wired`) and an emulator screenshot |
| E02-REQ-93, E02-REQ-94, E02-REQ-95, E02-REQ-96 | No media pipeline, no missed call, taps outside the wired targets | No 44dp player button without a pipeline, the 28dp chip slot with a 44dp target stays reserved and empty, taps outside a wired target do nothing | delivered | JVM rail test and an emulator screenshot |
| E02-REQ-97 | Link down with no fallback handler yet | 72dp rail with «Связи нет · N с»; the 48dp «Минимальный + свой GPS» button is laid out but not drawn | placed, not wired (s07): the button and the mode arrive in s07 | JVM state test and the emulator screenshot `e02-s01-link-down-expanded.png` |
| E02-REQ-98, E02-REQ-99, E02-REQ-100 | The rail expanded, then incompatible versions | The map band stays at 30% and the extra 40dp comes from the center stage, the rail is never covered, and «Версии несовместимы» shows when the ranges do not overlap | delivered | JVM state test and an emulator screenshot |

State vocabulary: delivered — the behaviour exists and is checked at this story's level; partial — part is delivered and the rest is named with the story that finishes it; placed, not wired — the element is laid out but has no handler, so the rail draws no target and no dead button (E02-REQ-134); vacuous — the rule cannot be exercised before its surface exists.

Verify: `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, the emulator shows the ride screen with both stages and the four bands, the arbitration test passes on a clock that never sleeps, and the rail test proves that a target with no handler is no target: the clock stays plain text and the fallback button is laid out but not drawn.

**Done when**

- The ride screen opens from the shell with `RideUiState` on a `StateFlow`, the four bands and the theme taken from DESIGN.md tokens.
- The stage test proves 148sp and 60sp change only by resident kind or a value that does not fit, and that the strip and the chip keep stage A.
- The arbitration test proves the four priorities, the 120ms preempt, the two entry durations (a swap entry over 120ms after the 180ms exit, an entry with no departing resident over 180ms) and the 600ms return in the previous size.
- The acceptance table marks every requirement row as delivered, partial, placed but not wired or vacuous, and names the story that finishes the rest; the clock tap (s06) and the fallback button (s07) are never reported as checked here.
- The band arithmetic test proves 32 + 260 + 242 + 12 + 234 = 780dp and the same total with the rail expanded to 72dp.
- Emulator screenshots are attached to the PR: both stages, `104`, `0`, no clipped digit, the dark theme under a light system theme.
- `gradlew.bat test`, `gradlew.bat lint` and `gradlew.bat assembleDebug` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Композиция, тема и токены; Ступени скорости; Центральная сцена и арбитраж; Метрики; Статус-строка), Done when
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Seams (шов центральной сцены), Instrumentation, Chunky story slice map
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Colors, Typography, Layout & Spacing, Elevation & Depth, Shapes, Components
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections Screen Bands and Layout, Speed Stages, Center Stage
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-9, AD-10, AD-14, Операционный конверт
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, sections Decision, Verification
- policy — AGENTS.md, sections Conventions that differ from defaults, Running and verifying

## Notes

- Decision: 2026-12-11 — the contract's eight-story split is adopted as written; this story keeps its 73 requirements and is not cut into a bands half and a slot half, because a band without the slot cannot be verified as a screen and the cut would divide a layout layer rather than a journey (`E02-AS-9` keeps that option open without a coverage change).
- Decision: 2026-12-11 — `OKR-2` and `OKR-4` are claimed and measured by story 8; this story lays the first-draw path and the stage events that measurement reads, while the epic's OKR table names it as the owner of the behaviour.
- Decision: 2026-12-11 — the card entry has two durations, and both DESIGN.md motion tokens are named in the criteria: an entry with no departing resident fades in over 180ms (`CARD_ENTER_MS`, `motion.card-enter`), an entry on a swap comes over 120ms after the 180ms exit (`STAGE_ENTER_MS`, `motion.stage-swap`). `E02-REQ-34` and `E02-REQ-33` are read together; the earlier wording of `E02-REQ-34` claimed 180ms for both cases and lost to the swap rule.
- Decision: 2026-12-11 — the acceptance table carries a State column, because a delivered screen and a wired control are not the same fact: the clock and the fallback button are laid out here and wired in s06 and s07, so their rows read «placed, not wired» and never «delivered».
- Assumption: the fake frame source and the loopback transport come from `E01` stories 3 and 8; this story adds only the fake data it needs and leaves `:protocol` untouched.
- Extra check beyond the criteria (high risk): run the arbitration test with the loser's own timer already expired, so the stage cannot restore a resident that its source has dropped.
