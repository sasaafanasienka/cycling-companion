# Media-remote evidence — G7 and OKR-5

Status: **E05 s03 supplies the journal lines, OKR-5 arithmetic, scripts and
this procedure only.** G7 and the four-week OKR-7 pilot remain **open HITL
stand items** until a person runs them on real phones. JVM fixtures, the
emulator and script output prove format and arithmetic only; they are not G7,
not an OKR-5 stand sample and not the pilot.

The journal format and the OKR arithmetic are specified in
[`docs/journal-format-v1.md`](journal-format-v1.md). This document is the
tester procedure for:

- **G7** — three popular players × play/pause/next/previous, p95 from companion
  `tap` to primary `applied` ≤ 500 ms by journal, no companion audio-focus
  request in `dumpsys audio`, and no `androidx.media` in the companion
  dependency graph;
- **OKR-5** — the same p95 arithmetic, Passable ≤ 500 ms, Good ≤ 300 ms,
  Excellent ≤ 150 ms;
- **OKR-7 reminder** — the four-week, 5–8 rider pilot is still open and is
  counted only from the rider journals.

## G7 — two phones

### Preparation

- Two real phones (primary in the pocket, companion on the handlebars) with the
  same E05 build installed and the BLE link paired and live. The primary's
  special access to notifications is granted (E04 s01), so a media notification
  can own the bound `MediaController`.
- Start a ride on both phones and keep it open for the whole run. `tap` and
  `applied` are ride-scoped: no open ride means no line.
- Install/choose **three popular media players** on the primary and record
  their names and versions. Playback must expose an active media notification;
  a player that owns no active media notification is the honest «Нет активного
  плеера» path, not a G7 result. Confirm one active media notification at a
  time and no companion session list.
- If you collect files over USB, enable USB debugging and check `adb devices`.
  `<serial primary>` and `<serial companion>` below stand for the two serials
  from that output. Journal export is the manual **«Поделиться журналом»**
  action in each app's diagnostics block; there is no automatic upload.
- Write down the builds, phone models, Android versions, player names/versions
  and date in the evidence block below. Do not put rider names, track titles,
  artist names, notification text or contact names into the evidence files.

### G7-A — three players × four commands, p95 by journal

1. For each of the three players, start playback on the primary and confirm
   that its media notification is the active one on the companion.
2. From the companion full media card send **play, pause, next and previous**
   (one command at a time, waiting for the button to unblock). Repeat commands
   enough to get a useful sample per session; record the actual `n` — it is a
   nearest-rank p95 and the story sets no minimum sample size.
3. On each phone open the diagnostics block, export the journal and keep the
   two files as one pair for the sample. A cumulative export can include older
   sessions, so use the **session-scoped** sample for the arithmetic (and
   report any old mixed-session artifacts separately).
4. Run the OKR-5 arithmetic:

   ```powershell
   pwsh scripts/okr5-journal.ps1 -PrimaryFile <primary-exported.txt> -CompanionFile <companion-exported.txt>
   ```

   The script prints the `(session, cmdId)` pairs, the chosen lowest-RTT
   `time_sync` offset per session, the gaps in ms, the nearest-rank p95,
   PASS/FAIL at `<= 500 ms`, the Good `<= 300 ms` / Excellent `<= 150 ms` bands
   and any missing tap/applied/offset entries. Attach both exports and the
   complete output.
5. G7 passes only when the three players × four commands were actually run on
   two real phones and the resulting p95 is `<= 500 ms`. A p95 above 500 ms is
   a failed run, not a rounding note. If a pair has no `tap` or no `applied`,
   report it as missing and do not invent a gap; use a session with a complete
   pair and a `time_sync` offset.
6. Note that a `tap` is written only after the outbound queue accepted the
   command, and `applied` only after the primary applied it to the bound
   notification-owned controller. A command that the player/OS rejects is not
   `applied`; that is evidence for the player's behavior, not a fabricated
   latency sample.

### G7-B — companion audio focus (`dumpsys audio`)

While the ride is open and the media card is active, capture the companion's
audio state:

```powershell
adb -s <serial companion> shell dumpsys audio > g7-audio-companion.txt
Select-String -Path g7-audio-companion.txt -Pattern 'velocompanion|Audio Focus|audio focus'
```

Expected: no audio-focus request / focus stack entry belonging to the
companion package (`com.velocompanion.companion`). Record the relevant excerpt
or the empty result in the evidence block. The companion has no audio stack,
`MediaController`, `androidx.media` or session list by contract (INV-3,
E05-REQ-37..39); this is the real-phone check of that contract. The JVM source
audit (`MediaSourceAuditTest`) is not a substitute for this dumpsys output.

### G7-C — companion dependency graph

```powershell
.\gradlew.bat :companion:dependencies > g7-companion-dependencies.txt
Select-String -Path g7-companion-dependencies.txt -Pattern 'androidx\.media'
```

Expected: no `androidx.media` entry in the companion graph (no match). Attach
the dependency file/output and the grep result. The Gradle check is a build
fact, not a phone check; it is still required for G7 (E05-REQ-79).

### G7 evidence block to fill

| Item | Value |
| --- | --- |
| Date / tester | |
| Builds, phones, Android versions | |
| Three players (name / version / active media notification seen) | |
| Commands run per player (play / pause / next / previous) | |
| OKR-5 pairs `n`, p95 ms, band | |
| `scripts/okr5-journal.ps1` output attached (yes/no) | |
| Session-scoped journal exports attached (yes/no) | |
| `dumpsys audio` attached; companion audio-focus request absent (yes/no) | |
| `:companion:dependencies` output attached; `androidx.media` absent (yes/no) | |
| F-4 open question: `EXTRA_MEDIA_SESSION` / media notification on Android 13+ answered (yes/no/notes) | |

**Status rule:** a JVM fixture, a script run on synthetic files, an emulator
scenario or a source scan never fills this table as G7. Only the real two-phone
run does. Until then G7 stays an accepted open HITL item.

## OKR-5 — arithmetic and bands

- Key: `(session, cmdId)`; the companion `tap` and primary `applied` lines must
  carry the same session and `cmdId`. Companion time is converted with the
  session's lowest-RTT `time_sync` offset:
  `gap_ms = applied.mono - (tap.mono + offset)`.
- Earliest `tap` and earliest `applied` per key are used; a duplicate key does
  not add a sample. Only complete pairs are counted. A tap without applied, an
  applied without tap or a complete pair without an offset is reported as
  missing, never invented. `session=none` and wrong-device lines are ignored.
- `n` gaps are sorted ascending; the p95 is the nearest-rank value at 1-based
  rank `ceil(0.95 * n)` (for `n = 20`, the 19th value). Bands: Passable
  `<= 500 ms`, Good `<= 300 ms`, Excellent `<= 150 ms`. An empty sample is not
  passable.
- The JVM tests `JournalMeasureTest` in both apps and `scripts/okr5-journal.ps1`
  on fixtures prove the arithmetic; the real G7 sample is the only source of
  the actual p95. The script is a local tester tool: it reads the two supplied
  files, prints only and does not upload or alter them.

## OKR-7 — the four-week pilot stays open

E05 s03 now writes the companion `tap` line, so the OKR-7 count can finally
run. The pilot itself is **not** started or closed by this story:

- **5–8 riders** for **4 weeks** (decision A-10).
- Use the E05 build; each rider's normal rides with the companion on the bars
  and the primary in the pocket.
- At the end, export the primary and companion journals per rider, concatenate
  the primary files and the companion files, and run
  `scripts/okr7-pilot.ps1 -PrimaryFile <all-primary.txt> -CompanionFile <all-companion.txt> -RiderCount <5..8> -Weeks 4`.
- The share is the rides with a primary `session_start` and at least one
  companion `tap` over all rides; bands are Passable `>= 30%`, Good `>= 50%`,
  Excellent `>= 70%`. Rider count and weeks are tester declarations, not
  journal evidence. Keep the enrollment list with the files.
- The full procedure and evidence block remain in
  [`docs/notification-evidence-g6-and-okr7.md`](notification-evidence-g6-and-okr7.md);
  G6 history there is E04's and is not rewritten here. JVM, emulator and
  fixture results do not close the pilot.

## Scripts and where they live

- `scripts/okr5-journal.ps1` — OKR-5 pair/offset/p95/bands and missing-data
  output with a local-only G7 warning; does not alter files.
- `scripts/okr7-pilot.ps1` — OKR-7 share arithmetic and optional declared
  rider-count/weeks check; prints the open-pilot warning.
- `scripts/notification-okr.ps1` — G6 notification arithmetic (E04, unchanged).
- `scripts/journal-okr.ps1` — OKR-1/OKR-4 measurement (unchanged).

All are local tester tools: they read the files supplied on the command line,
print only, and have no network or upload path. The JVM `JournalMeasure` tests
in both apps are the tested proof of the same arithmetic; the scripts are
cross-checked on synthetic fixture files.
