# Protocol schema v2 — BLE frame registry

**Schema version:** major 2, minor 1 (`version` = `0x21` for `ride_session`; the ten v2.0 frames keep `0x20`). v2.1 is additive inside major 2: the eleventh type `ride_session` (`0x22`, 12 bytes) was added, and the ten v2.0 layouts, lengths and semantics did not change (ADR-005, ADR-015). V1 (`0x1x`) is not supported: on 2026-12-14 the pairing frames `pair_request`/`pair_reply`/`pair_proof` were removed, which is a breaking change. Removing a type is not additive, so the major was raised instead of the minor (ADR-005).

**Authentication:** the Android system bond (LE Secure Connections); the frame characteristics are declared `*_ENCRYPTED_MITM`. There is no in-app key, no PIN, no pairing window and no `pair_proof` (ADR-006, OQ-14, INV-20).

**Order:** `primary` is the GATT server, `companion` is the GATT client. Before bonding, a `CCCD` subscription and a write to the frame characteristics are refused by the OS; after the bond `companion` subscribes and sends `hello`. Peer identity is checked by the address from the link and by `hello.deviceId`; a mismatch gives `ack(5 peer-identity-mismatch)`.

## Header (4 bytes, every frame)

| Offset | Field | Type | Meaning |
|---|---|---|---|
| 0 | `version` | u8 | high nibble major, low nibble minor; v2.0 = `0x20`, v2.1 = `0x21` (`ride_session` carries `0x21`; the ten v2.0 frames stay `0x20`) |
| 1 | `type` | u8 | frame type from the registry |
| 2 | `seq` | u8 | sender counter, +1 per frame, wraps |
| 3 | `flags` | u8 | b0 `FRAGMENT_START` (frame is a fragment of a series), b1 `FRAGMENT_MORE` (more data follows), b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (a string field was cut at its cap), b5..b7 reserved (read as 0, write 0) |

Multi-byte fields are little-endian. Strings are UTF-8, cut on a code point boundary; lengths are byte counts.

## Registry (11 types)

| Type | Name | Direction | Size | Frequency |
|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | exactly 20 | 1 Hz (R4) |
| `0x02` | `position` | primary → companion | exactly 20 | 1 Hz |
| `0x03` | `ack` | both | 7 | per command |
| `0x04` | `hello` | both | 19 | connect, version change |
| `0x05` | `time_sync` | companion → primary → companion | 12 | 30 s and on reconnect |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | per event |
| `0x11` | `icon` | primary → companion | 40 | once per package |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | on change |
| `0x20` | `media_command` | companion → primary | 6 | per tap |
| `0x21` | `ride_control` | both | 5 | per action |
| `0x22` | `ride_session` | primary → companion | exactly 12 | start of a ride and every new Live (v2.1, ADR-015) |

The ten v2.0 types keep their version byte `0x20`; `ride_session` is the only v2.1 frame and carries `0x21`. Type bytes `0x30..0x32` are retired with v1 and are never reused. There is no pairing frame: pairing is the Android system bond and happens outside `:protocol`.

## Payloads

### `telemetry` (0x01) — 20 bytes

| Offset | Field | Type | Scale |
|---|---|---|---|
| 4–5 | `speed` | u16 | 0.01 m/s |
| 6–9 | `distance` | u32 | meters |
| 10–13 | `elapsed` | u32 | seconds of moving time |
| 14–17 | `sampledAt` | u32 | ms of the primary monotonic clock |
| 18 | `batteryPrimary` | u8 | percent, 255 = unknown |
| 19 | `status` | u8 | b0–b1 `gpsFix` (0 none, 1 2D, 2 3D), b2 `gpsStale`, b3 `rideRunning`, b4–b7 reserved |

Payload is 16 bytes. Average and maximum speed are not carried: average is `distance / elapsed`, maximum is the maximum received `speed`.

### `position` (0x02) — 20 bytes

| Offset | Field | Type | Scale |
|---|---|---|---|
| 4–7 | `lat` | i32 | 1e-7 degrees |
| 8–11 | `lon` | i32 | 1e-7 degrees |
| 12–13 | `speed` | u16 | 0.01 m/s |
| 14 | `accuracy` | u8 | decimeters |
| 15 | `flags` | u8 | b0–b1 `fixQuality` (0 none, 1 2D, 2 3D), b2 `ownFix`, b3 `gapBefore` |
| 16–19 | `sampledAt` | u32 | ms |

Payload is 16 bytes. Altitude and heading are not carried in v2; adding them is a new type, not a grown `position`.

### `ack` (0x03) — 7 bytes

Payload (3 bytes): `[ackedSeq:u8][status:u8][detail:u8]`.

| `status` | Meaning |
|---|---|
| 0 | ok |
| 1 | unknown-command |
| 2 | not-ready |
| 3 | rejected-by-state |
| 4 | version-mismatch |
| 5 | peer-identity-mismatch: the BLE address or `hello.deviceId` does not match the pair record; the stream stays closed and the record is not touched |

Unknown `status` reads as a generic refusal by the caller. No counter is defined for it: a status is not an event, and `DecodeCounters` counts frames, not ack values.

### `hello` (0x04) — 19 bytes

Payload (15 bytes): `[protoMin:u8][protoMax:u8][role:u8][caps:u16][deviceId:8][appVersion:u16]`; `role` 1 primary, 2 companion. Shape is frozen: a new field means a new type. `hello` carries identity (`deviceId`) and version range only; there is no proof in it or beside it.

### `time_sync` (0x05) — 12 bytes

Payload (8 bytes): `[t0:u32][t1:u32]`; companion sends `t0` = its clock, primary replies with `t0` and `t1` = its clock. Clock offset is taken from the exchange with the smallest RTT out of four.

### `notification` (0x10) — bulk ≤ 180 bytes

Payload: `[event:u8][verdict:u8][notifId:u16][iconId:u8][senderLen:u8][sender…][textLen:u8][text…]`; `event` 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call (unknown value reads as `posted`, counted as `unknown_event`); `verdict` is the filter that let it through and the only source of the read-only filter line. Limits: `sender` ≤ 20 bytes, `text` ≤ 96 bytes UTF-8; maximal payload 123, maximal frame 127.

### `icon` (0x11) — 40 bytes

Payload (36 bytes): `[iconId:u8][packageDigest:u16][format:u8][32 × 16×16 1bpp]`; `format` 1. Sent once per package.

### `media_metadata` (0x12) — bulk ≤ 180 bytes

Payload: `[state:u8][playerLen:u8][player…][titleLen:u8][title…][artistLen:u8][artist…]`; `state` 1 playing, 2 paused, 3 none; limits `player` ≤ 48, `title` ≤ 48, `artist` ≤ 32 bytes UTF-8; maximal payload 132, maximal frame 136.

### `media_command` (0x20) — 6 bytes

Payload (2 bytes): `[command:u8][commandId:u8]`; `command` 1 play, 2 pause, 3 next, 4 previous.

### `ride_control` (0x21) — 5 bytes

Payload (1 byte): `[action:u8]`; 1 start, 2 pause, 3 resume, 4 end. Direction is both: `companion` sends 1–4 from the ride screen, `primary` sends 4 from the foreground-service action "End ride".

### `ride_session` (0x22) — 12 bytes

Payload (8 bytes): `[sessionId:u64]`, little-endian. Version byte is `0x21`. Direction is `primary → companion` only; the queue class is CONTROL and the frame needs no `ack`. `sessionId` is a random unsigned 64-bit value generated once by `primary` at ride-session start (`SecureRandom` in app code, never in `:protocol`); it is not derived from the pair record, telemetry, `time_sync`, a clock or a local counter, and it is not a security token (authentication stays the system bond). It is sent after identity is confirmed and the link is `Live`, before the first `telemetry` of a ride and before the reconnect duplicate `telemetry`/`position` on every new live link. A repeat with the same value is a no-op; a refused CONTROL enqueue stays pending at the producer and is retried. A v2.0 receiver drops `0x22` as an unknown type with `unknown_type`; a v2.1 primary sends it only when the negotiated range includes 2.1. `hello` advertises `2.0..2.1` so v2.0 peers negotiate effective 2.0 and receive no `ride_session`.

## Sizes and fragmentation

Bulk frames and their maximums: `media_metadata` payload 132 / frame 136 / 10 fragments at MTU 23; `notification` payload 123 / frame 127 / 9 fragments; `icon` payload 36 / frame 40 / 3 fragments. No frame exceeds 180 bytes.

Fragmentation: at `attPayload = mtu − 3` (20 at MTU 23), a bulk frame larger than `attPayload` is cut into frames of at most `attPayload` bytes. Six of those bytes are overhead: the 4-byte common header and the 2-byte fragment header `[messageId:u8][fragmentIndex:u8]`; the data chunk is therefore `attPayload − 6` = 14 bytes at MTU 23. `FRAGMENT_START` is set on **every** fragment; `FRAGMENT_MORE` only where more data follows. Reassembly is keyed by `(type, messageId)` with a 400 ms timeout; an incomplete series is dropped whole. At most 16 fragments.

Fragment routing on receive: `(START=0, MORE=0)` is a whole frame, decode it; `(1,1)` add and wait; `(1,0)` add, assemble, decode; `(0,1)` is invalid — drop it and count `bad_fragment`.

## Versions and unknown frames

- `version` is in every frame; a frame whose first byte is not `0x2x` is dropped as `bad_version`/`UnsupportedVersion`.
- Within major 2, new types, new values of enumerable fields and new `flags` bits are additive. v2.1 is such an addition: it adds `ride_session` (`0x22`) and leaves the ten v2.0 frames at `0x20`. A new `event` value reads as `posted`; whether the reader journals that is app-side, the codec defines no counter for it.
- A v2.0 receiver accepts major 2 and drops `ride_session` as an unknown type (`unknown_type`); a v2.1 receiver decodes both v2.0 (`0x20`) and v2.1 (`0x21`) frames. New builds advertise `2.0..2.1` in `hello`; with a v2.0 peer (`2.0..2.0`) the effective version is 2.0 and no `ride_session` is sent.
- An unknown type is dropped and counted as `unknown_type`; an unknown major triggers at most one `hello` per peer per 5 s (the limiter) and then the explicit "versions incompatible" state.
- A removed type is a breaking change: bump the major, keep the type byte retired.

## Drop counters

Every drop is a value, not an exception, and moves exactly one counter of `DecodeCounters`: `unknown_type`, `bad_version`, `oversize`, `malformed`, `fragment_timeout`, `bad_fragment`. A frame never reaches business logic without a recognised version.
