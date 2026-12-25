---
id: 6
type: spike
title: "Does PANU tethering come up on API 26–29 vendor-ROM companions?"
parent: epic-e03-map-and-position
context: [AGENTS.md, _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md, _bmad-output/prd-velocompanion/prd-velocompanion.md, _bmad-output/initiative-velocompanion/stand-checks.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s04-evidence-g8-g9-and-as6.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md]
after: []
refined: true
hitl: true
risk: medium
---

# Does PANU tethering come up on API 26–29 vendor-ROM companions?

## Description

E06 could not answer whether PANU comes up on old vendor ROMs without non-public APIs: no API 26–29 device was on the 2026-12-25 stand, and the API 33/34 pair run does not answer it. The answer decides whether an API 26–29 companion can be supported for the map path or must show an explicit no-map state; E03 and any old-device support claim wait on it.

## Approach

1. Put an API 26–29 vendor-ROM companion and a modern primary on the stand.
2. Pair classically, enable system Bluetooth tethering on the primary and «Доступ да інтэрнэту» on the companion.
3. Repeat with the app's LE-first flow, with companion Wi-Fi off and on.
4. Capture `dumpsys`, the companion network state and `network` journal lines; keep raw output.
5. Record the answer and the support consequence in Notes; the product owner signs off.
6. Time box: one stand session; exit threshold: a recorded yes/no with raw output and owner sign-off.

## Acceptance Criteria

1. **PANU result:** The stand records whether PANU connects on an API 26–29 vendor-ROM companion without non-public APIs.
   Verify: Notes and the raw evidence files linked from them.
2. **Network observations:** The record holds the companion's network state and `network` journal lines for tethering on and off.
   Verify: raw `dumpsys` output and journal exports linked from Notes.
3. **Support consequence:** The ticket states whether API 26–29 companions can be supported for maps or need an explicit no-map state.
   Verify: Notes and the E03 reference.
4. **Owner sign-off:** The product owner confirms the answer and consequence.
   Verify: dated sign-off in Notes.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, section Notes (2026-12-25: F-2 accepted as an open limitation for closing E06)
- question — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md, Requirements E06-REQ-42..43
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md, section «Open HITL — not executed and not claimed»
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md, section «F-2 — still open»
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md, sections Consequences, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, section Decision
- stand — _bmad-output/initiative-velocompanion/stand-checks.md
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Deferred decisions and risks (A-8)
- story — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, section Outcome
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Request: 2026-12-25 — the owner accepted F-2 as an open limitation for closing E06 and asked for the stand question to be answered separately; no API 26–29 device was attached on 2026-12-25.
- Decision: 2026-12-25 — F-2 is an accepted open limitation for E06 and a separate follow-up; E06 did not close it by code or assumption, and old devices are not claimed as supported.
- Decision: 2026-12-25 — backlog spike 3 moved into E03 as S6; the answer gates the old-device support claim. E03's no-map state still applies to every companion without a validated network, whatever the answer.
- Open question: does PANU come up on API 26–29 vendor ROMs without non-public APIs?
- Risk proposed medium: a wrong answer would claim support for old phones without stand evidence and changes E03's no-map behavior for them.
- Boundary: the spike records the answer; it does not add non-public APIs or PANU workarounds. If the answer is no, E03 shows the explicit no-map state for those phones.
- Evidence so far: `evidence/2026-12-25-e06-s02/summary.md` (no device attached) and `evidence/2026-12-25-stand-run/summary.md` (run on API 33/34, does not answer F-2).
