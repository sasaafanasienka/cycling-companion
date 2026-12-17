# Velocompanion — стенд bug 15 / bug 16 на fixes-сборке (2026-12-17, вечер)

Стенд: primary (Xiaomi 2203129G / 12 Lite, Android 14) и companion (Redmi 2201117TG / Note 11, Android 13). Репозиторий `main` = e277c2d; код не менялся, коммитов/релизов нет, статусы багов/планов не трогались. Установлены подготовленные APK (versionName 0.6.0, versionCode 17, debug, оба фикса): `velocompanion-primary-0.6.0-fixes-debug.apk`, `velocompanion-companion-0.6.0-fixes-debug.apk`. Данные/пары не очищались. Серийники и реальные MAC в отчёт не попали: ниже используются `<identity>`, `<identity>`, `<rpa>`, `<rpa>`; локально в raw-файлах они есть, при передаче наружу заменяются.

## 1. Baseline до установки (23:31–23:32 local)

- Оба телефона online; Bluetooth on, airplane off.
- Установлено: `com.velocompanion.primary` 0.6.0 (versionCode 17, lastUpdateTime 13:44:18) и `com.velocompanion.companion` 0.6.0 (versionCode 17, lastUpdateTime 13:44:34).
- `velocompanion.pairing.xml` на обоих: **schema_version=2**, `peer_address` = RPA (`<rpa>` / `<rpa>`), оба `device_id`, `paired_at`; файлы `pairing-*-before.xml`.
- Bond-записи пира: primary — [BR/EDR] + [LE] «Redmi Note 11», companion — [BR/EDR] + [DUAL] «Xiaomi 12 Lite»; по 2 записи на сторону. Чужие пары не затрагивались.
- Special access primary: `PrimaryNotificationListener` указан в `enabled_notification_listeners`; companion listener не требуется. Топ-активности: primary — launcher; companion — `CompanionActivity` («Связи нет. Повторяем через 22 с (попытка 40)», «Подключиться сейчас»). GATT-соединений приложений на baseline нет; foreground-сервисы запущены.

## 2. Установка fixes APK

- `adb -s <primary> install -r …primary…apk` → **Success** (`install-primary.log`).
- `adb -s <companion> install -r …companion…apk` → **Success** (`install-companion.log`).
- `INSTALL_FAILED_UPDATE_INCOMPATIBLE` не было; uninstall/`pm clear` не использовались. После установки versionName=0.6.0, versionCode=17; `lastUpdateTime` обновился. Данные сохранились: сразу после install `pairing.xml` всё ещё schema=2 с прежними `peer_address`, `device_id`, `paired_at`.
- **Побочный эффект установки:** системный лог primary в 23:32:30.588: `NotificationListeners: 0 notification listener binding died: ComponentInfo{com.velocompanion.primary/...PrimaryNotificationListener}; Removing active service`. Special access остался разрешён, но listener после `install -r` не был перепривязан автоматически (позже это повлияло на проверку уведомлений, см. раздел 4).

## 3. Bug 16: миграция 2→3, identity autoConnect, попытка смены RPA

### Миграция
- После штатного запуска 23:32:49/23:32:51 на обоих приложениях `pairing.xml` стал **schema_version=3**, появился `peer_identity_address`:
  - primary: `<identity>` — совпадает с bonded-записью [BR/EDR] «Redmi Note 11» (Classic/BR-EDR для dual-mode);
  - companion: `<identity>` — совпадает с bonded-записью [BR/EDR] «Xiaomi 12 Lite».
- Старые RPA сохранились в `peer_address`; `device_id` и `paired_at` не изменились. Ручная правка prefs не применялась. Миграция сработала на обеих сторонах.

### Автоподключение после миграции
- companion logcat: первый `BluetoothGatt: connect() - device: <rpa>, auto: true` в 23:32:51.998, затем повторные `connect() - device: <identity>, auto: true` с 23:32:53.296, 23:32:55.626, 23:33:00.268, 23:33:08.342, 23:33:21.941. То есть autoConnect после миграции пошёл на **identity-адрес**.
- Связка поднялась: primary `link_state=live` 20:33:21.990Z, companion `live` 20:33:23.257Z, session `d2faa094e05d00f6`, `time_sync`/`first_frame` 20:33:23.3–23.4Z; оба «Подключено», сервисы foreground.

### Попытка смены RPA
- 23:34:07–23:34:08 на обоих телефонах выполнен `svc bluetooth disable` → `enable` (3 с off → on), затем штатная проверка.
- **RPA фактически не сменился**: после off/on и после дальнейшего relaunch primary (23:35:19) companion по-прежнему подключается к `<rpa>`, а primary GATT Server видит клиента `<rpa>` — те же LE-адреса, что до переключения. Сценарий «peer RPA changed» этим способом на стенде не воспроизведён.
- Во время выключения BT системой был остановлен процесс primary (после toggle `ps` пуст, foreground launcher; явного FATAL в logcat не найдено). Primary запущен заново в 23:35:19; **«Забыть пару» не нажимали, системные bond не удаляли, перепаровки не было**.
- После запуска primary связка восстановилась без ручных действий: primary `live` 20:35:43.108Z, companion `live` 20:35:44.370Z, session `b558418c08634661`; `time_sync`/`first_frame` 20:35:44.8–44.9Z; оба «Подключено», сервисы foreground. Это подтверждает восстановление после power-cycle/перезапуска без Forget pair/re-pair, но не заменяет проверку изменившегося RPA.

**Вердикт bug 16:** миграция 2→3 — **PASS**; использование identity-адреса в autoConnect и восстановление после BT off/on + relaunch без перепаровки — **PASS**. Сценарий именно **изменения RPA на новый адрес** — **INCONCLUSIVE** (RPA не сменился), поэтому полный PASS по критерию BUG-01/BUG-02 в части фактической ротации RPA не заявляется.

## 4. Bug 15: стабильность 5 минут

- Свежий live: `link_state=live` companion 20:35:44.370Z (session `b558418c08634661`); companion открыт на `RideActivity` в 23:37:20 local, `first_draw` 20:37:20.765Z (latency 76 мс).
- Мониторинг: **20:37:44Z–20:43:10Z**, контрольные точки 0/60/120/180/240/300 с. `link_state` всё время `live`; GATT-соединения приложений и оба foreground-сервиса на каждой точке живы; `lost` после 20:35:44.370Z не было.

| Точка (UTC) | draw (накоплено) | time_sync (накоплено) | последний draw | последний time_sync |
| --- | --- | --- | --- | --- |
| 20:37:44 (+0 с) | 24 | 4 | 20:37:44.040Z, latency 132 мс | 20:37:15.394Z, rtt 103 |
| 20:38:45 (+60 с) | 85 | 6 | 20:38:45.613Z, latency 136 мс | 20:38:15.780Z, rtt 135 |
| 20:39:57 (+120 с) | 156 | 9 | 20:39:57.342Z, latency 149 мс | 20:39:46.276Z, rtt 139 |
| 20:40:58 (+180 с) | 216 | 11 | 20:40:57.917Z, latency 148 мс | 20:40:46.621Z, rtt 172 |
| 20:41:59 (+240 с) | 277 | 13 | 20:41:59.558Z, latency 163 мс | 20:41:46.786Z, rtt 115 |
| 20:43:00 (+300 с) | 337 | 15 | 20:43:00.073Z, latency 82 мс | 20:42:46.906Z, rtt 110 |

- Прирост draw стабильный (~61 кадр/мин, ~1/с), time_sync идёт каждые ~30 с; последние значения за 300-секундное окно — draw 337, time_sync 15. Ошибок `gatt_indication_confirmation_eatt_timeout`, `Service Changed notification timed out`, `gatt_ind_ack_eatt_timeout`, `bta_gattc_enqueue: already has a pending command` в logcat обоих телефонов — **0** (полный буфер на момент теста). Замирания после 151 с, как на старом билде, **нет**.
- После окончания 300-секундного окна связка продолжала работать: в 20:44:42Z draw=442/time_sync=18, в 20:45:13Z draw=471/time_sync=19; link оставался live >9 минут от момента live. Control-точки и счётчики — `stability-checkpoints.txt`.

### Уведомления
- В середине теста (20:38:45Z) отправлено 4 shell-уведомления (`cmd notification post`, package `com.android.shell`, фильтр primary `all_apps`). В журналах за это время `notification_posted=0` / `notification_shown=0`.
- Причина: системный лог primary при установке APK (23:32:30.588) `NotificationListeners: 0 notification listener binding died ... Removing active service`; special access остался включён, но listener не был live (в `dumpsys notification` компонент был в allowed, но не в Live notification listeners). Это системное последствие `install -r`, не сбой bug15-фикса.
- После штатного rebind через `cmd notification allow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener` (special access остался включён, Live notification listeners = 11, компонент в списке) отправлены новые уведомления:
  - primary `notification_posted` notifId=1 в 20:44:35.473Z, 3 в 20:45:04.527Z, 5 в 20:45:06.666Z, 7 в 20:45:08.726Z;
  - companion `notification_shown` notifId=1 (20:44:37.144Z), 3 (20:45:06.172Z), 5 (20:45:09.669Z), 7 (20:45:13.164Z); параллельно draw рос (442→471), time_sync шёл (18→19).
- То есть канал уведомлений после live-listener работает; в окне 300 с проверить его не удалось из-за системного unbind после установки. Это зафиксировано, а не замазано.

**Вердикт bug 15:** **PASS** по целевому deadlock/телеметрии: 300-секундный прогон после live прошёл без замирания, draw/time_sync продолжают расти, `link_state=live`, GATT-соединения и сервисы живы, EATT/GATT-ошибок 0. Уведомления подтверждены после перепривязки listener (см. выше); mid-test notification check был заблокирован системным unbind после install -r.

## 5. Итоговое состояние и артефакты

- На момент 23:45–23:46 local: оба приложения на fixes-сборке 0.6.0 (versionCode 17), связка **live** (session `b558418c08634661`); primary — `PrimaryActivity`, «Подключено: 2201117TG · <rpa>»; companion — `RideActivity` (P 39, GPS —, 0 км/ч, ВРЕМЯ 0:09, ДИСТАНЦИЯ 0,0 км, «Нет карты»/«Тетеринг на основном телефоне»); `RideSessionService`/`CompanionLinkService` foreground; GATT-соединения active (primary appId 12 к <rpa>, companion appId 9 к <rpa>).
- Special access включён и listener live; фильтр primary `all_apps`, избранные пусты; `stay_on_while_plugged_in` возвращена в **0/0**; телефоны разбужены. Данные/пары сохранились, schema=3, `device_id`/`paired_at` не менялись; bond-записи: по одной BR/EDR + одной LE/Dual на сторону, чужие пары целы.
- Артефакты: `pairing-*-before.xml`, `pairing-*-premigrate-after.xml`, `pairing-*-after.xml`, `identity-evidence.txt`, `notification-evidence.txt`, `gatt-errors-evidence.txt`, `stability-checkpoints.txt`, `journal-primary.txt`, `journal-companion.txt`, `install-primary.log`, `install-companion.log`, `ui-baseline-*.xml`, `ui-after-install-*.xml`, `ui-after-autoconnect-*.xml`, `ui-final-*.xml`, `screen-baseline-*.png`, `screen-final-*.png`.

## 6. Что осталось

- **Bug 16:** отдельно нужен прогон с реально сменившимся RPA (на этом стенде после BT off/on и relaunch LE-адреса не изменились — зафиксировано). Миграция schema 2→3, резолв identity из bond, использование identity-адреса в autoConnect и восстановление без перепаровки подтверждены; полный PASS по BUG-01/BUG-02 в части самой ротации RPA не заявляется.
- **Bug 15:** целевой deadlock исправлен (PASS по 300-секундному стенду); отдельно стоит учесть системный unbind `PrimaryNotificationListener` после `adb install -r` (при необходимости перепривязка listener/`cmd notification allow_listener`; special access при этом остаётся включён).
- Код не менялся; планы/статусы багов не трогались.
