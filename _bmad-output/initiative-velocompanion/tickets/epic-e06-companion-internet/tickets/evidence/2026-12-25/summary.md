# E06 s01 emulator evidence — 2026-12-25

Device: `Pixel_9` AVD, Android 17 (API 37), 1080×2424, density 420, port
`emulator-5556`; debug builds of both apps from branch `feat/e06-s01-network`.
No physical phone was used or modified. This is an emulator check, not the G8 /
G10 / F-2 two-phone stand (those stay HITL in E06 s02).

## Companion

- `e06-companion-up-wifi.png` / `.xml`: diagnostics block row «Сеть:
  состояние: up · транспорт: wifi» while the emulator is connected to
  `AndroidWifi`. This is the E06-REQ-14 diagnostics line; it is built from the
  same `NetworkProbe` that E03 reads.
- `e06-companion-airplane.png` / `.xml`: after
  `adb shell cmd connectivity airplane-mode enable` the same row shows
  `состояние: dropped · транспорт: none` (E06-REQ-07). After airplane mode was
  disabled the row came back through `no_upstream · none` and then
  `up · wifi` (E06-REQ-08), which also shows the Wi-Fi reserve path.
- `companion-network-journal-lines.txt` (from
  `files/journal/journal-v1-000001.log`, pulled with `adb exec-out run-as
  com.velocompanion.companion cat ...`): the journal wrote one `network` line per
  change with only `state` and `transport`, e.g.
  `...|session=none|event=network|state=up|transport=wifi` and
  `...|event=network|state=dropped|transport=none`; no line carries any other
  field or content. The lines are `session=none` because no ride session was
  open in this run.
- `e06-companion-no-map.png` / `.xml`: the ride screen (no map renderer yet,
  E03) shows «Нет карты» and «Тетеринг на основном телефоне» with no tethering
  action or button. The hint is E02's existing placeholder; E06 did not change
  the band (E06-REQ-33..35).

The AVD's default network was cellular. E06's preference chain is the
primary-provided Bluetooth tethering and the rider's Wi-Fi reserve, so the probe
reported `off · none` while only the AVD cellular network existed; after
`cmd wifi connect-network AndroidWifi open` it reported `up · wifi`. Cellular is
not an E06 transport (E03 decides how the map uses any internet path).

## Primary

- `e06-primary-card.png` / `.xml`: onboarding screen shows the «Интернет для
  руля» card with the Bluetooth-tethering explanation and the action «Открыть
  настройки тетеринга» (E06-REQ-29).
- Tapping the action opened
  `com.android.settings/.Settings$TetherSettingsActivity` (`Hotspot & tethering`);
  see `e06-primary-tether-settings.png` / `.xml` and
  `primary-after-tap-activity.txt`. This proves E06-REQ-30 on the AOSP emulator.
  The `ACTION_WIRELESS_SETTINGS` fallback is covered by the JVM
  `TetheringGuidanceTest` (the emulator has the tethering screen, so the fallback
  path cannot be forced without changing the ROM).
- `primary-settings-before.txt` and `primary-settings-after.txt` are identical:
  `wifi_on=1`, `bluetooth_on=1`, `airplane_mode_on=0`. The card only started a
  system settings screen; it changed no network setting (E06-REQ-32).

## Not proven here (open HITL)

- Real Bluetooth tethering (`TRANSPORT_BLUETOOTH` / PANU) on a two-phone stand,
  airplane-mode behaviour on real radios, no application SoftAp in `dumpsys
  wifi`, the API-name grep on a real tree, and the two-phone acceptance stay for
  E06 s02 (G8/F-2).
- G10/OKR-3 full discharge with tethering active is not measured; only the
  `network` journal line format/state transitions are proven. See
  `docs/journal-format-v1.md`.
