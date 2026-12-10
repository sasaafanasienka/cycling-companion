---
id: ADR-010
title: "One foreground service per app, two types, no dataSync, no long wakelocks"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E01, E02, E06]
related: [AD-10, ADR-011, ADR-012, ADR-013]
---

# ADR-010 — One foreground service per app, two types, no dataSync, no long wakelocks

## Context

OKR-3: 4–6 часов работы `companion` с включённым экраном в профиле «Город» с включённым тетерингом. E01 требует foreground service на обоих устройствах и запрос исключения из оптимизации батареи. `minSdk` 26 у `companion` и 29 у `primary` означают три разных поведения FGS: до 29 тип не обязателен, с 29 — параметр `type` в `startForeground`, с 34 — обязательный объявленный тип и разрешения. Плюс Android 15 ограничивает `dataSync` шестью часами в сутки и вызывает `Service.onTimeout` ([поведение Android 15](https://developer.android.com/about/versions/15/behavior-changes-15#datasync-timeout)).

## Decision

| Что | `primary` | `companion` |
|---|---|---|
| Сервис | `RideSessionService` | `CompanionLinkService` |
| `foregroundServiceType` | `connectedDevice|location` | `connectedDevice`, при активном резерве — обновляется до `connectedDevice|location` |
| Разрешения (34+) | `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_LOCATION`, `BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION` | `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS` (33+), `ACCESS_FINE_LOCATION` (для резерва) |
| Запуск | старт поездки (действие пользователя) | старт приложения / подключение |
| Остановка | конец поездки (R7) | выход из приложения |
| Уведомление | `ongoing`, канал `IMPORTANCE_LOW`, состояние поездки и связи, действие **«Закончить поездку»** | `ongoing`, канал `IMPORTANCE_LOW`, связь и заряд |
| `startForeground` | через `ServiceCompat`-обёртку (AD-11) | то же |

**Запрещено:** `dataSync` (лимит 6 ч/24 ч и `onTimeout`), `mediaProcessing`, `camera`, `microphone`, `phoneCall`, `mediaProjection`; `SCREEN_BRIGHT_WAKE_LOCK`; `PARTIAL_WAKE_LOCK` без таймаута; непрерывный BLE-скан; постоянно включённый GNSS на `companion`; карта в «Минимальном».

**Орган конца поездки в E01.** Кнопка «закончить» появляется только в E02, но R7 требует остановки потока уже в E01, поэтому `RideSessionService` несёт в уведомлении действие «Закончить поездку». Нажатие: (1) останавливает поток `telemetry`/`position` на `primary` (R7); (2) отправляет `ride_control(action=4 end)` на `companion`, чтобы тот очистил живые значения (R6) и не держал их как stale; (3) переводит сессию в `ended`. Это действие в уведомлении, а не экран: вёрстка E02 его не касается. Энергоконверт не меняется — ни новых разрешений, ни новых типов сервиса, ни wakelock'ов; `PendingIntent` действия собирается через общий `PendingIntentFactory` с `FLAG_IMMUTABLE` (AD-11).

**Wakelock'и.** Только `PARTIAL` с таймаутом ≤ 10 с и `try/finally release`, в трёх местах: сброс журнала на диск, серия медиа-команд, рукопожатие. На `companion` не берутся никогда.

**Экран.** `FLAG_KEEP_SCREEN_ON` на `Activity` экрана поездки — единственный способ держать экран включённым без wakelock'а. Яркость — `window.attributes.screenBrightness` из настроек (по умолчанию 0,75); тёмная тема по умолчанию; high-contrast не опускает контраст ниже 7:1 (INV-10).

**Doze и вендоры.** FGS держит сессию живой. Исключение из оптимизации запрашивается переходом в `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` с объяснением, зачем; `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` **не объявляется** и `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` не вызывается. Это решение владельца продукта от 2026-12-09, принятое по варианту, предложенному архитектором: разрешение restricted, приложение не входит в разрешённые категории Play, а двухшаговый переход (уведомление → настройки) приемлем. OEM-инструкции (Xiaomi, Huawei, Samsung) — текстом в онбординге; код их не обходит и не пытается.

**Радио.** `requestMtu(247)` один раз на подключение; `requestConnectionPriority(CONNECTION_PRIORITY_BALANCED)`; `companion` использует `autoConnect = true` как основной путь реконнекта (без скана), скан — резерв: окно 10 с не чаще раза в 60 с, `ScanFilter` по service UUID.

**Бюджет OKR-3** (оценка, замер — G10). Типичный профиль: экран 1,0 Вт, SoC и wakeups 0,25, BLE 0,02, PAN 0,2, карта 0,2, GNSS `companion` 0 → ≈1,7 Вт → **6,7 ч** на 11,4 Вт·ч. Худший профиль: экран 1,3, SoC 0,4, BLE 0,05, PAN 0,4, карта 0,45 → ≈2,6 Вт → **4,4 ч**. Вывод, который нельзя смягчать: «Passable» (4 ч) держится даже в худшем случае, «Good» (6 ч) — только в типичном. Векторная карта (ADR-013) — самый волатильный член бюджета на старом GPU, поэтому её вклад измеряется отдельно в E03.

## Alternatives considered

1. **`dataSync` «потому что синхронизация».** Ровно тот тип, который Android 15 гасит через 6 часов; шестичасовая поездка — целевой сценарий. Отвергнуто жёстко.
2. **`location` для обоих как единственный тип.** Не описывает суть сервиса на `companion` (он не про локацию), и на 34+ требует разрешений, которых у него в обычном режиме нет. Отвергнуто.
3. **Держать экран `PARTIAL_WAKE_LOCK` + `FLAG_TURN_SCREEN_ON`.** Устаревший и батарейно дорогой путь; `FLAG_KEEP_SCREEN_ON` делает то же без wakelock'а. Отвергнуто.
4. **`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` + `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.** Удобнее в один тап, но разрешение restricted и приложение не входит в разрешённые категории Play. Отвергнуто; владелец продукта подтвердил отказ 2026-12-09 (C-1 закрыт).
5. **Постоянный скан BLE вместо `autoConnect`.** Гарантированный расход батареи и худший OKR-4 (старт). Отвергнуто.
6. **Один общий сервис на оба приложения.** Невозможно: два разных APK.
7. **Отдельный сервис для карты/сети.** Второй FGS ради навигации — лишний уведомляющий шум и лишний лимит. Отвергнуто.

## Consequences

- Тип FGS на `companion` меняется по ходу (резерв включился/выключился) — это повторный `startForeground` с новым типом; на 29+ поддерживается, на 26–28 параметр игнорируется.
- Отказ в `POST_NOTIFICATIONS` на 33+ не мешает FGS, но уведомление невидимо: онбординг обязан объяснить, что райдер не увидит статус в шторке (INV-5, явное состояние). Побочный эффект: при отказе недоступно и действие «Закончить поездку» — остаётся остановка через приложение, и это надо сказать текстом онбординга, а не оставлять райдера в недоумении.
- Отсутствие wakelock'ов означает, что критические участки (журнал, команды) должны быть короткими; долгая запись на диск — дефект, а не повод для wakelock'а.
- Оценка бюджета — именно оценка: OKR-3 измеряется разрядом на стенде (A-8), а не расчётом.

## Verification

- G10: полный разряд от 100 % при профиле «Город», экран включён, тетеринг включён; время фиксируется в журнале.
- Действие «Закончить поездку»: нажатие в шторке останавливает поток (в журнале `primary` нет новых `telemetry` после `ride_end`) и приводит `companion` к очищенным значениям (R6), без открытия приложения.
- `adb shell dumpsys activity services | grep -i foreground` показывает ровно один FGS на приложение и ожидаемый тип.
- На API 34-эмуляторе/устройстве: без `FOREGROUND_SERVICE_CONNECTED_DEVICE` сервис падает с явным исключением — значит тип объявлен верно.
- `adb shell dumpsys power | grep -i wake` не показывает удерживаемых wakelock'ов между поездками.
- Тест «экран не гаснет»: 10 минут на экране поездки без касаний.
