# E04 — реальные входящие звонки: G6-C и стендовая проверка 4.3

**Дата:** 2026-12-17, Europe/Minsk (UTC+3). Времена в журналах приложения — UTC; в хронологии ниже указаны оба времени (UTC / локальное).
**Исполнитель:** стендовый наблюдатель E04 (агент `stand-calls`). Звонки не имитировались, JVM/эмулятор не использовались. В первом заходе — только пассивное наблюдение; в повторном заходе, по инструкции lead, выполнялись безопасные сбросы BT, `am force-stop`/перезапуск приложений, штатные UI-тапы и повторная выдача того же `allow_listener` (без очистки данных/пары).
**Репозиторий:** `C:\DIY\cycling-companion`, ветка `main`, HEAD `34354d1`; код не менялся, коммитов/пушей/релизов не было, uninstall/clear-data/изменение пары не выполнялись. Приложения не удалялись.

**Статус (актуальный, после повторного захода 16:06–16:21 +03):** в первом заходе (14:43–15:15) был один answered-звонок без карточки — сессия/связка были не живы. В повторном заходе поймано **2 реальных звонка (answered + missed)** при `link_state=live`, session `1b5baddf7b81994e`: **карточки «ЗВОНОК» и «ПРОПУЩЕННЫЙ ЗВОНОК» показаны**, в журналах есть **`notification_posted|kind=call` (2)** и **`kind=missed_call` (1)** с парными `notification_shown`; missed-карточка держалась ~8 с. **Чип «!» на экране не наблюдался:** к моменту missed значения стали stale, и по E04-REQ-118 показывался stale-чип «УСТАРЕЛО · N с». **G6-C:** сообщение — PASS (прошлый прогон), звонки — PASS по журналам/UI-дампам; **стенд 4.3:** Google Dialer call/missed evidence получен, но missed-чип «!» и три дилера остаются открытыми; G6-B call/missed в растровых скриншотах — не снято (подробности в разделе «Повторный заход»).

> **Важно о `mCallState`.** В первом 20-минутном окне (14:43:48–15:04:39 +03) состояние действительно оставалось `0` на всех 2155 опросах. Но после продления наблюдения на 10 минут **в 15:09:50 +03 реальный звонок всё же поступил**, состояние менялось `0 → 1 (ringing) → 2 (answered) → 0`, и пользователь ответил. Поэтому утверждение «mCallState оставался 0» верно только для первого окна. Один answered-звонок зафиксирован, missed-звонка не было.

## Стенд и версии

| | primary | companion |
|---|---|---|
| Серийный номер | `<primary>` | `<companion>` |
| Модель | Xiaomi 2203129G (Xiaomi 12 Lite) | Xiaomi/Redmi 2201117TG |
| Android | 14 | 13 (API 33) |
| Роль | primary | companion |
| Пакет | `com.velocompanion.primary` 0.6.0 (versionCode 17), debug | `com.velocompanion.companion` 0.6.0 (versionCode 17), debug |
| SIM | MTS BY: voice/data `IN_SERVICE` | SIM: voice/data `OUT_OF_SERVICE` |
| Экран на момент фиксации | Awake; PIN не требовался | Awake; PIN не требовался |
| DND / фильтр | `zen_mode=1` (priority-only); фильтр `calls_only` | — |
| Default dialer | `com.google.android.dialer` 249.0.1032220020 (role holder) | — |

Других dialer-приложений (AOSP/vendor UI) на primary нет; в роли DIALER только Google Dialer. Companion без голосовой сети.

## Подготовка и состояние до звонков

- Special access к уведомлениям primary включён: в `settings get secure enabled_notification_listeners` присутствует `com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener`.
- Фильтр primary — **«Только звонки»**: `velocompanion.notifications.xml` содержит `filter=calls_only`; baseline-скриншот primary (`baseline-primary.png`) показывает выбранный пункт «Только звонки»; в избранных остался тестовый `G6Test` с прошлого прогона.
- На 14:39–14:43 +03: primary — `PrimaryActivity` (экран настроек уведомлений), companion — `RideActivity`. Сервисы `RideSessionService`, `PrimaryNotificationListener`, `CompanionLinkService` присутствовали. Companion baseline снят: `baseline-companion.png/.xml`.
- **Связка:** точечная проверка BLE GATT на primary показывала соединения, но журнал primary уже с 11:36 UTC писал `link_state|state=connecting`; последние session-scoped `notification_posted` на primary — 11:13 UTC, `notification_shown` на companion — 11:34 UTC; после 11:49 UTC `filtered` шёл с `session=none`. То есть живой доставки уведомлений/активной сессии в тракте уведомлений на момент звонка уже не было, хотя сервисы и activity выглядели живыми. Перезапуск не выполнялся: формально сервисы/приложения были запущены, а точечная GATT-проверка выглядела положительной. Это недостаточная проверка — см. «Баги/аномалии».
- Per-pair prefs на 14:39 были заполнены (device_id/peer/paired_at); к концу прогона они пустые — см. «Состояние на момент окончания».

## Периоды наблюдения

| Окно | Локальное время (+03) | UTC | Длительность | Опросов `mCallState` | Результат |
|---|---|---|---|---|---|
| 1 (основное, 20 мин) | 14:43:48–15:04:39 | 11:43:48–12:04:39 | 20 мин 51 с | 2155 | все `0`; звонков нет |
| 2 (продление) | 15:05:30–15:15:31 | 12:05:30–12:15:31 | 10 мин 01 с | 1040 (`0`=1021, `1`=12, `2`=7) | 1 звонок, answered; второго/missed нет |

Метод: `adb -s <primary> shell "dumpsys telephony.registry | grep mCallState="` каждые ~0.4–0.6 с (фактически ~0.58 с на опрос); лог — `call-state.log` и `call-state-window1.log`. Звонки не принимались/не сбрасывались observer'ом.

## Хронология реального звонка

| UTC | Локальное (+03) | Событие | Наблюдение |
|---|---|---|---|
| 12:09:50.984 | 15:09:50.984 | `mCallState 0→1` (ringing), episode 1 | Начало звонка. |
| 12:09:50.992–12:09:54.649 | 15:09:50.992–15:09:54.649 | Снят companion: `ep01-ring-150950-01.png/.xml` | На экране только RideActivity; карточки «ЗВОНОК» нет. |
| 12:10:01.397 | 15:10:01.397 | `mCallState 1→2` (answered) | Ringing длился ~10.4 с; пользователь ответил. |
| 12:10:01.399–12:10:04.684 | 15:10:01.399–15:10:04.684 | Снят companion: `ep01-answered-151001-02.png/.xml` | RideActivity; карточка звонка не появилась. |
| 12:10:08.046–12:10:11.968 | 15:10:08.046–15:10:11.968 | Повторный снимок: `ep01-answered-3s-151008-03.png/.xml` | RideActivity; карточки нет. |
| 12:10:12.494 | 15:10:12.494 | `mCallState 2→0` (idle) | Answered-звонок длился ~11.1 с; завершён без missed. |
| 12:10:12.496–12:10:15.729 | 15:10:12.496–15:10:15.729 | Снят companion: `ep01-idle-after-answer-151012-04.png/.xml` | RideActivity; missed-карточки/чипа нет (ожидаемо — звонок отвечен). |
| 12:10:27–12:12:38 | 15:10:27–15:12:38 | Журнал companion: `link_state connecting`; короткий `state=live` в 12:10:59.635, затем снова `connecting` | Companion не получил ни одного notification-кадра. |
| 12:10:56 / 12:11:53 | 15:10:56 / 15:11:53 | Журнал primary: `link_state lost|reason=peer_closed`, далее `connecting` | Связка терялась и не поднималась. |
| до 12:15:31 | до 15:15:31 | Второго звонка нет | Missed-звонок не состоялся. |

Второй (пропущенный) звонок не поступил: после 15:10 пользователь сообщил, что телефоны перестали сопрягаться. Окно 2 завершилось в 15:15:31; после сообщения lead дальнейшее наблюдение не возобновлялось, на телефонах ничего не менялось.

## Что видно на companion

Все четыре снимка и UI-дампа показывают обычный экран поездки:

- speed `—`, `км/ч`, «Нет карты», «Тетеринг на основном телефоне», `P 31 GPS —`, часы, `ВРЕМЯ`/`ДИСТАНЦИЯ` со значениями `—`;
- **нет** узлов с текстом `ЗВОНОК`, `ПРОПУЩЕННЫЙ ЗВОНОК`, `на основном телефоне`, `!`; нет ни одной карточки/оверлея;
- нет карточки сообщения (фильтр calls-only; сообщение в этом прогоне не отправлялось);
- в UI-дампах нет посторонних текстовых узлов (все непустые text/content-desc — только перечисленные строки ride-экрана); обезличивание не потребовалось (`sanitization-report.txt`: 0 redacted).

Сравнение baseline и кадра ringing (`diff-baseline-vs-ring.txt/.png`): изменено 12 207 пикселей из 2 592 000; все изменения — в status bar/application rail (9 485 px) и системной навигационной панели (2 722 px). В speed band, center stage и map band — **0** изменённых пикселей. Это подтверждает, что карточка звонка в center stage не появлялась.

Скриншот primary call UI не снимался (опциональный пункт; чтобы не сохранять имена/номера). Primary на момент звонка был на экране настроек уведомлений, звонок принят пользователем в Google Dialer.

## Журналы и результат `notification-okr.ps1`

Выгружены через debug `run-as` (побайтово; размеры совпали с устройством):

- `primary-calls-journal.txt` — 21 532 байта; SHA-256 `C01A4617D1544E1A4ED55BDFF0EFB9B7097FBD85A1DD3CEBA9A0F6490EEAB4E2`.
- `companion-calls-journal.txt` — 121 963 байта; SHA-256 `CAAA1359846EC554DF4BD3E8C77065F40B6B9EA2A4E1B781A227E06019C3FC81`.

Найдено:

- **`notification_posted` с `kind=call` — НЕТ.** **`kind=missed_call` — НЕТ** (missed-звонка не было).
- Последние `notification_posted` в истории — `kind=posted`, `notifId=23..32`, 11:12:55–11:13:41 UTC (сессия `6aa4dff09b97ecde`).
- **`notification_shown` с `kind=call`/`missed_call` — НЕТ.** Companion в окне звонка писал только `link_state` (`connecting`/`live`).
- **`notification_hidden` с call/missed `reason` — НЕТ.** В полном экспорте есть только исторические `notification_hidden|reason=timer` (57 шт.) для `posted`.
- `filtered` в окне звонка: `count=27` (12:09:17.681), `count=28` (12:09:17.695), `count=29` (12:10:03.851) — все с `session=none`. Этот рост **нельзя достоверно приписать звонку**: в 12:09:17 он был до ringing, а в 12:10:03 — уже после ответа; по журналу нельзя отличить уведомление Google Dialer от фонового системного уведомления. Достоверно лишь то, что `kind=call` не появился.
- На момент звонка **в тракте уведомлений/фильтра не было открытой ride-сессии**: последние session-scoped `notification_posted` — 11:13:41; `filtered` в 12:09–12:10 идёт с `session=none`; `session_start` после 10:57:12 нет. При этом в 12:10:56 одна строка `link_state lost|reason=peer_closed` записана с `session=6aa4dff09b97ecde` (вероятно, закрытие старой/другой сессии); она не сопровождается `notification_posted`, и вывод это не меняет: notification-кадры в окне звонка не отправлялись/не доставлялись. Это ключевое объяснение отсутствия карточки: звонок дошёл до телефонии, но не мог быть доставлен как call-кадр в рамках живой поездки.
- Признаки потери сессии/перезапуска primary: счётчик `filtered` сброшен в 1 в 11:49:37; после звонка процесс primary перезапущен (~15:12:14 +03, PID 30426, по `ps` elapsed на 15:24:46 — 12:32).

Запуск скрипта (на хосте нет `pwsh`; использован Windows PowerShell 5.1, exit code 0):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File C:\DIY\cycling-companion\scripts\notification-okr.ps1 `
  -PrimaryFile <...> -CompanionFile <...>
```

Полный вывод и явно поданные входы — в `notification-okr-calls-output.txt` (секции A/B/C):

- **A. Полные экспорты:** 1058 строк (malformed 0), 34 samples; p95 = **342 047 ms, FAIL** из-за истории; `notification_posted kinds (primary): posted=40`; `notification_shown kinds (companion): posted=57`; `notification_hidden reasons: timer=57`; `Filtered count by session: 6aa4dff09b97ecde=14, none=29`; missing shown — 6 исторических id. Это повторяет известную проблему полного накопленного журнала, а не результат звонка.
- **B. Call-phase slice** (все события за 12:05:30–12:15:32 UTC, включая окно звонка): 48 строк, **0 notification samples**, `posted/shown/hidden = none`, `filtered (none) max=29`. Звонковых пар нет.
- **C. Call-kind slice** (только строки с `kind=call`/`kind=missed_call`; оба файла пустые by construction): 0 строк, 0 samples. Прямое подтверждение, что строк с call/missed kind нет.

**G6-C, сообщение:** по предыдущему прогону `e04-g6` (тот же build/фильтр) сообщение при `calls_only` отфильтровано: `filtered` 2→3, новых `notification_posted`/`notification_shown` на сообщение нет, companion остался тихим. В этом прогоне сообщение не отправлялось; новых пар `posted` в окне звонка нет. Отдельный message-тест в этом прогоне не повторялся.

## G6-C и стенд 4.3 — итог первого захода

*(Актуальный итог — в статусе в начале и в разделе «Повторный заход». Здесь — состояние после первого захода, 15:15.)*

- **G6-C (реальный звонок, первый заход): не подтверждён.** Реальный входящий звонок на primary через Google Dialer был (`mCallState` 1→2→0), пользователь ответил. Но на companion не появилась ни call-, ни missed-карточка; в журналах нет `kind=call`/`kind=missed_call`; `notification_shown` для них нет. Причина на уровне наблюдаемых данных — отсутствие живой ride-сессии/BLE-связки в момент звонка, поэтому проверка классификации звонка и доставки на companion не состоялась. **Нельзя заявлять, что «звонок проходит при calls-only»** по этому прогону.
- **G6-C (сообщение): PASS по прошлому прогону**, в этом прогоне не перепроверялось; фильтр остаётся `calls_only`.
- **4.3:** Проверен реальный вызов на **Google Dialer** (default dialer role holder; версия выше): телефония зафиксировала ringing и answered. Но end-to-end результата (call/missed-карточка, kind в журналах) нет. Missed-звонок не проверялся (второй звонок не поступил). AOSP и vendor dialer на устройстве отсутствуют/не тестировались; требование «три dialer'а» остаётся открытым. G6-B для call/missed-карточек также не снят.
- **G6-B:** baseline и четыре кадра показывают отсутствие карточки; diff подтверждает отсутствие изменений в center stage. Это не PASS для call/missed-карточек, а фиксация того, что карточка не появилась.
- **OKR-7:** не запускался (вне объёма; E05-команд нет).

## Баги / аномалии первого захода

1. **Звонок пришёл, но до companion не дошёл: к моменту звонка не было живой ride-сессии/BLE-связки.** Primary с 11:36 UTC писал `link_state=connecting`, session-scoped события закончились в 11:34 UTC, `filtered` с 11:49 UTC шёл с `session=none`; на 15:10–15:15 UTC связка переходила `lost/connecting`, companion — `connecting`, лишь на мгновение `live` (12:10:59). Companion оставался на RideActivity, но не получил ни одного notification-кадра. Нужно разобраться, почему сессия/связка умерла и почему при этом сервисы/UI выглядели живыми. Пока это блокирует G6-C call, G6-B call/missed и 4.3.
2. **Потеря пары после звонка (около 15:12 +03).** `velocompanion.pairing.xml` на обоих телефонах стал пустым (`<map />`), файлы изменены 15:12; primary-процесс перезапустился (~15:12:14). К 15:24 companion уже не на RideActivity (top — `com.miui.home` launcher), primary — `PrimaryActivity`; сервисы обоих приложений ещё присутствуют. Наблюдатель ничего не менял (только `screencap`, `uiautomator dump`, `dumpsys`, `settings get`, `run-as cat`). Точную причину (действие пользователя/потеря связи/баг приложения) не устанавливали.
3. **DND на primary:** `zen_mode=1` (`ZEN_MODE_IMPORTANT_INTERRUPTIONS`) на протяжении прогона. Это могло влиять на слышимость/форму уведомления звонка, но не отменяет `mCallState=1`. Настройка не менялась.
4. **Рост `filtered` в окне звонка (26→29, session=none).** Один инкремент (12:10:03) пришёлся на answered-звонок; по журналу нельзя доказать, что это уведомление звонка, а не фоновое системное. Не считать это доказательством фильтрации звонка.
5. **Исторические проблемы G6 сохраняются:** полный журнал даёт p95 342 047 ms FAIL и 6 missing `notification_shown`; остановка телеметрии при формально живой связке и «всплеск» после включения listener из `e04-g6/summary.md` не перепроверялись.

## Что не проверено в первом заходе

- Call-карточка «ЗВОНОК» и её снятие при ответе (на самом деле карточка не появилась).
- Missed-карточка «ПРОПУЩЕННЫЙ ЗВОНОК», 8 с → чип «!», удержание чипа, tap чипа и повторное открытие.
- Реальный missed-звонок (второй звонок не поступил).
- Повторная проверка отфильтрованного сообщения в этом окне.
- Три dialer'а (AOSP/Google/vendor); проверен только Google Dialer, и только на уровне телефонии.
- Primary call UI (не снимался; опционально).
- Классификация call/missed на реальном звонке в отрыве от сессии (без живой сессии журнал не пишет `notification_posted`).
- Полный p95/OKR-6 для звонков: звонковых пар нет, аргумент неприменим.

## Приватность

- Заход 1 (15:09): реальные имена/номера не сохранялись. Primary call UI не снимался. В UI-дампах companion нет посторонних текстов; все непустые `text`/`content-desc` — только строки ride-экрана и время. Санитайзер зафиксировал 0 отредактированных узлов; сырые дубликаты `_raw` после проверки удалены. В повторном заходе (window2) в дампах реальных call/missed-карточек вызывающий был — он заменён на `[REDACTED]`, область в PNG замазана, `_raw` удалены; подробности ниже.
- Журналы по формату не содержат текста/отправителей/номеров; в доказательствах только `kind`, `notifId`, session-id, моно-время, `count`, `state`.

## Состояние на момент окончания первого захода (15:24:46 +03 / 12:24:46 UTC)

- `mCallState=0`.
- Special access primary **не изменился**: listener по-прежнему в `enabled_notification_listeners`.
- **Фильтр primary не изменился:** `calls_only`, избранный `G6Test` (см. `velocompanion.notifications.xml`).
- **Связка изменилась:** `velocompanion.pairing.xml` на primary и companion пустые (изменены 15:12); `link_state` в журналах — `lost`/`connecting`; companion не на RideActivity (launcher), primary — `PrimaryActivity`; primary-процесс перезапущен (~15:12:14). Сервисы приложений ещё зарегистрированы.
- DND primary остаётся `zen_mode=1`. Наблюдатель ничего не менял.

**Внимание для следующего прогона:** пару и живой RideActivity нужно восстановить штатно (вручную/через UI), access и фильтр при этом уже включены (`calls_only`). Без живой сессии звонок не даст ни карточки, ни `kind=call` в журнале.

## Файлы первого захода (в `C:\DIY\cycling-companion-stand-evidence\e04-calls\`)

- `summary.md` — этот файл.
- `baseline-companion.png`, `baseline-companion.xml` — baseline companion (ride screen, без карточки, 14:40).
- `baseline-primary.png`, `baseline-primary.xml` — primary: выбран фильтр «Только звонки».
- `ep01-ring-150950-01.png/.xml` — companion в ringing (15:09:50–15:09:54); карточки нет.
- `ep01-answered-151001-02.png/.xml` — companion в answered (15:10:01–15:10:04); карточки нет.
- `ep01-answered-3s-151008-03.png/.xml` — companion в answered +3 с; карточки нет.
- `ep01-idle-after-answer-151012-04.png/.xml` — companion после завершения; карточки/чипа нет.
- `diff-baseline-vs-ring.txt`, `diff-baseline-vs-ring.png` — diff baseline↔ringing (изменения только в status/rail и nav bar; center stage 0 px).
- `call-events.log`, `call-state.log` — события и опросы окна 2 (15:05:30–15:15:31).
- `call-events-window1.log`, `call-state-window1.log` — первое 20-минутное окно (все опросы `mCallState=0`).
- `primary-calls-journal.txt`, `companion-calls-journal.txt` — полные выгрузки журналов (SHA-256 выше).
- `primary-calls-phase-slice.txt`, `companion-calls-phase-slice.txt` — срез 12:05:30–12:15:32 UTC.
- `primary-call-kinds-slice.txt`, `companion-call-kinds-slice.txt` — пустые срезы по `kind=call|missed_call`.
- `notification-okr-calls-output.txt` — полный вывод скрипта по трём входам (полные экспорты, phase slice, call-kind slice); также отдельные `notification-okr-full-output.txt`, `notification-okr-call-phase-output.txt`, `notification-okr-call-kinds-output.txt`.
- `final-state.txt` — финальные состояния (телефония, listener, prefs, activities, services, DND, link_state, хеши).
- `sanitization-report.txt`, `sanitize-evidence.py`, `watch-calls.ps1` — отчёт обезличивания и использованные локальные скрипты наблюдения.

## Повторный заход (window2) — 16:06–16:21 +03 / 13:06–13:21 UTC

### Восстановление связки и важный вывод про listener

- По [pair-fix summary](C:/DIY/cycling-companion-stand-evidence/pair-fix/summary.md) сделаны безопасные сбросы: `svc bluetooth disable/enable` на обоих телефонах, `am force-stop` обоих приложений **без очистки данных**, запуск `PrimaryActivity`/`CompanionActivity`, штатное открытие «Экран поездки» на companion (UI-тап по кнопке `[365,1619][716,1690]`, центр 540,1654).
- **После `am force-stop` компонент слушателя не переподключается сам:** `enabled_notification_listeners` (special access) по-прежнему содержит `com.velocompanion.primary/...PrimaryNotificationListener`, но в `dumpsys notification` в `Live notification listeners` его **нет**, и `dumpsys activity services` не показывает `PrimaryNotificationListener`. Повторная выдача того же компонента — `cmd notification allow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener` — вернула его в `Live notification listeners` (11 listeners) и сервис появился в services. Без этой проверки звонки не доходят до приложения, хотя специальный доступ формально включён. Это ограничение процедуры, а не вывод о коде.
- Special access, фильтр `calls_only`, избранный `G6Test` и записи пары не менялись. DND primary остаётся `zen_mode=1`.

### Attempt1 (window2\attempt1): два реальных звонка, но listener не был LIVE

- Сброс BT + force-stop/перезапуск поднял `link_state=live` (сессия `50aa6c1f8b17ff7c`, live 13:11:51 UTC) и draw, но слушатель после force-stop не был LIVE (обнаружено при разборе в 16:14). 
- Пользователь позвонил дважды: **13:12:26.330** ringing → **13:12:35.561** answered → **13:12:40.591** idle; **13:13:04.841** ringing → **13:13:13.910** missed. Карточек нет, в журналах нет `kind=call`/`kind=missed_call`, потому что notification listener не был подключён (`filtered`/posted-строк за эти звонки нет).
- Затем в 16:15:11 (13:15:11 UTC) повторно выдан `allow_listener` — listener стал LIVE (без смены фильтра/пары). После этого сделан следующий сброс для успешного прохода.
- Артефакты этого прохода: `window2\attempt1\` (`call-events.log`, `call-state.log`, 7 пар PNG/XML, UI-дампы, `00-before-reset.txt`). Это фиксация того, что звонки были реальными, но приложение их не увидело; имитации не было.

### Attempt2 (window2\attempt2): успешные реальные звонки

- Второй сброс (16:15:52–16:16:03): force-stop, BT off/on, запуск приложений, повторный `allow_listener`, открытие «Экран поездки». Свежая сессия **`1b5baddf7b81994e`**; primary `link_state=live` **13:16:08.852** / `session_start` 13:16:08.934; companion `link_state=live` **13:16:09.749**, `first_frame` **13:16:09.872**, `time_sync` **13:16:09.962**; `first_draw` **13:16:18.229**. Draw шли 13:16:18–13:16:56 (последний 13:16:56.361), после чего телеметрия снова встала (известный GATT-дефект). При этом notification-канал продолжал работать: оба call-кадра и missed-кадр дошли до companion после остановки draw.
- **Звонок 1 (answered):** `mCallState 0→1` 13:17:18.851, `1→2` 13:17:28.360, `2→0` 13:17:38.888. Primary `notification_posted|kind=call|notifId=12|postedAt=31692551` в 13:17:22.280; companion `notification_shown|kind=call|notifId=12` в 13:17:23.539; `notification_hidden|notifId=12|reason=removed` в 13:17:31.148. UI-дамп `ep01-ring-161718-01.xml` содержит `ЗВОНОК`, `на основном телефоне` и узел вызывающего (заменён на `[REDACTED]`). Карточка в центре, `overlap|cardBottom=565|navTop=587|ratio=0.0000`.
- **Звонок 2 (missed):** `mCallState 0→1` 13:18:01.445, `1→0` 13:18:08.856 (без ответа). Primary `notification_posted|kind=call|notifId=14` в 13:18:04.691; companion `notification_shown|kind=call|notifId=14` в 13:18:05.925; `notification_hidden|notifId=14|reason=removed` в 13:18:12.098. Затем primary `notification_posted|kind=missed_call|notifId=16|postedAt=31741994` в 13:18:11.723; companion `notification_shown|kind=missed_call|notifId=16` в 13:18:12.934; `notification_hidden|notifId=16|reason=timer` в 13:18:20.935 — длительность **8.001 с**. UI-дамп `ep02-missed-161808-06.xml` содержит `ПРОПУЩЕННЫЙ ЗВОНОК` и вызывающего (заменён). `stage|from=A|to=B|resident=missed_call`, `overlap|ratio=0.0000`.
- **Пропущенный чип «!» не наблюдался.** К моменту missed значения уже были stale (draw остановились 13:16:56), и по E04-REQ-118 показывался stale-чип: UI-дампы `ep02-chip-161821-07.xml` и `ep02-chip-confirm-161835-08.xml` содержат `УСТАРЕЛО · 90 с` / `УСТАРЕЛО · 104 с`; узла/надписи `!` нет. PNG `ep02-chip-...` это подтверждают. Проверка missed-чипа, его удержания, tap и возврата после свежих значений остаётся открытой; для неё нужен прогон, где телеметрия живёт дольше 8 с после missed-звонка.
- **PNG-снимки карточек не получились из-за тайминга watcher'а:** PNG снимается в момент смены `mCallState`, а Google Dialer постит notification на несколько секунд позже (для звонка 1: ringing 13:17:18.851 → primary `notification_posted` 13:17:22.280). Поэтому `ep01-ring-...png`, `ep01-answered-...png`, `ep02-ring-...png`, `ep02-missed-...png` показывают ride-экран/stale-чип, **не карточку**; карточки зафиксированы UI-дампами и журналом. Скрипт наблюдения следует в следующий раз дополнительно снимать экран после `notification_shown` или несколько раз в течение ringing/missed. Это ограничение съёмки, не поведение приложения.

#### Журналы и `notification-okr.ps1` (attempt2)

Выгружены через debug `run-as`:

- `window2\attempt2\primary-calls-journal.txt` — 29 154 байта; SHA-256 `CB4B89EDC3F362067CAB6D1A42F80D9871D88429F080B3F19ED82105C620F6C5`.
- `window2\attempt2\companion-calls-journal.txt` — 142 691 байт; SHA-256 `766BB0B009237491AB74B2BA29511970076A902DB2A2AFC201BE887554AAACC2`.

Ключевые строки (UTC):

- primary: `notification_posted|kind=call|notifId=12|postedAt=31692551` (13:17:22.280); `...|kind=call|notifId=14` (13:18:04.691); `...|kind=missed_call|notifId=16` (13:18:11.723); `filtered|count=1..21` в сессии `1b5baddf7b81994e` (в основном всплеск при подключении listener в 13:16:24 и обновлениях; звонки/пропущенные не отфильтрованы).
- companion: `notification_shown|kind=call|notifId=12` (13:17:23.539), `...|kind=call|notifId=14` (13:18:05.925), `...|kind=missed_call|notifId=16` (13:18:12.934); `notification_hidden|reason=removed` для 12/14, `reason=timer` для 16.
- В сессии `1b5baddf7b81994e` нет `kind=posted`; проходят только call/missed_call и отфильтрованные уведомления. Сообщение в этом прогоне не отправлялось.

Вывод скрипта (Windows PowerShell 5.1, exit 0; `pwsh` на хосте отсутствует) — `window2\attempt2\notification-okr-calls-output.txt`, отдельные файлы `notification-okr-full-output.txt`, `notification-okr-session-output.txt`:

- **Полные экспорты:** 37 samples; p95 = **342 047 ms, FAIL** — исторический хвост; `notification_posted kinds`: `call=2, missed_call=1, posted=40`; `shown kinds`: `call=2, missed_call=1, posted=57`; `hidden reasons`: `removed=2, timer=58`; filtered по сессиям: `1b5baddf7b81994e=21, 6aa4dff09b97ecde=14, none=29`.
- **Срез сессии `1b5baddf7b81994e` (все строки сессии, включая session_start/time_sync):** **3 samples** (call 12, call 14, missed_call 16); gaps 350, 373, 398 ms; **p95 = 398 ms, PASS (Excellent, <=1000 ms)**; posted/shown kinds — `call=2, missed_call=1`; hidden — `removed=2, timer=1`; missing posted/shown/offset нет.

### Финальное состояние повторного захода (16:21:39 +03 / 13:21:39 UTC)

- `mCallState=0`; **listener LIVE** (`PrimaryNotificationListener` в Live notification listeners), special access включён; фильтр `calls_only`; записи пары на обоих телефонах на месте (не очищались).
- Primary — `PrimaryActivity`, companion — `RideActivity`; сервисы `RideSessionService` (2 записи), `PrimaryNotificationListener`, `CompanionLinkService` присутствуют; DND `zen_mode=1`.
- Связка/сессия `1b5baddf7b81994e` формально live, но телеметрия снова замерла: последний `draw` 13:16:56.361; на экране companion — stale-чип `УСТАРЕЛО · … с`; call/missed notification-кадры при этом доходили до companion. Наблюдатель код, данные и пару не менял; сбросы BT/force-stop и повторный `allow_listener` выполнялись по инструкции lead.

### Файлы повторного захода (в `C:\DIY\cycling-companion-stand-evidence\e04-calls\window2\`)

- `attempt1\` — первый проход (2 реальных звонка без listener; PNG/XML, `call-events.log`, `call-state.log`, UI-дампы, `00-before-reset.txt`, санитайзер-отчёт; `_raw` удалён).
- `attempt2\` — успешный проход:
  - `primary-calls-journal.txt`, `companion-calls-journal.txt` — полные выгрузки (SHA-256 выше);
  - `primary-call-session-slice.txt`, `companion-call-session-slice.txt` — срез сессии `1b5baddf7b81994e`; `primary-call-kinds-slice.txt`, `companion-call-kinds-slice.txt` — только call/missed_call-строки;
  - `notification-okr-calls-output.txt`, `notification-okr-full-output.txt`, `notification-okr-session-output.txt`;
  - `ep01-ring-161718-01.png/.xml`, `ep01-answered-161728-02.png/.xml`, `ep01-answered-3s-161734-03.png/.xml`, `ep01-idle-after-answer-161738-04.png/.xml` — звонок 1 (карточка в XML `ep01-ring`; PNG снят до появления карточки);
  - `ep02-ring-161801-05.png/.xml`, `ep02-missed-161808-06.png/.xml`, `ep02-chip-161821-07.png/.xml`, `ep02-chip-confirm-161835-08.png/.xml` — звонок 2 (missed-карточка в XML; PNG до карточки; чип в PNG/XML — stale `УСТАРЕЛО`, без `!`);
  - `call-events.log`, `call-state.log`, `final-state.txt`, `sanitization-report.txt`.
- Вызывающий в XML заменён на `[REDACTED]`, область в PNG замазана; сырые `_raw` обоих проходов удалены. Primary call UI не снимался.

### Что осталось открытым после повторного захода

- Визуальный чип «!» после missed, его сохранение, tap и возврат missed-карточки; для этого нужен прогон с не-stale телеметрией в момент missed-карточки.
- Растровые скриншоты call/missed-карточек (сейчас только UI-дампы и журнал; причина — тайминг съёмки).
- Три dialer'а (AOSP/vendor), повторный message-тест, OKR-7; полный p95 по истории (известный FAIL 342047 ms); причина замирания GATT-нотификаций (Service Changed/EATT) и поведение после force-stop без перепривязки listener.

**Формального закрытия G6 / story / epic и отметки done не было; релиз не делался, коммитов/пушей нет, приложения не удалялись, очистка данных/пары не выполнялась; наблюдатель менял только BT/перезапуски и повторно выдавал тот же `allow_listener` по инструкции.**
