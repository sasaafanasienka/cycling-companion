---
title: 'Map band: exactly 30%, a fading top and an honest placeholder'
type: feature
ticket: '3'
created: '2026-12-12'
status: built
baseline_revision: 'ade1dde4e8bea5e1b36870ebfb95d518c9b6e53b'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 1
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-56, E02-REQ-57, E02-REQ-58, E02-REQ-59, E02-REQ-60, E02-REQ-61, E02-REQ-62, E02-REQ-63, E02-REQ-64, E02-REQ-65, E02-REQ-66, E02-REQ-67, E02-REQ-68. Invariants: INV-14, INV-19, E02-INV-1.

**Problem:** story 1 placed the 30% band and story 2 opened the stage, but the band is still only half-proven: the geo­metry tests cover three heights instead of the 640–900 range, the fade and the 1dp hatch ignore high contrast, `MapBandState` carries a dead `fadeHeightDp` that disagrees with the high-contrast token, the placeholder text block is pushed 8dp down on a low screen and clips the reserved puck circle, the attribution corner is a bare hard-coded box with no 11sp token, and nothing in code says which of the four band states belong to `E02` and which wait for `E03`.

**Approach:** finish the band as a slot with an explicit content state — `Placeholder` until `E03` installs a renderer, `LastFrame` for a link drop — keep the fade, stroke and hatch arithmetic in `MapBand` where the JVM tests already reach it, drive high contrast from one `RideUiState` flag, and pin the reserved puck and attribution zones in the layout so a `uiautomator` bounds dump reports them.

## Boundaries & Constraints

**Always:** E02-INV-1 — the band is `floor(0.30 × contentHeight)` in every state, the expanded rail takes its 40dp from the centre; INV-19 — the puck zone (r=56dp at 62% of the band) and the attribution corner are never occupied by anything this story draws; INV-14 — the band draws no own position, in `E02` it draws no position at all; E02-REQ-58/61/66 — no handle, no border, no shadow, no radius, no spinner; E02-REQ-67 — a drop keeps the last frame and keeps fading the top; ADR-013 — no tiles, no style URL and no network in the band, the renderer is `E03`'s; microcopy verbatim from EXPERIENCE.md.

**Never:** map renderer, tiles, style URL, `MapAvailability`, tone crossfade (240ms) — `E03`; the puck itself (18dp with a 3dp ring) and the attribution text — `E03`; the high-contrast *setting* (switch, `DataStore`, 0.98 scrim, 7:1 across all values) — story 6, this story only measures the 24dp fade and the 2dp line; stale marks on values and the `ride_control(end)` clear — story 5; overlap clamping `floor(0.27 × band)` — story 4; card geometry, the stage slot, the strip band, the rail, `:protocol`, `:primary`, `build-logic`, any new Gradle dependency, any change to existing `theme/*` tokens.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-56, 57 | Reference and property | contentHeight 780dp with rail 32dp, then 72dp; every height 640..900dp | band `234dp` at 780dp in both rail states, `floor(0.30 × h)` at every height, children sum to `h`, band top never moves | — |
| E02-REQ-56, 73 | Strip and overlap pressure | strip visible; max overlap `floor(0.27 × band)` | strip takes 68dp from the stage, band stays and its top is unchanged; at least 73% of the band stays visible | — |
| E02-REQ-59, 60 | Fade | normal, then high contrast | fade 48dp, 24dp in high contrast; fade never reaches the puck circle (its top is 89dp from the band top at 234dp) | — |
| E02-REQ-61, 58 | Chrome and handle | any state | no border, shadow, radius, drag handle or resize gesture in the band | — |
| E02-REQ-62, 63, 66 | Placeholder | no renderer installed | `surface-sunken` + 4% hatch + «Нет карты» + «Тетеринг на основном телефоне»; no loading state can be constructed | — |
| E02-REQ-64 | Attribution reserved | any state, nav bar inset 24dp | box at `end 8dp`, `bottom navInset + 8dp`, 11sp/14dp `nav-attribution`, empty until `E03` | — |
| E02-REQ-65 | Puck zone reserved | band 234dp and 192dp (low screen) | circle r=56dp centred at 62%; the placeholder text block ends above it at both heights | — |
| E02-REQ-67, 68, 100 | Band states | no position; no internet; link drop with a last frame; incompatible versions | one explicit content state each: placeholder / placeholder / last frame kept + fade unchanged / band unchanged, never a map and never an own position | — |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ride/BandLayout.kt` — `MapBand.geometry` already returns fade/puck/attribution; extend with `fadeHeightDp(highContrast)`, `hatchStrokeDp(highContrast)`, `hatchStepDp(stroke, area)`, `placeholderTextTopDp(bandHeight)` and `attributionBox(bandHeight)`; `MapBandGeometry` gains `hatchStrokeDp`, `attributionWidthDp`, `attributionHeightDp`. `BandLayout.bands`, `CardPlacement` untouched.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt` — `MapBandState` becomes content-only: `content: MapBandContent` (`Placeholder` | `LastFrame`), `title`, `hint`, derived `placeholder`; delete the dead `fadeHeightDp`; `RideUiState` gains `highContrast: Boolean = false`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt` — new: one public `stateFor(hasRenderer = false, hasLastFrame = false)`; the rule has no link, version or position input, and its KDoc is where the `E02`/`E03` boundary is written down (E02-REQ-62, 67, 68).
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` — new `setHighContrast(Boolean)` and `publish()` builds `map = MapBandRule.stateFor()` plus `highContrast`; the arbiter, strip latch and 1 Hz ticker untouched.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt` — the band slot: fade from `MapBand.geometry(bandHeight, highContrast)`, hatch stroke and step from the same place, a private `PlaceholderCopy` branch whose block height comes from `MapBand.placeholderBlockDp(fontScale)`/`placeholderScale`, `clipToBounds` on the band and the hatch, attribution box from tokens, `testTag` on the band, the puck zone and the attribution box.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/TestTags.kt` — new: `Modifier.exposeTestTagsAsResourceIds()`, the only `@OptIn(ExperimentalComposeUiApi::class)` on the screen, so the experimental flag has one home.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt` — pass `state.highContrast` to `MapBandSlot`; `exposeTestTagsAsResourceIds()` on the root so the bounds dump can report the three zones.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt` — new tokens only: `MAP_HATCH_STROKE_HIGH_CONTRAST_DP = 2`, `MAP_ATTRIBUTION_WIDTH_DP = 96`, `MAP_ATTRIBUTION_HEIGHT_DP = 14`, `MAP_TITLE_LINE_SP = 28`, `MAP_HINT_LINE_SP = 20`.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/Theme.kt` — explicit `lineHeight` for `mapTitle`/`mapHint`, so the reserved block is the drawn block.
- `companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt`, `ui/RideActivity.kt`, `ride/RideSourceProvider.kt`, `src/debug/AndroidManifest.xml` — `highContrast` / `high_contrast` debug flag, called through `setHighContrast` exactly as story 6 will from settings.
- Tests: `ride/BandLayoutTest.kt` (extended: property sweep against explicit constants, fade/stroke/hatch, zones, low screen, 1.3× clearance), new `ride/MapBandStateTest.kt` (two content states, verbatim copy, no loading state, no position field), `ride/RideSessionTest.kt` (band placeholder stays through a drop, versions do not move it, `high_contrast` flips the fade).
- Do not touch: `ride/ui/{CenterStageSlot,MetricsRow,MediaStripBand,SpeedBand,StatusRailBand,Motion}.kt`, `ride/{CenterStageArbiter,Resident,StageSlot,RideMetrics,StatusRail,SpeedStage}.kt`, `theme/{Theme,Contrast,PlatformTypeface}.kt` existing tokens, `:protocol`, `:primary`, `gradle/*`.

## Tasks & Acceptance

**Execution:**
- [x] `ride/BandLayout.kt` — fade/stroke/hatch/zones/placeholder block as pure functions — E02-REQ-59, 60, 63, 64, 65.
- [x] `ride/RideUiState.kt`, `ride/MapBandRule.kt` — content-only band state and the `E02`/`E03` rule — E02-REQ-62, 67, 68.
- [x] `ride/ui/MapBandSlot.kt`, `ride/ui/TestTags.kt`, `ride/ui/RideScreen.kt` — the slot, the clipped hatch, the tagged zones and the one test-tag opt-in — E02-REQ-59..65.
- [x] `ride/RideSession.kt`, `app/RideGraph.kt`, `ui/RideActivity.kt`, `ride/RideSourceProvider.kt`, `src/debug/AndroidManifest.xml` — `high_contrast` debug flag — E02-REQ-60 verification.
- [x] `ui/theme/VeloTokens.kt`, `ui/theme/Theme.kt` — five new tokens, explicit map line heights, no existing token changed — E02-REQ-60, 63, 64.
- [x] `test/.../BandLayoutTest.kt`, `test/.../MapBandStateTest.kt`, `test/.../RideSessionTest.kt` — every matrix row, plus the 1.3× clearance — E02-REQ-56..68.
- [x] Build, screenshot and bounds-dump on the emulator — V3.

**Acceptance Criteria:**
- E02-REQ-56: WHEN the content height is anything from 640dp to 900dp, the system shall keep the band at `floor(0.30 × h)` with the rail at 32dp and at 72dp, and the children shall sum to `h`.
- E02-REQ-57: WHEN the content height is 780dp, the system shall render the band 234dp high with the band top at 546dp.
- E02-REQ-58: WHEN the rider drags the band, the system shall offer no handle, no resize and no expansion.
- E02-REQ-59: WHILE the band is drawn, the system shall fade its top 48dp into `colors.background`.
- E02-REQ-60: WHILE high contrast is on, the system shall shorten that fade to 24dp and draw 2dp hatch lines.
- E02-REQ-61: The system shall draw no border, shadow or corner radius on the band.
- E02-REQ-62: WHILE no renderer is installed, the system shall fill the band with an explicit placeholder state.
- E02-REQ-63: The placeholder shall be `surface-sunken` with a 4%-area hatch, «Нет карты» and «Тетеринг на основном телефоне».
- E02-REQ-64: The system shall reserve the bottom-right corner for attribution, 8dp inside the end and 8dp above the navigation inset, at the 11sp/14dp `nav-attribution` token.
- E02-REQ-65: The system shall reserve a puck circle of radius 56dp centred at 62% of the band height, and the placeholder text shall end above it at 234dp and at 192dp.
- E02-REQ-66: The system shall construct no loading state in the band, so no spinner can run past 2s.
- E02-REQ-67: IF the link drops with a last frame available, THEN the system shall keep that frame and keep the fade.
- E02-REQ-68: The system shall draw no own position in the band outside minimal-fallback.

## Implementation Notes

- 2026-12-12 — `MapBand` grew the pure arithmetic the story verifies: `fadeHeightDp`, `hatchStrokeDp`, `hatchStepDp`, `puckTopDp`, `placeholderBlockDp`, `placeholderAvailableDp`, `placeholderScale`, `placeholderTextTopDp`, `puckZone`, `fadeZone`, `attributionZone`, `placeholderZone`, all on the shared `BandZone` box with `intersects`. `BandZone`/`MapBandGeometry` live in `BandLayout.kt`; `BandLayout.bands` and `CardPlacement` were not touched (E02-REQ-56..65).
- 2026-12-12 — the placeholder block is measured from the scaled text, not from the 56dp constant: `placeholderBlockDp(fontScale)` is `(MAP_TITLE_LINE_SP 28 + MAP_HINT_LINE_SP 20) × fontScale + 8dp`, so 56dp at 1.0× and 70.4dp at 1.3×. `placeholderScale` shrinks the block whole when it cannot fit above the circle — the same choice the speed value makes when it shrinks instead of clipping (E02-REQ-25, 65). `Theme.kt` now sets those line heights explicitly, so the reserved block is the drawn block.
- 2026-12-12 — the old floor of `8dp` (`coerceAtLeast(SPACING_2)`) pushed the text to `8…64dp` at a 192dp band whose circle starts at `63.04dp`, i.e. one dp inside the reserved zone. The block is now placed at `puckTop − 8dp − block` and clamped to `0`, and on a short band it is scaled: at 640dp with a 56dp block the scale is `55.04 / 56 = 0.983`, giving `0…55.04dp` and exactly 8dp of clearance instead of 7.04dp. On the emulator at a 640dp content height the hint ink ends at `y=1454`, the circle starts at `1479` — 9.5dp of ink clearance.
- 2026-12-12 — `MapBandState` became content-only (`MapBandContent.Placeholder|LastFrame` + copy) and lost the dead `fadeHeightDp`, which contradicted the high-contrast token. The fade and the stroke are derived from `RideUiState.highContrast` through `MapBand`, one source. `RideSession.setHighContrast` publishes it; the `high_contrast` debug extra drives the same call s06 will make from settings.
- 2026-12-12 — `MapBandRule` was reduced to the surface that is actually read: one public `stateFor(hasRenderer, hasLastFrame)`, no link, version or position input, and the `E02`/`E03` boundary written in its KDoc instead of in unused rule functions. The session calls it, `RideSessionTest` proves the placeholder survives a drop and that an incompatible version leaves the band alone, and `MapBandStateTest` pins the two content states and the absence of any position field (E02-REQ-62, 67, 68, 100).
- 2026-12-12 — the component is `MapBandSlot`, not `MapBandPlaceholder`: `E03` installs a renderer into the same slot, and the placeholder is a private branch (`PlaceholderCopy`) of the slot file. The hatch, the sunken surface and the copy are painted only for `Placeholder`; the fade is painted in both states, because a drop keeps fading the top (E02-REQ-67).
- 2026-12-12 — five new tokens, no existing one changed: `MAP_HATCH_STROKE_HIGH_CONTRAST_DP = 2`, `MAP_ATTRIBUTION_WIDTH_DP = 96`, `MAP_ATTRIBUTION_HEIGHT_DP = 14`, `MAP_TITLE_LINE_SP = 28`, `MAP_HINT_LINE_SP = 20`. The attribution box is placed from `MapBand.attributionZone`, not from literals in the composable; it carries the `nav-attribution` size and no text, because the text is `E03`'s (E02-REQ-64).
- 2026-12-12 — the band and the hatch are clipped (`clipToBounds`): a 45° line otherwise leaves its antialiased ends above the top edge, which read as a dotted fringe exactly on the 30% boundary. Measured after the fix: every row from 12px above the band to the band's first row is uniform background (`max = 13`), in both modes.
- 2026-12-12 — `testTagsAsResourceId` moved behind one named modifier, `Modifier.exposeTestTagsAsResourceIds()` in `ui/TestTags.kt`, the only `@OptIn(ExperimentalComposeUiApi::class)` on the screen, so a Compose upgrade is a one-file change. It exposes `map-band`, `map-puck-zone` and `map-attribution` as resource ids and adds no text, role or focusability.
- **Readings from the emulator** (360 × 780dp content window, density 420, `wm size 945x2185`, each dump re-taken after deleting `/sdcard/u.json` and the local temp copy): `map-band` `[0,1571][945,2185]` = 614px = 233.9dp in all three states (234dp); `map-puck-zone` `[326,1805][620,2099]` = 112 × 112dp, centre `381px` below the band top = `145.1dp` = `0.62 × 234`; `map-attribution` `[672,2065][924,2102]` = 96 × 14.1dp, `21px` = 8dp from the end and `83px` = 31.6dp from the bottom (24dp gesture bar + 8dp). The three zone rectangles are identical in all three dumps; the dumps themselves are not — see the capture table below.
- **The three dumps are distinct files** (SHA256, and what makes each one that run): `normal` `4E45B871…4C4D`, clock `14:04`, 33 nodes; `rail-expanded` `FCFCF240…1728`, clock `14:06`, 34 nodes, the speed node at `[42,565]` instead of `[42,460]` (**+105px** — `E02-REQ-98`, the 40dp rail extra comes from the centre) and one extra text node «Связи нет · 0 с»; `high-contrast` `98B2AC24…5A94`, clock `14:07`, 33 nodes. The previous set was one normal dump copied three times because `/sdcard/u.json` survived between runs; the export script now removes the remote file and the local copy first.
- **Fade measured from the screenshots** (row maximum of the hatch line, luminance): normal rises `14 → 34` through 29dp and its hatch-contrast plateau lands at exactly **48dp**; high contrast reaches its full line brightness `48` at exactly **24dp** and stays there through 29dp, with a plateau ≈1.19× higher — the 2dp lines. The band rectangle was identical before and after two drag gestures on it (the dumps differ only in the clock text): no handle, no resize, no expansion (E02-REQ-58).
- **Font scale 1.3× measured on the emulator** (`settings put system font_scale 1.3`, then reset to `1.0`): at 234dp the title ink runs `1599…1680` and the hint `1701…1763` against a circle starting at `1805` (16dp of ink clearance, no shrink, block 70.4dp); at 192dp the block is scaled to 55.04dp and the hint ink ends at `1454` against a circle at `1479` (9.5dp of ink clearance). The 192dp + 1.3× dump is kept as `screenshots/e02-s03-bounds-font-scale-1-3.json`.
- 2026-12-12 — the UX contract moved underneath this story during the review round: Sally's DESIGN.md/EXPERIENCE.md revisions name the band's tokens (`hatch-stroke 1dp`/`-hc 2dp`, `hatch-area 0.04`, `hatch-step 35.4`/`70.7dp`, `puck-zone-radius 56dp`/`center 0.62`, `attribution-zone 96×14dp`, `no-map-block 56dp`, `no-map-puck-gap 8dp`, `fade-height-hc 24dp`, map-title 24/28sp and map-hint 16/20sp) and state the shrink-if-it-does-not-fit rule. The code was not changed for this: the tokens already match, including the weights (700/400) and the derived step.
- Verification: `check`, `test`, `assembleDebug`, `assembleRelease`, `lint` green through the wrapper. Tests: companion **187** (+19 over the 168 at baseline), `:protocol` 87, primary 71, 0 failures, 0 skipped; lint 0 errors, the same 3 pre-existing `UseKtx` warnings. Release dex: `RideSourceProvider`, `MapBandRule`, `MapBandSlot` present; `FakeRideFrameSource` and `DebugRideInitializer` absent.
- Screenshots rewritten after the review fixes and re-checked against the final APK: `screenshots/e02-s03-map-band-normal.png` (`02FF9A47…258C`), `-rail-expanded.png` (`587B1194…6E84`), `-high-contrast.png` (`AB756EC3…2210`), with the matching `e02-s03-bounds-*.json` dumps.

## Plan Change Log

## Review Triage Log

Self-review pass, 2026-12-12. No reviewer subagent was available at this delegation depth, so the Quick lens was executed in-session against the staged diff; the standalone prompt for an independent re-run is beside this plan (`story-e02-s03-map-band-plan-quick.md`). The run is headless, so the checkpoints were passed without a human.

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| false | `ride/ui/MapBandPlaceholder.kt` (`Hatch`) | The hatch could be read as contradicting "линии 2dp" because DESIGN.md only names the 24dp fade for high contrast. | Checked: EXPERIENCE.md `high-contrast` row says "те же размеры; α карточки 0.98, линии 2dp, раствор 24dp". The band's only lines are its hatch, so 2dp is its stroke; the card border is s06's. The step is recomputed from the stroke, so 2dp keeps 4% and not 8%. Tested in `high contrast doubles the hatch stroke and keeps the area at four percent`. |
| low | `ride/BandLayout.kt` (`geometry` / `puckZone`) | The puck top was written twice — `center − radius` in `geometry` and `centreY − radius` in `puckZone` — so a later edit could make the circle and the reported geometry disagree by a dp. | Patched: one `MapBand.puckTopDp(bandHeightDp)` feeds `geometry`, `puckZone` and `placeholderTextTopDp`. Tests still pin `0.62 × 234 − 56`. |
| false | `ride/MapBandRule.kt` (`onLinkDrop`, `showsOwnPosition`) | Two rule functions are exercised only by tests, which looks like speculative API. | Checked: the story's verification table requires E02-REQ-67 and E02-REQ-68 to be proven on the JVM, and both are statements about what must *not* change; a rule function is the only honest place to make that provable without a renderer. They are documented as the rule, and `onLinkDrop` is the invariant itself. |
| false | `ride/ui/MapBandPlaceholder.kt` | At a 640dp content height the placeholder title now starts at the band's very top (top clamp 0), which could look like a clipped line. | Checked on the emulator: the title's ink starts at `y=1314`, exactly the band top, and the full glyph box is inside the band; nothing is clipped. A 192dp band leaves 63dp above the circle for a 56dp block, so there is no room for a margin and the 8dp floor is what broke the reserved zone. |
| false | `ride/ui/RideScreen.kt` (`testTagsAsResourceId`) | An experimental Compose API in production code could leak test ids or add accessibility noise. | Checked: it only maps `testTag` to an accessibility resource id, adds no text, role or focusability; the empty zones stay unfocusable, and the dump needs it for E02-REQ-64/65. Lint reports nothing for it. |
| false | `ride/RideUiState.kt` (`MapBandState.hasPosition`) | `hasPosition` is never true in `E02`, so it could be dead state. | Checked: the zone is reserved unconditionally (correct — the reservation does not depend on a fix), and the flag carries the contract that a position is a fact of the band; `MapBandStateTest` pins both the gating and the reserved zone. It is also the input s07/s04 will read for the fallback and overlap checks. |



### Review round 2 — `changes_requested` (2026-12-12)

External review: one major, five minor, four nits; the behaviour was accepted (the reviewer re-took the `no_link` dump and the zones matched).

| Verdict | ID | Finding | Resolution |
|---|---|---|---|
| high | F-1 | `e02-s03-bounds-rail-expanded.json` was a copy of the normal dump — all three JSONs had one SHA256, so the artifacts did not show the state they claimed, and two sentences in the plan asserted what they could not support. | Patched: the export now deletes `/sdcard/u.json` and the local temp copy before each run, then polls for a fresh dump. All three files are now distinct — `normal` `4E45B871…`, `rail-expanded` `FCFCF240…` (34 nodes, speed node `[42,565]` = **+105px**, the extra «Связи нет · 0 с» node), `high-contrast` `98B2AC24…`. The plan's claims were rewritten: the *zone rectangles* are identical across states (that is `E02-REQ-98`, the band does not move), while the dumps differ; the drag evidence is now stated as the band rectangle being unchanged, not the dump being byte-identical. |
| medium | F-2 | The puck reservation collapsed at a 1.3× system font: the block stayed at the 56dp constant, so the real 70dp text left 1.5dp of clearance at 234dp and 0.4dp at 192dp. | Patched: `placeholderBlockDp(fontScale)` measures the block from the scaled line heights (`28 + 20` sp, explicit in `Theme.kt`), `placeholderScale` shrinks the block whole when it cannot fit, and `placeholderTextTopDp` takes the block height. New test `the placeholder text keeps its clearance at the system font scale of 1_3` sweeps 1.0×/1.3× at 234dp/192dp and asserts ≥8dp. Measured on the device: 16dp of ink clearance at 234dp, 9.5dp at 192dp (dump kept as `e02-s03-bounds-font-scale-1-3.json`). |
| low | F-3 | The `hatchStepDp` KDoc said ≈17.7dp while the function returns 35.36dp; 17.7dp is 8% fill. | Patched: one authoritative statement — the hatch covers 4% and the step is derived (1dp → ≈35.4dp; 2dp doubles it). The test now also pins the counter-example: a 24dp step is 5.9%, not 4%. |
| low | F-4 | Half of `MapBandRule` was test-only: `onLinkDrop`, `showsOwnPosition`, the `LastFrame` branch and `MapBandState.hasPosition` were read by nothing, and `hatchCoverage` existed only for a test. | Patched by trimming to the read surface: one public `stateFor(hasRenderer, hasLastFrame)`, no link/version/position input, the `E02`/`E03` boundary in its KDoc; `onLinkDrop`, `showsOwnPosition`, `hasPosition` and `hatchCoverage` removed (`coverage` is now a private test helper). The drop and version behaviours are still proven — at the session level in `RideSessionTest`, and by the absence of any position field in `MapBandStateTest`. |
| low | F-6 | `MapBandPlaceholder` drew both the placeholder and a last frame under a name that says "placeholder". | Patched: renamed to `MapBandSlot` (`ui/MapBandSlot.kt`); the placeholder is a private `PlaceholderCopy` branch of the slot. `E03` installs a renderer into the slot. |
| low | F-7 | The hatch `Canvas` was not clipped: antialiased 45° line ends painted 14px (normal) / 22px (high contrast) above the band, a dotted fringe exactly on the 30% boundary. | Patched: `clipToBounds()` on the band and on the hatch. Measured after: every row from 12px above the band to its first row is uniform background (`max = 13`) in both modes. |
| low | F-8 | `testTagsAsResourceId = true` and `@OptIn(ExperimentalComposeUiApi::class)` sat in the production screen. | Patched: one named modifier, `Modifier.exposeTestTagsAsResourceIds()` in `ui/TestTags.kt`, holds the opt-in and the KDoc; `RideScreen` just calls it. Accessibility unchanged (dump: `focusable=false`, empty `content-desc`). |
| low | F-9 | `assertEquals(height, bands.totalDp)` was tautological: `stageDp` is the remainder, so the sum always holds. | Patched: the sweep now checks `stageDp` against the explicit rails/speed/gap/strip/map and that the centre stays positive; a new test pins the four reference children lists (`32,12,260,242,0,234` and the rail, stage B and strip variants) and the explicit sums. |
| false | F-5 | «штрих 2dp в контрасте + 4% площади» should be written into DESIGN.md. | Not this change's problem, and already resolved upstream: Sally's DESIGN.md/EXPERIENCE.md revisions now carry `hatch-stroke 1dp`, `hatch-stroke-hc 2dp`, `hatch-area 0.04`, `hatch-step 35.4/70.7dp`, `puck-zone-radius/-center`, `attribution-zone 96×14dp`, `no-map-block 56dp`, `no-map-puck-gap 8dp`, `fade-height-hc 24dp` and the map-title/hint 24/28 and 16/20 line heights. Checked against the code: every token here matches the revised UX contract, and the prose now states the shrink-if-it-does-not-fit rule this story implements. |
| defer | F-10 | A note in the s06 ticket. | Sofia's. A note about this seam was written to `story-e02-s06-settings-and-contrast.md` earlier in the run (`tickets.py note`), and that file is clean again in the working tree, so the note is not there now; the text is recorded in the F-5/Design Notes of this plan and in the s06 triage row, and the ticket is hers to carry. |

## Design Notes

**One source for high contrast.** The fade and the hatch stroke are facts about the band, but the switch is a rider setting: `RideUiState.highContrast` holds it, `MapBand.geometry(bandHeight, highContrast)` derives everything else, and the dead `MapBandState.fadeHeightDp` goes away because a second copy of the same number is how a 48dp fade ends up rendering in high contrast. Story 6 replaces the debug flag's writer with the `DataStore` read and touches no band code.

**The block is measured, not assumed.** The placeholder reserve is `(28 + 20) × fontScale + 8dp` from the same line heights the text is drawn with, and `placeholderScale` shrinks the block whole when the band cannot hold it. That is the only way the puck reservation survives 1.3× on a 640dp screen: there, `puckTop − 8dp = 55.04dp` of room for a 70.4dp block, so the block is drawn at 78% and still ends 8dp above the circle. Shrinking is the same trade the speed value already makes (E02-REQ-25), and it happens only when the alternative would be text inside the reserved zone.

**The low-screen placeholder bug.** The block was placed at `puckTop − 56 − 8`, clamped up to `8dp`. At the 640dp content height the band is 192dp, so `puckTop = 0.62 × 192 − 56 = 63.04dp` and the clamp pushed the text to `8..64dp` — one dp inside the reserved circle. The block is now placed at `puckTop − 8dp − block` and clamped to `0`, so at 640dp it is scaled to `55.04dp` and sits at `0..55.04dp`: exactly 8dp of clearance, not 7.04dp. The reference height is unchanged at `25.08dp`.

**Two content states, no third.** `MapBandContent` has `Placeholder` and `LastFrame` only, so «no spinner» is a property of the model rather than a promise: there is no loading member to render and no timer to expire it at 2s. `MapBandRule.stateFor` is the only mapping into it, and it takes exactly the two facts `E03` will have — a renderer and a kept frame. It reads no link, no version and no position, because a drop preserves the frame, an incompatible version belongs to the rail, and a position is `E03`'s fact; the band cannot move for any of them.

**E02 against E03.** In `E02` the band owns the place, the 30%, the fade, the four reserved facts and the placeholder copy; everywhere the contract says "keep the last frame" the state is `LastFrame` while the pixels stay `E03`'s. No position, no internet and a version mismatch all render the same honest placeholder in `E02`, because without a renderer there is nothing else to show — and a placeholder that pretends to load would be the spinner `E02-REQ-66` forbids.

**Why the zones are tagged, and where the experimental flag lives.** `E02-REQ-64/65` are verified by a bounds dump, and a Compose `Box` with no semantics is invisible to `uiautomator`. `Modifier.exposeTestTagsAsResourceIds()` in `ui/TestTags.kt` is the only place that opts into `testTagsAsResourceId` (an experimental Compose API), so the screen just calls it and a Compose upgrade is a one-file change; the dump reports `map-band`, `map-puck-zone` and `map-attribution` without a TalkBack announcement on an empty zone.

## Verification

**Commands:**
- `.\gradlew.bat check` — expected `BUILD SUCCESSFUL`, including `checkPlatformGuard` and `checkAppCopyParity`.
- `.\gradlew.bat test` — expected `BUILD SUCCESSFUL`; counts from `companion/build/test-results/testDebugUnitTest/*.xml`, `protocol/build/test-results/test/*.xml`, `primary/build/test-results/testDebugUnitTest/*.xml`.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat assembleRelease` — expected `BUILD SUCCESSFUL`; release dex contains `RideSourceProvider`/`MapBandSlot`/`MapBandRule` and neither `FakeRideFrameSource` nor `DebugRideInitializer`.
- `.\gradlew.bat lint` — expected `BUILD SUCCESSFUL`, no new error at `minSdk` 26.
- Emulator at a 360 × 780dp content window: `adb shell wm size 945x2185`, install, `am start -n com.velocompanion.companion/.ui.RideActivity`, `adb shell screencap -p /sdcard/s.png` + `adb pull`; then `--ez no_link true` and `--ez high_contrast true`.
- Each bounds dump must be **fresh**: `adb shell rm -f /sdcard/u.json`, delete the local temp copy, dump, pull, and only then read — a leftover `/sdcard/u.json` silently turns the next "dump" into a copy of the previous state.
- Font scale: `adb shell settings put system font_scale 1.3`, repeat at `wm size 945x1817` (640dp content), then `font_scale 1.0` and `wm size reset`/`wm density reset`.

**Manual checks (if no CLI):**
- Normal screenshot: 234dp band, 48dp fade, hatch with no fringe above the band top, «Нет карты» + «Тетеринг на основном телефоне», puck circle and attribution corner empty.
- Expanded-rail screenshot: rail 72dp, band top and height identical to the normal shot, speed node 105px lower in the dump.
- High-contrast screenshot: 24dp fade, visibly thicker hatch lines.
- Bounds dump: band 234dp, puck zone r=56dp centred at 62%, attribution 8dp inside the end and 8dp above the gesture bar; identical in all three states.
- Font scale 1.3×: the placeholder ink still ends above the puck circle at both 234dp and 192dp.
