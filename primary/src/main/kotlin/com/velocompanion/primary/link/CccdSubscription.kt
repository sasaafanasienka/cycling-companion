package com.velocompanion.primary.link

/**
 * What one `CCCD` write means for the frame notifications (ADR-006, INV-5).
 *
 * The GATT server sees the descriptor write in `onDescriptorWriteRequest`; that
 * callback is the one fact that says whether the peer is subscribed. The two
 * values are deliberately separate from the Android callback so the JVM suite
 * can prove the reading of both a subscribe and an unsubscribe write without a
 * radio.
 */
enum class CccdSubscription {

    /** The write turns notifications on: the peer subscribed. */
    Subscribed,

    /** The write clears the descriptor (`0x0000`): the peer is not subscribed. */
    Unsubscribed,
}

/**
 * Read the `CCCD` value: notify (`0x0001`), indicate (`0x0002`) or both enable
 * the subscription; `0x0000` and an empty value do not.
 */
fun cccdSubscription(value: ByteArray): CccdSubscription =
    if (value.any { byte -> byte.toInt() != 0 }) {
        CccdSubscription.Subscribed
    } else {
        CccdSubscription.Unsubscribed
    }
