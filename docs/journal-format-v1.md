# Journal format v1 — session journals of `primary` and `companion`

This is the canonical specification of the local session journal written by
both apps. It lives outside `:protocol` on purpose (`E01-INV-5`): the contract
module has no format, writer or file access. The same golden line
(`wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|event=first_frame|sinceStart=1840|rtt=42`)
is asserted byte-for-byte by the tests of both modules, so the two writers
cannot drift apart without a red test.

The journal records metadata only: event names, identifiers, delays, link
states, frame types and drop counters. It never records notification text,
contact names, coordinates, device addresses, PINs, keys, `proof` values,
tags, player/track metadata or any free text. It is local (INV-6) and is not
telemetry (INV-7): there is no automatic upload and no network destination;
the file leaves the phone only through the tester's manual share action.

## 1. Files and rotation

- Directory: app-private `files/journal/` on each phone (no shared storage).
- File name: `journal-v1-<generation>.log`, `<generation>` is a zero-padded
  six-digit decimal number starting at `000001`, incrementing by one on every
  rotation. The format version `v1` is part of the file name.
- Ring: at most the three newest generation files are kept. Each file is
  limited to `2 MiB` = `2,097,152` bytes.
- One line is appended as UTF-8 bytes, terminated by `\n` (LF), no BOM. When
  the next line would make the current file larger than the limit, a new
  generation file is started instead; the line goes in full into the new file.
  When a fourth generation appears, the oldest generation is deleted.
- A write failure is swallowed: a journal problem must never break the ride.
- Export (manual, tester action): the app concatenates the existing generation
  files in ascending generation order (oldest to newest) into one file under
  the app cache `journal-export/velocompanion-journal-v1-<device>-<UTC>.txt`,
  then shares that file with `Intent.ACTION_SEND` (`text/plain`,
  `EXTRA_STREAM` content URI from `FileProvider`) with
  `FLAG_GRANT_READ_URI_PERMISSION`. No upload target, no `INTERNET` permission,
  no analytics. The export is ordered and readable after the ring rotated past
  its third file; it contains the newest three generations.

## 2. Line grammar

```
wall=<UTC>|mono=<ms>|device=<primary|companion>|session=<16 hex|none>|event=<event>[|k=v...]
```

- Fields are separated by `|`, each field is `key=value`, with no spaces.
- The first five fields are always present in this exact order:
  `wall`, `mono`, `device`, `session`, `event`. Event metrics follow in the
  order given by the event's definition; keys never repeat in one line.
- `wall` is UTC ISO-8601 with milliseconds: `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`.
  It is for the human reading the file only.
- `mono` is the device's monotonic clock in milliseconds
  (`SystemClock.elapsedRealtime()` on Android). It is the only time used for
  measurement.
- `device` is `primary` or `companion`.
- `session` is either:
  - the `16` lowercase hex digits of the 64-bit `sessionId` announced by
    `primary` in `ride_session` (zero-padded, high nibble first, e.g.
    `8f14e45fceea167a`), or
  - `none`, only for link-level lines outside an open ride. Lines with
    `session=none` are excluded from the ride merge.
- `event` and metric values are from the fixed vocabulary below. Values are
  decimal integers or fixed tokens; no user data, no negative sign except
  `offset` (time_sync offset may be negative), no whitespace or `|` inside a
  value. Metric values never contain a newline.

### 2.1 Events and metrics

| `event` | Emitted by | Metrics (in this order) | Meaning |
|---|---|---|---|
| `session_start` | primary | — | new ride session and new id; `mono` is the moment the first telemetry's `sampledAt` counts from |
| `first_frame` | companion | `sinceStart`[, `rtt`] | first `telemetry` of the session on the companion; `sinceStart` = ms since the companion adopted the id; `rtt` = last completed `time_sync` RTT in ms when known |
| `reconnect` | primary | [`sinceStart`] | one line per manual reconnection in a ride (primary's Connect/Retry action while a session is open); automatic restores write none |
| `ride_end` | both | [`sinceStart`] | end of the journal session for that id (primary `ride_control(end)` outgoing/incoming or ride action; companion `ride_control(end)` or a different `ride_session`) |
| `time_sync` | companion | `offset`, `rtt` | one line per completed `time_sync` exchange, plus one carried line per new session when a completed sample from the current link exists before `ride_session`; `offset` = primary clock minus companion clock in ms, `rtt` in ms |
| `link_state` | both | `state`[, `reason`] | `state` ∈ `idle`, `connecting`, `live`, `lost`, `closed`; `reason` for `lost` ∈ `peer_closed`, `connection_failed`, `link_error` |
| `unknown_type`, `bad_version`, `oversize`, `fragment_timeout`, `bad_fragment`, `malformed` | both | `count` | one line per drop; `count` is the cumulative number of that drop in the current journal session (reset on `session_start` on the primary, on adopting a new id on the companion) or since process start outside a ride |
| `filtered` | primary | `count` | one line per notification rejected by the active filter; `count` is cumulative within the open ride (reset on `session_start`) or since process start with `session=none` outside a ride; the line never carries sender, text, filter name or any notification content |
| `frame_gap`, `stale`, `bond_created`, `identity_mismatch`, `unknown_event` | reserved | as defined by the story that emits them | names reserved by the architecture spine; 1.9 emits no such lines |
| `first_draw` | companion | `sinceStart`, `latencyMs` | first ride value drawn on the ride screen for the session; `sinceStart` = ms from adopting the id to that draw, `latencyMs` = that frame's sample-to-draw latency |
| `draw` | companion | `sampleAt`, `drawAt`, `latencyMs` | one line per applied `telemetry` frame drawn; `sampleAt` = the primary `sampledAt` converted to the companion clock with the latest completed `time_sync` offset (`sampledAt - offset`; offset `0` before the first exchange), `drawAt` = the companion `mono` of the draw, `latencyMs = drawAt - sampleAt` (never negative) |
| `position_draw` | companion | `sampleAt`, `drawAt`, `latencyMs` | one line per accepted `position` frame drawn on the map; `sampleAt` = the primary `sampledAt` converted to the companion clock with the latest completed `time_sync` offset (`sampledAt - offset`; offset `0` before the first exchange), `drawAt` = the companion `mono` of the draw, `latencyMs = drawAt - sampleAt` (never negative); no coordinates and no speed |
| `stage` | companion | `from`, `to`, `resident` | one line per speed-stage change; `from`/`to` in `A`, `B`; `resident` is the kind id of the resident drawn at the change (`call`, `notification`, `missed_call`, `media`, `metrics`) |
| `settings` | companion | `key`, `value` | one line per changed rider setting; `key` in `mapTone` (`dark`/`light`), `highContrast` (`on`/`off`), `brightness` (integer 20..100 percent) |
| `overlap` | companion | `cardBottom`, `navTop`, `ratio` | card-overlap measurement at rest, dp from the content top: `navTop` is the map-band top, `cardBottom` the card bottom, `ratio = floor(overlap / bandHeight * 10000) / 10000` written as a four-decimal fixed token (`0.0000`..`1.0000`) |
| `notification_posted` | primary | `kind`, `notifId`, `postedAt` | one line per accepted `posted`, `call` or `missed_call` frame handed to the wire in an open ride; `kind` ∈ `posted`, `call`, `missed_call`; `postedAt` = primary `mono` when the notification appeared (the line's `mono`); no line for `updated`, `removed`, a filtered notification, an own-package notification or outside an open ride |
| `notification_shown` | companion | `kind`, `notifId`, `shownAt` | one line when a notification, call or missed-call card reaches full opacity (`StagePhase.Steady`); `kind` ∈ `posted`, `call`, `missed_call` is the wire-event kind of the card (an ordinary notification card is `posted`); `shownAt` = companion `mono` of full opacity (the line's `mono`); an update of the already steady card writes no new line, a card that returns after preemption writes another shown line |
| `notification_hidden` | companion | `notifId`, `shownAt`, `hiddenAt`, `reason` | one line when a card that had reached full opacity hides; `shownAt` = last shown moment of that visibility episode, `hiddenAt` = companion `mono` of the hide (the line's `mono`), `reason` ∈ `timer` (3 s notification card or 8 s missed card), `swipe`, `removed` (source removal, call ended/removed, or call transformed to missed), `preempted` (a call, a missed call or a newer call/missed replaces a shown card); no line for a card that never reached full opacity and no line after `ride_end` |
| `tap` | companion | `cmdId` | one line per transport command the rider sends in an open ride and the outbound queue accepts; `cmdId` = the `commandId` byte of that `media_command` (decimal `0..255`); no line for a rejected queue entry, a blocked second tap, before `ride_session` or after `ride_end` |
| `applied` | primary | `cmdId` | one line per media command really applied to the notification-bound `MediaController` and `ACK`ed OK in an open ride; `cmdId` = the same `commandId` byte; no line for an unknown, unbound, rejected, non-OK, access-missing or out-of-ride command |
| `network` | companion | `state`, `transport` | one line per network state or preferred-transport change; `state` ∈ `unknown`, `off`, `up`, `no_upstream`, `dropped`; `transport` ∈ `bluetooth`, `wifi`, `none`; `bluetooth`/`wifi` only with `up`, every other state with `none`; outside an open ride `session=none` |

`sinceStart` on the primary is `mono - mono(session_start)`; on the companion it
is `mono - mono(when the id was adopted)`. It is informational; the cross-device
OKR-4 gap is computed from the two files as described in section 3.

The three `notification_*` events are metadata only: their only tokens are the
fixed `kind` and `reason` values above plus the decimal `notifId` and monotonic
timestamps. Sender, notification text, package name, contact name, filter name
or any free text can never enter a line (E04-REQ-127, INV-6). The writers reject
any other `kind`/`reason` and any `notifId` outside `0..65535`. These events are
written only while a ride session is open: they never carry `session=none` and
nothing is written after `ride_end`.

The two media-command events are metadata only: their only token is the decimal
`cmdId` (`0..255`, the protocol `commandId` byte) and the monotonic timestamp;
neither title, artist, player name, package, notification text nor any free
text can enter a line (E05-REQ-73, 74, 82). The writers reject any `cmdId`
outside `0..255`. Both are ride-scoped: they are written only while a ride
session is open and never carry `session=none`; nothing is written after
`ride_end`. `tap` is written after the companion's outbound queue accepted the
`media_command`, and `applied` only after the primary really applied the
command to the notification-bound controller (the same branch that answers an
OK `ack`). Existing v1 events, their order, field layout, golden lines, the file
ring and the export stay byte-identical; the new lines are additive.

The `position_draw` event is metadata only: its only tokens are the decimal
`sampleAt`, `drawAt` and `latencyMs` above. Latitude, longitude, speed,
accuracy, fix flags, the map style, tile keys or any free text can never enter
the line (E03-REQ-74, INV-6). It is ride-scoped like `draw`: the writer needs
an id adopted from `ride_session`, writes nothing without one and never
carries `session=none`; nothing is written after `ride_end`. One line is
written for each accepted `position` frame whose position is drawn on the
map; a position frame received while the screen is off is not drawn or
journaled, and on resume the latest accepted position is drawn and journaled
once. `first_draw` stays a telemetry event; a `position_draw` neither writes
nor replaces it. The line is additive: existing v1 events, their order, field
layout, golden lines, the file ring and the export stay byte-identical
(E03-REQ-72..76).

The `network` event is metadata only: its only tokens are the fixed `state` and
`transport` above. SSID, address, operator, traffic counters, free text or any
network content can never enter the line (E06-REQ-27, INV-6). The writer rejects
any other token pair: `up` carries `bluetooth` or `wifi`, every other state
carries `none`. One line is written for each change of the network state or the
preferred transport, driven by platform network callbacks and never by a timer;
the line is not ride-scoped and carries the open session id or `session=none`.
The event extends v1 additively: existing lines, their order, the file ring and
the export stay byte-identical, and the line adds no third metric. The network
lines record which transport carried the companion during the G10/OKR-3 run;
the JVM fixture proves the line and its tokens, while the real battery result
exists only after the two-phone stand run (E06 s02).

## 3. Session lifecycle and measurement

- `primary` generates a random 64-bit `sessionId` at the start of a ride
  session (ADR-015), writes `session_start` with that `session` and the same
  moment as the first `sampledAt`, and announces it in `ride_session` before
  the first `telemetry` and before every reconnect duplicate. It writes
  `ride_end` with the same `session` on `ride_control(end)` (incoming or
  outgoing) and on stopping the ride. A reconnect in the same ride keeps the
  same `session` and writes no new `session_start`. A new ride, or a
  cold-started primary, gets a new id.
- `companion` adopts the id from `ride_session` and never derives it from the
  pair record, `telemetry`, `time_sync`, clocks or a local counter.
  - `ride_session` with the current id, or an id already adopted in this
    process, is a no-op.
  - `ride_session` with a different new id while a session is open writes
    `ride_end` for the old `session` and opens the new one.
  - The first `telemetry` applied for a session writes `first_frame` once per
    `sessionId` per process. A cold start mid-ride may write a later
    `first_frame` for the same id in the same file; OKR-4 takes the earliest
    `first_frame` per session.
  - When a new id is adopted and the companion already has a completed
    `time_sync` sample on the current link (the initial exchange can complete
    before `ride_session` arrives), it writes one `time_sync` line under the
    new `session` with that latest `offset`/`rtt`; later exchanges write their
    own lines. This keeps short cold-start rides measurable for OKR-4.
  - `telemetry` before `ride_session` is displayed and streamed but not
    journaled; the next telemetry after adopting the id gives `first_frame`.
  - With a v2.0 primary (no `ride_session`) the companion displays and streams
    the ride, writes no ride-scoped journal line and invents no id; link-level
    lines it writes carry `session=none`.
  - `ride_control(end)` writes `ride_end` with the same `session` and closes
    the session; later telemetry is ignored. `ride_control(start)` alone opens
    no journal session; the next new `ride_session` does.
  - `draw`, `position_draw`, `first_draw`, `stage`, `settings` and `overlap`
    are ride-scoped companion events: they are written only while a session id
    adopted from `ride_session` is open. Without an adopted id they are not
    written at all and never carry `session=none`. `first_draw` is written once
    per session per process, immediately before the first `draw` of that
    session; a companion cold start mid-ride may write another `first_draw` for
    the same id. `draw` is written once for each applied frame whose new values
    are drawn; a frame received while the screen is off is not drawn or
    journaled, and on resume the latest received frame is drawn and journaled
    once. `position_draw` mirrors `draw` for the map position: one line per
    accepted position frame drawn, same screen-off rule, never `session=none`
    and never written after `ride_end`.
  - `notification_shown` and `notification_hidden` are ride-scoped companion
    events, written only while a session id adopted from `ride_session` is
    open; they never carry `session=none`. A card reaches full opacity when the
    center stage is `Steady` on that card (after the 120/180 ms entry), not on
    frame arrival. A shown card that hides by timer, swipe, source removal or
    preemption writes exactly one hidden line with the `shownAt` of that
    visibility episode; a card removed while still entering writes neither a
    shown nor a hidden line. Re-showing the same card after preemption writes a
    new shown line. `ride_end` closes the journal session first, so the
    ride-end stage reset writes no hidden line.
- On the primary, `notification_posted` is likewise ride-scoped and is written
  only while `currentSessionId` is open (never `session=none`). It is written
  when an accepted `posted`, `call` or `missed_call` frame is handed to the
  outbound path; repeated `call` ring updates each write their kind `call`
  line, while `updated`, `removed`, filtered events and the primary's own
  package write none.
- `tap` and `applied` are ride-scoped media-command events: `companion` writes
  `tap` only while an id adopted from `ride_session` is open, and `primary`
  writes `applied` only while `currentSessionId` is open. Neither carries
  `session=none`. A command rejected by the outbound queue, a blocked second
  command, an unknown/unbound/refused command, missing listener access and any
  command outside an open ride write nothing. Each line carries only `cmdId`
  and its own `mono`.
- A line outside an open ride (for example a link state before the ride or a
  bond/identity event) carries `session=none` and is not part of the ride
  merge.
- The `network` event is device-level and not ride-scoped: every change of the
  network state or preferred transport writes one line with the open session id,
  or `session=none` outside a ride (E06-REQ-26..28). The initial `unknown`
  before the first platform report is not a change and writes nothing.

### 3.1 Merge and OKR arithmetic

Merge the two exported files by `session` (ignore `session=none` lines and
blank lines). A ride is a `session` that has a `primary` `session_start` line.
Events are ordered after converting `companion` timestamps to the primary
clock: `primary_time = companion.mono + offset`, where `offset` is taken from
the companion's `time_sync` line for that session with the **smallest `rtt`**
(ties: earliest line). `primary` lines already use the primary clock.

- **OKR-1 (rides without a manual reconnect):** a ride counts as having a
  manual reconnect when the primary file has at least one `reconnect` line
  with that `session`. `share = ridesWithoutReconnect / rides * 100`.
  Passable band: at least `80%` when the sample has at least `20` rides.
- **OKR-4 (cold start to first frame):** for every ride with a primary
  `session_start` and a companion `first_frame` and a `time_sync` line for
  that session, use the earliest `first_frame` (smallest companion `mono`):
  `gap_ms = (first_frame.mono + offset) - session_start.mono`.
  `p95` is the nearest-rank percentile: sort the `n` gaps ascending and take
  the value at 1-based rank `ceil(0.95 * n)` (for `n = 20`, the 19th value).
  Passable band: at least `20` cold starts with `p95 <= 4000 ms` (the Good
  minimum, which is the story's acceptance bar); report the Passable `8000 ms`
  band as well. The earliest `first_frame` per session is used after a
  companion cold start.
- **OKR-2 (sample-to-draw p95):** take `latencyMs` from every companion `draw`
  or `position_draw` line of the sample (telemetry sample and position sample
  to draw, PRD OKR-2), sort ascending and use the same nearest-rank p95 as
  above. Passable band: `p95 <= 2000 ms`. The value is already on the
  companion clock (`drawAt - sampleAt`); no merge offset is applied to it.
  `position_draw` is the E03 position event, so OKR-2 is measured by position
  as well as by telemetry; the script also prints the `position_draw`-only
  subset for the E03 stand procedure.
- **OKR-5 (bar command to apply):** for every `(session, cmdId)` that has at
  least one companion `tap` line and at least one primary `applied` line, take
  the earliest companion `tap.mono` and the earliest primary `applied.mono` (a
  repeated key or a cold-start duplicate does not create another sample) and
  compute `gap_ms = applied.mono - (tap.mono + offset)`, where `offset` is the
  session's lowest-RTT `time_sync` offset from above. Sort the `n` gaps
  ascending and take the nearest-rank p95 at 1-based rank `ceil(0.95 * n)` (for
  `n = 20`, the 19th value). Bands: Passable `<= 500 ms`, Good `<= 300 ms`,
  Excellent `<= 150 ms`; an empty sample is not passable. A tap without
  applied, an applied without tap or a complete pair in a session without an
  offset is reported as missing, never invented. Lines on the wrong device or
  with `session=none` are ignored. The JVM fixture and
  `scripts/okr5-journal.ps1` prove the arithmetic; the real G7 sample stays
  open until three players × four commands run on two real phones.
- **First draw budget:** every companion `first_draw.sinceStart` is the delay
  from adopting the session id to drawing the first ride value; the budget is
  `sinceStart <= 8000 ms` per cold start. The fixture/JVM replay proves the
  format and the arithmetic; the real bands come only from the two-phone
  stand sample.
- **OKR-6 (notification appearance to show):** for every
  `(session, kind, notifId)` that has at least one primary `notification_posted`
  line and at least one companion `notification_shown` line, take the earliest
  primary `postedAt` and the earliest companion `shownAt` (smallest companion
  `mono`; a re-show after preemption is not a second sample) and compute
  `gap_ms = (shownAt + offset) - postedAt`, where `offset` is the session's
  lowest-RTT `time_sync` offset from section 3.1. `kind` must match on both
  sides (`posted`, `call` or `missed_call`). Sort the `n` gaps ascending and
  take the nearest-rank p95 at 1-based rank `ceil(0.95 * n)`. Passable band:
  `p95 <= 3000 ms` (Good `<= 2000 ms`, Excellent `<= 1000 ms`); an empty sample
  is not passable. A primary line without a shown line, a shown line without a
  posted line, or a session without an offset is reported as missing, never
  invented. These lines exist only on the two phones; the JVM fixture proves
  the arithmetic. The real G6 sample stays open until it is run on two phones.
- **OKR-7 (bar commands in the pilot):** a ride is a session with a primary
  `session_start` (`session=none` lines are ignored). A ride counts when the
  companion file has at least one `tap` line for that session; E05 s03 writes
  `tap` (with a `cmdId`) when the rider sends a transport command in an open
  ride. The share is `ridesWithBarCommand / rides * 100`; bands are Passable
  `>= 30%`, Good `>= 50%`, Excellent `>= 70%`. The pilot is 5–8 riders for 4
  weeks with local session journals (decision A-10). E05 now emits `tap`; the
  pilot and its real share still stay open until the four weeks have actually
  run. A fixture proves only the arithmetic.
- **OKR-3 (companion screen-on time with tethering):** the G10 run (E06 s02)
  discharges the companion from 100% with the ride layout open, the screen on
  and Bluetooth tethering active, and compares the recorded shutdown time with
  the Passable floor of 4 hours (Good 6, Excellent 8). The `network` lines of
  that run show when tethering was up, so the network's share of the drain is
  visible and kept with the evidence. JVM and emulator checks prove only the
  line and the state machine, never the battery result; the two-phone stand run
  and its record remain open HITL.

The stand sample is the only source of the real bands: 20 rides and 20 cold
starts on the two-phone stand, exported manually from both apps and merged with
the procedure in section 4. JVM fixture tests prove the format and arithmetic;
they are not the stand sample. The notification measurement (G6: OKR-6 p95,
screenshot diff, the calls-only filter) and the four-week OKR-7 pilot procedure
are in `docs/notification-evidence-g6-and-okr7.md`; both are open HITL stand
items until a person runs them on real phones. The media-remote measurement
(G7: three players × four commands, OKR-5 p95 ≤ 500 ms, `dumpsys audio` and
the companion dependency graph) is in
`docs/media-remote-evidence-g7-and-okr5.md`; G7 also remains open until a
person runs it on two real phones.

## 4. Tester export and measurement procedure

1. On the two-phone stand run the 20-ride / 20-cold-start sample. A manual
   reconnection counted by OKR-1 is the primary's Connect/Retry action while
   the ride is active; leave automatic link restores to the companion and do
   not press primary Retry for them. Keep each ride long enough for at least
   one `time_sync` exchange to be tagged with the session (30 s cadence; a
   reconnect forces one), otherwise OKR-4 reports the session as missing an
   offset.
2. On each phone open the app's diagnostics block, tap the journal export
   action and save/share the file with the target of your choice (for example
   save to the computer; no network upload is built in).
3. Run:

   ```
   pwsh scripts/journal-okr.ps1 -PrimaryFile <primary-exported.txt> -CompanionFile <companion-exported.txt>
   ```

   The script prints the merged session count, the OKR-1 share with its
   arithmetic, the OKR-4 gaps, the chosen `time_sync` offsets, the nearest-
   rank p95, and the OKR-2 p95 over `draw` + `position_draw` together with the
   `position_draw`-only subset. File the two exported files per ride and both
   bands with the PR.
4. For OKR-5 / G7 (E05 s03), during an open ride on the two-phone stand perform
   play, pause, next and previous from the companion for each tested player,
   export both journals as above, and run:

   ```
   pwsh scripts/okr5-journal.ps1 -PrimaryFile <primary-exported.txt> -CompanionFile <companion-exported.txt>
   ```

   The script prints the `(session, cmdId)` pairs, the chosen `time_sync`
   offsets, the gaps, the nearest-rank p95, the 500/300/150 ms bands and any
   missing tap/applied/offset entries. Attach both exports and the complete
   output. The same run also checks `dumpsys audio` and the companion
   dependency graph as described in `docs/media-remote-evidence-g7-and-okr5.md`.
