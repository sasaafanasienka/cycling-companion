# E03 S6 evidence — F-2 (PANU on API 26–29 vendor-ROM) NOT RUN (open) — 2026-12-26

This folder records the actual read-only stand inventory on 2026-12-26 and the
fact that the **F-2 spike was NOT EXECUTED**. Its PANU result, the network
observations for tethering on and off, the support consequence and the owner
sign-off all remain open. No JVM, emulator or API 33 result is used to answer
F-2. No phone state, pairing or data was changed; all commands were read-only.

## Devices actually found

`adb devices -l` lists exactly one real phone (`device-inventory.txt`):

- companion `b9bd7568` — Xiaomi 2201117TG (Redmi Note 11, `spes`),
  Android 13 / API 33, arm64-v8a, build `TKQ1.221114.001 test-keys`.

No device on API 26–29 is attached and no vendor ROM of that API floor is
available. The attached phone is API 33 and cannot answer the API 26–29
vendor-ROM question. `adb -s 39b58b73 get-state` returns
`error: device '39b58b73' not found`: the modern primary used in the E06
two-phone evidence of 2026-12-25 is not attached now. No second phone and no
emulator are attached.

## Prior evidence (does not answer F-2)

The E06 two-phone run of 2026-12-25 (companion API 33 `b9bd7568` + primary
API 34 `39b58b73`) observed a PANU failure on that pair (BNEP error `0x3`, no
Bluetooth network), but its record explicitly states the run does **not**
answer or close F-2 because no API 26–29 device was attached. This S6 record
does not convert that API 33/34 observation into an answer for API 26–29
vendor ROMs.

## Current state (read-only)

`device-state.txt` and `companion-app-and-journal.txt` record:

- Only `com.velocompanion.companion` 0.7.1 (versionCode 20) is installed;
  `com.velocompanion.primary` is not installed. `lastUpdateTime=2026-12-25
  12:36:49`; `firstInstallTime=2026-12-16 11:48:01`.
- `bluetooth_on=1`, `airplane_mode_on=0`, `wifi_on=1`. Battery: AC powered,
  `status: 5`, `level: 100`, `scale: 100`.
- `dumpsys bluetooth_manager`: `mTetherOn: false` — Bluetooth tethering is
  **not active**.
- `dumpsys connectivity` (filtered; SSID/BSSID/MAC not copied): 491 lines,
  active default network is 111, 1 `NetworkAgentInfo` line, 0
  `NetworkAgentInfo` lines with a Bluetooth transport, 0 lines mentioning
  `TRANSPORT_BLUETOOTH` or `BluetoothTethering`.
- `ip -o link`: no `bt-pan`/PAN interface.
- The two existing journals hold 27,190 lines, last line
  `2026-12-26T11:11:32.270Z`; events include 22,420 `draw` and **0
  `position_draw`**. There are 17 historical `network` lines; the latest is
  `...event=network|state=up|transport=wifi` at `2026-12-26T11:11:32.270Z`.
  No new `network` line appeared during this session and none is a tethering
  on/off observation for F-2.

## Commands actually run (all read-only)

- `adb devices -l`; `adb version`; `adb -s b9bd7568 shell getprop` for
  manufacturer, model, device, Android release/API, build id, fingerprint,
  hardware and ABI; `adb -s 39b58b73 get-state`.
- `adb -s b9bd7568 shell pm list packages` (filtered `velocompanion`);
  `pm list packages com.velocompanion.primary`; `dumpsys package
  com.velocompanion.companion` (version, install/update times).
- `adb -s b9bd7568 shell settings get global bluetooth_on|airplane_mode_on|wifi_on`;
  `dumpsys battery`; `dumpsys bluetooth_manager` (filtered `mTetherOn`);
  `dumpsys connectivity` (filtered summary); `ip -o link` (interface names).
- `adb -s b9bd7568 shell "run-as com.velocompanion.companion wc -l
  files/journal/journal-v1-000001.log files/journal/journal-v1-000002.log"`
  and read-only `cat` of both journal files for event counts and the
  `network` lines. (The shell wildcard `files/journal/journal-v1-*.log` is not
  expanded through `adb`; the two files are named explicitly.)
- `git status --short --branch`, `git rev-parse HEAD`, `git fetch origin`,
  `git rev-parse origin/main`; `tickets.py find 3.6`;
  `tickets.py trace epic-e03-map-and-position`.

No build was installed, no app was launched, no airplane-mode/tethering/
Bluetooth/Wi-Fi setting was toggled, and no pairing record or app data was
changed or erased.

## F-2 spike result: NOT EXECUTED / open

| Spike acceptance criterion | Required by the spike | Actual status and why |
| --- | --- | --- |
| AC1 — PANU result | An API 26–29 vendor-ROM companion and a modern primary; classic pairing; system Bluetooth tethering on the primary and «Доступ да інтэрнэту» on the companion; repeats with the app's LE-first flow and companion Wi-Fi off and on; record whether PANU connects without non-public APIs | **NOT RUN.** No API 26–29 device is attached, the modern primary is absent, tethering is off and there was no human stand session. No yes/no answer is claimed. |
| AC2 — Network observations | Companion `network` state and `network` journal lines for tethering on and off; raw `dumpsys` | **NOT CAPTURED FOR F-2.** Only a baseline snapshot exists (Wi-Fi active, tethering off, no Bluetooth network/PAN interface). The 17 historical `network` lines predate this session and are not tethering on/off observations. |
| AC3 — Support consequence | State whether API 26–29 companions can be supported for maps or need an explicit no-map state; reference E03 | **NOT DECIDED.** Old devices are not claimed supported for the map; the existing E03 rule that every companion without a validated network shows the explicit no-map state is unchanged, and no explicit old-device no-map decision is recorded by this spike. |
| AC4 — Owner sign-off | A dated owner confirmation in the spike Notes | **NONE.** No sign-off exists and none is claimed; the spike file is not edited by this PR. |

F-2 is open because the required hardware and conditions are not present:
no API 26–29 vendor-ROM companion, no modern primary, no active system
Bluetooth tethering, and no human operator for the classic-pairing/LE-first,
Wi-Fi on/off repeats, raw `dumpsys` and journal capture. JVM, emulator and the
API 33 phone are not evidence for this question, and no non-public API or PANU
workaround is used.

## What would unblock it

1. Attach an API 26–29 vendor-ROM companion and a modern primary (for example
   the E06 primary `39b58b73` or another modern phone) and install the current
   build on both.
2. Pair them classically; enable system Bluetooth tethering on the primary and
   «Доступ да інтэрнэту» on the companion.
3. Repeat with the app's LE-first flow, with companion Wi-Fi off and on.
4. Capture raw `dumpsys` output, the companion network state and `network`
   journal lines for tethering on and off.
5. Record in the spike Notes whether PANU came up without non-public APIs, the
   resulting support consequence for API 26–29 companions (support or explicit
   no-map), and obtain the owner's dated sign-off.
6. Add a new dated evidence record and update the plan only from those actual
   results. Do not mark F-2 passed without them.

## Files

- `device-inventory.txt` — `adb devices -l`, `adb version`, device properties,
  absence of the E06 primary.
- `device-state.txt` — read-only settings, battery, connectivity summary,
  Bluetooth tethering state, interfaces.
- `companion-app-and-journal.txt` — installed packages/version, journal counts,
  historical `network` lines.
- `summary.md` — this record.
