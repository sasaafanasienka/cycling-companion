# Emulator evidence — story 1.7 (2026-12-16)

Environment: `emulator-5554`, AVD `Pixel_9` (`sdk_gphone16k_x86_64`, API 37/Android 16,
Google APIs PlayStore image). Both **debug** APKs were rebuilt from the branch and
installed with `adb install -r`. This is an emulator, not the two physical stand
phones; the physical-phone rows stay open in the PR.

## Foreground services

Companion while its BLE runtime permissions are granted:

```text
* ServiceRecord{37c0671 u0 com.velocompanion.companion/.app.CompanionLinkService c:com.velocompanion.companion}
  isForeground=true foregroundId=7107 types=0x00000010
  foregroundNoti=Notification(channel=companion_link ... flags=ONGOING_EVENT|ONLY_ALERT_ONCE|NO_CLEAR|FOREGROUND_SERVICE ...)
```

`0x00000010` is `FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE`; `foregroundId=7107`.

Companion without `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN`: no `CompanionLinkService`
is present. After granting both permissions and resuming the activity, the service
above starts. This is the API 34+ permission gate.

Primary `RideSessionService` (there is no BLE peer on the emulator, so it was
started directly in the debug app process to inspect the runtime type; the normal
link path is still covered only by the two-phone stand):

```text
* ServiceRecord{abd1765 u0 com.velocompanion.primary/.app.RideSessionService c:com.android.shell}
  isForeground=true foregroundId=7108 types=0x00000018
  foregroundNoti=Notification(channel=ride_session ... flags=ONGOING_EVENT|ONLY_ALERT_ONCE|NO_CLEAR|FOREGROUND_SERVICE ...)
```

`0x00000018` = `FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE | FOREGROUND_SERVICE_TYPE_LOCATION`.

## Notifications

`dumpsys notification --noredact` shows:

- `com.velocompanion.companion` id `7107`, channel `companion_link`, channel
  `mImportance=2` (`IMPORTANCE_LOW`), record flags `ONGOING_EVENT|ONLY_ALERT_ONCE|NO_CLEAR|FOREGROUND_SERVICE`.
- `com.velocompanion.primary` id `7108`, channel `ride_session`, channel
  `mImportance=2` (`IMPORTANCE_LOW`), record flags `ONGOING_EVENT|ONLY_ALERT_ONCE|NO_CLEAR|FOREGROUND_SERVICE`.

## Power

`adb shell dumpsys power` while both services were running:

```text
Wake Locks: size=0
```

No application wake lock was held. The only companion/primary entries in the
wake-lock log were short platform `*launch*` and
`NotificationManagerService:post:<package>` entries, acquired and released.
The primary identity wake lock is not triggered on an emulator with no BLE link;
its timeout/release is covered by `PrimaryWakeLockTest` and the two-phone
`dumpsys power` row remains open.

## Battery step

Companion onboarding (`uiautomator dump`) shows the battery section with vendor
text and an `Открыть настройки батареи` button. Tapping it produced:

```text
START u0 {act=android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS xflg=0x4 cmp=com.android.settings/.Settings$AppBatteryUsageActivity}
  with LAUNCH_MULTIPLE from uid 10230 (com.velocompanion.companion)
```

Primary onboarding shows the same battery section. Tapping it produced:

```text
START u0 {act=android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS xflg=0x4 cmp=com.android.settings/.Settings$AppBatteryUsageActivity}
  with LAUNCH_MULTIPLE from uid 10233 (com.velocompanion.primary)
```

The emulator's Settings build routes the action to its `App battery usage` screen;
the action sent is exactly `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.

## Screenshots

- `companion-onboarding-battery-emulator.png` — companion battery step, vendor text and button.
- `companion-battery-settings-emulator.png` — system battery screen opened from companion.
- `primary-onboarding-battery-emulator.png` — primary battery step, vendor text and button.
