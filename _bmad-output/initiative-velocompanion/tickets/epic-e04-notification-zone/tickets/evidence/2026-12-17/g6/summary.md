# E04 G6 — стендовые доказательства на реальных телефонах

**Дата прогона:** 2026-12-17, Europe/Minsk (UTC+3); времена в журналах — UTC устройства. Времена команд/файлов на хосте — локальные хоста; часы хоста и телефонов могут расходиться на несколько секунд, поэтому парность/интервалы считаются по `wall`/`mono` журналов.
**Исполнитель:** стендовый инженер E04 (автоматизированный прогон через `adb`, агент `stand-g6`).
**Статус G6: НЕ ЗАКРЫТ.** G6-A контролируемая выборка — PASS; G6-B карточка уведомления — PASS; G6-C сообщение — PASS; **G6-C реальный входящий звонок — OPEN**. Полные экспортированные журналы дают FAIL p95 и `missing notification_shown` (см. ниже) — это зафиксировано как проблема, а не скрыто.

## Стенд и версии

| | primary | companion |
|---|---|---|
| Серийный номер | `<primary>` | `<companion>` |
| Модель | Xiaomi 2203129G (Xiaomi 12 Lite) | Xiaomi 2201117TG |
| Android | 14 | 13 (API 33) |
| Роль | primary | companion |
| Пакет | `com.velocompanion.primary` 0.6.0 (versionCode 17), debug | `com.velocompanion.companion` 0.6.0 (versionCode 17), debug |
| SIM | MTS BY: voice/data `IN_SERVICE` | SIM: voice/data `OUT_OF_SERVICE` |
| Airplane mode | disabled | disabled |
| Экран | Awake | Awake |

Репозиторий: `C:\DIY\cycling-companion`, ветка `main`, HEAD `34354d1` (merge release 0.6.0; до этого `e846588`), рабочее дерево чистое. Код не менялся, коммитов/пушей нет, uninstall/clear-data не выполнялись, пара и журналы сохранены.

## Подготовка

### Special access к уведомлениям

Сработала команда `cmd notification allow_listener` (exit code 0), UI-фолбэк не понадобился:

```powershell
adb -s <primary> shell cmd notification allow_listener com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener
```

Проверка:

```powershell
adb -s <primary> shell settings get secure enabled_notification_listeners
```

В списке появился компонент `com.velocompanion.primary/com.velocompanion.primary.notifications.PrimaryNotificationListener` (полный вывод — `prep-enabled-listeners.txt`). Доступ сохранился после перезапусков приложений через `am force-stop`.

### Связка и поездка

- Оба приложения были открыты на экранах сопряжения; оба показывали «Подключено».
- `RideSessionService` (primary) и `CompanionLinkService` (companion) — foreground; оба экрана `Awake`.
- Экран поездки на companion открыт через штатную кнопку «Экран поездки» (UI-тап; координаты кнопки `[44,1588][1036,1720]`).
- Первоначальная сессия primary `20a4935656633c5e` (старт 10:44:50 UTC) и companion получали телеметрию до ~10:46:51 UTC, затем поток `draw`/`time_sync` прекратился, хотя связка и сессия оставались открытыми; уведомления при этом продолжали доходить до companion. После `am force-stop` обоих приложений (без очистки данных) и повторного запуска создана сессия `6aa4dff09b97ecde` (старт 10:57:12 UTC). В ней `draw` шли 10:57:27–10:58:02 UTC, `time_sync` — до 10:58:13 UTC, после чего поток телеметрии снова встал. `link_state=lost` при этом не записывался; primary UI показывал шаги 1–7 «готово» / «Данные идут», companion diagnostics — «связь есть», identity сошлась, подписка на кадры есть. Уведомления (notification frames) продолжали проходить и отображаться. Это аномалия № 1 в разделе «Баги/аномалии».
- Кнопки Connect/Retry в UI не было — оба приложения показывали «Подключено»; поднятие выполнено перезапуском приложений (`am force-stop` + запуск) и открытием экрана поездки кнопкой «Экран поездки». Пара и журналы сохранились.
- На момент завершения прогона: primary — `PrimaryActivity`, companion — `RideActivity`; сервисы foreground; оба экрана Awake. Сессия `6aa4dff09b97ecde` остаётся открытой; телеметрия на экране поездки устаревшая (`—`).

### Фильтр

- Изначально — «Все приложения» (default).
- Для G6-A/B через UI выбран «Избранные» и добавлен локальный тестовый отправитель `G6Test` (подтверждено UI-дампом `_ui_primary_favorites_set.xml`; на тот момент prefs содержал `filter=favourites`). Это сделано, чтобы в карточки/скриншоты не попадали чужие реальные уведомления; путь уведомлений при этом реальный. После G6-C prefs уже `filter=calls_only` (см. `primary-notification-settings.txt`).
- Для G6-C через UI выбран «Только звонки» (см. `g6c-primary-filter-calls-only.xml`, prefs `filter=calls_only`).

## G6-A — OKR-6 p95

### Контролируемая выборка

- Фильтр: **«Избранные»**, любимый отправитель `G6Test`.
- 10 нейтральных shell-уведомлений (`com.android.shell`, kind=`posted`), отправлены с интервалом 5 с при открытом экране поездки companion:

```powershell
adb -s <primary> shell "cmd notification post -t 'G6Test' g6a-N 'G6-A neutral sample N'"
```

 (`N=1..10`; важно передавать всю удалённую команду в кавычках — иначе adb-shell разобьёт заголовок по словам.)

- Результат: primary записал 10 `notification_posted` (`notifId=23..32`), companion — 10 `notification_shown` по тем же id, все 10 завершились `notification_hidden|reason=timer`. Missing posted/shown/offset для этой выборки нет.
- Журналы выгружены через debug `run-as` (побайтово совпадают с файлами на устройстве; SHA-256 сверены):

```powershell
adb -s <primary> exec-out run-as com.velocompanion.primary cat files/journal/journal-v1-000001.log > primary-journal.txt
adb -s <companion> exec-out run-as com.velocompanion.companion cat files/journal/journal-v1-000001.log > companion-journal.txt
```

  `primary-journal.txt` SHA-256 `3b7cb53e7a98313c544ea6b2b42636589b4e838bddaa372ad0aa1a799ea63e64`;
  `companion-journal.txt` SHA-256 `869c729d84a9b185d846044d2f6e75019ff264faab4db9483c481bf5ea043a94`.

### Полный экспорт (без извлечения) — FAIL

`pwsh` на хосте отсутствует (`Get-Command pwsh` пуст), использован Windows PowerShell 5.1:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File C:\DIY\cycling-companion\scripts\notification-okr.ps1 `
  -PrimaryFile C:\DIY\cycling-companion-stand-evidence\e04-g6\primary-journal.txt `
  -CompanionFile C:\DIY\cycling-companion-stand-evidence\e04-g6\companion-journal.txt
```

Полный вывод — `notification-okr-output.txt`. Итог по полным журналам:

- `Merged lines: 956 (malformed: 0, link-level session=none: 132)`
- 34 samples; gaps включают минуты; **p95 = 342047 ms, FAIL (> 3000 ms)**.
- **Missing notification_shown:** `20a4935656633c5e|posted|3`, `...|4`, `...|10`, `...|12`, `6aa4dff09b97ecde|posted|5`, `...|16`.
- Missing posted и missing offset — нет.
- Причина: в накопительном журнале остались старые сессии и уведомления, принятые до/во время аномалии связи и показанные с задержкой в очереди companion. Это реальная проблема полного экспорта; G6-A по нему **не PASS**.

### Контролируемый срез сессии — PASS

Для самой выборки сделан прозрачный срез без изменения строк: только `session=6aa4dff09b97ecde`, `session_start`, все `time_sync` этой сессии, `notification_posted` с `notifId=23..32` и соответствующие `notification_shown`/`notification_hidden`. Файлы: `g6a-primary-sample.txt`, `g6a-companion-sample.txt`; вывод — `notification-okr-output-controlled.txt`.

Итог:

- **n = 10**, gaps (ms): 363, 369, 376, 382, 391, 395, 422, 425, 425, 455.
- **p95 = 455 ms, PASS (Excellent, <= 1000 ms)**; nearest-rank rank 10 из 10.
- Offset сессии: `-78035832` (rtt=62); missing posted/shown/offset — нет; `posted=10`, `shown=10`, `hidden timer=10`.

**Формулировка статуса:** контролируемая выборка G6-A проходит; полный экспортированный pair — нет. Если по процедуре владелец требует считать G6-A строго по полному экспорту без среза, G6-A остаётся **не доказан** и нужен чистый прогон/изоляция журнала. Не закрывать G6 на основании только среза.

## G6-B — отсутствие оверлеев (карточка уведомления)

- Baseline: `g6b-baseline.png` + `g6b-baseline.xml`, снят после скрытия карточки и опустошения очереди (host 14:12:03), без карточки.
- Карточка: `g6b-card.png` + `g6b-card.xml`, снята, пока карточка была видна; по журналу `notification_shown` 11:11:22.063 UTC и `notification_hidden` 11:11:25.065 UTC (время журнала — источник истины). Нейтральное содержимое `G6Test` / `G6-B neutral notification card text 4`. Контейнер карточки в UI-дампе: `[89,1162][991,1592]` px (1080×2400, density 440 dpi → 2.75 px/dp).
- Пара строк журнала: primary `notification_posted|notifId=22|postedAt=24131206` (11:11:20.935 UTC), companion `notification_shown|kind=posted|notifId=22|shownAt=102167403` (11:11:22.063 UTC); `notification_hidden|notifId=22|shownAt=102167403|hiddenAt=102170405|reason=timer` (11:11:25.065 UTC). OKR-6 gap этой карточки — 365 ms.
- Overlap из журнала для этой карточки: `overlap|cardBottom=545|navTop=587|ratio=0.0000` (11:11:22.082 UTC). В px: cardBottom ≈ 1592, navTop ≈ 1708 → **перекрытие map band = 0 px / 0.0000 (<= 0.27)**.
- Diff (`g6b-diff-analysis.py` → `g6b-diff-report.txt`, изображения `g6b-diff.png`, `g6b-diff-mask.png`):
  - всего изменено 61 556 px (2.375% экрана);
  - status bar + app status rail (0–180 px): 6 226 px — часы/батарея, игнорируется по процедуре;
  - speed band (180–1100 px): 8 058 px — **плановая смена speed stage A→B** (в журнале `stage|from=A|to=B|resident=notification`), значение скорости не перекрыто, а переезжает вверх; это не вторая поверхность;
  - center stage / card / metrics swap (1100–1708 px): 45 433 px — сама карточка и замена metrics-резидента (в центре одновременно что-то одно);
  - **map band content (1708–2177 px): 0 px**;
  - system navigation bar (2177–2400 px, вне app content): 1 839 px — системная навигационная панель, не поверхность приложения;
  - в UI-дампах только `FrameLayout`, `ComposeView`, `View`, `TextView`; нет Dialog/Toast/Snackbar/Popup/второго ComposeView; одна карточка, один center-stage resident; в baseline узла `G6Test` нет, в card — 1.
- Карта E03 в сборке не отрисована: в map band отображается «Нет карты / Тетеринг на основном телефоне»; точки/атрибуции ещё нет, поэтому проверить перекрытие точки/атрибуции невозможно — это не регрессия, зафиксировано по факту.
- Карточки call/missed в G6-B не сняты, потому что реальный входящий звонок на стенде не был инициирован (см. G6-C).

**Примечание о PII:** в первой попытке baseline/card в кадр попала реальная карточка из очереди (не тестовая). Эти файлы сразу удалены и в папке отсутствуют; все оставленные PNG/XML проверены — в них только нейтральный тест. Полные журналы не содержат текста/имён/номеров по спецификации формата.

## G6-C — «Только звонки»

### Сообщение — PASS

- Фильтр primary: «Только звонки» (`filter=calls_only`), UI-row selected/checked; подтверждено `g6c-primary-filter-calls-only.xml` и prefs.
- Отправлено обычное shell-уведомление (не звонок) с нейтральным текстом:
  `adb -s <primary> shell "cmd notification post -t 'G6 Message' g6c-msg1 'G6-C neutral message must be filtered under calls-only'"`.
- До сообщения `filtered|count=2`, после — `filtered|count=3` (11:20:18.704 UTC). Новых `notification_posted` после 11:13:41 / `notifId=32` нет. Companion: новых `notification_shown` после 11:18:43 нет; тихий скриншот `g6c-message-quiet.png` и дамп `g6c-message-quiet.xml`, снятые сразу после сообщения (host 14:20:22), — карточки нет. **Сообщение отфильтровано, filtered вырос, карточки нет.**
- Карточка `notifId=13` в 11:18:40 UTC была до переключения/до сообщения — повторный показ уже принятого ранее уведомления (для `notifId=13` primary не писал нового `notification_posted`; вероятно, `updated`/очередь). По коду `NotificationFilterEngine` решение о пропуске хранится по `notifId` для updated/removed, а новый фильтр применяется к вновь приходящим posted. Это не тестовое сообщение; важно для процедуры и приватности (см. аномалию № 4).

### Звонок — OPEN

- Реальный входящий звонок **не инициирован**: на companion SIM `OUT_OF_SERVICE` (voice и data), позвонить с него нельзя; других голосовых телефонов в стенде нет. Primary SIM MTS BY `IN_SERVICE`. Имитацию/self-call/shell-уведомление за звонок не выдавали.
- Следствия: нет `notification_posted|kind=call`/`missed_call`, нет `notification_shown` с этими kind, нет скриншотов/дампов call/missed-карточки; read-only строка фильтра на companion без нового accepted-кадра могла остаться с прошлым значением (это ожидаемо для protocol v1 — фильтр обновляется следующим кадром).
- Экспорт фазы: `primary-filter-journal.txt`, `companion-filter-journal.txt` (SHA-256 `eb96976c...` / `9fea6555...`, совпадают с устройством). Скрипт: `notification-okr-filter-output.txt`. В полном выводе снова p95 342047 ms FAIL из-за истории; `posted=40`, `shown=56`, `filtered=3`. Прирост `shown` на 1 (до 56) — тот самый pre-message re-show `notifId=13`; тестовое сообщение пары не создало.

### Что должен сделать человек, чтобы закрыть G6-C

1. **Не менять фильтр primary** — оставить «Только звонки». Он уже выставлен.
2. Оставить companion на экране «Экран поездки» (`RideActivity`); при необходимости снова открыть его штатной кнопкой. Пара и журналы сохраняются; BLE-адрес/пара не трогать.
3. С **другого телефона с голосовой связью** позвонить на номер SIM MTS BY, установленной в primary (`<primary>`). Это должен быть реальный входящий вызов через Google Dialer/системный телефон, не shell-уведомление и не self-call. Дать прозвониться; желательно проверить и ответ, и пропущенный (call → missed_call).
4. Ожидаемо: на companion — call/missed-карточка; в primary-журнале — `notification_posted|kind=call` и/или `kind=missed_call`, в companion — `notification_shown` с тем же kind и `notifId`; read-only фильтр на companion обновится на «Только звонки» следующим кадром; сообщения при этом карточек не дают.
5. Снять скриншоты call/missed-карточки + `uiautomator dump`, выгрузить оба журнала (через debug `run-as` или штатный экспорт) и прогнать `scripts/notification-okr.ps1`; приложить вывод. После этого G6-C можно закрывать.
6. Если связка «залипла» (телеметрия стоит, уведомления не доходят) — перезапустить оба приложения через `am force-stop` и открыть экран поездки снова; пара и журналы сохраняются. Для звонка экран поездки должен быть открыт, а связка — живой.

## Баги / аномалии

1. **Остановка телеметрии при формально живой связке.** На сессиях `20a4935656633c5e` (10:46:51 UTC) и `6aa4dff09b97ecde` (10:58:02/10:58:13 UTC) `draw`/`time_sync` прекращаются через ~50–60 с после стабильного потока; primary UI показывает «Данные идут готово», companion diagnostics — «связь есть», identity подтверждена, подписка есть; `link_state=lost` не пишется. Notification frames при этом продолжают доходить. `am force-stop` обоих приложений временно восстанавливает телеметрию. Нужно воспроизведение и разбор builder'ом (приложение или Xiaomi/MIUI — пока неясно). Это главный блокер чистоты G6-прогона.
2. **Полный журнал накапливает несопоставленные/поздние уведомления.** Primary пишет `notification_posted`, как только сессия открыта, даже если companion не на экране поездки/в очереди; companion может показать карточку через минуты. Итог: p95 полного экспорта 342047 ms и 6 missing `notification_shown`. Нужна либо процедура изоляции чистой сессии/чистого журнала, либо исправление/уточнение поведения.
3. **Всплеск при первом включении special access.** Сразу после `allow_listener` в 10:50:02–10:50:13 UTC primary записал 8+ `notification_posted` (notifIds 2–9 и далее) по уже существовавшим активным уведомлениям; companion позже показывал их из очереди. Похоже на поведение системы/ROM при подключении listener, но для стенда это шум и риск PII в очереди. Рекомендация: дать системе отстояться/очистить очередь перед G6-выборкой, не считать этот всплеск частью выборки.
4. **Фильтр и updates.** `NotificationFilterEngine` хранит решение Allowed/Filtered по `notifId`; `updated`/`removed` уже принятого уведомления проходят по сохранённому решению даже после смены фильтра. Наблюдали повторный показ старого `notifId=13` в 11:18:40 UTC (до переключения на calls-only) — по коду это by design, но для «Только звонки» это caveat: сообщение, принятое до переключения, может ещё раз всплыть при обновлении. Новое сообщение после переключения отфильтровано.
5. **Не баг приложения:** при `adb shell cmd notification post` нужно передавать всю удалённую команду одной строкой в кавычках, иначе заголовок режется по словам и заголовок/текст/тег путаются. В G6-A использована корректная форма.
6. **Diff:** системная навигационная панель и часы/батарея меняются между кадрами; они вне app content и не являются второй поверхностью. Speed band меняется по плановой смене stage A→B, не из-за оверлея.

## Открытые действия

- [ ] Реальный входящий звонок на primary с другого телефона; call/missed-карточка и строки `kind=call`/`missed_call`; закрытие G6-C.
- [ ] Решение владельца по G6-A: принимать ли контролируемый срез сессии (PASS 455 ms) или требовать чистый полный экспорт (сейчас FAIL); при требовании полного экспорта — чистый прогон/очистка журнала невозможна без потери данных, нужен отдельный стенд.
- [ ] Разбор аномалии остановки телеметрии (баг № 1) builder'ом; после исправления повторить G6-A на чистом журнале.
- [ ] G6-B call/missed-карточки (зависят от реального звонка); карта E03/точка/атрибуция — после E03.
- [ ] OKR-7 не запускался: E05-команд нет, 4-недельный пилот 5–8 райдеров — отдельная задача; G6 не трогает.

## Ключевые файлы (в `C:\DIY\cycling-companion-stand-evidence\e04-g6\`)

- `summary.md` — этот файл.
- `primary-journal.txt`, `companion-journal.txt` — полные экспорты G6-A (SHA-256 см. выше).
- `notification-okr-output.txt` — полный вывод скрипта по полным журналам (FAIL).
- `g6a-primary-sample.txt`, `g6a-companion-sample.txt`, `notification-okr-output-controlled.txt` — контролируемый срез G6-A (n=10, p95 455 ms PASS).
- `g6b-baseline.png`, `g6b-baseline.xml`, `g6b-card.png`, `g6b-card.xml`, `g6b-diff.png`, `g6b-diff-mask.png`, `g6b-diff-report.txt`, `g6b-diff-analysis.py` — G6-B.
- `primary-filter-journal.txt`, `companion-filter-journal.txt`, `notification-okr-filter-output.txt` — фаза G6-C (сообщение).
- `g6c-message-quiet.png`, `g6c-message-quiet.xml`, `g6c-primary-filter-calls-only.xml` — G6-C message/фильтр.
- `prep-enabled-listeners.txt`, `primary-notification-settings.txt`, `sim-state.txt`, `journal-hashes.txt` — подтверждения подготовки.
- `state-primary-before.png`, `state-companion-before.png`, `state-companion-ride-live.png`, `_ui_primary_now.xml`, `_ui_companion_diag_after_stall.xml`, `_ui_primary_favorites_set.xml` — начальное/промежуточное состояние и диагностика.

**G6 не помечен выполненным.** Истории/эпик не трогались, релиз не делался, коммитов/пушей нет, приложения не удалялись, данные и пара сохранены.
