package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BleAccess

/**
 * What the pairing screen of `companion` shows (R39..R50, INV-5).
 *
 * The states are values, never dialogs: the screen draws whatever is here and
 * the ride screen is never blocked. There is no PIN in this tree and no attempt
 * counter — the only code the rider ever sees belongs to the Android system bond
 * and is drawn by the OS on both phones (ADR-006, R37, R38).
 *
 * The client's half of the order is: [Searching] → [WaitingForBond] (or
 * [BondMissing] when the OS forgot a recorded pair) → [CheckingIdentity] after
 * `BOND_BONDED` → [Connected] once the `IDENTITY` read is ours. [LinkUpNoData]
 * is deliberately a separate sentence: the link works and only the frames do
 * not, and that is not a failed handshake.
 */
sealed interface CompanionPairingState {

    /** Nothing is happening: no search, no link. */
    data object Idle : CompanionPairingState

    /**
     * The rider-facing search is running (R39, R47).
     *
     * [startedAtMillis] is the monotonic start, which turns into the explicit
     * empty result after the search timeout (R49) and restarts on Retry (R50).
     */
    data class Searching(val startedAtMillis: Long) : CompanionPairingState

    /**
     * The handlebar phone reached the primary over GATT and the OS has no bond
     * yet: the rider has to tap "Pair" on the main phone (R42, R43).
     */
    data class WaitingForBond(val peer: PairingPeer) : CompanionPairingState

    /**
     * The OS reports `BOND_BONDED`: the `ANNOUNCE` write and the `IDENTITY` read
     * are on their way, and the verdict has not arrived yet.
     */
    data class CheckingIdentity(val peer: PairingPeer) : CompanionPairingState

    /** The primary's answer is ours: the identity check passed and the link is open. */
    data class Connected(val peer: PairingPeer) : CompanionPairingState

    /**
     * Identity is confirmed but the frame subscription is not: the link works,
     * data does not flow (INV-5).
     *
     * [code] is the GATT status of a refused `CCCD` write, or `null` when the
     * subscription simply never happened inside its window. The screen offers
     * «Повторить подписку» — a different action from «Повторить» — because the
     * pair is not the problem here.
     */
    data class LinkUpNoData(val peer: PairingPeer, val code: Int? = null) : CompanionPairingState

    /**
     * A pair is recorded but the OS has no bond for it — forgotten in the system
     * settings, Bluetooth reset, a reflash. The app never bonds on its own: the
     * screen sends the rider back to the primary's pairing flow (ADR-006).
     */
    data class BondMissing(val peer: PairingPeer) : CompanionPairingState

    /**
     * The phone that answered is not the recorded primary: another BLE address,
     * another `deviceId` in its `IDENTITY`, or both. The record is kept, no data
     * frame is sent, and the screen says "это другой телефон" (INV-20).
     */
    data class IdentityMismatch(val peer: PairingPeer) : CompanionPairingState

    /**
     * The identity operation neither answered nor failed: the write or the read
     * ran out of its five-second window twice.
     *
     * A value instead of a silent wait: the screen offers Retry and "Forget
     * pair", so a lost operation cannot leave the rider in "checking your
     * phone…" forever.
     */
    data class NoResponse(val peer: PairingPeer) : CompanionPairingState

    /**
     * The primary speaks another schema major: its `IDENTITY` (or `hello`) says
     * so, or the characteristic is not there at all. An explicit state instead of
     * a silent idle link (ADR-005).
     */
    data object VersionMismatch : CompanionPairingState
}

/** Why pairing is impossible right now — an explicit state, not an empty screen (INV-5). */
sealed interface CompanionDegradation {

    /** BLE runtime permissions are missing: name the reason and what is missing. */
    data class PermissionDenied(
        val missing: Set<BleAccess>,
        val reason: String,
    ) : CompanionDegradation

    /** Bluetooth is off; nothing is searched and the screen says so. */
    data object BluetoothOff : CompanionDegradation

    /** There is no adapter, or the platform cannot scan. */
    data object BluetoothUnavailable : CompanionDegradation
}
