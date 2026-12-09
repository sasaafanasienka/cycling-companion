---
tracker_id: ""
type: epic
title: "Media remote"
parent: "initiative-velocompanion"
covers: ["E05", "CAP-6", "INIT-04"]
okrs: ["OKR-5", "OKR-7"]
invariants: ["INV-3", "INV-5", "INV-17"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/"]
after: ["epic-e01-link-and-session", "epic-e02-ride-screen"]
refined: false
risk: high
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E05 — Media remote

## Description

Пульт на руле: play, pause, следующий и предыдущий трек той сессии, которой принадлежит активное медиа-уведомление на `primary`, плюс название, исполнитель и имя плеера на одной карточке. Когда эпик сделан, команда с руля применяется за время по OKR-5, карточка показывает трек даже без метаданных, при отсутствии сессии видно «нет активного плеера», а на `companion` нет ни аудиопотока, ни аудиофокуса, ни списка сессий. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-8 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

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

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R20 (play, pause, next, previous применяются на `primary`), R21 (название, исполнитель и имя плеера, пока сессия активна), R22 (нет метаданных — кнопки и подпись «неизвестный трек»), R23 (карточка вне области карты), R24 (на `companion` нет аудиопотока и аудиофокуса), R28 (управляется сессия активного медиа-уведомления), R29 (нет сессии — состояние «нет активного плеера»).

Решения и ограничения, на которые эпик опирается: OQ-7 (громкость и обложка — второй этап, пульт остаётся четыре команды), OQ-8 и INV-17 (выбора плеера нет вообще: сессия определяется активным медиа-уведомлением), C-3 и AGENTS.md (без special access к уведомлениям токена сессии не будет), AD-8 (единственный открытый `MediaController`, `getActiveSessions` только как резолвер пакета).

## Done when

- G7: три популярных плеера × четыре команды, p95 ≤ 500 мс по журналу; `dumpsys audio` на `companion` не показывает ни одного запроса аудиофокуса.
- `gradlew.bat :companion:dependencies` не содержит `androidx.media`; в `:companion` нет `MediaController` и `requestAudioFocus` (INV-3, R24).
- После паузы в плеере карточка уходит в «нет активного плеера», кнопки неактивны (R29).
- Плеер без метаданных: карточка показывает подпись «неизвестный трек», кнопки работают (R22).
- Ни одного списка сессий и выбора плеера в UI: проверка экрана и grep по `getActiveSessions` — вызов только в `primary/media/SessionBinder.kt` (INV-17, R28).
- Доступ к уведомлениям отозван: карточка деградации с переходом в настройки, экран поездки жив (INV-5).

## Boundaries

- Non-goal: громкость, обложка и полноценный плеер с библиотекой, поиском и плейлистами (OQ-7, PRD «Никогда»).
- Non-goal: список медиасессий и любой UI выбора плеера (INV-17, OQ-8).
- Non-goal: аудиопоток, `MediaSessionCompat` и `requestAudioFocus` на `companion` (INV-3, R24).
- Non-goal: карта и зона уведомлений; карточка только занимает своё место на экране поездки.
- Touch point: `MediaSessionManager` и `MediaController` — ОС и сторонние плееры владеют сессиями и поведением уведомлений.
- Touch point: канал команд с `ack` и очередь CONTROL — владелец E01.
- Touch point: место под карточку на экране — владелец E02.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E05: Media remote
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-04 — Media remote
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-8, AD-4 (Frame catalog: `media_command`, `media_metadata`, `ack`), Операционный конверт (G7)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт E01 и E02: команде нужен канал с `ack`, карточке — место на экране поездки; в первый релиз эпик входит, ничего не режем (OQ-11, A-6).
- Decision: 2026-12-09 — селектор сессии — токен из активного медиа-уведомления, а не `getActiveSessions` и не «то, что играет»; список сессий отсутствует структурно (OQ-8, INV-17, ADR-008).
- Open question: поведение `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ (F-4); снимается гейтом G7 на трёх плеерах, владелец — истории эпика.
- Assumption: риск high: совместимость сторонних плееров — одна из двух зон, в которых PRD меньше всего уверен.
