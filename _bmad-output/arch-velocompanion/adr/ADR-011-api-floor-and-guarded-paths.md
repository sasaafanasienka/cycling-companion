---
id: ADR-011
title: "One API-floor facade; SDK_INT lives only in platform/"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [all]
related: [AD-11, ADR-002, ADR-010]
---

# ADR-011 — One API-floor facade; SDK_INT lives only in platform/

## Context

OQ-6/INV-11: `companion` — `minSdk` 26, `primary` — 29; для API новее нужен guarded path; более широкого обещания совместимости не даём. На практике это значит: на `companion` от 26 до 36 живут пять разных поведений разрешений, три поведения FGS и два поведения нотификаций. Если проверять версию в каждом месте, порог будет проверен десять раз и один раз обязательно неверно.

## Decision

`Build.VERSION.SDK_INT` и `Build.VERSION_CODES` разрешены **только** в файлах пакета `platform/` своего приложения. Наружу `platform/` отдаёт четыре вещи:

| Абстракция | Что скрывает |
|---|---|
| `PlatformCapabilities` | флаги: есть ли runtime-разрешения BLE (31+), есть ли `POST_NOTIFICATIONS` (33+), обязателен ли `foregroundServiceType` (34+), доступен ли StrongBox (28+), поддерживается ли `TRANSPORT_BLUETOOTH` в текущей сети |
| `PermissionGateway` | запрос и состояние каждого разрешения: `Granted`, `Denied(reason)`, `Unavailable(reason)`; тексты «зачем»; переход в системные настройки для special-access (`NotificationListenerService`, батарея) |
| `ForegroundServices` | `ServiceCompat.startForeground` с типом на 29+ и без него на 26–28; сборка уведомления через `NotificationCompat` |
| `Intents` / `PendingIntentFactory` | `FLAG_IMMUTABLE` всегда; флаги для special-access-экранов; `Build`-зависимые action'ы |

Границы, которые обязан знать каждый разработчик:

| API | Что появляется | Путь |
|---|---|---|
| 26 | база `companion`: BLE, GATT, `PBKDF2WithHmacSHA256`, FGS без типа | без гардов |
| 28 | StrongBox | необязательный `try/catch`, деградация к обычному Keystore |
| 29 | `startForeground(..., type)`, scoped storage, база `primary` | обёртка |
| 31 | runtime `BLUETOOTH_SCAN/ADVERTISE/CONNECT`, обязательный `FLAG_IMMUTABLE` | `PermissionGateway` |
| 33 | `POST_NOTIFICATIONS` | `PermissionGateway` |
| 34 | обязательный `foregroundServiceType` + `FOREGROUND_SERVICE_*` | `ForegroundServices` |
| 35 | edge-to-edge по умолчанию, лимит `dataSync` | UI-тема и AD-10 (тип не используется) |
| 36 | целевой уровень: поведение разрешений и FGS как на 35 | ничего нового |

Фича видит `Capability.Granted/Denied/Unavailable` и не знает номера версии. Любой `if (SDK_INT ...)` вне `platform/` — дефект ревью, а не стилистическое замечание.

## Alternatives considered

1. **`if (SDK_INT)` на месте использования.** Привычно, но именно это и размазывает порог по коду; при шести уровнях разницы ошибка почти неизбежна. Отвергнуто.
2. **Отдельная библиотека `:platform`.** Тянет `android.library`, дублирует конфиг и не решает проблему: `platform/` — это правило, а не модуль. Отвергнуто.
3. **`minSdk` 29 на `companion`.** Убивает половину старых телефонов — смысл продукта. Отвергнуто (OQ-6).
4. **`minSdk` 26 на `primary`.** Возможно технически, но OQ-6 выбрал 29, и до 34 у `primary` больше special-access-путей, которые на 26 не проверить. Отвергнуто.
5. **`androidx.core` как единственный слой совместимости.** `CoreCompat`/`ServiceCompat` полезны, но не отвечают на «есть ли разрешение» и «какой тип сервиса сейчас обязателен». Используются внутри `platform/`, но не вместо него.

## Consequences

- Один тест на `PermissionGateway` покрывает матрицу разрешений; продуктовые экраны тестируются с фейковыми `Capability`.
- Любая новая версия API (37) добавляется в `platform/`, а не расползается по коду.
- Часть вызовов выглядит «лишней обёрткой» на одном модуле — это цена за два `minSdk`.
- `lint` с `NewApi` остаётся обязательным гейтом: он ловит API, забытые в `platform/`.

## Verification

- `gradlew.bat lint`: ноль `NewApi` ошибок при `minSdk` 26 и 29.
- Скрипт-сканер `check`: `Build.VERSION` вне `platform/` → падение.
- Тест `PermissionGateway` на API 26/29/31/34 (Robolectric или ручной прогон) возвращает ожидаемые `Capability`.
- Онбординг на устройстве Android 8: ни одного краша на несуществующих API.
