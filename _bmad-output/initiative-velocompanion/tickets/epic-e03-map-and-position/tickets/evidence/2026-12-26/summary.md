# E03 s01 emulator + JVM evidence — 2026-12-26

Device: `Pixel_9` AVD, Android 17 (API 37), 1080×2424, density 420, `x86_64`,
`emulator-5556`; debug build of `:companion` built with `-Pvelo.mapAbi=x86_64`
(the committed default/release ABIs are only `arm64-v8a` + `armeabi-v7a`).
No physical phone was used or modified. This is an emulator check, not the
G8/G9/AS-6/OKR-2/G10/F-2 two-phone stand.

## Renderer flavor and emulator compatibility

`org.maplibre.gl:android-sdk-opengl:13.8.0` (OpenGL ES flavor of MapLibre
Native 13.8.0) is used. The default `android-sdk` 13.8.0 artifact is Vulkan-only
(“This MapLibre Android build supports only VULKAN”); on this AVD its render
thread crashed with `java.lang.Error: vk::createInstanceUnique:
ErrorInitializationFailed`. Vulkan-only would also exclude old (2017–2019)
reference phones without working Vulkan. The multi-backend
`android-sdk-vulkan-opengl` AAR is ~33.8 MB and would break the ≤6 MB/ABI
budget; `android-sdk-opengl` is 15.9 MB (smaller map `.so` per ABI).

`RenderingEngine.Type.OPENGL` is selected explicitly before
`MapLibre.getInstance(...)`; the custom `ModuleProvider.createHttpRequest()`
returns `MapTileHttpClient.newRequest()` (own `HttpURLConnection` pool of 2,
file LRU cache, Cache-Control, 429 quota stop).

## Companion run

1. Installed `companion-x86_64-debug.apk` (`adb install -r`), cleared
   `com.velocompanion.companion` data (default dark tone, high contrast off,
   75 % brightness), launched `CompanionActivity` (starts E06 network monitor),
   then `RideActivity --ez demo_stream true` (same process; E06 `NetworkState`
   reported `up · wifi`). `com.velocompanion.primary` was disabled on the
   emulator only to free memory for the AVD; nothing in the repo was changed.
2. MapLaunched with the dev public demo style
   (`https://demotiles.maplibre.org/style.json`); style loaded, external HTTP
   fetched tiles/glyphs, and the file cache appeared under
   `files/map-tiles/` (`tiles/1/...`, `glyphs/Open_Sans_Semibold/0-255`):
   24 files before airplane mode; `mbgl-offline.db` is MapLibre's internal
   ambient cache, bounded via `OfflineManager.setMaximumAmbientCacheSize(200 MB)`
   (the product cache is the file LRU `TileCache`, no database).
3. `e03-map-dark.png` / `.xml`: map rendered in the fixed 30 % band with the
   dark tone overlay, top fade, attribution `© MapLibre` visible in the reserved
   bottom-right corner, no zoom/compass/my-location controls, no handle/frame.
4. `e03-settings.png`: tap clock opened the existing E02 settings sheet
   (Тёмная/Светлая). Tapped «Светлая» → `velocompanion.settings.xml` stores
   `map_tone=light`; `e03-settings-light.png` shows the light selection.
5. `e03-map-light.png` / `.xml`: after closing the sheet the map is light while
   the interface stays dark; the band height, fade, metrics row and cards did
   not move (same geometry as dark). Attribution sits on a light tone-coloured
   chip with dark label (≥4.5:1 by the E02 `MapStyleTest` contrast assertions).
6. `e03-map-card.png` / `.xml`: with `--ez demo_card true` the center card
   (E02 stub) overlaps the map; the puck zone stays reserved and attribution
   stays visible; map remains below.
7. `adb shell cmd connectivity airplane-mode enable` (emulator radios off):
   journal wrote `network|state=dropped|transport=none`; `e03-airplane-no-map.png`
   / `.xml` shows «Нет карты» + «Тетеринг на основном телефоне» in the band,
   attribution still visible, no spinner, no separate no-internet status icon
   (Q-5 current contract), and the 24 cache files remained on disk. The
   `MapView` stays composed underneath, preserving the last frame/cache.
8. `adb shell cmd connectivity airplane-mode disable`: Wi-Fi reconnected;
   journal path `dropped → no_upstream → up` (wifi); `e03-map-recovered.png` /
   `.xml` shows the map again in the same band without any rider action
   (MapScreen re-applies the style on network return; cache served the rest).
9. `emulator-network-journal-lines.txt`: journal excerpt for
   `network` transitions from the run.

## JVM and APK evidence

- `.\gradlew.bat test` — BUILD SUCCESSFUL: `:protocol` 85, `:primary` 322,
  `:companion` 732 tests (0 failures, 0 errors, 0 skipped; total 1139).
  New `:companion` map tests (33): `MapStyleConfigTest` (5),
  `MapAvailabilityTest` (8), `MapFramePolicyTest` (3), `TileCacheTest` (5),
  `MapTileHttpTest` (6), `MapSourceAuditTest` (6). Existing manifest tests in
  `NetworkSourceAuditTest` and `JournalExportContractTest` were updated to
  expect the E03 `INTERNET` permission (see plan Implementation Notes).
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`,
  `.\gradlew.bat check` — BUILD SUCCESSFUL. Companion lint: 0 issues
  (`ChromeOsAbiSupport` disabled intentionally for the two-ABI policy);
  primary lint: 1 pre-existing `UseKtx` warning. `check` includes
  `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`.
- `apkanalyzer` from installed cmdline-tools (direct `ApkAnalyzerCli`, because
  the `.bat` breaks on a space in the SDK path):
  - `apkanalyzer-apk-sizes.txt`: baseline release `8,755,109` bytes (worktree
    at `d77441f8`), release split arm64 `13,687,992` (**+4,932,883 B = +4.70 MiB**),
    release split armeabi-v7a `13,130,752` (**+4,375,643 B = +4.17 MiB**) —
    both ≤ 6 MiB per ABI. Debug baseline `12,253,179`; debug splits arm64
    `17,796,857` (+5.29 MiB), armeabi-v7a `17,140,557` (+4.66 MiB) — also ≤ 6 MiB.
    Universal release `16,994,530` (+8.24 MiB total across both ABIs); universal
    debug `21,304,551`; `companion-debug.apk` is the copied universal debug APK
    used by `scripts/release.ps1`.
  - `apkanalyzer-native-libs.txt`: release/default debug artifacts contain
    `libmaplibre.so` only under `lib/arm64-v8a` and `lib/armeabi-v7a` (and the
    pre-existing tiny `libandroidx.graphics.path.so` in those same two ABIs);
    no x86/x86_64 in default/release artifacts. x86_64 exists only in the
    temporary `-Pvelo.mapAbi=x86_64` debug build used for the emulator above.
    Compressed `libmaplibre.so`: release arm64 3,859,102 B, v7a 3,302,174 B.

## Not proven here (open HITL)

- AS-6: 15 fps in motion, ≤5 fps stationary power and the 0.45 W/30 min map
  contribution on a real old device; `MapFramePolicy` 15/5/0 and its application
  are unit-tested/source-audited only.
- G8/G9 two-phone tethering/airplane runs, OKR-2 p95, G10/OKR-3 discharge, F-2
  vendor-ROM spike, real-phone acceptance. Airplane mode here toggles emulator
  radios, not real Bluetooth PANU tethering; it is evidence of the availability
  path, not G8.
- Gesture disabling is asserted by source/JVM audit (`setAllGesturesEnabled(false)`)
  and not exercised by a recorded drag in this run.
- F-1 (provider/licence/key/limits) and Q-5 (separate no-internet indicator)
  stay open with the product owner.
