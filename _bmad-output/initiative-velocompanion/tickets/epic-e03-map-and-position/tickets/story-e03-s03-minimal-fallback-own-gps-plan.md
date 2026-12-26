---
title: 'Minimal fallback shows the companion''s own position by the rider''s tap'
type: feature
ticket: '3'
created: '2026-12-26'
status: in-review
baseline_revision: '4b5089065264be1c97206146c836e2d359740cd6'
route: full
route_source: pinned
risk: high
review: none
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - AGENTS.md
  - companion/src/main/AndroidManifest.xml
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RidePosition.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/StatusRail.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideAccess.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StatusRailBand.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt
  - companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt
  - companion/src/main/kotlin/com/velocompanion/companion/app/CompanionLinkService.kt
  - companion/src/main/kotlin/com/velocompanion/companion/app/CompanionNotificationContent.kt
  - companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt
  - companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt
  - companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
  - companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt
  - companion/src/main/kotlin/com/velocompanion/companion/map/MapPositionLayers.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideMetrics.kt
  - companion/src/debug/kotlin/com/velocompanion/companion/app/DebugRideInitializer.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/RideSessionTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/RideDegradationTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/PositionRideTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/map/MapSourceAuditTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/network/NetworkSourceAuditTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/app/EnergyEnvelopeManifestTest.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E03-REQ-78, E03-REQ-79, E03-REQ-80, E03-REQ-81, E03-REQ-82, E03-REQ-83, E03-REQ-84, E03-REQ-85, E03-REQ-86, E03-REQ-87, E03-REQ-88, E03-REQ-89, E03-REQ-90, E03-REQ-91, E03-REQ-92, E03-REQ-93, E03-REQ-94, E03-REQ-95; INV-5, INV-9, INV-13, INV-14, INV-15

**Problem:** The fallback button already exists and forces ride values stale, but there is no own GNSS source behind it, no own-fix puck, no guarded `location` foreground-service type and no local rule for the >300 m return jump. The rider can toggle a mode that does nothing.

**Approach:** Wire an own-fix GNSS source behind the existing rider-only toggle, drive its start/stop solely from `mode active && link down && location granted`, render the latest own fix as a puck with the `ownFix` flag and the existing «GPS телефона на руле» label, stop it on link return/toggle-off/ride end while keeping the rider's mode flag, and prove the >300 m first-primary rule plus the absence of any ownFix→metrics/line/journal path on JVM and emulator.

## Boundaries & Constraints

**Always:** INV-5 (denied location keeps the fallback button disabled with its reason and the ride screen reachable), INV-9 (no blocking dialog, ride layout persists on link loss), INV-13/INV-15 (primary owns speed/distance/time/average; sources never merge), INV-14 (own position only while the mode is active and the link is down). The mode is rider-owned: offered after >5 s without link, last >5 s, only the status-rail button toggles it; the link never enables or disables it. Own GNSS and the `location` FGS type run only while the mode is active, the link is down and location is granted; they stop on link return, toggle-off and session stop, while the mode stays as the rider left it. On a newer primary position after fallback the own-fix source is already stopped and the primary puck takes over; the first primary >300 m from the shown puck centers instantly and shows «позиция обновлена». Own fix never enters metrics, average, ride line or journal; `position_draw` stays scoped to accepted primary frames; no new journal event. Keep `:protocol`, `SCHEMA-v2.md`, `:primary`, E01/E02 contracts and E02 fallback UI/rules, metric row/speed stages/center stage/band/settings, E06 network state, journal v1 lines and golden lines, versions/`VeloBuild.kt`/tags/release untouched. FGS stays the one `CompanionLinkService`; only the guarded `connectedDevice|location` branch and its permission declaration change.

**Never:** change `tickets.toml`, story/epic files or statuses; change `:protocol`, `:primary`, versions/`VeloBuild.kt`, closed E01/E02/E04/E05/E06 artifacts, `stand-checks.md`, E02 settings, network state or map band geometry; request permissions from `RideActivity` or the ride package (E02 audit: onboarding owns requests); add own fix to metrics/line/journal or push own fix through BLE; add telemetry, analytics, secrets, keys, non-public APIs, reflection or a second foreground service; auto-toggle the mode; claim G8/G9 two-phone, >300 m hardware/AS-6/OKR-2/G10/F-2 (S4/S5/S6, HITL). No release/tag.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E03-REQ-78,79,86 | Link down >5 s, mode off, rider taps; mode active and link up; mode off | `RideSession` + fake own-fix source | GNSS `start` only after the tap while link is down; no start while mode off or link up; FGS-location callback true only while mode active+link down+location granted, false on link up/toggle-off; mode flag never changed by the link | Start/stop idempotent; permission denied means no start |
| E03-REQ-80,81,82,87,90 | Mode active, link down, own-fix samples; link returns with newer primary; second tap | Mode flag, source state, FGS state, puck | Link return stops source and returns FGS to `connectedDevice` while mode stays active; newer primary becomes the puck; mode off stops source, keeps mode off; no auto toggle | Link return without primary keeps the last shown puck; ignored own fix while link up |
| E03-REQ-83,84,85,94 | Fallback active with telemetry and own fix; source scan | Telemetry frame + own fix far from primary; source audit | Speed/distance/time/average stay the primary values marked stale; own fix never changes metrics, average or ride line; no `ownFix→metrics` path in source | Own fix absent from `onPositionDraw`/journal; no new journal event |
| E03-REQ-88 | Location denied or unavailable | Fake access source; button offered | Button stays disabled with the platform reason, GNSS never starts, ride screen remains reachable and degradation row offers its existing settings action | `toggleFallback()` returns false; revocation stops a running source |
| E03-REQ-89,91,92,95 | Own fix shown; mode off with link down | `ownFix=true` own frame; toggle off | Puck is marked `ownFix` and the rail shows «GPS телефона на руле»; no own position outside fallback; after off+link down the puck returns to the last primary and no own fix is drawn | Label remains E02's; no new player |
| E03-REQ-93 | First primary after fallback; >300 m vs exactly 300 m from shown puck | Primary frame, shown own-fix/primary puck | >300 m: instant `moveCamera`, `positionUpdated=true`, «позиция обновлена»; ≤300 m: no message; no animation code | No shown puck: no message; subsequent primaries do not re-trigger |
| INV-5, INV-9, INV-13, INV-14, INV-15 | Denied, link drop, metric/line/journal audit | Above cases plus source scans | Explicit denied state; no dialog; primary metrics only; own fix only in fallback; sources never merged; journal v1 unchanged | Fail-closed guards, no crash without permission/provider |

</frozen-after-approval>

## Code Map

- `companion/.../ride/OwnFix.kt` (new) — `OwnFixSource` seam (`fixes: Flow<PositionFrame>`, `start`, `stop`), `NoOwnFixSource`, pure `OwnFixRule` (`shouldRun(fallbackActive, linkUp, location)`, `returnJumpExceeds300m(from, to)`, distance helper); no Android/metric imports.
- `companion/.../ride/RidePosition.kt` — add `ownFix: Boolean` and `positionUpdated: Boolean` to `RideMapPosition`; `RidePositionTracker` remains primary-only and rejects `ownFix`.
- `companion/.../ride/RideMetrics.kt` — add `RideCopy.POSITION_UPDATED = "позиция обновлена"`.
- `companion/.../ride/RideSession.kt` — new `ownFixSource` and `onOwnFixActiveChanged` seams; collect own fixes only while mode active+link down+access granted (own source never feeds tracker/metrics/journal); state machine for own puck, awaiting-primary return, >300 m flag; callbacks on link/toggle/access/end/stop; existing E02 rules preserved.
- `companion/.../ride/RideUiState.kt` — no new public state beyond `mapPosition` flags; keep E02 fields.
- `companion/.../ride/ui/RideScreen.kt`, `ride/ui/MapBandSlot.kt` — pass/render `positionUpdated` caption in the map band (test tag; no controls/gestures/border/radius changes); puck unchanged; rail label stays E02.
- `companion/.../app/RideGraph.kt` — wire optional own-fix source and fallback-power port into the session; stop cleanup.
- `companion/.../onboarding/CompanionOnboarding.kt` — companion-only `fallbackLocationPermissions()` (fine+coarse) using the existing `RuntimePermissions` names; the shared `PlatformContract.kt` copies and `:primary` stay untouched.
- `companion/.../platform/AndroidPlatform.kt` — `AndroidOwnFixSource` over public `LocationManager` `GPS_PROVIDER` (1 s, monotonic sample time, `ownFix=true`, permission-guarded, idempotent) and pure `companionForegroundServiceTypes(locationFallback, apiAtLeastQ, connectedDeviceAvailable)` mapping `connectedDevice` / `connectedDevice|location` / location-only / 0.
- `companion/src/main/AndroidManifest.xml` — declare fine+coarse location for own fallback (remove fine maxSdk 30), `FOREGROUND_SERVICE_LOCATION`, service type `connectedDevice|location`; no other permissions. `companion/lint.xml` comment updated; debug-manifest duplicate coarse removed.
- `companion/.../app/CompanionLinkService.kt`, `app/CompanionRideFeed.kt` (`CompanionRideRuntime`) — process guard `fallbackLocationActive`; service reads it (plus location permission) on every update, supports ACTION_REFRESH, returns to `connectedDevice` when false, uses location-only when `BLUETOOTH_CONNECT` is denied, and refuses E01 stop while fallback is active; same one service.
- `companion/.../ui/RideActivity.kt` — create `AndroidOwnFixSource`, pass fallback-power callback that updates `CompanionRideRuntime.fallbackLocationActive` and refreshes the service; no permission APIs in RideActivity/ride package.
- `companion/.../ui/CompanionActivity.kt` — reuse existing permission launcher to include `fallbackLocationPermissions()` with the onboarding permission request (does not gate pairing; E01 models/missing list unchanged).
- `companion/src/debug/.../DebugRideInitializer.kt`, `ride/RideSourceProvider.kt`, `ui/RideActivity.kt` — debug-only `demo_fallback` scenario (link down, then simulated primary return >300 m); `no_link` remains the link-down button/own-fix path.
- Tests (new/updated): `ride/OwnFixTest.kt`, `ride/MinimalFallbackRideTest.kt`, `ride/OwnFixSourceAuditTest.kt`, `app/CompanionForegroundTypesTest.kt`, manifest exact-set assertions in `MapSourceAuditTest`/`NetworkSourceAuditTest`/`EnergyEnvelopeManifestTest`; existing `RideSessionTest`, `PositionRideTest`, `RideDegradationTest`, journal golden tests stay green.
- `companion/src/debug/AndroidManifest.xml` — remove the E02-only duplicate coarse declaration now that main declares fine+coarse; debug scenarios still export the activities.
- Evidence: `.../tickets/evidence/2026-12-26-s03/` (new; S1's `2026-12-26/` and S2's `2026-12-26-s02/` untouched).

## Tasks & Acceptance

**Execution:**
- [x] `ride/OwnFix.kt`, `ride/RidePosition.kt`, `ride/RideMetrics.kt` — add seam, pure run/300 m rules, ownFix/message state and copy; JVM unit tests.
- [x] `ride/RideSession.kt`, `ride/RideGraph.kt` — integrate own source, link/toggle/permission gates, return rule, cleanup; no metrics/line/journal path.
- [x] `onboarding/CompanionOnboarding.kt`, `platform/AndroidPlatform.kt`, `AndroidManifest.xml` — own GNSS source, companion-only own-location permission helper, FGS type function; manifest stays one FGS; `PlatformContract.kt` copies and `:primary` untouched.
- [x] `app/CompanionLinkService.kt`, `app/CompanionRideFeed.kt`, `ui/RideActivity.kt`, `ui/CompanionActivity.kt` — process guard, guarded FGS update, debug power wiring, onboarding location request.
- [x] `ride/ui/MapBandSlot.kt`, `ride/ui/RideScreen.kt` — map-band «позиция обновлена» state; no layout/controls change.
- [x] Tests — JVM: offer/tap, link never toggles, start only fallback+link-down, ownFix flag/label, own not in metrics/line/journal, FGS callback, denied location, >300 m/≤300 m and instant camera, mode off+link down last primary, link return primary resumes, source audits; update manifest assertions.
- [x] Debug scenario `demo_fallback` + evidence run (Pixel_9 x86_64 if available): fallback button, own fix, active-mode row, denied/label, `dumpsys activity services` FGS types; record exact commands/results.
- [x] Run `.\gradlew.bat test`, `assembleDebug`, `lint`, `check`; `tickets.py trace`; plan status `in-review`; commit/push branch; open PR (no merge/release/status edit); clean tree.

**Acceptance Criteria:**
- E03-REQ-78, 79, 86: WHILE the mode is active and the link is down, the companion starts its own GNSS; the mode is enabled only by a rider tap after the >5 s offer, and GNSS is never started while mode off or link up.
- E03-REQ-80, 81, 82, 87, 90: the link never toggles the mode; on link return + newer primary the own-fix source stops and the primary puck resumes while mode stays on; the `location` FGS type is present only while mode active+link down and returns to `connectedDevice` otherwise; the second tap turns the mode off and stops the source.
- E03-REQ-83, 84, 85, 94: while fallback is active speed/distance/time/average remain the primary values marked stale; own fix is never merged, never in metrics/average, never appended to the ride line, and no `ownFix→metrics` path exists.
- E03-REQ-88: IF location permission is denied, THEN the fallback button is disabled with the reason, GNSS does not start and the ride screen stays reachable.
- E03-REQ-89, 91, 92, 95: own fix is shown with `ownFix=true` and the «GPS телефона на руле» label; no own position is shown outside fallback; after mode off with link down the puck stays at the last primary position.
- E03-REQ-93: WHEN the first primary after fallback is >300 m from the shown puck, the map centers instantly (no animation) and shows «позиция обновлена»; exactly 300 m does not trigger.
- NO new journal event; `position_draw` remains accepted-primary only; existing journal v1 lines/golden tests unchanged.
- High-risk check: link up with mode on, fresh primary + different own fix → primary shown, own fix not drawn, no metric/line change; mode off+link down → last primary puck.

## Implementation Notes

- 2026-12-26 — Headless delegated build at depth 1: no human checkpoint and no reviewer subagents (`workflow.route=full`, `workflow.review=none`; plan approved by delegation). Branch `feat/e03-s03-minimal-fallback-own-gps`; baseline `4b5089065264be1c97206146c836e2d359740cd6` (main after PR #86/#87). Only companion S3 code/tests/debug/manifest/plan/evidence (and the required existing manifest-audit expectations) change; no `:protocol`, `:primary`, versions, release, closed artifacts or ticket statuses. Decisions: (a) the source conflict is resolved per story/owner — on link return only the own-fix source stops; the rider-controlled mode stays on until the second tap; (b) the own fix is a position-only `PositionFrame(ownFix=true)` that ends at the puck and never enters metrics, ride line or journal; (c) location permission is declared for the own fallback only and requested through the existing E01 onboarding `RequestMultiplePermissions` launcher alongside the required permissions without gating pairing; the ride package/RideActivity still request nothing (E02 audit); (d) the guarded FGS type is `connectedDevice|location` only while the mode is active, link down and location granted; `connectedDevice` otherwise; (e) "позиция обновлена" is a map-band state flag rendered in the E03-owned map slot, cleared by a new fallback cycle/toggle, so the rider sees the local >300 m rule without claiming S4 hardware evidence.
- Implementation: `ride/OwnFix.kt` (new) holds `OwnFixSource`, `NoOwnFixSource`, `FallbackPowerPort` and pure `OwnFixRule` (`shouldRun`, `returnJumpIsLarge`, `distanceMeters`); `RideMapPosition` gained `ownFix`/`positionUpdated`; `RideCopy.POSITION_UPDATED` is the «позиция обновлена» caption. `RideSession` collects own fixes separately from primary positions, gates them on `OwnFixRule.shouldRun`, substitutes the own puck only while the rider's mode is active, keeps the last own puck across link return for the >300 m comparison, and clears it on mode off/revoke/stop (mode off + link down shows the last primary puck). `RideSession.stop()` stops the source on graph teardown. Own fixes never touch `RidePositionTracker`, telemetry, metrics, line or journal.
- Permission/UI: the companion-only `fallbackLocationPermissions()` (fine+coarse) in `CompanionOnboarding.kt` uses the existing `RuntimePermissions` names; the shared `PlatformContract.kt` copies and `:primary` stay byte-identical to main. Main manifest declares the location pair and `FOREGROUND_SERVICE_LOCATION`; debug duplicate coarse removed. The existing E01 onboarding permission launcher hosts the location names together with required permissions without putting them into the required/missing gate; E02's disabled button/reason and settings action remain the denied UI. `RideActivity` constructs `AndroidOwnFixSource` and a `FallbackPowerPort` that sets `CompanionRideRuntime.fallbackLocationActive` and refreshes the one FGS; no permission API exists in `RideActivity` or `ride/`.
- FGS: `CompanionLinkService` reads the runtime guard plus live fine/coarse permission on every update. Before fallback emulator showed `types=0x10` (connectedDevice); after the rider tap `types=0x18` (connectedDevice|location); after link return and in the denied state `types=0x10`. If `BLUETOOTH_CONNECT` is denied while fallback is active, the pure mapping drops connectedDevice and keeps the legal location-only type; action-refresh, stop-while-fallback guard and the one-service contract stay intact.
- Map gap/message: `MapBandSlot` shows a small `map-position-updated` caption with `RideCopy.POSITION_UPDATED` when the state flag is set; no band geometry, controls, gestures, border or radius changed. `MapPositionLayers` still centers with instant `moveCamera` (no `animateCamera`), so the >300 m return is not animated. The flag is set only for the first accepted primary after a fallback and >300 m from the shown point; it clears on the next fallback cycle/toggle/ride end.
- Debug: `demo_fallback` starts with link down for 14 ticks, then emits primary telemetry/position ~445 m north of the demo base; the rider taps the offered button at ~7 s, the emulator `geo fix` feeds the own fix, and the final UI shows the active-mode row, «позиция обновлена», the puck and stale primary values. `no_link` remains the offered-button/own-fix/denied path.
- Verification evidence (2026-12-26, final tree): full `.\gradlew.bat test assembleDebug lint check --console=plain` — BUILD SUCCESSFUL; test XML totals `:protocol` 85, `:primary` 322, `:companion` 781 tests, 0 failures/errors/skipped (1188 total); new suites `OwnFixTest` 3, `MinimalFallbackRideTest` 8, `OwnFixSourceAuditTest` 5, `CompanionForegroundTypesTest` 1; companion lint 0 issues, primary lint 1 pre-existing `UseKtx`. `check` includes `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`. `:companion:assembleDebug "-Pvelo.mapAbi=x86_64"` built the emulator APK from the final tree.
- Emulator evidence (Pixel_9 AVD, Android 17/API 37, 1080×2424, density 420, `emulator-5556`, final debug APK; `geo fix 27.5590 53.9006` loop): `CompanionActivity` then `RideActivity --ez demo_stream true --ez no_link true` — offered enabled button bounds `[600,216][1038,342]`, label «GPS телефона на руле», FGS `types=0x10`; tap gave own puck/label with stale values and `types=0x18`; `--ez demo_fallback true` gave the active-mode row «Минимальный режим · GPS телефона на руле», `map-position-updated` «позиция обновлена» and `types=0x10` after link return; revoking fine+coarse gave disabled click target `enabled=false` bounds `[600,226][1038,352]`, «Нет доступа: GPS телефона на руле» / «нет разрешения на геолокацию» / «Настройки», no own puck and `types=0x10`. Journal excerpt: event vocabulary has 412 `position_draw`, 0 `ownFix`/`own_fix` lines; accepted primary draws carry timestamps only. Evidence: `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s03/` (`summary.md`, screenshots, XML dumps, FGS dumps, journal excerpt).
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` — `clean: true`; `plan_coverage` for 3.1/3.2/3.3 has no `missing_ids`/`missing_context`; story/epic/tickets status untouched.
- Open/HITL not claimed: G9 two-phone, >300 m hardware evidence, AS-6, OKR-2 on the air/stand, G10/OKR-3, F-2, real-phone acceptance; F-1 and Q-5 stay product-owner open. JVM/emulator close only the local 3.3 mode/state/own-fix path.

## Plan Change Log

- 2026-12-26 — Plan approved by delegation (headless); no human renegotiation. Sources conflict ADR-007 vs E02/owner resolved in the story: mode remains rider-controlled; only own-fix source stops on link return.
- 2026-12-26 — Added the pure `connectedDeviceAvailable` parameter to `companionForegroundServiceTypes` so a fallback-only service remains legal with the location type when `BLUETOOTH_CONNECT` is denied; added the InlinedApi suppression at the guarded helper; removed the now-duplicate debug-manifest coarse declaration and refreshed `companion/lint.xml`'s comment. The frozen intent and all REQ/INV traces are unchanged. Also cleared the return marker on ride end so the caption does not outlive the ride.
- 2026-12-26 — Self-review found that the first draft added `RuntimePermissions.forOwnLocation()` to the mirrored `PlatformContract.kt`, touching the forbidden `:primary` module. Both PlatformContract copies were restored to the baseline and the helper moved to companion-only `CompanionOnboarding.kt` (`fallbackLocationPermissions()`); companion activity/tests updated. No behavior change; `checkAppCopyParity` and the rest of the suite stay green.

## Review Triage Log

Self-review pass (no reviewer subagents at depth 1; `workflow.review=none`, `lenses_ran: []`): read the story/epic, E01/E02 location and FGS hooks, S1/S2 plans, current ride/platform/service code and existing audits before writing; risk kept `high` (own GNSS, permissions, FGS type, invariants INV-13/14/15). Findings after the final diff and command runs: high 0, medium 4, low 2, false 1, maybe-false 0.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| First draft added `RuntimePermissions.forOwnLocation()` to the mirrored `PlatformContract.kt`, changing the forbidden `:primary` module. | medium | patch | Reverted both PlatformContract copies to main and moved the helper to companion-only `CompanionOnboarding.kt` (`fallbackLocationPermissions()`); `CompanionActivity`/tests updated; parity check + full suite rerun green. |
| New FGS type helper introduced 3 `InlinedApi` lint warnings on minSdk 26 (`ServiceInfo` type constants). | medium | patch | Moved the constants behind the API 29 guard, added the explicit `InlinedApi` suppression on that guarded helper, and removed the service's use of `ServiceInfo`; reran `lint` — companion 0 issues, primary 1 pre-existing `UseKtx`. |
| Fallback-only service could not start with `connectedDevice` + `location` if `BLUETOOTH_CONNECT` is denied while location is granted. | medium | patch | `companionForegroundServiceTypes(..., connectedDeviceAvailable)` now drops connectedDevice when BLE connect is unavailable, keeping the legal location-only type; `CompanionForegroundTypesTest` asserts both the normal and location-only mapping. Emulator with permissions granted showed `0x10 → 0x18 → 0x10`. |
| Manifest-audit tests pinned the old permission set and `connectedDevice` type, so the S3 manifest change initially failed them. | medium | patch | Updated only the exact-set expectations in `EnergyEnvelopeManifestTest`, `MapSourceAuditTest` and `NetworkSourceAuditTest` for fine+coarse location and `FOREGROUND_SERVICE_LOCATION`; full `test assembleDebug lint check` green with 1188 tests. |
| Debug manifest still carried its E02-only `ACCESS_COARSE_LOCATION` after main gained the location pair; `companion/lint.xml` comment still described the old maxSdk 30. | low | patch | Removed the duplicate debug declaration and updated the lint comment; no permission-set change in the merged manifest. |
| Return caption could survive `ride_control(end)`. | low | patch | `RideSession.onRideEnded` now clears `awaitingPrimaryReturn`/`positionUpdated`; tests still green. |
| The demo map at zoom 17 looks like a plain land-colour band because the public demo style has no street detail at that level; the denied/offer runs show the world map. | false | none | Same renderer/style path as the S2 evidence; not a product regression. The own puck, label, stale values and message are the S3-observable facts; G8/stand tiles remain S1/S4. |

No unresolved Open Questions: the one source conflict is resolved by the story; the permission/onboarding and FGS wiring choices are recorded as decisions above.

## Design Notes

- The own GNSS is a separate `OwnFixSource`; the primary `RidePositionTracker` stays the only writer of the ride line and rejects `ownFix`. `RideSession` substitutes the own-fix puck only while the mode is active and the shown own fix is not yet superseded; on link return the source stops but the last own-fix puck stays for the >300 m comparison until the first newer primary position replaces it. Mode off/revoke/stop resets own-fix display; mode off while link down therefore shows the last primary puck.
- `OwnFixRule.shouldRun(modeActive, linkUp, location)` is the single guard for starting/stopping the source and the service callback; permission `Granted` is required. It is pure and JVM-tested. `positionUpdated` is set only on the first accepted primary while awaiting the primary return after fallback and only when the shown point is >300 m away; it is cleared by the next fallback cycle/toggle. The camera path already uses `moveCamera` (never `animateCamera`), so the >300 m center is instant.
- The FGS wiring avoids a second service: `CompanionLinkService` stays E01-owned and reads a process guard (`CompanionRideRuntime.fallbackLocationActive`) plus the live location permission; its type function is platform-guarded (API 29+ uses connectedDevice, plus location while the fallback flag is true; if BLUETOOTH_CONNECT is denied the fallback branch keeps location only; API 26-28 passes 0). `RideGraph`/`RideActivity` only drive the guard and refresh the service; E01's service start/stop/permission logic is otherwise untouched, with one guarded exception: an E01 stop while fallback is active refreshes instead of killing the location FGS.
- Location permission is requested with the existing E01 onboarding launcher (`RequestMultiplePermissions`) and the companion-only `fallbackLocationPermissions()` helper; it does not change the onboarding required/missing list or the shared `PlatformContract.kt`, so BLE pairing is not blocked by a denied optional fallback permission. The existing E02 denied state/button reason and settings action stay the only denied UI.
- The «позиция обновлена» caption is drawn inside the E03 map slot (no new band, no controls) and is exposed with a test tag for the emulator dump; E02's rail label «GPS телефона на руле» remains the own-fix caption.

## Verification

**Commands and results (2026-12-26, final tree):**
- `.\gradlew.bat test assembleDebug lint check --console=plain` — BUILD SUCCESSFUL (2m25s). Test XML totals: `:protocol` 85, `:primary` 322, `:companion` 781; 0 failures, 0 errors, 0 skipped (1188 total). Companion lint 0 issues; primary lint 1 pre-existing `UseKtx` warning. `check` includes `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`. `assembleDebug` emits the default arm64-v8a/armeabi-v7a/universal APKs and `companion-debug.apk`.
- New companion suites: `OwnFixTest` 3, `MinimalFallbackRideTest` 8, `OwnFixSourceAuditTest` 5, `CompanionForegroundTypesTest` 1; updated manifest audit expectations. Companion went from 764 to 781 tests.
- `.\gradlew.bat :companion:assembleDebug "-Pvelo.mapAbi=x86_64" --console=plain` — BUILD SUCCESSFUL; final debug APK installed on `emulator-5556`.
- Emulator (Pixel_9 AVD, Android 17/API 37, 1080×2424, density 420, x86_64): `CompanionActivity` then `RideActivity --ez demo_stream true --ez no_link true`; `adb -s emulator-5556 emu geo fix 27.5590 53.9006` loop; granted BLE/location/notification permissions. Offer: enabled fallback button `[600,216][1038,342]`, label «GPS телефона на руле», FGS `types=0x10`. Tap: own puck/label, stale metrics, FGS `types=0x18`. `--ez demo_fallback true`: after link return >300 m, `map-position-updated` «позиция обновлена», active-mode row «Минимальный режим · GPS телефона на руле», stale metrics, FGS `types=0x10`. Revoked fine+coarse: disabled click target `enabled=false` `[600,226][1038,352]`, «Нет доступа: GPS телефона на руле» / «нет разрешения на геолокацию» / «Настройки», no own puck, FGS `types=0x10`.
- Journal excerpt: event vocabulary 412 `position_draw`, 0 `ownFix`/`own_fix` lines; accepted primary draws carry `sampleAt`/`drawAt`/`latencyMs` only. Evidence: `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s03/` (`summary.md`, screenshots, XML dumps, FGS dumps, journal excerpt).
- `uv run "_bmad/method/scripts/tickets.py" --project-root "C:\DIY\cycling-companion" trace epic-e03-map-and-position` — `clean: true`; `plan_coverage` for 3.1/3.2/3.3 has no `missing_ids`/`missing_context`; story/epic/tickets status unchanged.
- Not claimed (open HITL): G9 two-phone stand, >300 m visual hardware evidence, AS-6 hardware fps/power, OKR-2 on the air/stand, G10/OKR-3, F-2, real-phone acceptance; F-1 and Q-5 stay with the product owner.

**Manual checks:** full diff reviewed against E01/E02/protocol boundaries; no ownFix→metrics/line/journal path; mode never toggled by link; evidence folder only holds S3 artifacts (S1/S2 untouched); working tree clean before PR.
