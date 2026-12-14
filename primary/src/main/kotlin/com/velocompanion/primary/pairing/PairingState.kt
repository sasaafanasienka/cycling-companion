package com.velocompanion.primary.pairing

import com.velocompanion.primary.platform.BleAccess

/**
 * What the pairing screen of `primary` shows (R37..R52, INV-5).
 *
 * States are values, not dialogs: the screen draws whatever is here and never
 * blocks the ride. There is no PIN anywhere in this type tree — the only code
 * the rider ever sees is the Android system passkey dialog, which belongs to the
 * OS and is shown on both phones when `createBond()` runs (ADR-006).
 */
sealed interface PairingState {

    /** No link and no wait yet: the rider has not tapped Connect. */
    data object Idle : PairingState

    /**
     * Advertising and waiting for the handlebar phone to connect (R40, R48).
     *
     * [startedAtMillis] is the monotonic start of the rider-facing search, which
     * turns into the explicit empty result after the search timeout (R49).
     */
    data class Searching(val startedAtMillis: Long) : PairingState

    /**
     * A phone on the bars connected over GATT before bonding: show its name and
     * address and offer "Pair" (R41, R42). Bonding is started by the rider's tap,
     * never automatically.
     */
    data class Found(val peer: PairingPeer) : PairingState

    /** `createBond()` was requested: the system passkey dialog is on its way. */
    data class Bonding(val peer: PairingPeer) : PairingState

    /** The OS reports `BOND_BONDED`: waiting for `hello` to check identity (R43). */
    data class Bonded(val peer: PairingPeer) : PairingState

    /** The system refused the bond or the rider cancelled the dialog. */
    data class BondFailed(val peer: PairingPeer) : PairingState

    /**
     * Address and `hello.deviceId` match the record: `ack(ok)` was sent and the
     * stream is open.
     */
    data class Connected(val peer: PairingPeer) : PairingState

    /**
     * The phone on the bars is not the recorded one: another address, another
     * `deviceId`, or both. `ack(5 peer-identity-mismatch)` goes out, no record is
     * created or overwritten, and the screen says "this is another phone".
     */
    data class IdentityMismatch(val peer: PairingPeer) : PairingState

    /**
     * The link is live and the handshake went unanswered: our `hello` was sent
     * and repeated once, and the peer's `hello` did not arrive inside
     * [PairingLimits.handshakeTimeoutMillis].
     *
     * An explicit state with an action instead of a screen that says "checking
     * your phone…" forever.
     */
    data class NoResponse(val peer: PairingPeer) : PairingState

    /**
     * The peer speaks another schema major: `hello` carries no shared range, so
     * `ack(4 version-mismatch)` goes out, no record is written, and the screen
     * says the versions are incompatible (ADR-005).
     */
    data class VersionMismatch(val peer: PairingPeer) : PairingState
}

/** Why pairing is impossible right now — an explicit state, not silence (INV-5). */
sealed interface PairingDegradation {

    /** BLE runtime permissions are missing: name the reason and what is missing. */
    data class PermissionDenied(
        val missing: Set<BleAccess>,
        val reason: String,
    ) : PairingDegradation

    /** Bluetooth is off; nothing advertises and the screen says so. */
    data object BluetoothOff : PairingDegradation

    /** There is no adapter, or the platform cannot advertise. */
    data object BluetoothUnavailable : PairingDegradation
}
