---
tracker_id: ""
type: epic
title: "Companion internet"
parent: "initiative-velocompanion"
covers: ["E06", "CAP-7", "INIT-01"]
okrs: ["OKR-3"]
invariants: ["INV-1", "INV-5", "INV-16"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/"]
after: ["epic-e01-link-and-session"]
refined: false
risk: high
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E06 — Companion internet

## Description

Интернет на руле без второго SIM: `companion` получает сеть через BLE-тетеринг `primary` на сетевом уровне, детектирует её через `ConnectivityManager` и предпочитает `TRANSPORT_BLUETOOTH` любой другой сети. Когда эпик сделан, при поднятом райдером тетеринге карта на `companion` грузится, при его отсутствии появляется явное «нет карты» с последним кадром и кэшем, а приложение ни разу не поднимает точку доступа и не вызывает непубличные API. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-12, AD-13 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдеру на руле нужны карта и данные, а не второй модем: сеть приходит с `primary` на сетевом уровне, а замер OKR-3 идёт с включённым тетерингом, чтобы цена сети не спряталась в отчёте.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% при профиле «Город» с включённым тетерингом | не нарезаны (тонкий эпик) |

## Invariants

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-16 — No map data on the wire:** The system shall not carry map tiles or map requests in `:protocol` frames.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R25 (тетеринг `primary` предпочитается любой другой сети), R26 (приложение не поднимает Wi-Fi-точку доступа), R27 (тайлы карты идут по собственной сети `companion`).

Решения и ограничения, на которые эпик опирается: OQ-2 (BLE-тетеринг — приоритетный путь, Wi-Fi-точка — ручной резерв райдера вне приложения), OQ-10 и INV-16 (интернет приходит на сетевом уровне, тайлов и сетевых запросов в `:protocol` нет и не будет), A-7 (без интернета — явное «нет карты», без пустого экрана и вечной загрузки), C-2 (R25 читается как «предпочитает и объясняет», потому что публичный SDK не даёт поднять PAN), ADR-012 (никаких `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` и рефлексии в них).

## Done when

- G8: райдер включает «Bluetooth tethering» на `primary` → состояние сети `Up` на `companion` → тайлы грузятся; airplane mode → «нет карты» с последним сохранённым кадром и кэшем, без вечной загрузки.
- `adb shell dumpsys wifi` не показывает SoftAp, поднятый приложением; grep по `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` и `getDeclaredMethod` даёт ноль совпадений (R26, ADR-012).
- `NetworkProbe` на фейковых `NetworkCapabilities` даёт порядок предпочтения BLUETOOTH → WIFI → нет сети (R25).
- G10: полный разряд с включённым тетерингом; OKR-3 «Passable» 4 ч достигнут, вклад сети виден в журнале отдельной строкой.
- Тайлы и сетевые запросы отсутствуют в `protocol/SCHEMA-v1.md` и в реестре типов: ни одного типа кадра с картой (INV-16).
- Карточка настройки на `primary` ведёт в `Settings.ACTION_TETHER_SETTINGS` и объясняет, что включить; на `companion` — текстовая инструкция без попыток что-то включить.

## Boundaries

- Non-goal: поднятие точки доступа, вызовы непубличных API и рефлексия в них; тетеринг — конфигурация ОС и райдера (R26, ADR-012).
- Non-goal: прокси HTTP на `primary` и передача тайлов кадрами (INV-16, R27).
- Non-goal: предзагрузка регионов и офлайн-карты — второй этап; сама карта и позиция — E03.
- Non-goal: IPC по Wi-Fi между устройствами; кадры идут только по BLE (INV-1).
- Touch point: BLE-тетеринг (PAN) — ОС и райдер владеют сетью, приложение только детектирует и ведёт к настройке.
- Touch point: тайл-сервер и keyed style URL — внешний провайдер и его лимиты; владелец E03.
- Touch point: связка и разрешения — владелец E01.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E06: Companion internet
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R25..R27)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-12, AD-13, AD-10, Операционный конверт (G8, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт только E01: сети нужны связка, разрешения и канал; E03, наоборот, ждёт этого эпика, потому что карте нужен интернет (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — R25 выполняется как «предпочитает и объясняет»: приложение не поднимает PAN и не просит Wi-Fi, пока тетеринг не признан недоступным (C-2, ADR-012).
- Open question: поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API (F-2); снимается на стенде этого эпика до начала E03, кодом не закрывается.
- Assumption: риск high: успех эпика зависит от прошивок стенда, а не только от кода.
