package com.velocompanion.companion.link

import com.velocompanion.companion.pairing.PeerBond

/**
 * What a bond change means for the frame subscription (ADR-006 step 4).
 *
 * The `CCCD` of the frame characteristic is declared with the same
 * `PERMISSION_READ_ENCRYPTED_MITM` / `PERMISSION_WRITE_ENCRYPTED_MITM` pair as
 * the characteristic itself, so before the bond the OS refuses the write with
 * `GATT_INSUFFICIENT_ENCRYPTION`. That refusal is expected and is not a link
 * error: the subscription has to be *retried* once `BOND_BONDED` arrives, and it
 * is the subscription that turns the link `Live` and lets `hello` leave.
 *
 * The decision is a value instead of an `if` in the callback for one reason: on
 * a real phone the bond broadcast can arrive before service discovery has
 * finished, and a subscription that is silently dropped at that moment is
 * exactly the stall this fixes (both screens waiting, no frame on the wire). The
 * three outcomes are the three real answers, and a JVM test can read them.
 */
enum class BondSubscription {

    /** Nothing to do: there is no bond yet, or the subscription is already in place. */
    None,

    /** Write the `CCCD` now: the link is bonded and the descriptor is known. */
    Subscribe,

    /**
     * Remember the request: the characteristic or its descriptor is not known
     * yet, so the write happens after `onServicesDiscovered` instead of being
     * lost.
     */
    DeferredUntilServices,
}

/**
 * [bond] — the OS bond state of the connected primary.
 * [servicesReady] — the frame characteristic and its descriptor were discovered.
 * [alreadySubscribed] — a `CCCD` write for this link already went through.
 */
fun bondSubscription(
    bond: PeerBond,
    servicesReady: Boolean,
    alreadySubscribed: Boolean,
): BondSubscription = when {
    bond != PeerBond.BONDED -> BondSubscription.None
    alreadySubscribed -> BondSubscription.None
    servicesReady -> BondSubscription.Subscribe
    else -> BondSubscription.DeferredUntilServices
}
