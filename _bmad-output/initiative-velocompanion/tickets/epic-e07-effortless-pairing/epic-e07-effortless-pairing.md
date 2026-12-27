---
tracker_id: ""
type: epic
title: "Effortless pairing and reconnect"
parent: "initiative-velocompanion"
covers: []
okrs: ["OKR-1", "OKR-4"]
invariants: ["INV-5", "INV-6", "INV-7", "INV-9", "INV-12", "INV-20"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: []
refined: false
risk: high
---

<!-- Unrefined epic: the owner's 2026-12-27 request; transport, onboarding UI and architecture are still to be decided in refinement. -->

# E07 — Effortless pairing and reconnect

## Description

The rider must get from two unpaired phones to a live, stable link in one obvious gesture. Once the pair exists, opening the companion must show live data without opening system Bluetooth settings, repeating a pairing ceremony or retrying. The owner rejected the current multi-minute pairing path as unusable: a first-time user who cannot connect on the first try within ten seconds will delete the app. Headphones and watches are the bar: open the case or app and it is connected. The first-time flow may use a QR code, a nearby-phone radar/list or a system pairing screen; the transport may stay BLE, move to a local Wi-Fi path or combine both. This epic owns that design and the resulting pairing, first-connect and automatic-reconnect behavior.

## Outcome

A rider pairs two phones in one visible action and at most ten seconds, then every later companion launch reconnects by itself and survives radio cycles, airplane mode and normal distance. OKR-1 (rides without manual reconnect) and OKR-4 (session start to first frame) measure the result.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | E01, E07 |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | E01, E02, E07 |

## Invariants

- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-12 — Pair is remembered:** The system shall keep the pair across app restarts and ordinary radio cycles without a new pairing ceremony.
- **INV-20 — No hidden link bypass:** The system shall not use non-public Android APIs or a cloud relay to establish or repair the pair.

## Boundaries

- Non-goal: redesigning the ride layout, map, center stage, or media remote. This epic owns pairing, first connect, and reconnect only.
- Non-goal: cloud relay, accounts, phone-number login, or any route that sends ride data off the two phones.
- Touch point: E01 link/pairing/onboarding code and its `:protocol` transport contract; owner: this epic. The frame schema and existing test seams stay; a transport change needs an explicit architecture decision.
- Touch point: E02/E03/E05/E06 flows that assume the link; owner: their epics. They must keep working with the new link lifecycle.
- All public Android APIs only; no hidden `BluetoothPan`-style workarounds, no reflection, no app-raised hotspot; any OS-owned Wi-Fi/tethering guide follows ADR-012.
- The owner's examples (QR on primary, nearby radar/list, one-tap, Wi-Fi alternative) are options, not a chosen implementation.

## Done when

- A fresh pair on the verified two-phone stand goes from first app open to a live link in one obvious action and at most ten seconds, on the first attempt; no visit to system Bluetooth settings is needed.
- After a pair exists, opening the companion reconnects by itself after cold start, app restart, distance loss, airplane-mode recovery and Bluetooth off/on; no manual re-pair or retry.
- The companion shows an honest in-progress state on first connect and a clear state when the other phone is not nearby; the primary shows the matching pairing surface.
- OKR-1 stays at or above its Passable band and OKR-4 stays at or below its Passable band on the stand; the verified MIUI pair is in the evidence.
- The chosen transport and onboarding flow are recorded in an ADR/UX update; existing E01/E02/E03/E05/E06 contracts remain valid or are explicitly renegotiated.

## References

- request — owner message, 2026-12-27: "хочу чтобы ты завел это отдельным эпиком, дефером или чем-то там еще"
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- backlog — _bmad-output/backlog/bug-bluetooth-tethering-fails-with-the-app-s-le-first-pairing.md
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md and EXPERIENCE.md
- stand — _bmad-output/initiative-velocompanion/stand-checks.md

## Notes

- Request: 2026-12-27 — owner: current pairing is garbage; first-time setup must complete on the first tap within 10 seconds or the app is deleted; the product should behave like headphones/watch (open and it is connected), not like a repeated system-settings exercise. The owner suggested exploring a different, radically simpler way, e.g. QR code shown on primary, a nearby-phone radar/list on primary with one-tap connect, a system menu, or Wi-Fi instead of/in addition to BLE.
- Observation: 2026-12-27 two-phone stand (primary 39b58b73 API 34, companion b9bd7568 API 33): after the app update the existing system pair was asymmetric and had to be recreated through the system Bluetooth UI (classic pairing, system code dialogs); `svc bluetooth disable` later removed the primary-side bond; a Bluetooth tethering off/on cycle needed the companion PAN toggle re-enabled; several minutes per recovery were spent in system settings and retries even though the app's own pair records were kept.
- Decision: E07 is a separate epic and does not reopen E01 or E06. Existing E01 stories stay done; this epic may supersede their onboarding/auto-connect implementation after refinement.
- Open question: which transport(s) — BLE only, local Wi-Fi, or both with a safe fallback? Who owns the transport decision (architect + owner)?
- Open question: which first-time UI — QR code on primary/companion, nearby radar/list with one-tap, system pairing screen, or a combination? How is the non-nearby/denied state shown?
- Open question: which pair/identity model survives Android radio cycles, app data restore and device rename?
- Open question: complete in ≤10 seconds on the verified MIUI pair means what exactly (from first app open to first frame? to a stable link?) — settle the acceptance measurement.
- Source conflict: the current architecture says the link is BLE-only (INV-1); a Wi-Fi alternative needs an explicit ADR change before implementation.
