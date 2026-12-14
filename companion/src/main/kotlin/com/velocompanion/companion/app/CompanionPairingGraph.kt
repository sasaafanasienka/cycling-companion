package com.velocompanion.companion.app

import android.content.Context
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.link.BleCompanionTransport
import com.velocompanion.companion.link.LinkSlot
import com.velocompanion.companion.link.LinkStartResult
import com.velocompanion.companion.link.ScanThrottle
import com.velocompanion.companion.onboarding.DiagnosticHandshake
import com.velocompanion.companion.onboarding.requiredPermissions
import com.velocompanion.companion.pairing.PairingClient
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.pairing.PeerBond
import com.velocompanion.companion.pairing.RetryAction
import com.velocompanion.companion.pairing.retryAction
import com.velocompanion.companion.platform.AndroidBluetoothStatusSource
import com.velocompanion.companion.platform.AndroidPairingRecordStore
import com.velocompanion.companion.platform.AndroidPermissionGateway
import com.velocompanion.companion.platform.AndroidPlatformCapabilities
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.DeviceIdentity
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.SystemMonotonicClock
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
 * Manual container of the `companion` device link (ADR-014).
 *
 * It assembles exactly what this flow needs: the pairing client, the GATT client
 * in [LinkSlot], and the platform implementations. The ride session (E02), the
 * map (E03) and the foreground service (s07) are not here.
 *
 * The stream is one-way and serialised: `transport.incoming` → [PairingClient] →
 * answers into one outbound channel → a single sender → `transport.send`. One
 * channel rather than a coroutine per batch, so `hello` and `ack` cannot overtake
 * each other and the handshake cannot fall apart.
 *
 * The bond is **read** here and never created: `createBond()` belongs to the
 * primary phone's rider tap (ADR-006, R42). This side only shows the waiting
 * state and subscribes once the OS reports `BOND_BONDED`.
 */
class CompanionPairingGraph(context: Context) {

    private val appContext: Context = context.applicationContext
    private val clock = SystemMonotonicClock
    private val capabilities = AndroidPlatformCapabilities(appContext)
    private val permissions = AndroidPermissionGateway(appContext, capabilities)
    private val bluetooth = AndroidBluetoothStatusSource(appContext)
    private val store = AndroidPairingRecordStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val linkSlot = LinkSlot<BleCompanionTransport>()
    private val outbound = Channel<Frame>(capacity = OUTBOUND_CAPACITY)

    private val _linkRefusal = MutableStateFlow<LinkStartResult.Refused?>(null)
    private val _linkStage = MutableStateFlow<LinkState>(LinkState.Idle)
    private val _peer = MutableStateFlow<PairingPeer?>(null)
    private val _bond = MutableStateFlow(PeerBond.NONE)

    /**
     * Why the link did not start; `null` when the last attempt worked or none ran.
     *
     * The refusal carries the platform code (`ScanCallback`), so the screen can
     * name the reason and the diagnostics block can show the number instead of
     * a bare «не удалось».
     */
    val linkRefusal: StateFlow<LinkStartResult.Refused?> = _linkRefusal.asStateFlow()

    /** Link stage for the onboarding steps: searching, connected or lost. */
    val linkStage: StateFlow<LinkState> = _linkStage.asStateFlow()

    /** The connected primary, or `null` while nothing is connected. */
    val peer: StateFlow<PairingPeer?> = _peer.asStateFlow()

    /** Bond state of the connected primary, read-only (R43). */
    val bond: StateFlow<PeerBond> = _bond.asStateFlow()

    /** Platform capabilities: API floor and permission requirements (INV-11). */
    val platformCapabilities: PlatformCapabilities get() = capabilities

    /** The pairing machine: search window, identity check and the data gate. */
    val client = PairingClient(
        localDeviceId = DeviceIdentity(appContext).deviceId(),
        store = store,
    )

    private var watchJob: Job? = null
    private var senderJob: Job? = null
    private var handshakeJob: Job? = null

    /**
     * The app's scan budget: the OS allows five scan starts per 30 s **per app**,
     * so it outlives a single transport and every attempt sees the same window.
     */
    private val scanThrottle = ScanThrottle()

    /** `true` when a pair record exists; the screen uses it for its wording. */
    fun pairKnown(): Boolean = client.pairRecord() != null

    /**
     * The address the pair record holds, for the diagnostics line.
     *
     * Read from the record, not from the link: the rider's question is «какой
     * адрес приложение ищет», and it has an answer even while nothing is found.
     */
    fun recordedAddress(): String? = store.load()?.peerAddress

    /** Monotonic milliseconds, the only clock the search window uses. */
    fun nowMillis(): Long = clock.nowMillis()

    /** Permission names the first step asks for. */
    fun onboardingPermissions(): List<String> = requiredPermissions(capabilities)

    /** Which runtime permissions are missing right now. */
    fun missingPermissions(): List<String> = permissions.missing(onboardingPermissions())

    /** Adapter state right now: the second step is recomputed on every return. */
    fun bluetoothStatus(): BluetoothStatus = bluetooth.status()

    /** Re-read the platform after returning from a system screen. */
    fun refresh() {
        refreshPlatformStatus()
        linkSlot.link?.let { link -> _linkStage.value = link.state.value }
    }

    /**
     * The rider tapped Connect (R39): start the search window and the scan.
     *
     * Returns `false` when the platform refuses; the screen shows the reason
     * instead of a dead button.
     */
    fun connect(): Boolean {
        refreshPlatformStatus()
        startSender()
        if (!client.startSearch(clock.nowMillis())) return false
        openLink()
        return true
    }

    /** Search again after an empty result (R50), or out of a diagnosis. */
    fun retry(): Boolean {
        refreshPlatformStatus()
        startSender()
        val current = linkSlot.link
        val live = current != null && current.state.value is LinkState.Live
        // A diagnosis that lives in the handshake is not fixed by waiting: the
        // primary already refused this phone or stopped answering, so the link
        // is dropped and a fresh one opened. A plain search timeout keeps it.
        val reopen = retryAction(live = live, state = client.state.value) == RetryAction.ReopenLink
        if (!client.retry(clock.nowMillis())) return false
        if (!reopen) return true
        if (current == null) {
            openLink()
            return true
        }
        if (!linkSlot.release(current)) return true
        current.stop()
        watchJob?.cancel()
        watchJob = null
        openLink()
        return true
    }

    /**
     * The rider tapped "Forget pair" (ADR-006).
     *
     * A return to the start, not a retry: the record goes, the link is closed and
     * the watcher and the handshake clock stop, so nothing is left running. No
     * `hello` is sent and nothing restarts by itself — the screen falls back to
     * the «Подключиться» step, and the next attempt begins only when the rider
     * taps it again.
     */
    fun forgetPair() {
        refreshPlatformStatus()
        client.forgetPair()
        watchJob?.cancel()
        watchJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        val link = linkSlot.link
        if (link != null && linkSlot.release(link)) {
            // Synchronously: a transport left alive would keep its GATT callbacks
            // and could deliver a `Live` after the state was reset.
            link.stop()
        }
        _peer.value = null
        _bond.value = PeerBond.NONE
        _linkStage.value = LinkState.Closed
    }

    /** Seconds of the running handshake, or `null` when nothing is being checked. */
    fun handshakeSeconds(): Long? = client.handshakeSeconds(clock.nowMillis())

    /**
     * The facts the «Рукопожатие» diagnostics row prints (INV-5).
     *
     * Read from the model and the link, never guessed by the screen: the rider
     * sends one screenshot, so the row has to answer «ушёл ли `hello`, ответил ли
     * руль, есть ли bond и есть ли подписка» on its own.
     */
    fun handshakeDiagnostics(): DiagnosticHandshake = DiagnosticHandshake(
        helloCount = client.helloSendCount,
        acknowledged = client.isIdentityConfirmed,
        bonded = _bond.value == PeerBond.BONDED,
        subscribed = client.isLinkLive,
    )

    /** Close the link and the scope; the Activity calls this from `onDestroy`. */
    fun stop() {
        watchJob?.cancel()
        watchJob = null
        senderJob?.cancel()
        senderJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        val link = linkSlot.link
        if (link != null && linkSlot.release(link)) {
            // Synchronously, before the scope dies: the scan and GATT must not
            // outlive the Activity.
            link.stop()
        }
        outbound.close()
        scope.cancel()
    }

    private fun refreshPlatformStatus() {
        client.onPlatformStatus(
            permissions = permissions.bleAccess(setOf(BleAccess.SCAN, BleAccess.CONNECT)),
            bluetooth = bluetooth.status(),
        )
    }

    private fun startSender() {
        if (senderJob != null) return
        senderJob = scope.launch {
            for (frame in outbound) {
                val link = linkSlot.link ?: continue
                // One gate for every frame: a closed identity gate means the
                // frame does not reach the transport at all (ADR-006).
                if (!client.allowsOutbound(frame)) continue
                link.send(frame)
            }
        }
    }

    private fun openLink() {
        if (client.degradation.value != null) return
        watchJob?.cancel()
        val link = linkSlot.open {
            val candidate = BleCompanionTransport(
                context = appContext,
                capabilities = capabilities,
                permissions = permissions,
                clock = clock,
                expectedPeerAddress = { store.load()?.peerAddress },
                scanThrottle = scanThrottle,
            )
            when (val result = candidate.startScan()) {
                is LinkStartResult.Refused -> {
                    _linkRefusal.value = result
                    candidate.stop()
                    null
                }

                LinkStartResult.Started -> {
                    _linkRefusal.value = null
                    _linkStage.value = candidate.state.value
                    candidate
                }
            }
        } ?: return

        startHandshakeTicker()
        watchJob = scope.launch {
            launch {
                // A scan the system refused after the start (`onScanFailed`)
                // never reaches `startScan`'s return value: the screen would
                // keep counting seconds of a search that is not running.
                link.startFailure.collect { refused ->
                    if (refused != null) _linkRefusal.value = refused
                }
            }
            launch {
                link.state.collect { state ->
                    _linkStage.value = state
                    when (state) {
                        is LinkState.Live -> {
                            _bond.value = PeerBond.BONDED
                            enqueue(client.onLinkLive(clock.nowMillis()))
                        }

                        is LinkState.Lost -> {
                            client.onLinkLost()
                            _peer.value = null
                            _bond.value = PeerBond.NONE
                            releaseLink(link)
                        }

                        is LinkState.Closed -> releaseLink(link)
                        else -> Unit
                    }
                }
            }
            launch {
                link.incoming.collect { frame ->
                    enqueue(client.onFrame(frame, clock.nowMillis()))
                }
            }
            launch {
                link.peer.collect { peer ->
                    _peer.value = peer
                    if (peer != null) {
                        enqueue(
                            client.onPeerFound(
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
                    _bond.value = bond
                    val address = link.peer.value?.address ?: return@collect
                    client.onBondChanged(address, bond)
                    // The bond is the second handshake trigger: GATT is up before
                    // it on both phones, so `Live` may already have happened and
                    // would never fire again (ADR-006 step 4).
                    if (bond == PeerBond.BONDED) {
                        enqueue(client.onBondReady(clock.nowMillis()))
                    }
                }
            }
        }
    }

    /**
     * The handshake clock (R43): one repeat of hello and the deadline that
     * turns silence into an explicit state with an action.
     */
    private fun startHandshakeTicker() {
        if (handshakeJob != null) return
        handshakeJob = scope.launch {
            while (isActive) {
                delay(HANDSHAKE_TICK_MILLIS)
                enqueue(client.onTick(clock.nowMillis()))
            }
        }
    }

    /** The link is over: the transport is not reused, the slot is freed (story 5 reconnects). */
    private fun releaseLink(link: BleCompanionTransport) {
        if (!linkSlot.release(link)) return
        scope.launch { link.close() }
    }

    private fun enqueue(frames: List<Frame>) {
        frames.forEach { outbound.trySend(it) }
    }

    private companion object {
        /** Outbound capacity: the handshake and its answers, not a data stream. */
        const val OUTBOUND_CAPACITY: Int = 64

        /** Step of the handshake clock: six seconds are checked with 250 ms of slack. */
        const val HANDSHAKE_TICK_MILLIS: Long = 250L
    }
}
