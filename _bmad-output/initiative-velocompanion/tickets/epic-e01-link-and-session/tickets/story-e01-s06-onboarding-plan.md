---
title: 'Access onboarding a rider can actually walk through'
type: feature
ticket: '6'
created: '2026-12-13'
status: built
baseline_revision: 'b2ac9a213cd196ab9cffc42871203ac4db7dcdf1'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-70, E01-REQ-71, E01-REQ-72, E01-REQ-73, E01-REQ-74, E01-REQ-75, E01-REQ-76, E01-REQ-77, E01-REQ-78, E01-REQ-79, E01-REQ-80, E01-REQ-81; INV-5, INV-11; E01-INV-4

**Problem:** The owner installed both apps on two real phones and could not pair. Nothing asks for a permission; nothing offers to switch Bluetooth on; the two buttons under the PIN field are dead ends with no reason; the rider has to guess what to do next. The pairing screens explain outcomes but never the next action, so a first ride cannot start without luck.

**Approach:** Turn both shell screens into a numbered, self-explaining onboarding: each step names what the rider must do and carries the one button that does it (system permission dialog, `ACTION_REQUEST_ENABLE`, `createBond()`, Bluetooth settings fallback, PIN submit with a named reason when it cannot be sent). State is computed by a pure per-app model so every denial, dead button and disabled reason is provable on the JVM; the Android layer only maps model actions to system calls.

## Boundaries & Constraints

**Always:** INV-5 — a denial is a state on the screen with its reason and one action, never a dialog over ride data; the ride screen stays one back press away. INV-11 — a device under the API floor stops onboarding with a message. ADR-011 — `Build.VERSION` only inside `platform/`; features see `Granted`/`Denied`/`Unavailable` and capability flags. Permission names come from one place per app (the mirrored platform contract), never from UI code. E01-REQ-74 — notification-listener access and the battery exception are special access: open the system screen and re-read state, never `requestPermissions`.

**Never:** change `:protocol`, the wire format or `PairingClient`/`PairingCoordinator` semantics; touch the ride screen (`companion` `ui/RideActivity.kt`, `ride/ui/**`) or its layout; declare `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or call `BluetoothAdapter.enable()` programmatically (only `ACTION_REQUEST_ENABLE`); auto-call `createBond()` on any path but a rider tap; add a version literal outside `gradle/libs.versions.toml`; make notification access a runtime permission; request permissions before the rider taps; add a dialog anywhere.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-70 | permissions missing, never asked | API 31+, nothing granted | Step 1 current, button «Разрешить» carries exactly scan+connect on `companion`, advertise+connect on `primary` | request action names come from the platform contract |
| E01-REQ-70 | permissions missing, old API | API 26–30 `companion` | Request action carries `ACCESS_FINE_LOCATION`, no `BLUETOOTH_*` | same code path, names from capabilities |
| E01-REQ-71 | notification permission | `primary` API 33+ | Request action includes `POST_NOTIFICATIONS`; below 33 it is absent | empty list below the floor |
| E01-REQ-75/78 | denied, dialog still available | missing, asked, rationale true | Denied banner names the missing access, button «Разрешить» stays | state recomputed on resume |
| E01-REQ-78 | denied for good | missing, asked, rationale false | Button «Открыть настройки приложения» → `android.settings.APPLICATION_DETAILS_SETTINGS` with package data | no request action left |
| E01-REQ-77 | any denial | dialog over ride data must not exist | Screen only; no `AlertDialog`, no toast | — |
| INV-11 | device below floor | `meetsApiFloor == false` | Stop state, unsupported-device text, no pairing actions | no crash |
| E01-REQ-80 | Bluetooth off | adapter present, disabled | Step 2 current, button «Включить Bluetooth» → `android.bluetooth.adapter.action.REQUEST_ENABLE` | after return state recomputed |
| E01-REQ-80 | no adapter | `NO_ADAPTER` | Honest text, no enable button | — |
| E01-REQ-80 | searching | scan running, no peer | Step 3 current, «Найти основной телефон» enabled, bond button disabled with «сначала найдите основной телефон» | — |
| E01-REQ-50/80 | peer found, no bond | bond `Required`, peer address known | Step 4 current, «Сопрячь телефоны» enabled and bonds that address, «Открыть настройки Bluetooth» also offered | `createBond` refusal reported as a state |
| E01-REQ-80 | bonding | bond `Bonding` | Step 4, bond button disabled with «система уже спрашивает — подтвердите» | — |
| E01-REQ-80 | PIN entry | pair not confirmed, link live | Step 5, PIN field enabled, submit returns `Sent`/`NoLink`/`MissingPermissions`/`InvalidPin`/`NotAccepted` and the screen names it | PIN button never silently no-ops |
| E01-REQ-80 | wrong PIN | `WrongPin(attemptsLeft)` | Step 5 with the remaining-attempts message; window closed state names reopening on `primary` | — |
| E01-REQ-72/73 | listener access | `primary`, listener not enabled | Row names the access and offers `android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`; on resume the enabled list is re-read | never in `requestPermissions` |
| E01-REQ-79 | unsupported `primary` | floor not met | Stop state with message, no window button | — |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/.../platform/PlatformContract.kt` and `primary/.../platform/AndroidPlatform.kt` — `PlatformContract.kt` is byte-identical in both apps (`checkAppCopyParity`); add `PlatformCapabilities.requiresNotificationPermission` + `meetsApiFloor`, a `RuntimePermissions` object holding BLE/notification permission names keyed off capability flags, and `PermissionGateway.missing(permissions): List<String>`. Both `AndroidPlatform.kt` (role files) implement the new members; `AndroidPermissionGateway.permissionsFor` delegates to `RuntimePermissions` so names have one source.
- `companion/.../link/BleCompanionTransport.kt` — add `createBond()` (API 19+ `BluetoothDevice.createBond`, needs `BLUETOOTH_CONNECT` on 31+) reporting `BondRequestResult.Requested/NoPeer/MissingPermissions/Refused`, keep the found device from `onScanResult`. Do not change scan/connect/subscribe flow.
- `companion/.../app/CompanionPairingGraph.kt` — expose `linkStage: StateFlow<LinkState>`, `peerAddress: StateFlow<String?>`, `refreshPermissions()`/`refreshPlatformStatus()` public and `requestBond(): BondRequestResult`; `submitPin` returns the sealed `PinSubmitResult` instead of `Boolean`. Keep sender/watch jobs untouched.
- `companion/.../pairing/CompanionPairingState.kt` — add the `PinSubmitResult` sealed type next to the degradation types (role file, no parity entry).
- `companion/.../onboarding/CompanionOnboarding.kt` (new) — pure model: `CompanionStep` (six numbered steps), `CompanionAction`, `OnboardingButton(enabled, disabledReason)`, `CompanionOnboardingInput`, `companionOnboarding(input)`; no `android.*` imports.
- `companion/.../onboarding/PermissionAskedStore.kt` (new) — SharedPreferences "asked" flags, so a permanent denial survives process death.
- `companion/.../ui/CompanionActivity.kt` — rewrite the Compose body as the numbered onboarding: `registerForActivityResult(RequestMultiplePermissions)`, `StartActivityForResult` for `ACTION_REQUEST_ENABLE`, `onResume` recheck, action dispatch, PIN submit with its reason. Keep `openRide()` and the ride button.
- `companion/src/debug/kotlin/.../app/DebugOnboardingScenario.kt` (new) + `onboarding/OnboardingDemo.kt` (main seam, registered by `DebugRideInitializer`) — debug only, lets the emulator render the PIN/wrong-PIN states; release has no provider.
- `primary/.../onboarding/PrimaryOnboarding.kt` (new) — pure model: steps (permissions → Bluetooth → open window → system pairing → PIN on the bar phone → pair confirmed), notification-listener row state, window countdown input, unsupported floor.
- `primary/.../platform/NotificationListenerAccess.kt` (new, role file → add to `AppCopyParity.PRIMARY_ONLY`) — read `enabled_notification_listeners`, expose `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- `primary/.../pairing/PrimaryNotificationListener.kt` (new) + `primary/src/main/AndroidManifest.xml` — minimal `NotificationListenerService` plus `POST_NOTIFICATIONS`; without the service the settings screen has nothing to toggle.
- `primary/.../app/PrimaryPairingGraph.kt` — expose window remaining time and `refreshPlatformStatus()` for `onResume`; no protocol change.
- `primary/.../ui/PrimaryActivity.kt` — rewrite as numbered onboarding with big PIN, countdown, «Сопрячь телефоны» via Bluetooth settings, listener row, permission/bluetooth buttons.
- `*/src/test/kotlin/.../onboarding/*Test.kt` (new) — JVM tests for every matrix row and for `RuntimePermissions` names per capability fake.
- Not touched: `protocol/**`, `companion/.../ride/**`, `companion/.../ui/RideActivity.kt`, `PairingClient`/`PairingCoordinator` internals.

## Tasks & Acceptance

**Execution:**
- [x] `companion/.../platform/PlatformContract.kt` + `primary/.../platform/PlatformContract.kt` -- add capabilities, `RuntimePermissions`, `PermissionGateway.missing` (identical content) -- one source of permission names.
- [x] `companion/.../platform/AndroidPlatform.kt` + `primary/.../platform/AndroidPlatform.kt` -- implement new members, floor constant, notification capability -- ADR-011 stays inside `platform/`.
- [x] `companion/.../link/BleCompanionTransport.kt` -- `createBond()` on rider action, remember the found device -- E01-REQ-80 pairing step.
- [x] `companion/.../pairing/CompanionPairingState.kt` -- sealed `PinSubmitResult` -- E01-REQ-75/78 reason for a dead PIN button.
- [x] `companion/.../onboarding/CompanionOnboarding.kt` + `PermissionAskedStore.kt` -- pure step/action model and asked-flag storage -- testable onboarding.
- [x] `primary/.../onboarding/PrimaryOnboarding.kt` -- pure model with window countdown and listener row -- same on the other side.
- [x] `primary/.../platform/NotificationListenerAccess.kt`, `primary/.../pairing/PrimaryNotificationListener.kt`, `primary/src/main/AndroidManifest.xml` -- special access that actually exists -- E01-REQ-72/73/74.
- [x] `primary/.../app/PrimaryPairingGraph.kt`, `companion/.../app/CompanionPairingGraph.kt` -- expose refresh/bond/remaining-time seams -- screens drive real state.
- [x] `companion/.../ui/CompanionActivity.kt` -- numbered onboarding screen with working launchers and action dispatch -- criterion 1–4.
- [x] `primary/.../ui/PrimaryActivity.kt` -- numbered onboarding screen, big PIN, timer, listener row -- criterion 5.
- [x] `companion/src/debug/kotlin/...` -- debug scenario seam for the emulator screenshots -- states no BLE-less device can reach.
- [x] `*/src/test/kotlin/.../onboarding/*Test.kt` -- cover every matrix row -- proof without devices.
- [x] `*/src/main/res/values/strings.xml` -- short Russian rider copy, no jargon -- criterion 1–5.

**Deviation from the plan text:** the listener service lives in `primary/.../notifications/PrimaryNotificationListener.kt` (not `pairing/`), because a `pairing/` file would need a parity declaration while `notifications/` is outside the covered prefixes. `NotificationListenerAccess` stayed in `platform/` and was declared in `AppCopyParity.PRIMARY_ONLY`.

**Acceptance Criteria:**
- E01-REQ-70: WHEN the rider taps «Разрешить» on the companion, the system shall show the permission dialog for exactly scan+connect (31+) or location (26–30), and the screen shall recompute on resume.
- E01-REQ-71: WHEN the primary runs 33+, its permission step shall include `POST_NOTIFICATIONS`.
- E01-REQ-72/73: WHEN the rider taps the listener row, the system shall open the listener settings and the row shall be re-read on resume.
- E01-REQ-74: The build shall contain no `requestPermissions` call carrying listener access.
- E01-REQ-75/78: WHEN a permission stays denied, the screen shall name the missing access and offer one action, «Открыть настройки приложения» after a permanent denial.
- E01-REQ-76/77: The ride screen shall stay one back press away and no dialog shall appear on any denial.
- E01-REQ-79: WHEN the platform reports a device below its floor, onboarding shall stop with an unsupported-device message.
- E01-REQ-80: The companion shall show six numbered steps and the button that performs each: permissions, Bluetooth, find phone, pair phones (`createBond`), PIN, pair confirmed; the primary shall explain the system pairing dialog and the six-digit PIN as separate steps with a big PIN and countdown.
- E01-REQ-81: Every permission request shall be reachable before the ride screen is opened, and nothing shall request a permission without a tap.

## Implementation Notes

- `PermissionGateway` keeps its two old methods and gains `missing(permissions)`; both gateways now compute names through `RuntimePermissions` and `bleAccess` is expressed through `missing`. Listener access is *not* in that list — it is a special-access row with `ACTION_NOTIFICATION_LISTENER_SETTINGS` (E01-REQ-72/74).
- `RuntimePermissions` uses platform literal strings, not `android.Manifest.permission.*`: the whole onboarding model then stays JVM-pure and the names are asserted by tests.
- `PinSubmitResult` lives in `pairing/CompanionPairingState.kt`: it is the companion's pairing vocabulary, and that file is already a declared role file (no parity edit).
- `BleCompanionTransport` remembers the device from `onScanResult`, so `createBond()` works even before the GATT connection completes; `BondRequestResult` is declared beside `CompanionBondState` to avoid a new covered-prefix file.
- `PrimaryNotificationListener` is a declared `NotificationListenerService` with `@string/notification_listener_label`; without a manifest declaration the system settings screen would list nothing and the row would lead to an empty list.
- Debug seam: `onboarding/OnboardingDemo.kt` (main) is registered by `DebugRideInitializer` from `DebugOnboardingScenario` (debug only) and exposed by the debug manifest export; release has no factory, so no scenario can be rendered.
- Two review patches landed after the first green build: the primary window hides an expired PIN and says «Окно истекло» instead of showing `0:00` with a live PIN; the companion moves to step 4 as soon as a peer is found and disables the bond button with «Ждём ответа основного телефона» instead of claiming the phone is not found.
- Screenshots are taken on `Pixel_9` (API 37): real permission dialog, real `ACTION_REQUEST_ENABLE` dialog, searching, primary window with PIN, and two debug-rendered PIN states (the emulator has no BLE peer).

### Owner-feedback pass (2026-12-13, second round)

- **One reason per state.** Removed every line that repeated the step: companion lost `stateText(pairing)`, `bondText(bond)`, the raw `linkRefusal` line and `shell_placeholder`; primary lost `degradationText`, the raw refusal line and `shell_placeholder`, and its window-state lines (expired / closed / pair-again / foreign peer) moved into `PrimaryNotice`. `CompanionNotice` and `PrimaryNotice` became sealed interfaces with payloads (`WrongPin(attemptsLeft)`, `Pairing(failures)`, `WindowClosed(failures)`), so the single notice line carries the numbers instead of a second line.
- **One theme, one product.** Both pairing screens now run in `VelocompanionTheme` (background `#0B0F0C`, surface `#121814`, accent `#C6FF00`, text `#F2F5EE`, secondary `#A7B3A6`, danger `#FF8A80`), main action accent, secondary outlined, buttons `VeloDimens.ACTION_DP` (48dp) tall. `VeloTokens.kt`, `Theme.kt`, `Contrast.kt`, `PlatformTypeface.kt` mirrored into `primary/.../ui/theme/` and declared in `AppCopyParity.PAIRS`, so drift fails `check`.
- **Insets.** `safeDrawingPadding()` sits outside `verticalScroll`, otherwise a scrolled screen slid under the status bar.
- **Main action follows the step.** `PrimaryButton.primary` is model-owned: while the window is open the accent button is «Открыть настройки Bluetooth», not «Открыть окно сопряжения».
- **Strictly one line per state.** After the first dedup pass a disabled button could still repeat the step's precondition («сначала выдайте разрешения» under a notice that already said the same), so `BlockReason` now holds only the two reasons that add new information (`NeedsPeer`, `NeedsBond`), `PrimaryBlockReason` is gone, and `pinBlockedReason` went with it — the PIN submit button is disabled while `pinEnabled` is false and the notice names the cause. `BlockReason.NeedsLink` was unused after that and removed; the disabled-state tests now assert `disabledReason == null` where the notice covers it.
- **Decision 2026-12-13 — listener access is deferred to E04.** The owner could not install `primary` on a real phone: the installer refuses an APK that declares `NotificationListenerService` (`BIND_NOTIFICATION_LISTENER_SERVICE`), and the platform classifies that as access to sensitive data. The service, its intent filter, `PrimaryNotificationListener`, `AndroidNotificationListenerAccess` and the onboarding row with `ACTION_NOTIFICATION_LISTENER_SETTINGS` are removed from this story; `POST_NOTIFICATIONS` stays. E01-REQ-72/73/74 are therefore *not* satisfied by s06 — the listener, the row and the re-read on resume come back together with the notification pipeline in E04. Nothing in the app can point a rider at a system list that does not contain it.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the staged diff, the manifests and the models directly).

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Primary showed a live PIN with a `0:00` timer after the five-minute window closed, because `PairingCoordinator` expires the window lazily on the next `pair_request` | medium | patch | The state stays `WindowOpen` after `expiresAtMillis`; the UI now swaps to «Окно истекло — откройте его заново» when the monotonic remainder is 0. Re-ran `check test assembleDebug assembleRelease lint`. |
| Companion disabled «Сопрячь телефоны» with «сначала найдите основной телефон» while the phone was already found but the OS had not reported the bond state yet | low | patch | `onServicesDiscovered` sets `Required`/`Bonded`, so `Unknown` lasts a moment after `peerAddress` is set; `currentStep` now advances on `peerAddress != null` and the button reason is `NeedsBond` («Ждём ответа основного телефона»). Covered by a new JVM test. |
| `RuntimePermissions` duplicates permission-name literals instead of `android.Manifest.permission` | false | — | Literals are stable platform strings and keep the whole model JVM-testable; the test asserts exact values, so drift is caught. The manifest declares the same names. |
| `meetsApiFloor` is always true on a device (manifest `minSdk`), so the guard cannot fire on hardware | false | — | INV-11 is a contract the model must hold; the flag is the seam that lets a JVM test prove the stop state. Suppressed `ObsoleteSdkInt` with the reason in place. |
| Owner feedback: three lines under the steps repeated what step 1 and the button already said, and `shell_placeholder` still promised the ride screen in E02 | medium | patch | Removed `stateText`, `bondText`, `degradationText`, `refusal` rendering and `shell_placeholder` from both screens; state lines were folded into the sealed notices. Re-ran all gates and re-shot every screenshot. |
| Owner feedback: pairing screens were light while the ride screen is dark | medium | patch | Both screens moved to `VelocompanionTheme`; theme files mirrored into `primary` and declared in `AppCopyParity.PAIRS`, so `checkAppCopyParity` now covers them. |
| Self-review during that pass: content scrolled under the status bar because `safeDrawingPadding()` sat inside the scroll modifier chain | low | patch | Insets moved outside `verticalScroll` in both screens; re-shot the scrolled primary state. |
| Re-read of the owner's rule "either in the step line or under the button, not both": the disabled buttons still repeated the notice verbatim («сначала выдайте разрешения» under a notice saying permissions are missing, «система уже спрашивает» under a notice saying the system is pairing) | medium | patch | Dropped those reasons from the models and their strings; only `NeedsPeer`/`NeedsBond` remain because they add a precondition the notice does not state. Tests assert the disabled state without a duplicated reason; all gates and screenshots redone. |
| Owner cannot install `primary` on a real phone: the installer refuses because the manifest declares a notification listener | high | patch | Removed the `<service>` with `BIND_NOTIFICATION_LISTENER_SERVICE`, the `PrimaryNotificationListener` class, the `NotificationListenerAccess` helper, the onboarding row, its strings and the parity entry; the decision to return them in E04 is recorded in Implementation Notes. Re-audited debug and release manifests for sensitive declarations: no services, no accessibility, no SMS/CALL_LOG, no `QUERY_ALL_PACKAGES`, `MANAGE_EXTERNAL_STORAGE`, `SYSTEM_ALERT_WINDOW` or `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; `adb install` of both debug APKs succeeds on the emulator. |

## Design Notes

The screen never invents a state: `companionOnboarding(input)` / `primaryOnboarding(input)` return `Unsupported` or `Ready(current, steps, notice, buttons, pin)`. `OnboardingButton` carries `enabled` and `disabledReason`, so a disabled control always has a nearby sentence:

```
PairPhones("AA:BB")   enabled=false  reason=NEEDS_PEER      -> «сначала найдите основной телефон»
PairPhones("AA:BB")   enabled=true                          -> createBond() по нажатию
OpenAppSettings       screen=APPLICATION_DETAILS_SETTINGS   -> навсегда отказано
```

Permission names live in `RuntimePermissions.forBle(BleAccess.SCAN/CONNECT, capabilities)`; the Android gateway and the onboarding model both read that one function, so the tested names are the requested names.

## Verification

**Commands:**
- `.\gradlew.bat check` -- `checkAppCopyParity`, `checkPlatformGuard`, tests green.
- `.\gradlew.bat test` -- count tests from `*/build/test-results/testDebugUnitTest/*.xml`.
- `.\gradlew.bat assembleDebug` -- both debug APKs.
- `.\gradlew.bat assembleRelease` -- release APKs without the debug seam.
- `.\gradlew.bat lint` -- no `NewApi`, no `MissingPermission` errors.
- `adb install -r` both debug APKs on `Pixel_9`, then screenshots of: permissions missing, Bluetooth off, searching, PIN entered, wrong PIN.

**Manual checks:**
- Both screens: every visible button either acts or shows its reason; no dialog exists in the pairing sources.

## 2026-12-14 — после решения OQ-14

- Онбординг больше не объясняет PIN: `E01-REQ-80` снят из контракта истории, вместо него в `invariants` стоит `INV-20` — вторая церемония рядом с системным bond'ом запрещена, а шаг «Подключиться» ведёт только к системному диалогу (R37, R38).
- Скриншоты `companion-04-pin-entered.png` и `companion-05-wrong-pin.png` и строки «PIN entered / wrong PIN» в проверке выше относятся к отменённой PIN-церемонии; при пересборке истории они заменяются на состояние «ждём подтверждения на основном телефоне» (R43).
