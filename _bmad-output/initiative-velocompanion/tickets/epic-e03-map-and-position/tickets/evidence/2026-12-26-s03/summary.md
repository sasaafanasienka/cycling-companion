# E03 s03 emulator + JVM evidence — 2026-12-26

Device: `Pixel_9` AVD, Android 17 (API 37), 1080×2424, density 420, `x86_64`,
`emulator-5556`; debug build of `:companion` with
`:companion:assembleDebug "-Pvelo.mapAbi=x86_64"` from the final tree. No
physical phone was used. This is an emulator check, not the G9 two-phone run,
the >300 m hardware evidence, AS-6, OKR-2, G10/OKR-3 or F-2.

## What was run

1. Built the default tree with `.\gradlew.bat test assembleDebug lint check
   --console=plain` — BUILD SUCCESSFUL; test XML totals `:protocol` 85,
   `:primary` 322, `:companion` 781, 0 failures/errors/skipped (1188 total);
   companion lint 0 issues, primary lint 1 pre-existing `UseKtx` warning.
   New S3 suites: `OwnFixTest` 3, `MinimalFallbackRideTest` 8,
   `OwnFixSourceAuditTest` 5, `CompanionForegroundTypesTest` 1.
2. Built and installed the x86_64 debug APK, granted
   `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION`,
   `ACCESS_COARSE_LOCATION`, `POST_NOTIFICATIONS`, and ran the emulator-location
   loop `adb -s emulator-5556 emu geo fix 27.5590 53.9006` (emulator GPS, no
   own-fix input from a phone).
3. Launched `CompanionActivity`, waited 7 s, then launched
   `RideActivity --ez demo_stream true --ez no_link true`, waited 7 s.
   `e03-s03-offer.png`/`.xml`: the expanded rail after >5 s without a link,
   «Связи нет · 9 с», «GPS телефона на руле», enabled
   «Минимальный + свой GPS» button bounds `[600,216][1038,342]`; the E02
   metric row and 30% map band are unchanged. FGS dump: `types=0x10`
   (`connectedDevice`).
4. Tapped the offered button at `(819,279)`. `e03-s03-own-fix.png`/`.xml`:
   the own GNSS puck in the reserved puck zone, the «GPS телефона на руле»
   label, stale primary values (amber hatch/chip), and the active
   «Выключить» fallback button. FGS dump: `types=0x18`
   (`connectedDevice|location`). The own fix was fed only by the emulator GPS.
5. Launched `RideActivity --ez demo_stream true --ez demo_fallback true`:
   the debug primary holds the link down for 14 ticks, then returns a primary
   telemetry/position frame ~445 m (40,000 E7 latitude) north of the demo base.
   The rider tapped after the offer. `e03-s03-position-updated.png`/`.xml`:
   the active-mode row «Минимальный режим · GPS телефона на руле»,
   `map-position-updated` caption «позиция обновлена», the puck at the
   returned primary, and the primary values still stale. FGS dump after the
   link return: `types=0x10` (`connectedDevice`). The debug primary keeps
   emitting after the first return, so the state stays visible for the shot.
6. Force-stopped, revoked fine+coarse location, launched the same
   `demo_stream --ez no_link true` path and waited 8 s.
   `e03-s03-location-denied.png`/`.xml`: enabled=false fallback click target
   bounds `[600,226][1038,352]`, «Нет доступа: GPS телефона на руле»,
   «нет разрешения на геолокацию», «Настройки», no own puck. FGS dump:
   `types=0x10`. No own GNSS was started (the debug source can emit only
   after the mode is enabled; the mode cannot be enabled while the button is
   disabled).
7. `e03-s03-fgs-types.txt` extracts the one `isForeground=true` line from
   each dump: before tap `0x10`; fallback active + link down `0x18`; after
   link return `0x10`; location denied `0x10`. `0x10` = connectedDevice,
   `0x08` = location, so `0x18` is connectedDevice|location.
8. `e03-s03-journal-events.txt`: the on-device journal vocabulary is
   `draw`, `first_draw`, `first_frame`, `network`, `notification_hidden`,
   `notification_shown`, `overlap`, `position_draw`, `stage`, `time_sync`;
   there are **0** `ownFix`/`own_fix` lines and 412 `position_draw` lines in
   the accumulated on-device journal. The last `position_draw` lines are
   accepted primary draws for session `a7561fe1c09adb45` with
   `sampleAt`/`drawAt`/`latencyMs` only (no coordinates, no speed).

## Files in this evidence folder

- `summary.md` — this record.
- `e03-s03-offer.png`, `e03-s03-offer.xml` — offered fallback button.
- `e03-s03-own-fix.png`, `e03-s03-own-fix.xml` — own fix shown, stale values,
  active fallback button.
- `e03-s03-return-offer.xml` — offer for the return scenario.
- `e03-s03-position-updated.png`, `e03-s03-position-updated.xml` — return
  >300 m state: active-mode row + «позиция обновлена».
- `e03-s03-location-denied.png`, `e03-s03-location-denied.xml` — denied
  location: disabled button, reason, settings action, no own puck.
- `e03-s03-fgs-before.txt`, `e03-s03-fgs-own.txt`,
  `e03-s03-fgs-after-return.txt`, `e03-s03-fgs-location-denied.txt`,
  `e03-s03-fgs-types.txt` — `dumpsys activity services` FGS type evidence.
- `e03-s03-journal-events.txt` — journal vocabulary and the absence of an
  own-fix journal event.

## Not proven here (open HITL)

- G9 on two real phones, >300 m visual hardware evidence, AS-6 (15 fps /
  0.45 W / 30 min), OKR-2 p95 on the air/stand, G10/OKR-3 discharge, F-2
  vendor-ROM PANU spike, real-phone acceptance. JVM and emulator close only
  the local S3 mode/state/own-fix contract. F-1 (style provider) and Q-5
  (separate no-internet status icon) remain with the product owner.
