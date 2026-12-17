---
tracker_id: ""
id: 2
type: story
title: "A notification arrives: frames, icons, card and queue"
parent: "epic-e04-notification-zone"
covers: ["E04-REQ-45", "E04-REQ-46", "E04-REQ-47", "E04-REQ-48", "E04-REQ-49", "E04-REQ-50", "E04-REQ-51", "E04-REQ-52", "E04-REQ-53", "E04-REQ-54", "E04-REQ-55", "E04-REQ-56", "E04-REQ-57", "E04-REQ-58", "E04-REQ-59", "E04-REQ-60", "E04-REQ-61", "E04-REQ-62", "E04-REQ-63", "E04-REQ-64", "E04-REQ-65", "E04-REQ-66", "E04-REQ-67", "E04-REQ-68", "E04-REQ-69", "E04-REQ-70", "E04-REQ-71", "E04-REQ-72", "E04-REQ-73", "E04-REQ-74", "E04-REQ-75", "E04-REQ-76", "E04-REQ-77", "E04-REQ-78", "E04-REQ-79", "E04-REQ-80", "E04-REQ-81", "E04-REQ-82", "E04-REQ-83", "E04-REQ-84", "E04-REQ-85", "E04-REQ-86", "E04-REQ-87", "E04-REQ-88", "E04-REQ-89", "E04-REQ-90", "E04-REQ-91", "E04-REQ-92", "E04-REQ-93"]
okrs: ["OKR-6"]
invariants: ["INV-4", "INV-6", "INV-18", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md", "_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "protocol/SCHEMA-v2.md", "AGENTS.md"]
after: [1]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E04-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator). -->

# A notification arrives: frames, icons, card and queue

## Description

A notification that passes the filter reaches the companion and appears as one center-stage card with its icon, sender and truncated text for 3 s; updates, removals, a five-card queue, the «+N ещё» chip and a local swipe all behave without an overlay. The JVM and emulator prove the path before the two-phone latency run.

## Requirements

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

## Invariants & Boundaries

- Binding invariants: `INV-4` (notification only in the center stage), `INV-6` (local only), `INV-18` (one stage item), `INV-19` (map floor).
- Must not change: E02's center-stage slot, its geometry, resident priorities (900/800/700/100) and transitions; E04 sends residents through the existing request model and the `NotificationResidentReader`.
- Must not change: `:protocol` v2.1 layout, sizes and major; no new type, no settings frame and no notification-cancel frame or command (AD-5, AD-9).
- Must not change: the card shows no app name, no arrival time and no buttons; one card at a time and no compact row in v1.
- Must not change: E01's identity gate; `notification` and `icon` frames do not leave `primary` before identity is confirmed.
- Boundary: call, missed-call and chip behavior belong to story 3; this story only proves the notification card and queue.
- Boundary: the media card and strip are E05; a notification hides them through the E02 priority, not through a second layout.

## Verification

Level: **both (jvm + emulator)**. JVM proves frame production, the 20/96-byte truncation, icon cache and glyph/bell fallback, queue depth, timers, updated/removed and swipe; the emulator shows one card with `+N ещё`, the read-only filter row, no overlay and the 27% clamp. The two-phone latency run is G6 in story 4, not claimed here.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E04-REQ-45..58 | Posted, updated and removed notifications; long sender and text with Cyrillic and emoji | One `notification` frame per event with the same `notifId`; only event, verdict, notifId, iconId, sender and text; 20/96-byte limits at a code point; `TRUNCATED` when cut; no forbidden fields | JVM codec and producer tests |
| E04-REQ-59..68 | A notification with a package icon, then without one, then with an empty sender | One `icon` frame per package, 16×16 mono, `packageDigest` and format 1; cache by `(packageDigest, iconId)` up to 32 entries; fallback first letter of sender or neutral bell; no glyph from digest | JVM icon/codec/cache tests |
| E04-REQ-69..73 | A visible notification with waiting cards | Card shows the 36dp icon, one-line 30sp sender, 28sp text up to four lines, no app name or time; `+N ещё` equals the number of waiting cards | Emulator screenshots and JVM model test |
| E04-REQ-74..78 | Notification card with long text and system font 1.3× | Only the center stage shows the card; no dialog/toast/snackbar; overlap is at most 27% of the map band; puck and attribution stay visible | Emulator screenshot and bounds dump; E02 geometry tests |
| E04-REQ-79..89 | Burst of notifications, queue overflow, update of visible and waiting cards, removals | One visible card; five waiting cards maximum; oldest waiting dropped with the count on the card; 3 s from full opacity; `updated` replaces content and restarts; `removed` hides visible or drops waiting | JVM clock-driven tests and emulator state screenshots |
| E04-REQ-90..93 | Left swipe past 72dp or 700dp/s; then the primary notification list | Card leaves the companion only; the primary keeps the notification; next waiting card appears; call/missed cards are not swipe targets | JVM swipe rule and emulator state; primary list check on the stand |

Verify: JVM proves the frame payload, limits, icon/glyph/bell, queue depth 5, 3 s timer, updated/removed and local swipe; the emulator shows one card with `+N ещё`, no overlay and the 27% clamp; the two-phone latency sample is story 4's G6.

**Done when**

- The frame matches the v2.1 notification layout and only the allowed fields; truncation is 20/96 bytes at code-point boundaries.
- The card shows the app icon or the sender's first letter or the neutral bell, the sender one line and the text up to four lines; no app name, no arrival time.
- One card and five waiting cards; the oldest waiting drops on overflow; `+N ещё` matches the waiting count; 3 s starts at full opacity.
- `updated` of a visible card restarts the timer, `removed` hides or drops the card, and the swipe dismisses only the companion copy.
- No overlay, no second resident, no map-floor violation and no new protocol type or major change.
- `gradlew.bat test`, `assembleDebug` and `lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md, sections Requirements (Notification pipeline, card and queue), Boundaries
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md, sections Rules, Instrumentation, Seams
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, section Components (Notification card, Status rail)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue, #center-stage, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-4, AD-5, AD-9, AD-14
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- contract — protocol/SCHEMA-v2.md, section notification and icon
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-11 — the card lives 3 s from full opacity, the queue holds five waiting cards and «+N ещё» shows the waiting count; a new notification never immediately replaces the visible card; `updated` replaces content and restarts the timer; `removed` hides the visible card or drops a waiting one; no compact row exists in v1.
- Decision: 2026-12-17 — the filter has already been applied on the primary; the companion does not re-filter or re-decide; the filter row is read-only from the last `verdict` and the protocol adds no settings frame or cancel command.
- Decision: 2026-12-17 — `call` and `missed_call` pass every filter; the call/missed/chip behavior is story 3, not this story.
- Decision: 2026-12-17 — the notification card shows only the allowed fields; no app name, no arrival time, no buttons; one resident and no overlay.
- Assumption: the swipe applies only to notification cards, not to call or missed-call cards; the call card lives until the call ends (also recorded in the epic Notes).
- Assumption: `iconId` is reused for a package and the cache keeps 32 entries by `(packageDigest, iconId)`; the cache and fallbacks do not depend on the protocol layout.
- Assumption: the 3 s timer starts when the card reaches full opacity (after the E02 entry transition); the stage owns only the transition, not the timer.
