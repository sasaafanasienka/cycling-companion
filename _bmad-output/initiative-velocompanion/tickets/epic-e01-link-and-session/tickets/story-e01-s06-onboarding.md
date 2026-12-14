---
tracker_id: ""
id: 6
type: story
title: "Access onboarding with explicit denied states"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-70", "E01-REQ-71", "E01-REQ-72", "E01-REQ-73", "E01-REQ-74", "E01-REQ-75", "E01-REQ-76", "E01-REQ-77", "E01-REQ-78", "E01-REQ-79", "E01-REQ-81"]
okrs: []
invariants: ["INV-5", "INV-11", "INV-20"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md"]
after: [4]
refined: true
hitl: true
risk: medium
---

# Access onboarding with explicit denied states

## Description

Onboarding takes the rider from a fresh install to a working pair: runtime permissions through `PermissionGateway`, notification-listener and battery access as special-access screens, an unsupported-device stop below the API floor, and a named denial with one settings action for every refusal. The ride screen stays one back press away in each case, and a person checks that on Android 8 and on API 36, including revoking notification access.

## Requirements

- **E01-REQ-70 — BLE runtime permissions:** WHEN onboarding reaches the link step, the `companion` shall request scan and advertise permissions through `PermissionGateway`.
- **E01-REQ-71 — Notification permission:** WHEN the `primary` runs API 33 or newer, it shall request `POST_NOTIFICATIONS` during onboarding.
- **E01-REQ-72 — Special access screen:** WHEN onboarding reaches notifications, the `primary` shall open `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- **E01-REQ-73 — Re-check on resume:** WHEN the rider returns from that screen, the `primary` shall re-read the enabled listener list.
- **E01-REQ-74 — No requestPermissions:** The system shall not pass notification-listener access to `requestPermissions`.
- **E01-REQ-75 — Denied state:** IF the rider denies a runtime permission, THEN the `companion` shall show the denied state on the affected card.
- **E01-REQ-76 — Reachability:** WHILE a permission is denied, the `companion` shall keep the ride screen one back press away.
- **E01-REQ-77 — No permission dialog:** The system shall not block the ride screen with a dialog for a denied permission.
- **E01-REQ-78 — Reason and action:** The denied state shall name the missing access and offer one settings action.
- **E01-REQ-79 — Device floor:** IF the device runs below API 26 for the `companion` or API 29 for the `primary`, THEN onboarding shall stop with an unsupported-device message.
- **E01-REQ-81 — Order:** The onboarding shall request every permission before it shows the ride screen.

## Invariants & Boundaries

- Binding invariants: `INV-5` (denied state shown, ride screen reachable), `INV-11` (API floor stops onboarding), `INV-20` (one pairing ceremony).
- Must not change: `Build.VERSION` stays inside `platform/`; features see only `Granted`, `Denied(reason)`, `Unavailable(reason)`.
- Must not change: notification-listener access and the battery exception are special access — the app opens a system screen and re-reads state, never `requestPermissions`, and never declares `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- Boundary: the battery settings screen itself is story 7; here onboarding holds the step and its text.
- Boundary: the system bond dialog and the Connect flow are story 4; onboarding explains what the rider will see and never offers a second ceremony — no in-app PIN, code window or attempt counter (R37, R38, INV-20).

## Verification

Gate **OKR-4** (start path), level **both**. `PermissionGateway` is unexpected on the JVM by matrix, and the special-access behaviour is only true on a device.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-70, E01-REQ-71, E01-REQ-81 | Fresh install on API 36, walk onboarding | Scan and advertise permissions are asked through `PermissionGateway` on the companion, `POST_NOTIFICATIONS` on the primary, and every request happens before the ride screen | Device run |
| E01-REQ-72, E01-REQ-73, E01-REQ-74 | Notification step, then back from the screen after enabling the listener | The system listener screen opens, the enabled list is re-read on resume, and no `requestPermissions` call carries the listener access | Device run + code search |
| E01-REQ-75, E01-REQ-78 | Deny the BLE permission, then revoke the listener | Each affected card shows the denied state with the missing access named and one settings action | Device run |
| E01-REQ-76, E01-REQ-77 | Keep the denial and press back from onboarding | The ride screen is one back press away and no dialog is over it | Device run |
| E01-REQ-79 | Install on API 25 for the companion and API 28 for the primary | Onboarding stops with the unsupported-device message and does not continue | Device or emulator run |
| INV-20, R38 | Read the onboarding link step and search its copy and resources | The step describes one Android system dialog and no in-app code, window or counter; no PIN field or code screen exists anywhere in either app | Screen read on the stand + string grep |
| E01-REQ-70 matrix | `PermissionGateway` test across API 26, 29, 31 and 34 | The expected `Granted`/`Denied`/`Unavailable` value comes back per level, including pre-31 install-time BLE permissions | Host test |

Verify: on Android 8 the onboarding stops below the floor without a crash, on API 36 a denied BLE permission and a revoked listener each leave a named card with one settings action, and the ride screen stays one back press away with no dialog — with `adb` output from both phones in the PR.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones for the device rows.
- `PermissionGateway` returns the expected capability on API 26, 29, 31 and 34, and `Build.VERSION` appears only under `platform/`.
- No dialog blocks the ride screen on any denial, and every denial names the missing access with one action.
- Onboarding explains the single system-bond ceremony — no in-app code and no second step — and requests every permission before the ride screen.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Done when, Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Онбординг и деградации), Journeys and flows (E01-UJ-1, E01-UJ-4)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-11, Consistency conventions (Разрешения)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, section Doze и вендоры
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Assumption: `POST_NOTIFICATIONS` is requested by the primary only on API 33 and newer, and a denial is explained as "no ongoing notification in the shade" rather than as a blocked ride.
- Assumption: the unsupported-device message appears in both apps, each against its own floor (architecture assumption AS-3).
- Decision: 2026-12-10 — vendor battery instructions (Xiaomi, Huawei, Samsung) are text with no bypass; anything more is out of scope for this story.
