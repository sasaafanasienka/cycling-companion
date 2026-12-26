# E03 S4 evidence — HITL not performed (open) — 2026-12-26

This folder records the actual stand inventory on 2026-12-26 and the fact that
G8 map, G9 fallback, AS-6 and OKR-2 were **not run**. No JVM or emulator result
is used. Nothing is closed; all four items remain open and the plan stays
`in-review`.

## Devices actually found

`adb devices -l` lists exactly one real phone (`device-inventory.txt`):

- companion `b9bd7568` — Xiaomi 2201117TG (Redmi Note 11, `spes`),
  Android 13 / API 33, arm64-v8a, build `TKQ1.221114.001 test-keys`.

The E06 two-phone evidence of 2026-12-25 used companion `b9bd7568` and primary
`39b58b73` (Xiaomi 2203129G, Android 14 / API 34). The primary is not attached
now. No second real phone is attached, and no reference A-8 old device
(Android 8–10 plus a modern primary, PRD A-8) is attached; the one attached
phone is Android 13 / API 33 and is not the A-8 device.

Packages and journal (`companion-app-and-journal.txt`):

- Only `com.velocompanion.companion` 0.7.1 (versionCode 20) is installed;
  `com.velocompanion.primary` is not installed. The installed companion has
  `lastUpdateTime=2026-12-25 12:36:49`, before the S2 `position_draw` change
  on main, so it is not the current stand build.
- The two existing journal files on the phone hold 27,190 lines (last line
  `2026-12-26T11:11:32.270Z`): 22,420 `draw`, 0 `position_draw`. They are not
  an E03 stand sample.

State (`device-state.txt`): `bluetooth_on=1`, `airplane_mode_on=0`,
`wifi_on=1`; battery AC powered, status 5 (full), 100/100. The connectivity
dump's active default network is validated Wi-Fi; 0 lines mention
`TRANSPORT_BLUETOOTH` or `BluetoothTethering`. With no primary app there is
no live two-phone BLE link or ride.

## Commands actually run (all read-only)

- `adb devices -l`; `adb version`; `adb -s b9bd7568 shell getprop` for model,
  device, release, SDK, build, hardware, ABI.
- `adb shell pm list packages` (filtered `velocompanion`); `pm list packages
  com.velocompanion.primary`; `dumpsys package com.velocompanion.companion`
  (version, flags, install/update times).
- `adb shell settings get global` for `bluetooth_on`, `airplane_mode_on`,
  `wifi_on`; `dumpsys battery`; `dumpsys connectivity` (filtered counts).
- `adb shell "run-as com.velocompanion.companion wc -l ..."` and `cat` of the
  two journal files, read-only, to count events and check for `position_draw`.
- `git status --short --branch`, `git rev-parse HEAD`,
  `git rev-parse origin/main`; `tickets.py find 3.4`, `tickets.py trace
  epic-e03-map-and-position`.

No build was installed, no airplane-mode/tethering/Bluetooth setting was
toggled, no pairing record or app data was changed or erased. Raw outputs are
in `device-inventory.txt`, `companion-app-and-journal.txt` and
`device-state.txt`.

## HITL result: NOT RUN / open

| Item | Required by the story | Why it was not run here |
| --- | --- | --- |
| G9 (E03-REQ-96..102) | Two real phones; live ride; link lost >5 s; rider taps fallback; own fix moves, metrics stale; link return stops own fix and resumes primary; no >300 m animation; no ownFix→metrics path; mode stays rider-controlled. Screenshots/journal/source audit/dumpsys. | Only one phone; no primary/second phone, no live ride/link; no human rider/operator action. |
| G8 map (E03-REQ-103..107) | Two real phones; Bluetooth tethering Up; airplane mode shows «Нет карты» with last frame/cache and no waiting state; return loads tiles; tethering is the network path. | Only one phone; no primary app/tethering path; no human airplane-mode/network run. The E06 2026-12-25 tethering evidence is E06, not the E03 map run. |
| AS-6 (E03-REQ-108..111) | Reference old A-8 device; fps in motion ≥15 and map power ≤0.45 W over 30 minutes; raster-fallback decision in E03 Notes. | No Android 8–10 old device attached; no motion; no 30-minute measurement. The story allows naming the actual device and the A-8 deviation if only the API 33 companion is available, but even that needs a current build and a real 30-minute/motion run, which was not performed. |
| OKR-2 (E03-REQ-112..113) | p95 from `position_draw` lines of a ride journal; ≤2000 ms or recorded shortfall; no JVM sample. | No ride journal from the current build: installed 0.7.1 (20) predates `position_draw`, existing logs have 0 `position_draw` lines, and there is no second phone/primary. No sample, so `journal-okr.ps1` was not run and no p95 is claimed. |

G10/OKR-3 (S5) and F-2 (S6) are not claimed. JVM/emulator were not used as
evidence.

## What would unblock it

1. Attach a second real phone (for example the E06 primary `39b58b73` or
   another modern primary) with both apps on the current build and the pair
   live; a human rider runs G9 and G8 exactly as the story's verification rows
   say, recording screenshots, journal lines, dumpsys and the >300 m visual
   check and source audit.
2. Provide the reference A-8 old Android 8–10 device (or have the owner accept
   the recorded A-8 deviation), then run the moving fps trace and the
   30-minute map-power measurement and record the raster-fallback decision in
   E03 Notes.
3. Export a current companion journal from a real ride containing
   `position_draw` lines and run
   `pwsh scripts/journal-okr.ps1 -PrimaryFile ... -CompanionFile ...`; record
   the p95 or the shortfall.
4. Add a new dated evidence record and update the plan only from those actual
   results. Do not mark passed without them.

## Files

- `device-inventory.txt` — `adb devices -l`, `adb version`, device properties.
- `companion-app-and-journal.txt` — installed packages/version/timestamps and
  read-only journal event counts.
- `device-state.txt` — read-only settings, battery and connectivity summary.
- `summary.md` — this record.
