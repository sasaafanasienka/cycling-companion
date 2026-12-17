# Bug 16 — ожидание ротации RPA и восстановление без перепаровки (2026-12-17/18)

Стенд тот же: fixes-сборка 0.6.0 (versionCode 17, debug), `main` e277c2d; код/статусы не менялись. Пара и bond не пересоздавались, `Забыть пару` не нажималось.

## Исходная точка ожидания

- Текущая живая связка: session `b558418c08634661`, `link_state=live` companion 20:35:44.370Z, primary 20:35:43.108Z; companion на `RideActivity`, draw/time_sync идут (на 20:49:23Z — 625+ draw, 25 time_sync).
- `pairing.xml` (schema 3):
  - primary: `peer_identity_address=<identity>` (bond [BR/EDR] «Redmi Note 11»), `peer_address=<rpa>` (старый RPA).
  - companion: `peer_identity_address=<identity>` (bond [BR/EDR] «Xiaomi 12 Lite»), `peer_address=<rpa>` (старый RPA).
- GATT-соединения приложений на старте ожидания: primary server appId 12 ← `<rpa>`; companion client appId 9 → `<rpa>`.
- Bond-записи пира: primary — [BR/EDR] <identity> + [LE] <rpa>; companion — [BR/EDR] <identity> + [DUAL] <rpa>; чужие пары не трогались.
- Монитор RPA запущен 2026-12-17 ~23:50 local (20:50Z), проверка каждые ~50–60 с, окно до 20 минут (до ~00:10 local / 21:10Z); файл `rpa-monitor.txt`.

## Наблюдение в окне ротации

- Текущая связка оставалась `live` (session `b558418c08634661`) с 20:35:44Z до 21:00:52Z — **25 минут 8 секунд**; draw/time_sync всё это время шли, `link_state` не пропадал.
- Монитор `rpa-monitor.txt`: 11 проверок с 20:50:10Z по 20:59:34Z (каждые ~50–60 с). На всех проверках:
  - primary GATT Server client = `<rpa>` (companion LE RPA) — без изменений;
  - companion GATT Client = `<rpa>` (primary LE RPA) — без изменений;
  - peer bond addresses: primary `<identity>` [BR/EDR] + `<rpa>` [LE]; companion `<identity>` [BR/EDR] + `<rpa>` [DUAL] — без изменений;
  - `peer_address` в `pairing.xml` у обоих остался `<rpa>` / `<rpa>`, `peer_identity_address` — `<identity>` / `<identity>`.
- **Новый RPA за 25+ минут не появился**; ранее выполненный Bluetooth off/on (23:34) также не изменил эти адреса. Ротация RPA на этом стенде не воспроизведена.

## Разрыв и восстановление без перепаровки (после окна ожидания)

- В 00:00:53/54 local (21:00:53Z) оба приложения штатно перезапущены (`am force-stop` + запуск), **без «Забыть пару», без удаления bond, без новой перепаровки**.
- companion logcat после запуска:
  - `BluetoothGatt: connect() - device: <identity>, auto: true` — 00:00:55.910, 00:00:56.994, 00:00:58.814, 00:01:03.219, 00:01:11.461 (многократные попытки autoConnect именно к **identity-адресу** primary);
  - затем fallback-скан: `connect() - device: <rpa>, auto: false` в 00:01:26.168 (это всё ещё старый RPA primary), `onClientConnectionState status=0`.
- Primary GATT Server принял клиента `<rpa>` (<rpa>), т.е. LE-адреса не сменились.
- Связка восстановилась: primary `link_state=live` 21:01:26.028Z, `session_start` 21:01:26.459Z, session `889448fbb7771305`; companion `live` 21:01:27.368Z, `first_frame` 21:01:27.821Z, `time_sync` 21:01:27.829Z. На 21:02:35Z — draw=25, time_sync=3, companion на `RideActivity`; связка без re-pair восстановилась.
- Записи пары остались schema 3 с прежними `peer_identity_address` и `peer_address`; bond-записи не менялись, чужие пары на месте.

## Вердикт по этому пункту

- **Фактически изменившийся RPA не воспроизведён**: после 25 минут live и перезапуска приложений LE-адреса остались `<rpa>` / `<rpa>` (и после off/on ранее тоже). Не выдаём это за PASS по критерию смены RPA.
- **Identity autoConnect подтверждён**: companion при новой попытке шёл `connectGatt(autoConnect=true)` к `<identity>` (identity primary), а не к старому RPA; связка восстановилась без «Забыть пару»/re-pair, primary/companion снова `live`, `first_frame`/`time_sync`/`draw` идут.
- Итог bug 16: миграция 2→3 и identity-autoConnect — PASS; проверка именно нового RPA — **INCONCLUSIVE / не воспроизведено** на этом стенде. Требуется отдельный способ провоцировать ротацию RPA (или признание ограничения стенда); полный PASS по критерию BUG-01/BUG-02 в части смены RPA не заявляется.

## Финальное состояние

- Оба приложения на fixes-сборке 0.6.0 (versionCode 17); связка **live**, session `889448fbb7771305`; companion — `RideActivity` (P 42, 00:02, 0:00, 0,0 км); primary — `PrimaryActivity` (focused app, поверх может быть шторка). `RideSessionService`/`CompanionLinkService` foreground; GATT-соединения active (appId 11 primary ← <rpa>, appId 9 companion → <rpa>); `pairing.xml` schema 3, identity key на месте; special access и фильтр `all_apps` не менялись; `stay_on_while_plugged_in` = 0/0; телефоны разбужены, перепаровки/«Забыть пару»/удаления bond не было.
- Артефакты: `rpa-monitor.txt`, `logcat-connect-excerpt.txt`, `pairing-*-before-reconnect.xml`, `pairing-*-after-reconnect.xml`, `ui-after-reconnect-*.xml`, `ui-after-reconnect-ride.xml`, `screen-after-reconnect-ride.png`, `screen-after-reconnect-primary.png`.
