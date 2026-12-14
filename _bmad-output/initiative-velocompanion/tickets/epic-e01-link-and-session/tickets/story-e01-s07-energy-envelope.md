---
tracker_id: ""
id: 7
type: story
title: "Energy envelope: two foreground services without long wakelocks"
parent: "epic-e01-link-and-session"
covers: ["E01-REQ-82", "E01-REQ-83", "E01-REQ-84", "E01-REQ-85", "E01-REQ-86", "E01-REQ-87", "E01-REQ-88", "E01-REQ-89"]
okrs: []
invariants: ["E01-INV-4", "E01-INV-1"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md"]
after: [5, 6]
refined: true
hitl: true
risk: medium
---

# Energy envelope: two foreground services without long wakelocks

## Description

Each app runs exactly one foreground service with the declared types, an ongoing low-importance notification and no `dataSync`, while the primary takes a `PARTIAL` wakelock only with a 10 s timeout and the screen is held by a flag instead. Onboarding opens the battery optimisation settings as a system screen with text and no bypass, and a person reads `dumpsys activity services` and `dumpsys power` on both phones to confirm it.

## Requirements

- **E01-REQ-82 — Primary service:** The `primary` shall run `RideSessionService` as a foreground service with type `connectedDevice|location`.
- **E01-REQ-83 — Companion service:** The `companion` shall run `CompanionLinkService` as a foreground service with type `connectedDevice`.
- **E01-REQ-84 — No dataSync:** Neither application shall declare the `dataSync` foreground service type.
- **E01-REQ-85 — Wakelock budget:** WHEN the `primary` takes a wakelock, it shall use `PARTIAL` with a timeout of 10 s or less and a `try/finally` release.
- **E01-REQ-86 — No companion wakelock:** The `companion` shall not take a wakelock.
- **E01-REQ-87 — Battery setting screen:** WHEN onboarding reaches the battery step, the system shall open `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- **E01-REQ-88 — Ongoing notification:** WHILE a service runs, its notification shall stay ongoing on an `IMPORTANCE_LOW` channel.
- **E01-REQ-89 — Vendor text only:** The onboarding shall explain the vendor battery settings as text, without any bypass.

## Invariants & Boundaries

- Binding invariants: `E01-INV-4` (no restricted battery permission), `E01-INV-1` (wrapper only, so the manifest change still builds through `gradlew.bat`).
- Must not change: no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and no `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` in the manifest or in code.
- Must not change: no `SCREEN_BRIGHT_WAKE_LOCK`, no wakelock on the companion, no `dataSync`, no second service per app.
- Boundary: the End ride action in the primary notification is story 8; here the notification carries ride and link state only.
- Boundary: the screen keeps itself on with `FLAG_KEEP_SCREEN_ON` on the activity, never with a wakelock.

## Verification

Gate **OKR-1** (the envelope holds a ride together), level **both**. Manifest and lint prove the declarations on the JVM side; `dumpsys` proves the runtime state.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E01-REQ-82, E01-REQ-83 | Read the manifest and `adb shell dumpsys activity services` during a session | One `RideSessionService` with `connectedDevice|location`, one `CompanionLinkService` with `connectedDevice`, exactly one foreground service per app | Manifest read + `dumpsys` on both phones |
| E01-REQ-84 | Search both manifests for a service type | `dataSync` appears nowhere; `mediaProcessing`, `camera`, `microphone`, `phoneCall` and `mediaProjection` are absent too | `lint` + manifest read |
| E01-REQ-85, E01-REQ-86 | Run a session, then read `adb shell dumpsys power` | Any wakelock is `PARTIAL`, at most 10 s and released in `try/finally`; the companion holds none between sessions | `dumpsys power` on both phones |
| E01-REQ-87 | Walk the onboarding battery step | `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` opens, and no restricted permission is declared or requested | Device run + manifest search |
| E01-REQ-88 | Inspect the notification while a service runs | It is ongoing, on an `IMPORTANCE_LOW` channel, and cannot be swiped away | Device run |
| E01-REQ-89 | Read the battery step text | Vendor settings are explained as text with no attempt to change them programmatically | Screen read on the stand |

Verify: `dumpsys activity services` shows one service per app with the declared types, `dumpsys power` shows no held wakelock between rides, the battery step opens the system settings screen, and no manifest declares `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — with `adb` output from both phones in the PR.

**Done when**

- Each requirement above passes at its level, and the PR carries `adb` output from both phones plus the manifest excerpt.
- Exactly one foreground service per app runs with the declared type, and `dataSync` is absent everywhere.
- No wakelock is held outside a short critical section, and the companion never takes one.
- Onboarding opens the battery settings screen by intent, with vendor text and no restricted permission.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no version literal added.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Done when, Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements (Энергоконверт), Instrumentation
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, section Decision
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Assumption: `ServiceCompat.startForeground` with the type is used on 29+ and the type parameter is skipped below, since the companion floor is 26.
- Assumption: the `POST_NOTIFICATIONS` denial leaves the services running with an invisible notification; onboarding already explains that consequence in story 6.
- Decision: 2026-12-10 — the envelope has no battery gate of its own in E01 (architecture assumption AS-4): manifest plus `dumpsys` plus the effect in `OKR-1` and `OKR-4` are the evidence, and the full discharge measurement stays G10 in E02, E03 and E06.
