# E06 s02 stand run — 2026-12-25 (both phones)

A real two-phone run of G8 (partial) on 2026-12-25, plus the status of F-2 and
G10/OKR-3. It is **not** a JVM or emulator check and does **not** close the HITL
items in the plan. The app never raised tethering, a hotspot or a radio; the
operator drove the system settings over `adb` only for the stand procedure.

## Environment

- `adb devices -l` shows both phones: primary `39b58b73` (Xiaomi 2203129G,
  Android 14 / API 34) and companion `b9bd7568` (Redmi 2201117TG, Android 13 /
  API 33) — see `device-inventory.txt`.
- Debug build of the E06 code installed on both with `adb install -r`:
  `com.velocompanion.primary` and `com.velocompanion.companion` 0.7.1
  (versionCode 20). The previous 0.7.0 (19) pairing data was preserved; the
  BLE link came up. Pre-run pairing files were backed up outside the repository.
- The BLE link was live and the companion diagnostics reported
  `bond: есть` (`companion-diagnostics-after-repair.txt` for the final pair).

## G8 — partial; the Bluetooth tethering path did NOT pass

Verified on the phones:

- **Card / navigation.** The primary card «Интернет для руля» explains enabling
  Bluetooth tethering on the primary and its action «Открыть настройки
  тетеринга» opens `com.android.settings/.Settings$TetherSettingsActivity`
  (`g8-guidance.txt`; screenshot `primary-internet-card.png`).
- **Tethering is the rider's/system's.** The operator turned the system
  Bluetooth-tethering switch on; `mTetherOn: true` (`g8-tethering-state.txt`).
  The app itself has no tethering or radio calls.
- **Companion network state.** With tethering on the companion reported
  `up · транспорт: wifi`, not `bluetooth`; the state was already Up from its
  own Wi-Fi and the tethering path never became a validated Bluetooth network
  (`companion-diagnostics-tethering-on.txt`, a tethering-on snapshot before
  the re-pair). After the fresh re-pair `companion-diagnostics-up-wifi.png`
  (and `companion-diagnostics-after-repair.txt`) again show `up · wifi` with
  `bond: есть`. The first `network` journal line is
  `state=up|transport=wifi` (`companion-network-journal.txt`).
- **PANU failure.** The companion's PANU attempts ended with
  `BNEP - Rcvd conn cnf with error: 0x3` and no Bluetooth network; the primary
  side shows `L2CAP ... TERM_W4_SEC_COMP evt: SECURITY_COMPLETE_NEG` and
  `btm_sec_auth_cmpl_evt skipping SDP ...` (`g8-panu-failure-companion.txt`,
  `g8-panu-failure-primary.txt`). It happened repeatedly before the pair reset
  and again on the fresh bond at 13:13 +03. A fresh bond did not change it.
- **Airplane mode on the companion.** Diagnostics showed
  `состояние: dropped · транспорт: none`; the journal wrote
  `...|event=network|state=dropped|transport=none` at
  `2026-12-25T09:45:41.251Z`. After leaving airplane mode the journal shows
  `no_upstream` then `up/wifi` at `09:46:24Z`
  (`companion-network-journal.txt`, `companion-diagnostics-airplane-mode.txt`).
- **SoftAp.** On the primary with tethering on, `adb shell dumpsys wifi` shows
  `Stopped SoftApManagers: 0 total` and no SoftAp tethered/local-only events
  (`g8-softap-dumpsys.txt`). No application-started hotspot.
- **Forbidden APIs.** Static scan of `companion/src/main`, `primary/src/main`
  and `protocol/src/main` for `BluetoothPan`, `TetheringManager`,
  `BluetoothProfile.PAN`, `getDeclaredMethod`: 0 matches (`g8-api-grep.txt`).
  JVM tests are not stand evidence.
- **Companion instruction.** The ride screen shows «Нет карты» and «Тетеринг
  на основном телефоне»; the hint is text and has no tethering/settings action
  (`companion-ride-screen-no-map.png`, `g8-guidance.txt`).

Because the companion never obtained internet over the primary's Bluetooth
tethering (no `up · bluetooth`, no Bluetooth network), **G8 is not passed**.
The card, airplane-mode, SoftAp, API-scan and instruction parts have real-phone
evidence, but E06-REQ-36's intended path is not shown and the G8 item stays
open. The failure is at the OS BR/EDR security / PANU level of this phone pair
and ROM (Android 13 companion + Android 14 primary), not in application code.

## Stand reset and re-pair

With the rider's decision the pair was re-created to rule out a stale BR/EDR
bond: OS Bluetooth bonds were removed on both sides, the app records were
cleared (companion via «Забыть пару»; primary via its pairing store while the
app was force-stopped, because its current state offered only Retry) and the
normal app pairing flow was repeated with the MIUI pairing notification/dialog
confirmation on both phones. The new bonds and the same PANU failure are in
`g8-repair.txt`; the pair works for BLE after the re-pair
(`companion-diagnostics-after-repair.txt`, `primary-link-after-repair.txt`).

## F-2 — still open

No device with API 26–29 is attached; the question "does PANU come up on API
26–29 vendor ROMs without non-public APIs" cannot be answered. This run's PANU
failure was on an API 33 companion with an API 34 primary, so it does not answer
or close F-2 (E06-REQ-42, 43).

## G10 / OKR-3 — not run

No full discharge was started. The G10 condition (tethering active) could not
be met because the Bluetooth tethering path did not come up; there is no
shutdown time to compare with the 4-hour Passable floor and no OKR-3 result.
The companion was at 100 % / AC powered at the inventory snapshot, not from a
battery run. E06-REQ-44..47 and 48 remain open.

## Cleanup / final state

- Tethering off on the primary (`mTetherOn: false`), airplane mode off on both,
  Bluetooth and Wi-Fi restored to their prior on state; both apps in the
  foreground and the fresh pair live (`final-state.txt`).
- The old pair record was replaced by the re-pair (the rider approved this).
  No other user data was deliberately erased; pre-run pairing files are backed
  up outside the repository and are not committed.

## Files

- `device-inventory.txt`, `final-state.txt`
- `companion-network-journal.txt`, `companion-diagnostics-tethering-on.txt`,
  `companion-diagnostics-airplane-mode.txt`,
  `companion-diagnostics-after-repair.txt`, `primary-link-after-repair.txt`
- `g8-guidance.txt`, `g8-tethering-state.txt`, `g8-softap-dumpsys.txt`,
  `g8-api-grep.txt`, `g8-panu-failure-companion.txt`,
  `g8-panu-failure-primary.txt`, `g8-repair.txt`
- `companion-diagnostics-up-wifi.png`, `primary-internet-card.png`,
  `companion-ride-screen-no-map.png`

## HITL still open

- **G8** (E06-REQ-36..41, 48): not passed; Bluetooth tethering/PANU did not
  come up even on a fresh bond.
- **F-2** (E06-REQ-42..43): open; no API 26–29 device attached.
- **G10 / OKR-3** (E06-REQ-44..47, 48): not run.
- The plan stays `in-review`; closing the story/epic is the owner's separate
  decision.
