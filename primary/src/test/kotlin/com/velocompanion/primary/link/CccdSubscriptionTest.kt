package com.velocompanion.primary.link

import org.junit.Test
import kotlin.test.assertEquals

/**
 * The `CCCD` value the server reads in `onDescriptorWriteRequest` (INV-5).
 *
 * The callback itself is Android, so the one decision that matters is a value:
 * notifications on (`0x0001`), indications on (`0x0002`) or both are a
 * subscription; `0x0000` and an empty value are its removal.
 */
class CccdSubscriptionTest {

    @Test
    fun `an enable write is a subscription`() {
        assertEquals(CccdSubscription.Subscribed, cccdSubscription(byteArrayOf(0x01, 0x00)))
        assertEquals(CccdSubscription.Subscribed, cccdSubscription(byteArrayOf(0x02, 0x00)))
        assertEquals(CccdSubscription.Subscribed, cccdSubscription(byteArrayOf(0x03, 0x00)))
    }

    @Test
    fun `a clear write removes the subscription`() {
        assertEquals(CccdSubscription.Unsubscribed, cccdSubscription(byteArrayOf(0x00, 0x00)))
        assertEquals(CccdSubscription.Unsubscribed, cccdSubscription(ByteArray(0)))
    }
}
