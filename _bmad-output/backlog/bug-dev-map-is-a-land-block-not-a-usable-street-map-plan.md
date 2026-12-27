---
title: 'Dev map is a land block, not a usable street map'
type: bugfix
ticket: '5'
created: '2026-12-27'
status: in-review
baseline_revision: '0201e400d4bc1eeb4012d96a24db8b5528e0cbd7'
route: full
route_source: pinned
risk: high
review: none
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md
  - companion/src/main/kotlin/com/velocompanion/companion/map/MapStyleSource.kt
  - companion/src/test/kotlin/com/velocompanion/companion/map/MapStyleConfigTest.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** INV-16

**Problem:** At ride zoom the debug companion renders only the MapLibre demo style's country/land outlines, with no street tiles or labels, so the rider's map band is a useless land block. The dev style is hard-coded to that demo URL; production still has no chosen provider, licence, key or limits (F-1 open).

**Approach:** Change only the debug/dev source in `MapStyleSource.kt` to the public, keyless OpenFreeMap Liberty street style (`https://tiles.openfreemap.org/styles/liberty`) with attribution matching its OpenMapTiles/OpenStreetMap data. Keep the release/prod path on the keyed `BuildConfig` style URL and the explicit `NoKey` state; update the style/config/audit tests and README to match. Owner decision 2026-12-27 changes the dev source to OpenFreeMap Liberty; production/F-1 stays open.

## Boundaries & Constraints

**Always:** INV-16 (no map tiles or map requests in `:protocol`; `primary` never fetches, proxies or relays map data); keep `MapAvailability` (`Ready`/`NoNetwork`/`NoKey`/`QuotaExceeded`/`NoTile`), no-map copy, 200 MB cache, at most 2 requests, Cache-Control/429 handling, `prefetchesTiles=false`, the 30 % band, tone/attribution/contrast, and the absence of map data in `:protocol`; dev is keyless and prod still requires its keyed URL from `local.properties`/env through `BuildConfig`; no key or provider URL in source, resources or git.

**Never:** invent or choose a production provider, licence, key or limits; put a key or keyed URL in the repository; edit E03 story/epic/plan or any other E01/E02/E04/E05/E06 artifact (E03-REQ-08's old wording stays as written); touch `:protocol`/SCHEMA-v2, versions, `VeloBuild.kt`, releases, `stand-checks.md`, pairing or any other backlog bug; rewrite the map layer, cache, availability or network code; add a provider SDK, permission or telemetry; merge the PR or push `main`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| INV-16 | map on dev | debug build, map loaded | request goes only to the companion's own HTTP; `:protocol`/`primary` unchanged; no map/tile/network payload on the wire | existing map audit and `:protocol` purity checks stay green |
| BUG-01 | dev style selection | `MapStyleConfig.forBuild(isDebug = true, ...)` | URL is `https://tiles.openfreemap.org/styles/liberty`, `requiresKey = false`, `missingKey = false`, attribution names OpenFreeMap/OpenMapTiles/OpenStreetMap, cache limit 200 MB | no `NoKey` for a valid dev config |
| BUG-02 | keyless dev source | production sources and resources scanned | no key/token literal, no `?key=` URL, no old demo URL; audit assertions stay strict | audit failure if a key appears |
| BUG-03 | prod path unchanged | `forBuild(isDebug = false, prodStyleUrl, prodAttribution)`; blank URL | keyed URL and attribution pass through; `requiresKey = true`; blank URL is `NoKey` via `MapAvailabilityRule` | empty URL never falls back to the dev style |
| BUG-04 | existing map contracts | existing map/config/audit/UI tests | availability, cache, HTTP limits, band, tone, contrast and no-map states behave as before | any regression fails the JVM suite |
| BUG-05 | visible attribution | map band rendered in dev | reserved attribution corner shows the dev attribution without covering puck/tone/band geometry | full attribution text may ellipsize inside the fixed 96×14 dp zone (E02 contract); the zone remains visible |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/map/MapStyleSource.kt` — `MapStyleConfig` owns `DEMO_STYLE_URL`/`DEMO_ATTRIBUTION` and `dev()`; `prod()` defaults blank attribution to `DEMO_ATTRIBUTION` (must stay a neutral `© MapLibre` fallback, not the dev provider's attribution). Rename the dev constants to `DEV_*`, set the Liberty URL/attribution and update comments/docs; leave `forBuild`, `requiresKey`, `missingKey`, cache limit and prod selection intact.
- `companion/src/test/kotlin/com/velocompanion/companion/map/MapStyleConfigTest.kt` — dev URL/attribution assertions (lines 20–29), build-type selection (62–74); update to the new constants and add keyless/prod-fallback checks.
- `companion/src/test/kotlin/com/velocompanion/companion/map/MapSourceAuditTest.kt` — line 136 still asserts the demo URL; replace it with the Liberty URL + attribution check and assert the old demo URL/keyless demotiles are gone, without loosening any key/token assertion.
- `README.md` — “Карта (dev и prod)” section (line 79) describes the dev demo style as countries only; update it to OpenFreeMap Liberty, its attribution and the still-open F-1.
- `companion/src/main/kotlin/com/velocompanion/companion/map/MapRuntime.kt`, `MapScreen.kt`, `MapTileHttp.kt`, `TileCache.kt`, `MapAvailability.kt` — read-only; no change expected (existing tests prove cache/availability/HTTP/attribution-plumbing behavior).
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt` (lines 241–269) and `ui/RideActivity.kt` (lines 153–158, 210) — read-only; attribution text comes from `MapStyleSource.attribution` and renders in the fixed 96×14 dp corner. `companion/build.gradle.kts` comment (line 19) is left untouched by scope; its `MAP_STYLE_URL`/`MAP_ATTRIBUTION` flow is unchanged.
- `companion/src/test/kotlin/com/velocompanion/companion/map/MapAvailabilityTest.kt`, `TileCacheTest.kt`, `MapTileHttpTest.kt`, `MapFramePolicyTest.kt`, `ride/MapStyleTest.kt`, `ui/theme/ThemeContrastTest.kt`, `ride/BandLayoutTest.kt` — existing coverage to keep green.
- Verified against the live source on 2026-12-27: `https://tiles.openfreemap.org/styles/liberty` returns style v8 with vector `openmaptiles` source (`https://tiles.openfreemap.org/planet`, TileJSON attribution “OpenFreeMap © OpenMapTiles Data from OpenStreetMap”), raster `ne2_shaded` source, `sprite` and `glyphs` under `https://tiles.openfreemap.org`, and street/label layers at zoom 17; no key or registration.

## Tasks & Acceptance

**Execution:**
- [x] `companion/src/main/kotlin/com/velocompanion/companion/map/MapStyleSource.kt` — switch the dev constants/functions/comments to OpenFreeMap Liberty and keep a neutral prod attribution fallback — fixes the dev map source only.
- [x] `companion/src/test/kotlin/com/velocompanion/companion/map/MapStyleConfigTest.kt` — assert the Liberty URL, dev attribution and keyless dev; keep prod keyed/`NoKey` cases — locks the owner decision and prod contract.
- [x] `companion/src/test/kotlin/com/velocompanion/companion/map/MapSourceAuditTest.kt` — update the dev-style URL audit and retain all key/secret scans — guards against the old demo style returning or a key entering sources.
- [x] `README.md` — document OpenFreeMap Liberty, attribution and open F-1 — keeps the dev/prod limitation truthful.
- [x] `_bmad-output/backlog/evidence/2026-12-27-dev-map-liberty/` — record live style inspection (sources/glyphs/sprite/attribution), test/build/lint/check results and any emulator/phone screenshots — evidence for the bug.
- [x] Run focused style tests, then `.\gradlew.bat test`, `assembleDebug`, `lint`, `check`; attempt an emulator/companion map check and record honestly if unavailable — verification.
- [x] Commit, push the branch, open a PR to `main` with plan/evidence/owner decision/open F-1 — delivery; leave the plan `in-review`, never merge.

**Acceptance Criteria:**
- BUG-01: WHEN the debug build selects its map style, the companion shall use `https://tiles.openfreemap.org/styles/liberty`, require no key, and expose attribution naming OpenFreeMap, OpenMapTiles and OpenStreetMap contributors.
- BUG-02: WHEN production sources and resources are scanned, the dev style shall be keyless and no key, token or keyed URL shall be present.
- BUG-03: WHEN the release/prod build has a configured style URL and attribution, the companion shall use exactly them; WHEN the URL is blank, it shall report `NoKey`.
- BUG-04: WHEN the JVM map/config/audit/UI suites run, all existing availability, cache, HTTP, band, tone, contrast and no-map behaviors shall remain green.
- BUG-05: WHEN the map band renders in debug on an emulator or companion device, street-level tiles/labels and the attribution corner shall be visible; the full attribution may ellipsize within the fixed zone.
- INV-16: WHEN the map loads, no map data or request shall appear in `:protocol`, and `primary` shall not proxy map data.

## Implementation Notes

- 2026-12-27 — Started at baseline `0201e400d4bc1eeb4012d96a24db8b5528e0cbd7` on branch `fix/backlog-5-street-level-dev-map`. CHECKPOINT 1 was passed by delegated approval (headless run, no human in the loop); status went `ready-for-dev` → `in-progress` → `in-review`.
- 2026-12-27 — Diagnosis confirmed: `MapStyleConfig.dev()` hard-coded `https://demotiles.maplibre.org/style.json` with `© MapLibre` (the country/land demo style). `forBuild` already selected dev only for `BuildConfig.DEBUG`; prod URL/attribution came from `BuildConfig`; blank prod URL was already `NoKey`.
- 2026-12-27 — Owner decision 2026-12-27: dev uses the public keyless OpenFreeMap Liberty style; prod stays on the keyed style URL from `local.properties`/env → `BuildConfig`; F-1 (prod provider/licence/key/limits) remains open. E03-REQ-08's old wording was deliberately not edited (E03 artifacts are out of scope); this plan and the PR record the superseding decision.
- 2026-12-27 — Live style check: `https://tiles.openfreemap.org/styles/liberty` returns style v8 with vector `openmaptiles` (`https://tiles.openfreemap.org/planet`), raster `ne2_shaded`, glyphs `https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf`, sprite `https://tiles.openfreemap.org/sprites/ofm_f384/ofm`, 111 layers including `highway-name-*` and 25 symbol layers; no key or registration. TileJSON attribution: “OpenFreeMap © OpenMapTiles Data from OpenStreetMap”. See `_bmad-output/backlog/evidence/2026-12-27-dev-map-liberty/style-source-inspection.txt`.
- 2026-12-27 — Implemented only the style seam: `DEV_STYLE_URL` = Liberty URL, `DEV_ATTRIBUTION` = `© OpenFreeMap © OpenMapTiles © OpenStreetMap contributors`, production fallback extracted as `PROD_FALLBACK_ATTRIBUTION` = `© MapLibre` (same behaviour as before); tests and audit updated, README updated. No map/cache/HTTP/availability/UI/`:protocol` code changed.
- 2026-12-27 — Verification: focused `MapStyleConfigTest` 6 + `MapSourceAuditTest` 6 pass; `test` protocol 85, primary 322, companion 782 = 1189 tests, 0 failures/errors/skipped; `assembleDebug` PASS (default arm64-v8a/armeabi-v7a + universal; an x86_64 build was used only for the emulator check); `lint` PASS (companion 0 issues, primary 0 errors + 1 pre-existing `UseKtx` warning); `check` PASS including `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`. `tickets.py trace` reports the backlog clean with plan coverage for ref 5 and no missing IDs/context.
- 2026-12-27 — Emulator (Pixel_9, Android 17/API 37, x86_64, SwiftShader): installing `companion-x86_64-debug.apk` and opening `RideActivity` with `demo_stream`+`demo_position` shows street-level vector geometry, puck, ride line and the OpenFreeMap attribution at Minsk zoom 17; in this emulator run street labels/POI icons were not visibly drawn while glyphs were cached, whereas the same style drew them on the real phone (environment-specific renderer difference, not a style/source regression). Airplane mode on the emulator shows «Нет карты» + «Тетеринг на основном телефоне» with the attribution still visible. A long demo run also hit a pre-existing debug-only `DebugStationaryPrimary` crash (`seq is outside a byte: 256`, `DebugRideInitializer.kt:682`), unrelated to this change and not fixed here; excerpt in evidence.
- 2026-12-27 — Real companion (Xiaomi 2201117TG, Android 13/API 33, not in a live BLE link, primary not connected): installed the default universal debug APK with `adb install -r` over the existing 0.7.1 debug build (data/pairing preserved), ran the same demo ride and got street-level vector tiles with street names and POI icons, puck/line, and the OpenFreeMap attribution corner at ride zoom; cache filled (24 files / 1.9 MB including Noto Sans glyphs and z14 tiles). Phone returned to `CompanionActivity`, screen off. Two-phone stand and a release/`NoKey` device run were not possible (no primary; release not built); `NoKey` is proven by the JVM config/availability tests.
- 2026-12-27 — Attribution note: the full chosen text is in the reserved E02 96×14 dp corner and in semantics/README, but visually truncates with ellipsis (real phone shows `© OpenFreeM…`). Widening the corner would change E02 geometry and is out of scope; recorded as a limitation for the owner.
- 2026-12-27 — Review: inline self-review under `workflow.review=none` (delegation depth 1 disallows reviewer subagents). Checked the full diff since baseline against the plan and evidence: dev source only, prod/`NoKey` unchanged, no key/provider URL in sources/resources, no `:protocol`/SCHEMA/version/E03/E02/E01/E04/E05/E06 edits, cache/HTTP/availability tests green, owner decision recorded. No open code findings; residual items are F-1, two-phone stand, attribution truncation and the emulator renderer/helper notes above.

## Plan Change Log

## Review Triage Log

Inline self-review on 2026-12-27 with `workflow.review=none` (no review subagents at delegation depth 1). Scope: full diff since `0201e400d4bc1eeb4012d96a24db8b5528e0cbd7`, plan, evidence and the real-companion screenshot. Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. No patch or deferral; residual limitations are listed in Implementation Notes.

## Design Notes

- Minimal change is at the style seam only: `MapStyleSource` already supplies URL/attribution/key requirement/cache limit; MapLibre, HTTP, cache and availability need no edits.
- Keep the dev provider out of prod's fallback: `prod(styleUrl, attribution = null)` keeps the neutral `© MapLibre` renderer attribution until F-1 names a production provider; dev gets `© OpenFreeMap © OpenMapTiles © OpenStreetMap contributors`.
- The attribution corner is a fixed E02 96×14 dp zone, 11sp/14sp, single line with ellipsis; the longest correct attribution will truncate visually. Changing that zone would break E02/E03 layout contracts and is out of scope for this bug; full attribution and sources are recorded in the README/evidence for review.

## Verification

**Commands:**
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.map.MapStyleConfigTest" --tests "com.velocompanion.companion.map.MapSourceAuditTest"` — PASS; MapStyleConfigTest 6 tests, MapSourceAuditTest 6 tests, 0 failures/errors/skipped.
- `.\gradlew.bat test` — PASS; protocol 85, primary 322, companion 782 = 1189 tests, 0 failures/errors/skipped.
- `.\gradlew.bat assembleDebug` — PASS; default debug split/universal APKs built. A temporary `-Pvelo.mapAbi=x86_64` debug build was used only for the emulator check.
- `.\gradlew.bat lint` — PASS; companion 0 issues, primary 0 errors + 1 pre-existing `UseKtx` warning.
- `.\gradlew.bat check` — PASS including `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`.

**Manual checks:**
- Live Liberty style inspection recorded in `_bmad-output/backlog/evidence/2026-12-27-dev-map-liberty/style-source-inspection.txt` (sources, glyphs, sprite, attribution, street/name layers).
- Emulator (Pixel_9, Android 17/API 37, x86_64): street-level geometry, puck/line and attribution rendered at Minsk zoom 17; street labels/POI icons were not visibly drawn under the emulator's SwiftShader run (same style/glyph cache; labels present on the real companion). No-map state verified in airplane mode with «Нет карты» + «Тетеринг на основном телефоне» and attribution still visible; radios restored. Evidence: `emulator-map-liberty-light.png`, `emulator-map-liberty-2.png`, `emulator-map-liberty-no-map.png/.xml`.
- Real companion (Xiaomi 2201117TG, Android 13/API 33): universal debug APK installed with `-r` (data/pairing preserved; no live BLE link; primary not connected); `phone-map-liberty.png/.xml` and `phone-map-liberty-band.png` show street labels, POI icons, puck/line and the OpenFreeMap attribution corner at ride zoom; map cache filled (24 files / 1.9 MB). Phone restored to `CompanionActivity`, screen off.
- Two-phone stand, release/`NoKey` device run and any AS-6/G8/G9/OKR measurement were not run (no primary connected; release not built); `NoKey` remains covered by the JVM config/availability tests. F-1 (prod provider/licence/key/limits) stays open.
