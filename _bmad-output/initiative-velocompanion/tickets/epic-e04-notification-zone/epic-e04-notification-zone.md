---
tracker_id: ""
type: epic
title: "Notification zone"
parent: "initiative-velocompanion"
status: done
covers: ["E04", "CAP-5", "INIT-03", "R16", "R18", "R32"]
okrs: ["OKR-6", "OKR-7"]
invariants: ["INV-4", "INV-5", "INV-6", "INV-7", "INV-18", "INV-19"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md"]
after: []
refined: true
risk: high
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 132 EARS Requirements (`E04-REQ-01..132`), Story Coverage Matrix на четыре истории, Done when, Boundaries, References, Notes. Полная проза, решения и карта историй — в prd-epic companion. -->

# E04 — Notification zone

## Description

Уведомление, пришедшее на `primary`, пересекает границу одним коротким кадром и показывается в единственной центральной сцене `companion`: иконка пакета, отправитель, обрезанный текст и вердикт фильтра. Одна карточка держится 3 с и уступает место следующей; пропущенный звонок — 8 с, после чего уходит в чип «!» в статус-строке и висит там до касания; свёрнутой строки в v1 нет, двух элементов в центре не бывает. Фильтр настраивается только на `primary` — в секции «Уведомления» существующего экрана сопряжения/онбординга, вместе с локальным списком избранных; на руле он только отображается из `verdict`. Снятие карточки на `companion` не снимает уведомление на `primary`. Карточка может налезать на полосу карты не больше 27% её высоты и никогда не закрывает точку положения и атрибуцию. Special access, слушатель и строка онбординга возвращены в E04 из E01 s06 (решение 2026-12-13) и показываются явным состоянием только на `primary`. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md), AD-9 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md), [ADR-009](../../../arch-velocompanion/adr/ADR-009-notification-zone-payload.md) и [EXPERIENCE.md#notification-queue](../../ux-system-companion-screen/EXPERIENCE.md#notification-queue).

## Outcome

Райдер не останавливается из-за сообщения и не теряет карту из-за него: p95 от появления уведомления до показа в центральной сцене — не выше 3 с (OKR-6), ни одно уведомление не закрывает данные поездки и карту целиком (INV-4, INV-18), а пилот хотя бы раз за поездку пользуется рулём (OKR-7).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-6 | p95 задержка от появления уведомления на `primary` до показа в центральной сцене, с | нет продукта | 3 | 2 | 1 | журнал сессии: метки `postedAt` на `primary` и `shownAt` на `companion`, свод по `session` и `notifId` | e04-s02-notification-arrives-card-and-queue (первый срез), e04-s04-evidence-journal-g6-and-okr7-pilot (замер, E04-REQ-124) |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10); пилот открыт до E05 | e04-s04-evidence-journal-g6-and-okr7-pilot (E04-REQ-125, E04-REQ-126) |

## Invariants

- **INV-4 — Notification zone only:** WHEN a notification arrives during a ride, the companion shall render it in the center stage only.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.

## Requirements

Сто тридцать два требования в EARS: `E04-REQ-01..132`. Номера выданы один раз и не перенумеровываются. В скобках — родительские `R`/`INV`/`OKR`, которые требование уточняет. E02-REQ-153..155 принадлежат контракту E02 и в `covers` E04 не входят; их отправляющая половина проверяется здесь.

### Special access и поверхность primary

- **E04-REQ-01 — Listener declaration:** The primary shall declare its notification listener with the `BIND_NOTIFICATION_LISTENER_SERVICE` permission. (E01 s06 decision 2026-12-13)
- **E04-REQ-02 — Listener label:** The primary shall give the listener a rider-visible label in the system notification-access list.
- **E04-REQ-03 — Notifications section:** The primary shall show a section titled "Уведомления" on its existing pairing and onboarding screen.
- **E04-REQ-04 — Section after onboarding:** The primary shall keep the "Уведомления" section reachable after onboarding completes.
- **E04-REQ-05 — Access row:** The section shall show the notification-access state and one button that opens `ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- **E04-REQ-06 — Re-read on resume:** WHEN the rider returns from the listener settings screen, the primary shall re-read the enabled listener list.
- **E04-REQ-07 — No requestPermissions:** The primary shall not pass notification-listener access to `requestPermissions`.
- **E04-REQ-08 — Explicit denied state:** IF the listener is off or revoked, THEN the primary shall show "Нет доступа к уведомлениям", its reason and one settings action. (INV-5)
- **E04-REQ-09 — Ride reachable:** IF the listener is off or revoked, THEN the companion shall keep the ride screen reachable. (INV-5)
- **E04-REQ-10 — No companion access state:** The companion shall show no notification-access denied card or chip.
- **E04-REQ-11 — Special access:** The primary shall treat notification access as special access, not a runtime permission. (INV-5, AD-11)

### Filter and favourites

- **E04-REQ-12 — Three filters:** The section shall offer exactly three filters: "Все приложения", "Только звонки" and "Избранные". (R17)
- **E04-REQ-13 — Default filter:** The primary shall apply "Все приложения" as the default filter on first run. (R17)
- **E04-REQ-14 — Filter persisted:** The primary shall persist the selected filter across process restarts. (R17)
- **E04-REQ-15 — Local favourites:** The primary shall store the favourites list only on the device. (R17, INV-6)
- **E04-REQ-16 — Add and remove:** The section shall let the rider add and remove favourite entries. (R17)
- **E04-REQ-17 — Entry text:** Each favourite entry shall be a non-empty name or number string. (R17)
- **E04-REQ-18 — Match rule:** The primary shall match a favourite entry to `sender` after trimming and case-insensitive comparison. (R17)
- **E04-REQ-19 — Group chat:** The primary shall match group-chat notifications by the conversation name carried in `sender`. (R17)
- **E04-REQ-20 — No contacts:** The primary shall not request `READ_CONTACTS` or read system contacts. (R17)
- **E04-REQ-21 — No person data:** The primary shall not read `EXTRA_PEOPLE` or `Person` for filtering. (R17, AD-9)
- **E04-REQ-22 — No new permission:** The filter UI shall not request a new runtime permission. (R17)
- **E04-REQ-23 — No onboarding row:** The filter UI shall not add an onboarding permission row. (R17)
- **E04-REQ-24 — No separate screen:** The primary shall keep filter and favourites on the existing screen, without a separate settings screen. (R17)
- **E04-REQ-25 — Calls pass always:** The primary shall pass `call` and `missed_call` under every filter. (R17)
- **E04-REQ-26 — Calls-only rule:** WHILE "Только звонки" is active, the primary shall pass only `call` and `missed_call` events. (R17)
- **E04-REQ-27 — Favourites rule:** WHILE "Избранные" is active, the primary shall pass matching notifications and all calls and missed calls. (R17)
- **E04-REQ-28 — Empty favourites:** WHILE the favourites list is empty, "Избранные" shall pass only `call` and `missed_call`. (R17)
- **E04-REQ-29 — Filter before send:** The primary shall apply the active filter before enqueueing a notification frame. (R17, AD-9)
- **E04-REQ-30 — Filtered not sent:** IF the active filter rejects a notification, THEN the primary shall not send its notification frame. (R17, AD-9)
- **E04-REQ-31 — Filtered count:** WHEN the primary rejects a notification, it shall write one `filtered` journal line with the cumulative `count`. (R17, ADR-009)
- **E04-REQ-32 — Count local:** The primary shall keep `filtered_count` local and out of every frame. (INV-6)
- **E04-REQ-33 — Filter change scope:** WHEN the rider changes the filter, the primary shall apply it only to notifications arriving after the change. (R17)
- **E04-REQ-34 — Queue not reset:** WHEN the rider changes the filter, the primary shall not clear or alter notifications already sent. (R17)
- **E04-REQ-35 — Filtered updates and removals:** IF a notification was filtered out, THEN the primary shall not send its `updated` or `removed` events. (R17)
- **E04-REQ-36 — Decision sticks:** The primary shall keep the posted filter decision for every `updated` and `removed` event of the same `notifId`. (R17)
- **E04-REQ-37 — Removed unknown:** IF the companion receives `removed` for an unknown `notifId`, THEN it shall ignore the frame. (R17)
- **E04-REQ-38 — Verdict values:** The primary shall set `verdict` to 1 for all apps, 2 for calls only and 3 for favourites. (R17)
- **E04-REQ-39 — Filter row read-only:** The companion shall show the filter read-only from the `verdict` of the last notification frame. (R17)
- **E04-REQ-40 — Filter row fallback:** The companion shall show "как на основном телефоне" before the first notification of a session. (R17)
- **E04-REQ-41 — No filter toggle:** The companion shall offer no filter toggle. (R17)
- **E04-REQ-42 — No companion filter:** The companion shall not re-filter or re-decide a notification. (R17, AD-9)
- **E04-REQ-43 — No settings frame:** The protocol shall add no filter-settings frame. (R17, AD-5)
- **E04-REQ-44 — No cancel frame:** The protocol shall add no notification-cancel frame or command. (R19, A-5)

### Notification pipeline, card and queue

- **E04-REQ-45 — Posted event:** WHEN the listener reports a posted notification, the primary shall send a `notification` frame with `event=posted`. (R14, AD-9)
- **E04-REQ-46 — Updated event:** WHEN an existing notification updates, the primary shall send `updated` with the same `notifId`. (AD-9)
- **E04-REQ-47 — Removed event:** WHEN the listener reports a removal, the primary shall send `removed` for that `notifId`. (AD-9)
- **E04-REQ-48 — Stable id:** The primary shall keep one `notifId` across the posted, updated and removed events of a notification. (AD-9)
- **E04-REQ-49 — Notification fields:** The primary shall put only event, verdict, notifId, iconId, sender and text in the `notification` frame. (R15, AD-9)
- **E04-REQ-50 — Sender source:** The primary shall take `sender` from `EXTRA_TITLE`. (R15)
- **E04-REQ-51 — Text source:** The primary shall take `text` from `EXTRA_TEXT`. (R15)
- **E04-REQ-52 — Sender limit:** The primary shall truncate `sender` to 20 UTF-8 bytes at a code-point boundary. (R15, AD-9)
- **E04-REQ-53 — Text limit:** The primary shall truncate `text` to 96 UTF-8 bytes at a code-point boundary. (R15, AD-9)
- **E04-REQ-54 — Truncated flag:** WHEN a field is truncated, the primary shall set the `TRUNCATED` flag on the frame. (R15, AD-9)
- **E04-REQ-55 — No extra fields:** The primary shall not read or send `EXTRA_MESSAGES`, `EXTRA_TEMPLATE`, `contentIntent`, `largeIcon` or `bigPicture`. (AD-9)
- **E04-REQ-56 — No people sent:** The primary shall not send `EXTRA_PEOPLE` or `Person` objects. (AD-9)
- **E04-REQ-57 — No full notification:** The primary shall not send the `Notification` object. (AD-9)
- **E04-REQ-58 — No channels:** The primary shall not send sound, vibration, channels or attachments. (AD-9)
- **E04-REQ-59 — Icon once:** The primary shall send an `icon` frame once per package. (R15, AD-9)
- **E04-REQ-60 — Icon format:** The primary shall send the icon as a 16×16 monochrome bitmap with `packageDigest` and format 1. (R15, AD-9)
- **E04-REQ-61 — Icon id:** The primary shall set `iconId` in the notification frame to the id of that icon. (R15, AD-9)
- **E04-REQ-62 — No new types:** The primary shall use the existing `notification` and `icon` frames without new types or major changes. (AD-5)
- **E04-REQ-63 — Identity gate:** The primary shall not send `notification` or `icon` frames before identity is confirmed. (INV-12, AD-6)
- **E04-REQ-64 — Icon cache:** The companion shall cache every received icon by `(packageDigest, iconId)`. (R15, AD-9)
- **E04-REQ-65 — Cache bound:** The companion shall keep at most 32 icon entries and evict the least recently used. (AD-9)
- **E04-REQ-66 — Glyph fallback:** IF no cached icon exists, THEN the companion shall draw the first letter of the sender. (R15, AD-9)
- **E04-REQ-67 — Bell fallback:** IF the sender is empty and no icon exists, THEN the companion shall draw a neutral bell. (R15, AD-9)
- **E04-REQ-68 — No digest glyph:** The companion shall not derive a glyph from `packageDigest`. (AD-9)
- **E04-REQ-69 — Card icon:** The notification card shall show the cached app icon at 36dp monochrome. (R15, DESIGN.md)
- **E04-REQ-70 — Sender display:** The notification card shall show the sender on one line at 30sp. (R15)
- **E04-REQ-71 — Text display:** The notification card shall show the text at 28sp in at most four lines. (R15)
- **E04-REQ-72 — No app name or time:** The notification card shall show no app name and no arrival time. (R15, AD-9)
- **E04-REQ-73 — Overflow meta:** WHEN waiting cards exist, the visible card shall show `+N ещё` with N equal to the number of waiting cards. (R16, AD-9)
- **E04-REQ-74 — Zone only:** The companion shall render every notification, call and missed call only in the center stage. (INV-4)
- **E04-REQ-75 — One resident:** The center stage shall show no more than one resident. (INV-18)
- **E04-REQ-76 — No overlays:** The companion shall show no notification as a dialog, toast, snackbar or overlay. (INV-4)
- **E04-REQ-77 — Overlap limit:** The notification card shall overlap the map band by no more than 27% of its height. (R14, INV-19)
- **E04-REQ-78 — Map floor:** The notification card shall never cover the position puck, the map attribution or more than 27% of the map band. (R14, INV-19)
- **E04-REQ-79 — One card:** The companion shall show at most one notification card at a time. (INV-18)
- **E04-REQ-80 — Timer start:** The companion shall start the 3 s card timer when the card reaches full opacity. (R16)
- **E04-REQ-81 — Hide after 3 s:** WHEN 3 s elapse from full opacity, the companion shall hide the notification card. (R16)
- **E04-REQ-82 — Next card:** WHEN a visible card hides, the companion shall show the next waiting card in the countdown. (R16)
- **E04-REQ-83 — New card queued:** WHEN a notification arrives while a card is visible, the companion shall append it to the queue. (R16, AD-9)
- **E04-REQ-84 — Queue depth:** The companion shall keep at most five waiting notification cards. (AD-9)
- **E04-REQ-85 — Overflow drop:** WHEN the waiting queue is full, the companion shall drop the oldest waiting card. (AD-9)
- **E04-REQ-86 — Updated visible:** WHEN `updated` arrives for the visible `notifId`, the companion shall replace its content and restart the 3 s timer. (R16, AD-9)
- **E04-REQ-87 — Updated waiting:** WHEN `updated` arrives for a waiting `notifId`, the companion shall update that waiting card in place. (AD-9)
- **E04-REQ-88 — Removed visible:** WHEN `removed` arrives for the visible `notifId`, the companion shall hide the card immediately. (AD-9)
- **E04-REQ-89 — Removed waiting:** WHEN `removed` arrives for a waiting `notifId`, the companion shall drop that card without showing it. (AD-9)
- **E04-REQ-90 — Swipe dismiss:** WHEN the rider swipes a notification card left past 72dp or 700dp/s, the companion shall dismiss it. (R19, A-5)
- **E04-REQ-91 — Dismiss scope:** WHEN the rider dismisses a notification on the companion, the primary shall keep the notification. (R19, A-5)
- **E04-REQ-92 — Swipe continues queue:** WHEN a swipe dismisses a card, the companion shall show the next waiting card. (R19)
- **E04-REQ-93 — Swipe only notifications:** The companion shall apply swipe dismissal only to notification cards. (R19)

### Call and missed call

- **E04-REQ-94 — Call signal:** The primary shall set `event=call` only when category is `CATEGORY_CALL` and `MODE_RINGTONE` or `fullScreenIntent` is present. (ADR-009)
- **E04-REQ-95 — Unconfirmed call:** IF the call signal is not confirmed, THEN the primary shall set `event=posted`. (ADR-009)
- **E04-REQ-96 — Missed signal:** The primary shall set `event=missed_call` for a notification with `CATEGORY_MISSED_CALL`. (R18)
- **E04-REQ-97 — Ring updates:** WHILE a call rings, the primary shall keep updates of that `notifId` as `call`. (ADR-009)
- **E04-REQ-98 — Call ended:** WHEN a ringing call ends or is removed, the primary shall send `removed`. (ADR-009)
- **E04-REQ-99 — Missed after ring:** WHEN a call is missed, the primary shall send `missed_call`. (R18)
- **E04-REQ-100 — No call log:** The primary shall classify missed calls without `READ_CALL_LOG`. (ADR-009)
- **E04-REQ-101 — Call card content:** The call card shall show "ЗВОНОК", the sender and "на основном телефоне". (DESIGN.md)
- **E04-REQ-102 — Missed card content:** The missed-call card shall show "ПРОПУЩЕННЫЙ ЗВОНОК" and the sender. (R18, DESIGN.md)
- **E04-REQ-103 — No call actions:** The call and missed-call cards shall have no answer, reject or callback buttons. (ADR-009)
- **E04-REQ-104 — Call priority:** The companion shall show `call` at priority 900 and preempt the current card within 120ms. (R14, INV-18)
- **E04-REQ-105 — Queue freeze:** WHILE a call is shown, the companion shall freeze the queue timer. (EXPERIENCE.md)
- **E04-REQ-106 — Call until end:** WHILE a call rings, the companion shall keep the call card until the call ends. (EXPERIENCE.md)
- **E04-REQ-107 — Interrupted returns:** WHEN a call ends, the companion shall return the interrupted card to the head of the queue with a fresh 3 s. (EXPERIENCE.md)
- **E04-REQ-108 — No auto-advance:** WHILE a call is shown, the companion shall not auto-advance the queue. (EXPERIENCE.md)
- **E04-REQ-109 — Missed after call:** WHEN a call becomes missed, the companion shall show the missed-call card for 8 s. (R18)
- **E04-REQ-110 — 8 s to chip:** WHEN 8 s elapse, the companion shall hide the missed-call card and show the missed chip. (R18, R32)
- **E04-REQ-111 — Chip presence:** WHILE a missed call stays unacknowledged, the companion shall show the "!" chip in the status rail. (R32)
- **E04-REQ-112 — Chip target:** The companion shall render the missed chip at 28dp with a 44dp touch target left of the clock. (R32)
- **E04-REQ-113 — Chip tap:** WHEN the rider taps the missed chip, the companion shall reopen the last missed-call card for 8 s. (R32)
- **E04-REQ-114 — Chip until:** The companion shall keep the missed chip until the rider taps it or a new call starts. (R32)
- **E04-REQ-115 — Last missed:** The companion shall keep only the last missed call and show no count. (R32)
- **E04-REQ-116 — New call:** WHEN a new call starts, the companion shall hide the missed chip; a new missed call replaces the stored one. (R32)
- **E04-REQ-117 — Chip no stage:** The missed chip shall not occupy the center stage or change the speed stage. (R32, INV-18)
- **E04-REQ-118 — Stale precedence:** WHILE ride values are stale, the companion shall hide the missed chip and keep the stale chip. (E02, R32)
- **E04-REQ-119 — Queue continues:** WHEN the missed card hides into the chip, the companion shall continue the queue. (R18, R32)
- **E04-REQ-120 — Call fact only:** The companion shall use `call` only for priority 900 and show no call duration or telecom controls. (ADR-009)

### Journal, privacy, OKR-6, OKR-7 and G6

- **E04-REQ-121 — Primary posted line:** WHEN the primary sends a `posted`, `missed_call` or `call` frame, it shall write a `notification_posted` line with `kind`, `notifId` and `postedAt`. (OKR-6)
- **E04-REQ-122 — Companion shown line:** WHEN a notification card reaches full opacity, the companion shall write a `notification_shown` line with `kind`, `notifId` and `shownAt`. (OKR-6)
- **E04-REQ-123 — Companion hidden line:** WHEN a notification card hides, the companion shall write a `notification_hidden` line with `notifId`, `shownAt`, `hiddenAt` and `reason`. (OKR-6)
- **E04-REQ-124 (OKR-6) — P95 band:** WHEN the tester merges the journals for a notification sample, the p95 gap from `postedAt` to `shownAt` shall be 3 s or less. (OKR-6)
- **E04-REQ-125 (OKR-7) — Pilot share:** WHEN the four-week pilot ends, the tester shall compute the share of rides with at least one command from the bars. (OKR-7)
- **E04-REQ-126 — Pilot sample:** The OKR-7 pilot shall use five to eight riders for four weeks and local session journals. (OKR-7, A-10)
- **E04-REQ-127 — Journal privacy:** The journal shall record no notification text, sender, contact name or other notification content. (INV-6, AD-14)
- **E04-REQ-128 — No telemetry:** The notification pipeline shall send no telemetry, analytics or crash report off the devices. (INV-7)
- **E04-REQ-129 — Local only:** Notification content and filter settings shall stay on the two devices. (INV-6)
- **E04-REQ-130 — G6 overlays:** The G6 evidence shall show no notification overlay over the ride data. (G6)
- **E04-REQ-131 — G6 filter:** The G6 evidence shall show that "Только звонки" passes calls and drops messages. (G6, R17)
- **E04-REQ-132 — G6 p95:** The G6 evidence shall record the p95 from `postedAt` to `shownAt` at 3 s or less. (G6, OKR-6)

## Story Coverage Matrix

Четыре истории; покрытие непрерывное и без пересечений — `E04-REQ-01..132`. Каждая история — Refined Story в [tickets/tickets.toml](tickets/tickets.toml) и своим файлом, с явными `covers`, своим уровнем проверки и своим `after`. Порядок строк — порядок сборки.

| Story | Refined Story | Уровень | REQ | INV | OKR |
| --- | --- | --- | --- | --- | --- |
| `e04-s01-notification-access-and-filter` | [story](tickets/story-e04-s01-notification-access-and-filter.md) | both + device | E04-REQ-01..44 | INV-5, INV-6, INV-7 | — |
| `e04-s02-notification-arrives-card-and-queue` | [story](tickets/story-e04-s02-notification-arrives-card-and-queue.md) | both | E04-REQ-45..93 | INV-4, INV-6, INV-18, INV-19 | OKR-6 (первый срез) |
| `e04-s03-call-missed-call-and-chip` | [story](tickets/story-e04-s03-call-missed-call-and-chip.md) | both + device | E04-REQ-94..120 | INV-4, INV-6, INV-7, INV-18, INV-19 | — |
| `e04-s04-evidence-journal-g6-and-okr7-pilot` | [story](tickets/story-e04-s04-evidence-journal-g6-and-okr7-pilot.md) | both + device | E04-REQ-121..132 | INV-6, INV-7 | OKR-6, OKR-7 |

Первая история — `e04-s01-notification-access-and-filter`: она первой доказывает самый рискованный путь — установку `primary` с объявленным слушателем и special access; затем фильтр, локальные избранные и read-only строка на руле. Вторая история — общий путь уведомления и очередь; третья — звонок, пропущенный и чип; четвёртая — журнал, G6 и открытый пилот.

Уровни: `both` — JVM и эмулятор, `device` — два телефона/реальный установщик; `both + device` означает, что правила проверяются на JVM/эмуляторе, а стендовые пункты открыты до двух телефонов и трёх диалеров и названы в историях, а не выдаются за проверенные.

## Scope from the PRD

Требования, которые эпик обязан закрыть: R14 (уведомление в единственной центральной сцене, налезание на карту не больше 27% её высоты), R15 (иконка приложения, отправитель и текст), R16 (карточка скрывается через 3 с), R17 (три фильтра, настроенные на `primary`, локальный список избранных и read-only строка на руле), R18 (пропущенный звонок — 8 с), R19 (снятие на `companion` не снимает уведомление на `primary`), R32 (чип пропущенного звонка в статус-строке, пока он не подтверждён).

Решения и ограничения, на которые эпик опирается: решение владельца 2026-12-11 (3 с у карточки, 8 с у пропущенного звонка плюс чип, свёрнутой строки нет, один жилец центра — INV-18, фильтр только на `primary`); A-5 (сворачивание на руле локально, кадра отмены нет); C-3 и AGENTS.md (доступ к уведомлениям — special access через `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`, а не runtime-разрешение); AD-9 (фильтр применяется на `primary` до отправки; `Notification` целиком, `EXTRA_MESSAGES`, `contentIntent` и `largeIcon` не пересекают границу); решение E01 s06 2026-12-13 (слушатель, строка онбординга и перечитывание возвращаются в E04); решения владельца 2026-12-17 (секция «Уведомления» на существующем экране `primary`, локальные избранные без контактов, default «Все приложения», границы фильтра и состояние special access только на `primary`).

## Done when

- G6: p95 ≤ 3 с по журналу (`postedAt` на `primary`, `shownAt` на `companion`), скриншот-дифф доказывает отсутствие оверлеев, а фильтр «Только звонки» пропускает звонки и молчит про сообщения (R17, E04-REQ-124, E04-REQ-130..132).
- Одна карточка живёт 3 с от полной непрозрачности; следующая встаёт на её место; `updated` перезапускает 3 с, `removed` убирает; свёрнутой строки нет; в центре не больше одного жильца (R16, INV-18, E04-REQ-75..89).
- Пропущенный звонок держится 8 с, затем превращается в чип «!» у часов; чип висит до касания или нового звонка; касание открывает последний пропущенный на 8 с; чип не занимает центр (R18, R32, E04-REQ-109..119).
- Фильтр на `primary`: секция «Уведомления» на существующем экране, доступная после онбординга; три фильтра, default «Все приложения», локальный список избранных, добавление/удаление, trim + case-insensitive; без `READ_CONTACTS`, `EXTRA_PEOPLE`, `Person` и нового runtime-разрешения; отфильтрованное не уходит и растёт `filtered_count`; на руле строка read-only из `verdict`; кадра настроек и отмены нет (R17, E04-REQ-03..44).
- Special access: слушатель, строка онбординга и re-read on resume возвращены в E04 по решению E01 s06; на `primary` явное «Нет доступа к уведомлениям» с причиной и одной кнопкой в системные настройки; на `companion` карточки и чипа этого состояния нет; экран поездки достижим (INV-5, E04-REQ-01..11).
- Звонок: `event=call` по `CATEGORY_CALL` + (`MODE_RINGTONE` или `fullScreenIntent`), иначе `posted`; `missed_call` по `CATEGORY_MISSED_CALL`; звонок вне очереди с заморозкой и возвратом прерванной карточки на 3 с; без `READ_CALL_LOG`, без ответа/сброса на руле; три диалера на стенде (E04-REQ-94..120, ADR-009).
- Карточка любой высоты налезает на полосу карты не больше 27% её высоты, точка положения и атрибуция видны всегда; уведомления не показываются диалогом, тостом или где-либо вне центральной сцены (R14, INV-4, INV-18, INV-19, E04-REQ-74..78).
- Приватность: в кадр не попадают `Notification` целиком, `EXTRA_MESSAGES`, `EXTRA_PEOPLE`, `contentIntent`, `largeIcon` и вложения; в журнале нет текста, отправителя и имён контактов; телеметрии нет (INV-6, INV-7, E04-REQ-55..62, E04-REQ-127..129).
- `OKR-7` — открытый стендовый пункт: после появления команд E05 провести 4-недельный пилот 5–8 райдеров и посчитать долю поездок с командой с руля по журналам (E04-REQ-125..126).

## Boundaries

- Non-goal: показ уведомления диалогом, тостом, снекбаром или где-либо вне центральной сцены (INV-4).
- Non-goal: свёрнутая строка уведомления; в v1 её нет — карточка уходит через 3 с, пропущенный звонок через 8 с в чип (решение 2026-12-11).
- Non-goal: передача `Notification` целиком, вложений, `largeIcon`, `contentIntent`, `EXTRA_PEOPLE`, `Person` и списка людей; границу пересекает только вердикт, отправитель, обрезанный текст и 1-битная иконка (AD-9).
- Non-goal: фильтры сверх трёх базовых, отдельный экран настроек `primary`, настройка фильтра на руле и отмена уведомления на `primary` с руля (R17, R19).
- Non-goal: `READ_CONTACTS`, системные контакты, выбор избранных из телефонной книги и любое чтение `EXTRA_PEOPLE`/`Person`; избранные — только локальный список строк (решение 2026-12-17).
- Non-goal: карточка или чип «нет доступа к уведомлениям» на `companion`; это состояние живёт только на `primary` (решение 2026-12-17).
- Non-goal: карточка плеера и полоса E05, их 8 с и команды; они делят слот, но реализуются в E05.
- Non-goal: вёрстка раскладки, высота полосы карты и геометрия слота — E02; здесь содержимое карточки, очередь и тайминги.
- Touch point: `NotificationListenerService` — special access даёт райдер в системных настройках; E04 возвращает слушатель, строку онбординга и re-read по решению E01 s06 2026-12-13; поток событий потребляется здесь.
- Touch point: центральная сцена, её приоритет и место над полосой карты — владелец E02; `CenterStageArbiter`, `ResidentRequest`, `NotificationResidentReader` и `RideSession` потребляются здесь, а не переписываются.
- Touch point: `NotificationEvent.CALL` и безопасный дефолт `posted` на проводе уже объявлены E02 (E02-REQ-153..156); E04 реализует отправляющую половину и не включает E02-REQ в свои `covers`.
- Touch point: журнал и его формат — владелец E01; E04 расширяет словарь меток `postedAt`/`shownAt`, не меняя `:protocol`.
- Touch point: медиа-слой E05 не начинается здесь; уведомление или звонок вытесняют плеер целиком через приоритет сцены.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md, sections Decisions, Journeys and flows, Instrumentation, Seams, Chunky story slice map
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E04: Notification zone
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-03 — Notification zone (R14, R15, R16, R17, R18, R19, R32)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-4, INV-5, INV-6, INV-7, INV-18, INV-19)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Notification card, Missed-call card, Missed chip), Layout & Spacing
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue, #center-stage, #state-patterns, #settings
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-4, AD-5, AD-9, AD-11, AD-14, Frame catalog v2, Операционный конверт (G6)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding-plan.md, Implementation Notes (2026-12-13)
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт E01 и E02: доступ к уведомлениям приходит из онбординга E01, а сцена живёт внутри экрана поездки E02 (Epic map PRD, OQ-11); доступ к уведомлениям и его строка онбординга перенесены в E04 решением E01 s06 2026-12-13 (см. ниже).
- Decision: 2026-12-09 — фильтр применяется на `primary` до отправки кадра; на `companion` фильтрации нет, иначе по эфиру поедет то, что не будет показано (ADR-009).
- Decision: 2026-12-11 — тайминги и место переписаны: карточка 3 с, пропущенный звонок 8 с плюс чип «!» до касания, свёрнутой строки нет, уведомление живёт только в центральной сцене и не спорит с плеером (INV-4, INV-18; `covers` расширен на R16, R18, R32).
- Decision: 2026-12-13 — E01 s06 (владелец) отложил `NotificationListenerService`, строку онбординга special access, перечитывание списка слушателей на resume и явное состояние при отзыве в E04: установщик отказывал в установке APK с объявленным слушателем. E04 возвращает их вместе с конвейером; артефакты E01 не меняются, `E01-REQ-72..74` остаются их контрактом и здесь не переоткрываются. Источник: [план E01 s06](../../tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding-plan.md#owner-feedback-pass-2026-12-13-second-round).
- Decision: 2026-12-17 — поверхность фильтра: секция «Уведомления» на существующем экране `primary` (сопряжение/онбординг), доступная и после онбординга; отдельного экрана настроек нет; в ней же выбор фильтра и локальный список избранных (E04-REQ-03..05, E04-REQ-12..24).
- Decision: 2026-12-17 — «Избранные» — локальный список строк (имя/номер), который ведёт райдер на `primary`; без `READ_CONTACTS`, системных контактов, `EXTRA_PEOPLE`/`Person`; сравнение с `sender` (`EXTRA_TITLE`) после trim и case-insensitive; групповой чат матчится по имени беседы; пустой список пропускает только звонки; добавление/удаление в UI; нового runtime-разрешения и строки онбординга нет (E04-REQ-15..24).
- Decision: 2026-12-17 — фильтр по умолчанию — «Все приложения» (E04-REQ-13).
- Decision: 2026-12-17 — границы фильтра: `call` и `missed_call` проходят при любом фильтре; «Только звонки» — только звонки/пропущенные; «Избранные» — уведомления из списка плюс все звонки/пропущенные; отфильтрованное не уходит и увеличивает `filtered_count`; смена фильтра действует только на уведомления, пришедшие после смены; очередь `companion` не сбрасывается; `updated`/`removed` отфильтрованного не отправляются; `removed` незнакомого `notifId` игнорируется; строка фильтра на `companion` read-only из `verdict` последнего кадра; кадра настроек и команды отмены нет (E04-REQ-25..44).
- Decision: 2026-12-17 — отзыв/отсутствие special access: явное состояние только на `primary` — в секции «Уведомления»/онбординге, с причиной, одной кнопкой в `ACTION_NOTIFICATION_LISTENER_SETTINGS` и перечитыванием enabled listeners на resume, без `requestPermissions`; на `companion` карточки «Нет доступа к уведомлениям» и чипа «!» для этого состояния нет; `companion` просто не получает уведомления. UX-контракт поправлен: удалены companion-состояние `notification-access-denied`, его микрокопия и упоминание в списке занятого центра; `DESIGN.md` больше не относит `danger` к отказу доступа (E04-REQ-01..11).
- Decision: 2026-12-17 — отправляющая половина звонка реализуется здесь: `event=call` по `CATEGORY_CALL` + (`MODE_RINGTONE` или `fullScreenIntent`), `missed_call` по `CATEGORY_MISSED_CALL`, `posted` при неопределённости; `E02-REQ-153..155` принадлежат контракту E02 и в `covers` E04 не входят, артефакты E02 не меняются (E04-REQ-94..100).
- Decision: 2026-12-17 — нарезка: четыре истории в порядке s01 → s02 → s03 → s04; `after`: s01 — [], s02 — [1], s03 — [1,2], s04 — [1,2,3]; s01 и s03 несут `hitl` для реального установщика/трёх диалеров, s04 — для двухтелефонного G6 и пилота; s02 — без `hitl`.
- Decision: 2026-12-17 — эпик-гейт `after` на E01 и E02 снят: оба эпика done, истории несут свой порядок и настоящие зависимости s01 → s02 → s03 → s04; открытые стендовые пункты E01/E02 не блокируют E04.
- Decision: 2026-12-17 — риск эпика — high: установка `primary` с объявленным слушателем и special access, три диалера для признака звонка и G6 `OKR-6`; проверка сверх критериев — реальная установка на телефон с выдачей/отзывом special access и входящий/отвеченный/пропущенный звонок на AOSP, Google и вендорном диалере.
- Assumption: выбранный фильтр и локальный список избранных переживают перезапуск процесса и обновление приложения; решение говорит о локальном хранении, а не о состоянии только на сессию.
- Assumption: карточка звонка не смахивается свайпом — UX описывает свайп для карточек уведомлений, а звонок живёт до конца; это не продуктовый вопрос, а следствие принятого правила.
- Assumption: `verdict` 1/2/3 — существующая раскладка E02 (все приложения / только звонки / избранные); E04 выравнивает продюсера под неё, раскладка протокола не меняется.
- Assumption: `postedAt` и `shownAt` — монотонные метки журнала; меж-устройственный свод идёт по `time_sync` offset, как в существующем формате журнала; `filtered` — накопительный счётчик в рамках поездки.
- Open questions closed: 2026-12-17 — все четыре вопроса (поверхность фильтра, локальные избранные, default/границы фильтра, состояние special access на `companion`) отвечены владельцем продукта в тот же день; открытых вопросов у эпика нет.
- Decision: 2026-12-17 — владелец закрыл E04 на текущем уровне доказательств, открытые стендовые пункты приняты открытыми, а не пройденными. Закрыты и приняты: 4.1 — `primary` 0.6.0 (17, debug, Obtainium) на Xiaomi 2203129G/Android 14, `PrimaryNotificationListener` объявлен и виден в системном списке/деталях, grant → «Доступ к уведомлениям есть», revoke → явное «Нет доступа к уведомлениям» с причиной и одной кнопкой, кнопка ведёт в `Settings$NotificationAccessSettingsActivity`, после grant и resume состояние снова «есть», на `companion` нет access-denied карточки/чипа; MIUI-нюанс — верхняя строка списка показывает `Velocompanion primary`, а rider-visible метка `Velocompanion: уведомления на руле` видна на детальном экране — принят как ROM-поведение ([s01 summary](tickets/evidence/2026-12-17/s01/summary.md)); G6-A — контролируемая выборка 10 уведомлений под «Избранные», отправитель `G6Test`, gaps 363–455 мс, p95 455 мс PASS, полный накопительный экспорт p95 342047 мс FAIL, 34 старых samples/6 missing shown — артефакт старого журнала и смешанных сессий, не чистая выборка; G6-B — no-overlay PASS по имеющейся геометрии, diff 61 556 px (2.375%), map band content 0 изменённых px, card bounds `[89,1162][991,1592]`, overlap 0.0000, нет диалогов/тостов/snackbar/popup/второй поверхности, карта E03 ещё не отрисована (puck/attribution — зарезервированные зоны, не регрессия); G6-C — сообщение при `calls_only` отфильтровано (`filtered` 2→3), карточки нет, PASS; реальные входящие звонки на Google Dialer — `call`/`missed_call` в журналах и карточки в UI-дампах, missed-карточка 8.001 с, session slice p95 по 3 samples 398 мс PASS ([g6 summary](tickets/evidence/2026-12-17/g6/summary.md), [calls summary](tickets/evidence/2026-12-17/calls/summary.md)). Принятые открытые пункты: визуальный чип «!» не подтверждён, потому что в момент missed телеметрия встала и по E04-REQ-118 показывался stale-чип «УСТАРЕЛО · N с» (8-секундная missed-карточка подтверждена); AOSP/vendor dialers на телефонах отсутствуют, проверен только Google Dialer; полный накопительный p95 FAIL — исторический артефакт, для OKR-6 используется session-scoped sample; OKR-7 pilot остаётся открытым после E05, 5–8 райдеров/4 недели.
- Decision: 2026-12-17 — новые стендовые наблюдения записаны в [stand-checks.md](../../stand-checks.md#2026-12-17--e04-итог-стенда-и-новые-наблюдения) как открытые, E01/E02 не переоткрываются: GATT-нотификации `primary→companion` замирают через ~20–30 с после `live` (MIUI/EATT timeouts, дубли RPA-bond'ов; помогает BT reset и перезапуск); после `am force-stop` `PrimaryNotificationListener` не появляется в Live notification listeners, хотя special access в списке остаётся, помогает повторная выдача того же allow_listener; первое включение special access дало всплеск `notification_posted` по уже существовавшим уведомлениям (8+), не часть G6-выборки; на 15:12 записи пары приложений пропали на обоих телефонах, причина не установлена, связка восстановлена сбросом BT; накопительный журнал даёт исторический p95 342047 мс и missing shown при смешении сессий, для OKR-6 нужен session-scoped sample; при смене фильтра `updated` уже принятого уведомления сохраняет прежнее решение фильтра (by design).
