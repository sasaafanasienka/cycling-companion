---
title: 'Explicit degradations and minimal-fallback by one tap'
type: feature
ticket: '7'
created: '2026-12-16'
status: built
baseline_revision: 'a8f417bb820849ec93985cbfecf9fbce1ad22be5'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s05-stale-and-ride-end-plan.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s06-settings-and-contrast-plan.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent вЂ” do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-132, E02-REQ-133, E02-REQ-134, E02-REQ-135, E02-REQ-136, E02-REQ-137, E02-REQ-138, E02-REQ-139, E02-REQ-140, E02-REQ-141, E02-REQ-142, E02-REQ-159, E02-REQ-160. Invariants: INV-5, INV-9, INV-14, E02-INV-4.

**Problem:** S06 leaves the ride screen with no explicit degradation states: denied permissions and unavailable capabilities are invisible, startup shows dashes instead of zeros, no 1 s awaiting-data timeout exists, and the fallback button has no timer, mode, disabled reason or position label.

**Approach:** Add a pure access/degradation model fed by the existing platform facade (no permission requests), rail notices with one 48dp action each, a 1 s awaiting-data state after initial zeros, and a 5 s link-down offer whose button alone toggles `minimal-fallback` and forces every live value stale while it runs.

## Boundaries & Constraints

**Always:** INV-5 вЂ” denied permissions and unavailable capabilities show an explicit state and keep the ride layout reachable; INV-9 вЂ” no dialog, toast, snackbar or blocking overlay; INV-14 вЂ” own position only in `minimal-fallback`, and E02 does not render it (E03 owns the fix), only the label В«GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ»; E02-INV-4 вЂ” only a rider tap on the status-rail button toggles the mode, never the link state or a timer; the mode is never disabled by the link state; before the first frame values are `0`, `0:00`, `0,0 РєРј` and after 1 s without frames each is В«вЂ”В» in `colors.textMuted` (no hatch, chip or stale colour, в‰Ґ7:1); a value is never awaiting data and stale at once; the map band stays `floor(0.30 Г— contentHeight)` and any extra rail rows come from the centre stage; permissions come from the platform facade, no request API is called; builds only through `gradlew.bat`; debug/fake scenarios stay in `src/debug` and absent from release.

**Never:** runtime permission requests (`requestPermissions`, `registerForActivityResult` permission launcher) or changes to E01 onboarding; changes to `:protocol`, `:primary` behaviour, E04 notification pipeline, E05 media pipeline; telemetry, analytics, crash reporting; new dependencies or app version literals; own-position rendering, `MetricCalculator`, or computing metrics from any fallback fix; link-state-driven mode toggling; dialogs/toasts/overlays; debug classes in release; claiming the live permission-denial stand item as verified without two phones.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-132, E02-REQ-133 | Denied location and Bluetooth | Fake access: Bluetooth denied, location denied | Denied state names both losses (В«СЃРІСЏР·СЊ СЃ РѕСЃРЅРѕРІРЅС‹Рј С‚РµР»РµС„РѕРЅРѕРјВ», В«GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ»), offers one 48dp action, ride layout stays reachable | No dialog/overlay; no permission request |
| E02-REQ-134 | Unavailable capability | Fake access: adapter/location unavailable with reason | Named unavailable state shows the platform reason; action remains live instead of a dead control | Reason copied from facade, no crash |
| E02-REQ-135 | Layout becomes visible | Session started, no frame yet | `0`, `0:00`, `0,0 РєРј`, `0,0 РєРј/С‡` on stage A with metrics | вЂ” |
| E02-REQ-136, E02-REQ-160 | No frame within 1 s | Start with no telemetry, 999 ms then 1000 ms | At 999 ms zeros; at 1000 ms speed/metrics are В«вЂ”В» in `textMuted`, no hatch/chip/stale colour, contrast в‰Ґ7:1 | First frame cancels the await |
| E02-REQ-159 | Awaiting then stale | Dash state, then a live frame then 3 s; mode on with no frame | Dash is never stale and never hatched; stale only after a live value; no value carries both marks | вЂ” |
| E02-REQ-137, E02-REQ-138 | No link at startup, 6 s | Link down at startup; 5.0 s then 5.001/6 s | Expanded 72dp rail with layout intact (map 30%); fallback button not offered at 5.0 s, offered after 5 s with mode still off | Link state never toggles the mode |
| E02-REQ-139 | Tap toggles | Offered button, tap, tap | First tap enables mode and rail shows В«РњРёРЅРёРјР°Р»СЊРЅС‹Р№ СЂРµР¶РёРј В· GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ»; second tap disables; link up does not disable it | вЂ” |
| E02-REQ-140 | Mode on | Live frame values, mode on, advance time | Every ride value stays stale; speed/distance/time unchanged, nothing derived from a fallback fix | No own-fix input exists |
| E02-REQ-141, E02-REQ-142 | Location denied while offered | Link down >5 s, fake location denied | Button disabled with reason, denied line names loss and offers one 48dp action; label В«GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ» present | Tap does not enable mode |
| INV-5, INV-9, INV-14, E02-INV-4 | Boundaries | All states above | Ride screen remains interactive, no blocking overlay, mode only via button tap, no own position drawn | вЂ” |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideAccess.kt` вЂ” new pure model: `RideAccess { Granted, Denied(reason), Unavailable(reason) }`, `RideAccessSnapshot(bluetooth, location)`, `RideAccessSource { fun read() }`, `DegradationKind`, `DegradationNotice(kind, line, reason, actionLabel)`, `DegradationRules.notice(snapshot)` (unique losses/reasons, one action В«РќР°СЃС‚СЂРѕР№РєРёВ»); maps `platform.PermissionState` to `RideAccess`.
- `companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt` вЂ” add companion-only `AndroidRideAccessSource`: BLE via existing `PermissionGateway.bleAccess(SCAN+CONNECT)` and `BluetoothStatusSource` (`NO_ADAPTER` в†’ `Unavailable`), location via `checkSelfPermission(ACCESS_FINE/COARSE_LOCATION)` and `LocationManager` provider absence в†’ `Unavailable`; never calls a request API, no `SDK_INT`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` вЂ” initial zeros; one-shot 1 s awaiting deadline (`awaitingJob`) turns no-frame state into `NoData`/null metrics; cancel on first frame/end; track link-down start and one-shot 5 s offer deadline; access snapshot refresh from `RideAccessSource`; `toggleFallback()` only via rider action (enable only when offered and location granted, disable only when active); `stale = !ended && latest != null && (valuesStale(age) || fallbackActive)`; publish `FallbackState` and `degradation`; link changes never touch mode; `refreshAccess()`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt` вЂ” extend `RideActions` with `onDegradationAction`; document awaiting zeros/dash and fallback state.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/StatusRail.kt` вЂ” add `FallbackState(offered, active, location, positionLabel)` with `enabled`/`disabledReason`; add `StatusRailState.fallback`, `.degradation`, `linkDownSeconds`, row projection (`linkDown`, `activeFallback`, `degradationNotice`), `rowCount`, `rowHeightDp` (40dp link-only, 48dp degradation/two rows), `expanded = rowCount > 0`, `heightDp = 32 + rowCount Г— rowHeightDp`; `RailAffordances.degradation`; fallback affordance only when offered/active; keep existing chip/version rules.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideMetrics.kt` вЂ” add `RideCopy.FALLBACK_POSITION_LABEL = "GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»Рµ"`, `FALLBACK_ACTIVE_LINE`, `DEGRADATION_ACTION = "РќР°СЃС‚СЂРѕР№РєРё"`, degradation copy builders; keep existing microcopy.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/BandLayout.kt` вЂ” `bands(..., railRowCount: Int = if (railExpanded) 1 else 0, railHasDegradation: Boolean = false)`; rail = 32 + rows Г— (40dp single link row, 48dp degradation/multi-row); map stays `floor(0.30 Г— height)`; stage takes the remainder; link-only arithmetic unchanged (780: 72 + 260 + 202 + 12 + 234).
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StatusRailBand.kt` вЂ” render top row as today; below it render 40dp rows: link-down line + fallback 48dp button (enabled/disabled with reason state), active-fallback row with label and В«Р’С‹РєР»СЋС‡РёС‚СЊВ» toggle only when link is up, due degradation row with named loss + reason + one 48dp action button; all buttons only drawn when handler wired.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MetricsRow.kt` вЂ” awaiting values (`null`) render В«вЂ”В» in `colors.textMuted`, never hatch/`stale` colour even if stale flag set; stale hatch only on live values; keep sizes/positions/two-column rule.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/SpeedBand.kt` вЂ” keep `NoData` precedence over stale (muted dash, no stale colour), text unchanged; pass stale unchanged.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt` вЂ” pass `railRowCount = state.rail.rowCount` to `BandLayout.bands`; rest unchanged.
- `companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt` вЂ” accept `accessSource`, `onOpenAppSettings`; wire `onFallbackClick = { session.toggleFallback() }`, `onDegradationAction`, `refreshAccess()`; keep demo options and manual DI.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt` вЂ” build `AndroidRideAccessSource`, pass to `RideGraph`, call `refreshAccess()` in `onResume`; open app notification/app details settings via `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`; no permission request calls.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt` + exact mirror `primary/.../ui/theme/VeloTokens.kt` вЂ” only add timing constants `AWAITING_DATA_MS = 1_000L`, `FALLBACK_OFFER_AFTER_MS = 5_000L`; no existing token changed.
- `companion/src/debug/AndroidManifest.xml` вЂ” debug-only `ACCESS_COARSE_LOCATION` declaration so the API 37 emulator can grant approximate location for the link-down/active screenshots; main/release manifest unchanged; `companion/lint.xml` scopes the `CoarseFineLocation` suppression to the legacy fine-location maxSdk30 entry with an explanation. Debug emulator flags reuse the existing `demo_stream`/`no_link` paths and add `demo_zeros` (debug-only hold of pre-first-frame zeros).
- Tests: new `ride/RideDegradationTest.kt` (access mapping, denied/unavailable notices, named losses, one action, label, enabled/disabled reason, boundaries), extend `ride/RideSessionTest.kt` (zerosв†’1 s dash, 1 s boundary, no both, fallback offer >5 s, link independence, two-tap toggle, mode forces stale/no metric computation, denied location no enable, access refresh), `ride/StatusRailTest.kt` (rows/heights/affordances/disabled reason/label), `ride/BandLayoutTest.kt`/`CardOverlapTest.kt` (rail row arithmetic still keeps map 30% and 780 sums), `ui/theme/ThemeContrastTest.kt` (dash muted в‰Ґ7:1), update existing fakes/tests that assert immediate dashes (`CompanionRideFeedTest`, `RideSessionTest`, `StatusRailTest`).
- Do not change: `:protocol`, `:primary` behaviour (only exact token mirror), `build-logic`, dependencies, `RideSettings*`, `MapBand*` geometry, `CenterStageArbiter`, `Resident` kinds, manifest permissions/version.

## Tasks & Acceptance

**Execution:**
- [x] `ride/RideAccess.kt` вЂ” add access/degradation model and rules; map platform `PermissionState`; keep pure Kotlin.
- [x] `platform/AndroidPlatform.kt` вЂ” add `AndroidRideAccessSource` reading BLE/location state without requests and reporting unavailable capabilities with reasons.
- [x] `ride/RideSession.kt`, `ride/RideUiState.kt`, `ride/StatusRail.kt` вЂ” implement initial zeros + 1 s awaiting dash, link-down offer timer, access refresh, degradation notice, fallback state/toggle, forced stale in fallback, no auto-toggle.
- [x] `ride/RideMetrics.kt`, `ride/BandLayout.kt` вЂ” microcopy constants and rail row arithmetic (map stays 30%).
- [x] `ride/ui/StatusRailBand.kt`, `MetricsRow.kt`, `RideScreen.kt` вЂ” render notices/rows/buttons, muted dash with no hatch/chip/stale colour, disabled fallback reason, label.
- [x] `app/RideGraph.kt`, `ui/RideActivity.kt` вЂ” wire access source, fallback toggle, degradation action, resume refresh; no permission requests.
- [x] `ui/theme/VeloTokens.kt` + `:primary` mirror вЂ” add only the two timing constants; mirror exact.
- [x] tests (`RideDegradationTest`, `RideSessionTest`, `StatusRailTest`, `BandLayoutTest`, `ThemeContrastTest`, update stale/feed tests) вЂ” cover every matrix row and boundary.
- [x] Verify through `gradlew.bat` (`check`, `test`, `lint`, `assembleDebug`, `assembleRelease`), inspect release dex for no debug classes, capture emulator screenshots/bounds if an emulator is booted; record stand items open.

**Acceptance Criteria:**
- E02-REQ-132: IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride layout reachable.
- E02-REQ-133: The companion shall name what the rider loses in a denied state and offer one 48dp action.
- E02-REQ-134: IF a capability is unavailable on the device, THEN the companion shall show the reason instead of a dead control.
- E02-REQ-135: WHEN the ride layout becomes visible, the companion shall show `0`, `0:00`, and `0,0 РєРј` before the first frame.
- E02-REQ-136: IF no telemetry frame arrives within 1 s, THEN the companion shall render each ride value as an em dash in the muted token.
- E02-REQ-159: The companion shall never mark one ride value as awaiting data and stale at once.
- E02-REQ-160: The companion shall render the awaiting-data dash without a hatch, a chip, or the stale colour, at 7:1 contrast or higher.
- E02-REQ-137: WHILE the link is down at startup, the companion shall show the expanded rail and keep the layout intact.
- E02-REQ-138: WHILE the link is down longer than 5 s, the companion shall offer the fallback button and not enable the mode.
- E02-REQ-139: WHEN the rider taps the fallback button, the companion shall toggle the mode and show the state in the status rail.
- E02-REQ-140: WHILE the minimal-fallback mode is on, the companion shall keep every ride value stale.
- E02-REQ-141: IF the location permission is denied, THEN the companion shall disable the fallback button and show the reason.
- E02-REQ-142: The companion shall label the fallback position as В«GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ».

## Implementation Notes

- 2026-12-16 вЂ” headless build at delegation depth 1: no subagent capability was available, so the full route was implemented directly from this plan and checkpoints were passed without a human (as in s04вЂ“s06). The review lens was executed in-session and its standalone prompt is beside this plan (`story-e02-s07-degradations-fallback-plan-quick.md`).
- Access and degradation: `ride/RideAccess.kt` defines `RideAccess { Granted, Denied(reason), Unavailable(reason) }`, `RideAccessSnapshot(bluetooth, location)`, `RideAccessSource`, `DegradationNotice` and `DegradationRules.notice`; it maps `platform.PermissionState` to `RideAccess`. `AndroidRideAccessSource` in `platform/AndroidPlatform.kt` is read-only: BLE comes from the existing `PermissionGateway` (and `BluetoothStatusSource.NO_ADAPTER` -> Unavailable), location checks fine/coarse permission and `LocationManager` providers; no request API is called. Losses `СЃРІСЏР·СЊ СЃ РѕСЃРЅРѕРІРЅС‹Рј С‚РµР»РµС„РѕРЅРѕРј` and `GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»Рµ` form one line; reasons are joined and one 48dp action (В«РќР°СЃС‚СЂРѕР№РєРёВ») opens `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` from `RideActivity`, wired only when a handler exists (otherwise the button is not drawn).
- Session: initial state is zeros `0`, `0:00`, `0,0 РєРј`, `0,0 РєРј/С‡`; one-shot 1 s `awaitingJob` turns a frame-less state into `SpeedValue.NoData` and `RideMetrics()` (null values -> muted В«вЂ”В»); first frame/end cancel it. `RideMetricsRow`/`MetricCell` gives awaiting values `colors.textMuted` and `showStale = stale && !awaiting`, so a dash never gets stale colour/hatch/chip even if stale is flagged. `linkDownSinceMillis` starts at startup or on a link drop; `linkDownSeconds` drives В«РЎРІСЏР·Рё РЅРµС‚ В· N СЃВ»; one-shot `fallbackOfferJob` at `FALLBACK_OFFER_AFTER_MS + 1` makes `offered` true only when link-down >5 s. `toggleFallback()` is the only mode switch, rejects enabling unless offered and location granted, allows disabling whenever active (even after link returns); link changes only schedule/cancel the offer. While active, live values are forced stale (`!ended && latest != null && (valuesStale(age) || fallbackActive)`); dashes remain awaiting-data and not stale (E02-REQ-159). No own-fix input or metric calculation path exists.
- Rail/layout: `StatusRailState` projects rows (link-down, active-fallback when link is up, degradation), `rowHeightDp` 40dp for link-only / 48dp for degradation or multi-row, `heightDp = 32 + rowCount Г— rowHeightDp`. `BandLayout.bands` takes `railRowCount` and `railHasDegradation`, preserving link-only 72dp and map `floor(0.30 Г— contentHeight)`; degradation-only is 80dp, link-down+degradation is 128dp; `RideScreen` passes both. `StatusRailBand` draws each row with one 48dp button; disabled fallback carries `stateDescription` reason, active mode shows `GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»Рµ` and В«Р’С‹РєР»СЋС‡РёС‚СЊВ». `VeloTokens` gained only `AWAITING_DATA_MS = 1000` and `FALLBACK_OFFER_AFTER_MS = 5000` with the exact `:primary` mirror.
- Debug/emulator plumbing: existing `demo_stream`/`no_link` plus `demo_zeros` (debug-only extra read in `RideActivity`, default 1 s in release) holds pre-first-frame zeros for the screenshot. `src/debug/AndroidManifest.xml` adds only unrestricted `ACCESS_COARSE_LOCATION` (debug) so the API 37 emulator can be granted approximate location through `pm grant`; main/release manifest is unchanged. `companion/lint.xml` scopes a `CoarseFineLocation` suppression to the main manifest's legacy fine-location maxSdk30 entry with a comment (lint sees the debug coarse declaration together with it).
- Final verification (wrapper only):
  - `.\gradlew.bat check` вЂ” **BUILD SUCCESSFUL** (includes `checkPlatformGuard`, `checkAppCopyParity`, `checkProtocolPurity`).
  - `.\gradlew.bat test` вЂ” **BUILD SUCCESSFUL**; XML totals: companion **471** tests, primary **179**, protocol **83**; 0 failures, 0 errors, 0 skipped.
  - `.\gradlew.bat lint` вЂ” **BUILD SUCCESSFUL**; 0 issues in both companion and primary (`lint-results-debug.sarif` 0 results).
  - `.\gradlew.bat assembleDebug` / `assembleRelease` вЂ” **BUILD SUCCESSFUL** (`companion-debug.apk` 12,504,958 bytes; `companion-release-unsigned.apk` 8,656,373 bytes). Release dex contains `RideAccess`, `RideAccessKt`, `DegradationRules`, `AndroidRideAccessSource`, `RideSession`, `StatusRailState`, `RideSourceProvider`; absent: `DebugRideInitializer`, `DebugStationaryPrimary`, `FakeRideFrameSource`. Release manifest permissions are unchanged (fine location maxSdk30 only; no coarse/debug permission).
  - Emulator (Pixel_9, API 37, `wm size 945x2185`, density 420 = 360Г—780dp content; final debug APK): granted `BLUETOOTH_SCAN/CONNECT` + debug `ACCESS_COARSE_LOCATION` for granted states, revoked coarse for denied state. `e02-s07-zeros.png` `27A6B179A9B28A87` (`0`, `0:00`, `0,0 РєРј`, `0,0 РєРј/С‡`, green dot, 32dp rail); `e02-s07-dash.png` `AE899031AFA86546` (all values В«вЂ”В», muted, green dot, no chip/hatch/stale colour); `e02-s07-stale.png` `067B5FA5973AE701` (stale 37, `1:12`, `24,8 РєРј`, `20,7 РєРј/С‡`, amber + 2dp hatch + В«РЈРЎРўРђР Р•Р›Рћ В· 6 СЃВ»); `e02-s07-link-down-fallback.png` `9F720358AE40453E` (72dp rail, В«РЎРІСЏР·Рё РЅРµС‚ В· 8 СЃВ», `GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»Рµ`, enabled В«РњРёРЅРёРјР°Р»СЊРЅС‹Р№ + СЃРІРѕР№ GPSВ», map band 234dp intact); `e02-s07-location-denied.png` `3F807E2E9BD508E2` (128dp rail with disabled button bound `enabled=false` [423,221][903,347], В«РќРµС‚ РґРѕСЃС‚СѓРїР°: GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ», В«РЅРµС‚ СЂР°Р·СЂРµС€РµРЅРёСЏ РЅР° РіРµРѕР»РѕРєР°С†РёСЋВ», В«РќР°СЃС‚СЂРѕР№РєРёВ» 48dp); `e02-s07-fallback-active.png` `D7A065E089EBA151` (after actual adb tap, no frames yet: `GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»Рµ` + В«Р’С‹РєР»СЋС‡РёС‚СЊВ», dashes not stale per E02-REQ-159; forced-stale live values are JVM-proven). Bounds dumps: `e02-s07-bounds-{zeros,dash,link-down-fallback,location-denied,stale}.json` (location-denied dump taken later at 9 s after first frames, same rail bounds; screenshot at 6 s shows dashes). Contrast measured from `e02-s07-dash.png` pixels: muted dash `#95A196` on `#0B0F0C` = **7.18:1**, 0 stale-amber pixels in the speed region; stale screenshot amber `#E8C766` = **11.76:1** (30,543 amber pixels).
- Open boundary / stand items: live permission denial on a real system and real GATT drop `G4` (E02-AS-5) stay **OPEN**; own-position rendering is E03, this story only shows the label. Main (release) manifest still declares `ACCESS_FINE_LOCATION` only with maxSdkVersion 30 (E01 scan floor); on API 31+ release the facade therefore reports location `Denied` until E01/E03 owns location permission declaration/request вЂ” s07 intentionally adds no request and no release permission change. E02 story 2.8 remains unbuilt.

## Plan Change Log

## Review Triage Log

In-session Quick-lens pass, 2026-12-16 (no reviewer subagent was available at delegation depth 1; standalone prompt beside this plan). Findings verified against the diff and emulator artifacts:

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| medium | `ride/ui/StatusRailBand.kt` | Active fallback in the link-down row rendered `FALLBACK_ACTIVE_LINE` in the narrow left column and truncated the contract label (В«РњРёРЅРёРјР°Р»СЊРЅС‹Р№ СЂРµР¶РёвЂ¦В»); the button label also did not distinguish active state. | Verified on emulator screenshot of the tapped state; patched link row to show `positionLabel` В«GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ» and В«Р’С‹РєР»СЋС‡РёС‚СЊВ» when active; `e02-s07-fallback-active.png` recaptured; tests green. |
| medium | `companion/src/debug/AndroidManifest.xml`, `companion/lint.xml` | Debug fine-location override needed for emulator granted state made `gradlew.bat lint` fail with `CoarseFineLocation` on the main manifest's legacy maxSdk30 fine entry. | Verified by final `check`/`lint`; patched debug manifest to declare only unrestricted coarse location and added a scoped `lint.xml` suppression for the legacy main entry; lint 0 issues, release manifest unchanged, final debug screenshots recaptured on final APK. |
| low | `ride/StatusRail.kt` | KDoc claimed every notice row adds 40dp while degradation/two-row layout uses 48dp rows. | Patched KDoc to match `rowHeightDp` (40dp link-only, 48dp degradation/two rows); no behavior change. |
| false | `ride/RideSession.kt` | Two-row degradation states use 48dp rows (degradation-only rail 80dp, link+degradation 128dp), which could be read as breaking the 72dp expanded rail / 40dp-from-stage rule. | Checked: link-only expanded rail remains 72dp (32+40) as tested; map remains `floor(0.30 Г— contentHeight)` via `BandLayout.bands` row arithmetic; 48dp is required so two 48dp buttons do not overlap and the loss text does not truncate; tested at 780dp (stage 146dp) and 640dp (stage 48dp > 0). |
| false | `ui/RideActivity.kt`, `app/RideGraph.kt`, `ride/RideSession.kt` | `demo_zeros`/`awaitingDataDelayMs` debug flag lives in main sources. | Checked: existing `demo_card`/`demo_strip` pattern; default in release is `AWAITING_DATA_MS = 1000`; release `RideActivity` is `exported=false` and release dex contains no `Debug*`/`FakeRideFrameSource`; only used to hold zeros for the emulator screenshot. |
| false | `ride/RideSession.kt` | Forced stale while fallback mode is on could conflict with E02-REQ-106 (fresh frame clears stale). | Checked: E02-REQ-140 + boundary "mode never disabled by link state" require stale while mode is on; fresh frame still clears all marks when mode is off (existing test); dashes stay non-stale per E02-REQ-159. |
| false | `platform/AndroidPlatform.kt`, main manifest | On API31+ release, location permission is not declared (main fine maxSdk30), so AndroidRideAccessSource reports `Denied` until E01/E03 adds location permission. | Checked: story explicitly forbids E01/permission-request changes and renders what the platform gateway reports; debug manifest coarse grant is debug-only for emulator evidence; recorded as open integration boundary, live permission denial stand item remains open. |

## Design Notes

**One access model, two consumers.** `RideAccessSnapshot` carries Bluetooth and location states as `Granted / Denied(reason) / Unavailable(reason)` mapped from the platform facade (`PermissionState`) inside the platform adapter; the pure ride rules never call Android or request anything. `DegradationRules.notice` combines every ungranted access into one notice with named losses, the platform reason and one 48dp action (В«РќР°СЃС‚СЂРѕР№РєРёВ»), so denied Bluetooth+location is one line/one action and unavailable capability shows its reason instead of a dead control. The same snapshot drives the fallback button: location not granted disables it and exposes the reason.

**Rail rows keep map at 30%.** Rail top row stays 32dp. A single link-down notice row is 40dp (`RAIL_ACTION_ROW_DP`), so link-down-only stays 72dp. Rows: a link-down row whenever `link == NoLink` (line + fallback button; active mode shows its label and turns the button into В«Р’С‹РєР»СЋС‡РёС‚СЊВ»), an active-fallback row only when link is up and mode is active (В«РњРёРЅРёРјР°Р»СЊРЅС‹Р№ СЂРµР¶РёРј В· GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ» + В«Р’С‹РєР»СЋС‡РёС‚СЊВ»), and a degradation row when a notice exists (named loss + reason + В«РќР°СЃС‚СЂРѕР№РєРёВ»). Degradation rows and any two-row state use 48dp rows equal to the 48dp button, preventing button overlap and leaving room for two lines of loss text without truncation; a degradation-only rail is 80dp, link-down + degradation is 128dp. `rowCount`/`rowHeightDp` drive `heightDp`; `BandLayout.bands` takes `railRowCount` and `railHasDegradation` (legacy `railExpanded` defaults to the old 1Г—40dp row), preserving every existing test; map height is still `floor(0.30 Г— contentHeight)` and the extra rows come from the centre stage. At 780dp two rows leave a 146dp stage; at 640dp they leave 48dp (the metrics row clamps) with a positive stage.

**Timing is one-shot, not a sub-second ticker.** The only periodic timer remains the 1 Hz ticker. The 1 s awaiting-data timeout is a one-shot delay started with the layout, cancelled by the first frame or ride end: before it values are zeros (`Digits(0)`, `RideMetrics(0, 0.0)`), after it with no frame they are `NoData`/null metrics. Stale remains tied to a received frame, so a dash is never stale; in `MetricsRow`, null metrics always draw muted dash without hatch/colour, even if a flag were set (so no value is ever both). A separate one-shot deadline at `FALLBACK_OFFER_AFTER_MS + 1` makes `offered` true only when link-down duration is >5 s; link changes only schedule/cancel the offer and never set `fallbackActive`. `linkDownSeconds` counts whole seconds since the link dropped for В«РЎРІСЏР·Рё РЅРµС‚ В· N СЃВ» (including startup, where frame age would stay 0).

**Fallback is a rider decision.** `toggleFallback()` rejects enabling when not offered or location not granted; once active, it disables on the next tap whether the link is up or down. Rendering forces `stale = true` for live values while active (`!ended && latest != null && (valuesStale(age) || fallbackActive)`); no own-fix or metric calculation path exists, so speed/distance/time remain the last primary frame values and dashes stay dashes (E02-REQ-159). The only own-position output in E02 is the label В«GPS С‚РµР»РµС„РѕРЅР° РЅР° СЂСѓР»РµВ» in the fallback row; E03 owns the puck. A release/device permission note is in Implementation Notes.

## Verification

**Commands:**
- `.\gradlew.bat check` вЂ” expected `BUILD SUCCESSFUL` (includes `checkPlatformGuard`, `checkAppCopyParity`, `checkProtocolPurity`).
- `.\gradlew.bat test` вЂ” expected `BUILD SUCCESSFUL`; read `companion/build/test-results/testDebugUnitTest/*.xml`, `protocol/build/test-results/test/*.xml`, `primary/build/test-results/testDebugUnitTest/*.xml` for counts and 0 failures/errors/skipped.
- `.\gradlew.bat lint` вЂ” expected `BUILD SUCCESSFUL` with no new issues/errors.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat assembleRelease` вЂ” expected `BUILD SUCCESSFUL`; inspect release dex for required production classes and absence of `DebugRideInitializer`/`FakeRideFrameSource`/`DebugStationaryPrimary`.
- Emulator only if `adb devices` shows a booted device: install debug APK, set `wm size 945x2185`; capture `e02-s07-zeros.png` before 1 s, `e02-s07-dash.png` after 1 s with no frame (muted dashes, no hatch/chip/stale colour), stale-pair reference from `demo_stale`, `e02-s07-link-down-fallback.png` (expanded rail after >5 s with layout intact), `e02-s07-fallback-active.png` (after rider tap; label + stale), `e02-s07-location-denied.png` (location permission not granted; disabled fallback + reason + label). Record hashes/bounds; do not fake unavailable/live-denial items.

**Manual checks (if no emulator):**
- JVM tests prove all matrix rows; note honestly that emulator screenshots were not captured.
- Stand items remain OPEN: live permission denial on a real system, and the real GATT/link-down fallback (`G4`/E02-AS-5) on two phones; JVM fakes/emulator debug scenarios do not stand in for them.

