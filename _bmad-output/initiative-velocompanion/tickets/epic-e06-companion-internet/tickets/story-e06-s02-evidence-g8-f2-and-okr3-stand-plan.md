---
title: 'Evidence: G8, F-2 and the OKR-3 battery run'
type: feature
ticket: '2'
created: '2026-12-25'
status: done
baseline_revision: 'e128af728166c28764fc1e49b4554b2f7a8b37ad'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - protocol/SCHEMA-v2.md
  - docs/journal-format-v1.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - companion/src/main/AndroidManifest.xml
  - companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt
  - companion/src/main/kotlin/com/velocompanion/companion/onboarding/CompanionOnboarding.kt
  - primary/src/main/kotlin/com/velocompanion/primary/pairing/PrimaryPairingScreen.kt
  - primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance-plan.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25/summary.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E06-REQ-36, E06-REQ-37, E06-REQ-38, E06-REQ-39, E06-REQ-40, E06-REQ-41, E06-REQ-42, E06-REQ-43, E06-REQ-44, E06-REQ-45, E06-REQ-46, E06-REQ-47, E06-REQ-48; INV-1, INV-5, INV-7, INV-16; OKR-3

**Problem:** E06's G8, F-2 and G10/OKR-3 are real two-phone stand questions and no stand run has been recorded. The current attachment has only the companion (API 33), no primary and no API 26–29 device; JVM tests, emulator runs and source scans cannot answer them.

**Approach:** Record the read-only stand inventory (devices, versions, radio/battery baseline, SoftAp baseline, source API grep) in the evidence folder and keep E06-REQ-36..48 open for a person on two real phones. Change no production/test code, no docs/contracts/versions and no phone state; the plan stays `in-review` until the owner decides to close it.

## Boundaries & Constraints

**Always:** INV-1 (BLE-only link), INV-5 (explicit unavailable state; ride screen reachable), INV-7 (no telemetry), INV-16 (no map data on the wire). Evidence comes only from the actual stand; use read-only `adb devices`, `getprop`, `dumpsys` and `settings get`. Keep G8, F-2, G10/OKR-3 and E06-REQ-48 open until a person records the two-phone run. G8's map rendering part stays E03. No JVM or emulator result may close a HITL item.

**Never:** No code changes (including tests, manifests, strings and resources); no JVM/emulator substitution; no phone state change — no install, unlock, factory/data/pair reset, radio/tethering toggle, long discharge or app launch; no non-public API, reflection or PANU workaround to make F-2 pass; no edits to E01–E05 artifacts, s01 plan/evidence, `stand-checks.md`, `docs/journal-format-v1.md`, `protocol/SCHEMA-v2.md`, `:protocol`, versions, `VeloBuild.kt`, scripts or `tickets.toml`; no ticket/epic `done`, release, merge or push to `main`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E06-REQ-36..41, 48 | G8 two-phone run | Both real phones paired; rider enables Bluetooth tethering on primary, then airplane mode on companion; tap primary card; run `dumpsys wifi` and source grep | Companion shows Up with Bluetooth preferred, then Off/Dropped; `dumpsys wifi` shows no application SoftAp; zero forbidden tokens; primary card opens system tethering settings; companion instruction visible; `dumpsys` and journal exports recorded with the plan | Primary absent and rider steps forbidden for this read-only check → not run, stays open; only baseline and source grep recorded |
| E06-REQ-42..43 | F-2 stand question | API 26–29 vendor-ROM companion and modern primary; rider enables tethering | Stand records whether PANU comes up without non-public APIs; F-2 stays open until that record exists | No API 26–29 device attached → unanswered, stays open |
| E06-REQ-44..47, 48 | G10 / OKR-3 run | Companion charged to 100%, ride layout open, screen on, tethering active; discharge to shutdown | Shutdown time recorded and compared with the Passable floor of 4 h; `network` journal lines show tethering active; result only from the run | Full discharge not run (hours; phone state change forbidden) → stays open; only baseline battery snapshot recorded |
| E06-REQ-48 | Stand record | Existing stand state and read-only captures | Actual state, timestamp, raw outputs and blockers recorded in the evidence folder and linked from this plan; no inference or invented results | Primary missing → open items named explicitly |

</frozen-after-approval>

## Code Map

- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md` — this plan; HITL tasks stay unchecked, frontmatter ends `in-review`.
- `_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md` (new) — readable record of the 2026-12-25 read-only observations, open HITL and verification.
- Same new folder — raw captures: `adb-devices.txt`, `companion-getprop.txt`, `companion-radio-settings.txt`, `companion-battery.txt`, `companion-power-filtered.txt`, `companion-dumpsys-wifi-filtered.txt`, `companion-app-version.txt`, `companion-packages.txt`, `primary-absent.txt`, `forbidden-api-grep.txt`.
- `.../tickets/evidence/2026-12-25/` and `.../story-e06-s01-network-tethering-and-guidance-plan.md` — s01 plan/emulator evidence; read-only, not modified.
- `companion/.../network/NetworkState.kt` (`NetworkState`, `NetworkTransport`, `NetworkSnapshot`, `TileAccess`), `NetworkProbe.kt`, `AndroidNetworkMonitor.kt` — read-only source of the Up/Off/Dropped and Bluetooth-preference behavior G8 would observe; no change.
- `companion/.../app/CompanionPairingGraph.kt`, `.../ride/CompanionRideFeed.kt`, `.../ui/CompanionActivity.kt`, `.../onboarding/CompanionOnboarding.kt` — read-only wiring, diagnostics and `network` journal writing.
- `primary/.../pairing/PrimaryPairingScreen.kt` (`TetheringGuidance`), `.../ui/PrimaryActivity.kt` — read-only guidance; the card opens `android.settings.TETHER_SETTINGS`.
- `companion/src/test/.../network/NetworkSourceAuditTest.kt` — read-only forbidden-token/polling audit; the tokens were grepped for evidence, but this is not a stand proof.
- `_bmad-output/initiative-velocompanion/stand-checks.md` — read-only G10 procedure (4 h Passable, screen on, tethering active, no held wakelock).
- `docs/journal-format-v1.md`, `protocol/SCHEMA-v2.md` — read-only contracts (`network` line; no map/network payloads on the wire).
- `_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md` — read-only ownership, forbidden APIs and F-2.
- Do not change: any production/test code, manifests, strings, resources, versions, `VeloBuild.kt`, `:protocol`, SCHEMA, journal format, scripts, `tickets.toml`, E01–E05 artifacts, s01 plan/evidence, `stand-checks.md`.

## Tasks & Acceptance

**Execution:**
- [x] `evidence/2026-12-25-e06-s02/` — capture read-only stand inventory (`adb devices -l`, `getprop`, `settings get`, battery/power, installed app version, absent primary, baseline SoftAp excerpt) — actual state and timestamp; no phone state changed.
- [x] `evidence/2026-12-25-e06-s02/forbidden-api-grep.txt` — grep production sources for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, `getDeclaredMethod` — zero matches; static G8 input only.
- [x] `story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md` — write plan and evidence links with the blockers; keep HITL tasks unchecked and status `in-review`.
- [x] Verification — run `gradlew.bat test`, `assembleDebug`, `lint`, `check`; record numbers and confirm no production changes.
- [x] `tickets.py status`, `next`, `trace` — confirm 6.2 is `in-review`/review and trace is clean.
- [x] HITL G8 on two phones — executed 2026-12-25 on both real phones. After a classic system Bluetooth pair the Bluetooth-tethering path passed: companion `up · bluetooth` with Wi-Fi off, airplane mode `dropped · none` and return `up · bluetooth` after re-enabling the companion's «Доступ да інтэрнэту» toggle, no app SoftAp, 0 forbidden API matches, the card opens tethering settings and the companion hint is read-only. The LE-first app pairing did not produce a PANU-capable bond; with Wi-Fi on the OS chose Wi-Fi and removed the Bluetooth network. Pairing-order/OS caveats and evidence: `evidence/2026-12-25-classic-pair/summary.md`; owner acceptance is separate.
- [ ] HITL F-2 on an API 26–29 vendor ROM — no such device attached; not run.
- [ ] HITL G10 / OKR-3 full discharge — hours and rider; not run.

**Acceptance Criteria:**
- E06-REQ-36: WHEN the rider enables Bluetooth tethering on the primary at the two-phone stand, THEN the companion shall report network state Up.
- E06-REQ-37: WHEN the companion is put in airplane mode at the G8 stand, THEN the companion shall report Off or Dropped.
- E06-REQ-38: WHEN the G8 run inspects `adb shell dumpsys wifi`, THEN it shall show no application-started SoftAp.
- E06-REQ-39: The G8 check shall report zero matches for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` and `getDeclaredMethod`.
- E06-REQ-40: WHEN the primary card is tapped on the stand, THEN the system tethering settings screen shall open, and the companion instruction shall be visible.
- E06-REQ-41: The G8 result shall come only from the two-phone stand, not JVM or emulator.
- E06-REQ-42: The E06 stand shall record whether PANU comes up on API 26–29 vendor ROMs without non-public APIs.
- E06-REQ-43: F-2 shall stay open until that stand record exists.
- E06-REQ-44: The G10 run shall discharge the companion from 100% with the screen on, the ride layout and tethering active.
- E06-REQ-45: The G10 run shall record the shutdown time and compare it with the 4-hour Passable floor.
- E06-REQ-46: The G10 run shall keep the `network` journal lines so the tethering share is visible.
- E06-REQ-47: The OKR-3 result shall come only from the G10 stand run.
- E06-REQ-48: A person shall record the E06 stand results with the plan, including `dumpsys` output and journal exports.
- The plan and evidence shall record the actual read-only stand state and every open HITL blocker, with no phone modification and no code/doc/contract/version change.

## Implementation Notes

- 2026-12-25 — Headless delegated build at depth 1: no human checkpoint and no reviewer subagent available; self-review pass (`lenses_ran: []`). Branch `feat/e06-s02-stand-evidence`, baseline `e128af728166c28764fc1e49b4554b2f7a8b37ad`. Only the new plan and the new `evidence/2026-12-25-e06-s02/` folder are added; no production/test code, docs, contracts, versions or `tickets.toml` changed.
- Stand inventory collected 2026-12-25 12:23:11 +03:00 (09:23:11Z): `adb devices -l` lists only companion `b9bd7568` (Xiaomi/Redmi 2201117TG, Android 13/API 33); primary `39b58b73` returns `device not found`; no API 26–29 device is attached. Companion has `com.velocompanion.companion` 0.7.0 (versionCode 19) installed; the primary package is not on it. Baseline radio: `airplane_mode_on=0`, `bluetooth_on=1`, `wifi_on=1`; battery 100%, AC powered; `mWakefulness=Awake`, `Wake Locks: size=1`. These are read-only snapshots, not G8/G10 results.
- G8, F-2 and G10/OKR-3 were not run. No unlock, install, toggle, re-pair or discharge was performed; no phone state was changed. No journal lines were exported because no run happened. The baseline `dumpsys wifi` SoftAp excerpt is explicitly not the G8 check.
- Source grep over `companion/src/main`, `primary/src/main`, `protocol/src/main` for the four forbidden tokens: 0 matches. `NetworkSourceAuditTest` also passes as part of the JVM suite, but neither closes the HITL stand items.
- Verification results: `.\gradlew.bat test` BUILD SUCCESSFUL (56 tasks up-to-date; `:protocol` 85, `:primary` 322, `:companion` 699 tests; 0 failures/errors/skipped; total 1106); `.\gradlew.bat assembleDebug` BUILD SUCCESSFUL (78 tasks up-to-date); `.\gradlew.bat lint` BUILD SUCCESSFUL (primary 0 errors / 1 pre-existing `UseKtx` warning in `AndroidNotificationIconRenderer.kt`; companion `No issues found.`); `.\gradlew.bat check` BUILD SUCCESSFUL (includes `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`).
- Ticket store: `tickets.py status` reports 6.2 `in-review`/review (not done), 6.1 remains `in-review`; `next` has no `ready_to_start`; `trace` for E06 is `clean=true` with no uncovered ids, dangling covers, missing context or plan gaps (the first run flagged the missing `EXPERIENCE.md#map-band-and-tone` context entry, which was added before the clean run).
- Open HITL: G8 (E06-REQ-36..41, 48), F-2 (E06-REQ-42..43), G10/OKR-3 (E06-REQ-44..47, 48) and E06-REQ-48 remain open. The plan stays `in-review`; closing is the owner's separate decision.
- 2026-12-25 — Real two-phone stand run (`evidence/2026-12-25-stand-run/summary.md`): both phones attached (primary 39b58b73, Xiaomi 2203129G, Android 14/API 34; companion b9bd7568, Redmi 2201117TG, Android 13/API 33); E06 debug build 0.7.1 (versionCode 20) installed with `adb install -r` over 0.7.0 (19) with the old pair preserved. The primary card «Интернет для руля» opened `Settings$TetherSettingsActivity`; the operator — not the app — enabled system Bluetooth tethering (`mTetherOn: true`). The companion stayed `up · wifi`, never `up · bluetooth`; its PANU attempts failed with `BNEP ... error: 0x3`, while the primary logged `L2CAP ... TERM_W4_SEC_COMP ... SECURITY_COMPLETE_NEG`, both before and after a Bluetooth reset. After the rider approved a clean re-pair (OS bonds removed on both sides, app pair records re-created, MIUI system pairing notification/dialog confirmed on both phones, new bonds and companion `bond: есть`) the same PANU failure occurred. **G8 is not passed**: the Bluetooth tethering path is open at the OS/stand level for this API 33 companion + API 34 primary pair; this observation is separate from F-2's API 26–29 vendor-ROM question.
- 2026-12-25 — Same run, parts that did pass on the real phones: companion airplane mode → diagnostics `dropped · none`, journal `...|event=network|state=dropped|transport=none` at `2026-12-25T09:45:41.251Z`, then `no_upstream` → `up/wifi` at `09:46:24Z`; primary `adb shell dumpsys wifi` with tethering on → `Stopped SoftApManagers: 0 total`; static forbidden-API grep → 0 matches; companion ride screen shows «Нет карты» / «Тетеринг на основном телефоне» with no action. Raw files and screenshots are in `evidence/2026-12-25-stand-run/`. F-2 (no API 26–29 device attached) and G10/OKR-3 (not run; tethering path not up, full discharge is hours and rider) remain open. The HITL tasks stay unchecked and the plan stays `in-review`.
- 2026-12-25 — Cleanup after the run: primary tethering off (`mTetherOn: false`), airplane mode off on both phones, Bluetooth/Wi-Fi on, both apps in the foreground, fresh pair live. Pre-run pairing files were backed up outside the repository; no app code, contracts, versions, `tickets.toml`, prior s02 evidence or `stand-checks.md` changed in the stand run.
- 2026-12-25 — Classic BR/EDR pairing follow-up (`evidence/2026-12-25-classic-pair/summary.md`): after the LE-first pairing failures the rider approved a classic system Bluetooth pair. System bonds were removed, app pair records were kept, the primary was made discoverable, the companion scanned and paired it classically (primary system code dialog confirmed). PANU then connected; with companion Wi-Fi off the OS default network was Bluetooth Tethering (validated) and the app journal/diagnostics showed `up · bluetooth` (`11:03:42Z`). Airplane mode gave `dropped · none` (`11:08:58Z`); after leaving it the companion's «Доступ да інтэрнэту» toggle had reset and was re-enabled, then the journal went `no_upstream` → `up/bluetooth` (`11:10:14Z`); the BLE app link needed an app restart. With Wi-Fi on, the OS removed the Bluetooth network after a brief overlap (app was `up · bluetooth` while both were exposed, then `up/wifi` at `11:11:58Z`). The app's standard LE-first pairing did not produce a PANU-capable BR/EDR bond even after a clean re-pair; classic pairing did.
- 2026-12-25 — G8 HITL execution is checked (network tethering path observed on the classic bond). Open product/owner decisions remain: the app's pairing flow / rider guidance for Bluetooth tethering (classic pair first), and the OS overriding the Bluetooth preference with Wi-Fi on (the app only declares preference among networks the OS exposes). F-2 (no API 26–29 device) and G10/OKR-3 (not run) stay open; the plan stays `in-review`.
- 2026-12-25 — Final state after the classic run: tethering off (`mTetherOn: false`), airplane mode off, Wi-Fi and Bluetooth on, both apps connected on the classic bond, companion on `up · wifi` (`evidence/2026-12-25-classic-pair/final-state.txt`). No app pairing record was erased in this run.
- Decision: 2026-12-25 — владелец закрыл E06/6.2 по рекомендации: G8 принят с условиями, сетевой слой E06 принят. На проверенной паре (Xiaomi 2203129G, Android 14 + Redmi 2201117TG, Android 13, MIUI) для PANU/Bluetooth-тетеринга нужно классическое системное BR/EDR-сопряжение: штатный LE-first поток приложения давал BR/EDR-бонд, на котором PANU стабильно падал (`BNEP 0x3`, на `primary` — `SECURITY_COMPLETE_NEG`), в том числе после чистой перепары; классическое сопряжение дало рабочий бонд. На `companion` должен быть включён «Доступ да інтэрнэту»; после airplane mode он сбрасывается и включается снова, BLE-связке приложений нужен ручной retry/перезапуск. При включённом Wi‑Fi на `companion` ОС выбирает Wi‑Fi и убирает Bluetooth-сеть; приложение честно показывает `up · wifi`; это принято как поведение ОС (R25 — предпочтение среди сетей, которые ОС реально отдаёт; ADR-012 не меняется). G8 HITL-задача остаётся `[x]`; F-2 и G10/OKR-3 остаются `[ ]`. Evidence: `evidence/2026-12-25-classic-pair/summary.md`, `evidence/2026-12-25-stand-run/summary.md`.
- Decision: 2026-12-25 — F-2 принят как открытое ограничение для закрытия E06: подходящего устройства (API 26–29, вендорный ROM) нет; вопрос не закрыт кодом или допущением; поддерживать старые устройства как проверенные нельзя. Follow-up: `_bmad-output/backlog/` ticket 3 — стенд PANU на API 26–29.
- Decision: 2026-12-25 — G10/OKR-3 принят как открытое ограничение для закрытия E06: полный разряд с активным тетерингом переносится на E03/отдельный стенд вместе с картой; OKR-3 не заявляется достигнутым. Follow-up: `_bmad-output/backlog/` ticket 4 — G10/OKR-3.
- Decision: 2026-12-25 — UX Q-5 (отдельная иконка «нет интернета» vs «нет карты») отложен до E03; текущий UX-контракт об одном состоянии сохраняется. Follow-up по сопряжению/инструкции — `_bmad-output/backlog/` ticket 2: clean-slate проверка, решение/реализация (поток E01 или инструкция) и инструкция райдеру; E01 и ADR-012 сейчас не меняются.
- Decision: 2026-12-25 — релиз отложен до E03; версия остаётся 0.7.1 / 20; bump, теги и релизы не делаются. План и история закрыты как `done` по решению владельца; G8-задача остаётся `[x]`, F-2 и G10/OKR-3 — `[ ]`.

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; read the complete diff and ran the plan's verification commands). Verdict counts: high 0, medium 0, low 0, false 0, maybe-false 0. No findings.

- Diff scope check: only the new plan and the new evidence folder are untracked; no code, docs, contracts, versions, `tickets.toml`, s01 evidence/plan or `stand-checks.md` changed.
- HITL honesty check: G8, F-2 and G10/OKR-3 are not claimed as passed; no journal lines, `dumpsys` run output or discharge time were invented; the primary absence and missing API 26–29 device are recorded.

## Verification

**Commands:**
- `.\gradlew.bat test` — expected BUILD SUCCESSFUL; test counts recorded from XML.
- `.\gradlew.bat assembleDebug` — expected BUILD SUCCESSFUL.
- `.\gradlew.bat lint` — expected BUILD SUCCESSFUL; record issue counts.
- `.\gradlew.bat check` — expected BUILD SUCCESSFUL; includes parity/guard/purity tasks.
- `python .agents\skills\bmod-method\scripts\tickets.py status` — expected E06 s02 plan `in-review`, state review.
- `python .agents\skills\bmod-method\scripts\tickets.py next` — expected no ready-to-start E06 story after 6.2's plan exists.
- `python .agents\skills\bmod-method\scripts\tickets.py trace` — expected clean trace for E06.
- `adb devices -l`; read-only `getprop`/`dumpsys`/`settings get` — expected recorded in the new evidence folder; no phone state changed.
- `grep`/PowerShell scan of production sources for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, `getDeclaredMethod` — expected 0 matches.

**Results (2026-12-25, final tree):**
- `.\gradlew.bat test` — BUILD SUCCESSFUL, 56 actionable tasks up-to-date. XML reports: `:protocol` 85, `:primary` 322, `:companion` 699; 0 failures, 0 errors, 0 skipped (total 1106).
- `.\gradlew.bat assembleDebug` — BUILD SUCCESSFUL, 78 actionable tasks up-to-date; both debug APKs already built.
- `.\gradlew.bat lint` — BUILD SUCCESSFUL; primary 0 errors / 1 warning (`UseKtx`, pre-existing), companion `No issues found.`
- `.\gradlew.bat check` — BUILD SUCCESSFUL; `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity` included.
- Stand evidence: see `evidence/2026-12-25-e06-s02/summary.md` and raw files. Only companion `b9bd7568` (Android 13/API 33) attached; primary `39b58b73` absent; no API 26–29 device.
- Open / not claimed: G8, F-2, G10/OKR-3 and E06-REQ-48 remain open HITL. No phone state was changed in the earlier read-only inventory run.
- 2026-12-25 stand run: see `evidence/2026-12-25-stand-run/summary.md`. G8 remains not passed (Bluetooth tethering/PANU did not come up, even after a fresh bond); airplane-mode transition, SoftAp absence, API scan and companion hint were observed on the real phones. F-2 and G10/OKR-3 were not run. The plan stays `in-review`.
- 2026-12-25 classic-pair run: see `evidence/2026-12-25-classic-pair/summary.md`. Classic BR/EDR bond; PANU connected; companion `up · bluetooth` with Wi-Fi off (`11:03:42Z`); airplane mode `dropped · none` (`11:08:58Z`); recovery after manually re-enabling the companion's «Доступ да інтэрнэту» toggle (`no_upstream` → `up/bluetooth`, `11:10:14Z`); with Wi-Fi on the OS removed the Bluetooth network and the app reported `up/wifi` (`11:11:58Z`). G8 HITL execution is checked with the pairing/OS caveats above; F-2 and G10/OKR-3 remain open. Final state: tethering off, Wi-Fi on, both apps connected on the classic bond.
