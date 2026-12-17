---
tracker_id: ""
id: 1
type: story
title: "Notification access and the filter on the primary"
parent: "epic-e04-notification-zone"
covers: ["E04-REQ-01", "E04-REQ-02", "E04-REQ-03", "E04-REQ-04", "E04-REQ-05", "E04-REQ-06", "E04-REQ-07", "E04-REQ-08", "E04-REQ-09", "E04-REQ-10", "E04-REQ-11", "E04-REQ-12", "E04-REQ-13", "E04-REQ-14", "E04-REQ-15", "E04-REQ-16", "E04-REQ-17", "E04-REQ-18", "E04-REQ-19", "E04-REQ-20", "E04-REQ-21", "E04-REQ-22", "E04-REQ-23", "E04-REQ-24", "E04-REQ-25", "E04-REQ-26", "E04-REQ-27", "E04-REQ-28", "E04-REQ-29", "E04-REQ-30", "E04-REQ-31", "E04-REQ-32", "E04-REQ-33", "E04-REQ-34", "E04-REQ-35", "E04-REQ-36", "E04-REQ-37", "E04-REQ-38", "E04-REQ-39", "E04-REQ-40", "E04-REQ-41", "E04-REQ-42", "E04-REQ-43", "E04-REQ-44"]
okrs: []
invariants: ["INV-5", "INV-6", "INV-7"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#settings", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding-plan.md", "docs/journal-format-v1.md", "AGENTS.md"]
after: []
refined: true
hitl: true
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E04-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both (jvm + emulator) + device for the real listener install and special access. -->

# Notification access and the filter on the primary

## Description

The rider grants notification access on the primary, manages the three filters and a local favourites list in the «Уведомления» section, and the companion shows the chosen filter read-only; filtered notifications never leave the phone. A person installs the debug primary on a real phone and grants or revokes the listener to prove the special-access path.

## Requirements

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

## Invariants & Boundaries

- Binding invariants: `INV-5` (explicit denied state; ride screen reachable), `INV-6` (local only), `INV-7` (no telemetry).
- Must not change: `:protocol` v2.1 types, layouts and major version; no settings or notification-cancel frame is added (AD-5, AD-9).
- Must not change: no `READ_CONTACTS`, no system contacts, no `EXTRA_PEOPLE` or `Person`; the favourites list is only local strings (decision 2026-12-17).
- Must not change: E01 s06's decision of 2026-12-13 — the listener, the onboarding row and the re-read return here; E01 artifacts stay untouched, and `E01-REQ-72..74` are not reopened.
- Must not change: E02's read-only filter row and its `verdict` mapping; E04 aligns the producer to values 1/2/3 and does not add a toggle.
- Boundary: the filter section lives on the existing `primary` pairing/onboarding screen; no separate settings screen is added.
- Boundary: the center stage, its geometry and the resident priority belong to E02; E04 only supplies access and filter decisions.
- Boundary: the media layer is E05; this story does not start it.

## Verification

Level: **both (jvm + emulator) + device**. JVM proves the filter rules, the local favourites matching and the absence of contacts; the emulator shows the «Уведомления» section, the denied state and the re-read. A person installs the debug primary on a real phone, grants and revokes special access and checks the listener row; the installer accepting an APK with the declared listener is a stand fact, not a JVM fact.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E04-REQ-01..11 | Debug primary installed; listener enabled, then revoked; return to the screen | Listener is in the system access list; the section shows «Нет доступа к уведомлениям» with one action; resume re-reads enabled listeners; no `requestPermissions`; the companion shows no access card or chip | JVM manifest/row tests, emulator screenshots, real-phone install and grant/revoke |
| E04-REQ-12..24 | The rider opens «Уведомления», chooses a filter, adds and removes local favourites | Exactly three filters, default «Все приложения», persisted choice, local list, trim + case-insensitive match, no contacts permission, no new onboarding row, no separate screen | JVM filter/settings tests; emulator screenshots |
| E04-REQ-25..32 | A message, a call and a missed call under each filter | Calls and missed calls pass every filter; «Только звонки» drops messages; «Избранные» passes matching senders and drops others; an empty list passes only calls; rejected notifications send no frame and write `filtered` with the cumulative count | JVM filter and journal tests |
| E04-REQ-33..37 | A filter change while cards are already sent; an update and a removal of a filtered notification; `removed` for an unknown `notifId` | New filter applies only to later notifications; the queue is not reset; filtered `updated`/`removed` are not sent; an unknown `removed` is ignored | JVM pipeline tests |
| E04-REQ-38..44 | A notification under each filter; the companion's filter row; the protocol registry | `verdict` is 1, 2 or 3; the row is read-only from the last verdict and falls back before the first frame; no toggle; no settings or cancel frame; no new type or major change | JVM reader/protocol tests; emulator filter row |

Verify: JVM proves the three filters, local favourites matching, verdict values, no-contacts path, filtered journal and no settings/cancel frame; the emulator shows the «Уведомления» section, filter, local list and denied state; a person installs the debug primary on a real phone, grants and revokes notification access and confirms the listener row and the re-read.

**Done when**

- The listener is declared and the «Уведомления» section is on the existing primary screen before and after onboarding.
- Access denial is explicit on the primary with one settings action and a re-read on resume; the companion has no access-denied card or chip.
- The three filters, default all apps, local favourites add/remove, trim + case-insensitive matching and the call/missed exceptions pass the JVM tests.
- Filtered notifications never leave the primary and increment `filtered_count`; the companion row is read-only from `verdict`.
- `gradlew.bat test`, `assembleDebug` and `lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md, sections Requirements (Special access, Filter and favourites), Boundaries
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md, sections Decisions, Rules, Instrumentation
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, section Components (Settings sheet)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#settings, #state-patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-9, AD-11, AD-14
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding-plan.md, section Owner-feedback pass (2026-12-13, second round)
- policy — AGENTS.md, sections Policy, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-13 — E01 s06 deferred the listener, the onboarding row, the re-read and the revoked state to E04; this story returns them and leaves E01 files unchanged.
- Decision: 2026-12-17 — the filter surface is the «Уведомления» section on the existing primary pairing/onboarding screen; no separate settings screen; the section stays reachable after onboarding; filter and local favourites live there.
- Decision: 2026-12-17 — favourites are a local list of strings (name or number), matched to `sender` after trim and case-insensitive comparison; group chats use the conversation name in `sender`; no `READ_CONTACTS`, system contacts, `EXTRA_PEOPLE` or `Person`; empty list passes only calls/missed calls; no new runtime permission or onboarding row.
- Decision: 2026-12-17 — default filter is «Все приложения»; call and missed_call pass every filter; the filter change affects only notifications arriving after the change; the queue is not reset; `updated`/`removed` of a filtered notification are not sent; an unknown `removed` is ignored; the companion filter row is read-only from the last `verdict`; no settings or cancel frame.
- Decision: 2026-12-17 — the state of special access is explicit only on the primary; the companion has no access-denied card or chip and simply receives no notifications. The companion UX contract was corrected accordingly.
- Assumption: the selected filter and the local favourites list persist across process restarts and app updates; local storage is what the decision requires.
- Assumption: the `filtered` line is cumulative within the ride session and resets with the session; it never leaves the primary as a frame.
- Assumption: `verdict` 1/2/3 is the existing E02 mapping (all apps / calls only / favourites); E04 aligns its producer to it without changing the protocol layout.
