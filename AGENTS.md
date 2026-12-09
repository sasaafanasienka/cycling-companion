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
