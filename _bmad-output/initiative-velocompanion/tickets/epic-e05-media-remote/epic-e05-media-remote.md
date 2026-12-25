---
tracker_id: ""
type: epic
title: "Media remote"
parent: "initiative-velocompanion"
status: done
covers: ["E05", "CAP-6", "INIT-04", "R34", "R35", "R36"]
okrs: ["OKR-5", "OKR-7"]
invariants: ["INV-3", "INV-5", "INV-17", "INV-18", "INV-19"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md", "docs/journal-format-v1.md", "docs/notification-evidence-g6-and-okr7.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e01-link-and-session", "epic-e02-ride-screen"]
refined: true
risk: high
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 108 EARS Requirements (E05-REQ-01..108), Story Coverage Matrix на четыре истории, Done when, Boundaries, References, Notes. Привязка к R-ids/OKR/INV — в строках требований; полная проза — в PRD, UX-контракте, ADR-008 и follow-up владельца 2026-12-18. -->

# E05 — Media remote

## Description

Пульт на руле: play, pause, следующий и предыдущий трек той сессии, которой принадлежит активное медиа-уведомление на `primary`, плюс название, исполнитель и имя плеера. Карточка живёт, пока медиасессия активна: пауза её не скрывает, полная форма сворачивается в полоску 56dp через 8 с без касаний, касание полоски разворачивает её ещё на 8 с, а уходит плеер только когда сессию уничтожили или сняли медиа-уведомление. Полная карточка и полоска делят один слот центральной сцены с уведомлениями: пришло уведомление или звонок — плеер скрывается целиком, после очереди возвращается в прежнем размере. На `companion` нет ни аудиопотока, ни аудиофокуса, ни списка сессий. Special access к уведомлениям остаётся только на `primary` по решению E04: без него медиасессии нет, а на `companion` карточки/чипа доступа нет. Эпик также даёт аддитивные `tap`/`applied` в журнале для OKR-5 и пилота OKR-7. Follow-up 2026-12-18 по живой проверке владельца: медиа-уведомления плеера не попадают в E04-зону, полоска показывает три транспортные кнопки, а обновления и смена форм идут на месте с микроанимациями. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md), AD-8 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md) и на [EXPERIENCE.md#media-player](../../ux-system-companion-screen/EXPERIENCE.md#media-player).

## Outcome

Райдер в наушниках ставит паузу и переключает трек, не доставая телефон, за p95 не выше 500 мс (OKR-5), звук остаётся на `primary` (INV-3), а долю поездок с командой с руля показывает пилот OKR-7.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-5 | p95 задержка от нажатия кнопки до применения команды на `primary`, мс | нет продукта | 500 | 300 | 150 | журнал сессии: `tap` на `companion` и `applied` на `primary` по `cmdId`, пересчёт по `time_sync`; стенд G7 | S1 (команды и `ack`), S3 (журнал, G7) |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий: поездка с `tap` (решение A-10) | S3 (пилот) |

## Invariants

- **INV-3 — No audio across devices:** The system shall not transfer audio between the primary and the companion.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-17 — No player picker:** The companion shall not offer a list of media sessions.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.

## Requirements

- **E05-REQ-01 — Notification-bound session:** The primary shall control the media session that owns the active media notification. (R28, AD-8)
- **E05-REQ-02 — Media-session token:** The primary shall read the session token from `Notification.EXTRA_MEDIA_SESSION` on the active media notification. (R28, ADR-008)
- **E05-REQ-03 — Package match:** The primary shall accept a media controller only when its package matches the notification package. (R28, ADR-008)
- **E05-REQ-04 — One open controller:** The primary shall keep one media controller open until the session is destroyed or its notification is removed. (R28, ADR-008)
- **E05-REQ-05 — Missing token fallback:** IF `EXTRA_MEDIA_SESSION` is absent, THEN the primary shall resolve only the controller of the same package. (R28, ADR-008)
- **E05-REQ-06 — Resolver only:** The primary shall confine `getActiveSessions` to the same-package controller resolver and keep its results out of the UI. (R28, INV-17, ADR-008)
- **E05-REQ-07 — No player picker:** The companion shall not offer a list of media sessions or a player picker. (INV-17, R28)
- **E05-REQ-08 — Session end frame:** WHEN the bound session is destroyed or its media notification is removed, the primary shall send `media_metadata` with `state = none`. (R28, R34, ADR-008)
- **E05-REQ-09 — No listener access:** WHILE notification access is missing or revoked, the primary shall create no media bridge and send no media metadata. (INV-5, E04-REQ-08/10)
- **E05-REQ-10 — Metadata on change:** WHEN the bound session's metadata or playback state changes, the primary shall send `media_metadata`. (R21, ADR-008)
- **E05-REQ-11 — Metadata on live link:** WHEN the link becomes live with a bound session, the primary shall send the current `media_metadata`. (R21, ADR-008)
- **E05-REQ-12 — Metadata fields:** The primary shall populate `media_metadata` with state, player name, title, and artist. (R21, ADR-008)
- **E05-REQ-13 — Playback state values:** The primary shall encode playback state as 1 playing, 2 paused, or 3 none. (ADR-008)
- **E05-REQ-14 — String limits:** The primary shall encode player up to 48, title up to 48, and artist up to 32 UTF-8 bytes. (R21, ADR-008)
- **E05-REQ-15 — Truncation flag:** WHEN a metadata string exceeds its limit, the primary shall truncate it on a code point boundary and set `TRUNCATED`. (ADR-008)
- **E05-REQ-16 — Ellipsis:** WHEN a metadata string arrives with `TRUNCATED`, the companion shall append "…" to that string. (ADR-008)
- **E05-REQ-17 — Metadata display:** WHILE a media session is active, the companion shall show its title, artist, and player name. (R21)
- **E05-REQ-18 — Unknown track:** IF an active session has an empty title, THEN the companion shall show "Неизвестный трек" with active transport buttons. (R22)
- **E05-REQ-19 — Paused icon:** WHILE the active session is paused, the companion shall show the play icon. (R34, UX)
- **E05-REQ-20 — Playing icon:** WHILE the active session is playing, the companion shall show the pause icon. (R34, UX)
- **E05-REQ-21 — No session state:** WHEN no media session is active, the companion shall show "Нет активного плеера" for 3 seconds after a player-button tap. (R29)
- **E05-REQ-22 — Inactive controls:** WHILE "Нет активного плеера" is shown, the companion shall disable the transport buttons. (R29, UX)
- **E05-REQ-23 — No card without tap:** The companion shall not show a no-active-player card until the rider taps the player button. (R29, UX)
- **E05-REQ-24 — Player button:** The companion shall show a player button in the status rail. (UX)
- **E05-REQ-25 — Commands sent:** WHEN the rider taps play, pause, next, or previous, the companion shall send a `media_command` with the command and a `commandId`. (R20)
- **E05-REQ-26 — Command values:** The companion shall encode play as 1, pause as 2, next as 3, and previous as 4. (R20, SCHEMA)
- **E05-REQ-27 — Primary applies:** WHEN the primary receives `media_command`, it shall apply the command to the bound media controller. (R20)
- **E05-REQ-28 — Ack on apply:** WHEN the primary applies a media command, it shall send an `ack` for that command. (R20, ADR-008)
- **E05-REQ-29 — No second command:** WHILE a command awaits its `ack`, the companion shall not send a second command. (R20, ADR-008)
- **E05-REQ-30 — Blocked button:** WHILE a command awaits its `ack`, the companion shall block the tapped transport button. (R20, UX)
- **E05-REQ-31 — Pending label:** WHILE a command awaits its `ack`, the companion shall show "Применяется". (UX)
- **E05-REQ-32 — Ack timeout:** IF no `ack` arrives within 1.5 seconds, THEN the companion shall unblock the button without resending the command. (ADR-008)
- **E05-REQ-33 — Reject ack:** IF the primary cannot apply a media command, THEN it shall answer `ack` with a non-ok status. (ADR-008)
- **E05-REQ-34 — Unblock on reject:** WHEN the companion receives a non-ok `ack`, it shall unblock the button without resending the command. (ADR-008)
- **E05-REQ-35 — No queue retry:** IF the outbound queue rejects a `media_command`, THEN the companion shall not resend it. (ADR-004)
- **E05-REQ-36 — No uncontrolled player:** The primary shall not control a player that owns no active media notification. (R28, ADR-008)
- **E05-REQ-37 — No androidx.media:** The companion shall not depend on `androidx.media` or construct `MediaController`. (INV-3, R24)
- **E05-REQ-38 — No audio focus:** The companion shall not request audio focus. (INV-3, R24)
- **E05-REQ-39 — No audio stream:** The companion shall not hold an audio stream or receive audio from the primary. (INV-3, R24)
- **E05-REQ-40 — Four commands only:** The companion shall offer only play, pause, next, and previous transport commands. (R20, OQ-7)
- **E05-REQ-41 — Center-stage card:** The full media card shall occupy the center stage at priority 700. (R23, INV-18)
- **E05-REQ-42 — Card overlap:** The media card shall overlap the map band by at most 27% of its height. (R23, INV-19)
- **E05-REQ-43 — Card map floor:** The media card shall not cover the position puck or the map attribution. (INV-19)
- **E05-REQ-44 — Card geometry:** The full media card shall measure 328dp wide and 196dp high with three 64dp transport buttons. (DESIGN.md)
- **E05-REQ-45 — Button gap:** The transport buttons shall have a 12dp gap. (DESIGN.md)
- **E05-REQ-46 — Card haptic:** WHEN the rider presses a transport button, the companion shall provide haptic feedback. (UX)
- **E05-REQ-47 — Card shown on active:** WHEN a media session becomes active, the companion shall show the full media card. (R34)
- **E05-REQ-48 — Card yields:** The full media card shall yield the center stage to a call or notification. (R34, INV-18)
- **E05-REQ-49 — State none:** WHEN `media_metadata` reports `state = none`, the companion shall hide the full media card. (R29, R34)
- **E05-REQ-50 — Collapse after 8 s:** WHEN the full media card stays for 8 seconds without a tap, the companion shall collapse it to the media strip. (R35)
- **E05-REQ-51 — Timer start:** The companion shall start the 8-second collapse timer when the full card reaches full opacity. (R35, UX)
- **E05-REQ-52 — Any tap resets:** WHEN the rider taps the full media card, the companion shall restart its 8-second collapse timer. (R35, UX)
- **E05-REQ-53 — Strip expands:** WHEN the rider taps the media strip, the companion shall expand the full media card for 8 seconds. (R36)
- **E05-REQ-54 — Strip button works:** WHEN the rider taps the strip play/pause button, the companion shall send the command without expanding the card. (R20, UX)
- **E05-REQ-55 — Strip content:** The media strip shall show the track, artist, and a 48dp play/pause button. (DESIGN.md)
- **E05-REQ-56 — Strip separate band:** The media strip shall occupy its own 56dp band above the map and not the center stage. (R35, INV-18)
- **E05-REQ-57 — Strip placement:** The media strip shall measure 328dp wide and sit 12dp above the map band. (DESIGN.md)
- **E05-REQ-58 — Strip map floor:** The media strip shall not cover the position puck or the map attribution. (INV-19)
- **E05-REQ-59 — Strip with metrics:** WHILE the media strip is visible, the companion shall keep the metrics row visible. (UX)
- **E05-REQ-60 — Strip speed stage:** WHILE the media strip is visible, the companion shall show the speed at stage A. (UX)
- **E05-REQ-61 — Strip hidden by card:** WHEN the full media card is shown, the companion shall hide the media strip. (INV-18, UX)
- **E05-REQ-62 — Pause keeps size:** WHEN the active session pauses, the companion shall keep the media surface size and visibility and change only the play/pause icon. (R34, UX)
- **E05-REQ-63 — Continuous visibility:** WHILE the session is active and no higher resident occupies center stage, the companion shall keep the media surface visible as card or strip. (R34)
- **E05-REQ-64 — Hide both forms:** WHEN a notification or call occupies the center stage, the companion shall hide the full card and the strip within 120ms. (INV-18, ADR-008)
- **E05-REQ-65 — No pause on hide:** WHEN a notification or call hides the media surface, the primary shall not pause the media session. (ADR-008)
- **E05-REQ-66 — Restore after 600ms:** WHEN the last higher-priority card hides, the companion shall restore the media surface after 600ms in its previous form. (ADR-008)
- **E05-REQ-67 — Restore full timer:** IF the restored form is the full card, THEN the companion shall restart its 8-second timer. (R35, ADR-008)
- **E05-REQ-68 — Session end hides strip:** WHEN the bound session ends or its media notification is removed, the companion shall hide the media strip. (R34)
- **E05-REQ-69 — Surface leaves only:** The companion shall permanently remove the media surface only when the session ends or its media notification is removed. (R34, ADR-008)
- **E05-REQ-70 — Player button collapse:** WHEN the rider taps the player button while the full card is visible, the companion shall collapse the full card to the strip. (UX)
- **E05-REQ-71 — Player button expand:** WHEN the rider taps the player button while the strip is visible, the companion shall show the full card for 8 seconds. (UX)
- **E05-REQ-72 — Player button no playback change:** The player button shall not change the playback state. (UX)
- **E05-REQ-73 — Tap journal:** WHEN the rider sends a transport command in an open ride, the companion shall write one `tap` journal line with that `cmdId`. (OKR-5, OKR-7)
- **E05-REQ-74 — Applied journal:** WHEN the primary applies a media command in an open ride, it shall write one `applied` journal line with the same `cmdId`. (OKR-5)
- **E05-REQ-75 — Additive journal:** The `tap` and `applied` events shall extend journal format v1 additively without changing existing lines. (OKR-5, OKR-7)
- **E05-REQ-76 — OKR-5 arithmetic:** The OKR-5 measurement shall compute nearest-rank p95 from companion `tap` to primary `applied` with the same `cmdId` and `time_sync` offset. (OKR-5, ADR-008)
- **E05-REQ-77 — G7 three players:** The G7 stand check shall run three popular players through four commands and record p95 ≤ 500 ms by journal. (OKR-5, G7)
- **E05-REQ-78 — G7 audio focus:** The G7 stand check shall show no audio-focus request for the companion in `dumpsys audio`. (INV-3, R24)
- **E05-REQ-79 — G7 dependencies:** The G7 check shall show no `androidx.media` dependency in the companion build. (INV-3, R24)
- **E05-REQ-80 — OKR-7 pilot:** The OKR-7 pilot shall run 5–8 riders for 4 weeks and count rides with at least one companion `tap`. (OKR-7, A-10)
- **E05-REQ-81 — OKR-7 evidence only:** The OKR-7 result shall come only from the four-week rider journals, not JVM or emulator tests. (OKR-7)
- **E05-REQ-82 — Lines metadata only:** The `tap` and `applied` lines shall contain `cmdId` and v1 metadata only, never title, artist, or player text. (journal-format-v1)
- **E05-REQ-83 — Media classification:** The primary shall classify a notification as media when its category is `CATEGORY_TRANSPORT` or it carries `EXTRA_MEDIA_SESSION`. (R28, ADR-008)
- **E05-REQ-84 — Media-only routing:** The primary shall route each media notification only to the media bridge. (E05-REQ-01, ADR-008)
- **E05-REQ-85 — No E04 media frames:** The primary shall send no `notification` or `icon` frame for a media notification. (E04-REQ-45..63, ADR-009)
- **E05-REQ-86 — No posted journal line:** The primary shall write no `notification_posted` journal line for a media notification. (E04-REQ-121, journal-format-v1)
- **E05-REQ-87 — No filter decision:** The primary shall not apply the notification filter to a media notification or count it as `filtered`. (R17, ADR-009)
- **E05-REQ-88 — Media updates and removal:** The primary shall deliver media-notification updates and removals only to the media bridge. (E05-REQ-08, ADR-008)
- **E05-REQ-89 — Non-media unchanged:** The primary shall keep non-media notifications, calls, and missed calls on the E04 path. (E04-REQ-25, E04-REQ-29)
- **E05-REQ-90 — No E04 card for media:** The companion shall show no E04 notification card or queue entry for a media notification. (E04-REQ-45, INV-18)
- **E05-REQ-91 — In-place surface update:** WHEN a session's metadata or playback state changes, the companion shall update its title, artist, player, and icon in place. (R21, R34)
- **E05-REQ-92 — Form stays on update:** The companion shall not hide, collapse, or expand the media surface on metadata or playback-state updates. (R34, INV-18)
- **E05-REQ-93 — Replacement keeps primary state:** WHEN a player replaces its media notification during an active session, the primary shall not send `state = none`. (R28, ADR-008)
- **E05-REQ-94 — Replacement keeps surface:** WHEN a player replaces its media notification during an active session, the companion shall update the same media surface in place. (R34, ADR-008)
- **E05-REQ-95 — Final removal hides:** WHEN the active session ends or its final media notification is removed, the companion shall hide the media surface. (R34, ADR-008)
- **E05-REQ-96 — Strip three controls (supersedes single-button clause of E05-REQ-55):** The media strip shall show previous, play/pause, and next transport buttons. (R20, UX 2026-12-18)
- **E05-REQ-97 — Strip button targets:** The media strip's previous, play/pause, and next buttons shall each have a 48dp touch target. (DESIGN.md, UX)
- **E05-REQ-98 — Strip geometry retained:** The media strip shall keep its 56dp height, 328dp width, and center-stage exclusion with three controls. (R35, INV-18)
- **E05-REQ-99 — Strip command without expansion:** WHEN the rider taps previous, play/pause, or next on the strip, the companion shall send that command without expanding the card. (R20, R36)
- **E05-REQ-100 — Strip track and artist:** The media strip shall show the track and artist alongside its three transport buttons. (R21, DESIGN.md)
- **E05-REQ-101 — Strip pending block:** WHILE a strip command awaits its `ack`, the companion shall block all three strip transport buttons. (E05-REQ-30, ADR-008)
- **E05-REQ-102 — Card-strip animation:** WHEN the media surface changes between the full card and strip, the companion shall animate the size and content transition. (UX, R35)
- **E05-REQ-103 — Strip appearance animation:** WHEN the media strip appears or disappears, the companion shall animate its appearance or disappearance. (UX, R35)
- **E05-REQ-104 — Metrics lift animation:** WHEN the media strip appears or disappears, the companion shall animate the metrics row by 68dp. (UX, E02)
- **E05-REQ-105 — In-place content animation:** WHEN playback state, pending label, title, artist, player, or play/pause icon changes, the companion shall animate the change in place. (UX, R34)
- **E05-REQ-106 — Reduce motion:** WHILE reduce motion is on, the companion shall apply media changes with zero-duration transitions. (UX, E02-REQ-18)
- **E05-REQ-107 — Micro-animation bound:** Media micro-animations shall complete within 240 ms. (UX)
- **E05-REQ-108 — Preemption animation:** WHEN a notification or call occupies the center stage, the companion shall animate media hide and restore with E02 transitions. (INV-18, E02)

## Story Coverage Matrix

Четыре истории; покрытие непрерывное и без пересечений — `E05-REQ-01..108`. Каждая история — Refined Story в [tickets/tickets.toml](tickets/tickets.toml) и своим файлом, с явными `covers`, своим уровнем проверки и своим `after`. Порядок строк — порядок сборки.

| Story | Refined Story | Level | Requirements Covered | Binding Invariants | OKRs Moved |
| --- | --- | --- | --- | --- | --- |
| `e05-s01-media-remote-controls-the-active-session` | [story](tickets/story-e05-s01-media-remote-controls-the-active-session.md) | both (jvm + emulator) | E05-REQ-01..49 | INV-3, INV-5, INV-17, INV-18, INV-19 | OKR-5 (команды и `ack`) |
| `e05-s02-card-collapse-strip-and-stage` | [story](tickets/story-e05-s02-card-collapse-strip-and-stage.md) | both (jvm + emulator) | E05-REQ-50..72 | INV-18, INV-19 | — |
| `e05-s03-command-journal-g7-and-okr7-pilot` | [story](tickets/story-e05-s03-command-journal-g7-and-okr7-pilot.md) | both + device (HITL) | E05-REQ-73..82 | INV-3 | OKR-5, OKR-7 |
| `e05-s04-media-widget-followups` | [story](tickets/story-e05-s04-media-widget-followups.md) | both + device (HITL) | E05-REQ-83..108 | INV-3, INV-5, INV-17, INV-18, INV-19 | — |

Первая история — `e05-s01-media-remote-controls-the-active-session`: она первой доказывает самый рискованный путь — привязку к сессии активного медиа-уведомления стороннего плеера (F-4) и четыре команды с `ack`; в ней же метаданные, неизвестный трек, «нет активного плеера» и карточка в центре. Вторая — `e05-s02-card-collapse-strip-and-stage`: сворачивание через 8 с, полоска 56dp, разворот касанием, пауза без смены размера, вытеснение уведомлением/звонком и возврат через 600 мс. Третья — `e05-s03-command-journal-g7-and-okr7-pilot`: аддитивные `tap`/`applied`, OKR-5 p95, стенд G7 и четырёхнедельный пилот OKR-7; это HITL-история. Четвёртая — `e05-s04-media-widget-followups`: follow-up по живой проверке владельца 2026-12-18 — медиа-уведомления не попадают в E04-зону, медиа-поверхность обновляется на месте, полоска получает три транспортные кнопки, а смена форм и контента идёт через микроанимации; real-phone приёмка — HITL.

Уровни: `both` — JVM и эмулятор; `device` — два телефона/реальный стенд. G7, пилот OKR-7 и real-phone приёмка follow-up остаются открытыми HITL-пунктами до реального прогона и не закрываются JVM/эмулятором.

## Scope from the PRD

Требования, которые эпик обязан закрыть: R20 (play, pause, next, previous применяются на `primary`), R21 (название, исполнитель и имя плеера, пока сессия активна), R22 (нет метаданных — кнопки и подпись «неизвестный трек»), R23 (карточка в той же центральной сцене с налезанием на карту не больше 27%), R24 (на `companion` нет аудиопотока и аудиофокуса), R28 (управляется сессия активного медиа-уведомления), R29 (нет сессии — состояние «нет активного плеера» по кнопке плеера на 3 с), R34 (карточка видна, пока сессия активна), R35 (полная карточка сворачивается в полоску через 8 с), R36 (касание полоски разворачивает полную карточку).

Решения и ограничения, на которые эпик опирается: решение владельца 2026-12-11 (пауза не скрывает плеер, уход только по уничтожению сессии или снятию медиа-уведомления, полная карточка 8 с → полоска, полоска и карточка делят один слот с уведомлениями, INV-18); OQ-7 (громкость и обложка — второй этап, пульт остаётся четыре команды); OQ-8 и INV-17 (выбора плеера нет вообще: сессия определяется активным медиа-уведомлением); C-3 и AGENTS.md (без special access к уведомлениям токена сессии не будет), AD-8 (единственный открытый `MediaController`, `getActiveSessions` только как резолвер пакета); решение E04 от 2026-12-17 (special access и явное состояние отказа только на `primary`; на `companion` карточки/чипа доступа нет); journal-format-v1 и E04 s04 (E05 — владелец `tap`/`applied` и будущего пилота OKR-7).

Follow-up 2026-12-18 (живая проверка владельца): полоска получает три транспортные кнопки (E05-REQ-96 заменяет одно-кнопочную часть E05-REQ-55), медиа-уведомления плеера исключаются из E04-пути и идут только в медиа-мост, медиа-поверхность обновляется на месте при pause/смене трека, а смена форм/контента и вытеснение идут через микроанимации с reduce-motion (E05-REQ-83..108). Запрос владельца на управление громкостью в E05 не входит (OQ-7) и вынесен в открытый вопрос Notes; протокол не меняется.

## Done when

- G7: три популярных плеера × четыре команды, p95 ≤ 500 мс по журналу (`tap` → `applied` по `cmdId` с `time_sync`); `dumpsys audio` на `companion` не показывает ни одного запроса аудиофокуса; это открытый стендовый HITL-пункт до прогона (R20, OKR-5, E05-REQ-77..79).
- `gradlew.bat :companion:dependencies` не содержит `androidx.media`; в `:companion` нет `MediaController` и `requestAudioFocus` (INV-3, R24, E05-REQ-37..39).
- Медиа-поверхность видна, пока сессия активна и центр не занят элементом выше по приоритету; пауза не меняет ни размер, ни видимость, только иконку; полная карточка сворачивается в полоску через 8 с без касаний, касание полоски разворачивает её ещё на 8 с, касание карточки сбрасывает отсчёт (R34, R35, R36, E05-REQ-47..72).
- Полоска — отдельная полоса 56dp над картой, не жилец центра; при уведомлении или звонке скрываются обе формы, после очереди плеер возвращается через 600 мс в прежнем размере; уходит только при уничтожении сессии или снятии медиа-уведомления (INV-18, ADR-008, E05-REQ-56..69).
- Плеер без метаданных: карточка показывает подпись «неизвестный трек», кнопки работают (R22); без сессии вовсе — «нет активного плеера» по кнопке плеера на 3 с (R29); ни одного списка сессий и выбора плеера в UI: `getActiveSessions` — только `primary/media/SessionBinder.kt` как резолвер того же пакета (INV-17, R28, E05-REQ-05..07, E05-REQ-18..24).
- Карточка в центральной сцене с приоритетом 700, налезание на карту не больше 27%, точка положения и атрибуция видны; команда уходит одной `media_command`, кнопка блокируется до `ack` или 1,5 с, повторное нажатие не шлёт вторую команду (R20, R23, INV-18, INV-19, E05-REQ-25..36, E05-REQ-41..45).
- Журнал: `companion` пишет `tap` с `cmdId`, `primary` — `applied` с тем же `cmdId`; p95 OKR-5 считается по двум журналам с `time_sync` offset; добавление аддитивное, строки/формат v1 не ломаются; OKR-7 может считать поездки с `tap` (OKR-5, OKR-7, E05-REQ-73..76, E05-REQ-80..82).
- Доступ к уведомлениям отсутствует или отозван: `primary` не создаёт MediaBridge и не шлёт медиакадры; его явное состояние и переход в настройки остаются из E04; на `companion` карточки/чипа доступа нет, экран поездки достижим; «нет активного плеера» — только по кнопке плеера на 3 с (INV-5, E04-REQ-08/10, E05-REQ-09, E05-REQ-21..23).
- OKR-7 — открытый HITL-пункт: после E05 провести 4 недели с 5–8 райдерами и посчитать долю поездок с командой с руля по локальным журналам; JVM/эмулятор его не закрывают (OKR-7, A-10, E05-REQ-80..81).
- Follow-up: медиа-уведомления (`CATEGORY_TRANSPORT`/`EXTRA_MEDIA_SESSION`) идут только в медиа-мост и не создают E04-фильтра/`notification`/`icon`/`notification_posted`/карточки/очереди; немедиа-уведомления, звонки и missed_call остаются на E04-пути; pause/play, смена метаданных и замена медиа-уведомления обновляют ту же поверхность на месте, окончательное снятие/конец сессии её скрывают (E05-REQ-83..95).
- Follow-up: полоска 56dp/328dp показывает предыдущий/play-pause/следующий (48dp) и трек с исполнителем, остаётся вне центра; каждая команда уходит без разворота, pending блокирует все три кнопки; полная карточка остаётся 3×64dp, метрики +68dp, ступень A и таймеры 8 с/600 мс прежние (E05-REQ-96..101).
- Follow-up: card↔strip, появление/исчезновение полоски, подъём метрик на 68dp, смена текста/иконки/pending и вытеснение уведомлением/звонком анимированы (E02 120/180/600 мс и короткие токены ≤240 мс), reduce motion — 0 мс; приоритеты E02, INV-18, 27% map floor и тайминги не меняются; builder обновляет `DESIGN.md`/`EXPERIENCE.md#media-player` (E05-REQ-102..108, INV-18, INV-19).
- Follow-up HITL: визуальная приёмка на двух реальных телефонах с Яндекс Музыкой и Spotify (три кнопки, pause/смена трека без чужих карточек и мигания, плавные микроанимации/reduce motion) остаётся открытой до прогона; JVM/эмулятор её не закрывают.

## Boundaries

- Non-goal: громкость, обложка и полноценный плеер с библиотекой, поиском и плейлистами (OQ-7, PRD «Никогда»).
- Non-goal: список медиасессий и любой UI выбора плеера (INV-17, OQ-8).
- Non-goal: аудиопоток, `MediaSessionCompat` и `requestAudioFocus` на `companion` (INV-3, R24).
- Non-goal: держать плеер в центре, когда его вытеснили уведомление или звонок; второй жилец центра не появляется (INV-18).
- Non-goal: полоса карты, уведомления в центральной сцене и раскладка экрана — E03/E04/E02; здесь карточка, полоска, их тайминги и команды.
- Non-goal: карточка или чип «нет доступа к уведомлениям» на `companion`; special access и его явное состояние живут только на `primary` (E04-REQ-08/10, решение 2026-12-17). ADR-008 в этой части устарел и не становится требованием E05.
- Non-goal: новые или изменённые кадры `:protocol`, новая версия схемы, `pair`/settings/cancel-кадры; `media_metadata` (0x12) и `media_command` (0x20) используются как есть в v2.1. Управление громкостью не входит (OQ-7, открытый вопрос Notes); протокол не меняется.
- Non-goal: версии, `VeloBuild.kt`, релиз, E06 и E03; они не начинаются здесь.
- Non-goal: менять E04-логику для немедиа-уведомлений, звонков/missed_call, фильтра/очереди/карточек; резкий скачок E04-карточек — только наблюдение, не переделка E04.
- Non-goal: менять приоритеты E02, одно-жильцовость INV-18, 27% map floor и тайминги 120/180/600; E02-код и артефакты не переписываются, анимации добавляются только в разрешённые точки E05-UI и раскладки E02.
- Non-goal: менять `docs/journal-format-v1.md`, скрипты, журнальные `tap`/`applied` и OKR-5/OKR-7; E05 follow-up не трогает закрытые артефакты E01/E02/E04 и `stand-checks.md`.
- Touch point: `PrimaryNotificationListener`/`PrimaryNotificationBridge`/`PrimaryNotificationPipeline` — развилка медиа/немедиа; медиа-уведомления идут только в E05 media bridge, немедиа-путь E04 сохраняется без изменений.
- Touch point: E05-owned media UI (`MediaCard`, `MediaStripContent`, `MediaStripBand`, `RideSession`, `RideScreen`) — три кнопки полоски, in-place обновления и микроанимации; полная карточка 3×64dp и полоска 56dp/328dp сохраняют геометрию.
- Touch point: UX-документы `DESIGN.md` и `EXPERIENCE.md#media-player` — builder обновляет их под новую полоску и микроанимации; этот PO-PR их не меняет.
- Touch point: `MediaSessionManager` и `MediaController` — ОС и сторонние плееры владеют сессиями и поведением уведомлений.
- Touch point: канал команд с `ack` и очередь CONTROL — владелец E01; `media_command` не повторяется при отказе очереди (ADR-004).
- Touch point: слот центральной сцены, высота полосы карты и настройки экрана — владелец E02; уведомления делят этот слот — E04. `MediaStripBand`, `RideSession.setStripVisible` и арбитр потребляются здесь, а не переписываются.
- Touch point: special access и слушатель уведомлений — владелец E04; E05 потребляет доступ и не добавляет companion-состояние доступа.
- Touch point: журнал сессии и формат v1 — владелец E01; E05 добавляет `tap`/`applied` аддитивно, без изменения существующих строк.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E05: Media remote
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-04 — Media remote (R20..R24, R28, R29, R34, R35, R36)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-3, INV-5, INV-17, INV-18, INV-19)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Media card, Media strip), Layout & Spacing
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player, #center-stage, #state-patterns, #notification-queue, #settings
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-4, AD-5, AD-8, AD-9, AD-10, AD-11, AD-14, Frame catalog v2, Операционный конверт (G7), Consistency conventions
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
- contract — protocol/SCHEMA-v2.md, sections Registry, media_metadata, media_command
- contract — docs/journal-format-v1.md, sections 2.1 Events and metrics, 3.1 Merge and OKR arithmetic
- contract — docs/notification-evidence-g6-and-okr7.md, sections OKR-7 — four-week pilot, Scripts and where they live
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md, Notes (2026-12-17)
- decision — _bmad-output/initiative-velocompanion/stand-checks.md, section 2026-12-17 — E04: итог стенда и новые наблюдения
- handoff — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s04-evidence-journal-g6-and-okr7-pilot-plan.md, sections Story coverage, Verification
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт E01 и E02: команде нужен канал с `ack`, карточке — место на экране поездки; в первый релиз эпик входит, ничего не режем (OQ-11, A-6).
- Decision: 2026-12-09 — селектор сессии — токен из активного медиа-уведомления, а не `getActiveSessions` и не «то, что играет»; список сессий отсутствует структурно (OQ-8, INV-17, ADR-008).
- Decision: 2026-12-11 — жизненный цикл карточки переписан: она живёт, пока сессия активна, пауза её не скрывает, полная форма сворачивается в полоску через 8 с и разворачивается касанием, уход только при уничтожении сессии или снятии медиа-уведомления; полная карточка и полоска делят слот с уведомлениями (`covers` расширен на R34, R35, R36 и INV-18).
- Source conflict: тонкий E05 Done when (2026-12-09) и ADR-008 §Доступ и разрешения требуют карточку деградации/«нет доступа к уведомлениям» на `companion`, а закрытые E04-REQ-08/10 и решение владельца 2026-12-17 оставляют special access и явное состояние только на `primary` и запрещают карточку/чип доступа на `companion`.
- Decision: 2026-12-18 — E05 следует позднейшему закрытому решению E04: special access и его явное состояние остаются только на `primary`; `companion` не показывает карточку/чип доступа; без доступа к слушателю `primary` не создаёт MediaBridge и не шлёт медиакадры, а райдер видит «Нет активного плеера» только по кнопке плеера на 3 с; экран поездки остаётся достижимым. Формулировка ADR-008 устарела и требует отдельной правки архитектора; в E05 она не становится UI-требованием.
- Decision: 2026-12-18 — PRD judgment gate пройден: PRD, UX-контракт, ADR-008 и сохранённые заметки эпика уже задают поведение райдера, правила, failure paths и доказательства; отдельный `prd-epic` не нужен. F-4/G7 — стендовый вопрос, а не открытая продуктовая или UX-разработка.
- Decision: 2026-12-18 — нарезка: три Refined Stories `s01 → s02 → s03`; s01 — привязка сессии, метаданные, полная карточка и команды; s02 — сворачивание, полоска, пауза и приоритет сцены; s03 — аддитивный журнал `tap`/`applied`, OKR-5, G7 и пилот OKR-7. `after`: s01 — гейты E01/E02, s02 — [1], s03 — [1,2]; `hitl=true` только у s03 (G7 и OKR-7), s01/s02 — JVM и эмулятор.
- Decision: 2026-12-18 — журнал: `tap` на `companion` и `applied` на `primary` несут `cmdId`, оба ride-scoped, без строк с `session=none`; добавление аддитивное, существующие строки и формат v1 не меняются. Билдер обновляет `docs/journal-format-v1.md`, golden-line тесты и измерение OKR-5; этот PR нарезки документ, скрипты и код не меняет.
- Decision: 2026-12-18 — OKR-5/OKR-7 ownership: s01 владеет измеряемым путём команд (`media_command`/`ack`), s03 — журналом, p95, G7 и пилотом. G7 (три плеера × четыре команды, p95 ≤ 500 мс) и четырёхнедельный пилот OKR-7 (5–8 райдеров) остаются открытыми HITL/стенд-пунктами; JVM/эмулятор их не закрывают.
- Decision: 2026-12-18 — протокол не меняется: `media_metadata` (0x12) и `media_command` (0x20) остаются как есть в v2.1; новых типов, изменений длины/раскладки, `:protocol`, версий и `VeloBuild.kt` нет. `getActiveSessions` разрешён только в `primary/media/SessionBinder.kt` как резолвер того же пакета и никогда не попадает в UI/список.
- Open question: F-4 — поведение `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ (стенд, не блокирует нарезку); снимается гейтом G7 на трёх плеерах в s03.
- Open question: OKR-7 — пилот 4 недели / 5–8 райдеров остаётся открытым HITL-пунктом после E05; `tap` теперь появится в s03, но пилот не закрывается JVM/эмулятором; владелец — s03.
- Assumption: риск high: совместимость сторонних плееров — одна из двух зон, в которых PRD меньше всего уверен; проверка сверх критериев s01 — при двух установленных плеерах и одном активном медиа-уведомлении `primary` управляет только пакетом этого уведомления, а `companion` не показывает список.
- Decision: 2026-12-18 — проверка на двух телефонах: установленные релизные 0.6.1 (versionCode 18) из Obtainium не содержали кода E05 (`PrimaryMediaBridge`/`MediaCard`/`onMediaTap` отсутствуют в dex), поэтому Яндекс Музыка и Spotify не работали; это не связано с почтой/сообщениями. После установки актуальных main debug-сборок (0.6.1/18, с E05), повторной выдачи special access и перезапуска Bluetooth связка и сессия поднялись: карточка/полоска и команды работают для Яндекс Музыки и Spotify, в журналах есть пары `tap`/`applied`; реальная выборка OKR-5 — 12 пар, p95 = 79 мс; `dumpsys audio` на `companion` без аудиофокуса, `:companion:dependencies` без `androidx.media`; G7 остаётся открытым (проверены 2 из 3 плееров, формального прогона 3×4 не было).
- Decision: 2026-12-18 — пилот OKR-7 (5–8 райдеров, 4 недели) отложен владельцем как минимум до весны 2027; остаётся открытым HITL-пунктом, не закрыт и не пройден.
- Decision: 2026-12-18 — спор по E05-REQ-64 принят владельцем «как есть»: полная карточка уступает уведомлению через неизменённый E02-арбитр за 180 мс (звонок 120 мс), полоска скрывается сразу; E02 и требование не меняются.
- Decision: 2026-12-18 — формальное закрытие эпика/историй не запрашивалось; статусы остаются in-review, релиз и версии в объём не входят.
- Decision: 2026-12-18 — живая обратная связь владельца после проверки на телефонах оформилась в follow-up-историю `e05-s04-media-widget-followups` с требованиями `E05-REQ-83..108`: медиа-уведомления плеера не попадают в E04-зону, медиа-поверхность обновляется на месте (pause/play, смена трека), полоска получает три транспортные кнопки (назад, play/pause, вперёд), а смена форм и контента идёт через микроанимации с reduce-motion. Старые s01–s03 остаются `in-review`; код, релиз и версии в этот PO-PR не входят.
- Decision: 2026-12-18 — `E05-REQ-96` заменяет одно-кнопочную часть `E05-REQ-55` (play/pause) на три транспортные кнопки; часть про трек/исполнителя и полная карточка 3×64dp сохраняются. Старые story/plan s02 остаются историческим in-review-бейзлайном и не переписываются; текущее поведение полоски принадлежит s04.
- Decision: 2026-12-18 — медиа-уведомление классифицируется по `CATEGORY_TRANSPORT` или `EXTRA_MEDIA_SESSION`, идёт только в E05 media bridge и не входит в E04-фильтр, `notification`/`icon`-кадры, `notification_posted` и очередь; немедиа-уведомления (в том числе от музыкальных приложений), звонки и `missed_call` остаются на E04-пути. Замена медиа-уведомления при смене трека не считается окончательным снятием; только финальное снятие или конец сессии скрывает поверхность.
- Decision: 2026-12-18 — микроанимации используют существующие токены E02 120/180/600 мс и короткие токены ≤240 мс, reduce motion — 0 мс; новые токены при необходимости добавляются в оба зеркальных файла токенов (copy parity). Приоритеты E02, INV-18, 27% map floor и тайминги не меняются; builder обновляет `DESIGN.md`/`EXPERIENCE.md#media-player`, а PO-артефакты E02/E04 не переписываются.
- Open question: громкость — в живой обратной связи 2026-12-18 владелец попросил управление громкостью «в идеале». В E05 это не входит (OQ-7): нужно отдельное подтверждение владельца и протокольное решение по новым командам/кадрам; протокол не менять до решения.
- Open question: HITL — приёмка follow-up на двух реальных телефонах с Яндекс Музыкой и Spotify (три кнопки на полоске, pause/смена трека без чужих карточек и мигания, плавные микроанимации/reduce motion) ещё не проведена; JVM/эмулятор её не закрывают; владелец — s04.
- Decision: 2026-12-25 — владелец распорядился закрыть оставшиеся истории E05 и эпик: s01–s04 и bug 5.5 переведены в `done`. Открытые HITL-пункты приняты как зафиксированные, не как пройденные: G7/F-4 (три плеера × 4 команды формально не прогонялись; функционально проверены Яндекс Музыка и Spotify, реальная выборка OKR-5 12 пар, p95 79 мс), пилот OKR-7 отложен минимум до весны 2027, громкость не входит (OQ-7). Живая проверка s04 на двух телефонах 2026-12-24/25: три кнопки на полоске, обновление на месте, отсутствие лишней E04-карточки для медиа; микроанимации подтверждены эмулятором (видео) и JVM, покадрово на телефоне не измерялись. Релиз 0.7.1 уже выпущен; этот PR только закрывает тикеты.
