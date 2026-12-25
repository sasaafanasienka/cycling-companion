# E06 s02 stand availability evidence — 2026-12-25

Read-only observations for E06 story 6.2 (G8, F-2, G10/OKR-3). These are
facts about the current stand, not a stand run: no unlock, install or app
launch was performed, no setting or radio was changed, no tethering or
pairing was touched, and no discharge run was started. JVM and emulator checks
do not close any of these HITL items.

Collection time: 2026-12-25 12:23:11 +03:00 (09:23:11Z), from the computer
running `adb`. Raw outputs are beside this file.

## Devices attached

`adb devices -l` (`adb-devices.txt`):

```text
List of devices attached
b9bd7568               device product:spes_global model:2201117TG device:spes transport_id:4
```

- Only the companion is attached: serial `b9bd7568`, Redmi `2201117TG`
  (`spes_global`, `spes`), Xiaomi, Android 13 / API 33, security patch
  2024-10-01, build fingerprint
  `Redmi/spes_global/spes:13/TKQ1.221114.001/V816.0.8.0.TGCMIXM:user/release-keys`
  (`companion-getprop.txt`). Device clock: 2026-12-25 12:23:14 +03:00.
- The previously used primary serial `39b58b73` is not attached:
  `adb -s 39b58b73 get-state` returns `error: device '39b58b73' not found`
  (`primary-absent.txt`). No claim is made about that phone's current state.
- No device with API 26–29 is attached. The only attached device is API 33.

## Companion app installed

(`companion-app-version.txt`, `companion-packages.txt`)

- `com.velocompanion.companion`, `versionName=0.7.0`, `versionCode=19`,
  `minSdk=26`, `targetSdk=36`; last update 2026-12-25 10:10:57; first install
  2026-12-16 11:48:01.
- The package list filtered for `velocompanion` contains only
  `com.velocompanion.companion`; the primary package is not installed here.

## Read-only radio / battery baseline

(`companion-radio-settings.txt`, `companion-battery.txt`,
`companion-power-filtered.txt`, `companion-dumpsys-wifi-filtered.txt`)

- `airplane_mode_on=0`, `bluetooth_on=1`, `wifi_on=1`.
- Battery `level=100`, `scale=100`, `AC powered=true`, `status=5`.
- `mWakefulness=Awake`; `mHoldingWakeLockSuspendBlocker=true`;
  `mHoldingDisplaySuspendBlocker=true`; `Wake Locks: size=1`. This is a
  snapshot of the phone as it was, not a G10 measurement.
- `dumpsys wifi` baseline excerpt: `Stopped SoftApManagers: 0 total`,
  SoftAp failure counters are zero, `mSoftApTetheredEvents:` and
  `mSoftApLocalOnlyEvents:` are empty. No Bluetooth tethering/`Up` state was
  established, so this is **not** the G8 SoftAp check (E06-REQ-38 stays open).

## Checks that did run (not HITL closure)

- Source grep over `companion/src/main`, `primary/src/main` and
  `protocol/src/main` (`.kt`, `.xml`, `.java`, `.kts`) for `BluetoothPan`,
  `TetheringManager`, `BluetoothProfile.PAN` and `getDeclaredMethod`: **0
  matches** (`forbidden-api-grep.txt`). This is the static part of the G8 API
  scan only; it does not substitute for the two-phone G8 run.
- `.\gradlew.bat test` — BUILD SUCCESSFUL; XML reports: `:protocol` 85,
  `:primary` 322, `:companion` 699 tests; 0 failures, 0 errors, 0 skipped.
- `.\gradlew.bat assembleDebug` — BUILD SUCCESSFUL.
- `.\gradlew.bat lint` — BUILD SUCCESSFUL; primary 0 errors / 1 warning
  (`UseKtx` in `AndroidNotificationIconRenderer.kt` as pre-existing),
  companion `No issues found.`
- `.\gradlew.bat check` — BUILD SUCCESSFUL; includes
  `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`.
- No emulator was started and no real-phone acceptance was performed.

## Open HITL — not executed and not claimed

- **G8 (E06-REQ-36..41, E06-REQ-48): open.** Requires both real phones with
  the pair live, the rider enabling Bluetooth tethering on the primary, then
  airplane mode; companion state/journal `Up` (Bluetooth preferred) then
  `Off`/`Dropped`; `dumpsys wifi` with tethering active proving no
  application SoftAp; the primary card opening the system tethering screen;
  the companion no-map instruction; and `dumpsys`/journal exports recorded
  with the plan. The primary is absent, and the state-changing rider steps
  are forbidden for this read-only check.
- **F-2 (E06-REQ-42..43): open, unanswered.** Whether PANU comes up on a
  companion with API 26–29 vendor ROM without non-public APIs cannot be
  observed: no such device is attached. No code or assumption closes it.
- **G10 / OKR-3 (E06-REQ-44..47, E06-REQ-48): open.** No full discharge was
  started. There is no shutdown time to compare with the 4-hour `Passable`
  floor, no tethering-active run, and no `network` journal lines from that
  run; none were fabricated or exported. The battery/power outputs above are
  only the baseline snapshot.

The stand procedure and the result placeholders remain in the story plan:
[story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md](../../story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md).
