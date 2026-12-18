# Notification evidence — G6 and the OKR-7 pilot

Status: **E04 closed on 2026-12-17 at the current evidence level**. The
two-phone stand results and the accepted open items are recorded in
[Stand results — 2026-12-17](#stand-results--2026-12-17) and in the evidence
summaries linked there. The procedures below remain the test plan for any
re-run; a future run is evidence only after a person runs it on real phones.
JVM fixtures, scripts and the emulator prove format and arithmetic only; they
do not prove the two-phone latency, the absence of overlays or the pilot result.

The journal format and the OKR arithmetic are specified in
[`docs/journal-format-v1.md`](journal-format-v1.md). This document is the
tester procedure for:

- **G6** — p95 from `notification_posted` to `notification_shown` at 3 s or
  less, no notification overlay outside the center stage, and «Только звонки»
  passing calls while dropping messages;
- **OKR-7** — the four-week pilot of 5–8 riders measuring the share of rides
  with at least one command from the bars.

## G6 — two phones

### Preparation

- Two real phones (primary in the pocket, companion on the handlebars) with the
  same build installed and the BLE link paired and live. The primary's special
  access to notifications is granted (E04 s01).
- Start a ride on both phones. The companion shows the live ride screen with
  the speed/metrics stage.
- If you collect files over USB, enable USB debugging and check `adb devices`.
  `<serial primary>` and `<serial companion>` below stand for the two serials
  from that output. Journal export itself is the manual **«Поделиться журналом»**
  action in each app's diagnostics block; there is no automatic upload.
- Write down the builds, phone models, Android versions and date in the
  evidence block below. Do not put rider names, notification text, senders or
  contact names into the evidence files.

### G6-A — p95 by journal (`OKR-6`, E04-REQ-124/132)

1. On the two phones run a live ride and let a real sample of notifications /
   calls reach the companion through the center stage. A useful sample is at
   least a handful of events; record the actual sample size, because the
   arithmetic is a nearest-rank p95 (there is no invented minimum in the
   story). Note the primary filter used for this sample.
2. On each phone open the diagnostics block, tap the journal export action and
   save the exported file. Keep the two files as one pair for the sample.
3. Run the notification arithmetic:

   ```powershell
   pwsh scripts/notification-okr.ps1 -PrimaryFile <primary-exported.txt> -CompanionFile <companion-exported.txt>
   ```

   The script prints the notification samples, the chosen `time_sync` offset
   per session, the nearest-rank p95 in ms, PASS/FAIL at `<= 3000 ms`, and
   missing posted/shown/offset entries. Attach the two exported files and the
   complete script output.
4. G6 records the p95 from `postedAt` (primary) to `shownAt` (companion),
   converted with the session's lowest-RTT offset. A p95 above 3 s is a failed
   run, not a rounding note.
5. Use a **session-scoped** sample for OKR-6. A cumulative export can include
   older sessions and notifications accepted before the companion was ready, and
   can therefore produce a historical p95 or `missing notification_shown`; that
   is a journal artifact, not a clean sample.

### G6-B — no overlay (E04-REQ-130)

Use the same or a new short ride. Take a baseline screenshot without a
notification card, then screenshots while a notification card, a call card and
(for completeness) a missed-call card are visible.

```powershell
adb -s <serial companion> exec-out screencap -p > g6-baseline.png
adb -s <serial companion> shell uiautomator dump /sdcard/g6-baseline.xml
adb -s <serial companion> pull /sdcard/g6-baseline.xml g6-baseline.xml
```

Repeat `screencap`/`uiautomator dump` while each card is on screen. Compare the
baseline and card screenshots (any image-diff tool works; for example ImageMagick
`magick compare -metric AE g6-baseline.png g6-card.png g6-diff.png`). The status
bar clock may change between shots; ignore that region.

Expected evidence:

- the changed pixels are confined to the center-stage card rectangle reported
  by the UI dump; the speed, the map band outside that rectangle, the position
  puck and the attribution are not covered or replaced;
- no dialog, toast, snackbar, popup or second notification surface appears;
- the UI dump has one card and one center-stage resident, and `center_stage`
  geometry stays within the E02 27% map-band limit (the card never covers the
  puck or attribution).

Attach the baseline/card screenshots, the diff image, the UI dumps and the
`center_stage` coordinates. This is the screenshot-diff evidence for
E04-REQ-130 (INV-4, INV-18, INV-19). The JVM/emulator card tests are not this
evidence.

### G6-C — «Только звонки» filter (E04-REQ-131)

1. On the primary open the «Уведомления» section and select **«Только звонки»**.
   The companion shows the filter read-only from the next frame.
2. From another phone send a message (an app notification, not a call) to the
   primary. Expected on the companion: no message card, no filtered message
   content anywhere. Expected in the primary journal: the `filtered` cumulative
   count grows and there is no `notification_posted`/`notification_shown`
   sample for that message.
3. Call the primary from another phone (answer or miss it). Expected on the
   companion: the call or missed-call card is shown; the primary journal has
   `notification_posted` with `kind=call` (and/or `kind=missed_call`) and the
   companion journal has the matching `notification_shown` with the same kind.
4. Export both journals for this phase and run:

   ```powershell
   pwsh scripts/notification-okr.ps1 -PrimaryFile <primary-filter.txt> -CompanionFile <companion-filter.txt>
   ```

   The output lists the counts of posted/shown kinds and the primary `filtered`
   count per session. Attach it with the screenshots of the quiet companion
   after the message and the call/missed card, plus both exports. The tester
   asserts the filter result; the script only prints the arithmetic and counts.

Doing the message phase and the call phase as separate rides (or clearly
separated phases of one ride) makes the exported evidence unambiguous.

### G6 evidence block to fill

| Item | Value |
| --- | --- |
| Date / tester | |
| Builds, phones, Android versions | |
| Sample size `n`, filter used for G6-A | |
| p95 (ms), script output attached (yes/no) | |
| Screenshot diff + UI dumps attached (yes/no) | |
| Calls-only: message dropped and `filtered` grew (yes/no) | |
| Calls-only: call passed and `kind=call`/`missed_call` lines present (yes/no) | |
| Remaining stand items carried from s01/s03 (listener install, grant/revoke, three dialers) — open/closed | |

**Status rule:** for a new run this table is filled from the real two-phone run;
a JVM fixture, a script run on synthetic files or an emulator run must not be
recorded as G6. The 2026-12-17 results are in the block below.

## Stand results — 2026-12-17

E04 was closed on 2026-12-17 at the current evidence level; open items are
accepted open, not passed. Evidence: [g6 summary](../_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/evidence/2026-12-17/g6/summary.md),
[s01 summary](../_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/evidence/2026-12-17/s01/summary.md),
[calls summary](../_bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/evidence/2026-12-17/calls/summary.md).

- **4.1 / special access.** `primary` 0.6.0 (17, debug, Obtainium) on Xiaomi
  2203129G / Android 14; the listener is declared and in the system access list.
  On MIUI the top-level list shows `Velocompanion primary` (`app_name`) and the
  declared rider-visible label is on the detail screen — accepted ROM behavior.
  Grant shows «Доступ к уведомлениям есть», revoke shows explicit «Нет доступа к
  уведомлениям» with the reason and one button to settings, and resume re-reads
  the state. The companion has no access-denied card/chip.
- **G6-A.** Controlled 10-notification sample under «Избранные» (`G6Test`):
  gaps 363–455 ms, **p95 455 ms PASS**. The full cumulative export is
  **p95 342047 ms FAIL** with 34 old samples / 6 missing shown — a
  historical/mixed-session artifact, not a clean sample. For OKR-6 use the
  session-scoped sample; do not use the cumulative export.
- **G6-B.** No-overlay **PASS** on the available geometry: 61 556 px changed
  (2.375%), map band content 0 changed px, card bounds `[89,1162][991,1592]`,
  overlap 0.0000; no dialog, toast, snackbar, popup or second surface. The E03
  map is not drawn yet, so the puck and attribution are reserved zones.
- **G6-C.** A message under `calls_only` was filtered (`filtered` 2→3) and
  produced no card — **PASS**. Real calls on Google Dialer (answered + missed)
  produced `kind=call`/`missed_call` lines and cards in the UI dumps; the missed
  card was hidden after 8.001 s; session-scoped 3-sample p95 is **398 ms PASS**.
- **Accepted open items.** The «!» chip visual is not confirmed: at the missed
  moment telemetry was stale and E04-REQ-118 showed «УСТАРЕЛО · N с» (the 8 s
  missed card is confirmed). AOSP/vendor dialers are absent (only Google Dialer
  was tested). The full cumulative p95 FAIL is historical and is not the clean
  sample. OKR-7 remains open after E05: 5–8 riders for 4 weeks, and no `tap`
  writer exists yet.
- New stand observations (GATT notification freeze, listener after force-stop,
  special-access burst, app-pair loss, mixed-session p95, filter `updated` by
  design) are recorded in
  [stand-checks.md](../_bmad-output/initiative-velocompanion/stand-checks.md).

## OKR-7 — four-week pilot

### Sample and prerequisites

- **5–8 riders** for **4 weeks** (decision A-10, E04-REQ-126).
- **E05 media remote commands must exist in the build.** E05 is not started by
  E04; the companion journal has no `tap` writer yet. Until E05 emits a `tap`
  line for a command from the bars, there is nothing for the pilot to count.
- The pilot uses **local session journals only** (primary and companion files
  on each rider's phones). There is no telemetry, upload or central account;
  the tester collects the files manually.
- Assign each rider a neutral label (`R1`…`R8`) outside the journal files. The
  journal itself contains no rider name, notification text or contact data.

### Procedure

1. Recruit 5–8 riders and enroll them for 4 consecutive weeks. Use the same
   agreed build for the pilot and record its version.
2. Each rider uses the companion on the bars and the primary in the pocket for
   their normal rides, with E05 media commands available (play/pause/next/
   previous from the bars). A ride is a session with a primary `session_start`
   line; the companion `tap` line marks a command from the bars.
3. At the end of the 4 weeks, export the primary journal and the companion
   journal from each rider's phones with the manual share action. Keep one
   primary and one companion file per rider; concatenate the primary files into
   one aggregate primary file and the companion files into one aggregate
   companion file (the 64-bit session ids are random, so sessions stay distinct).
4. Run:

   ```powershell
   pwsh scripts/okr7-pilot.ps1 -PrimaryFile <all-primary.txt> -CompanionFile <all-companion.txt> -RiderCount <5..8> -Weeks 4
   ```

   The script prints the number of rides, rides with at least one companion
   `tap`, the share in percent, the 30/50/70% bands and the declared sample
   check (5–8 riders, at least 4 weeks). `RiderCount` and `Weeks` are declared
   by the tester, not proven by the journal; keep the enrollment list with the
   evidence.
5. Attach both aggregate files, the script output, the enrollment count and
   the pilot dates to the story/PR. Record the real share; do not round a pilot
   result into a pass before the 4 weeks have actually run.

### OKR-7 evidence block to fill

| Item | Value |
| --- | --- |
| Pilot dates (4 weeks from/to) | |
| Riders enrolled (5–8) | |
| Build with E05 commands | |
| Rides counted / rides with companion `tap` / share | |
| Script output attached (yes/no) | |
| Journal exports attached (yes/no) | |

**Status rule:** OKR-7 remains an accepted open item of E04. E04 supplies the
journal fields, arithmetic, procedure and scripts only; the pilot cannot start
or close until E05 media commands exist and the four weeks run. A JVM fixture
proves the share arithmetic, not the pilot. The 2026-12-17 stand did not start
the pilot: no `tap` writer exists yet.

### Addendum — 2026-12-18 (E05 s03)

E05 s03 now writes the companion `tap` line (and the primary `applied` line)
with a `cmdId`; the statements above about no `tap` writer describe the E04
baseline and remain the historical record. The OKR-7 pilot itself is still
**open**: it has not run, the four weeks have not elapsed and no rider journals
have been collected. The 5–8 rider / 4-week procedure above is now runnable
with the E05 build; its status rule and evidence block are unchanged.

## Scripts and where they live

- `scripts/notification-okr.ps1` — notification merge/offset/p95 arithmetic
  and G6 counts/filtered evidence; prints a local-only warning.
- `scripts/okr7-pilot.ps1` — OKR-7 share arithmetic with the optional declared
  rider-count/weeks check; prints the open-pilot warning.
- `scripts/journal-okr.ps1` — the existing OKR-1/OKR-4 measurement procedure
  (unchanged).
- `scripts/okr5-journal.ps1` — E05 s03 OKR-5 pair/offset/p95 and G7 journal
  arithmetic; prints a local-only warning. The G7 / OKR-5 two-phone procedure
  is in [`docs/media-remote-evidence-g7-and-okr5.md`](media-remote-evidence-g7-and-okr5.md).

All are local tester tools: they read the two files supplied on the command
line, do not upload or modify them, and print only. The JVM `JournalMeasure`
tests in both apps are the tested proof of the same arithmetic; the scripts are
cross-checked on synthetic fixture files.
