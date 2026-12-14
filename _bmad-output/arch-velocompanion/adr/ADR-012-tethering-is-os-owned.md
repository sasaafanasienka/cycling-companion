---
id: ADR-012
title: "Tethering belongs to the OS and the user; the app only detects and guides"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E06, E03]
related: [AD-12, ADR-013, ADR-010]
---

# ADR-012 — Tethering belongs to the OS and the user; the app only detects and guides

## Context

OQ-2: BLE-тетеринг — приоритетный способ интернета на `companion`; Wi-Fi-точка — ручной резерв, пользователь настраивает её вне приложения. R25: `companion` «выбирает тетеринг `primary` первым». R26: приложение не поднимает Wi-Fi-точку. INV-1: никакого IPC по Wi-Fi. INV-16: тайлов в `:protocol` нет. E06 обязан показать явное «нет карты», когда сети нет.

В публичном Android SDK **нет** API, который позволяет приложению поднять BLE-тетеринг или инициировать подключение PANU:
`BluetoothPan` — `@hide`, `TetheringManager` — `@SystemApi`, `BluetoothProfile.PAN` — не в публичном SDK. Значит буквальное прочтение R25 («shall select the primary's BLE tethering first») невыполнимо без обхода.

## Decision

**Тетеринг — конфигурация ОС и пользователя.** Приложение не вызывает непубличные API (включая `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`), не использует рефлексию в них, не включает и не выключает радио, не поднимает хотспот (R26).

Приложение делает три вещи:

1. **Детект.** `ConnectivityManager.registerDefaultNetworkCallback` + `NetworkCapabilities`: наличие `TRANSPORT_BLUETOOTH` (приоритет), `TRANSPORT_WIFI` (ручной резерв), `NET_CAPABILITY_VALIDATED` и `NET_CAPABILITY_INTERNET`. Состояние публикуется как `NetworkState`.
2. **Навигация.** На `primary` — карточка «Интернет для руля» с переходом в `Settings.ACTION_TETHER_SETTINGS` (на части прошивок — `ACTION_WIRELESS_SETTINGS`) и текстом, что включить. На `companion` — инструкция того же смысла, без попыток что-то включить.
3. **Деградация.** Явные состояния `Unknown` (ещё не проверяли), `Off` (сети нет), `Up` (есть валидированная сеть), `NoUpstream` (сеть есть, но без интернета у `primary`), `Dropped` (была и пропала). При `Off`/`NoUpstream`/`Dropped` карта показывает «нет карты» с последним сохранённым кадром и кэшированными тайлами, а не пустой экран и не бесконечную загрузку (A-7, INV-5).

**Что считается выполнением R25.** «Выбирает первым» реализуется как: `companion` предпочитает сеть с `TRANSPORT_BLUETOOTH`, не пытается ходить в интернет иначе, и не просит пользователя включить Wi-Fi, пока тетеринг не признан недоступным. Порядок предпочтения зафиксирован в `NetworkProbe` и виден в UI.

**Почему не Wi-Fi IPC.** Тетеринг даёт сеть на сетевом уровне; приложение по этой сети отправляет HTTP за тайлами, но не кадры. Кадры идут только по BLE (INV-1). Wi-Fi-резерв, настроенный пользователем вручную, тоже даёт только сеть.

**Границы `minSdk`:** `registerDefaultNetworkCallback` (24+), `NetworkCapabilities.TRANSPORT_BLUETOOTH` (21+), `NET_CAPABILITY_VALIDATED` (23+) — доступно на 26 и 29 без гардов. Всё, что требует 31+ (например, `BLUETOOTH_CONNECT` для проверки состояния адаптера), идёт через `PermissionGateway` (AD-11).

## Alternatives considered

1. **Рефлексия в `BluetoothPan.connect()`.** Работает на части прошивок, ломается на других и при обновлениях, и прямо противоречит духу «приложение только просит» из PRD. Отвергнуто.
2. **Свой прокси HTTP на `primary` через BLE.** Нарушает INV-16 и R27 (тайлы должен тянуть `companion` сам) и превращает BLE в релей с задержками. Отвергнуто.
3. **Wi-Fi Direct / SoftAp из приложения.** Прямо запрещено R26. Отвергнуто.
4. **`ConnectivityManager.bindProcessToNetwork` на `companion`.** Не решает отсутствие PAN; при наличии PAN не нужно. Отвергнуто.
5. **Полностью автоматический тетеринг через `TetheringManager` (system app).** Требует подписи платформы. Отвергнуто.

## Consequences

- R25 выполняется в трактовке «предпочитает и объясняет»; буквальная трактовка требует подтверждения владельца продукта (см. контракт противоречий).
- Успех E06 зависит от того, поднимается ли PANU на реальных прошивках без вызова непубличного API. Это F-2, проверяется на устройствах стенда.
- Если PANU не поднимается, сеть на руле появляется только ручным Wi-Fi-резервом; E03 обязана показать это честно, а не «вечной загрузкой».
- Код приложения не содержит ни одного вызова непубличного API — стабильность при обновлениях ОС.

## Verification

- G8: пользователь включает «Bluetooth tethering» на `primary` → `NetworkState = Up` на `companion` → тайлы грузятся; airplane mode → `Off` → «нет карты» с кэшем.
- `adb shell dumpsys wifi` не показывает SoftAp, поднятый приложением.
- Grep по `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, `getDeclaredMethod` — ноль совпадений.
- Тест `NetworkProbe` на фейковом `NetworkCapabilities`: порядок предпочтения BLUETOOTH → WIFI → none.
