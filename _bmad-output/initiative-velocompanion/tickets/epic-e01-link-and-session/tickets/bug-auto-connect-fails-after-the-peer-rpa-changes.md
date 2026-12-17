---
id: 16
type: bug
title: "Auto-connect fails after the peer RPA changes"
parent: epic-e01-link-and-session
covers: []
invariants: ["INV-1", "INV-5", "INV-6", "INV-12", "INV-20"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/summary.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/bond-removal-evidence.txt", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/final-state.txt"]
after: []
refined: true
hitl: true
risk: high
severity: P1
---

# Auto-connect fails after the peer RPA changes

## Description

On 0.6.0 a clean re-pair leaves the app pair record holding the peer's transient LE RPA address. After the RPA changes around 17:50, automatic reconnect fails even though the Android bond and both apps are present: the companion keeps trying the stored address (`connection_failed`), the primary keeps searching and advertising, and only manual «Забыть пару» plus a fresh pair restores the link. Auto-connect must recover from an RPA change without a manual re-pair while the existing identity check and the single system bond stay intact. A person runs the two-phone stand.

## Reproduction

### Environment

- `primary`: Xiaomi 2203129G, Android 14, `com.velocompanion.primary` 0.6.0 (versionCode 17), debug.
- `companion`: Xiaomi/Redmi 2201117TG, Android 13 (API 33), `com.velocompanion.companion` 0.6.0 (versionCode 17), debug.
- Clean re-pair on 2026-12-17: duplicate system bonds for the phones were removed by the rider (primary 3/3, companion 6/6; other paired devices untouched); both apps used «Забыть пару»; the fresh system pair completed with matching code 596730 and two system prompts on the companion. After pairing each side held exactly one LE RPA record and one BR/EDR record for the other phone; pair records were created with `schema_version=2` and `device_id` values agreed.
- No app data was cleared, no code changed, no release was made; the run is on `main` `9a95ce9`.
- The peer addresses stored in the pair records were the current LE RPA addresses (shown as `<rpa>` in the repository evidence), not a stable identity address.

### Steps

1. Complete the clean pair and confirm «Подключено» on both phones. On `primary` the link is `link_state=live` at 14:34:30.473Z, session `1164d80f20fc7cfa`; on `companion` `live` at 14:34:31.453Z, `first_frame` at 14:34:32.324Z.
2. Keep both apps open and Bluetooth on. A restart at 17:46 (no re-pair) restores the link; after subsequent restarts around 17:50 the peer's LE RPA has changed.
3. Without tapping «Подключиться» and without «Забыть пару», wait for auto-connect on the companion and watch both journals.
4. Expected: the companion auto-connects to the already-paired primary and the link returns to `live`; the pair record and the system bond remain valid.
5. Actual: `primary` searches/advertises while `companion` shows «Связи нет. Повторяем через 1 с…»; `connectGatt(autoConnect=true)` to the stored RPA ends in `connection_failed`, and `primary` sees `peer_closed`. A toggle of Bluetooth plus `am force-stop`/restart of both apps at 17:51–17:54 does not restore the link.
6. Manual «Забыть пару» and a new clean pair restore the link; that manual repair must not be required after an RPA change.

### Actual

- The failure appears after the RPA rotation around 17:50: the app pair record still points to the old RPA (`peer_address=<rpa>` on both sides). `companion` retries `connectGatt(autoConnect=true)` to that stored address and gets `connection_failed`; `primary` keeps advertising/searching and sees `peer_closed`.
- The phones are still bonded: after the clean pair each side has one BR/EDR and one LE/DUAL record for the other phone; duplicate bonds are not the cause. The 17:51–17:54 Bluetooth toggle and app restarts do not restore the link.
- At handoff (17:54) the companion is on CompanionActivity with «Связи нет», the primary is searching, `RideActivity` is not open and the apps are not connected. Special access and the primary filter (`all_apps`) are unchanged.

### Expected

When the peer's LE address changes after a clean pair, the companion must restore the live link to the paired primary without a manual «Забыть пару» or re-pair, while the Android system bond remains the only pairing ceremony and the existing identity check still confirms the peer. The recovery must not add duplicate bond records or ask the rider for a tap when both apps are open and Bluetooth is on.

## Cause Hypothesis

The pair record stores the peer's LE RPA (`peer_address`) rather than a stable identity address. After the RPA rotates, `autoConnect=true` and the fallback scan target the old address; the phones still share the system bond (one BR/EDR and one LE/DUAL record per side), so the failure is address resolution, not a lost bond. The likely location is the pairing record and auto-connect address resolution: the fix must use a stable identity address or another RPA-resilient recovery path while preserving the system bond, the single pairing ceremony and the existing identity check. This hypothesis is supported by the stored address and the `connection_failed` lines but is not proven at the OS level; the fix must confirm or refute it.

## Acceptance Criteria

- **BUG-01 — Recovery after RPA:** WHEN the peer's LE address changes after a clean pair, the companion shall restore the live link without manual «Забыть пару» or re-pair.
- **BUG-02 — Auto-connect without a tap:** WHILE both apps are open and Bluetooth is on, the companion shall reconnect to the paired primary without a rider tap after the RPA change.
- **BUG-03 — Identity confirms:** WHEN the link comes up after the RPA change, the existing identity check shall confirm the paired peer.
- **BUG-04 — Foreign peer rejected:** IF the peer identity does not match the pair record, THEN the link shall not open.
- **BUG-05 — System bond only:** The system shall keep the Android system bond as the only pairing ceremony.
- **BUG-06 — No duplicate bonds:** WHEN the link recovers after an RPA change, the phones shall keep one BR/EDR and one LE bond record for the peer.
- **BUG-07 — Regression tests:** WHEN the test suite runs, new JVM regression tests for pair-record address storage and resolution shall fail on current code and pass after the fix.
- **BUG-08 — No-change proof:** IF the reproduction passes on current code, THEN the implementer shall record proof in `Notes` (superseding BUG-01 to BUG-04).

## Verification

- **JVM:** new regression tests for pair-record address storage and resolution must fail on the current code and pass after the fix; they must cover a changed peer RPA resolving to the same paired peer. Existing identity tests stay green: a foreign address or `hello.deviceId` still yields `ack(5 peer-identity-mismatch)`, and no second pairing ceremony is introduced.
- **Two-phone stand (HITL):** clean pair → confirm `link_state=live`; change the peer RPA (e.g. Bluetooth toggle or wait/restart, as in the reproduction); with both apps open and Bluetooth on, confirm the companion auto-connects without «Забыть пару» or a new pair. The identity check must still pass, the system bond must remain single (one BR/EDR + one LE/DUAL per side) and no second system pairing prompt may appear.
- **Extra high-risk check:** repeat the RPA change a second time (a second Bluetooth toggle or an app restart) and confirm auto-connect still restores the link without manual repair; also check that a foreign peer cannot open the link with the stored record.

## References

- parent — `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md`, sections Done when, Notes
- contract — `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md`
- architecture — `_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md`, sections Decision, Verification
- architecture — `_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md`; `ADR-014-di-state-and-test-seams.md`; `ADR-015-ride-session-id-and-journal-key.md`
- story — `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md`; `story-e01-s05-auto-connect.md`; `story-e01-s08-telemetry-stream.md`
- stand — `_bmad-output/initiative-velocompanion/stand-checks.md`
- evidence — [summary](evidence/2026-12-17-link-stability/summary.md), [bond removal](evidence/2026-12-17-link-stability/bond-removal-evidence.txt), [final state](evidence/2026-12-17-link-stability/final-state.txt)

## Notes

- Decision: 2026-12-17 — new P1 bug opened from the clean re-pair on 0.6.0; it is new work, not a reopening of E01's closed stories or accepted open stand points. E01 is returned to `in-progress` while these two P1 bugs are open.
- Decision: 2026-12-17 — build order: bug 15 (telemetry/time_sync freeze) before bug 16 (this RPA auto-connect); both have `after = []` and are independent.
- High-risk extra check: repeat the RPA change a second time and confirm auto-connect still restores without manual repair; see Verification.
- Assumption: the stored-RPA cause is supported by the pair record and `connection_failed` logs but not proven at the OS level; the fix must confirm or refute it. The clean pair left one LE RPA and one BR/EDR bond per side, so this is not the earlier duplicate-bond failure.
- Note: «Забыть пару» plus a fresh pair is a workaround; it is not an acceptable recovery after a normal RPA rotation. The fix must not add a second pairing ceremony, an app key or a new transport.
