---
tracker_id: ""
type: epic
title: "Notification zone"
parent: "initiative-velocompanion"
covers: ["E04", "CAP-5", "INIT-03", "R16", "R18", "R32"]
okrs: ["OKR-6", "OKR-7"]
invariants: ["INV-4", "INV-5", "INV-6", "INV-7", "INV-18"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e01-link-and-session", "epic-e02-ride-screen"]
refined: false
risk: medium
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E04 — Notification zone

## Description

Уведомление, пришедшее на `primary`, пересекает границу одним коротким кадром и показывается в единственной центральной сцене `companion`: иконка пакета, отправитель, обрезанный текст и вердикт фильтра. Одна карточка держится 3 с и уступает место следующей; пропущенный звонок — 8 с, после чего уходит в чип «!» в статус-строке и висит там до касания; свёрнутой строки в v1 нет, двух элементов в центре не бывает. Фильтр настраивается только на `primary`, на руле он только отображается, а снятие карточки на `companion` не снимает уведомление на `primary`. Карточка может налезать на полосу карты не больше 27% её высоты и никогда не закрывает точку положения и атрибуцию. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md), AD-9 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md) и на [EXPERIENCE.md#notification-queue](../../ux-system-companion-screen/EXPERIENCE.md#notification-queue).

## Outcome

Райдер не останавливается из-за сообщения и не теряет карту из-за него: p95 от появления уведомления до показа в центральной сцене — не выше 3 с (OKR-6), ни одно уведомление не закрывает данные поездки и карту целиком (INV-4, INV-18), а пилот хотя бы раз за поездку пользуется рулём (OKR-7).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-6 | p95 задержка от появления уведомления на `primary` до показа в центральной сцене, с | нет продукта | 3 | 2 | 1 | журнал сессии: две метки времени | не нарезаны (тонкий эпик) |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10) | не нарезаны (тонкий эпик) |

## Invariants

- **INV-4 — Notification zone only:** WHEN a notification arrives during a ride, the companion shall render it in the center stage only.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R14 (уведомление показывается в единственной центральной сцене с налезанием на карту не больше 27% её высоты), R15 (иконка приложения, отправитель и текст), R16 (карточка скрывается через 3 с), R17 (три фильтра, настроенные на `primary`), R18 (пропущенный звонок — 8 с), R19 (снятие на `companion` не снимает уведомление на `primary`), R32 (чип пропущенного звонка в статус-строке, пока он не подтверждён).

Решения и ограничения, на которые эпик опирается: решение владельца 2026-12-11 (3 с у карточки, 8 с у пропущенного звонка плюс чип, свёрнутой строки нет, один жилец центра — INV-18, фильтр только на `primary`); A-5 (сворачивание на руле локально, кадра отмены нет); C-3 и AGENTS.md (доступ к уведомлениям — special access через `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`, а не runtime-разрешение); AD-9 (фильтр применяется на `primary` до отправки; `Notification` целиком, `EXTRA_MESSAGES`, `contentIntent` и `largeIcon` не пересекают границу).

## Done when

- G6: p95 ≤ 3 с по журналу (метка `postedAt` на `primary`, `shownAt` на `companion`); скриншот-дифф доказывает, что карточка живёт в центральной сцене и не закрывает карту целиком (INV-4, INV-18).
- Одна карточка живёт 3 с от полной непрозрачности; следующая встаёт на её место, проигравший не показывается ни частично, ни «хвостом»; свёрнутой строки нет (R16, INV-18).
- Пропущенный звонок держится 8 с, затем превращается в чип «!» у часов; чип висит до касания или нового звонка и не занимает центральную сцену (R18, R32).
- Фильтр «только звонки»: сообщение не появляется и не отправляется, растёт только счётчик отфильтрованного на `primary`; на руле фильтр виден только для чтения, переключателя нет (R17).
- Снятие карточки на `companion` оставляет уведомление в шторке `primary` (R19, A-5).
- Карточка любой высоты налезает на полосу карты не больше 27% её высоты, точка положения и атрибуция видны всегда (R14, INV-19).
- Доступ отозван: сцена показывает явное состояние с переходом в настройки, экран поездки жив (INV-5).

## Boundaries

- Non-goal: показ уведомления диалогом, тостом, снекбаром или где-либо вне центральной сцены (INV-4, INV-9).
- Non-goal: свёрнутая строка уведомления; в v1 её нет — карточка уходит через 3 с, пропущенный звонок через 8 с в чип (решение 2026-12-11).
- Non-goal: передача `Notification` целиком, вложений, `largeIcon`, `contentIntent` и списка людей; границу пересекает только вердикт, отправитель, обрезанный текст и 1-битная иконка (AD-9).
- Non-goal: фильтры сверх трёх базовых, настройка фильтра на руле и отмена уведомления на `primary` с руля (R17, R19).
- Non-goal: вёрстка раскладки, высота полосы карты и геометрия слота — E02; здесь содержимое карточки, очередь и тайминги.
- Touch point: `NotificationListenerService` — special access даёт райдер в системных настройках; поток событий потребляется здесь, онбординг доступа кладёт E01.
- Touch point: центральная сцена, её приоритет и место над полосой карты — владелец E02; карточка плеера делит с уведомлением один слот — E05.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E04: Notification zone
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-03 — Notification zone (R14, R15, R16, R17, R18, R19, R32)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-4, INV-18)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Notification card, Missed-call card, Missed chip), Layout & Spacing
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue, #center-stage, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-9, AD-4, Frame catalog v1 (`notification`, `icon`), Операционный конверт (G6)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт E01 и E02: доступ к уведомлениям приходит из онбординга E01, а сцена живёт внутри экрана поездки E02 (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — фильтр применяется на `primary` до отправки кадра; на `companion` фильтрации нет, иначе по эфиру поедет то, что не будет показано (ADR-009).
- Decision: 2026-12-11 — тайминги и место переписаны: карточка 3 с, пропущенный звонок 8 с плюс чип «!» до касания, свёрнутой строки нет, уведомление живёт только в центральной сцене и не спорит с плеером (INV-4, INV-18; `covers` расширен на R16, R18, R32).
- Assumption: риск medium: путь уведомлений зависит от прошивки и special access, но не от сторонних плееров и сети, как в E05 и E06.
