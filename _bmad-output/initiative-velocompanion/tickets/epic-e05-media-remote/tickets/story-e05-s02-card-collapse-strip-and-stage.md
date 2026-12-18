---
tracker_id: ""
id: 2
type: story
title: "Card collapses to the strip and yields the stage"
parent: "epic-e05-media-remote"
covers: ["E05-REQ-50", "E05-REQ-51", "E05-REQ-52", "E05-REQ-53", "E05-REQ-54", "E05-REQ-55", "E05-REQ-56", "E05-REQ-57", "E05-REQ-58", "E05-REQ-59", "E05-REQ-60", "E05-REQ-61", "E05-REQ-62", "E05-REQ-63", "E05-REQ-64", "E05-REQ-65", "E05-REQ-66", "E05-REQ-67", "E05-REQ-68", "E05-REQ-69", "E05-REQ-70", "E05-REQ-71", "E05-REQ-72"]
okrs: []
invariants: ["INV-18", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "protocol/SCHEMA-v2.md", "AGENTS.md"]
after: [1]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E05-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator). -->

# Card collapses to the strip and yields the stage

## Description

The full card collapses to a separate 56dp strip after 8 seconds, expands on a tap, keeps its form on pause, yields the center stage to calls and notifications, and returns after 600ms in the previous form. The media surface stays visible while the session is active and leaves only when the session ends or the media notification is removed.

## Requirements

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

## Invariants & Boundaries

- Binding invariants: `INV-18` (one stage item), `INV-19` (map floor).
- Must not change: E02's central-stage arbiter, its resident priorities and its 120/180/600 ms transitions; the strip is not a center-stage resident (INV-18).
- Must not change: E04's notification queue, call and missed-call cards and their preemption; media hides through the stage priority, not through a second surface.
- Must not change: E02's map band height, puck zone and attribution; the card and strip respect the 27% map-floor rule (INV-19).
- Must not change: `:protocol` v2.1 frames, versions, `VeloBuild.kt`, the release, E01/E02/E04 artifacts or the journal (s03 adds `tap`/`applied`).
- Must not change: no audio stack, `MediaController`, audio focus or audio stream enters the companion (INV-3, R24).
- Boundary: the 8-second card timer starts at full opacity and any tap on the card resets it; the strip tap and the strip play/pause button are separate targets.
- Boundary: the strip shows track, artist and play/pause; next and previous require the full card.
- Boundary: the player button never changes the playback session; it only changes the media form.

## Verification

Level: **both (jvm + emulator)**. JVM proves the timers, strip visibility and restore rules on fake clocks; the emulator shows the strip geometry, speed stage and restored forms.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E05-REQ-50..53 | Full card reaches full opacity; 8 s pass without a tap; rider taps the card; rider taps the strip | Card collapses to the strip at 8 s; any card tap restarts 8 s; a strip tap expands the full card for 8 s | JVM fake-clock tests; emulator card and strip |
| E05-REQ-54..61 | Strip play/pause tap; strip over the map with metrics; full card shown | Strip sends the command without expanding; 56dp band, 328dp wide, 12dp above the map, never over the puck or attribution; metrics remain and speed is stage A; full card hides the strip | JVM state tests; emulator screenshots and geometry |
| E05-REQ-62..69 | Session pauses; a notification or call arrives and hides; last higher card hides; session ends or the media notification is removed | Pause keeps size and visibility and changes only the icon; both forms hide within 120 ms; primary does not pause; the surface returns after 600 ms in its previous form; a restored full card restarts 8 s; end/removal hides the strip and only that removes the surface | JVM fake-clock and stage tests; emulator transitions |
| E05-REQ-70..72 | Player button tapped while the full card is visible, while the strip is visible, and during playback | Full card collapses to the strip; strip expands to the full card for 8 s; playback state is unchanged | JVM state tests; emulator button |

Verify: JVM tests the 8 s collapse, tap reset and expand, strip visibility with metrics and stage A, pause keeping the form, notification/call hide and 600 ms restore, session-end removal and the player-button toggle; the emulator shows the 56dp strip above the map and the restored form.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md, sections Requirements, Invariants, Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Requirements INIT-04 (R34..R36), Invariants, Epic map E05
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Media card, Media strip), Layout & Spacing
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player, #center-stage, #state-patterns, #notification-queue
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-8, AD-9, AD-14, Consistency conventions
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md, sections Decision (Видимость и форма), Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, section Decision (Одна сцена, один жилец)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- contract — protocol/SCHEMA-v2.md, section media_metadata
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-18 — the strip is a separate `media-strip` band, not a center-stage resident; it lives with metrics, hides under the full card and returns after 600 ms in its previous form (INV-18, ADR-008).
- Decision: 2026-12-18 — pause changes only the play/pause icon; visibility is driven by session activity, not playback (R34, ADR-008).
- Decision: 2026-12-18 — the full card's 8 s timer starts at full opacity, any tap on the card resets it, a strip tap or the strip play/pause button has its own target, and a restored full card gets a fresh 8 s.
- Assumption: the 120 ms hide and 600 ms restore use E02's existing stage transition tokens; s02 plugs the strip into the existing `setStripVisible` and resident seams without a second timer system.
- Assumption: the player button is the existing status-rail target from E02/UX; s02 makes it change the media form only.
