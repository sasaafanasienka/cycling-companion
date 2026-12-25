# E06 classic Bluetooth pairing run — 2026-12-25

Follow-up to `evidence/2026-12-25-stand-run/`. The rider approved trying a
classic system Bluetooth pair after the app's LE-first pair left PANU failing
even on a fresh bond. This run shows that the E06 tethering path works on a
classic BR/EDR bond — and records the conditions the product needs to decide
on.

Environment: primary `39b58b73` (Xiaomi 2203129G, Android 14 / API 34) and
companion `b9bd7568` (Redmi 2201117TG, Android 13 / API 33), E06 debug build
0.7.1 / versionCode 20 (`device-inventory.txt`). Both phones unlocked.

## What was done

- System Bluetooth bonds were removed on both phones; the app pair records
  were kept and backed up outside the repository. The primary was made
  discoverable and the companion paired it classically through the system
  Bluetooth UI (primary system code dialog confirmed). Details and the
  resulting BR/EDR-only bond are in `classic-pairing.txt`; post-run bonds are
  in `bonds.txt`.
- Both apps were force-stopped and restarted; they auto-connected on the
  classic bond with their existing pairing records (`bond: есть`,
  `подписка на кадры: есть`; screenshots below).
- The operator enabled system Bluetooth tethering on the primary
  (`mTetherOn: true`) and `Доступ да інтэрнэту` on the companion; PANU
  connected (companion `PanService` state 2; primary PAN device present).

## G8 / E06 results on the classic bond

- With companion Wi-Fi **off**, the OS default network became **Bluetooth
  Tethering** (validated). The companion diagnostics showed
  `Сеть: состояние: up · транспорт: bluetooth` and the journal wrote
  `event=network|state=up|transport=bluetooth` at
  `2026-12-25T11:03:42.068Z` (`companion-network-journal.txt`,
  `companion-diagnostics-up-bluetooth-wifi-off.png`). This is the G8
  tethering path/e06 network state, on real phones.
- Airplane mode on the companion: diagnostics `dropped · none`; journal
  `...|state=dropped|transport=none` at `11:08:58.386Z`
  (`companion-airplane-dropped.png`). After leaving airplane mode the
  companion's «Доступ да інтэрнэту» toggle had reset to off; the operator
  re-enabled it, and the journal showed `no_upstream/none` then
  `up/bluetooth` at `11:10:14.344Z` / `11:10:14.892Z`. The BLE app link
  needed a manual retry (the app showed «Не отвечает…»; restarting both apps
  restored it). So E06's dropped/return state transition is observed, but
  end-to-end recovery after a radio reset required the rider/system steps on
  this ROM.
- With companion Wi-Fi **on**, while the OS still kept the Bluetooth network
  lingering (validated), the app still reported `up · bluetooth`
  (`companion-diagnostics-up-bluetooth-wifi-on-transient.png`, 14:11). The OS
  then removed the Bluetooth network; the journal wrote
  `...|state=up|transport=wifi` at `11:11:58.180Z`, and the app reported
  `up · wifi`. The app can only prefer networks the OS exposes; this ROM
  prefers Wi-Fi and tears the Bluetooth tethering network down when Wi-Fi is
  connected.
- Previously observed on the same phones and still valid (see the earlier
  stand-run evidence): the primary card opens the system tethering screen;
  no application-started SoftAp in `dumpsys wifi`; statically zero forbidden
  tethering/reflection API tokens; the companion no-map hint is the read-only
  «Тетеринг на основном телефоне».
- F-2 (API 26–29 vendor ROMs) is still open: no such device attached. G10 /
  OKR-3 (full discharge) was not run.

## Findings for the owner/product

1. **Pairing order matters on this ROM.** The app's normal onboarding pairs
   over LE; the BR/EDR bond that appeared from that flow consistently failed
   PANU (`BNEP 0x3` / primary `SECURITY_COMPLETE_NEG`), even after a clean
   re-pair through the app. A classic system Bluetooth pair first produced a
   working BR/EDR bond for PANU (this run); the app's existing pairing
   records then worked (the link came up with `bond: есть`). A rider using
   Bluetooth tethering may need classic pairing / pairing guidance; the
   app's pairing flow does not produce a working PANU bond here.
2. **The OS can override the Bluetooth path.** With companion Wi-Fi on, this
   ROM chose Wi-Fi and removed the Bluetooth tethering network; the app's
   preference only applies to networks the OS actually exposes. R25's
   "prefers Bluetooth over any other transport" is implemented in the app's
   preference logic (JVM and briefly on the phone while both were exposed),
   but not enforceable by the app when the OS drops Bluetooth. This affects
   the rider guidance / acceptance of the G8 expectation.
3. **Manual recovery after airplane mode / radio reset.** The companion's
   `Доступ да інтэрнэту` toggle reset to off and the app BLE link needed a
   retry after the airplane-mode cycle. E06's network state transitions were
   observed, but automatic end-to-end recovery cannot be claimed on this ROM.

G8 was executed on the two real phones and the network tethering path was
observed on the classic bond; because of findings 1–3 the overall G8 acceptance
(and rider instructions) is an owner/product decision. F-2 and G10/OKR-3
remain open. The plan stays `in-review`; closing the story/epic is the owner's
decision.

## Files

- `classic-pairing.txt`, `bonds.txt`, `final-state.txt`, `device-inventory.txt`
- `companion-network-journal.txt`
- `companion-diagnostics-up-bluetooth-wifi-off.png`,
  `companion-diagnostics-up-bluetooth-wifi-on-transient.png`,
  `companion-airplane-dropped.png`

## Final state

Tethering off (`mTetherOn: false`), airplane mode off on both phones, Wi-Fi
and Bluetooth on; both apps connected on the classic bond and the companion
on `up · wifi` (`final-state.txt`). No pairing record was erased in this run.
