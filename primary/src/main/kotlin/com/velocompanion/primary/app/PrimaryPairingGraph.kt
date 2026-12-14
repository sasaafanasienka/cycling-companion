package com.velocompanion.primary.app

import android.content.Context
import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.link.BlePrimaryTransport
import com.velocompanion.primary.link.LinkSlot
import com.velocompanion.primary.link.LinkStartResult
import com.velocompanion.primary.pairing.DiagnosticHandshake
import com.velocompanion.primary.pairing.GatedSender
import com.velocompanion.primary.pairing.PairingCoordinator
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.pairing.PeerBond
import com.velocompanion.primary.pairing.primaryRequiredPermissions
import com.velocompanion.primary.platform.AndroidBluetoothStatusSource
import com.velocompanion.primary.platform.AndroidPairingRecordStore
import com.velocompanion.primary.platform.AndroidPermissionGateway
import com.velocompanion.primary.platform.AndroidPlatformCapabilities
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.DeviceIdentity
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.SystemMonotonicClock
import com.velocompanion.protocol.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Manual container of the `primary` device link (ADR-014).
 *
 * It assembles exactly what this flow needs: the pairing machine, the GATT
 * transport in [LinkSlot], the data gate and the platform implementations. The
 * ride session, the journal and the foreground service arrive in later stories.
 *
 * The stream is one-way and serialised: `transport.incoming` → [PairingCoordinator]
 * → answers into one outbound channel → a single sender → `transport.send`. One
 * channel rather than a coroutine per batch, so `hello` and `ack` cannot overtake
 * each other and the handshake cannot fall apart.
 *
 * Advertising policy (AD-10): while the service is alive and there is no link,
 * `primary` advertises, but never more than once per
 * [com.velocompanion.primary.pairing.PairingLimits.advertisingRestartMillis]. After
 * a lost link it initiates nothing else — the companion is the GATT client and
 * connects on its own; we only keep the door open, with Bluetooth off meaning no
 * advertisement at all and an explicit screen state.
 */
class PrimaryPairingGraph(context: Context) {

    private val appContext: Context = context.applicationContext
    private val clock = SystemMonotonicClock
    private val capabilities = AndroidPlatformCapabilities(appContext)
    private val permissions = AndroidPermissionGateway(appContext, capabilities)
    private val bluetooth = AndroidBluetoothStatusSource(appContext)
    private val store = AndroidPairingRecordStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val linkSlot = LinkSlot<BlePrimaryTransport>()
    private val outbound = Channel<Frame>(capacity = OUTBOUND_CAPACITY)

    private val _linkRefusal = MutableStateFlow<LinkStartResult.Refused?>(null)
    private val _linkStage = MutableStateFlow<LinkState>(LinkState.Idle)

    /**
     * Why the link did not start; `null` when the last attempt worked or none ran.
     *
     * The refusal carries the `AdvertiseCallback` code: the screen distinguishes
     * «слишком много реклам» from an internal failure by it, and the diagnostics
     * block prints the number (R41, R42).
     */
    val linkRefusal: StateFlow<LinkStartResult.Refused?> = _linkRefusal.asStateFlow()

    /** Link stage for the diagnostics line: advertising, connected or stopped. */
    val linkStage: StateFlow<LinkState> = _linkStage.asStateFlow()

    /** The pairing machine: identity, bond state and the data gate. */
    val coordinator = PairingCoordinator(
        localDeviceId = DeviceIdentity(appContext).deviceId(),
        store = store,
    )

    private var watchJob: Job? = null
    private var senderJob: Job? = null
    private var advertisingJob: Job? = null
    private var handshakeJob: Job? = null

    /** 	rue once the rider tapped Connect: only then does a lost link re-advertise. */
    private var searchOpen: Boolean = false

    /** Platform capabilities: API floor and permission requirements (ADR-011). */
    val platformCapabilities: PlatformCapabilities get() = capabilities

    /** Permission names step 1 asks for. */
    fun onboardingPermissions(): List<String> = primaryRequiredPermissions(capabilities)

    /** Which runtime permissions are missing right now. */
    fun missingPermissions(): List<String> = permissions.missing(onboardingPermissions())

    /** Adapter state right now: step 2 is recomputed on every return. */
    fun bluetoothStatus(): BluetoothStatus = bluetooth.status()

    /** Monotonic milliseconds, the only clock the search window uses. */
    fun nowMillis(): Long = clock.nowMillis()

    /** `true` when a pair record exists; the screen uses it for "Forget pair". */
    fun pairKnown(): Boolean = coordinator.pairRecord() != null

    /**
     * The address the pair record holds, for the diagnostics line.
     *
     * A stale address here is exactly what the rider needs to see when the bars
     * never appear: it explains why the phone on the bars cannot recognise us.
     */
    fun recordedAddress(): String? = store.load()?.peerAddress

    /**
     * Check the platform and prepare the sender; called from the Activity.
     *
     * Advertising does **not** start here: R40 and the step-3 text both say the
     * radio comes up on the rider's tap, and a screen that says "press Connect"
     * while already advertising would be lying. The door opens in [connect].
     */
    fun start() {
        refreshPlatformStatus()
        startSender()
    }

    /** Re-read the platform after returning from a settings screen. */
    fun refresh() {
        refreshPlatformStatus()
    }

    /**
     * The rider tapped Connect (R39, R40): start the rider-facing search and
     * advertise. Returns `false` when the platform refuses; the screen shows the
     * reason instead of a dead button.
     */
    fun connect(): Boolean {
        refreshPlatformStatus()
        startSender()
        val started = coordinator.startSearch(clock.nowMillis())
        if (started) {
            searchOpen = true
            maybeOpenLink()
        }
        return started
    }

    /**
     * The rider tapped the found device (R42): open the system bond dialog on our
     * side. Nothing calls this automatically.
     */
    fun requestBond(): Boolean {
        val peer = coordinator.connectedPeer ?: return false
        if (!coordinator.onBondRequested()) return false
        val link = linkSlot.link ?: return false
        if (!link.requestBond()) {
            coordinator.onBondChanged(peer.address, PeerBond.NONE)
            return false
        }
        return true
    }

    /**
     * The rider tapped Retry after an empty result or out of a diagnosis (R50).
     *
     * A silent peer on a live link is not cured by waiting, but dropping the link
     * from this side would leave the bars with nothing to reconnect to (story 5):
     * one fresh `hello` is the honest retry there. Everything else — no link, a
     * hung search, a search that found nothing — simply searches again.
     */
    fun retry(): Boolean {
        refreshPlatformStatus()
        startSender()
        searchOpen = true
        val link = linkSlot.link
        val live = link != null && link.state.value is LinkState.Live
        if (live && coordinator.state.value is PairingState.NoResponse) {
            enqueue(coordinator.restartHandshake(clock.nowMillis()))
            return true
        }
        if (!coordinator.retry(clock.nowMillis())) return false
        if (link == null) maybeOpenLink()
        return true
    }

    /**
     * The rider tapped "Forget pair" (ADR-006).
     *
     * A return to the start, not a retry: the record goes, the link is closed and
     * advertising stops, so nothing is left running. No `hello` is sent and
     * nothing restarts by itself — the screen falls back to the «Подключиться»
     * step, and the next attempt begins only when the rider taps it again.
     */
    fun forgetPair() {
        refreshPlatformStatus()
        coordinator.forgetPair()
        searchOpen = false
        advertisingJob?.cancel()
        advertisingJob = null
        watchJob?.cancel()
        watchJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        val link = linkSlot.link
        if (link != null && linkSlot.release(link)) {
            // Synchronously: a server left alive would keep advertising and could
            // deliver a `Live` after the state was reset.
            link.stop()
        }
        _linkStage.value = LinkState.Closed
    }

    /** Seconds of the running handshake, or `null` when nothing is being checked. */
    fun handshakeSeconds(): Long? = coordinator.handshakeSeconds(clock.nowMillis())

    /**
     * The facts the «Рукопожатие» diagnostics row prints (INV-5).
     *
     * Read from the model and the link, never guessed by the screen: the rider
     * sends one screenshot, so the row has to answer «ушёл ли `hello`, ответил ли
     * руль, есть ли bond и есть ли подписка» on its own.
     */
    fun handshakeDiagnostics(): DiagnosticHandshake = DiagnosticHandshake(
        helloCount = coordinator.helloSendCount,
        acknowledged = coordinator.isIdentityConfirmed,
        bonded = linkSlot.link?.bond?.value == PeerBond.BONDED,
        subscribed = coordinator.isLinkLive,
    )

    /** Close the link and the scope; the Activity calls this from `onDestroy`. */
    fun stop() {
        advertisingJob?.cancel()
        advertisingJob = null
        watchJob?.cancel()
        watchJob = null
        senderJob?.cancel()
        senderJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        searchOpen = false
        val link = linkSlot.link
        if (link != null && linkSlot.release(link)) {
            // Synchronously, before the scope dies: otherwise advertising could
            // outlive the Activity.
            link.stop()
        }
        outbound.close()
        scope.cancel()
    }

    private fun refreshPlatformStatus() {
        coordinator.onPlatformStatus(
            permissions = permissions.bleAccess(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT)),
            bluetooth = bluetooth.status(),
        )
    }

    private fun startSender() {
        if (senderJob != null) return
        senderJob = scope.launch {
            for (frame in outbound) {
                // One gate for every frame: a closed identity gate means the frame
                // does not reach the transport at all (ADR-006).
                val link = linkSlot.link ?: continue
                GatedSender(coordinator, link).send(frame)
            }
        }
    }

    /**
     * Advertise now if allowed: no link, no platform block, and the restart
     * interval has passed (AD-10). Otherwise schedule one for later.
     */
    private fun maybeOpenLink() {
        if (!searchOpen) return
        if (linkSlot.link != null) return
        if (coordinator.degradation.value != null) return
        val now = clock.nowMillis()
        val wait = coordinator.millisUntilAdvertisingAllowed(now)
        if (wait > 0L) {
            scheduleAdvertising(wait)
            return
        }
        openLink()
    }

    private fun scheduleAdvertising(waitMillis: Long) {
        if (advertisingJob?.isActive == true) return
        advertisingJob = scope.launch {
            delay(waitMillis)
            advertisingJob = null
            maybeOpenLink()
        }
    }

    private fun openLink() {
        val link = linkSlot.open {
            val candidate = BlePrimaryTransport(appContext, capabilities, permissions, clock)
            when (val result = candidate.start()) {
                is LinkStartResult.Refused -> {
                    _linkRefusal.value = result
                    candidate.stop()
                    null
                }

                LinkStartResult.Started -> {
                    _linkRefusal.value = null
                    _linkStage.value = candidate.state.value
                    coordinator.onAdvertisingStarted(clock.nowMillis())
                    candidate
                }
            }
        } ?: return

        startHandshakeTicker()
        watchJob?.cancel()
        watchJob = scope.launch {
            launch {
                // The OS refuses advertising after `start()` already returned:
                // without this the screen would keep saying it is waiting while
                // the radio is off.
                link.startFailure.collect { refused ->
                    if (refused != null) _linkRefusal.value = refused
                }
            }
            launch {
                link.state.collect { state ->
                    _linkStage.value = state
                    when (state) {
                        is LinkState.Live -> enqueue(coordinator.onLinkLive(clock.nowMillis()))
                        is LinkState.Lost -> {
                            coordinator.onPeerDisconnected(clock.nowMillis())
                            // A refused advertise counts as an attempt, or
                            // `maybeOpenLink` would retry it at once in a loop and
                            // turn one refusal into an advertise storm (AD-10).
                            if (link.startFailure.value != null) {
                                coordinator.onAdvertisingFailed(clock.nowMillis())
                            }
                            releaseLink(link)
                            maybeOpenLink()
                        }

                        is LinkState.Closed -> releaseLink(link)
                        else -> Unit
                    }
                }
            }
            launch {
                link.incoming.collect { frame ->
                    enqueue(coordinator.onFrame(frame, clock.nowMillis()))
                }
            }
            launch {
                link.peer.collect { peer ->
                    if (peer != null) {
                        enqueue(
                            coordinator.onPeerConnected(
                                peer = peer,
                                bonded = link.bond.value == PeerBond.BONDED,
                                nowMillis = clock.nowMillis(),
                            ),
                        )
                    }
                }
            }
            launch {
                link.bond.collect { bond ->
                    val peer = coordinator.connectedPeer ?: return@collect
                    coordinator.onBondChanged(peer.address, bond)
                    // The bond is the second handshake trigger: this side can only
                    // send once the peer subscribes, and the peer may subscribe the
                    // instant the passkey is confirmed (ADR-006 step 4).
                    if (bond == PeerBond.BONDED) {
                        enqueue(coordinator.onBondReady(clock.nowMillis()))
                    }
                }
            }
        }
    }

    /**
     * The handshake clock (R43): one repeat of our hello through the protocol
     * limiter and the deadline that reports a silent peer.
     */
    private fun startHandshakeTicker() {
        if (handshakeJob != null) return
        handshakeJob = scope.launch {
            while (isActive) {
                delay(HANDSHAKE_TICK_MILLIS)
                enqueue(coordinator.onTick(clock.nowMillis()))
            }
        }
    }

    /**
     * The link is over: the transport is not reused, the slot is freed, and the
     * next advertising decision goes through [maybeOpenLink] again.
     */
    private fun releaseLink(link: BlePrimaryTransport) {
        if (!linkSlot.release(link)) return
        scope.launch { link.close() }
    }

    private fun enqueue(frames: List<Frame>) {
        frames.forEach { outbound.trySend(it) }
    }

    private companion object {
        /** Outbound capacity: handshake and answers, not the data stream. */
        const val OUTBOUND_CAPACITY: Int = 64

        /** Step of the handshake clock: six seconds are checked with 250 ms of slack. */
        const val HANDSHAKE_TICK_MILLIS: Long = 250L
    }
}
