---
id: 2
type: bug
title: "Bluetooth tethering fails with the app's LE-first pairing"
parent: backlog
covers: []
invariants: [INV-1, INV-5, INV-9, INV-12, INV-20]
context: [AGENTS.md, README.md, _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md, _bmad-output/initiative-velocompanion/stand-checks.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md, _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone]
after: []
refined: true
hitl: true
risk: high
severity: P2
---

# Bluetooth tethering fails with the app's LE-first pairing

## Description

On the verified MIUI pair (Xiaomi 2203129G Android 14 + Redmi 2201117TG Android 13) the app's standard LE-first pairing leaves a BR/EDR bond on which PANU fails, so Bluetooth tethering never comes up; a classic system Bluetooth pair gives a working bond. The fix must verify the clean-slate scenario, decide whether to change E01's pairing flow or rely on rider instructions, and give the rider the classic-pair, companion toggle, Wi-Fi and airplane-mode recovery steps.

## Reproduction

### Environment

- `primary`: Xiaomi 2203129G, Android 14 (API 34), MIUI.
- `companion`: Xiaomi/Redmi 2201117TG, Android 13 (API 33), MIUI.
- E06 debug build 0.7.1 (versionCode 20) on both phones; the app pair record is live (`bond: есть`); companion Wi-Fi is off for the Bluetooth path.
- Raw logs and screenshots: `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/` and `.../evidence/2026-12-25-classic-pair/`; the readable records are their `summary.md` files.

### Steps

1. Pair the phones through the app's normal LE-first onboarding; the bond appears and the BLE link comes up.
2. Enable system Bluetooth tethering on the primary and «Доступ да інтэрнэту» on the companion.
3. Wait for the companion's network state and read both logs.

### Actual

- On the app's LE-first bond the companion never gets a validated Bluetooth network: PANU attempts end with `BNEP - Rcvd conn cnf with error: 0x3` on the companion, and the primary logs `L2CAP ... TERM_W4_SEC_COMP ... SECURITY_COMPLETE_NEG`. A clean re-pair through the app (old OS bonds and app records removed, new pair completed through the MIUI dialog) repeats the same failure (`evidence/2026-12-25-stand-run/summary.md`).
- A classic system Bluetooth pair of the same two phones gives a working BR/EDR bond: PANU connects, and with companion Wi-Fi off the companion reports `up · bluetooth` at `2026-12-25T11:03:42.068Z` (`evidence/2026-12-25-classic-pair/summary.md`).
- On the working classic bond, airplane mode gives `dropped · none`; after leaving airplane mode the companion's «Доступ да інтэрнэту» toggle has reset to off and the app BLE link needs a manual retry/restart. With companion Wi-Fi on, the OS keeps Wi-Fi, removes the Bluetooth network and the app reports `up · wifi` (`11:11:58.180Z`).

### Expected

A rider paired on this MIUI pair gets a working Bluetooth-tethering path either from the app's pairing flow or from explicit rider instructions: classic system pairing, companion «Доступ да інтэрнэту» on, companion Wi-Fi off for the Bluetooth path, and manual recovery after airplane mode. With the classic bond, tethering on and Wi-Fi off, the companion reports `up · bluetooth`; no non-public API and no second pairing ceremony are added, and E01 stays closed.

## Cause Hypothesis

The OS security/PANU layer rejects the BR/EDR bond produced by the app's LE-first pairing on this MIUI pair, while a classic system pair produces a bond PANU accepts. The app's pairing flow chooses LE-first and its rider guidance treats the system bond as one path; nothing tells the rider that Bluetooth tethering may need a classic pair, the companion toggle, Wi-Fi off, or manual recovery after airplane mode. Whether the app can reliably request or produce a classic bond from its own flow is unconfirmed and must be tested; the fix must confirm or refute this cause.

## Acceptance Criteria

- **BUG-01 — Clean-slate path:** WHEN the phones are paired classically, app pair records cleared and onboarding completed, the companion shall report `up · bluetooth` with tethering on and Wi-Fi off.
- **BUG-02 — Flow decision:** The implementer shall record in Notes whether the E01 pairing flow changes or classic-pair rider guidance is chosen.
- **BUG-03 — Classic-pair instruction:** The rider instructions shall explain the classic system Bluetooth pair for Bluetooth tethering.
- **BUG-04 — Companion toggle:** The rider instructions shall say that «Доступ да інтэрнэту» must be on at the companion for tethering.
- **BUG-05 — Wi-Fi off:** The rider instructions shall say that Wi-Fi must be off at the companion for the Bluetooth path.
- **BUG-06 — Airplane recovery:** The rider instructions shall say that after airplane mode the companion toggle and the app link may need manual recovery.
- **BUG-07 — Regression tests:** WHEN the test suite runs, the chosen fix shall have checks that fail before it and pass after.
- **BUG-08 — No-change proof:** IF the clean-slate scenario passes on current code, THEN the implementer shall record proof in `Notes` and skip the flow change.
- **BUG-09 — One bond:** The chosen flow shall keep the Android system bond as the only pairing ceremony.
- **BUG-10 — No non-public API:** The chosen fix shall not call `BluetoothPan`, `TetheringManager`, or reflection to make PANU connect.

## Verification

- **JVM and source checks:** tests for the chosen path (rider instruction/onboarding strings or flow logic) must fail before the change and pass after; `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, and `getDeclaredMethod` stay absent from production sources; existing E01/E06 suites stay green.
- **Two-phone stand (HITL):** run the clean-slate scenario on the verified MIUI pair (classic system pair → clear the app pair records → complete onboarding); tethering on, companion Wi-Fi off; the companion must report `up · bluetooth` and the journal `state=up|transport=bluetooth`. Then airplane mode → `dropped · none`; after leaving airplane mode follow the instructions and confirm the companion returns to `up · bluetooth`. Then turn companion Wi-Fi on and confirm the app honestly reports `up · wifi` instead of claiming Bluetooth. Check the rider instructions name all four steps.
- **Extra high-risk check:** after the flow change or instruction update, confirm the bond remains the only pairing ceremony (one system bond, no second dialog), the system bond survives an app restart, and the BLE link still comes up on the classic bond.

## References

- parent — none; standalone ticket in `_bmad-output/backlog/tickets.toml`, entry 2
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, section Notes (2026-12-25: G8 accepted with conditions; follow-up on pairing and instruction)
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md, sections G8 / E06 results, Findings for the owner/product
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md, sections G8, Stand reset and re-pair
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md, sections Requirements, Invariants & Boundaries
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md, sections Requirements, Verification
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding.md, sections Requirements, Notes
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md, sections Requirements, Notes
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md, sections Decision, Consequences
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, section Decision
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, section Components (Nav band)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, section «Нет карты»
- doc — README.md, section «Сопряжение»
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Request: 2026-12-25 — owner follow-up after closing E06: classic BR/EDR pairing is required for PANU on the verified MIUI pair; the app's LE-first flow leaves a BR/EDR bond on which PANU fails. Verify the clean-slate scenario (classic system pairing → cleared app records → onboarding), decide/implement whether E01's pairing flow changes or rider instructions are enough, and write the rider instructions (classic pairing, companion «Доступ да інтэрнэту», Wi-Fi off at the companion for the Bluetooth path, manual recovery after airplane mode). Do not reopen E01 or change ADR-012.
- Decision: 2026-12-25 — the owner accepted G8 with conditions and opened this separate follow-up: the app's LE-first pairing gives a bond PANU rejects on the verified pair; classic pairing works; E01 is not reopened, and any flow change is new work under this standalone backlog ticket.
- Open question: change the E01 pairing flow, or keep it and rely on rider instructions and onboarding hints? The implementer records the answer as BUG-02.
- Risk proposed high: a wrong pairing-flow change can break the BLE link and the system bond E01 depends on; wrong instructions leave the rider without tethering. Severity proposed P2: the Bluetooth-tethering path is broken on the app's normal flow, with a manual classic-pair workaround.
- High-risk check beyond criteria: after airplane mode and with companion Wi-Fi on, re-check the state and journal so the rider instructions match the real OS behavior; confirm the system bond stays single.
- Evidence: `evidence/2026-12-25-classic-pair/summary.md`; `evidence/2026-12-25-stand-run/summary.md` (both under `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/`).
