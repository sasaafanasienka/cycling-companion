---
tracker_id: ""
id: 1
type: story
title: "Media remote controls the active session"
parent: "epic-e05-media-remote"
covers: ["E05-REQ-01", "E05-REQ-02", "E05-REQ-03", "E05-REQ-04", "E05-REQ-05", "E05-REQ-06", "E05-REQ-07", "E05-REQ-08", "E05-REQ-09", "E05-REQ-10", "E05-REQ-11", "E05-REQ-12", "E05-REQ-13", "E05-REQ-14", "E05-REQ-15", "E05-REQ-16", "E05-REQ-17", "E05-REQ-18", "E05-REQ-19", "E05-REQ-20", "E05-REQ-21", "E05-REQ-22", "E05-REQ-23", "E05-REQ-24", "E05-REQ-25", "E05-REQ-26", "E05-REQ-27", "E05-REQ-28", "E05-REQ-29", "E05-REQ-30", "E05-REQ-31", "E05-REQ-32", "E05-REQ-33", "E05-REQ-34", "E05-REQ-35", "E05-REQ-36", "E05-REQ-37", "E05-REQ-38", "E05-REQ-39", "E05-REQ-40", "E05-REQ-41", "E05-REQ-42", "E05-REQ-43", "E05-REQ-44", "E05-REQ-45", "E05-REQ-46", "E05-REQ-47", "E05-REQ-48", "E05-REQ-49"]
okrs: ["OKR-5"]
invariants: ["INV-3", "INV-5", "INV-17", "INV-18", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "protocol/SCHEMA-v2.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "AGENTS.md"]
after: ["epic-e01-link-and-session", "epic-e02-ride-screen"]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E05-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator); G7 is carried by s03. -->

# Media remote controls the active session

## Description

The rider controls the active media session from the handlebar card: the primary binds its media notification, sends metadata and applies four transport commands with an acknowledgement. The companion keeps the card in the center stage with metadata, unknown-track and no-player states, and holds no audio.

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

## Invariants & Boundaries

- Binding invariants: `INV-3` (no audio across devices), `INV-5` (explicit denied state; ride screen reachable), `INV-17` (no player picker), `INV-18` (one stage item), `INV-19` (map floor).
- Must not change: `:protocol` v2.1 types, layouts and major; no new frame type, no version bump (AD-5, ADR-008).
- Must not change: `getActiveSessions` is called only in `primary/media/SessionBinder.kt` as the same-package resolver; its results never enter a frame, UI or session list (INV-17, ADR-008).
- Must not change: the companion adds no `androidx.media`, `MediaController`, audio focus or audio stream (INV-3, R24).
- Must not change: special access and its explicit denied state stay primary-only; the companion shows no access card or chip (E04-REQ-08/10, decision 2026-12-17).
- Must not change: E01's command channel and CONTROL queue and E02's center-stage slot, priority ladder and map band are consumed, not rewritten.
- Must not change: E01/E02/E04 artifacts, `docs/journal-format-v1.md`, versions, `VeloBuild.kt` or the release; the journal work is s03.
- Boundary: volume, cover art, a library, search and playlists are out of scope (OQ-7).
- Boundary: the story ships the full card and session-end hide; s02 adds collapse, strip, timers and restore.

## Verification

Level: **both (jvm + emulator)**. G7 and the three-player stand run belong to s03; JVM and emulator prove the binding, metadata, commands, ack states and the card stage rules.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E05-REQ-01..08 | A media notification from one package, a second media app installed, metadata and state changes, then notification removal | One controller for the notification's package; token from `EXTRA_MEDIA_SESSION`; same-package resolver only when the token is absent; metadata sent on change and live link; `state = none` on session end; no list in UI or frames | JVM fake `MediaSessionManager` / listener; source scan of `getActiveSessions` |
| E05-REQ-09 | Listener access missing; then access revoked mid-session | Primary creates no media bridge and sends no metadata; its explicit denied state stays from E04; companion has no access card/chip and keeps the ride screen reachable | JVM + emulator; E04 s01 access path |
| E05-REQ-10..17 | Short and oversized player/title/artist; one truncated field; playback playing and paused | Frame obeys 48/48/32-byte limits and 136-byte maximum; `TRUNCATED` adds the ellipsis; companion shows title, artist and player name | JVM encode/decode and truncation tests; emulator card |
| E05-REQ-18..24 | Empty title with an active session; no session; player button tapped without a session | "Неизвестный трек" with active buttons; no-active-player card only after the tap, for 3 s, with disabled transport buttons; player button visible in the rail | JVM state tests; emulator card and rail |
| E05-REQ-25..40 | Each of the four taps; an ack; no ack for 1.5 s; non-ok ack; a rejected queue entry; companion dependency and API scan | One `media_command` with the protocol value and `commandId`; primary applies and acks; button blocks while pending and unblocks on ack or 1.5 s without resend; non-ok unblocks; no queue retry; four commands only; no audio stack, focus or stream | JVM loopback/fake transport and dependency/API scan; emulator button states |
| E05-REQ-41..49 | Full card over the map; notification or call arrives; session ends | Card at priority 700, at most 27% overlap, puck and attribution visible, 328×196dp with three 64dp buttons and 12dp gaps; call/notification preempts it; `state = none` hides it | Emulator screenshots and overlap measurement; JVM stage tests |

Verify: JVM proves the notification-bound controller, package match, metadata fields and limits, truncation, unknown-track and no-player states, four commands, ack blocking and the 1.5 s timeout, and the no-list/no-audio checks; the emulator shows the full card, transport states and the 27% clamp.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md, sections Requirements, Invariants, Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Requirements INIT-04 (R20..R24, R28, R29), Invariants, Epic map E05
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Media card), Layout & Spacing
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player, #center-stage, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-4, AD-5, AD-8, AD-9, AD-10, AD-11, AD-14, Frame catalog v2
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md; ADR-005; ADR-009; ADR-010; ADR-011; ADR-014
- contract — protocol/SCHEMA-v2.md, sections Registry, media_metadata, media_command
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s01-notification-access-and-filter.md, Notes (2026-12-17)
- evidence — _bmad-output/initiative-velocompanion/stand-checks.md, section 2026-12-17 — E04: итог стенда и новые наблюдения
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-18 — special access and its explicit denied state remain primary-only; the companion adds no access card or chip (E04-REQ-08/10). Without listener access the primary creates no media bridge, no media frames arrive, and "Нет активного плеера" appears only by the player button for 3 s; the ride screen stays reachable (INV-5).
- Decision: 2026-12-18 — the binding uses the notification token and the same-package resolver only in `primary/media/SessionBinder.kt`; no session list or player picker enters the UI, frames or settings (INV-17, R28, ADR-008).
- Decision: 2026-12-18 — the story ships the full card and hides it on `state = none`; s02 adds the strip, the 8 s collapse, pause and notification/call restore, so no timer behavior is required here.
- Assumption: the metadata card uses only `media_metadata` fields; the card form is companion-local state and needs no new frame (ADR-008).
- High-risk check beyond criteria: with two media apps installed and only one active media notification, confirm the primary controls only the notification's package and the companion shows no list (F-4).
