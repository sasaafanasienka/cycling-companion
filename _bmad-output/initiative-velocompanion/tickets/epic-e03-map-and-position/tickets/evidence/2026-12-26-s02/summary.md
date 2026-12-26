# E03 s02 emulator + JVM evidence — 2026-12-26

Device: `Pixel_9` AVD, Android 17 (API 37), 1080×2424, density 420, `x86_64`,
`emulator-5556`; debug build of `:companion` with `-Pvelo.mapAbi=x86_64`. The
committed default/release ABIs remain only `arm64-v8a` + `armeabi-v7a`. No
physical phone was used. This is an emulator check, not the G8/G9/AS-6/OKR-2
on-air/G10/F-2 two-phone stand.

## What was run

1. Built `:companion:assembleDebug` with `-Pvelo.mapAbi=x86_64`; installed
   `companion-x86_64-debug.apk` on `emulator-5556`.
2. Force-stopped the app, launched `CompanionActivity`, waited 6 s for E06
   `NetworkState` `up · wifi` (journal line `network|state=up|transport=wifi`),
   then launched the debug-only ride scenario:
   `RideActivity --ez demo_stream true --ez demo_position true --es demo_notification long`.
   The debug primary emits four `position` frames: three short solid steps and
   a fourth with `gapBefore=1`, then holds the last puck. `demo_notification=long`
   posts the long notification card at ~3 s for its 3 s dwell.
3. Captured `e03-s02-card-line-puck-attribution.png`: the long card in the
   center stage, the 18dp puck with 3dp ring in the reserved zone at 62% of the
   map band, the solid ride line and the dashed `gapBefore` gap, and the
   `© MapLibre` attribution in the reserved bottom-right corner. The E02 card
   overlap clamp and the fixed 30% band are unchanged. (The unrelated
   "Нет доступа: … Bluetooth" row is the existing missing-permission
   degradation state of this fresh emulator install.)
4. While the last puck was held, enabled airplane mode:
   `adb -s emulator-5556 shell cmd connectivity airplane-mode enable`. The
   journal wrote `network|state=dropped|transport=none`; the map band switched
   to the existing no-map placeholder (`Нет карты` / `Тетеринг на основном
   телефоне`) and the puck stayed at the same reserved-zone position
   (`e03-s02-no-map-puck.png`, `e03-s02-no-map-puck.xml`). Airplane mode was
   disabled afterwards.
5. `e03-s02-journal-position-draw.txt`: the four `position_draw` lines of the
   debug session `e7a389b02a2d0617` (`sampleAt`/`drawAt`/`latencyMs` only, no
   coordinates, no speed), plus `time_sync` and `first_frame` for the same
   session.
6. `e03-s02-puck-bounds.xml` and `e03-s02-no-map-puck.xml` are UI dumps of the
   ride screen: `map-band` `[0,1742][1080,2424]` = 682px ≈ 30% of the content
   height; `map-puck-zone` `[393,2018][687,2312]`, centre `(540,2165)` =
   `1742 + 0.62 × 682`; `map-puck` `[517,2142][564,2189]` = 47px ≈ 18dp × 18dp
   at that centre; `map-attribution` `[807,2304][1059,2341]` = 96dp × 14dp in
   the reserved corner. The same puck bounds are kept in the no-map dump.

## Gap rendering note

MapLibre's `line-dasharray` paint property did not produce a visible line in
the emulator's OpenGL (SwiftShader) renderer with either the direct `Float[]`
API or an Expression array (tried with round and butt caps; the layer's paint
readback had the expected values, but no pixels rendered for the gap geometry).
The gap is therefore drawn as **geometry dashes**: `MapPositionGeoJson.dashes`
splits the in-memory two-point gap segment into 2 m dash / 2 m gap pieces in the
gap `LineLayer` (same 2dp route colour and width). The tracker/state line still
holds only the two accepted endpoints; the split is presentation only and does
not backfill positions. The screenshot shows the resulting dashes.

## JVM / build checks

- `.\gradlew.bat test assembleDebug lint check` — BUILD SUCCESSFUL.
  `:protocol` 85, `:primary` 322, `:companion` 764 tests; 0 failures, 0 errors,
  0 skipped (1171 total). Companion lint 0 issues; primary lint keeps its 1
  pre-existing `UseKtx` warning.
- New/updated suites and details: `e03-s02-jvm-results.txt`.
- Synthetic OKR-2 fixture:
  `scripts/journal-okr.ps1 -PrimaryFile scripts/fixtures/journal-okr2-primary.txt
  -CompanionFile scripts/fixtures/journal-okr2-companion.txt` gave
  draw + position_draw p95 1800 ms (n=40, rank 38) PASS and position_draw-only
  p95 1150 ms (n=20, rank 19) PASS; these are fixture numbers, not a stand
  sample (`e03-s02-script-okr2-fixture-output.txt`).

## Not proven here (open HITL)

- G8/G9 two-phone stand runs, AS-6 (15 fps / 0.45 W / 30 min on the reference
  old device), OKR-2 p95 on the air, G10/OKR-3 discharge, F-2 vendor-ROM spike,
  real-phone acceptance. Emulator airplane mode toggles emulator radios, not
  real Bluetooth PANU tethering; it is evidence of the no-map/puck path only.
- F-1 (map provider/licence/key/limits) and Q-5 (separate no-internet status
  icon) stay open with the product owner.
