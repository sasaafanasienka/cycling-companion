package com.velocompanion.companion.link

import com.velocompanion.companion.pairing.PeerBond
import org.junit.Test
import kotlin.test.assertEquals

/**
 * The `CCCD` re-subscription after the bond (ADR-006 step 4, R43).
 *
 * The transition itself lives in the Android transport, which the JVM suite cannot
 * run; the decision it follows is a value, so the two moments that used to lose
 * the subscription are checked here: a bond after the descriptor is known, and a
 * bond that arrives before service discovery has finished.
 */
class BondSubscriptionTest {

    @Test
    fun `a bond with the descriptor known writes the subscription`() {
        assertEquals(
            BondSubscription.Subscribe,
            bondSubscription(bond = PeerBond.BONDED, servicesReady = true, alreadySubscribed = false),
        )
    }

    @Test
    fun `a bond before service discovery defers the subscription instead of dropping it`() {
        // On real phones the passkey can be confirmed faster than the service
        // discovery finishes; the write has to survive that race.
        assertEquals(
            BondSubscription.DeferredUntilServices,
            bondSubscription(bond = PeerBond.BONDED, servicesReady = false, alreadySubscribed = false),
        )
    }

    @Test
    fun `no bond never writes the encrypted descriptor`() {
        assertEquals(
            BondSubscription.None,
            bondSubscription(bond = PeerBond.NONE, servicesReady = true, alreadySubscribed = false),
        )
        assertEquals(
            BondSubscription.None,
            bondSubscription(bond = PeerBond.BONDING, servicesReady = true, alreadySubscribed = false),
        )
    }

    @Test
    fun `a second bond report does not rewrite the subscription`() {
        assertEquals(
            BondSubscription.None,
            bondSubscription(bond = PeerBond.BONDED, servicesReady = true, alreadySubscribed = true),
        )
    }
}
