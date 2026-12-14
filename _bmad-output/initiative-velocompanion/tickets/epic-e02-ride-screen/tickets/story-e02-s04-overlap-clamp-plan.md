---
title: 'Card overlap: one limit of floor(0.27 × band) and the puck never covered'
type: feature
ticket: '4'
created: '2026-12-12'
status: built
baseline_revision: '6a37077693e051aba5c9fbfba417e7073f2eadb2'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 2
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#layout--spacing
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-69, E02-REQ-70, E02-REQ-71, E02-REQ-72, E02-REQ-73, E02-REQ-74, E02-REQ-75. Invariants: INV-19.

**Problem:** story 3 reserved the puck circle and the attribution corner, and `CardPlacement` already divides `band × 27 / 100`, but nothing enforces it: `RideScreen` places a fixed 196dp stub, so the clamp is arithmetic no layout reads. Nothing gives growing card content a budget to be cut at, so a taller card would simply draw into the reserved circle, and no JVM property says the card bottom stays above the puck at any band height.

**Approach:** one pure rule owns the single limit `floor(0.27 × band)` and the protected top `min(puck top, attribution top)`; `CardPlacement` derives the card's centre and its maximum height from that rule; `CenterStageSlot` centres content at that centre and caps its height at that budget, clipping the overflow, so text may grow while the card cannot. A `uiautomator` bounds dump proves the numbers.

## Boundaries & Constraints

**Always:** INV-19 — the stage never covers the puck, the attribution, or more than 27% of the band. One limit and one source: the overlap is `floor(bandHeight × 27 / 100)`, the 64dp of DESIGN.md `card-overlap-reference` and `VeloDimens.CARD_OVERLAP_MAX_DP` stays a reference and is never an independent check. The map band keeps exactly 30% and its top never moves, so `floor(0.27 × band)` is 51dp at a 192dp band, not 63dp. The puck zone (r=56dp at 62%) and the attribution zone (96×14dp at `navigationBars + 8dp`) stay reserved and uncovered. At least 73% of the band stays visible. The clamp is layout: content grows, the card does not.

**Never:** the card's content, its sender/text/icon contract, its 3 s and 8 s timers — `E04` and `E05` (the demo body this story draws is a scaffold, not the card). The scene seam, the arbiter, priorities, transitions, `Resident` — story 2. The band's drawing, fade, hatch and placeholder copy — story 3. Settings, high contrast, stale marks, ride end — stories 6 and 5. `:protocol`, `:primary`, `build-logic`, `gradle/libs.versions.toml`, any new dependency, any existing theme token's value. No commit, no branch, no push.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-69, E02-REQ-70 | Reference limit | content 780dp → band 234dp | overlap exactly `floor(0.27 × 234)` = **63dp**, never 64dp; `CardPlacement` allows a card whose bottom is `mapTop + 63` and no deeper | No error expected |
| E02-REQ-69 | Low screen | content 640dp → band 192dp | limit 51dp, recalculated from the band, not carried as a constant; the card bottom is `mapTop + 51` | No error expected |
| E02-REQ-71, E02-REQ-72 | Reserved zones | every content height 640..900dp, nav inset 0..48dp, all four band states | the card rectangle never intersects the puck circle or the attribution rectangle; its bottom never passes `mapTop + min(puckTop, attributionTop)` | No error expected |
| E02-REQ-73 | Visible share | every height 640..900dp | `(band − actual overlap) / band ≥ 73%` — 171 of 234dp at the reference | No error expected |
| E02-REQ-74 | Long text | content that wants to be 600dp tall | the card is capped at the budget (342dp at the reference) and the extra content is clipped, not drawn into the puck zone | Content taller than the budget is cut at the card, never stretches it |
| E02-REQ-75 | Font scale | 1.3× and 2.0× system font | the budget is dp arithmetic and does not read the font scale; the dump shows the same card bottom at every scale | No error expected |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ride/CardOverlap.kt` — **new**: the one rule. `limitDp(bandHeightDp) = bandHeightDp * VeloDimens.CARD_OVERLAP_PERCENT / 100` (integer floor), `protectedTopFromBandTopDp(band, navInset)` = `min(MapBand.puckTopDp(band), MapBand.attributionTopDp(band, navInset))`, `maxOverlapFromBandTopDp` = the min of the two, `centreDp(contentHeight)`, `lowestBottomDp(...)`, `maxHeightDp(...) = min(floor(2 × room), 360)`, `budget(...)` → `CardBudget(centreDp, maxHeightDp, limitDp)` with the derived `lowestBottomDp`, `drawnTopDp(budget, cardHeightDp, riseDp)`, `topDp`, `bottomDp`, `overlapDp`.
- `companion/.../ride/BandLayout.kt` — `CardPlacement.place(...)` keeps its shape, takes `navBarInsetDp` and takes its ceiling from `CardOverlap.budget`; it is the placement rule for a card of known height (an `E04` card, a test), not the slot's path. `MapBand` gains `attributionTopDp(bandHeightDp, navBarInsetDp)` and `attributionZone` calls it, so the zone and the guard are one formula. `BandLayout` (map 30%) untouched.
- `companion/.../ride/ui/CenterStageSlot.kt` — the card branch takes the `CardOverlap.CardBudget` (in stage coordinates) instead of a fixed `cardTopOffsetDp`, measures the content under the budget and places it at `floor(CardOverlap.drawnTopDp(budget, measuredHeightDp, riseDp) × density)`, so the 8dp entry rise cannot push the bottom past the limit; `clipToBounds` cuts content taller than the budget, and the wrapper carries `testTag(CARD_TAG = "stage-card")` for the dump. `CenterCardStub` gains `lines: Int = 0` (0 = today's empty 196dp scaffold).
- `companion/.../ride/ui/RideScreen.kt` — one `CardOverlap.budget(contentHeight, bands.mapDp, navInset)` call, shifted into stage coordinates by `centreDp − stageTopDp`; new `cardContent: @Composable (Resident) -> Unit = { CenterCardStub() }` parameter.
- `companion/.../ui/RideActivity.kt` — `EXTRA_LONG_CARD = "long_card"`: with it, `cardContent = { CenterCardStub(lines = LONG_CARD_LINES) }`. No `RideSourceOptions` change: this is a view scaffold, not a frame source.
- `companion/src/test/kotlin/com/velocompanion/companion/ride/CardOverlapTest.kt` — **new**: the limit at 234/192/252dp, the zone guard sweep, the 73% floor, the long-content cap, the **entry-rise clamp** (`drawnTopDp` at 8dp stays inside the limit, and the unclamped variant does not), the **free zone under the speed band content**, the reference token's rounding relation (64 is never the limit).
- `companion/src/test/kotlin/com/velocompanion/companion/ride/BandLayoutTest.kt` — one expectation changes: `place(780, 520)` now returns the budget 342dp, not 360dp, because the overlap binds before the 360dp cap; the 73% test reads `VeloDimens.MAP_VISIBLE_MIN_PERCENT`.
- Do not touch: `ride/{RideSession,CenterStageArbiter,Resident,StageSlot,RideUiState,MapBandRule,StatusRail,SpeedStage}.kt`, `ride/ui/{MapBandSlot,MetricsRow,MediaStripBand,SpeedBand,StatusRailBand,Motion,TestTags}.kt`, `ui/theme/*` values, `:protocol`, `:primary`, `gradle/*`.

## Tasks & Acceptance

**Execution:**
- [x] `ride/CardOverlap.kt` — the single limit, the protected top and the card budget — E02-REQ-69..75.
- [x] `ride/BandLayout.kt` — `CardPlacement` on top of `CardOverlap`, `tallest`, `MapBand.attributionTopDp` — E02-REQ-69, 70, 72.
- [x] `ride/ui/CenterStageSlot.kt` — cap + centre + clip + `stage-card` tag, scaffold `lines` — E02-REQ-74.
- [x] `ride/ui/RideScreen.kt`, `ui/RideActivity.kt` — budget wiring and the `long_card` demo — E02-REQ-69, 74.
- [x] `test/.../ride/CardOverlapTest.kt`, `test/.../ride/BandLayoutTest.kt` — every matrix row — E02-REQ-69..75.
- [x] Emulator: bounds dumps and screenshots for the five states plus 1.3×/2.0× font scale — V3.
- [x] Review round 2 — clamp the drawn card during the entry rise (F-1), record the free zone under the speed content (F-2), replace `tallest()` with `CardBudget` (F-3), state what the font-scale dumps do not prove (F-4, F-5), rename the strip artifact (F-6), one KDoc formulation (F-7), the 73 token in `BandLayoutTest` (F-8), final API in the Code Map (F-9).

**Acceptance Criteria:**
- E02-REQ-69: the system shall keep the card overlap at or below `floor(0.27 × band height)` in every state, computed from `VeloDimens.CARD_OVERLAP_PERCENT`.
- E02-REQ-70: WHILE the content height is 780dp, the system shall keep the maximum card bottom at exactly `mapTop + 63dp`, and the bounds dump shall report no deeper value.
- E02-REQ-71: the drawn card rectangle shall not intersect the puck zone (`r=56dp` at 62% of the band) at any height from 640dp to 900dp.
- E02-REQ-72: the drawn card rectangle shall not intersect the attribution zone (96×14dp at `navigationBars + 8dp`).
- E02-REQ-73: the system shall keep at least 73% of the band visible for every card the rule allows.
- E02-REQ-74: WHEN card content wants more height than the budget, the system shall clamp the card at the budget and clip the content inside it.
- E02-REQ-75: WHILE the system font scale is above 1.3, the system shall keep the card bottom inside the same dp budget, because the budget does not read the font scale.

## Implementation Notes

- 2026-12-12 — `CardOverlap` is the only place the 27 % is applied: `limitDp(band) = band * CARD_OVERLAP_PERCENT / 100` (integer division is the floor), `maxOverlapFromBandTopDp = min(limitDp, puckTop, attributionTop)`, `centreDp = contentHeight / 2 + 48`, `maxHeightDp = min(floor(2 × room), 360)` where `room = lowestBottom − centre`. `CARD_OVERLAP_MAX_DP = 64` is read by no calculation; the test proves that taking it as the limit would leave 170 of 234dp = 72.6 %, below `E02-REQ-73`'s 73 %.
- 2026-12-12 — `CardPlacement.place` lost the "slide the card up until its bottom fits" branch: it now caps the *height* and keeps the centre, because EXPERIENCE.md sizes the card by content around a fixed centre. Consequence: on the reference the budget is **342dp**, so the overlap binds before `E02-REQ-41`'s 360dp cap; at 640dp it is 262dp. `place(780, 520)` therefore returns 342, and the old test expecting 360 was corrected rather than the code.
- 2026-12-12 — `CenterStageSlot` takes the `CardBudget` instead of `cardTopOffsetDp`: the top depends on the *measured* height, so a small `Layout` measures the content under the budget and places it by `drawnTopDp`. The same node carries `testTag("stage-card")`, which is what the dump measures. A card that wants more is cut by `clipToBounds`; nothing can negotiate.
- 2026-12-12 — the drawn top is `floor(drawnTopDp × density)` and the height budget keeps one pixel of guard. Without that, pixel snapping of the band's own placement made the drawn bottom land at `51.05dp` on the 640dp screen — 0.05dp *over* a 51dp limit. The guard is a drawing property, not a second limit: `CardOverlap` still says 51dp.
- 2026-12-12 — the scaffold body is one-line `Text` rows rather than one paragraph: a paragraph ellipsizes itself to the whole lines that fit and stops *above* the budget (measured: the card ended at 250dp where 262dp were allowed), so the clamp was never exercised. Rows overflow and are cut by the card, which is what `E02-REQ-74` claims. `CenterCardStub(lines = 0)` is still exactly story 1's empty 196dp card.
- 2026-12-12 — the card is 328 × 341.3dp at the reference: 341.3 is the 342dp budget rendered at 2.625 px/dp minus the guard, so the drawn overlap is 62.48dp — the dp rule is 63dp and the pixel can only be under it. `uiautomator` reports integer pixels, so 63dp = 165.375px is unreachable exactly; the dump is one pixel inside the limit, which is what `E02-REQ-69` ("at or below") asks for. The 640dp dump shows 51dp as the limit and 50.67dp drawn, and a 192dp band gives `floor(51.84) = 51`, not 63.
- **Readings from the emulator** (density 420 = 2.625 px/dp, `wm size 945x2185` → 360 × 780dp content window, `wm size 945x1817` → 640dp; every dump re-taken from the final APK after the review fixes, each after deleting both `/sdcard/u.json` and the local copy):
  | state | band `[top, bottom]` | band dp | `floor(0.27 × band)` | card `[top, bottom]` | card bottom − band top | puck clear | attribution clear | visible |
  |---|---|---|---|---|---|---|---|
  | reference | `[0,1571][945,2185]` | 233.9 | 63dp (165.4px) | `[42,839][903,1735]` | 164px = **62.48dp** | 70px = 26.7dp | 330px | 450/614 = **73.29 %** |
  | expanded rail | same | 233.9 | 63dp | same | 164px = 62.48dp | 70px | 330px | 73.29 % |
  | strip band only | `[0,1572][945,2185]` (no card: `E02-REQ-51` hides the strip while a card is on stage) | 233.5 | 63dp | — | 0 | — | — | 100 % |
  | high contrast | same as reference | 233.9 | 63dp | same | 164px = 62.48dp | 70px | 330px | 73.29 % |
  | 640dp screen | `[0,1314][945,1817]` | 191.6 | **51dp** (133.9px) | `[42,761][903,1447]` | 133px = **50.67dp** | 32px = 12.2dp | 250px | 370/503 = **73.56 %** |
  | font 1.3× | same as reference | 233.9 | 63dp | same | 164px = 62.48dp | 70px | 330px | 73.29 % |
  | font 2.0× | same as reference | 233.9 | 63dp | same | 164px = 62.48dp | 70px | 330px | 73.29 % |
- 2026-12-12 — **the entry rise is clamped (review F-1).** The 8dp rise of `E02-REQ-34` starts the card *below* its resting place, so a card already at the limit would draw its bottom 8dp deeper for 120–180ms (71dp of 234 = 30.3%, visible 69.7%). `CardOverlap.drawnTopDp(budget, heightDp, riseDp) = min(restingTop + rise, lowestBottom − height)` fixes it: a card with room still rises, a clamped card only fades. The slot calls *that function* — the measured height goes to dp, the rule returns the top, the pixel is floored — so the drawn bottom is bounded by the same arithmetic the test pins. `the rising card never draws its bottom past the limit` also asserts that the unclamped variant *would* breach, so the test cannot pass vacuously.
- 2026-12-12 — **the stage is a slot, not a clip (review F-2).** A 341dp card cannot fit a 242dp centre, so it reaches ~97px (37dp) above the stage's top into the empty lower part of the speed band; clipping would cut the card's own content. The decision is an explicit free zone: the speed digit is bottom-aligned in its band (stage B, 92dp, 8dp inset) and the tallest allowed card starts at least **69dp** below the digit's box (139dp at the 780 reference, 69dp at 640dp with the expanded rail). `the tallest card starts below the speed band content in every state` checks exactly that rectangle, so "the stage no longer contains its resident" is a stated rule rather than an accident.
- 2026-12-12 — **the slot reads a budget, not a placement (review F-3).** `CardPlacement.tallest()` returned a `Placement` with `clamped = true` and a hypothetical card in its geometry; it is replaced by `CardOverlap.budget()` → `CardBudget(centreDp, maxHeightDp, limitDp)` (the bottom is derived). `CardPlacement.place()` stays for a card of known height — an `E04` card, a test — and its `clamped` flag now means what it says: the content wanted more than the budget.
- 2026-12-12 — **the 1.3×/2.0× dumps are a consistency check, not a refutation (review F-4).** The 12-row scaffold is already clamped at 1.0×, so its geometry cannot move with the font scale: those two artifacts show the clamp *not reading* the scale (same band, same bottom), which is the observable part of `E02-REQ-75`. What they cannot show is the transition from "content still fits" to "content is cut", because a product-shaped body (4 lines of 28sp + sender) is ~216dp at 1.0× and reaches the budget only at a large scale — and `E02` has no such card. `E02-REQ-75` therefore rests on the dp arithmetic (`maxHeightDp` takes no font-scale input, and the test `a body that doubles with the font scale is cut at the budget on a low screen` doubles a body and shows the card unchanged) plus the two dumps showing the same drawn bottom at 1.0×, 1.3× and 2.0×.
- 2026-12-12 — the expanded rail leaves the card where it is: the card's position is content arithmetic (`centre = contentHeight/2 + 48`), so the 40dp the rail takes comes out of the centre (`E02-REQ-98`), and the band top and the limit do not move. The rail dump differs from the reference (34 nodes, «Связи нет · 0 с»), the geometry does not.
- Verification: `check`, `test`, `assembleDebug`, `assembleRelease`, `lint` green through the wrapper. Tests: companion **200** (+13 over the 187 at baseline), `:protocol` 87, `primary` 71, 0 failures, 0 skipped; lint 0 errors, the same 3 pre-existing `UseKtx` warnings.
- Artifacts: seven dumps and seven screenshots — `e02-s04-long-text-{780,rail-expanded,high-contrast,640,font-scale-1-3,font-scale-2-0}` and `e02-s04-strip-band-top`, all re-taken from the final APK and all distinct files: `780` `A7E181E25B830D07` / `624A552ADDD0009A`, `rail-expanded` `3F6CA3B9D5E8C799` / `B1F00AD054587D9C`, `high-contrast` `E4AF7DE2B0314EDE` / `D416DF0A050C752F`, `640` `3E5F1D31B4410E56` / `0729B352607AD1DF`, `font-scale-1-3` `C12AA1FE2E256C13` / `445090D63ADD7B7F`, `font-scale-2-0` `FB9A5E4A08076DAA` / `D191194D33A23DDD`, `strip-band-top` `9A8A39AA79DB8DAF` / `59B47AC6334EB48A` (json / png, SHA256 prefix). Every artifact is a steady-state frame (the app is idled before the dump); the entry transient is covered by `the rising card never draws its bottom past the limit`, not by a dump.
- 2026-12-12 — the twelve rows of the scaffold are a **probe of `E02-REQ-74`**, not the `E04` card: the product contract gives the notification text four lines (96 B) at 28sp, and a four-line body at 1.0× is ≈216dp, well above the 342dp budget only at a large font scale. The probe exists so the clamp is actually exercised at 1.0×; the product state ("four lines, 28sp") is `E04`'s and inherits the same budget. The strip artifact is named `e02-s04-strip-band-top` for the same honesty: it shows the band top and the 63dp limit do not move when the strip is requested, and the clamp of a resident *in that state* is proven by `the rail and the strip move the card inside the stage but never its bottom`, not by that dump.

## Plan Change Log

- 2026-12-12 — triggering finding: review round 2, F-1 (the 8dp entry rise pushed a clamped card's drawn bottom 8dp past the limit for 120–180ms; no test or dump looked at a non-steady frame) and F-2 (the card's top leaves the stage box and nothing said whether that is allowed). Amended outside the frozen block: the plan now names the entry transient as part of the claim (`drawnTopDp`), names the free zone between the speed content and the card, and its Code Map carries the final API (`CardBudget`/`drawnTopDp`, no `tallest`/`visiblePercent`). Known-bad state avoided: a clamp that holds only in `Steady` and a stage that silently fails to contain its resident. KEEP: one limit in `CardOverlap`, the zone guard as `min(limit, puckTop, attributionTop)`, the scaffold-rows body (a paragraph self-truncates and hides the clamp), the `stage-card` tag and the fresh-dump discipline.

## Review Triage Log

Self-review pass, 2026-12-12. No reviewer subagent was available at this delegation depth (`subagent` is capped at
depth 1), so the Quick lens was executed in-session against the staged diff; the standalone prompt for an independent
re-run is beside this plan (`story-e02-s04-overlap-clamp-plan-quick.md`). The run is headless, so the checkpoints were
passed without a human.

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| false | `ride/ui/CenterStageSlot.kt` (`PIXEL_GUARD`) | One pixel is subtracted from the height budget, which is a second number near the overlap limit. | Checked: the guard changes drawing, not the rule — `CardOverlap` still says 63dp and the JVM test pins the dp bottom at 609. Without it the drawn bottom sat at 51.05dp on the 640dp screen, i.e. 0.05dp *over* a 51dp limit, because the band's own placement is pixel-snapped independently. With it both dumps are strictly inside (62.48dp of 63, 50.67dp of 51). |
| false | `ride/ui/CenterStageSlot.kt` (`CenterCardStub(lines)`) | The scaffold draws text on the card, which is `E04`'s content. | Checked: `E02-REQ-74` cannot be proven without content that grows, and this is story 1's blessed `E02-AS-2` scaffold — filler rows in the theme's metric token, no sender, no icon, no meta chip, no 3 s or 8 s timer, and `lines = 0` is byte-for-byte today's empty 196dp card. `E04` replaces the `cardContent` lambda and inherits the budget. |
| low | `ride/CardOverlap.kt` (`visiblePercent`, `keepsVisibleFloor`) | Two rule functions are read only by tests, so they are speculative API. | Patched: both removed. The 73 % check is now the test's own integer arithmetic against `VeloDimens.MAP_VISIBLE_MIN_PERCENT`, the same shape the existing `BandLayoutTest` uses, so the number keeps one home (the token catalog) and production keeps no unused surface. |
| false | `screenshots/e02-s04-long-text-strip.json` | The strip state has no card, so it does not prove the clamp in that state. | Checked: `E02-REQ-51` hides the strip the moment a full-size card enters the stage, so a card and a strip cannot coexist; the artifact shows the band top and the limit unchanged with the strip visible (100 % of the band), and `the rail and the strip move the card inside the stage but never its bottom` proves the card's budget and bottom are identical in all four band states. |
| false | `ride/BandLayout.kt` (`CardPlacement.place`) | The rule no longer slides a tall card up to keep its bottom, so `E04`/`E05` may see a different top than story 1 described. | Checked: the story's `Must not change` list names "centre 48dp below the screen centre" and EXPERIENCE.md sizes the card by content, so the height is what must yield; the old branch moved a 520dp card's top into the speed band. `a card wanting 600 dp is cut at the budget instead of stretching into the map` and the corrected `a card taller than the overlap budget is cut there, before the 360 dp cap` pin the new behaviour. |
| false | `ride/ui/CenterStageSlot.kt` (`CARD_TAG`) | The dump now reports two nodes over the card (the tag and the stub's `contentDescription`), which could confuse a bounds check. | Checked: both carry the same bounds by construction; the extraction reads `stage-card` only, and the description node is what TalkBack announces. No duplicate geometry, no second card. |
| false | `ui/RideActivity.kt` (`EXTRA_LONG_CARD`, `LONG_CARD_LINES`) | Debug scaffolding sits in the production activity. | Checked: it follows the existing `demo_card`/`demo_strip`/`high_contrast` extras, and in release `RideSourceProvider.create` returns null so the activity finishes before any card is drawn; the release dex check confirms no fake source and no debug initializer. |
| false | `screenshots/e02-s04-long-text-high-contrast.json` | The high-contrast dump has the same geometry as the reference one, so it may be a stale copy. | Checked: the file is distinct (SHA256 differs, the fade node's bounds differ) and the geometry *must* match — contrast changes the band's fade and hatch, not the card's budget. The clamp is a dp rule and does not read the contrast flag. |

### Review round 2 — `changes_requested` (2026-12-12)

External review: one major, eight minors; the limit rule itself was accepted as correct and proven.

| Verdict | ID | Finding | Resolution |
|---|---|---|---|
| high | F-1 | The 8dp entry rise was added to the card's centre (`centreYDp = cardCentreYDp + painted.riseDp`), so a card already at the limit drew its bottom up to 8dp deeper for 120–180ms — 71dp of 234 = 30.3 %, visible 69.7 %, breaking INV-19, `E02-REQ-69` and `E02-REQ-73` on the first frames of **every** card. No test or dump saw it: all seven were taken in `Steady`. | Patched: `CardOverlap.drawnTopDp(budget, heightDp, riseDp) = min(restingTop + rise, lowestBottom − height)`; the slot calls that function and floors the pixel, so a card with room still rises while a clamped card only fades. New test `the rising card never draws its bottom past the limit` sweeps 640/780/840/900dp × three navigation insets × both rail states, asserts the drawn bottom lands exactly on the limit for a clamped card, asserts a 196dp card still rises, and asserts the *unclamped* variant would breach — the test cannot pass vacuously. |
| medium | F-2 | A clamped card draws above its own stage box (≈37dp at 780dp, ≈67dp at 640dp) because neither the slot nor the `Column` clips; the stage stops containing its resident, and `E05` inherits it. | Decided and recorded: **not** a clip (that would cut the card's content) and **not** a centre clamp (that would push the bottom past the limit); it is an explicit free zone under the speed band. The digit is bottom-aligned in its band (stage B 92dp, 8dp inset), and the tallest allowed card starts 139dp below it at the reference and never less than 69dp (640dp, expanded rail). New test `the tallest card starts below the speed band content in every state` checks exactly that rectangle over 640..900dp × both rail states; the slot's KDoc states the decision. |
| low | F-3 | `CardPlacement.tallest()` returned a `Placement` whose `clamped` is always true and whose `topDp`/`bottomDp`/`overlapDp` describe a hypothetical maximum card; five of eight fields were read only by tests. | Patched: new `CardOverlap.CardBudget(centreDp, maxHeightDp, limitDp)` (bottom derived) and `CardOverlap.budget(...)`; `tallest()` deleted. `place()` remains the placement rule for a card of known height, and its `clamped` now means "the content wanted more than the budget". |
| low | F-4 | The 1.3×/2.0× dumps cannot disprove a font-scale dependency: the 12-row scaffold is already clamped at 1.0×, so the card geometry is bit-identical. | Documented in `## Implementation Notes`: those dumps are a **consistency check** (same band, same drawn bottom at 1.0×/1.3×/2.0×), not a refutation; `E02-REQ-75` rests on the dp arithmetic (the budget takes no font-scale input), the doubled-body test, and the code reading. Recorded rather than papered over with a dump whose content would have to be `E04`'s card. |
| low | F-5 | The 12-row demo body is a boundary probe, not the product card: the contract caps the text at 4 lines (96 B) at 28sp. | Documented in `## Verification` and `## Implementation Notes`: the twelve rows probe `E02-REQ-74`; the product state is four lines at 28sp (≈216dp at 1.0×), which is `E04`'s card and inherits the same budget. |
| low | F-6 | The `strip` artifact contains no card at all (a strip and a card do not coexist), so it does not prove the clamp. | Patched: renamed to `e02-s04-strip-band-top.{json,png}`, re-captured, and the plan says its claim is the band top and the 63dp limit not moving, while the clamp in that state is covered by `the rail and the strip move the card inside the stage but never its bottom`. |
| low | F-7 | The `maxHeightDp` KDoc contradicted itself: `centre + ceil(height/2)` in one line, "one dp above" in the next. | Patched: one formulation — `room = floor(lowestBottom − centre)` gives `2 × room`, and the tallest card's bottom lands exactly on the limit. |
| low | F-8 | `BandLayoutTest` still had the literal `73` although `MAP_VISIBLE_MIN_PERCENT` was declared the single home of the number. | Patched: the test now reads `VeloDimens.MAP_VISIBLE_MIN_PERCENT` and uses `CardOverlap.limitDp(band)` instead of re-deriving the percentage. |
| low | F-9 | The plan's Code Map listed API that does not exist: `visiblePercent(...)` (removed) and `bottomFromTopDp(...)` (the code has `overlapDp`/`bottomDp`). | Patched: Code Map rewritten to the final surface (`limitDp`, `protectedTopFromBandTopDp`, `maxOverlapFromBandTopDp`, `centreDp`, `lowestBottomDp`, `maxHeightDp`, `budget`/`CardBudget`, `drawnTopDp`, `topDp`, `bottomDp`, `overlapDp`), plus the re-captured artifact names and SHA256 prefixes in `## Implementation Notes`. |

## Design Notes

**Centre fixed, height capped.** EXPERIENCE.md says the card centre is 48dp below the screen centre and the height follows the content up to a ceiling. So the clamp is not "slide the card up until its bottom fits" — that would move a tall card's top into the speed band — it is "the card never grows past the room its centre leaves above the limit". `room = limitBottom − centre`, and with `bottom = centre + ceil(h/2)` the largest legal height is `2 × room`: 342dp at 780dp, 262dp at 640dp. Both are below the 360dp cap, so on a 780dp screen the overlap binds first — that is the story's point, and the old test that expected 360dp is corrected to 342dp.

**One limit, and the zones as a floor under it.** `CardOverlap.limitDp` is the only place the 27% is applied; `CARD_OVERLAP_MAX_DP = 64` stays in the token file as `card-overlap-reference` and is read by no calculation. The zone guard is a second, independent *cap* rather than a second overlap number: `min(limit, puckTop, attributionTop)`. At every supported height it equals the 27% floor (the puck would bind only below a 160dp band, the attribution only above a 118dp navigation inset), so `E02-REQ-70` still holds exactly 63dp, while a pathological inset or a very short band can only make the overlap smaller, never larger.

**Why the scaffold card exists, and what it is not.** `E02-REQ-74` is proven by growing text, and `E02` has no card content of its own. `CenterCardStub(lines)` stays the scaffold story 1 blessed (`E02-AS-2`): filler lines in the theme's metric token, no sender, no icon, no chips, no timers, and `lines = 0` is exactly today's empty card. `E04` replaces the lambda `RideScreen` already accepts; it inherits the budget and never negotiates the overlap.

**A paragraph hides the clamp; rows expose it.** The first version put one long paragraph in the card. Compose fits a height-constrained `Text` to whole lines and ellipsizes, so the card ended *above* the budget (250dp where 262dp were allowed) — the very behaviour the clamp exists to bound never happened, and the dump would have "proved" a limit that was never reached. One-line rows overflow instead, so the card grows to the budget and the rows beyond are cut: `[42,839][903,1735]` is 341.3dp against a 342dp budget, and the epsilon is pixel granularity, not the content.

**Pixels, not dp.** `uiautomator` reports integer pixels; 63dp is 165.375px at density 420 and no card can be exactly that. Two devices of rounding decide the drawn pixel: the band's own placement (which this slot cannot see) and the card's. The budget is therefore floored to whole pixels and keeps one pixel of guard, so the drawn bottom is always *inside* the dp limit instead of flipping over it on the low screen. The rule keeps saying 63dp; the pixel keeps saying 164.

**The rise is part of the rule, not decoration.** `E02-REQ-34` starts the card 8dp low and lets it rise, which is exactly the direction that deepens the overlap. Rather than reversing the motion (DESIGN says "сдвиг 8dp снизу вверх") or clipping the first frames, the drawn top became a function of the budget: `min(restingTop + rise, lowestBottom − height)`. A card with room keeps its animation; a card at the limit only fades in, because there is nowhere legal to rise from. One function serves production and the test, so this cannot drift back.

**A slot, not a clip.** The card is taller than the stage on purpose (`DESIGN.md`: centre 48dp below the screen centre, height up to 360dp, stage 242dp). Clipping the slot would cut the card's own top — that is, its content — and clamping the centre would push the bottom past the limit, which is the stronger rule. So the card is allowed to reach up into the *empty* part of the speed band, and the invariant is that it never touches the digit: the digit is bottom-aligned (with an 8dp inset) in a 92dp stage-B band, and the tallest allowed card starts at least 69dp below it. That is a measured free zone, checked by name.

## Verification

**Commands:**
- `.\gradlew.bat check` — expected `BUILD SUCCESSFUL`, including `checkPlatformGuard`, `checkAppCopyParity`.
- `.\gradlew.bat test` — expected `BUILD SUCCESSFUL`; counts from `companion/build/test-results/testDebugUnitTest/*.xml` (baseline 187), `:protocol` (87), `:primary` (71), 0 failures, 0 skipped.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat assembleRelease` — expected `BUILD SUCCESSFUL`; release dex keeps `CardOverlap`/`CenterStageSlot` and neither `FakeRideFrameSource` nor `DebugRideInitializer`.
- `.\gradlew.bat lint` — expected `BUILD SUCCESSFUL`, no new errors.
- Emulator (360 × 780dp content window): `adb shell wm size 945x2185`, `adb install -r companion/build/outputs/apk/debug/*.apk`, `am start -n com.velocompanion.companion/.ui.RideActivity --ez demo_card true --ez long_card true`; then `--ez no_link true`, `--ez demo_strip true`, `--ez high_contrast true`; then `wm size 945x1817` for 640dp; then `settings put system font_scale 1.3` and `2.0`.
- Each dump must be fresh: `adb shell rm -f /sdcard/u.json` and delete the local copy before `uiautomator dump`.
- Numbers per dump: `stage-card` bottom versus `map-band` top, `floor(0.27 × band)` from the measured band, the puck top, the attribution top, and the visible share.

**What each artifact proves, and what it does not:**
- `e02-s04-long-text-780` — the clamp bites at the reference: the card is 341.3dp against a 342dp budget, drawn overlap 62.48dp of 63dp, visible 73.29 %, puck and attribution clear.
- `e02-s04-long-text-rail-expanded` — the same card and band with the rail at 72dp: the 40dp comes out of the centre (`E02-REQ-98`), the limit does not move.
- `e02-s04-strip-band-top` — **no card**, because `E02-REQ-51` hides the strip whenever a full-size card is on stage: it proves the band top and the 63dp limit are unchanged with the strip visible (100 % of the band). The clamp of a resident *in that state* is covered by the JVM test `the rail and the strip move the card inside the stage but never its bottom`, not by this dump.
- `e02-s04-long-text-high-contrast` — the clamp does not read the contrast flag; the fade and hatch differ, the card geometry does not.
- `e02-s04-long-text-640` — the limit is recalculated from the band: 51dp of 191.6dp, card overlap 50.67dp, visible 73.56 %, puck clear 32px.
- `e02-s04-long-text-font-scale-1-3` / `-2-0` — a **consistency check, not a refutation** of a font-scale dependency: the 12-row probe is already clamped at 1.0×, so the card geometry is meant to be identical here, and it is (same band, same 839/1735px). What proves `E02-REQ-75` is the dp arithmetic (the budget takes no font-scale input, only the band height) plus `a body that doubles with the font scale is cut at the budget on a low screen`; a dump of a body that *starts fitting and then is cut* would need the product card, which is `E04`'s.
- The twelve rows are a **probe of `E02-REQ-74`**, not the product card: the contract caps the notification text at four lines (96 B) at 28sp, which is ≈216dp at 1.0× and never reaches the 342dp budget — the product-shaped state belongs to `E04`, and it inherits the same budget.
- Every artifact is a steady-state frame (the app is idled before the dump). The entry transient is covered by `the rising card never draws its bottom past the limit`, which pins the function production calls.

**Manual checks (if no CLI):**
- Screenshot: the long-text card stops above the puck circle, its text is cut at the card, and the band still shows the placeholder, the circle and the attribution corner empty.
