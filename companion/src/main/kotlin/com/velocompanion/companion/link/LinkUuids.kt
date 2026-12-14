package com.velocompanion.companion.link

import java.util.UUID

/**
 * Service and characteristic UUIDs of the BLE link (AD-6, ADR-006).
 *
 * The values are protocol constants, not chance: `primary` advertises the
 * service and `companion` looks for exactly this UUID, so the file must be
 * byte-for-byte identical in both apps (checked by `checkAppCopyParity`).
 *
 * Each characteristic carries only what the contract allows:
 *
 * - [FRAME] — `:protocol` frames; read/write permissions are `ENCRYPTED_MITM`, so
 *   the OS refuses access before the link is encrypted and "first frame before
 *   encryption" is impossible for any app code (INV-12).
 * - [DISCOVERY] — the public version string, read-only and unencrypted
 *   (E01-REQ-42). A client can tell which build it talks to before bonding; it
 *   carries no data, no identity and no secret.
 * - [ANNOUNCE] — what the client says about itself: write-without-response,
 *   payload `[len:u8][name:UTF-8 ≤ 20][deviceId:8][schemaMajor:u8]`, at most one
 *   write per second before the bond and no limit on a bonded peer. The name is
 *   display material; the `deviceId` is the identity the server checks against
 *   the pair record (ADR-006).
 * - [IDENTITY] — the server's answer, read-only and `ENCRYPTED_MITM`:
 *   `[deviceId:8][status:u8][schemaMajor:u8]`. A read has a callback and a
 *   status, a notification does not, so identity travels here and not over the
 *   frame characteristic (ADR-006).
 */
object LinkUuids {

    /** Link service: advertised by `primary`, searched for by `companion`. */
    val SERVICE: UUID = UUID.fromString("5f0c1e01-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** Frame characteristic: written by the client, notified by the server. */
    val FRAME: UUID = UUID.fromString("5f0c1e02-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** What the client says about itself: name, `deviceId` and schema major (ADR-006). */
    val ANNOUNCE: UUID = UUID.fromString("5f0c1e03-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** The server's identity answer: `deviceId`, status and schema major (ADR-006). */
    val IDENTITY: UUID = UUID.fromString("5f0c1e05-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** Public version string, read-only and unencrypted (E01-REQ-42). */
    val DISCOVERY: UUID = UUID.fromString("5f0c1e04-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** Standard CCCD: without it the server sends no notifications. */
    val CLIENT_CONFIGURATION: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** Value of the discovery characteristic: one public string, nothing else. */
    const val DISCOVERY_VALUE: String = "velocompanion/2.0"

    /** Longest name `announce` may carry, in UTF-8 bytes (ADR-006). */
    const val ANNOUNCE_NAME_MAX_BYTES: Int = 20

    /** At most one accepted `announce` write per second (ADR-006). */
    const val ANNOUNCE_MIN_INTERVAL_MILLIS: Long = 1_000L
}
