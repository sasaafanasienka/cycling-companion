# Dev map → OpenFreeMap Liberty — evidence 2026-12-27

Bug ref: backlog bug `5` (`bug-dev-map-is-a-land-block-not-a-usable-street-map.md`).
Baseline: `0201e400d4bc1eeb4012d96a24db8b5528e0cbd7` (`main`).
Branch: `fix/backlog-5-street-level-dev-map`.

Owner decision 2026-12-27: the debug/dev style is the public, keyless
OpenFreeMap Liberty style; the release/prod path stays on the keyed style URL
from `local.properties`/env → `BuildConfig`, and F-1 (prod provider, licence,
key, limits) remains open. E03 story/epic artifacts and E03-REQ-08's wording
were not edited.

## Live style check

`style-source-inspection.txt`; fetched 2026-12-27 13:14:31 +03:00.

- `https://tiles.openfreemap.org/styles/liberty` — HTTP 200, style v8, 111
  layers, no key or registration.
- Sources: vector `openmaptiles` (`https://tiles.openfreemap.org/planet`,
  TileJSON vector layers include `transportation_name`, `place`, `poi`,
  `housenumber`, `building`); raster `ne2_shaded`.
- Glyphs: `https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf`.
- Sprite: `https://tiles.openfreemap.org/sprites/ofm_f384/ofm`.
- Street-name label layers at ride zoom: `highway-name-path`,
  `highway-name-minor`, `highway-name-major` (25 symbol layers in total).
- TileJSON attribution: “OpenFreeMap © OpenMapTiles Data from OpenStreetMap”.
- Chosen in-map text: `© OpenFreeMap © OpenMapTiles © OpenStreetMap contributors`
  (OpenMapTiles and OpenStreetMap required by their licences; OpenFreeMap named
  as the style source).
- `openfreemap-minsk-labels.txt` lists named Minsk roads from the z14 tile at
  the demo position; `emulator-map-liberty-light.png` / `phone-map-liberty.png`
  show the rendered vector tiles at zoom 17.

## Automated checks

- `focused-style-tests.txt`: `MapStyleConfigTest` 6 tests,
  `MapSourceAuditTest` 6 tests — 0 failures/errors/skipped.
- `test-counts.txt`: `protocol` 85, `primary` 322, `companion` 782 = **1189**
  tests — 0 failures, 0 errors, 0 skipped.
- `gradle-test.txt`, `gradle-assembleDebug.txt`, `gradle-lint.txt`,
  `gradle-check.txt`: all `BUILD SUCCESSFUL`.
- Lint: companion 0 issues; primary 0 errors + 1 pre-existing `UseKtx` warning.
- `tickets.py trace`: initiative/epics/backlog clean; backlog plan coverage for
  ref 5 with no missing IDs or context.

## Emulator check

Pixel_9 AVD, Android 17 (API 37), 1080×2424, 420 dpi, x86_64; debug build with
`-Pvelo.mapAbi=x86_64`, installed with `adb install -r` (emulator only; data not
cleared). `RideActivity` launched with `--ez demo_stream true --ez
demo_position true` (Minsk demo route, zoom 17).

- `emulator-map-liberty-2.png` / `emulator-map-liberty-light.png`: street-level
  vector geometry, puck, ride line and the attribution corner are rendered.
- In this SwiftShader emulator run, street labels and POI icons were not visibly
  drawn, while the OpenFreeMap glyph cache filled (`Noto_Sans_*`); the same style
  drew labels/icons on the real companion, so this is recorded as an
  environment-specific renderer difference rather than a style-source regression.
- `emulator-map-liberty-no-map.png/.xml`: airplane mode shows «Нет карты» and
  «Тетеринг на основном телефоне», attribution still visible, no spinner. Radios
  were restored afterwards.
- A long demo run hit a pre-existing debug-only helper crash unrelated to this
  change (`DebugStationaryPrimary.emitFrames`, `seq is outside a byte: 256`,
  `DebugRideInitializer.kt:682`); `emulator-demo-crash-excerpt.txt`. Not fixed
  in this bug.

## Real companion check

Xiaomi 2201117TG (`spes`), Android 13 / API 33, Wi-Fi validated; only the
companion package was installed, the primary was not connected and the phone
was not in a live BLE link (last link event before the run was disconnected).

- Default universal debug APK installed with `adb install -r` over the existing
  0.7.1 debug build; data and pairing were preserved (`phone-install-debug.txt`).
- `phone-map-liberty.png` (full screen), `phone-map-liberty-band.png` (map band)
  and `phone-map-liberty.xml` show street-level vector tiles, street names and
  POI icons, puck/line and the OpenFreeMap attribution chip at ride zoom.
- `phone-map-cache.txt`: 24 cached map files / 1.9 MB, including Noto Sans
  glyphs and z14 vector tiles; `phone-logcat-map.txt` shows the MapLibre load.
- The phone was returned to `CompanionActivity` and the screen turned off. No
  pairing/system settings were changed.
- Two-phone stand, release/`NoKey` device run and AS-6/G8/G9/OKR measurements
  were not run (no primary; release not built). `NoKey` stays covered by the JVM
  config/availability tests.

## Open/limitations

- F-1 (prod provider, licence, key, limits) remains open; no production
  provider/key is invented or committed.
- The chosen attribution is longer than the fixed E02 96×14 dp corner and
  therefore visually truncates with ellipsis (the real phone shows
  `© OpenFreeM…`); the full text is in semantics, the README and this evidence.
  Widening the corner belongs to E02 and is out of scope.
- The two-phone HITL check of the street map on both real phones was not run in
  this session.
