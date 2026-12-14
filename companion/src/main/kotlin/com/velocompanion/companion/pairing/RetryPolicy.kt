package com.velocompanion.companion.pairing

/**
 * What Retry does to the current link (R50, INV-5).
 *
 * Retry is the rider's way out of every dead end of the pairing screen, so it
 * cannot be a button that quietly does nothing: a diagnosis that the link itself
 * can never clear — another phone, an incompatible build, an unanswered
 * handshake — has to cost a fresh connection, while an honest search timeout
 * keeps the link that is already there.
 *
 * The decision is a value here, and not an `if` inside the graph, for one
 * reason: it is the part that used to be wrong and it is testable on the JVM.
 */
enum class RetryAction {

    /** A live link with a search window only: the radio stays as it is. */
    KeepLink,

    /** The current link is dropped and a new one is opened. */
    ReopenLink,
}

/**
 * [live] — the transport reports [com.velocompanion.companion.ble.LinkState.Live].
 *
 * A live link whose diagnosis lives in the identity exchange is worthless: the
 * primary has already refused this phone or stopped answering, so Retry has to
 * start from a new connection. Anything else — no link, a hung scan, a search
 * that found nothing — reopens nothing that works and simply searches again.
 *
 * [CompanionPairingState.LinkUpNoData] is not here: the pair is fine and only
 * the frame subscription is missing, so that state offers «Повторить подписку»
 * instead of a reconnection.
 */
fun retryAction(live: Boolean, state: CompanionPairingState): RetryAction = when {
    !live -> RetryAction.ReopenLink
    state is CompanionPairingState.IdentityMismatch -> RetryAction.ReopenLink
    state is CompanionPairingState.NoResponse -> RetryAction.ReopenLink
    state is CompanionPairingState.VersionMismatch -> RetryAction.ReopenLink
    state is CompanionPairingState.LinkUpNoData -> RetryAction.KeepLink
    else -> RetryAction.KeepLink
}
