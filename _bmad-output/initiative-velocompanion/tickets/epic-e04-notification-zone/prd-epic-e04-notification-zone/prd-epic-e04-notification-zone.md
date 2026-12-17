---
title: "E04 — Notification zone"
template: prd-epic
label: "Epic PRD"
version: 1.0.0
status: final
created: 2026-12-17
updated: 2026-12-17
sources:
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding-plan.md
  - AGENTS.md
---

# E04 — Notification zone

## Table of Contents

- [Context](#context)
- [Decisions](#decisions)
- [Invariants](#invariants)
- [Journeys and flows](#journeys-and-flows)
- [Requirements map](#requirements-map)
- [Rules, edge cases and failure modes](#rules-edge-cases-and-failure-modes)
- [Instrumentation](#instrumentation)
- [Seams](#seams)
- [Product specifics](#product-specifics)
- [Changes to the parent](#changes-to-the-parent)
- [Chunky story slice map](#chunky-story-slice-map)
- [Open questions](#open-questions)
- [Assumptions](#assumptions)

## Context

Эпик `epic-e04-notification-zone` в [инициативе Velocompanion](../../../initiative-velocompanion.md). Входы: [PRD инициативы](../../../../prd-velocompanion/prd-velocompanion.md), [архитектурный хребет](../../../../arch-velocompanion/arch-velocompanion.md), [UX-контракт](../../../ux-system-companion-screen/EXPERIENCE.md) и [ADR-009](../../../../arch-velocompanion/adr/ADR-009-notification-zone-payload.md). Задача эпика одной фразой: уведомление с `primary` доезжает до единственной центральной сцены `companion` коротким кадром, живёт там 3 с, пропущенный звонок — 8 с и чип, а фильтр применяется на `primary` до эфира.

**Владение.** `E04`, `CAP-5`, направление `INIT-03`, родительские требования `R14..R19`, `R32`. `R14`, `R15`, `R17` и `R19` приходят через `E04`; `R16`, `R18` и `R32` объявлены в инициативе и входят в `covers` эпика.

**Целевые полосы.** `OKR-6` — p95 от появления уведомления на `primary` до показа в центральной сцене: Passable 3 с, Good 2 с, Excellent 1 с. `OKR-7` — доля поездок пилота хотя бы с одной командой с руля: Passable 30%, Good 50%, Excellent 70%; пилот 5–8 райдеров, 4 недели, журналы сессий (решение A-10). Все числа снимаются локальным журналом, телеметрии нет (`INV-7`, `A-8`). Пилот `OKR-7` остаётся открытым стендовым пунктом до появления команд E05 и проведения пилота.

**Связывающие инварианты**, полный текст — в [PRD, Invariants](../../../../prd-velocompanion/prd-velocompanion.md#invariants): уведомление живёт только в центральной сцене (`INV-4`), отказ special access показан явно на `primary`, экран поездки остаётся достижимым (`INV-5`), данные и настройки не покидают два телефона (`INV-6`), телеметрии нет (`INV-7`), в сцене не больше одного жильца (`INV-18`), сцена не закрывает точку положения, атрибуцию и больше 27% карты (`INV-19`).

**Что решает архитектура.** `AD-9` и `ADR-009` — один жилец сцены, приоритет `call` 900 → уведомление/пропущенный 800 → `media` 700 → метрики 100; в кадр попадают только вердикт, `notifId`, `iconId`, отправитель ≤ 20 байт и текст ≤ 96 байт; иконка 16×16 1bpp; фильтр на `primary` до отправки. `AD-4` и `ADR-004` — `notification` и `icon` — bulk-кадры с фрагментацией, EVENT-очередь глубиной 5. `AD-5` и `ADR-005` — новые значения `event` аддитивны, major не растёт. `AD-11` и `ADR-011` — special access и `SDK_INT` только в `platform/`. `AD-14` и `ADR-014` — ручной DI, `StateFlow`, журнал метаданных и loopback-транспорт.

## Decisions

| Дата | Решение | Где закреплено |
| --- | --- | --- |
| 2026-12-11 | Карточка 3 с от полной непрозрачности, `missed_call` 8 с и чип «!» до касания, очередь 5 ожидающих, «+N ещё», `updated` перезапускает 3 с, `call` вне очереди с заморозкой и возвратом прерванной карточки на 3 с; свёрнутой строки нет; `call` — аддитивное значение `event` (5) | PRD `OQ-13`, `R16`, `R18`, `R32`; ADR-009; `EXPERIENCE.md#notification-queue` |
| 2026-12-13 | `NotificationListenerService`, строка онбординга special access, перечитывание и явное состояние при отзыве отложены из E01 s06 в E04: установщик отказывал в установке APK с объявленным слушателем. E04 возвращает их вместе с конвейером | `story-e01-s06-onboarding-plan.md`, Implementation Notes; `primary/src/main/AndroidManifest.xml` |
| 2026-12-17 | Поверхность фильтра — секция «Уведомления» на существующем экране `primary` (сопряжение/онбординг); отдельного экрана настроек нет; секция доступна и после онбординга; в ней же выбор фильтра и локальный список избранных | E04 Notes; `E04-REQ-03..05`, `E04-REQ-12..24` |
| 2026-12-17 | «Избранные» — локальный список строк (имя/номер), который ведёт райдер на `primary`; без `READ_CONTACTS`, системных контактов, `EXTRA_PEOPLE` и `Person`; сравнение с `sender` (`EXTRA_TITLE`) после trim и case-insensitive; групповой чат матчится по имени беседы в `sender`; пустой список пропускает только звонки; в UI добавление и удаление записей; нового runtime-разрешения и строки онбординга нет | E04 Notes; `E04-REQ-15..24` |
| 2026-12-17 | Фильтр по умолчанию — «Все приложения» | E04 Notes; `E04-REQ-13` |
| 2026-12-17 | `call` и `missed_call` проходят при любом фильтре; «Только звонки» пропускает только звонки и пропущенные; «Избранные» пропускает уведомления из локального списка и все звонки/пропущенные; отфильтрованное не уходит по BLE и увеличивает `filtered_count`; смена фильтра действует только на уведомления, пришедшие после смены; очередь `companion` не сбрасывается; `updated`/`removed` отфильтрованного не отправляются и `removed` незнакомого `notifId` игнорируется; строка фильтра на `companion` read-only из `verdict` последнего кадра; кадра настроек нет | E04 Notes; `E04-REQ-25..44` |
| 2026-12-17 | Отзыв/отсутствие special access: явное состояние только на `primary` — в секции «Уведомления»/онбординге, с причиной, одной кнопкой в `ACTION_NOTIFICATION_LISTENER_SETTINGS` и перечитыванием enabled listeners на resume; без `requestPermissions`; на `companion` карточки «Нет доступа к уведомлениям» и чипа «!» для этого состояния нет — `companion` просто не получает уведомления | E04 Notes; `EXPERIENCE.md#state-patterns`; `DESIGN.md`; `E04-REQ-01..11` |
| 2026-12-17 | Отправляющая половина звонка (`event=call` по `CATEGORY_CALL` + `MODE_RINGTONE` или `fullScreenIntent`, `missed_call` по `CATEGORY_MISSED_CALL`, `posted` при неопределённости) реализуется в E04; `E02-REQ-153..155` принадлежат контракту E02 и в `covers` E04 не входят; артефакты E02 не меняются | E04 Notes; `E04-REQ-94..100` |
| 2026-12-17 | Источник `postedAt` — момент появления уведомления на `primary`; `shownAt` — момент полной непрозрачности карточки на `companion`; метки пишутся в локальный журнал и сводятся по `session` и `notifId` с пересчётом `companion` по `time_sync`; текст и отправитель в журнал не попадают | E04 Notes; `E04-REQ-121..127` |

## Invariants

Родительские `INV-4`, `INV-5`, `INV-6`, `INV-7`, `INV-18`, `INV-19` наследуются и здесь не переписываются. Собственных инвариантов эпик не вводит.

## Journeys and flows

**E04-UJ-1 — Сообщение в дороге (UJ-3).** Аня едет; на `primary` приходит сообщение.
Получает: заметный сигнал в центре, который не закрывает карту и не требует остановки.

1. `primary` слушает уведомления; доступ к уведомлениям уже выдан в секции «Уведомления» (E04-REQ-01..11).
2. Активный фильтр — «Все приложения», по умолчанию (E04-REQ-13); фильтр применяется до отправки кадра (E04-REQ-29..30).
3. В кадр уходят `event`, `verdict`, `notifId`, `iconId`, отправитель и текст — не больше 20 и 96 байт UTF-8 (E04-REQ-49..53).
4. `companion` показывает одну карточку: иконка, отправитель 30sp, текст 28sp до четырёх строк; `+N ещё`, если есть ожидающие (E04-REQ-69..73).
5. Карточка уходит через 3 с от полной непрозрачности; следующая встаёт на её место (E04-REQ-79..82).
6. Значимый момент: приходит второе и третье сообщение — на карточке «+2 ещё», автопереход каждые 3 с (E04-REQ-73, E04-REQ-82, E04-REQ-84).

**E04-UJ-2 — Фильтр и избранные на `primary`.** Аня открывает приложение в кармане и настраивает, что показывать на руле.
Получает: три фильтра и локальный список избранных, который не требует доступа к контактам.

1. В секции «Уведомления» на существующем экране `primary` — фильтр и список избранных (E04-REQ-03..05, E04-REQ-12).
2. «Только звонки»: сообщения не уходят, растёт `filtered_count`; звонки и пропущенные проходят (E04-REQ-26, E04-REQ-31, E04-REQ-25).
3. «Избранные»: райдер добавил «Мама» и «Работа»; сообщение от «Мама» проходит после trim и case-insensitive; сообщение от «Магазин» не уходит (E04-REQ-16..19, E04-REQ-27).
4. Пустой список избранных пропускает только звонки и пропущенные (E04-REQ-28).
5. Смена фильтра не сбрасывает уже доставленные и ожидающие карточки; новое значение фильтра появится на `companion` со следующим кадром (E04-REQ-33..34, E04-REQ-39).

**E04-UJ-3 — Звонок во время очереди (Flow 3).** На `primary` звонит телефон; карточка уведомления в центре.
Получает: звонок вне очереди, затем пропущенный в чипе; очередь не теряется.

1. `primary` отличает звонок по `CATEGORY_CALL` и (`MODE_RINGTONE` или `fullScreenIntent`) и ставит `event=call` (E04-REQ-94); при неопределённости — `posted` (E04-REQ-95).
2. Звонок прерывает текущую карточку за 120ms; очередь замирает, автопереход не работает (E04-REQ-104..105, E04-REQ-108).
3. Звонок завершён или снят — `removed`, прерванная карточка возвращается в голову очереди с новыми 3 с (E04-REQ-98, E04-REQ-106..107).
4. Звонок пропущен — `missed_call` 8 с, затем чип «!» у часов (E04-REQ-99, E04-REQ-109..110).
5. Касание чипа открывает последний пропущенный ещё на 8 с; новый звонок прерывает всё и обновляет чип (E04-REQ-112..116).
6. Значимый момент: Аня не касалась телефона — пропущенный не теряется, очередь продолжается (E04-REQ-113, E04-REQ-119).

**E04-UJ-4 — Доступ к уведомлениям выключен или отозван.** Райдер отключил special access на `primary`.
Получает: явное состояние на `primary` и живой экран поездки; на руле — никакой ложной карточки «нет доступа».

1. В секции «Уведомления» строка показывает «Нет доступа к уведомлениям», причину и одну кнопку в системные настройки (E04-REQ-05, E04-REQ-08).
2. Райдер возвращается из системных настроек — строка перечитывает enabled listeners (E04-REQ-06).
3. На `companion` карточки и чипа этого состояния нет; экран поездки и связка работают (E04-REQ-09..10).
4. Значимый момент: доступ выдан заново — уведомления снова доезжают кадрами (E04-REQ-01..02, E04-REQ-45).

**E04-UJ-5 — Замер `OKR-6` и пилот `OKR-7`.** Тестировщик сводит журналы двух телефонов и считает полосы.
Получает: p95 от `postedAt` до `shownAt` и долю поездок пилота с командой с руля.

1. `primary` пишет `notification_posted` с `notifId` и `postedAt`; `companion` — `notification_shown` с `notifId`, `shownAt` и видом карточки (E04-REQ-121..122).
2. Журналы сводятся по `session` и `notifId`; `shownAt` пересчитывается по `time_sync` offset (E04-REQ-124, `docs/journal-format-v1.md`).
3. p95 ≤ 3 с — Passable `OKR-6`; результат на двухтелефонном стенде (G6) (E04-REQ-124, E04-REQ-132).
4. `OKR-7` считается по журналам 4-недельного пилота 5–8 райдеров; пилот остаётся открытым до появления команд E05 (E04-REQ-125..126).

## Requirements map

Канонический список — `E04-REQ-01..132` в [эпик-файле](../epic-e04-notification-zone.md#requirements). Здесь только карта групп, чтобы не дублировать EARS-текст.

| Group | IDs | Что проверяет |
| --- | --- | --- |
| Special access и поверхность `primary` | E04-REQ-01..11 | слушатель, секция «Уведомления», строка доступа, re-read на resume, явное состояние на `primary`, отсутствие состояния на `companion` |
| Фильтр и избранные | E04-REQ-12..44 | три фильтра, default, local storage, список избранных, правила сопоставления, границы фильтра, `filtered_count`, `verdict`, read-only строка, отсутствие кадра настроек и отмены |
| Провод и карточка | E04-REQ-45..93 | `posted`/`updated`/`removed`, поля и лимиты UTF-8, иконка и fallback-глиф, содержимое карточки, 3 с, очередь 5, «+N ещё», свайп, отсутствие оверлеев |
| Звонок и пропущенный | E04-REQ-94..120 | признак звонка, `missed_call`, вне очереди, заморозка, возврат прерванной карточки, 8 с, чип до касания |
| Журнал, `OKR-6`, `OKR-7`, G6 | E04-REQ-121..132 | `postedAt`/`shownAt`, p95, пилот, отсутствие PII, отсутствие телеметрии, G6 |

## Rules, edge cases and failure modes

- **Filter only on `primary`.** `companion` never filters or re-decides; its read-only row takes the filter name from the last `verdict`. Before the first notification of a session the row says «как на основном телефоне» (ADR-009).
- **Existing notifications keep their decision.** The filter decision made on `posted` sticks for `updated` and `removed` of that `notifId`. A filtered notification sends no frame at all, including `removed`; an unknown `removed` is ignored on `companion`.
- **Filter changes are not retroactive.** A change applies only to notifications arriving after the change; already sent and waiting cards on `companion` keep their 3/8 s timers; the queue is not reset. The new value shows in the read-only row on the next frame.
- **Local favourites.** Entries are rider-managed strings (name or number). Matching is trim + case-insensitive equality against `sender` (`EXTRA_TITLE`); group chats match by the conversation name that arrives in `sender`. No `READ_CONTACTS`, no system contacts, no `EXTRA_PEOPLE`/`Person`.
- **Calls pass every filter.** `call` and `missed_call` are always sent; «Только звонки» passes only those; «Избранные» passes matching notifications plus all calls and missed calls; an empty favourites list passes only calls and missed calls.
- **One card at a time.** A new notification never immediately replaces the visible card; it joins the queue. Queue depth is five waiting cards; overflow drops the oldest waiting and the visible card shows `+N ещё` (N = waiting count). `updated` of the visible card replaces its content and restarts 3 s; `updated` of a waiting card updates it in place; `removed` of the visible card hides it immediately; `removed` of a waiting card drops it without showing.
- **Calls outside the queue.** A ringing call preempts the current card within 120ms, freezes the queue timer and shows until the call ends. The interrupted card returns to the head of the queue with a fresh 3 s. A missed call becomes the `missed_call` card for 8 s, then the chip; the queue continues after the missed card. The call card has no answer, reject or callback controls; `call` is used only for the 900 priority.
- **Swipe is local.** Swipe left past 72dp or 700dp/s dismisses the visible notification card on `companion`; the primary notification stays. `companion` sends no cancel command and no settings frame. Swipe applies to notification cards, not to call or missed-call cards (see Assumptions).
- **Special access state.** The primary shows the denied state in the «Уведомления» section/onboarding with one action to `ACTION_NOTIFICATION_LISTENER_SETTINGS`, re-reads enabled listeners on resume and never uses `requestPermissions`. The companion shows no access-denied card or chip; it just stops receiving notification frames.
- **No overlays.** A notification, call or missed card is rendered only in the center stage, never as a dialog, toast, snackbar or any element outside the stage. One resident at a time (INV-4, INV-18); the card never covers the puck, attribution or more than 27% of the map band (INV-19).
- **Privacy.** The frame carries only the listed fields; the journal carries metadata only; no telemetry, analytics or crash reporting. Notification content stays on the two devices.
- **Failure paths.** If the listener is off, no frame is created. If a frame is fragmented and incomplete, E01's reassembler drops it entirely; no half card is shown. If the link is not identity-confirmed, no notification or icon frame leaves `primary`.

## Instrumentation

- **Primary journal:** `notification_posted` with `kind` (`posted`/`updated`/`missed_call`/`call`), `notifId` and `postedAt`; `filtered` with the cumulative `count`; the journal never carries sender, text or contact names.
- **Companion journal:** `notification_shown` with `kind`, `notifId` and `shownAt`; `notification_hidden` with `notifId`, `shownAt`, `hiddenAt` and `reason` (`timer`, `swipe`, `removed`, `preempted`); no notification text or sender.
- **OKR-6:** merge by `session` and `notifId`, convert `shownAt` with the `time_sync` offset, compute nearest-rank p95 of `shownAt − postedAt`; passable ≤ 3000 ms. `G6` is the two-phone evidence for p95 ≤ 3 s, no overlay and the calls-only filter.
- **OKR-7:** count rides with at least one command from the bars over the 4-week pilot of 5–8 riders; commands are E05, so the pilot stays open until E05 lands. E04 supplies the journal and pilot procedure, not the command implementation.
- **Stand points:** real-phone install with the listener declared, grant/revoke of special access, three dialers (AOSP, Google, vendor) for call/missed classification, and the two-phone G6/pilot runs. JVM and emulator prove the rules, not these stand results.

## Seams

| Unit | Owner | What E04 uses |
| --- | --- | --- |
| `CenterStageArbiter`, `ResidentRequest`, `ResidentKind` (`Call`, `Notification`, `MissedCall`), `SizeClass` | E02 | E04 sends resident requests and lets the stage choose the single winner; E04 does not change the slot geometry, priorities or transitions |
| `NotificationResidentReader` | E02 | maps `event` bytes to the three resident requests and counts `unknown_event`; E04 uses it and adds the sender-side event choice |
| `NotificationPayload`, `NotificationEvent`, `IconPayload`, `FrameQueue` | E01 / protocol | existing v2.1 frames and EVENT queue; no new frame types, no major change, no settings or cancel frame |
| `RideSession`, `RideFeed`, `StatusRail`, `SettingsSheet` | E02 | E04 feeds notification/call states and the missed chip; the filter row stays read-only and already consumes `verdict` |
| `NotificationListenerService` and special access | E04 (returned from E01 s06, 2026-12-13) | listener, manifest declaration, enabled-listener read, re-read on resume and primary denied state |
| `SessionJournal` and journal format | E01 | local metadata-only lines and golden-line tests; E04 extends the vocabulary with notification lines |
| Media card and strip | E05 | not started here; E04's notification/call preempts the player only through the E02 stage priority |

## Product specifics

- **Primary surface:** the existing pairing/onboarding screen gets the «Уведомления» section; it is not a new screen and remains reachable after onboarding. The section owns the filter control and the local favourites list.
- **Favourites UI:** add and remove entries; each entry is a plain string (name or number). No contacts permission, no system contacts, no `Person` or `EXTRA_PEOPLE`; the list is stored locally.
- **Filter default:** «Все приложения».
- **Filter semantics:** `call` and `missed_call` pass every filter; «Только звонки» passes only calls and missed calls; «Избранные» passes matching notifications and all calls/missed calls; empty list passes only calls/missed calls. Filter only on `primary`; `companion` shows the value read-only from `verdict`.
- **Call/missed content:** call card shows «ЗВОНОК», sender and «на основном телефоне»; missed card shows «ПРОПУЩЕННЫЙ ЗВОНОК» and sender; the chip is «!» left of the clock. No answer, reject or callback controls.
- **Special access:** explicit state only on `primary`; no companion access-denied card or chip. The UX contract was corrected on 2026-12-17 to remove the old companion state.

## Changes to the parent

No change to PRD scope, capabilities or requirements. The parent initiative's touch point now names `epic-e04-notification-zone` as owner of the notification-listener special access and its onboarding row. The E04 epic gate to E01 and E02 is removed because both epics are done; the four E04 stories carry their own order and dependencies, and the listener itself is returned by E04 (E01 s06 decision 2026-12-13).

## Chunky story slice map

Four chunky vertical stories; build order is table order. `E04-REQ-*` ranges are adopted verbatim in the story files and `tickets.toml`, with explicit IDs there.

| Story | Chunky Vertical Slice | Requirements | OKRs |
| --- | --- | --- | --- |
| S1 — Notification access and the filter on the primary | special access + listener + «Уведомления» section + local favourites + filter rules + verdict + read-only filter row + no settings/cancel frame | E04-REQ-01..44 | — |
| S2 — A notification arrives: frames, icons, card and queue | `posted`/`updated`/`removed` frames, sender/text limits, icon/fallback glyph, card content, 3 s, queue 5, «+N ещё», swipe, no overlays | E04-REQ-45..93 | OKR-6 (first cut) |
| S3 — Calls, missed calls and the missed-call chip | call/missed classification on `primary`, call priority 900, queue freeze, interrupted card return, missed 8 s, chip to tap/new call | E04-REQ-94..120 | — |
| S4 — Evidence: notification journal, G6 and the OKR-7 pilot | journal `postedAt`/`shownAt`/`hiddenAt`, p95 `OKR-6`, G6 evidence, `OKR-7` pilot open stand | E04-REQ-121..132 | OKR-6, OKR-7 |

## Open questions

None. All four questions raised on 2026-12-17 were answered by the product owner the same day and recorded in [Decisions](#decisions) and the epic Notes.

## Assumptions

- The selected filter and the local favourites list persist across process restarts and app updates; the decision says local storage, not session state.
- A call card is not swipe-dismissible: the UX contract specifies swipe for notification cards and keeps the call card until the call ends.
- `verdict` values 1/2/3 are the existing E02 mapping (all apps / calls only / favourites); E04 aligns its producer to them and the protocol layout does not change.
- `postedAt` and `shownAt` are monotonic journal times; the cross-device merge uses the `time_sync` offset as the existing journal format does.
- `filtered` is cumulative within the ride session and resets with the session; it never leaves `primary` as a frame.
