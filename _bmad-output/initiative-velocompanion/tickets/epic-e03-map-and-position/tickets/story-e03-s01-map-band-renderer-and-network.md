---
tracker_id: ""
id: 1
type: story
title: "Map band renders the map from the companion's own network"
parent: "epic-e03-map-and-position"
covers: ["E03-REQ-01", "E03-REQ-02", "E03-REQ-03", "E03-REQ-04", "E03-REQ-05", "E03-REQ-06", "E03-REQ-07", "E03-REQ-08", "E03-REQ-09", "E03-REQ-10", "E03-REQ-11", "E03-REQ-12", "E03-REQ-13", "E03-REQ-14", "E03-REQ-15", "E03-REQ-16", "E03-REQ-17", "E03-REQ-18", "E03-REQ-19", "E03-REQ-20", "E03-REQ-21", "E03-REQ-22", "E03-REQ-23", "E03-REQ-24", "E03-REQ-25", "E03-REQ-26", "E03-REQ-27", "E03-REQ-28", "E03-REQ-29", "E03-REQ-30", "E03-REQ-31", "E03-REQ-32", "E03-REQ-33", "E03-REQ-34", "E03-REQ-35", "E03-REQ-36", "E03-REQ-37", "E03-REQ-38", "E03-REQ-39", "E03-REQ-40", "E03-REQ-41", "E03-REQ-42", "E03-REQ-43", "E03-REQ-44", "E03-REQ-45", "E03-REQ-46", "E03-REQ-47", "E03-REQ-48", "E03-REQ-49", "E03-REQ-50", "E03-REQ-51", "E03-REQ-52", "E03-REQ-53", "E03-REQ-54", "E03-REQ-55", "E03-REQ-56"]
okrs: ["OKR-3"]
invariants: ["INV-5", "INV-16", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/initiative-velocompanion/stand-checks.md", "AGENTS.md", "companion/src/main/AndroidManifest.xml", "companion/build.gradle.kts", "gradle/libs.versions.toml", "build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/MapStyle.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt", "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt", "companion/src/main/kotlin/com/velocompanion/companion/network/NetworkState.kt", "companion/src/main/kotlin/com/velocompanion/companion/network/NetworkProbe.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt", "companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt", "companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt", "companion/src/test/kotlin/com/velocompanion/companion/ride/MapBandStateTest.kt", "companion/src/test/kotlin/com/velocompanion/companion/network/NetworkProbeTest.kt", "protocol/SCHEMA-v2.md"]
after: ["epic-e02-ride-screen", "epic-e06-companion-internet"]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim E03-REQ-* ids, binding INV-N, and compact I/O verification. Verification level: both (jvm + emulator), plus apkanalyzer. -->

# Map band renders the map from the companion's own network

## Description

The map band stops being a placeholder: MapLibre Native renders the style from the style-source seam inside the fixed 30% band, applies the rider's tone, shows attribution, fetches tiles and glyphs over the companion's own HTTP, caches them in 200 MB, and shows an explicit no-map state through `MapAvailability` when there is no network, key, quota or tile. The story also holds the APK weight and ABI budget; the riskiest path of E03 is proven first.

## Requirements

- **E03-REQ-01 — Map in band:** WHILE the ride layout is shown, the companion shall render the map inside the fixed 30% map band. (R11, R33)
- **E03-REQ-02 — Band height:** WHEN the renderer is installed, the companion shall keep the map band at `floor(0.30 × content height)`. (R33, E02-REQ-56)
- **E03-REQ-03 — Band chrome:** The companion shall not add a drag handle, resize gesture, map expansion, border, shadow, or corner radius to the map band. (R33, E02-REQ-58)
- **E03-REQ-04 — Renderer:** The companion shall render the map with the MapLibre Native renderer. (ADR-013)
- **E03-REQ-05 — Style URL:** The companion shall load the map style from the URL supplied by the map style source. (ADR-013)
- **E03-REQ-06 — Style config:** The companion shall select the dev or prod style source through the map style config. (ADR-013)
- **E03-REQ-07 — Style fields:** The companion shall read style URL, attribution, key requirement, and cache limit from the map style source. (ADR-013)
- **E03-REQ-08 — Dev style:** The companion shall use the public MapLibre demo style URL in development builds. (F-1, ADR-013)
- **E03-REQ-09 — Prod style:** The companion shall use the keyed style URL from the build configuration in production builds. (F-1, ADR-013)
- **E03-REQ-10 — Key safe:** The companion shall not store the style key in source code, resources, or version control. (ADR-013, AGENTS.md)
- **E03-REQ-11 — NoKey:** IF the production build has no style key, THEN the companion shall show the NoKey state. (ADR-013)
- **E03-REQ-12 — Tone applied:** The companion shall apply the rider's map tone setting to the map. (R31)
- **E03-REQ-13 — Tone independence:** The companion shall apply the map tone independently of the system theme. (R31, E02-REQ-116)
- **E03-REQ-14 — Tone crossfade:** WHEN the rider changes the map tone, the companion shall crossfade the map style over 240ms. (R31, E02-REQ-117)
- **E03-REQ-15 — Tone no reflow:** WHEN the rider changes the map tone, the companion shall keep the band heights and the cards unchanged. (R31, E02-REQ-118)
- **E03-REQ-16 — Attribution:** The companion shall show the style attribution in the reserved map corner at all times. (ADR-013, E02-REQ-64)
- **E03-REQ-17 — Attribution contrast:** The companion shall render the map attribution at a contrast ratio of 4.5:1 or higher in both tones. (E02-REQ-131)
- **E03-REQ-18 — Gestures:** The companion shall disable map gestures in the ride layout. (UX, Map Band and Tone)
- **E03-REQ-19 — No controls:** The companion shall show no zoom, compass, or my-location controls on the map. (UX, Map Band and Tone)
- **E03-REQ-20 — Renderer module:** The map renderer shall exist only in the companion module. (ADR-013)
- **E03-REQ-21 — Three modules:** The build shall keep the three-module structure. (AD-1)
- **E03-REQ-22 — Map screen lifecycle:** The companion shall own the map view lifecycle in the map screen. (ADR-013)
- **E03-REQ-23 — Fade:** The companion shall keep the map band's top fade at 48dp, or 24dp in high contrast. (R33, E02-REQ-59, E02-REQ-60)
- **E03-REQ-24 — Reserved zones:** The companion shall keep the reserved puck zone and attribution corner. (E02-REQ-64, E02-REQ-65)
- **E03-REQ-25 — Own HTTP:** The companion shall fetch map tiles, glyphs, and sprites over its own HTTP connection. (R27, ADR-013)
- **E03-REQ-26 — No protocol:** The system shall not carry map tiles or map requests in `:protocol` frames. (INV-16, R27)
- **E03-REQ-27 — Primary no proxy:** The primary shall not fetch, proxy, or relay map tiles. (INV-16, R27)
- **E03-REQ-28 — E06 state:** The companion shall read the network state and tile-access verdict from E06 for map availability. (E06-REQ-13, E06-REQ-15)
- **E03-REQ-29 — No wait:** The companion shall not wait for a timeout to show the no-map state when E06 marks tile access unavailable. (E06-REQ-17, A-7)
- **E03-REQ-30 — NoNetwork:** WHILE the network state is not Up, the companion shall show the explicit «Нет карты» state. (A-7, INV-5)
- **E03-REQ-31 — No-map copy:** The companion shall show «Нет карты» and «Тетеринг на основном телефоне» in the no-map state. (E06-REQ-33, E06-REQ-34)
- **E03-REQ-32 — No-map preserve:** WHILE the network is unavailable, the companion shall preserve the last saved map frame and the tile cache. (A-7, ADR-013)
- **E03-REQ-33 — Recovery:** WHEN the network state returns to Up, the companion shall resume tile loading without a rider action. (G8)
- **E03-REQ-34 — MapAvailability:** The companion shall expose map availability as Ready, NoNetwork, NoKey, QuotaExceeded, or NoTile. (ADR-013)
- **E03-REQ-35 — Quota:** IF the provider reports quota exceeded, THEN the companion shall show the no-map state and stop retrying. (ADR-013)
- **E03-REQ-36 — NoTile:** IF no tile is available and no cached tile exists, THEN the companion shall show the no-map state. (ADR-013)
- **E03-REQ-37 — Ready:** WHILE map availability is Ready, the companion shall show the map with the current style. (ADR-013)
- **E03-REQ-38 — Cache limit:** The companion shall store tiles and glyphs in a disk LRU cache of at most 200 MB. (ADR-013)
- **E03-REQ-39 — Cache keys:** The companion shall use z/x/y keys in files without a database. (ADR-013)
- **E03-REQ-40 — Concurrency:** The companion shall run at most two concurrent tile requests. (ADR-013)
- **E03-REQ-41 — Cache-Control:** The companion shall respect the provider's Cache-Control header. (ADR-013)
- **E03-REQ-42 — Offline cache:** WHILE the network is unavailable, the companion shall serve only cached map data. (ADR-013)
- **E03-REQ-43 — No preload:** The companion shall not preload map regions. (ADR-013)
- **E03-REQ-44 — INTERNET:** The companion shall declare the INTERNET permission for its own tile HTTP. (R27)
- **E03-REQ-45 — No runtime permission:** The companion shall not request a new runtime permission for map tiles. (ADR-011)
- **E03-REQ-46 — No spinner:** The companion shall not hold a loading state while availability is NoNetwork, NoKey, QuotaExceeded, or NoTile. (E02-REQ-66)
- **E03-REQ-47 — Renderer failure:** IF the map renderer cannot start, THEN the companion shall show the no-map state. (INV-5, ADR-013)
- **E03-REQ-48 — No WebView:** The companion shall not use a WebView for the map. (ADR-013)
- **E03-REQ-49 — 15 fps:** WHILE the rider moves, the companion shall render the map at 15 fps or higher. (AD-10, AS-6, OKR-3)
- **E03-REQ-50 — 5 fps:** WHILE the rider is stationary, the companion shall render the map at 5 fps or lower. (AD-10, OKR-3)
- **E03-REQ-51 — Screen off:** WHILE the screen is off, the companion shall stop map redraws. (AD-10, OKR-3)
- **E03-REQ-52 — Raster support:** The companion shall support a raster map style through the same style source. (ADR-013)
- **E03-REQ-53 — Raster same:** The raster fallback shall use the same style source, tile cache, and availability states. (ADR-013)
- **E03-REQ-54 — APK growth:** The companion APK shall grow by at most 6 MB per ABI after the map renderer is added. (ADR-013)
- **E03-REQ-55 — ABIs:** The companion APK shall contain native map libraries only for arm64-v8a and armeabi-v7a. (ADR-013)
- **E03-REQ-56 — apkanalyzer:** A person shall verify the APK growth and native ABIs with apkanalyzer. (ADR-013)

## Invariants & Boundaries

- Binding invariants: `INV-5` (explicit denied/unavailable state; ride screen reachable), `INV-16` (no map data on the wire), `INV-19` (the map floor: puck zone and attribution are never covered).
- Must not change: E02's map band geometry and layout — 30% height, 48/24dp fade, no handle/chrome, card overlap clamp, empty puck/attribution zones — and its settings; the renderer fills the slot, it does not redesign the screen.
- Must not change: E06's network state machine, `NetworkState`, `TileAccess`, `network` journal line, the primary card and the tethering hint; E03 reads the state and verdict, it does not detect or control networks.
- Must not change: `:protocol`, `SCHEMA-v2.md`, frame types/lengths/versions, `:primary` app sources, versions and `VeloBuild.kt`; no tile, map request or network payload crosses the BLE link (INV-16, AD-5, ADR-015).
- Must not change: E01's link/pairing/permission contracts, E04/E05 flows, existing journal v1 lines and golden lines; this story adds no journal event and no release work.
- Boundary: the provider, licence, key and limits stay F-1; the dev build uses the public MapLibre demo style without a key, the prod build uses a keyed style URL from `local.properties`/BuildConfig, and a missing key is the valid `NoKey` state. The key never enters the repository.
- Boundary: tiles are fetched only by the companion's own HTTP; the primary is never a proxy; the cache is files (z/x/y), at most 200 MB, at most two concurrent requests, `Cache-Control` respected, no region preload, offline only the cache.
- Boundary: `MapAvailability` is the only map state source; there is no spinner or waiting state; a missing network/key/quota/tile is an explicit no-map state, never a blank band.
- Boundary: the map renderer exists only in `:companion`, the build keeps three modules, and no WebView is used; the map has no gestures, zoom, compass or my-location controls in the ride layout.
- Boundary: AS-6 fps/power on a real old device and the G8/G9 checks are S4; this story's JVM/emulator checks prove the state machine, the rendering path and the APK/ABI budget but do not claim 15 fps or 0.45 W on hardware.
- Boundary: the map is a vector MapLibre style; raster is a fallback through the same style source, selected only by the AS-6 decision in S4.

## Verification

Level: **both (jvm + emulator)**, plus `apkanalyzer`. S4 carries G8, G9, AS-6 and OKR-2 on real phones; this story proves the renderer, style seam, availability states, network/cache rules and APK budget without claiming the hardware measurement.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E03-REQ-01..24 | Renderer installed; dev and prod style configs; dark and light tone; card resident over the map; high contrast; no key | Map renders inside 30% band; band height/fade unchanged; tone applied independently of theme and crossfades 240ms without moving bands/cards; attribution visible at 4.5:1; no gestures/controls; map only in companion; three modules | JVM map/style/state tests; emulator screenshots in both tones; source scan |
| E03-REQ-25..48 | E06 network states `Unknown/Off/Up/NoUpstream/Dropped`; no key; quota exceeded; no tile/cache; BLE link live but network down; renderer failure | Ready shows the map; every unavailable state shows «Нет карты» with «Тетеринг на основном телефоне»; no spinner/waiting; last frame/cache preserved; tile loading resumes at Up; HTTP only from companion; maximum two requests; 200 MB cache; no map data in `:protocol` or primary proxy | JVM `MapAvailability`/tile-cache tests; source/`SCHEMA-v2` scan; emulator airplane-mode screenshot; cache size check |
| E03-REQ-49..56 | Motion, stationary, screen off, map style, APK build | Map targets 15/5 fps and stops when off; raster style source exists; APK growth ≤6 MB per ABI; native libraries only arm64-v8a/armeabi-v7a; `apkanalyzer` output recorded | JVM/emulator frame-state tests; `apkanalyzer apk summary`/`files list`; source scan |
| E03-REQ-11, E03-REQ-47 | Prod build without style key; renderer init failure | `NoKey`/no-map state appears; ride screen remains reachable | JVM state test; emulator screenshot |

Verify: JVM proves the style/tone/availability state machine, the no-map states, cache/request limits and the absence of map data in `:protocol`; the emulator shows the MapLibre map in the 234dp band with the dev style, a tone switch, attribution and the no-map state in airplane mode; `apkanalyzer` shows at most 6 MB growth per ABI and only `arm64-v8a`/`armeabi-v7a` native libraries.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, sections Requirements, Boundaries, Done when
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Epic map E03, Requirements INIT-02 (R11, R12, R31, R33) and INIT-01 (R27), OKRs (OKR-2, OKR-3), Invariants (INV-5, INV-16, INV-19), Deferred decisions (OQ-10, A-7)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Layout & Spacing, Elevation & Depth, Components (Nav band)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-11, AD-12, AD-13, AD-14, Энергетический конверт, Операционный конверт (G8, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md; ADR-011; ADR-012; ADR-013; ADR-014
- contract — protocol/SCHEMA-v2.md, section Registry (`position`, v2.1; no map/network types)
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-25 — MapLibre Native 13.8.0 is the renderer; the story pins the dependency in `gradle/libs.versions.toml`, adds `INTERNET`, configures ABI filters (`arm64-v8a`, `armeabi-v7a`) and records the `apkanalyzer` baseline. No fourth module and no WebView.
- Decision: 2026-12-25 — F-1 remains open: dev uses the public MapLibre demo style without a key; prod takes the keyed style URL from `local.properties`/BuildConfig; the key is never committed; a missing prod key is the valid `NoKey` state. The provider must be named before a product release, not before this story.
- Decision: 2026-12-25 — E06 supplies `NetworkState` and `TileAccess`; E03 consumes them. No network state is recomputed or polled here; `MapAvailability` is the map's own reason state. The map shows no-map immediately when tile access is unavailable, never a spinner.
- Decision: 2026-12-25 — Q-5 remains open; this story implements the current UX contract (one `map-no-tiles` / «Нет карты» state, no separate status-rail no-internet icon). A second indicator is a separate owner/UX decision.
- Decision: 2026-12-25 — AS-6 is measured in S4 on the reference old device; S1 implements the 15/5/stopped redraw policy and the raster style seam, but does not claim the hardware result. `position_draw` and OKR-2 belong to S2.
- Decision: 2026-12-25 — the APK limit is checked against the 0.7.1 build baseline per ABI; if MapLibre exceeds 6 MB, the story may use only the ABI split/`resourceConfigurations` allowed by ADR-013, not remove the we-need map feature or guess a lighter renderer.
- High-risk check beyond criteria: after switching tone twice and entering/leaving airplane mode on the emulator, the map view must not leak, crash or keep a tile request loop; the `apkanalyzer` diff and the absence of map data in `:protocol` are re-run after the split.
- Open question: F-1 provider/licence/key/limits remains with the product owner; S1 can be built and verified on the dev style without inventing the provider.
