---
tracker_id: ""
id: 6
type: story
title: "Settings sheet and 7:1 contrast: map tone, high contrast and brightness"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-112", "E02-REQ-113", "E02-REQ-114", "E02-REQ-115", "E02-REQ-116", "E02-REQ-117", "E02-REQ-118", "E02-REQ-119", "E02-REQ-120", "E02-REQ-121", "E02-REQ-122", "E02-REQ-123", "E02-REQ-124", "E02-REQ-125", "E02-REQ-126", "E02-REQ-127", "E02-REQ-128", "E02-REQ-129", "E02-REQ-130", "E02-REQ-131"]
okrs: []
invariants: ["INV-10"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#colors", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#settings", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "AGENTS.md"]
after: [1, 3]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Settings sheet and 7:1 contrast: map tone, high contrast and brightness

## Description

One settings sheet, opened from the clock, carries the rider's three settings: map tone dark or light independent of the interface theme, high contrast on or off, and screen brightness from 20% to 100% with 75% as the default. Each applies at once — the map crossfades over 240ms without moving a band — and each survives a process restart, with every ride value measured at 7:1 or higher.

## Requirements

- **E02-REQ-112 — One sheet:** The companion shall open one settings sheet, and only from the clock in the status rail.
- **E02-REQ-113 — Sheet level:** The companion shall keep the settings sheet at one level, closed by a downward swipe or a scrim tap.
- **E02-REQ-114 — Map tone setting:** The companion shall offer the map tone setting with two values, dark and light. (R8)
- **E02-REQ-115 — Tone default:** The companion shall apply the dark map tone by default.
- **E02-REQ-116 — Tone independent:** The companion shall apply the map tone setting independently of the interface theme. (R31)
- **E02-REQ-117 — Tone crossfade:** WHEN the rider changes the map tone, the companion shall crossfade the map style over 240ms.
- **E02-REQ-118 — Tone no reflow:** WHEN the rider changes the map tone, the companion shall not move bands or recreate cards.
- **E02-REQ-119 — Contrast setting:** The companion shall offer a high contrast setting with on and off. (R10)
- **E02-REQ-120 — Brightness range:** The companion shall offer a screen brightness setting from 20% to 100% with 75% as default. (R8)
- **E02-REQ-121 — Brightness window:** The companion shall apply the brightness setting to the window attributes and not to a wakelock. (AD-10)
- **E02-REQ-122 — Settings persist:** The companion shall persist map tone, high contrast, and brightness across restarts. (R8)
- **E02-REQ-123 — No profiles:** The companion shall not offer screen profiles or a profile switcher.
- **E02-REQ-124 — Filter read-only:** The companion shall show the notification filter row read-only with the hint that it changes on the primary. (R17)
- **E02-REQ-125 — Link read-only:** The companion shall show the link row read-only with the link state and the frame age.
- **E02-REQ-126 — Screen on:** WHILE the ride layout is visible, the companion shall keep the screen on with `FLAG_KEEP_SCREEN_ON`. (AD-10)
- **E02-REQ-127 — Contrast floor:** WHILE high contrast is on, the companion shall keep every ride value at a contrast ratio of 7:1 or higher. (INV-10)
- **E02-REQ-128 — Normal mode too:** The companion shall render ride values with token pairs that reach 7:1 in normal mode as well. (INV-10)
- **E02-REQ-129 — No transparency:** WHILE high contrast is on, the companion shall remove transparency under value text.
- **E02-REQ-130 — Stale readable:** The companion shall keep the stale token at 7:1 or higher on the background.
- **E02-REQ-131 — Attribution floor:** The companion shall keep the map attribution at 4.5:1 or higher in both map tones.

## Invariants & Boundaries

- Binding invariants: `INV-10` (ride values hold 7:1 contrast, and high contrast never drops below it).
- Must not change: the interface theme is always dark; the map tone never changes it.
- Must not change: the notification filter row is read-only and no settings frame exists in `:protocol` (ADR-009).
- Must not change: `FLAG_KEEP_SCREEN_ON` keeps the screen on and brightness goes to the window, never to a wakelock (ADR-010).
- Boundary: the map renderer is `E03`; the crossfade is proven on the placeholder and the style seam it will receive.
- Boundary: denied states and `minimal-fallback` are story 7.
- Waits on the stand: `G5` contrast in the sun and the brightness on a live panel stay open until two phones exist.

## Verification

Gates V4 and G5, level **both**. The JVM tests hold persistence and the window port; the emulator screenshots hold the sheet, the crossfade and the measured contrast of the value pairs.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-112, E02-REQ-113 | A tap on the clock, a downward swipe, a scrim tap | One sheet at one level opens from the clock and closes on either gesture | Emulator interaction |
| E02-REQ-114, E02-REQ-115, E02-REQ-116, E02-REQ-117, E02-REQ-118 | Tone dark to light while the system theme is light | Two values, dark by default, the interface stays dark, the map style crossfades over 240ms, and no band moves or card is recreated | Emulator screenshot series and a JVM state test |
| E02-REQ-119, E02-REQ-127, E02-REQ-128, E02-REQ-129 | High contrast on, then off | A 7:1 floor for every ride value in both modes, and transparency removed under value text in high contrast | Contrast measurement test and an emulator screenshot |
| E02-REQ-120, E02-REQ-121 | Brightness at 20%, 75% and 100% | The range is 20-100% with 75% as the default, and the value reaches the window attributes | JVM test on the window port and an emulator check |
| E02-REQ-122 | Change all three, kill the process, reopen | The same three values come back | JVM test across a process restart |
| E02-REQ-123 | The sheet | No screen profile and no profile switcher | Emulator screenshot |
| E02-REQ-124, E02-REQ-125 | The filter row and the link row | The filter row is read-only with the hint that it changes on the primary; the link row is read-only with state and frame age | Emulator screenshot |
| E02-REQ-126 | The ride layout visible | The screen stays on through `FLAG_KEEP_SCREEN_ON` | JVM test on the window port |
| E02-REQ-130, E02-REQ-131 | The stale token and the attribution in both map tones | 7:1 or higher for the stale token and 4.5:1 or higher for the attribution | Contrast measurement test |

Verify: the process-restart test returns the same tone, contrast and brightness, the screenshots show one sheet at one level with the interface still dark after the tone change, and every value pair measures at 7:1 or higher in both modes.

**Done when**

- One sheet at one level opens from the clock and closes on a swipe or a scrim tap.
- Map tone has two values, applies independently of the interface theme, crossfades over 240ms and moves no band.
- High contrast and normal mode both hold every ride value at 7:1 or higher, with transparency removed in high contrast.
- Brightness spans 20-100% with 75% as the default and lands on the window attributes.
- All three settings survive a process restart, and no screen profile appears anywhere.
- `G5` in the sun is recorded as open until two phones exist (`E02-AS-5`).
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Настройки и тема; Контраст), Done when (G5, V4)
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Product specifics, Changes to the parent
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Colors, Typography, Components
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections Settings, Accessibility Floor
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-14, Энергетический конверт
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- policy — AGENTS.md, section Policy

## Notes

- Decision: 2026-12-11 — three settings, no profiles: map tone, high contrast and brightness; the `minimal-fallback` mode is not a setting and lives in story 7 (R8, DESIGN.md, EXPERIENCE.md#settings).
- Decision: 2026-12-11 — brightness writes the window attributes and the screen stays on by flag; no wakelock is taken and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` is never declared (ADR-010, AGENTS.md).
- Extra check beyond the criteria (high risk): measure every value pair from the theme object in a unit test, so a later token change cannot drop a value below 7:1 without a red test.
