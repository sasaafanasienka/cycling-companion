---
title: 'Map band renders the map from the companion''s own network'
type: feature
ticket: '1'
created: '2026-12-26'
status: in-review
baseline_revision: 'd77441f8cb39325b3468bd2ac7f9d1ac2ce812c9'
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
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - AGENTS.md
  - companion/src/main/AndroidManifest.xml
  - companion/build.gradle.kts
  - gradle/libs.versions.toml
  - build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/MapStyle.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt
  - companion/src/main/kotlin/com/velocompanion/companion/network/NetworkState.kt
  - companion/src/main/kotlin/com/velocompanion/companion/network/NetworkProbe.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt
  - companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt
  - companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/MapBandStateTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/network/NetworkProbeTest.kt
  - protocol/SCHEMA-v2.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E03-REQ-01, E03-REQ-02, E03-REQ-03, E03-REQ-04, E03-REQ-05, E03-REQ-06, E03-REQ-07, E03-REQ-08, E03-REQ-09, E03-REQ-10, E03-REQ-11, E03-REQ-12, E03-REQ-13, E03-REQ-14, E03-REQ-15, E03-REQ-16, E03-REQ-17, E03-REQ-18, E03-REQ-19, E03-REQ-20, E03-REQ-21, E03-REQ-22, E03-REQ-23, E03-REQ-24, E03-REQ-25, E03-REQ-26, E03-REQ-27, E03-REQ-28, E03-REQ-29, E03-REQ-30, E03-REQ-31, E03-REQ-32, E03-REQ-33, E03-REQ-34, E03-REQ-35, E03-REQ-36, E03-REQ-37, E03-REQ-38, E03-REQ-39, E03-REQ-40, E03-REQ-41, E03-REQ-42, E03-REQ-43, E03-REQ-44, E03-REQ-45, E03-REQ-46, E03-REQ-47, E03-REQ-48, E03-REQ-49, E03-REQ-50, E03-REQ-51, E03-REQ-52, E03-REQ-53, E03-REQ-54, E03-REQ-55, E03-REQ-56; INV-5, INV-16, INV-19; OKR-3

**Problem:** The map band is still E02's hatch placeholder. The companion has no MapLibre renderer, no style source/config (`MapStyleSource`/`MapStyleConfig`), no tone-applied map, attribution text, `MapAvailability` states or no-map failure path; E03 needs a real map in the fixed 30% band that fetches its own tiles/glyphs/sprites over the companion's own HTTP and degrades explicitly.

**Approach:** Add MapLibre Native 13.8.0 only to `:companion` behind a style source (`MapStyleSource` seeded by `MapStyleConfig` from dev demo URL or prod keyed URL in `BuildConfig` from `local.properties`), and implement a file LRU `TileCache` + own `HttpRequest` module provider (max 2 concurrent, `Cache-Control`, cache-only offline, 429 stops retries) feeding the renderer. `MapAvailability` is evaluated purely from E06 `NetworkSnapshot`/`TileAccess` plus key, quota and tile facts; non-Ready states and renderer init failure show E02's no-map placeholder immediately with no spinner. The map fills the existing slot, keeps E02 geometry/fade/reserved zones, disables gestures/controls, applies tone via a 240ms crossfade overlay without reflow, applies the 15/5/0 fps policy, and stays within the ABI/APK weight budget (compressed native libs, arm64-v8a + armeabi-v7a in release/default artifacts).

## Boundaries & Constraints

**Always:** INV-5 (explicit unavailable state, ride screen reachable), INV-16 (no map tiles/requests in `:protocol`, primary never proxies), INV-19 (puck/attribution zones and 30% band never covered or moved). Style URL/attribution/key requirement/cache limit come from `MapStyleSource`; dev = public MapLibre demo style without key, prod = keyed style URL from `local.properties`/env → `BuildConfig`, never committed, missing prod key = `NoKey`. Tiles/glyphs/sprites only over the companion's own HTTP; files cache with `z/x/y` keys, no database, ≤200 MB LRU; ≤2 concurrent requests; `Cache-Control` respected; offline cache-only; no region preload. `INTERNET` is install-time only; no new runtime permission. E06 `NetworkState`/`TileAccess` are consumed, not recomputed. No spinner/loading state in any unavailable state. E02's band geometry, fade (48/24dp), reserved zones, layout, settings and placeholder copy stay unchanged; tests stay green.

**Never:** No change to `:protocol`, `SCHEMA-v2.md`, frame types/lengths/versions, `:primary`, versions/`VeloBuild.kt`, tags/releases, `stand-checks.md`, closed E01/E02/E04/E05/E06 story/plan/epic/evidence, journal v1 lines/golden lines, tickets.toml or statuses; no telemetry/analytics/crash reporting/secrets/key in git; no WebView; no non-public APIs/reflection; no primary proxy; no secondary no-internet rail icon (Q-5 current UX contract is one `map-no-tiles` state); GPU/power/15 fps-on-hardware G8/G9/AS-6/OKR-2/G10/F-2 claims (S4/S5/S6, HITL). No new retry loop after quota; no region preload; no map data outside `:companion`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E03-REQ-01..24 | Renderer installed; dev/prod style; dark/light tone; card resident; high contrast; missing prod key | Map fills the fixed 30% band; fade 48dp/24dp, zones intact; style URL from source; tone applied independently of theme, crossfade 240ms, no band/card reflow; attribution visible ≥4.5:1 both tones; gestures/controls off; map only in companion; three modules; prod missing key = `NoKey` | No crash; renderer init failure falls to no-map; E02 layout untouched |
| E03-REQ-25..34 | E06 states `Unknown/Off/Up/NoUpstream/Dropped`; tile access | Own HTTP only; Ready only when Up/tile access available; other states = `NoNetwork` immediately with «Нет карты» / «Тетеринг на основном телефоне»; last frame/cache kept; Up resumes loading with no rider action | No protocol map data; no primary proxy; no timeout wait |
| E03-REQ-35..43 | HTTP 429 quota; no tile/cache; cache > limit; concurrent fetch; Cache-Control; offline | `QuotaExceeded` = no-map and no further requests; no tile/cache = `NoTile`; 200 MB LRU z/x/y files (no DB) evicts oldest; ≤2 in flight; no-store not stored/max-age respected; offline serves cache only; no region preload | Cache misses/failures degrade via explicit availability, never a crash |
| E03-REQ-44..48 | Manifest/source scan; unavailable states; renderer failure; map implementation | Only `INTERNET` added, no runtime permission; no spinner while NoNetwork/NoKey/QuotaExceeded/NoTile; renderer init failure = no-map, ride screen stays reachable; no WebView | Failure caught and routed to placeholder |
| E03-REQ-49..56 | Motion, stationary, screen off; raster style URL; APK build | Frame policy 15 fps moving / ≤5 fps stationary / stopped screen-off; raster style URL accepted through the same source/cache/availability; APK growth ≤6 MB per ABI; native map libs only arm64-v8a/armeabi-v7a; `apkanalyzer` records summary/files | Oversize/extra ABI fixed by split/packaging, not by removing map |
| INV-5 | Any unavailable state | Explicit no-map placeholder, ride screen reachable | No blocking dialog |
| INV-16 | Protocol/primary scan | No map/tile/network payload in `:protocol`; primary has no tile HTTP/proxy | Build/test scan fails on regression |
| INV-19 | Card/resident over map | Band stays 30%, puck/attribution reserved zones remain | Card overlap clamp unchanged (E02) |

</frozen-after-approval>

## Code Map

- `gradle/libs.versions.toml` — pin `maplibre = "13.8.0"` and `maplibre-android = org.maplibre.gl:android-sdk`.
- `companion/build.gradle.kts` — MapLibre dependency; `buildFeatures.buildConfig = true`; `BuildConfig.MAP_STYLE_URL`/`MAP_ATTRIBUTION` from `local.properties` (`velocompanion.mapStyleUrl`, `velocompanion.mapAttribution`) or env (`VELOCOMPANION_MAP_STYLE_URL`, `VELOCOMPANION_MAP_ATTRIBUTION`), never literals in git; ABI filters `arm64-v8a`, `armeabi-v7a`; ABI splits with universal APK staying `companion-debug.apk` for `scripts/release.ps1`; `packaging.jniLibs.useLegacyPackaging = true` so compressed per-ABI libs meet ≤6 MB; optional `-Pvelo.mapAbi=x86_64` debug-only extra ABI for the x86_64 emulator evidence build.
- `companion/src/main/AndroidManifest.xml` — add `INTERNET` (comment update); no other permission.
- `companion/src/main/kotlin/com/velocompanion/companion/map/MapStyleSource.kt` (new) — `MapStyleSource`, `MapStyleConfig`; dev demo URL `https://demotiles.maplibre.org/style.json`, attribution `© MapLibre`; prod requires key.
- `companion/.../map/MapAvailability.kt` (new) — `MapAvailability` (Ready/NoNetwork/NoKey/QuotaExceeded/NoTile), `MapAvailabilityFacts`, `MapAvailabilityRule` consuming `NetworkSnapshot.tileAccess`.
- `companion/.../map/TileCache.kt` (new) — pure Kotlin file LRU ≤200 MB, `z/x/y` tile keys, glyph/sprite keys, metadata/expiry header, no DB.
- `companion/.../map/MapTileHttp.kt` (new) — `HttpCachePolicy` (Cache-Control/Expires/no-store/304), `MapTileHttpRequest`/`MapTileHttpClient` implementing MapLibre `HttpRequest` over `HttpURLConnection`, fixed 2-thread executor/semaphore, cache-first/offline-cache-only, 429 quota signal and permanent stop.
- `companion/.../map/MapFramePolicy.kt` (new) — pure 15/5/0 fps policy + `MapView` application.
- `companion/.../map/MapRuntime.kt` (new) — process-wide cache/HTTP config, MapLibre `ModuleProvider` install, `MapLibre.getInstance`, ambient cache cap 200 MB, quota/tile callbacks.
- `companion/.../map/MapScreen.kt` (new) — Compose `AndroidView(MapView)` lifecycle owner (`onCreate/Start/Resume/Pause/Stop/Destroy`), style load from source, gestures/compass/logo/built-in attribution off, `prefetchesTiles=false`, tone/fps effects, renderer-failure callback.
- `companion/.../ride/ui/MapBandSlot.kt` — optional `mapContent` slot and `attribution` text in the reserved corner (11sp/14sp `navAttribution`, contrast-safe color, high contrast `MAP_LABEL`); keep placeholder/fade/zones/geometry; tone crossfade overlay only, no map recreation.
- `companion/.../ride/ui/RideScreen.kt` — pass `mapContent`/`mapAttribution` through unchanged layout.
- `companion/.../ui/RideActivity.kt` — collect `CompanionRideRuntime.network.snapshot`, build `MapStyleSource` from `BuildConfig`, compute availability, show `MapScreen` only when Ready and not failed; callbacks for quota/tile/renderer failure; ride screen stays reachable.
- Tests (new): `companion/src/test/.../map/MapStyleConfigTest.kt`, `MapAvailabilityTest.kt`, `TileCacheTest.kt`, `MapTileHttpTest.kt` (localhost `HttpServer`), `MapFramePolicyTest.kt`, `MapSourceAuditTest.kt`.
- Do not change: `:protocol`, `SCHEMA-v2.md`, `:primary`, `MapBandState`/`MapBandContent` fields and E02 geometry/tests, network state machine/journal, `MapStyle`/`MapStyles` tokens, versions, `VeloBuild.kt`, closed artifacts.

## Tasks & Acceptance

**Execution:**
- [x] Pin MapLibre 13.8.0 in catalog and companion build: dependency, BuildConfig prod style URL/attribution, INTERNET manifest, ABI filters/splits/legacy packaging, optional emulator ABI property.
- [x] Implement `MapStyleSource`/`MapStyleConfig` and `MapAvailability` rule from E06 tile access; JVM tests.
- [x] Implement file-LRU `TileCache`, `HttpCachePolicy` and own `HttpRequest` (≤2 concurrent, Cache-Control, offline cache-only, 429 quota stop); JVM tests including localhost server.
- [x] Implement `MapFramePolicy` (15/5/0) and tests.
- [x] Implement `MapRuntime`/`MapScreen` MapLibre host with lifecycle, style load, gestures/controls off, tone and fps effects; wire `MapBandSlot`/`RideScreen`/`RideActivity` with attribution, placeholder fallback and failure handling.
- [x] Source-audit tests: MapLibre only in companion, no WebView, no prod key in source/res, INTERNET only, no new runtime permissions, no map payload in `:protocol`/primary, cache no DB.
- [x] Verify: JVM tests, `assembleDebug`, `lint`, `check`; release/split APK size and ABIs with `apkanalyzer` (install cmdline-tools if missing); emulator evidence (Pixel_9 x86_64 debug build with `-Pvelo.mapAbi=x86_64`, dev style, dark/light tone switch, attribution, airplane-mode no-map and recovery).
- [x] Evidence folder, plan ticks/notes, status `in-review`, branch commit/push and PR.

**Acceptance Criteria:**
- E03-REQ-01..03, 23, 24: WHILE the ride layout is shown, the map renders inside the fixed 30% band; fade 48dp (24dp high contrast), puck/attribution zones, and no handle/border/shadow/radius are unchanged.
- E03-REQ-04..11: MapLibre Native renders the URL from `MapStyleSource`; `MapStyleConfig` selects dev demo style or prod keyed URL; source carries URL/attribution/key requirement/cache limit; prod without key shows `NoKey`; no key is stored in source/resources/git.
- E03-REQ-12..15, 16, 17: tone is applied independently of system theme, crossfades over 240ms without band/card reflow; attribution is always shown in the reserved corner at ≥4.5:1 in both tones.
- E03-REQ-18..22: gestures disabled, no zoom/compass/my-location controls, renderer only in `:companion`, three modules kept, map view lifecycle owned by the map screen.
- E03-REQ-25..34, 42, 43: companion's own HTTP fetches tiles/glyphs/sprites; no map payload in `:protocol`/primary proxy; `MapAvailability` consumes E06 `NetworkState`/`TileAccess`; non-Up shows `NoNetwork` immediately with «Нет карты»/«Тетеринг на основном телефоне», preserves last frame/cache, resumes on Up without action; Ready only when available; no preload.
- E03-REQ-35..41: quota → `QuotaExceeded` no-map and no retries; no tile/cache → `NoTile`; 200 MB LRU file cache with z/x/y keys, no DB; ≤2 concurrent requests; Cache-Control respected; offline cache-only.
- E03-REQ-44..48: INTERNET declared with no new runtime permission; no spinner while unavailable; renderer init failure shows no-map with ride screen reachable; no WebView.
- E03-REQ-49..53: frame policy targets 15 fps moving, ≤5 fps stationary, stopped screen-off; raster style URL flows through the same source, cache and availability states.
- E03-REQ-54..56: `apkanalyzer` shows ≤6 MB growth per ABI and native map libraries only for arm64-v8a/armeabi-v7a.
- Open/HITL (not claimed): AS-6 hardware fps/power, G8/G9 two-phone runs, OKR-2/G10/F-2 and real-phone acceptance; F-1 provider and Q-5 stay product-owner open.

## Implementation Notes

- 2026-12-26 — Headless delegated build at depth 1: no human checkpoint and no reviewer subagent (`workflow.route=full`, `workflow.review=none`; plan approved by the delegation prompt). Branch `feat/e03-s01-map-band-renderer-and-network`, baseline `d77441f8cb39325b3468bd2ac7f9d1ac2ce812c9`. Only E03 s01 production/test/evidence/plan files, catalog, companion build, companion manifest, README, and verification metadata changed; no `:protocol`, `SCHEMA-v2.md`, `:primary`, versions/`VeloBuild.kt`, `stand-checks.md`, closed E01/E02/E04/E05/E06 story/plan/epic/evidence, `tickets.toml` or ticket status changed.
- Renderer artifact: pinned `maplibre = "13.8.0"`, dependency `org.maplibre.gl:android-sdk-opengl` (OpenGL ES flavor of MapLibre Native 13.8.0), only in `:companion`. The default `android-sdk` 13.8.0 is Vulkan-only in this release and crashed on the Pixel_9 AVD with `vk::createInstanceUnique: ErrorInitializationFailed`; Vulkan-only would also exclude old reference phones without a working Vulkan driver. The multi-backend `android-sdk-vulkan-opengl` is 33.8 MB and would break the weight budget; the OpenGL flavor is the lighter 15.9 MB. `RenderingEngine.Type.OPENGL` is passed explicitly to `MapLibre.getInstance`.
- Style seam: `map/MapStyleSource.kt` has `MapStyleSource(styleUrl, attribution, requiresKey, cacheLimitMb)` and `MapStyleConfig` (dev = public demo style, prod = keyed URL/attribution from `BuildConfig`). `companion/build.gradle.kts` reads `velocompanion.mapStyleUrl`/`velocompanion.mapAttribution` from `local.properties` or `VELOCOMPANION_MAP_STYLE_URL`/`VELOCOMPANION_MAP_ATTRIBUTION`; blank prod URL is a valid `NoKey`, dev ignores prod fields. No key or provider URL literal lives in `src/main`; README documents the dev demo-style limitation and prod properties (F-1 remains open).
- Build/ABI: default and release `ndk.abiFilters` are `arm64-v8a`, `armeabi-v7a`; ABI splits are enabled with a universal APK (`splits.abi.isUniversalApk = true`) and `packaging.jniLibs.useLegacyPackaging = true` compresses the native libs inside the APK. AGP 9 names the universal debug artifact `companion-universal-debug.apk`, so a small `copyUniversalDebugApk` task copies it to the established `companion-debug.apk` name used by `scripts/release.ps1` (release script untouched). `-Pvelo.mapAbi=x86_64` adds x86_64 to debug only for the local x86_64 emulator evidence; default/release artifacts contain only the two arm ABIs. `lint { disable += "ChromeOsAbiSupport" }` is intentional for that policy. `gradle/verification-metadata.xml` gained the MapLibre artifacts (SHA-256, written with `--write-verification-metadata sha256`).
- Cache/HTTP: `TileCache` is a file LRU (default 200 MB) with `tiles/z/x/y` (`z/x/y` path segments), glyph/sprite keys, ETag/Cache-Control/expiry in the same file, temp-file + atomic move, LRU by mtime, no DB. `MapTileHttpClient` is installed through `ModuleProvider.createHttpRequest()`, uses `HttpURLConnection` on a fixed 2-thread pool (`HttpRequest.CONNECTION_ERROR`/`TEMPORARY_ERROR` handling), serves fresh cache hits without network, revalidates stale entries with `If-None-Match`/`If-Modified-Since` and converts 304 to a 200 cache response, respects `Cache-Control: no-store`/`max-age`/`no-cache` and `Expires`, serves cache-only while E06 tile access is unavailable, and latches HTTP 429 as quota (quota callback, later requests never open a socket). `MapLibreMapOptions.setPrefetchesTiles(false)` disables tile prefetch; `OfflineManager.setMaximumAmbientCacheSize(200 MB)` bounds MapLibre's internal ambient cache (`mbgl-offline.db` is library-internal; the product tile/glyph cache is the file LRU).
- Availability/UI: `MapAvailability` is derived by `MapAvailabilityRule`: `NoKey` (prod source without URL) → `QuotaExceeded` (latched HTTP 429) → `NoNetwork` (`NetworkSnapshot.state != UP` or `tileAccess != AVAILABLE`; E06 state machine untouched) → `NoTile` (renderer init failed, no style URL, or map load failed with no available tile) → `Ready`. Renderer init failures are caught in `MapScreen` and reported as no-map; no renderer state is cached in `:protocol`. `MapBandSlot` gained optional `mapContent`/`showMap`/`attribution`; `MapBandState`/`MapBandContent`/`MapBandRule` and E02 geometry remain unchanged. The map fills the existing slot, keeps the 48/24dp fade and reserved puck/attribution zones, disables gestures / compass / logo / built-in attribution, and draws attribution text (`navAttribution`, 11sp/14sp) in the reserved corner on a tone-background chip (contrast ≥4.5:1 via the E02 `MapStyle` tokens). Tone changes only a 240 ms `Crossfade` tint over the map (0 ms reduce-motion), never recreates `MapView` and never moves bands/cards. `MapScreen` owns the `MapView` lifecycle (`onCreate/onStart/onResume/onPause/onStop/onDestroy` via the screen's `LifecycleOwner`); `MapFramePolicy.maxFps` is 15/5/0 and is applied with continuous refresh + `setMaximumFps`; lifecycle pause/stop stops redraws. On network return `MapScreen` re-applies the style URL so tiles resume without rider action; `MapView` stays composed under the placeholder while unavailable, preserving the last frame/cache.
- Existing-test updates (required by E03-REQ-44): `network/NetworkSourceAuditTest` and `journal/JournalExportContractTest` previously asserted that `companion` never declares `INTERNET`; both now pin the exact permission set including the install-time `INTERNET` added only for the map's own HTTP. No E06 network logic, journal line, golden line or E01/E02 behavior was changed. Lint `LogNotTimber` warnings from temporary diagnostics were removed (no production `Log` calls added).
- Evidence: `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26/` (`summary.md`, `jvm-and-apk-results.txt`, `apkanalyzer-apk-sizes.txt`, `apkanalyzer-native-libs.txt`, emulator screenshots/XMLs, `emulator-network-journal-lines.txt`).
- Open/HITL not claimed: AS-6 hardware fps/power, G8/G9 two-phone airplane/tethering runs, OKR-2 p95, G10/OKR-3 discharge, F-2 vendor-ROM spike, real-phone acceptance; F-1 provider and Q-5 no-internet icon stay product-owner open. The emulator check proves the renderer path, tone, attribution and availability/no-map/recovery on the dev style, not the hardware targets.

## Plan Change Log

- 2026-12-26 — Plan amended during implementation after checking the real MapLibre artifact: the catalog pins the `android-sdk-opengl` 13.8.0 flavor instead of `android-sdk` (Vulkan-only crash on the emulator/old devices; multi-backend too heavy). Added the `companion-debug.apk` copy task to preserve `scripts/release.ps1` after ABI splits; updated the two existing manifest-permission assertions for E03's `INTERNET`; added README's dev/prod map note and `gradle/verification-metadata.xml` entries. The frozen intent (E03-REQ-01..56, INV-5/16/19, OKR-3) is unchanged.

## Review Triage Log

Self-review pass (no reviewer subagents at delegation depth 1; `review: none`, `lenses_ran: []`): read the full diff and ran every verification command. Verdict counts after fixes: high 0, medium 2, low 1, false 0, maybe-false 0.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Default MapLibre `android-sdk` 13.8.0 is Vulkan-only and crashes the emulator render thread (`vk::createInstanceUnique: ErrorInitializationFailed`); Vulkan would also exclude old reference phones. | medium | patch | Switched to `android-sdk-opengl:13.8.0` (same pinned version, OpenGL ES), selected `RenderingEngine.Type.OPENGL`; rebuilt and the emulator rendered the dev map, both tones, attribution, no-map and recovery. |
| Existing E01/E06 manifest tests still asserted no `INTERNET`, conflicting with E03-REQ-44. | medium | patch | Updated only the two permission assertions to expect the install-time `INTERNET`; full test suite green (1139 tests). |
| Companion lint reported 4 `LogNotTimber` warnings from temporary diagnostics. | low | patch | Removed the `Log` calls/TAG; companion lint is back to 0 issues. |

## Design Notes

- `MapAvailability` is derived, not stored: NoKey (prod source without URL) → QuotaExceeded (HTTP 429 latched) → NoNetwork (E06 `tileAccess != AVAILABLE`, i.e. state != Up) → NoTile (renderer failed to start or no tile/cache available) → Ready. The five-value enum has no separate renderer-failure value; a failed renderer is reported as `NoTile` and always renders the no-map placeholder so the ride screen stays reachable.
- E02's `MapBandState`/`MapBandContent` and `MapBandRule` stay byte-identical; the renderer fills the existing slot through a new optional `mapContent` parameter. `MapBandSlot` shows the map when the caller supplies content, otherwise the existing placeholder; tone overlay is a separate `Crossfade(tone)` over the map so the `MapView` is never recreated, and attribution text reuses the reserved attribution zone.
- MapLibre HTTP is replaced at its supported `ModuleProvider.createHttpRequest()` seam: `HttpURLConnection` on a 2-thread executor, `TileCache` first, `NetworkSnapshot.tileAccess` gate for offline cache-only, Cache-Control/Expires + ETag/304 revalidation, HTTP 429 latches quota; `MapLibreMapOptions.prefetchesTiles=false` and `OfflineManager.setMaximumAmbientCacheSize(200 MB)` bound native prefetch/cache. The custom file cache is the product `TileCache` (no database); MapLibre's internal ambient cache remains library-internal and is capped.
- Prod key comes only from `local.properties`/env into `BuildConfig` (generated, untracked) or `MAP_STYLE_URL` is empty → `NoKey`; dev never requires a key. Raster fallback is a style URL through the same `MapStyleSource`, cache and availability, selected only by S4.
- Frame policy is pure (`maxFps(moving, screenOn)` = 15/5/0); applied by `MapView.setMaximumFps` + continuous refresh mode while visible, and the Compose lifecycle pauses/stops the renderer on screen off.
- ABI: default/release artifacts contain native libs only for `arm64-v8a` and `armeabi-v7a`, compressed (`useLegacyPackaging`) with ABI splits and a universal APK; x86_64 is added only to debug when `-Pvelo.mapAbi=x86_64` is passed for the local emulator evidence build. `scripts/release.ps1` keeps reading `companion-debug.apk`.

## Verification

**Commands and results (2026-12-26, final tree):**
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.map.*"` — BUILD SUCCESSFUL; 33 new map tests green.
- `.\gradlew.bat test` — BUILD SUCCESSFUL; XML counts: `:protocol` 85, `:primary` 322, `:companion` 732 tests; 0 failures, 0 errors, 0 skipped (total 1139). New `:companion`: `MapStyleConfigTest` 5, `MapAvailabilityTest` 8, `MapFramePolicyTest` 3, `TileCacheTest` 5, `MapTileHttpTest` 6, `MapSourceAuditTest` 6.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`, `.\gradlew.bat check` — BUILD SUCCESSFUL; `check` includes `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`. Companion lint 0 issues (`ChromeOsAbiSupport` disabled for the two-ABI policy); primary lint 1 pre-existing `UseKtx` warning. `assembleDebug` emits arm64-v8a / armeabi-v7a / universal APKs and copies the universal debug APK to `companion-debug.apk` for the release script.
- `.\gradlew.bat :companion:assembleRelease` — BUILD SUCCESSFUL; unsigned release universal + ABI split APKs.
- `apkanalyzer apk file-size` / `files list --raw-size --files-only` (cmdline-tools installed into the local SDK; `ApkAnalyzerCli` invoked directly because the `.bat` breaks on a space in the SDK path): baseline release `8,755,109` B; release arm64 `13,687,992` B (+4,932,883 B = +4.70 MiB ≤ 6 MiB), release armeabi-v7a `13,130,752` B (+4,375,643 B = +4.17 MiB ≤ 6 MiB); debug splits arm64 +5.29 MiB, armeabi-v7a +4.66 MiB vs baseline debug `12,253,179` B. Default/release APKs contain `libmaplibre.so` only under `lib/arm64-v8a` and `lib/armeabi-v7a` (no x86/x86_64); compressed lib sizes release 3,859,102 B / 3,302,174 B. Universal release `16,994,530` B includes both ABIs. Details: `evidence/2026-12-26/apkanalyzer-*.txt`.
- Emulator (Pixel_9 AVD, Android 17 / API 37, x86_64, port 5556, debug `-Pvelo.mapAbi=x86_64`): dev demo map rendered in the band, dark tone screenshot, settings light-tone switch, light-tone map (interface stays dark, bands/cards unchanged), card-over-map, airplane mode → «Нет карты»/«Тетеринг на основном телефоне» with attribution and no spinner while 24 cache files remained, network return → map restored without rider action (journal `up/wifi → dropped/none → no_upstream/none → up/wifi`). Evidence: `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26/` (`summary.md`, screenshots, XML dumps, journal excerpt).
- `tickets.py trace epic-e03-map-and-position` — `plan_coverage` for `3.1` has no missing ids/context; tree clean.
- Not claimed (open HITL): AS-6 hardware 15 fps / 0.45 W, G8/G9 two-phone, OKR-2, G10/OKR-3, F-2, F-1 and Q-5; the emulator and JVM checks prove the renderer/style/availability/cache/weight path only.
