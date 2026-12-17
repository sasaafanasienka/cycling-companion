# E04 s01 — стендовая/HITL-проверка: доступ к уведомлениям и фильтр на primary

- **Дата проверки:** 2026-12-17, 14:34–14:38 (Europe/Minsk, +03:00).
- **Исполнитель:** стендовый инженер E04, реальные телефоны через `adb` (не JVM, не эмулятор).
- **Репозиторий:** `C:\DIY\cycling-companion`, ветка `main`, HEAD `34354d1`; рабочее дерево было и осталось чистым. Код, версия и данные приложений не менялись; uninstall/clear-data не выполнялись.
- **История:** `_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md`, E04-REQ-01..11 (и связанные пункты по фильтру).

## Устройства

| Роль | Серийник | Модель | Android | Приложение |
| --- | --- | --- | --- | --- |
| primary | `<primary>` | Xiaomi 2203129G | 14 (SDK 34) | `com.velocompanion.primary` 0.6.0 (17) |
| companion | `<companion>` | Redmi 2201117TG | 13 (SDK 33) | `com.velocompanion.companion` 0.6.0 (17) |

Оба экрана были Awake, PIN не потребовался. На primary SIM MTS BY в сети (в этой проверке не использовалась).

## 1. Установка и объявленный слушатель — ПОДТВЕРЖДЕНО

Факты из `dumpsys package com.velocompanion.primary` (см. `00-initial-metadata.txt`):

- `versionName=0.6.0`, `versionCode=17`, `minSdk=29`, `targetSdk=36`;
- `installerPackageName=dev.imranr.obtainium`, `firstInstallTime=2026-12-13 23:05:49`, `lastUpdateTime=2026-12-17 13:44:18`;
- `pkgFlags=[ DEBUGGABLE HAS_CODE ALLOW_CLEAR_USER_DATA ]` — установлен **debug**-вариант;
- в пакете объявлен сервис
  `9c0ad36 com.velocompanion.primary/.notifications.PrimaryNotificationListener`,
  фильтр `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`, action
  `android.service.notification.NotificationListenerService`.

Установка уже существовала и выполнена через Obtainium (проектный `scripts/release.ps1` публикует именно debug-APK, см. README). **Переустановка не делалась** — данные пары и журналы сохранены. Свежая сборка APK из HEAD `34354d1` и сравнение хеша установленного APK с ней не выполнялись (это не требовалось и не делалось).

### Строка в системном списке — ПОДТВЕРЖДЕНО, с ROM-особенностью

Открыт системный экран `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`:

```powershell
adb -s <primary> shell am start -a android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
```

Resumed activity: `com.android.settings/.Settings$NotificationAccessSettingsActivity`.
Список не пустой: в разделе «Разрешено» видны Android Auto, Bullet screen notification, Mi Fitness, **Velocompanion primary**, Zepp; ниже — «Запрещено» (Контакты, Android System Intelligence, AIFA и др.).

- В верхнеуровневом списке на этом Xiaomi (Android 14) строка называется **«Velocompanion primary»** — это `@string/app_name`, а не label сервиса.
- После нажатия на строку открылся экран деталей (`.SubSettings`), где показаны:
  - `Velocompanion primary`;
  - **`Velocompanion: уведомления на руле`** — это объявленный `@string/notification_listener_label`;
  - переключатель «Доступ к уведомлениям» (включён).

Доказательства: `02-system-list.png/.xml` (верхний список), `03-system-detail.png/.xml` (label сервиса). То есть метка слушателя rider-visible в системном UI, но на MIUI верхняя строка списка показывает имя приложения. Если приёмка требует именно label сервиса в заголовке строки верхнего списка, это ROM-специфика и требует решения PO/человека (см. «Открытые пункты»).

## 2. Grant / revoke / re-read on resume — ПОДТВЕРЖДЕНО

### Исходное состояние: доступ есть

- `enabled_notification_listeners` содержит
  `com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener`.
- На экране `PrimaryActivity`, секция «Уведомления»:
  - заголовок «Уведомления»;
  - **«Доступ к уведомлениям есть»**;
  - одна кнопка **«Открыть настройки доступа»**;
  - три фильтра: «Все приложения», «Только звонки», «Избранные»; выбран **«Только звонки»**;
  - в избранном — тестовая строка `G6Test` (не персональные данные).
- Доказательства: `01-primary-granted.png/.xml`.
- Состояние фильтра до проверки (SharedPreferences через `run-as`):
  `filter=calls_only` («Только звонки»), favourites=`G6Test`.

### Отзыв и resume

```powershell
adb -s <primary> shell cmd notification disallow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener
```

Команда вернула exit 0. На MIUI secure-настройка обновляется асинхронно: сразу после команды `settings get secure enabled_notification_listeners` ещё показывал старое значение, а через короткий интервал (после повторного чтения) primary в списке уже не было. Перед проверкой resume был сделан Home и повторный запуск `PrimaryActivity`; `enabled_notification_listeners` к этому моменту уже не содержал primary.

Результат после возврата (onResume):

- в секции «Уведомления» показано **«Нет доступа к уведомлениям»** (красным);
- причина: **«Слушатель уведомлений выключен или отозван в системных настройках: руль не узнает об уведомлениях.»**;
- ровно одна кнопка **«Открыть настройки доступа»** (в UI-дампе — одно вхождение текста);
- фильтры и избранное остаются на экране, выбранный фильтр по-прежнему «Только звонки».
- Доказательства: `04-primary-denied.png/.xml`.

### Companion во время отказа

- Companion остался на `com.velocompanion.companion/.ui.RideActivity` (экран поездки открыт и доступен).
- В UI-дампе companion **нет** строк «Нет доступа», «доступа к уведомлениям», «Доступ к уведомлениям» и вообще нет access-denied карточки/чипа — только экран поездки.
- На снимке экран показывал `— нет данных` / «Нет карты» / «Тетеринг на основном телефоне»; это состояние данных, а не блокировка экрана. Связь/BLE и G6 в этой проверке не перепроверялись.
- Доказательства: `05-companion-during-primary-denial.png/.xml`.

### Кнопка «Открыть настройки доступа»

- Нажатие на кнопку в состоянии отказа (координата центра из UI-дампа: `540,1255`).
- Resumed activity после нажатия: `com.android.settings/.Settings$NotificationAccessSettingsActivity`.
- Значит, приложение ведёт в системный экран `ACTION_NOTIFICATION_LISTENER_SETTINGS`, а не в runtime-диалог.
- Доказательства: `06-button-opens-settings.png/.xml`; системный список после отказа (primary отсутствует в «Разрешено»).

### Повторная выдача и re-read on resume

```powershell
adb -s <primary> shell cmd notification allow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener
```

- После команды `enabled_notification_listeners` снова содержит primary (проверено опросом, примерно через 1 с).
- Возврат в приложение клавишей Back: resumed activity снова `com.velocompanion.primary/.ui.PrimaryActivity`.
- UI обновился без перезапуска процесса до **«Доступ к уведомлениям есть»**; выбранный фильтр остался «Только звонки» (отмечен radio + подтверждено `calls_only` в prefs).
- Доказательства: `07-primary-regranted.png/.xml`.

### `requestPermissions` и listener

- Аудит исходников: `NotificationListenerAccess.kt` читает только `Settings.Secure` (`enabled_notification_listeners`); `PrimaryActivity.openListenerSettings()` делает `startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))` (`PrimaryActivity.kt:310-316`). `RequestMultiplePermissions` в `PrimaryActivity.kt:114` — это launcher для обычных runtime-разрешений, не для listener. Код не менялся.
- На стенде подтверждено observable-поведение: кнопка из отказа открывает именно системный экран настроек доступа; включение/отключение доступа меняется через системный экран/`cmd notification`, а приложение перечитывает состояние на resume.

## 3. Итоговое состояние — доступ оставлен включённым

Проверено в 14:37:38 (`08-final-state.txt`):

- `enabled_notification_listeners` снова содержит
  `com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener` — **special access оставлен включённым**;
- SharedPreferences `velocompanion.notifications.xml`: `filter=calls_only`, favourites=`G6Test` — **фильтр остался в исходном состоянии «Только звонки»** (он не менялся в ходе проверки);
- primary в foreground: `com.velocompanion.primary/.ui.PrimaryActivity`; companion в foreground: `com.velocompanion.companion/.ui.RideActivity`;
- оба приложения 0.6.0 (17), установлены Obtainium; данные сохранены;
- `git status --porcelain` пуст (рабочее дерево чистое).

## Команды (основные)

```powershell
adb devices -l
adb -s <primary> shell dumpsys package com.velocompanion.primary   # версия, installer, flags, listener service
adb -s <primary> shell settings get secure enabled_notification_listeners
adb -s <primary> shell run-as com.velocompanion.primary cat shared_prefs/velocompanion.notifications.xml
adb -s <primary> shell am start -a android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
adb -s <primary> shell uiautomator dump /sdcard/e04s01-*.xml
adb -s <primary> shell screencap -p /sdcard/e04s01-*.png
adb -s <primary> pull /sdcard/e04s01-* C:\DIY\cycling-companion-stand-evidence\e04-s01\
adb -s <primary> shell input tap 600 1356                  # открыть детали строки Velocompanion
adb -s <primary> shell cmd notification disallow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener
adb -s <primary> shell input keyevent KEYCODE_HOME
adb -s <primary> shell am start -n com.velocompanion.primary/.ui.PrimaryActivity
adb -s <primary> shell input tap 540 1255                  # кнопка «Открыть настройки доступа» в состоянии отказа
adb -s <primary> shell cmd notification allow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener
adb -s <primary> shell input keyevent KEYCODE_BACK
```

## Файлы доказательств

| Файл | Содержание |
| --- | --- |
| `00-initial-metadata.txt` | серийники, модели, Android, версии/установка/flags, listener, secure setting, prefs на старте |
| `01-primary-granted.png/.xml` | primary: «Доступ к уведомлениям есть», кнопка, три фильтра, «Только звонки», `G6Test` |
| `02-system-list.png/.xml` | системный список `ACTION_NOTIFICATION_LISTENER_SETTINGS`: Velocompanion в «Разрешено» |
| `03-system-detail.png/.xml` | детали Velocompanion: `Velocompanion: уведомления на руле`, переключатель доступа включён |
| `04-primary-denied.png/.xml` | primary после отзыва и resume: «Нет доступа к уведомлениям», причина, одна кнопка |
| `05-companion-during-primary-denial.png/.xml` | companion на RideActivity во время отказа: нет access-карточки/чипа |
| `06-button-opens-settings.png/.xml` | после нажатия кнопки: системный `NotificationAccessSettingsActivity` |
| `07-primary-regranted.png/.xml` | primary после повторной выдачи и Back: снова «Доступ к уведомлениям есть», фильтр «Только звонки» |
| `08-final-state.txt` | финальное состояние: доступ включён, фильтр/избранное сохранены, activity, чистый git |
| `SHA256SUMS.txt` | SHA-256 перечисленных файлов |

## Открытые пункты / что должен проверить человек

1. **Label в заголовке системного списка.** На Xiaomi 2203129G / Android 14 верхняя строка списка показывает `@string/app_name` «Velocompanion primary»; `@string/notification_listener_label` «Velocompanion: уведомления на руле» виден на детальном экране после открытия строки. Если E04-REQ-02 принимается только по заголовку строки верхнего списка, нужно решение PO/человека: это поведение системного UI MIUI, а не отсутствие объявленной метки. По факту метка объявлена в manifest (`primary/src/main/res/values/strings.xml:57`, `AndroidManifest.xml:85-93`) и отображается системой в деталях listener.
2. **Происхождение APK.** На primary уже стоял debug 0.6.0 (17) из Obtainium; переустановка из локальной сборки HEAD не выполнялась по условию задачи (сохранить пару/журналы). Если для приёмки нужен именно свежесобранный APK с HEAD `34354d1`, человеку нужно отдельно решить вопрос установки `adb install -r` с сохранением данных (сейчас не делалось).
3. **Асинхронность `cmd notification disallow_listener` на MIUI.** Команда возвращает 0, но `settings get secure enabled_notification_listeners` обновляется не мгновенно; перед проверкой resume нужно дождаться фактического изменения списка (в этой проверке — повторное чтение через короткий интервал). Это стоит учитывать в следующих стендовых прогонах.
4. **Вне рамок s01.** В этом прогоне не проверялись реальные BLE-данные/G6, доставка уведомлений на companion и три фильтра в работе; companion на снимке был на RideActivity с «— нет данных» / «Нет карты». Проверено только требование s01: экран поездки остаётся доступным, access-denied карточки/чипа нет. G6 не повторялся (как и указано в задании).
