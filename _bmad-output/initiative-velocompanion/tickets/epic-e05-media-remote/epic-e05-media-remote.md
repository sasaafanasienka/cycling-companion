---
tracker_id: ""
type: epic
title: "Media remote"
parent: "initiative-velocompanion"
covers: ["E05", "CAP-6", "INIT-04", "R34", "R35", "R36"]
okrs: ["OKR-5", "OKR-7"]
invariants: ["INV-3", "INV-5", "INV-17", "INV-18"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e01-link-and-session", "epic-e02-ride-screen"]
refined: false
risk: high
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E05 — Media remote

## Description

Пульт на руле: play, pause, следующий и предыдущий трек той сессии, которой принадлежит активное медиа-уведомление на `primary`, плюс название, исполнитель и имя плеера. Карточка живёт, пока медиасессия активна: пауза её не скрывает, полная форма сворачивается в полоску 56dp через 8 с без касаний, касание полоски разворачивает её ещё на 8 с, а уходит плеер только когда сессию уничтожили или сняли медиа-уведомление. Полная карточка и полоска делят один слот центральной сцены с уведомлениями: пришло уведомление или звонок — плеер скрывается целиком, после очереди возвращается в прежнем размере. На `companion` нет ни аудиопотока, ни аудиофокуса, ни списка сессий. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md), AD-8 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md) и на [EXPERIENCE.md#media-player](../../ux-system-companion-screen/EXPERIENCE.md#media-player).

## Outcome

Райдер в наушниках ставит паузу и переключает трек, не доставая телефон: p95 от нажатия до применения — не выше 500 мс (OKR-5), звук остаётся на `primary` (INV-3), а пульт не превращается в плеер.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-5 | p95 задержка от нажатия кнопки до применения команды на `primary`, мс | нет продукта | 500 | 300 | 150 | журнал сессии: метка нажатия и метка применения | не нарезаны (тонкий эпик) |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10) | не нарезаны (тонкий эпик) |

## Invariants

- **INV-3 — No audio across devices:** The system shall not transfer audio between the primary and the companion.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-17 — No player picker:** The companion shall not offer a list of media sessions.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R20 (play, pause, next, previous применяются на `primary`), R21 (название, исполнитель и имя плеера, пока сессия активна), R22 (нет метаданных — кнопки и подпись «неизвестный трек»), R23 (карточка в той же центральной сцене с налезанием на карту не больше 27%), R24 (на `companion` нет аудиопотока и аудиофокуса), R28 (управляется сессия активного медиа-уведомления), R29 (нет сессии — состояние «нет активного плеера»), R34 (карточка видна, пока сессия активна), R35 (полная карточка сворачивается в полоску через 8 с), R36 (касание полоски разворачивает полную карточку).

Решения и ограничения, на которые эпик опирается: решение владельца 2026-12-11 (пауза не скрывает плеер, уход только по уничтожению сессии или снятию медиа-уведомления, полная карточка 8 с → полоска, полоска и карточка делят один слот с уведомлениями, INV-18); OQ-7 (громкость и обложка — второй этап, пульт остаётся четыре команды), OQ-8 и INV-17 (выбора плеера нет вообще: сессия определяется активным медиа-уведомлением), C-3 и AGENTS.md (без special access к уведомлениям токена сессии не будет), AD-8 (единственный открытый `MediaController`, `getActiveSessions` только как резолвер пакета).

## Done when

- G7: три популярных плеера × четыре команды, p95 ≤ 500 мс по журналу; `dumpsys audio` на `companion` не показывает ни одного запроса аудиофокуса.
- `gradlew.bat :companion:dependencies` не содержит `androidx.media`; в `:companion` нет `MediaController` и `requestAudioFocus` (INV-3, R24).
- Карточка видна всё время, пока сессия активна; пауза не меняет ни размер, ни видимость, только иконку (R34).
- Полная карточка сворачивается в полоску через 8 с без касаний, касание полоски разворачивает её ещё на 8 с, касание карточки сбрасывает отсчёт (R35, R36).
- Плеер уходит только при уничтожении сессии или снятии медиа-уведомления; уведомление или звонок скрывают обе формы, после очереди плеер возвращается в прежнем размере (R34, INV-18, ADR-008).
- Плеер без метаданных: карточка показывает подпись «неизвестный трек», кнопки работают (R22); без сессии вовсе — «нет активного плеера» по кнопке плеера на 3 с (R29).
- Ни одного списка сессий и выбора плеера в UI: проверка экрана и grep по `getActiveSessions` — вызов только в `primary/media/SessionBinder.kt` (INV-17, R28).
- Доступ к уведомлениям отозван: карточка деградации с переходом в настройки, экран поездки жив (INV-5).

## Boundaries

- Non-goal: громкость, обложка и полноценный плеер с библиотекой, поиском и плейлистами (OQ-7, PRD «Никогда»).
- Non-goal: список медиасессий и любой UI выбора плеера (INV-17, OQ-8).
- Non-goal: аудиопоток, `MediaSessionCompat` и `requestAudioFocus` на `companion` (INV-3, R24).
- Non-goal: держать плеер в центре, когда его вытеснили уведомление или звонок; второй жилец центра не появляется (INV-18).
- Non-goal: полоса карты, уведомления в центральной сцене и раскладка экрана — E03/E04/E02; здесь карточка, полоска, их тайминги и команды.
- Touch point: `MediaSessionManager` и `MediaController` — ОС и сторонние плееры владеют сессиями и поведением уведомлений.
- Touch point: канал команд с `ack` и очередь CONTROL — владелец E01.
- Touch point: слот центральной сцены, высота полосы карты и настройки экрана — владелец E02; уведомления делят этот слот — E04.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E05: Media remote
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-04 — Media remote (R20..R24, R28, R29, R34, R35, R36)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-17, INV-18)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Media card, Media strip), Layout & Spacing
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player, #center-stage, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-8, AD-4 (Frame catalog: `media_command`, `media_metadata`, `ack`), Операционный конверт (G7)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт E01 и E02: команде нужен канал с `ack`, карточке — место на экране поездки; в первый релиз эпик входит, ничего не режем (OQ-11, A-6).
- Decision: 2026-12-09 — селектор сессии — токен из активного медиа-уведомления, а не `getActiveSessions` и не «то, что играет»; список сессий отсутствует структурно (OQ-8, INV-17, ADR-008).
- Decision: 2026-12-11 — жизненный цикл карточки переписан: она живёт, пока сессия активна, пауза её не скрывает, полная форма сворачивается в полоску через 8 с и разворачивается касанием, уход только при уничтожении сессии или снятии медиа-уведомления; полная карточка и полоска делят слот с уведомлениями (`covers` расширен на R34, R35, R36 и INV-18).
- Open question: поведение `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ (F-4); снимается гейтом G7 на трёх плеерах, владелец — истории эпика.
- Assumption: риск high: совместимость сторонних плееров — одна из двух зон, в которых PRD меньше всего уверен.
