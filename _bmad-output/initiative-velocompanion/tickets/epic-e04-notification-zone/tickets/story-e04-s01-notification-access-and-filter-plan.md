---
title: 'Notification access and the filter on the primary'
type: feature
ticket: '1'
created: '2026-12-17'
status: done
baseline_revision: 'ca6de3bbf3b6d369407cb5027e5571e350dbfe04'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#settings
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding-plan.md
  - docs/journal-format-v1.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E04-REQ-01..44; INV-5, INV-6, INV-7

**Problem:** The primary declares no notification listener, so the system access list is empty and the rider has no place to grant, see or recover notification access. The «Уведомления» surface with the three filters and a local favourites list does not exist, and nothing applies a filter before a notification leaves the primary.

**Approach:** Return the special-access path deferred by E01 s06 (manifest listener, enabled-listener read on resume, an explicit denied state with one settings action) and add the «Уведомления» section to the existing primary pairing/onboarding screen. Keep the selected filter and a local non-contact favourites list in primary SharedPreferences; apply the filter in a pure engine before any frame is queued and journal rejections as cumulative `filtered` lines. Align the sender's `verdict` to the existing E02 mapping (1/2/3) and ignore unknown `removed` frames on the companion without touching its read-only row.

## Boundaries & Constraints

**Always:** INV-5 — a denied listener is an explicit state on the primary with its reason and one action to `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`; the ride screen stays reachable, and the companion shows no access-denied card or chip. INV-6 — filter, favourites, notification content and `filtered_count` stay on the device; nothing new enters a frame. INV-7 — no telemetry. AD-5/AD-9 — no new protocol type or field, no settings or cancel frame, no `Notification`, `EXTRA_PEOPLE`, `Person`, contacts or new runtime permission; the filter decision sticks to `notifId` and the filter lives on `primary` only. AD-11 — `Build.VERSION` stays inside `platform/`. E01 s06 decision 2026-12-13 — listener, access row and resume re-read return here; E01 artifacts stay untouched.

**Never:** Do not start E04 s02/s03/s04 (frames payload, icons, card, queue, swipe, timers, call/missed classification, chip, journal `postedAt`/`shownAt`, G6, pilot). Do not change `:protocol` v2.1 or its registry. Do not add a companion filter toggle, re-filter, or access-denied state. Do not edit E01/E02/E03/E05/E06 artifacts, the E04 epic/story/tickets.toml or the companion PRD; do not bump versions or release.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E04-REQ-01..02 | Listener declaration and label | `primary` manifest | `<service .notifications.PrimaryNotificationListener>` carries `BIND_NOTIFICATION_LISTENER_SERVICE`, the listener intent filter and a non-empty rider-visible `@string/notification_listener_label`; no new permission | Manifest structure test (`EnergyEnvelopeManifestTest`) |
| E04-REQ-03..05 | Section on existing screen | PrimaryActivity pairing/onboarding state, including after `Connected` | Section titled «Уведомления» shows access state and exactly one button to `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` | Section model test + Activity source/emulator check |
| E04-REQ-06..07,11 | Resume re-read and special access | Rider returns from listener settings; listener access checked | `onResume` re-reads `enabled_notification_listeners`; access is never passed to `requestPermissions` | `NotificationAccessTest`; emulator toggle when available |
| E04-REQ-08..10 | Denied / companion state | Listener off or revoked; companion link alive | Primary shows «Нет доступа к уведомлениям», its reason and one settings action; companion has no access card/chip and the ride stays reachable | Section model test + companion source/manifest test |
| E04-REQ-12..24 | Filters, persistence, local favourites | First run, restart, add/remove entries, group chat `sender`, blank input | Exactly «Все приложения» (default) / «Только звонки» / «Избранные», persisted; entries are non-empty name/number strings matched after trim case-insensitively against `sender`; no contacts, no new permission/row/screen | `NotificationSettingsTest`, `NotificationFilterTest`, manifest/source audit |
| E04-REQ-25..28 | Pass rules | Message, call, missed call under each of the three filters; empty favourites | Calls/missed calls pass every filter; calls-only drops messages; favourites passes matching senders; empty list passes only calls/missed | `NotificationFilterTest` |
| E04-REQ-29..32 | Filter before send, filtered count | Rejected notification; accepted notification | Rejected never produces a send decision and writes one `filtered` journal line with cumulative `count`; count is local and not in any frame | `NotificationFilterEngineTest` + `PrimaryJournalTest` |
| E04-REQ-33..36 | Filter change scope and sticky decision | Filter changes after notifications sent; update/removal of a filtered notification | New filter applies only to later notifications; prior decisions/queue are untouched; filtered `updated`/`removed` produce no send; decision sticks per `notifId` | `NotificationFilterEngineTest` |
| E04-REQ-37..41 | Companion wire and read-only row | Unknown `removed` notifId; posted/updated/missed/call frames each filter | Unknown `removed` is ignored; `verdict` is 1/2/3; companion row reads the last verdict read-only with «как на основном телефоне» before first frame and has no toggle | `CompanionRideFeedTest`, `RideSettingsTest` |
| E04-REQ-42..44 | No re-filter or new frame | Companion source and protocol registry | Companion does not re-filter; protocol has no settings or cancel frame and no new type/major change | Source audit + existing protocol registry/notification tests |

</frozen-after-approval>

## Story coverage

- Covers: `E04-REQ-01`, `E04-REQ-02`, `E04-REQ-03`, `E04-REQ-04`, `E04-REQ-05`, `E04-REQ-06`, `E04-REQ-07`, `E04-REQ-08`, `E04-REQ-09`, `E04-REQ-10`, `E04-REQ-11`, `E04-REQ-12`, `E04-REQ-13`, `E04-REQ-14`, `E04-REQ-15`, `E04-REQ-16`, `E04-REQ-17`, `E04-REQ-18`, `E04-REQ-19`, `E04-REQ-20`, `E04-REQ-21`, `E04-REQ-22`, `E04-REQ-23`, `E04-REQ-24`, `E04-REQ-25`, `E04-REQ-26`, `E04-REQ-27`, `E04-REQ-28`, `E04-REQ-29`, `E04-REQ-30`, `E04-REQ-31`, `E04-REQ-32`, `E04-REQ-33`, `E04-REQ-34`, `E04-REQ-35`, `E04-REQ-36`, `E04-REQ-37`, `E04-REQ-38`, `E04-REQ-39`, `E04-REQ-40`, `E04-REQ-41`, `E04-REQ-42`, `E04-REQ-43`, `E04-REQ-44`.
- Invariants: `INV-5`, `INV-6`, `INV-7`.
- OKRs: none.

## Stand evidence (2026-12-17)

- Primary 0.6.0 (versionCode 17, debug, installer `dev.imranr.obtainium`) on Xiaomi 2203129G (Android 14); `PrimaryNotificationListener` is declared with `BIND_NOTIFICATION_LISTENER_SERVICE`, appears in the system access list and is shown on the detail screen as `Velocompanion: уведомления на руле`.
- MIUI nuance accepted: the top-level system list row shows `Velocompanion primary` (`@string/app_name`), while the declared rider-visible label is on the detail screen; this is ROM behavior, not a missing label.
- Grant showed «Доступ к уведомлениям есть»; revoke + resume showed explicit «Нет доступа к уведомлениям» with the reason and one button opening `Settings$NotificationAccessSettingsActivity`; grant + resume restored «есть». The companion had no access-denied card/chip and the ride screen stayed. Special access is left enabled; filter `calls_only`.
- Evidence: [s01 summary](evidence/2026-12-17/s01/summary.md), [initial metadata](evidence/2026-12-17/s01/00-initial-metadata.txt), [final state](evidence/2026-12-17/s01/08-final-state.txt), [system list](evidence/2026-12-17/s01/02-system-list.png), [system detail](evidence/2026-12-17/s01/03-system-detail.png), [granted](evidence/2026-12-17/s01/01-primary-granted.png), [denied](evidence/2026-12-17/s01/04-primary-denied.png), [companion during denial](evidence/2026-12-17/s01/05-companion-during-primary-denial.png), [settings opened](evidence/2026-12-17/s01/06-button-opens-settings.png), [regranted](evidence/2026-12-17/s01/07-primary-regranted.png).
- Accepted note: the installation is the Obtainium debug 0.6.0 (17) already present; no reinstall or clear-data was performed. There are no open product or code items for s01.

## Code Map

- `primary/src/main/AndroidManifest.xml` — declare `PrimaryNotificationListener` with `BIND_NOTIFICATION_LISTENER_SERVICE`, label resource and listener intent filter; leave permissions unchanged (no `READ_CONTACTS`).
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt` (new) — minimal `NotificationListenerService`; access-only declaration for s01, event payload/frames belong to s02/s03.
- `primary/src/main/kotlin/com/velocompanion/primary/platform/NotificationListenerAccess.kt` (new, role file) — read enabled listeners from `Settings.Secure` `enabled_notification_listeners` and compare the own component; declare in `AppCopyParity.PRIMARY_ONLY`.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationFilter.kt` (new) — pure `NotificationFilter` (three filters, verdict 1/2/3), favourites matching rules and call/missed exceptions.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationSettings.kt` (new) — pure settings model, store interface, `SharedPreferencesNotificationSettingsStore` (schema-versioned) and `NotificationSettingsRepository` (`StateFlow`, add/remove/persist).
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationsSection.kt` (new) — pure section state/copy: title, granted/denied view, exactly three filter options, one settings action, favourites list, call/missed-only empty hint.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationFilterEngine.kt` (new) — pure filter-before-send seam: decisions per `notifId`, call/missed always pass, filter change non-retroactive, filtered `updated`/`removed` ignored, rejection invokes the journal callback once.
- `primary/src/main/kotlin/com/velocompanion/primary/journal/PrimaryJournal.kt` — add `filtered` cumulative counter (`filtered` line with `count`, reset on `session_start`, `session=none` outside a ride).
- `docs/journal-format-v1.md` — document the `filtered` event and its `count` metric in the v1 vocabulary; reserved row loses `filtered`.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — expose notification-listener access read and the notification settings repository; add filter/ favourites mutations for the Activity.
- `primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt` — compose the «Уведомления» section on the existing `PairingScreen` (both onboarding and after `Connected`), refresh listener access in `onResume`, open `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` on tap.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` — add `platform/NotificationListenerAccess.kt` to `PRIMARY_ONLY`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt` — track known `notifId`s and ignore `removed` for an unknown id; keep the existing read-only `verdict` capture and fallback.
- Tests: `primary/src/test/kotlin/com/velocompanion/primary/notifications/NotificationFilterTest.kt`, `NotificationFilterEngineTest.kt`, `NotificationSettingsTest.kt`, `NotificationsSectionTest.kt`, `NotificationAccessTest.kt` (new); adjust `EnergyEnvelopeManifestTest.kt`; add unknown-removed test in `companion/.../ride/CompanionRideFeedTest.kt` and no-access-copy audit in companion.
- Do not change: `:protocol/**`, `companion/.../ride/ui/SettingsSheet.kt`, `RideSettingsCopy.kt`, `RideSettings.kt` (E02 already owns the read-only row and verdict mapping), E01/E02/E03/E05/E06 ticket artifacts.

## Tasks & Acceptance

**Execution:**
- [x] `primary/src/main/AndroidManifest.xml` -- declare the listener service with bind permission, label and intent filter -- E04-REQ-01..02.
- [x] `primary/.../notifications/PrimaryNotificationListener.kt` -- add minimal `NotificationListenerService` -- E04-REQ-01.
- [x] `primary/.../platform/NotificationListenerAccess.kt` + `build-logic/.../AppCopyParity.kt` -- read enabled listeners; declare the role file -- E04-REQ-05..07,11.
- [x] `primary/.../notifications/NotificationFilter.kt`, `NotificationSettings.kt`, `NotificationFilterEngine.kt` -- pure filter rules, persistent settings/favourites, decision seam -- E04-REQ-12..36,38.
- [x] `primary/.../journal/PrimaryJournal.kt` + `docs/journal-format-v1.md` -- cumulative `filtered` line -- E04-REQ-31..32.
- [x] `primary/.../notifications/NotificationsSection.kt` -- pure section state/copy -- E04-REQ-03..05,08,12,17.
- [x] `primary/.../app/PrimaryPairingGraph.kt` + `primary/.../ui/PrimaryActivity.kt` -- section on the existing screen, resume re-read and one settings action -- E04-REQ-03..08,15..17,24.
- [x] `companion/.../ride/CompanionRideFeed.kt` -- ignore unknown `removed`; keep read-only verdict -- E04-REQ-37,39..42.
- [x] Tests listed in Code Map -- JVM coverage of every matrix row -- E04-REQ-01..44.

**Acceptance Criteria:**
- E04-REQ-01..11: the listener is declared with the bind permission and a visible label; the «Уведомления» section is on the existing primary screen before and after onboarding; a revoked/off listener shows «Нет доступа к уведомлениям», its reason and one button to `ACTION_NOTIFICATION_LISTENER_SETTINGS`; returning re-reads listeners; listener access never goes to `requestPermissions`; companion shows no access-denied card or chip.
- E04-REQ-12..24: exactly three filters with «Все приложения» default and persisted selection; favourites are local non-empty name/number strings added/removed in the section, matched after trim case-insensitively against `sender` (group chat by conversation name); no `READ_CONTACTS`, system contacts, `EXTRA_PEOPLE`/`Person`, new runtime permission, onboarding row or separate screen.
- E04-REQ-25..32: calls/missed calls pass every filter; calls-only passes only them; favourites passes matches plus all calls/missed; empty favourites passes only calls/missed; rejected notifications produce no send and one cumulative `filtered` journal line with `count` kept out of frames.
- E04-REQ-33..36: a filter change applies only to later notifications; previously decided/sent notifications and the companion queue are untouched; filtered `updated`/`removed` produce no send; the posted decision sticks for the `notifId`.
- E04-REQ-37..44: companion ignores unknown `removed`; `verdict` values are 1/2/3; the companion row is read-only from the last verdict and falls back to «как на основном телефоне»; no re-filter, no settings frame, no cancel frame, no protocol type/layout change.

## Implementation Notes

- Listener lives in `primary/.../notifications/PrimaryNotificationListener.kt` (the package is outside `AppCopyParity.COVERED_PREFIXES`); the platform access read is declared as a `primary`-only file in `AppCopyParity.PRIMARY_ONLY`, matching the E01 s06 plan.
- The section is rendered inside the existing `PairingScreen` `Ready` branch in `PrimaryActivity` (also the `Connected` state), so onboarding completion does not hide it; the only activity remains `PrimaryActivity`.
- `NotificationFilterEngine` stores only the posted allow/filtered decision per `notifId`; the `verdict` of every accepted frame is the current active filter value, so a changed filter shows in the companion row on the next frame without re-deciding old notifications (E04-REQ-33, 36, 38..39). Filtered updates/removals are ignored and count once.
- `filtered` count is per primary ride session (reset on `session_start`); outside an open ride the line is `session=none` with a process-lifetime count. Documented in `docs/journal-format-v1.md`.
- Emulator (`Pixel_9`, `adb`): debug `primary` installed; screenshots in `screens-e04-s01/primary-notifications-denied-scrolled.png`, `screens-e04-s01/primary-notifications-granted.png`, `screens-e04-s01/primary-notifications-favourites.png`; `cmd notification allow_listener` then home/return showed «Доступ к уведомлениям есть» (re-read on resume); filter choice and favourite `Mama` survived force-stop/start; the settings button opened `Settings$NotificationAccessSettingsActivity`. This is emulator evidence, not the real-phone stand item.
- Open HITL/stand item (not claimed as passed): real-phone install of debug `primary` with the declared listener, confirmation of the rider-visible row in the system notification-access list, and grant/revoke of special access on a real device.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full diff and source manually).

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Updated/removed frames of an already allowed notification originally carried the posted verdict, so after a filter change the companion's read-only row would show the old filter until a new notification | medium | patch | Changed `NotificationFilterEngine` to store only allow/filtered and return the current active filter's verdict on each accepted frame (E04-REQ-33/38/39); updated `NotificationFilterEngineTest` expectation; re-ran `gradlew.bat test`. |

## Design Notes

The filter is one pure rule over the primary settings snapshot at the moment a notification event arrives. `NotificationFilterEngine` stores the posted allow/filtered decision per `notifId`, so `updated`/`removed` use the stored pass/fail decision and a later filter change cannot retroactively decide an existing notification; the accepted frame's `verdict` is always the current filter's 1/2/3 value. A rejection calls the journal callback exactly once; `PrimaryJournal` owns the cumulative counter so the count can never enter a frame. Favourites are plain trimmed strings compared with `sender.trim().equals(entry.trim(), ignoreCase = true)`; `call`/`missed_call` are protocol event constants and bypass the content rule. Companion keeps only a known-`notifId` gate for unknown `removed`; its read-only verdict row is unchanged.

## Verification

**Commands:**
- `.\gradlew.bat test` -- all JVM tests green, including the new notification tests and the existing golden-line tests.
- `.\gradlew.bat assembleDebug` -- both debug APKs build.
- `.\gradlew.bat lint` -- no new lint errors.
- `.\gradlew.bat check` -- includes `checkAppCopyParity` and `checkPlatformGuard`; green.
- Emulator: install debug `primary` on `Pixel_9` (if available), screenshot the «Уведомления» section with denied access, grant/revoke the listener and re-enter the screen; otherwise record the emulator item as open.

**Manual checks (open HITL / stand item):**
- Install debug `primary` on a real phone; confirm the listener appears in the system notification-access list under its rider-visible label; grant and revoke special access; confirm the «Уведомления» row shows the granted/denied state, one settings button, and re-reads on return from the system screen.
