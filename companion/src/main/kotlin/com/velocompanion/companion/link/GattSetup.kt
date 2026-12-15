package com.velocompanion.companion.link

/**
 * The connection setup of the GATT client, one operation at a time (bug 1.11).
 *
 * A GATT client may have only one request in flight. 0.3.7 issued the MTU
 * exchange, the connection-priority request and `discoverServices()` in the same
 * callback; the phones answered by never discovering services, so the identity
 * characteristics were never found and the pair stalled after the bond. The
 * setup is therefore a small state machine: request the MTU first, start service
 * discovery only when the MTU exchange answers (or its bounded timeout expires),
 * retry a refused or unanswered discovery, and ask for the balanced priority only
 * once the services are really known.
 *
 * Pure JVM code: the transport executes the returned actions and feeds their
 * callbacks back in, so the order is covered by the unit tests.
 */
sealed interface GattSetupAction {

    /** Ask the stack for the one MTU exchange of this connection. */
    data object RequestMtu : GattSetupAction

    /** Start service discovery; the callback is answered separately. */
    data object DiscoverServices : GattSetupAction

    /** Ask for the balanced connection priority after the services are known. */
    data object RequestBalancedPriority : GattSetupAction
}

/**
 * Phases of one connection's setup.
 *
 * [Idle] is a fresh connection, [AwaitingMtu] waits for the MTU answer,
 * [Discovering] has issued discovery at least once, [ServicesReady] is the only
 * state in which the transport may use the characteristics, and
 * [DiscoveryFailed] means the retry budget is spent: the identity clock will
 * turn that into the explicit «Не отвечает» state.
 */
class GattSetup(private val maxDiscoveryAttempts: Int = DEFAULT_DISCOVERY_ATTEMPTS) {

    enum class Phase {
        Idle,
        AwaitingMtu,
        Discovering,
        ServicesReady,
        DiscoveryFailed,
    }

    var phase: Phase = Phase.Idle
        private set

    var discoveryAttempts: Int = 0
        private set

    /** `true` once [onServicesDiscovered] reported a successful discovery. */
    val servicesReady: Boolean get() = phase == Phase.ServicesReady

    init {
        require(maxDiscoveryAttempts >= 1) { "maxDiscoveryAttempts must be at least one" }
    }

    /** A GATT connection came up: the MTU exchange is the first request. */
    @Synchronized
    fun onConnected(): List<GattSetupAction> {
        if (phase != Phase.Idle) return emptyList()
        phase = Phase.AwaitingMtu
        discoveryAttempts = 0
        return listOf(GattSetupAction.RequestMtu)
    }

    /** The MTU exchange answered (success or refusal): discovery may start now. */
    @Synchronized
    fun onMtuAnswered(): List<GattSetupAction> = beginDiscovery()

    /**
     * The MTU request was refused or never answered inside its window.
     *
     * MTU is an optimisation; identity does not depend on it. Discovery must not
     * wait forever for an exchange the stack may have silently dropped.
     */
    @Synchronized
    fun onMtuUnavailable(): List<GattSetupAction> = beginDiscovery()

    /**
     * `discoverServices()` was refused, or its callback did not arrive in time.
     *
     * Returns the next discovery action while the budget allows it, and an empty
     * list when the budget is spent. The transport delays a retry before it runs
     * the returned action.
     */
    @Synchronized
    fun onDiscoveryAttemptFailed(): List<GattSetupAction> {
        if (phase != Phase.Discovering) return emptyList()
        if (discoveryAttempts >= maxDiscoveryAttempts) {
            phase = Phase.DiscoveryFailed
            return emptyList()
        }
        discoveryAttempts++
        return listOf(GattSetupAction.DiscoverServices)
    }

    /**
     * The discovery callback arrived.
     *
     * A successful discovery asks for the balanced connection priority and allows
     * the identity surface to be used. A failed callback ends the setup; the
     * transport reports the link as lost as it did before.
     */
    @Synchronized
    fun onServicesDiscovered(success: Boolean): List<GattSetupAction> {
        if (phase != Phase.Discovering) return emptyList()
        if (!success) {
            phase = Phase.DiscoveryFailed
            return emptyList()
        }
        phase = Phase.ServicesReady
        return listOf(GattSetupAction.RequestBalancedPriority)
    }

    /** The link is gone: a later connection starts from the MTU request again. */
    @Synchronized
    fun onDisconnected() {
        phase = Phase.Idle
        discoveryAttempts = 0
    }

    private fun beginDiscovery(): List<GattSetupAction> {
        if (phase != Phase.AwaitingMtu) return emptyList()
        phase = Phase.Discovering
        discoveryAttempts = 1
        return listOf(GattSetupAction.DiscoverServices)
    }

    private companion object {
        /** Initial attempt plus two retries: enough for a busy stack, still bounded. */
        const val DEFAULT_DISCOVERY_ATTEMPTS: Int = 3
    }
}
