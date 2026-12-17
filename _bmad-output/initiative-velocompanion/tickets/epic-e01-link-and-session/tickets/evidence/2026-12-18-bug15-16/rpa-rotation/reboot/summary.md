# Bug 16 — чистая перезагрузка обоих телефонов и проверка RPA (2026-12-18 00:04–00:24 local)

Стенд: fixes-сборка 0.6.0 (versionCode 17, debug), `main` e277c2d; код/статусы не менялись, `Забыть пару` не нажималось, bond не удалялись, перепаровки не было. Данные/пара (schema 3) сохранялись.

## До reboot (00:04:23)

- Связка live, session `889448fbb7771305`; companion на `RideActivity`, primary — `PrimaryActivity` (сверху шторка). BT on, airplane off.
- `pairing.xml` (schema 3):
  - primary: `peer_identity_address=<identity>` (bond [BR/EDR] «Redmi Note 11»), `peer_address=<rpa>`;
  - companion: `peer_identity_address=<identity>` (bond [BR/EDR] «Xiaomi 12 Lite»), `peer_address=<rpa>`.
- Bond-записи: primary `<identity>` [BR/EDR] + `<rpa>` [LE]; companion `<identity>` [BR/EDR] + `<rpa>` [DUAL].
- GATT: primary server appId 11 ← `<rpa>`; companion client appId 9 → `<rpa>`.
- `pre-reboot-state.txt`.

## Reboot (00:04:37)

- `adb -s <primary> reboot`, `adb -s <companion> reboot` — 00:04:37 local.
- `sys.boot_completed`: primary 00:05:21, companion 00:05:25; оба снова online; Bluetooth on, airplane off.
- После reboot приложения не запущены, GATT нет; bond-записи остались прежними: `<identity>` [BR/EDR] + `<rpa>` [LE] и `<identity>` [BR/EDR] + `<rpa>` [DUAL]. `post-reboot-state.txt`.

## Lock screen и разблокировка

- Companion после boot разблокирован (launcher, `isKeyguardShowing=false`), `pairing.xml` читается: schema 3, прежние identity/RPA/`device_id`/`paired_at`.
- Primary после boot был на lock screen: `isKeyguardShowing=true`, credential storage не разблокирован (`run-as` не видел `/data/user/0/com.velocompanion.primary`); обычный swipe-up не помог. PIN/пароль не вводились, обход не выполнялся. Тест был остановлен; в 00:22 пользователь разблокировал primary.
- После разблокировки: `isKeyguardShowing=false`, `run-as` снова видит `files`/journal; данные и пара не пострадали.

## После разблокировки: запуск и автоподключение (00:22:16)

- Штатно открыты `PrimaryActivity` и `CompanionActivity` (без «Забыть пару», без bond-операций, без перепаровки).
- Companion logcat после запуска:
  - `BluetoothGatt: connect() - device: <identity>, auto: true` — 00:22:18.915, 00:22:19.963, 00:22:22.292, 00:22:26.414, 00:22:34.135 (identity-адрес primary);
  - затем fallback-скан: `connect() - device: <rpa>, auto: false` в 00:22:49.275 (старый RPA primary); `onClientConnectionState status=0`.
- Primary GATT Server: `onClientConnected` с адресом `<rpa>` (старый RPA companion) в 00:22:49.847.
- **LE/RPA-адреса после reboot/unlock не изменились**: `<rpa>` (companion RPA) и `<rpa>` (primary RPA) — те же, что до reboot; записи bond и `peer_address` в `pairing.xml` тоже прежние. Новый RPA после перезагрузки не появился.
- Связка восстановилась: primary `link_state=live` 21:22:50.092Z, `session_start` 21:22:50.522Z, session `bec650c629bef043`; companion `live` 21:22:50.303Z, `time_sync` 21:22:50.781Z, `first_frame` 21:22:50.783Z. Companion открыт на `RideActivity`; на 21:23:39Z draw=8, time_sync=2 (P 45, 00:23, 0 км/ч, 0:00, 0,0 км); draw/time_sync продолжились.
- `pairing.xml` после reconnect: schema 3, `peer_identity_address`/`peer_address` прежние, `device_id`/`paired_at` не менялись (`pairing-*-after-reboot.xml`).
- Special access: после reboot `Live notification listeners` было 10 и `PrimaryNotificationListener` в live-списке отсутствовал; special access оставался разрешён. Выполнена штатная перепривязка `cmd notification allow_listener …PrimaryNotificationListener` (доступ не выключался) → Live listeners 11, компонент в списке. Фильтр primary `all_apps`, избранные пусты; `stay_on_while_plugged_in` = 0/0; телефоны разбужены, primary — `PrimaryActivity`, companion — `RideActivity`; `RideSessionService`/`CompanionLinkService` foreground.

## Вердикт

- **Фактическая смена RPA не воспроизведена и после чистой перезагрузки + разблокировки**: LE-адреса остались `<rpa>`/`<rpa>` (как до reboot). Это фиксируется как ограничение стенда / «не воспроизведено», не PASS по критерию смены RPA.
- **Identity autoConnect подтверждён**: companion при автоподключении шёл `connectGatt(autoConnect=true)` к `<identity>` (identity primary), а не к старому RPA; fallback-скан подключился по старому RPA; связка восстановилась без «Забыть пару»/удаления bond/re-pair, `IDENTITY`/Connected, `draw`/`time_sync` идут.
- Итог bug 16: миграция 2→3 и identity-autoConnect — PASS; фактическая смена RPA — **INCONCLUSIVE / не воспроизведено** (стенд не меняет LE-адрес ни после BT off/on, ни после 25+ минут, ни после чистой перезагрузки/разблокировки). Полный PASS по критерию BUG-01/BUG-02 в части смены RPA не заявляется.

## Финальное состояние и артефакты

- Оба приложения на fixes-сборке 0.6.0 (versionCode 17); связка live, session `bec650c629bef043`; companion — `RideActivity`; primary — `PrimaryActivity`; сервисы foreground; GATT active; `all_apps`; special access enabled (listener live); stay_on 0/0; телефоны разбужены. Код/статусы/релиз не трогались.
- Файлы: `pre-reboot-state.txt`, `post-reboot-state.txt`, `final-state.txt`, `pairing-*-after-reboot.xml`, `logcat-connect-after-reboot.txt`, `ui-after-unlock-launch-*.xml`, `ui-after-unlock-wait-*.xml`, `ui-final-ride.xml`, `screen-final-ride.png`, `screen-final-primary.png`, `screen-postboot-*.png`, `summary.md`.
