---
tracker_id: ""
id: 4
type: story
title: "Media widget follow-ups: three strip controls, no notification echo, smooth updates"
parent: "epic-e05-media-remote"
covers: ["E05-REQ-83", "E05-REQ-84", "E05-REQ-85", "E05-REQ-86", "E05-REQ-87", "E05-REQ-88", "E05-REQ-89", "E05-REQ-90", "E05-REQ-91", "E05-REQ-92", "E05-REQ-93", "E05-REQ-94", "E05-REQ-95", "E05-REQ-96", "E05-REQ-97", "E05-REQ-98", "E05-REQ-99", "E05-REQ-100", "E05-REQ-101", "E05-REQ-102", "E05-REQ-103", "E05-REQ-104", "E05-REQ-105", "E05-REQ-106", "E05-REQ-107", "E05-REQ-108"]
okrs: []
invariants: ["INV-3", "INV-5", "INV-17", "INV-18", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "protocol/SCHEMA-v2.md", "docs/journal-format-v1.md", "AGENTS.md"]
after: [1, 2, 3]
refined: true
hitl: true
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E05-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator) + device/HITL. -->

# Media widget follow-ups: three strip controls, no notification echo, smooth updates

## Description

The media widget stops echoing the player's own notification into the E04 zone, updates title, artist, player and icon in place, and the 56dp strip gains previous, play/pause and next buttons with animated transitions. A person checks the three-button strip, in-place updates, no extra cards and reduced-motion behavior on two real phones with two players; this acceptance stays open HITL.

## Requirements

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

## Invariants & Boundaries

- Binding invariants: `INV-3` (no audio across devices), `INV-5` (explicit denied state; ride screen reachable), `INV-17` (no player picker), `INV-18` (one stage item), `INV-19` (map floor).
- Must not change: `:protocol` v2.1 frames, `media_metadata`/`media_command` semantics, versions, `VeloBuild.kt` or the release; no new command or frame type.
- Must not change: E04 behavior for non-media notifications, calls, missed calls, filter, queue and cards; E01/E02/E04 artifacts, story/plan files and `stand-checks.md` stay untouched. If a sharp E04-card transition is observed, record it as an observation only; do not rework E04.
- Must not change: E02 stage priority ladder, one-resident rule INV-18, 27% map floor and the 120/180/600 ms timings; E02 code and artifacts are not rewritten. Allowed change points are E05-owned media UI plus the E02 layout points needed for the strip/metrics animations.
- Must not change: full-card geometry (3×64dp transport buttons, 12dp gaps), strip geometry (56dp height, 328dp width, 12dp above the map, not a center resident), metrics +68dp lift, stage A with strip, 8 s collapse/tap-expand timers and pending/ack timeout 1.5 s.
- Must not change: journal `tap`/`applied`, OKR-5/OKR-7 behavior or `docs/journal-format-v1.md`/scripts; this story only prevents media notifications from writing E04 `notification_posted`.
- Must not change: no new audio stack, `androidx.media`, `MediaController` or audio focus on the companion; no session list or player picker.
- Boundary: media notifications are `CATEGORY_TRANSPORT` or carry `EXTRA_MEDIA_SESSION`; non-media notifications from music apps stay on the E04 path (E05-REQ-83, 89).
- Boundary: a replacement media notification during track change keeps the active surface; only the final notification removal or session end hides it (E05-REQ-93..95).
- Boundary: micro-animations use the existing E02 120/180/600 ms tokens where applicable and short tokens no longer than 240 ms; reduce motion is 0 ms. New timing tokens, if needed, are added to both mirrored token copies (copy parity).
- Boundary: the builder updates `DESIGN.md` (Media strip/components) and `EXPERIENCE.md#media-player` for three strip controls, in-place updates and micro-animations; those UX documents are not edited by the PO slicing PR.
- Non-goal: volume control, album art, library/search/playlists or new commands (volume is an open question in the epic Notes, OQ-7; protocol unchanged).

## Verification

Level: **both (jvm + emulator) + device (HITL)**. JVM proves routing, exclusions, in-place state and animation decisions; the emulator shows the three-button strip, no extra card and the transitions; a person accepts the visual/real-phone behavior on two phones with two players, which stays open until run.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E05-REQ-83..90 | A media notification (`CATEGORY_TRANSPORT`/`EXTRA_MEDIA_SESSION`), a non-media message from a music app, a normal message, a call and a missed call; filter all/calls-only | Media goes only to the media bridge: no E04 `notification`/`icon` frame, no `notification_posted`, no filter/`filtered`, no E04 card/queue on companion; non-media, calls and missed calls keep the E04 path unchanged | JVM listener/pipeline/feed tests, source scan; emulator screenshots/dumps |
| E05-REQ-91..95 | Pause/play and title/artist/player updates; a player replaces its media notification during track change; final session end/removal | Same surface updates title, artist, player and icon in place; form and visibility stay; no `state = none` for a replacement; no extra card; final end/removal hides the surface | JVM fake-clock/state tests, replacement/removal races; emulator screenshots/video |
| E05-REQ-96..101 | Strip shown after the 8 s collapse; taps on previous, play/pause and next; one command awaiting ack; full card shown | Strip is 56dp/328dp outside center, shows track/artist and three 48dp transport buttons; each tap sends the command without expanding; all three strip buttons block while pending; full card stays 3×64dp; strip timers/metrics/stage A unchanged | JVM geometry/model and command tests; emulator UI dump/screenshots/video |
| E05-REQ-102..108 | Card↔strip collapse/expand; strip appears/disappears; a text/icon/pending change; notification/call preemption; reduce motion on | Transitions animate in place and finish within 240 ms, metrics lift 68dp, preemption uses E02 120/180/600 timers; reduce motion applies zero-duration transitions; E02 priorities, INV-18 and 27% floor unchanged | JVM animation-state/reduce-motion tests; emulator recording/screenshots; real-phone HITL |

Verify: JVM proves the media notification classification/routing, the absence of E04 frames/`notification_posted`/filter for media, in-place metadata and replacement updates, the three strip buttons and pending block, and the animation/reduce-motion state rules; the emulator shows the 56dp/328dp strip with three 48dp controls, no extra E04 card on pause/track change and smooth transitions; a person verifies two players on two real phones, which remains open HITL until performed.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md, sections Requirements, Story Coverage Matrix, Boundaries, Notes
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Requirements INIT-04 (R20, R21, R28, R34..R36), Invariants, Epic map E05
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Media card, Media strip), Layout & Spacing
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player, #center-stage, #state-patterns, #notification-queue
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-8, AD-9, AD-11, AD-14, Consistency conventions
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- contract — protocol/SCHEMA-v2.md, sections Registry, media_metadata, media_command
- contract — docs/journal-format-v1.md, section 2.1 Events and metrics
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md, Notes (2026-12-18 owner feedback and E05-REQ-55 supersession)
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-18 — owner feedback after the live phone check drives this follow-up: three transport buttons on the strip, media notifications out of the E04 notification zone, in-place media updates and micro-animations (E05-REQ-83..108). Existing s01–s03 stories and plans stay in-review and are not rewritten; statuses are not changed.
- Decision: 2026-12-18 — E05-REQ-96 supersedes the single play/pause button clause of E05-REQ-55; the track/artist part of E05-REQ-55 and the full card's 3×64dp controls stay. The old s02 story/plan remain the historical in-review baseline; S4 owns the current strip content.
- Decision: 2026-12-18 — media notifications are identified by `CATEGORY_TRANSPORT` or `EXTRA_MEDIA_SESSION`, routed only to the E05 media bridge and excluded from the E04 filter, frames, `notification_posted` and queue; non-media notifications (including non-media notifications from music apps), calls and missed calls keep E04 behavior. A replacement media notification during track change is not the final removal; only final removal or session end hides the surface.
- Decision: 2026-12-18 — micro-animations use existing E02 120/180/600 ms tokens where applicable and short tokens no longer than 240 ms; reduce motion is zero-duration. New timing tokens, if needed, are mirrored in both app copies; E02 priorities, INV-18, the 27% map floor and existing timers are unchanged. The builder updates `DESIGN.md` and `EXPERIENCE.md#media-player` for the new strip/motion behavior.
- Open question: HITL acceptance of the follow-up on two real phones with Yandex Music and Spotify (three strip buttons, pause/track change without extra cards or flicker, smooth micro-animations and reduce motion) has not been run; JVM/emulator do not close it. This is a visual acceptance item for the owner/tester.
- Assumption: a media notification with neither `CATEGORY_TRANSPORT` nor `EXTRA_MEDIA_SESSION` is a non-media notification even if its app is a music player; it remains on the E04 path. This follows E05-REQ-83, 89 and the owner's non-media exception.
- High-risk check beyond criteria: on a real phone under filter «Все приложения», send a normal message from a music app and a real call while media is playing; confirm both still appear as E04 cards while the player's own media notification does not, and that pause/next on the strip leaves no extra card.
