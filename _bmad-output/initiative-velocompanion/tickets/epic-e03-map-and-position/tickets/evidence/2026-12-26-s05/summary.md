# E03 S5 evidence — G10 / OKR-3 not run (open) — 2026-12-26

This folder records the actual stand inventory on 2026-12-26 and the fact that
**G10 / OKR-3 full discharge was NOT executed**. It remains open. No JVM or
emulator result is used as evidence. Nothing about the phone, its pair, its
apps or its data was changed; all commands were read-only. The plan stays
`in-review`.

## Devices actually found

`adb devices -l` lists exactly one real phone (`device-inventory.txt`):

- companion `b9bd7568` — Xiaomi 2201117TG (Redmi Note 11, `spes`),
  Android 13 / API 33, arm64-v8a, build `TKQ1.221114.001 test-keys`.

No second phone is attached and no emulator is attached. The E06 two-phone
evidence of 2026-12-25 used companion `b9bd7568` and primary `39b58b73`
(Xiaomi 2203129G, Android 14 / API 34); primary `39b58b73` is not attached now.
The attached phone is not the A-8 old Android 8–10 reference device.

## Installed apps and the missing E03-map build

`companion-app.txt` and `companion-journal.txt` record the actual state:

- Only `com.velocompanion.companion` 0.7.1 (versionCode 20) is installed;
  `com.velocompanion.primary` is not installed.
- `lastUpdateTime=2026-12-25 12:36:49`; `firstInstallTime=2026-12-16 11:48:01`;
  the package is `DEBUGGABLE`.
- The installed `base.apk` (SHA256
  `D2EA0B49A2456CD1D089757624249ACA97585193F959E26A08E5C4D1668ED616`,
  12,756,806 bytes) contains **no `libmaplibre.so`**. Its only native libraries
  are `libandroidx.graphics.path.so` for arm64-v8a, armeabi-v7a, x86 and
  x86_64. The install therefore predates E03 S1 (map renderer) and S2
  (position/ride line/`position_draw`), which landed on main on 2026-12-26
  (merge commits `f9c85ae` 12:32 +03 and `e80a5a0` 13:35 +03).
- A locally built debug APK from current main exists at
  `companion/build/outputs/apk/debug/companion-debug.apk`, built
  2026-12-26 14:41:39, and contains `libmaplibre.so` for arm64-v8a and
  armeabi-v7a. It is **not installed** on the phone; installing or launching
  it would change the phone state, which this read-only record does not do.
- Existing journals on the phone: 27,190 lines in
  `journal-v1-000001.log` (14,698) and `journal-v1-000002.log` (12,492), last
  line `2026-12-26T11:11:32.270Z`. Event counts: 22,420 `draw`, 1,379
  `link_state`, 993 `time_sync`, 918 `stage`, 470 `overlap`, 453
  `notification_hidden`, 453 `notification_shown`, 33 `first_frame`, 25 `tap`,
  23 `first_draw`, 17 `network`, 6 `ride_end`, **0 `position_draw`**. These are
  pre-E03-build logs, not a G10 run.
- The 17 historical `network` lines are preserved in
  `companion-network-lines-existing.txt` (latest
  `2026-12-26T11:11:32.270Z ... state=up|transport=wifi`; the four
  `transport=bluetooth` lines are from the 2026-12-25 E06 stand). They are
  explicitly **not** G10 journal lines.

## Current stand state (baseline, read-only)

`device-state.txt` records:

- `bluetooth_on=1`, `airplane_mode_on=0`, `wifi_on=1`.
- Battery: AC powered, `status: 5`, `level: 100`, `scale: 100`,
  `voltage: 4389`, `temperature: 272` (mobile baseline; not a discharge run).
- Baseline power: `mWakefulness=Dozing`, `Wake Locks: size=2` with system locks
  `DreamManagerService` (`DOZE_WAKE_LOCK`) and
  `BackgroundDexOptJobService` (`PARTIAL_WAKE_LOCK`). No companion-held wake
  lock is identified in this baseline, but this is a baseline snapshot, not the
  required G10 during-run `dumpsys power` record.
- Connectivity: 491 lines; one `NetworkAgentInfo`, its transport is Wi-Fi and
  it is validated; 0 `NetworkAgentInfo` lines with a Bluetooth transport;
  5 `NetworkOffer` capability lines list Bluetooth (offers, not a connection);
  0 lines mention `TRANSPORT_BLUETOOTH` or `BluetoothTethering`; active default
  network is 111 (Wi-Fi). SSID/BSSID/MAC are deliberately not copied.
- `dumpsys bluetooth_manager`: `mTetherOn: false`. `dumpsys wifi`:
  `Stopped SoftApManagers: 0 total`. `ip -o link`: no bt-pan/PAN interface.
  Bluetooth tethering is **not active**.
- With no primary app installed there is no live two-phone BLE link and no
  ride layout with the E03 map on the companion.

## Commands actually run (all read-only)

- `adb devices -l`; `adb version`; `adb -s b9bd7568 shell getprop` for
  manufacturer, model, device, Android release/API, build id, hardware, ABI and
  fingerprint.
- `adb shell pm list packages` (filtered `velocompanion`);
  `pm list packages com.velocompanion.primary`; `dumpsys package
  com.velocompanion.companion` (version, flags, install/update times,
  permissions); `pm path`; `adb pull` of the installed APK to a local temp
  file, `tar -tf` inspection of its native libraries and SHA256; temp file
  deleted. No APK was installed or launched.
- `adb shell "run-as com.velocompanion.companion wc -l ..."` and read-only
  `cat` of both journal files to count events and check for `position_draw`
  and historical `network` lines.
- `adb shell settings get global bluetooth_on|airplane_mode_on|wifi_on`;
  `dumpsys battery`; `dumpsys power`; `dumpsys connectivity`;
  `dumpsys bluetooth_manager` (filtered); `dumpsys wifi` (filtered);
  `ip -o link`.
- `git status --short --branch`, `git rev-parse HEAD`, `git fetch origin`,
  `git rev-parse origin/main` (main was clean at
  `c864ea97b7277775a23fe302e8bec7e603424525` before this branch);
  `tickets.py find 3.5`; `tickets.py trace epic-e03-map-and-position`.

No build was installed, no app was launched, no airplane-mode/tethering/
Bluetooth/Wi-Fi setting was toggled, no pairing or app data was changed or
erased, and no discharge was started.

## G10 / OKR-3 result: NOT EXECUTED / open

| Requirement | Required by the story | Actual status and why |
| --- | --- | --- |
| E03-REQ-116 | Run the G10 full discharge with the map and Bluetooth tethering active | **NOT RUN.** Only one phone is attached; there is no second phone/primary, no tethering path, no human driver for the hours-long run, and the installed build has no E03 map. |
| E03-REQ-117 | Keep the ride layout, map, screen on and tethering active during the discharge | **NOT MET.** The installed 0.7.1 (20) APK contains no MapLibre/E03 map; the screen baseline is `Dozing`; tethering is not active (`mTetherOn: false`, no Bluetooth network). |
| E03-REQ-118 | Compare the shutdown time with the 4-hour OKR-3 Passable floor | **NOT MEASURED.** No discharge was run, so no shutdown time exists and no comparison is claimed. |
| E03-REQ-119 | Keep the `network` journal lines so the tethering share is visible | **NO G10 LINES.** 17 historical network lines exist (including four Bluetooth lines from the 2026-12-25 E06 stand), but they are not from a G10 run and cannot show the discharge share. |
| E03-REQ-120 | Show no held wake lock in the G10 record | **NOT RECORDED.** Only a baseline `dumpsys power` exists (two system locks); no during-run proof. |
| E03-REQ-121 | The OKR-3 result comes only from the G10 stand run, not JVM/emulator | **UPHELD.** No JVM or emulator result is offered; no OKR-3 result is claimed. |
| E03-REQ-122 | Record device model, Android version, battery, dumpsys output and journal exports with the result | **BASELINE ONLY.** Model/Android/battery/baseline dumpsys and existing journal counts are recorded here; there is no G10 run result, no shutdown record and no G10 journal export. |
| E03-REQ-123 | State a shortfall and do not claim Passable if under 4 hours | **N/A (not reached).** No time was measured; all OKR-3 bands (Passable 4 h, Good 6 h, Excellent 8 h) are unclaimed. |
| E03-REQ-124 | Use the E03 map renderer in the ride layout | **NOT MET IN THE INSTALLED BUILD.** The installed APK has no `libmaplibre.so` and predates S1/S2; the current-main local APK with the map is not installed. |
| INV-1, INV-5, INV-7, INV-16 | BLE-only link; explicit unavailable state; no telemetry; no map data on the wire | No code path was changed and no run was executed; no telemetry/upload was used. The evidence is local. These invariants are not turned into G10 evidence by this record. |

No OKR-3 band is claimed. G10/OKR-3 is **NOT EXECUTED / OPEN** because the
required two-phone stand (primary with the app, companion on the E03-map
build, working Bluetooth tethering active, rider for the full 100%→shutdown
run) is not available in this session. A full discharge would also change the
phone state and was not started.

## What would unblock it

1. Attach two real phones (for example the E06 primary `39b58b73` and the
   companion) and install a current build with the E03 map in the ride layout
   on the companion.
2. Bring up the E06 classic Bluetooth-tethering path: classic system bond on
   the pair, companion «Доступ да інтэрнэту» on, companion Wi-Fi off, verified
   `up · bluetooth` network state.
3. Have a person charge the companion to 100%, open the ride layout with the
   E03 map, keep the screen on (`FLAG_KEEP_SCREEN_ON`), keep the live link and
   tethering active, and discharge to shutdown while recording the start/end
   times and percentages.
4. Record the shutdown time against the 4-hour Passable floor; capture the
   `network` lines from that run; capture `dumpsys power` during the run showing
   no held wake lock; record companion model and Android version, battery,
   `dumpsys` output and journal exports. If the time is under 4 hours, state
   the shortfall and do not claim Passable/Good/Excellent. If the API 33
   companion is used, record the deviation from the A-8 Android 8–10 reference
   device.
5. Add a new dated evidence record and update the plan only from those actual
   results. Do not mark G10/OKR-3 passed without them.

## Files

- `device-inventory.txt` — `adb devices -l`, `adb version`, device properties.
- `companion-app.txt` — installed packages, version/timestamps, installed APK
  native-library inspection (no MapLibre), local current APK note.
- `companion-journal.txt` — read-only journal line/event counts, no
  `position_draw`, existing `network` count, first/last lines.
- `companion-network-lines-existing.txt` — the 17 historical `network` lines,
  labelled as not a G10 run.
- `device-state.txt` — read-only settings, battery, power, connectivity,
  Bluetooth/Wi-Fi tethering baseline.
- `summary.md` — this record.
