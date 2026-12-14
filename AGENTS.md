<!-- bmad:context -->
<!-- Verified 2026-12-09 against d9a6a76. Managed by bmad-project-context; edits inside this block are replaced on refresh. Keep anything you want preserved outside the markers. -->

## cycling-companion

Velocompanion: an Android companion app that turns an old phone on the handlebars into a bike computer and remote display for the rider's main phone. Kotlin + Jetpack Compose, two apps in one Gradle build, BLE between them. Planning artifacts live in `_bmad-output/`; BMAD agents read `.agents/skills/` and `_bmad/config.toml`.

## Policy

- Never push to `main` and never force-push it — work on a branch and open a PR. Branch protection cannot be enabled on this plan, so this is on you.
- No telemetry, analytics, or crash reporting: rides, notifications, and settings stay on the device.
- Never commit `debug.keystore`, `local.properties`, `*.jks`, or signing keys.

## Where things are

- Planning artifacts and tickets: `_bmad-output/` — read the initiative or ticket file before starting work.
- Product concept: `docs/product-concept.md`.
- No source tree yet: the first story scaffolds `:primary` (main phone — GPS, internet, notifications, media sessions, BLE server, track recording), `:companion` (handlebar screen, map, notification zone, media remote, BLE client), and `:protocol` (shared BLE frame schema).

## Running and verifying

- No Gradle wrapper exists yet, and neither `java` nor `gradle` is on PATH here: the first story adds `gradlew`/`gradlew.bat` (Kotlin DSL) and every later build goes through the wrapper, never a bare `gradle`.
- TODO until the wrapper lands: `gradlew.bat assembleDebug` to build, `gradlew.bat test`, `gradlew.bat lint`; nothing ships to `companion` without running it on a physical device over `adb`.

## Conventions that differ from defaults

- Name the devices `primary` (in the pocket) and `companion` (on the bars) — not main/child, master/slave.
- BLE is the only link: no cloud relay, WebSocket, or Wi-Fi IPC. Every frame goes through `:protocol` with a schema version, never ad-hoc bytes on a characteristic.
- Audio never crosses devices: `companion` sends transport commands and receives track metadata only; playback and headphones stay on `primary`.
- `companion` shows notifications in its dedicated zone only — never as dialogs or overlays over ride data.
- Runtime permissions (BLE scan/advertise, `NotificationListenerService`, notifications) come through onboarding; every feature degrades to an explicit state when denied instead of blocking the ride screen.
- `minSdk` 26 for `companion`, 29 for `primary`; newer APIs need a guarded path.

<!-- /bmad:context -->

## Corrections verified against the architecture spine

Kept outside the managed block so a context refresh does not silently drop them. Sources: `_bmad-output/arch-velocompanion/` (ADR-010, ADR-012, ADR-013) and the PRD decisions of 2026-12-09.

- `NotificationListenerService` is **special access, not a runtime permission**. There is no `requestPermissions` for it: send the rider to `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` and re-check the enabled listener list on resume. Everything else in the permissions list (BLE scan/advertise, notifications) is a real runtime permission.
- **No `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.** It is a restricted permission; the app opens `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` instead and explains why, without declaring it in the manifest.
- **Tethering is owned by the OS and the rider.** Never call `BluetoothPan`, `TetheringManager`, or raise a hotspot from the app; detect a `TRANSPORT_BLUETOOTH` network and guide the rider to the system setting. `BluetoothProfile.PAN` is not in the public SDK.
- **Map tiles never enter `:protocol`.** `companion` fetches them over its own HTTP with a keyed style URL from `local.properties`; the protocol module carries no tile or network payload.
- **Notifications are not banned from overlapping the map — they are banned from being anywhere else.** The rider screen has one center-stage slot with a priority order (call → notification → media → metrics); a card may overlap the 30% map band by at most 27% of its height and never covers the position puck or the attribution. The old wording "never as overlays over ride data" meant "no dialogs, no toasts, no second place to show things", not "keep the map untouched" (decision 2026-12-11, PRD INV-4/INV-18/INV-19, `_bmad-output/initiative-velocompanion/ux-system-companion-screen/`).
- **One thing at a time in the center.** Notification and media card never appear together; the loser is not shown partially, and the player collapses to a strip after 8 s but never disappears on pause — only an ended session or a removed media notification hides it.
- **The notification filter is set on `primary` only.** `companion` displays the current filter read-only; there is no settings frame in protocol v1 and none gets added silently.
- **Releases go to GitHub Releases and nowhere else** (decision OQ-15, 2026-12-14): a release means everything merged into `main`, `versionCode` and the version bumped in `build-logic/.../VeloBuild.kt`, tag `vX.Y.Z`, both APKs attached, release marked latest. Obtainium is the only delivery channel; riders are never told to build it themselves. Use `scripts/release.ps1 X.Y.Z` — it does all four steps and refuses a dirty tree, a wrong branch, or an existing tag.
