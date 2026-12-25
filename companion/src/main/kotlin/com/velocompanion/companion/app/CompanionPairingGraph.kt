package com.velocompanion.companion.app

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.velocompanion.companion.ble.LinkLossReason
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.journal.JournalDevice
import com.velocompanion.companion.journal.JournalExport
import com.velocompanion.companion.journal.SessionJournal
import com.velocompanion.companion.link.AutoConnectCommand
import com.velocompanion.companion.link.AutoConnectPhase
import com.velocompanion.companion.link.AutoConnectSnapshot
import com.velocompanion.companion.link.AutoConnectSupervisor
import com.velocompanion.companion.link.BleCompanionTransport
import com.velocompanion.companion.link.FrameFlowWatchdog
import com.velocompanion.companion.link.IdentityOpResult
import com.velocompanion.companion.link.LinkEventLog
import com.velocompanion.companion.link.LinkSlot
import com.velocompanion.companion.link.LinkStartFailure
import com.velocompanion.companion.link.LinkStartResult
import com.velocompanion.companion.link.ScanThrottle
import com.velocompanion.companion.link.SubscriptionRetry
import com.velocompanion.companion.network.AndroidNetworkMonitor
import com.velocompanion.companion.network.NetworkSnapshot
import com.velocompanion.companion.onboarding.DiagnosticIdentity
import com.velocompanion.companion.onboarding.requiredPermissions
import com.velocompanion.companion.pairing.IdentityStep
import com.velocompanion.companion.pairing.PairingClient
import com.velocompanion.companion.pairing.PairingPeer
import com.velocompanion.companion.pairing.PeerBond
import com.velocompanion.companion.pairing.RetryAction
import com.velocompanion.companion.pairing.retryAction
import com.velocompanion.companion.ride.CompanionRideRuntime
import com.velocompanion.companion.ride.CompanionSessionState
import com.velocompanion.companion.platform.AndroidBluetoothStatusSource
import com.velocompanion.companion.platform.AndroidPairingRecordStore
import com.velocompanion.companion.platform.AndroidPeerIdentityResolver
import com.velocompanion.companion.platform.AndroidPermissionGateway
import com.velocompanion.companion.platform.AndroidPlatformCapabilities
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.DeviceIdentity
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.companion.platform.SystemMonotonicClock
import com.velocompanion.companion.platform.SystemWallClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.MediaCommandPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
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
import java.io.File

/**
 * Manual container of the `companion` device link (ADR-014).
 *
 * It assembles exactly what this flow needs: the pairing client, the GATT client
 * in [LinkSlot], the one [LinkEventLog] both of them write to, and the platform
 * implementations. The ride session (E02), the map (E03) and the energy-envelope
 * foreground service (s07, [CompanionLinkService]) live beside it, driven by the
 * same link facts.
 *
 * The stream is one-way and serialised: `transport.incoming` → [PairingClient] →
 * answers into one outbound channel → a single sender → `transport.send`. One
 * channel rather than a coroutine per batch, so `hello` and `ack` cannot overtake
 * each other.
 *
 * Identity is a second, separate stream: the model returns [IdentityStep]s, the
 * transport performs them, and [IdentityOpResult]s come back. Nothing in that
 * path is a notification, so a subscription that never comes up cannot stall it.
 *
 * The bond is **read** here and never created: `createBond()` belongs to the
 * primary phone's rider tap (ADR-006, R42).
 */
class CompanionPairingGraph(context: Context) {

    private val appContext: Context = context.applicationContext
    private val clock = SystemMonotonicClock
    private val capabilities = AndroidPlatformCapabilities(appContext)
    private val permissions = AndroidPermissionGateway(appContext, capabilities)
    private val bluetooth = AndroidBluetoothStatusSource(appContext)
    private val store = AndroidPairingRecordStore(appContext)
    private val identityResolver = AndroidPeerIdentityResolver(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** One journal for the whole attempt: the transport and the model both write to it. */
    private val events = LinkEventLog()

    private val localDeviceId: ByteArray = DeviceIdentity(appContext).deviceId()

    /** Local session journal (docs/journal-format-v1.md); never leaves without the tester's share. */
    private val journal = SessionJournal(
        directory = File(appContext.filesDir, "journal"),
        device = JournalDevice.COMPANION,
        monoClock = clock,
        wallClock = SystemWallClock,
    )
    private val companionJournal = CompanionJournal(journal, clock)

    /**
     * Network observation of the handlebar phone (E06-REQ-01..17).
     *
     * The probe is the process-wide seam E03 reads; this graph feeds it from
     * platform callbacks and mirrors every state/preferred-transport change
     * into the journal exactly once (E06-REQ-26). The listener is synchronous,
     * so a fast Up → Off → Up pair is not collapsed by a StateFlow collector.
     */
    private val networkProbe = CompanionRideRuntime.network
    private val networkMonitor = AndroidNetworkMonitor(appContext, networkProbe)
    private val networkListener: (NetworkSnapshot) -> Unit = { snapshot ->
        companionJournal.onNetwork(snapshot.state.wire, snapshot.transport.wire)
    }

    /** Network state, preferred transport and tile-access verdict (E06-REQ-13). */
    val network: StateFlow<NetworkSnapshot>
        get() = networkProbe.snapshot

    private val linkSlot = LinkSlot<BleCompanionTransport>()
    private val outbound = Channel<Frame>(capacity = OUTBOUND_CAPACITY)

    private val _linkRefusal = MutableStateFlow<LinkStartResult.Refused?>(null)
    private val _linkStage = MutableStateFlow<LinkState>(LinkState.Idle)
    private val _peer = MutableStateFlow<PairingPeer?>(null)
    private val _bond = MutableStateFlow<PeerBond>(PeerBond.NONE)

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

    /** The pairing machine: search window, identity exchange and the data gate. */
    val client = PairingClient(
        localDeviceId = localDeviceId,
        store = store,
        events = events,
        onTimeSyncSample = { sample ->
            companionJournal.onTimeSync(sample.offsetMillis, sample.rttMillis)
        },
        resolveIdentityAddress = { address -> identityResolver.resolve(address) },
    )

    /** The pure auto-connect schedule (R51, R52, AD-10). */
    private val auto = AutoConnectSupervisor()
    private val _auto = MutableStateFlow(AutoConnectSnapshot())

    /**
     * One snapshot for the auto-connect card and the diagnostics: phase, attempt,
     * next retry time and mode (`autoConnect` or scan) come from the same source.
     */
    val autoConnect: StateFlow<AutoConnectSnapshot> = _auto.asStateFlow()

    private val autoLock = Any()
    private var autoDispatchDepth: Int = 0
    private var started: Boolean = false
    private var appForeground: Boolean = true
    private var rideEnded: Boolean = false
    private var foregroundListener: ((Boolean) -> Unit)? = null
    private var bluetoothReceiverRegistered: Boolean = false

    /** Последнее состояние, уже отправленное в ongoing-уведомление сервиса связи. */
    private var lastNotificationState: CompanionNotificationState? = null
    private var notificationServiceStarted: Boolean = false

    private var watchJob: Job? = null
    private var senderJob: Job? = null
    private var identityTickerJob: Job? = null
    private var autoJob: Job? = null

    /** One legacy-identity migration attempt per link/confirmation (bug 16). */
    private var wasIdentityConfirmed: Boolean = false

    /** Stable identity address of the linked peer, persisted once known (bug 16). */
    private fun migratePeerIdentity() {
        val record = store.load() ?: return
        if (record.peerIdentityAddress != null) return
        val identity = identityResolver.resolve(record.peerAddress) ?: return
        if (identity.equals(record.peerAddress, ignoreCase = true)) return
        store.save(record.withIdentityAddress(identity))
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                refreshPlatformStatus()
                tickAuto(clock.nowMillis())
            }
        }
    }

    /** The bounded automatic retry of the frame `CCCD` on the current link. */
    private var subscriptionRetry = SubscriptionRetry()

    /**
     * Detects a live link that stopped delivering complete frames (bug 17).
     * The graph decides when frames are expected (a live ride session, not an
     * ended ride) and turns a stall into a lost link for the auto-connect path.
     */
    private val frameWatchdog = FrameFlowWatchdog()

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
    fun recordedAddress(): String? = store.load()?.autoConnectAddress

    /** Monotonic milliseconds, the only clock this flow uses. */
    fun nowMillis(): Long = clock.nowMillis()

    /** Permission names the first step asks for. */
    fun onboardingPermissions(): List<String> = requiredPermissions(capabilities)

    /** Which runtime permissions are missing right now. */
    fun missingPermissions(): List<String> = permissions.missing(onboardingPermissions())

    /** Adapter state right now: the second step is recomputed on every return. */
    fun bluetoothStatus(): BluetoothStatus = bluetooth.status()

    /** Start auto-connect for an existing pair; safe to call more than once. */
    fun start() {
        if (started) return
        started = true
        CompanionRideRuntime.feed.attachJournal(companionJournal)
        // E06: attach the journal listener before the monitor's first report so
        // the first real state is journaled, then start the platform callbacks.
        networkProbe.setListener(networkListener)
        networkMonitor.start()
        // E05 s01: media commands leave through the same outbound channel and
        // identity gate as every other frame; the feed is the seam the ride
        // screen calls.
        CompanionRideRuntime.feed.mediaCommandSink = ::sendMediaCommand
        startSender()
        refreshNotification(force = true)
        refreshPlatformStatus()
        registerBluetoothReceiver()
        observeForeground()
        startAutoTicker()
        migratePeerIdentity()
        tickAuto(clock.nowMillis())
    }

    /** Re-read the platform after returning from a system screen. */
    fun refresh() {
        refreshPlatformStatus()
        migratePeerIdentity()
        linkSlot.link?.let { link -> _linkStage.value = link.state.value }
        refreshNotification(force = true)
        tickAuto(clock.nowMillis())
    }

    /**
     * The rider tapped Connect (R39): with a pair record this is an immediate
     * autoConnect attempt (R51/R52); without one it starts the pairing search.
     *
     * Returns `false` when the platform refuses; the screen shows the reason
     * instead of a dead button.
     */
    fun connect(): Boolean {
        refreshPlatformStatus()
        startSender()
        val record = store.load()
        if (record != null) {
            return connectNow()
        }
        if (!client.startSearch(clock.nowMillis())) return false
        openLink()
        return true
    }

    /**
     * «Подключиться сейчас»: an immediate attempt without waiting for the
     * schedule. A blocked platform, a missing bond or an already live link means
     * no new attempt (the screen already names that state).
     */
    fun connectNow(): Boolean {
        refreshPlatformStatus()
        startSender()
        val record = store.load() ?: return false
        val now = clock.nowMillis()
        synchronized(autoLock) {
            dispatchAutoLocked(syncAutoInputsLocked(now))
            val commands = auto.onConnectTapped(now)
            dispatchAutoLocked(commands)
            _auto.value = auto.snapshot
            val phase = auto.snapshot.phase
            return auto.snapshot.attemptInFlight ||
                phase is AutoConnectPhase.Connecting ||
                phase is AutoConnectPhase.Connected
        }
    }

    /** The protocol reported the end of the ride: stop retry attempts (AD-10). */
    fun onRideEnded() {
        rideEnded = true
        tickAuto(clock.nowMillis())
    }

    /** A new ride starts: retries are allowed again. */
    fun onRideStarted() {
        rideEnded = false
        tickAuto(clock.nowMillis())
    }

    /** Search again after an empty result (R50), or out of a diagnosis. */
    fun retry(): Boolean {
        refreshPlatformStatus()
        startSender()
        val current = linkSlot.link
        if (store.load() != null) {
            // Once a pair exists, auto-connect owns the link: Retry from a
            // diagnosis is a fresh immediate autoConnect, never the pairing scan.
            val now = clock.nowMillis()
            synchronized(autoLock) {
                closeCurrentLink()
                client.onLinkLost()
                _peer.value = null
                _bond.value = PeerBond.NONE
                dispatchAutoLocked(syncAutoInputsLocked(now))
                dispatchAutoLocked(auto.reconnectNow(now))
                _auto.value = auto.snapshot
                val phase = auto.snapshot.phase
                return auto.snapshot.attemptInFlight ||
                    phase is AutoConnectPhase.Connecting ||
                    phase is AutoConnectPhase.Connected
            }
        }
        val live = current != null && current.state.value is LinkState.Live
        // A diagnosis that lives in the identity exchange is not fixed by waiting:
        // the primary already refused this phone or stopped answering, so the link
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
     * The rider tapped «Повторить подписку» in the data state (INV-5).
     *
     * The pair is fine and only the frame `CCCD` is missing, so nothing is torn
     * down: the transport writes the subscription again and the model waits for
     * the same five-second window.
     */
    fun resubscribe(): Boolean {
        val link = linkSlot.link ?: return false
        // The rider's write takes over: the automatic schedule has done its part.
        subscriptionRetry.cancel()
        client.onResubscribeRequested()
        link.resubscribe()
        return true
    }

    /**
     * The rider tapped "Forget pair" (ADR-006).
     *
     * A return to the start, not a retry: the record goes, the link is closed and
     * the watcher and the identity clock stop, so nothing is left running. No
     * frame is sent and nothing restarts by itself — the screen falls back to the
     * «Подключиться» step, and the next attempt begins only when the rider taps
     * it again.
     */
    fun forgetPair() {
        refreshPlatformStatus()
        subscriptionRetry.cancel()
        client.forgetPair()
        identityTickerJob?.cancel()
        identityTickerJob = null
        closeCurrentLink()
        rideEnded = false
        synchronized(autoLock) {
            dispatchAutoLocked(syncAutoInputsLocked(clock.nowMillis()))
            _auto.value = auto.snapshot
        }
        _peer.value = null
        _bond.value = PeerBond.NONE
        _linkStage.value = LinkState.Closed
    }

    /** Seconds of the running identity check, or `null` when nothing is being checked. */
    fun identitySeconds(): Long? = client.identitySeconds(clock.nowMillis())

    /**
     * The facts the «Identity» diagnostics row prints (INV-5).
     *
     * Read from the model and the link, never guessed by the screen: the rider
     * sends one screenshot, so the row has to answer «ушло ли объявление, что
     * ответило чтение, есть ли bond и идёт ли подписка» on its own.
     */
    fun identityDiagnostics(): DiagnosticIdentity = DiagnosticIdentity(
        announceWrites = client.announceWrites,
        identityReads = client.identityReads,
        verdict = client.lastVerdict,
        bonded = _bond.value == PeerBond.BONDED,
        subscribed = linkSlot.link?.subscribed?.value == true,
    )

    /** The journal of the link: the last eight facts, oldest first (INV-5). */
    fun linkEvents(): List<String> = events.lines().map { it.display() }

    /** The same journal as one text, ready for the clipboard. */
    fun linkEventsText(): String = events.text()

    /** Share this phone's own session journal through the local share sheet (E01-REQ-92). */
    fun exportJournal(chooserTitle: String): Boolean =
        JournalExport.exportAndShare(appContext, journal, JournalDevice.COMPANION, SystemWallClock, chooserTitle)

    /** Close the link and the scope; the Activity calls this from `onDestroy`. */
    fun stop() {
        started = false
        networkProbe.setListener(null)
        networkMonitor.stop()
        CompanionRideRuntime.feed.attachJournal(null)
        CompanionRideRuntime.feed.mediaCommandSink = null
        CompanionRideRuntime.feed.onLinkDown()
        CompanionLinkService.stop(appContext)
        autoJob?.cancel()
        autoJob = null
        unregisterBluetoothReceiver()
        foregroundListener?.let { AppForeground.remove(it) }
        foregroundListener = null
        closeCurrentLink()
        identityTickerJob?.cancel()
        identityTickerJob = null
        senderJob?.cancel()
        senderJob = null
        subscriptionRetry.cancel()
        outbound.close()
        scope.cancel()
    }

    private fun refreshPlatformStatus() {
        client.onPlatformStatus(
            permissions = permissions.bleAccess(setOf(BleAccess.SCAN, BleAccess.CONNECT)),
            bluetooth = bluetooth.status(),
        )
    }

    /**
     * Keep the one ongoing service notification in step with the link and the
     * primary battery. The service starts only once the BLE permissions are
     * granted: on API 34+ a `connectedDevice` FGS is refused without them, and
     * onboarding refreshes this state right after the rider grants access.
     */
    @Synchronized
    private fun refreshNotification(force: Boolean = false) {
        val stopped = _auto.value.phase is AutoConnectPhase.Stopped
        if (permissions.bleAccess(BLE_ACCESS) !is PermissionState.Granted || stopped) {
            lastNotificationState = null
            if (notificationServiceStarted) {
                notificationServiceStarted = false
                CompanionLinkService.stop(appContext)
            }
            return
        }
        val link = CompanionRideRuntime.feed.link.value
        val next = CompanionNotificationState(
            hasLink = link.hasLink,
            primaryBatteryPercent = link.primaryBattery,
        )
        if (!force && next == lastNotificationState) return
        lastNotificationState = next
        notificationServiceStarted = true
        CompanionLinkService.update(appContext, next)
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
        openLinkWith { it.startScan() }
    }

    private fun openLinkWith(start: (BleCompanionTransport) -> LinkStartResult): LinkStartResult {
        watchJob?.cancel()
        watchJob = null
        wasIdentityConfirmed = false
        var refused: LinkStartResult.Refused? = null
        val link = linkSlot.open {
            val candidate = BleCompanionTransport(
                context = appContext,
                capabilities = capabilities,
                permissions = permissions,
                clock = clock,
                expectedPeerAddress = { store.load()?.peerAddress },
                expectedPeerIdentityAddress = { store.load()?.peerIdentityAddress },
                resolvePeerIdentity = { address -> identityResolver.resolve(address) },
                localDeviceId = localDeviceId,
                events = events,
                scanThrottle = scanThrottle,
                onDrop = { kind -> companionJournal.onDrop(kind) },
            )
            when (val result = start(candidate)) {
                is LinkStartResult.Refused -> {
                    _linkRefusal.value = result
                    refused = result
                    candidate.stop()
                    null
                }

                LinkStartResult.Started -> {
                    _linkRefusal.value = null
                    _linkStage.value = candidate.state.value
                    candidate
                }
            }
        }
        if (link == null) return refused ?: LinkStartResult.Refused(LinkStartFailure.START_FAILED)

        // A new link gets a fresh retry budget: a schedule that ended on the
        // previous link must not suppress the automatic retries on this one.
        subscriptionRetry = SubscriptionRetry()
        startIdentityTicker()
        attachWatchers(link)
        return LinkStartResult.Started
    }

    /**
     * The auto-connect command executor. It closes the previous transport before
     * every new attempt or scan, so a scan and a `connectGatt` can never overlap
     * and only one attempt is in flight (ADR-010).
     */
    private fun dispatchAutoLocked(commands: List<AutoConnectCommand>) {
        if (commands.isEmpty()) return
        if (autoDispatchDepth >= MAX_AUTO_DISPATCH_DEPTH) {
            scope.launch {
                delay(AUTO_COMMAND_RETRY_MILLIS)
                tickAuto(clock.nowMillis())
            }
            return
        }
        autoDispatchDepth++
        try {
            commands.forEach { command ->
                when (command) {
                    AutoConnectCommand.StopCurrent -> closeCurrentLink()
                    is AutoConnectCommand.Connect -> openAutoLink(command.address)
                    is AutoConnectCommand.Scan -> openScanLink(command.address)
                }
            }
            _auto.value = auto.snapshot
        } finally {
            autoDispatchDepth--
        }
    }

    private fun openAutoLink(address: String) {
        closeCurrentLink()
        when (val result = openLinkWith { it.startAutoConnect(address) }) {
            is LinkStartResult.Refused -> handleAutoRefusal(scanning = false)
            LinkStartResult.Started -> Unit
        }
    }

    private fun openScanLink(address: String) {
        closeCurrentLink()
        when (val result = openLinkWith { it.startScan() }) {
            is LinkStartResult.Refused -> handleAutoRefusal(scanning = true)
            LinkStartResult.Started -> Unit
        }
    }

    /**
     * A refused start is a value: the platform can block it (permission or
     * Bluetooth went away) or the stack can refuse one attempt. The supervisor is
     * told, so the next command does not silently wait forever.
     */
    private fun handleAutoRefusal(scanning: Boolean) {
        refreshPlatformStatus()
        val now = clock.nowMillis()
        synchronized(autoLock) {
            dispatchAutoLocked(syncAutoInputsLocked(now))
            if (auto.snapshot.phase is AutoConnectPhase.Blocked ||
                auto.snapshot.phase is AutoConnectPhase.NeedsPairing ||
                auto.snapshot.phase is AutoConnectPhase.Inactive
            ) {
                _auto.value = auto.snapshot
                return
            }
            val followUp = if (scanning || auto.snapshot.phase is AutoConnectPhase.Scanning) {
                auto.onScanFailed(now)
            } else {
                auto.onAttemptFailed(now)
            }
            dispatchAutoLocked(followUp)
            _auto.value = auto.snapshot
        }
    }

    private fun closeCurrentLink() {
        watchJob?.cancel()
        watchJob = null
        val link = linkSlot.link ?: return
        if (linkSlot.release(link)) {
            // Synchronously: the old transport must stop before the next attempt
            // or scan opens, otherwise two radios would be in flight at once.
            link.stop()
            _linkStage.value = LinkState.Closed
            scope.launch { link.close() }
        }
    }

    private fun attachWatchers(link: BleCompanionTransport) {
        var sawLive = false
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
                    journalLinkState(state)
                    when (state) {
                        is LinkState.Live -> {
                            sawLive = true
                            CompanionRideRuntime.feed.onLinkUp()
                            refreshNotification(force = true)
                            _bond.value = PeerBond.BONDED
                            val now = clock.nowMillis()
                            frameWatchdog.onLinkLive(now)
                            enqueue(client.onLinkLive(now))
                            if (store.load() != null) {
                                synchronized(autoLock) {
                                    migratePeerIdentity()
                                    dispatchAutoLocked(auto.onLinkUp(now))
                                    _auto.value = auto.snapshot
                                }
                            }
                        }

                        is LinkState.Lost -> {
                            val wasLive = sawLive
                            sawLive = false
                            wasIdentityConfirmed = false
                            frameWatchdog.onLinkDown()
                            CompanionRideRuntime.feed.onLinkDown()
                            refreshNotification(force = true)
                            subscriptionRetry.onLinkLost()
                            client.onLinkLost()
                            _peer.value = null
                            _bond.value = PeerBond.NONE
                            releaseLink(link)
                            synchronized(autoLock) {
                                val commands = when {
                                    wasLive -> auto.onLinkDown(clock.nowMillis())
                                    auto.snapshot.phase is AutoConnectPhase.Scanning ->
                                        auto.onScanFailed(clock.nowMillis())
                                    else -> auto.onAttemptFailed(clock.nowMillis())
                                }
                                dispatchAutoLocked(commands)
                                _auto.value = auto.snapshot
                            }
                        }

                        is LinkState.Closed -> {
                            frameWatchdog.onLinkDown()
                            CompanionRideRuntime.feed.onLinkDown()
                            refreshNotification(force = true)
                            releaseLink(link)
                        }
                        else -> Unit
                    }
                }
            }
            launch {
                link.incoming.collect { frame ->
                    frameWatchdog.onFrame(clock.nowMillis())
                    CompanionRideRuntime.feed.onFrame(frame)
                    refreshNotification()
                    enqueue(client.onFrame(frame, clock.nowMillis()))
                    val payload = frame.payload
                    if (payload is RideControlPayload) {
                        when (payload.action) {
                            RideAction.END -> {
                                rideEnded = true
                                // A live link of an ended ride is quiet by design:
                                // do not count the pause as a frame-flow stall.
                                frameWatchdog.onLinkDown()
                            }
                            RideAction.START -> {
                                rideEnded = false
                                // START was followed by a quiet ended ride: arm the
                                // still-live link again and count START as the frame
                                // from which the next telemetry is expected.
                                frameWatchdog.onLinkLive(clock.nowMillis())
                                frameWatchdog.onFrame(clock.nowMillis())
                            }
                        }
                    }
                }
            }
            launch {
                // Answers of the identity exchange: write, read, or "this build
                // has no identity characteristic at all".
                link.identityResults.collect { result ->
                    when (result) {
                        is IdentityOpResult.AnnounceWritten ->
                            perform(client.onAnnounceWritten(result.status, clock.nowMillis()))

                        is IdentityOpResult.IdentityRead -> {
                            perform(
                                client.onIdentityRead(
                                    value = result.value,
                                    status = result.status,
                                    nowMillis = clock.nowMillis(),
                                ),
                            )
                            if (client.isIdentityConfirmed && !wasIdentityConfirmed) {
                                wasIdentityConfirmed = true
                                migratePeerIdentity()
                            }
                        }

                        IdentityOpResult.Unsupported -> client.onIdentityUnsupported()
                    }
                    startSubscriptionRetryIfConfirmed()
                }
            }
            launch {
                link.subscribed.collect { subscribed ->
                    client.onSubscriptionChanged(subscribed, link.subscriptionFailure.value)
                    if (subscribed) subscriptionRetry.onSubscribed()
                }
            }
            launch {
                link.peer.collect { peer ->
                    _peer.value = peer
                    if (peer != null) {
                        perform(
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
                    // The bond is the trigger of the identity exchange: GATT is up
                    // before it on both phones, so the write and the read start here
                    // (ADR-006 step 4).
                    if (bond == PeerBond.BONDED) {
                        perform(client.onBondReady(clock.nowMillis()))
                    }
                }
            }
        }
    }

    private fun startAutoTicker() {
        if (autoJob != null) return
        autoJob = scope.launch {
            while (isActive) {
                delay(AUTO_TICK_MILLIS)
                tickAuto(clock.nowMillis())
            }
        }
    }

    private fun observeForeground() {
        if (foregroundListener != null) return
        val listener: (Boolean) -> Unit = { foreground ->
            synchronized(autoLock) {
                appForeground = foreground
                tickAutoLocked(clock.nowMillis())
            }
        }
        foregroundListener = listener
        AppForeground.observe(appContext, listener)
    }

    private fun registerBluetoothReceiver() {
        if (bluetoothReceiverRegistered) return
        ContextCompat.registerReceiver(
            appContext,
            bluetoothReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        bluetoothReceiverRegistered = true
    }

    private fun unregisterBluetoothReceiver() {
        if (!bluetoothReceiverRegistered) return
        try {
            appContext.unregisterReceiver(bluetoothReceiver)
        } catch (notRegistered: IllegalArgumentException) {
            // Already gone: nothing to release.
        }
        bluetoothReceiverRegistered = false
    }

    private fun tickAuto(nowMillis: Long) {
        if (!started) return
        var stoppedChanged = false
        synchronized(autoLock) {
            val before = _auto.value.phase is AutoConnectPhase.Stopped
            tickAutoLocked(nowMillis)
            val after = _auto.value.phase is AutoConnectPhase.Stopped
            stoppedChanged = before != after
        }
        if (stoppedChanged) refreshNotification(force = true)
        // A live link with a live ride session that stopped delivering frames is
        // the 0.7.0 freeze (bug 17). Do not leave it claiming live forever: the
        // lost state goes through the existing auto-connect schedule. A session
        // that never produced a frame, and an ended ride, stay untouched.
        val link = linkSlot.link
        if (link != null &&
            link.state.value is LinkState.Live &&
            !rideEnded &&
            CompanionRideRuntime.feed.sessionState.value == CompanionSessionState.Live &&
            frameWatchdog.isStalled(nowMillis)
        ) {
            frameWatchdog.onLinkDown()
            link.reportFramesStalled()
        }
    }

    /**
     * One auto-connect step: feed the current facts to the supervisor, execute
     * its commands in order, then advance its clock. The link is updated via the
     * transport watchers, so this method never invents a connected state.
     */
    private fun tickAutoLocked(nowMillis: Long) {
        enqueue(client.timeSyncTick(nowMillis))
        val record = store.load()
        val address = record?.autoConnectAddress
        val live = linkSlot.link?.state?.value is LinkState.Live
        if (address != null && live && auto.snapshot.phase !is AutoConnectPhase.Connected) {
            dispatchAutoLocked(auto.onLinkUp(nowMillis))
        }
        dispatchAutoLocked(syncAutoInputsLocked(nowMillis))
        dispatchAutoLocked(auto.tick(nowMillis))
        _auto.value = auto.snapshot
    }

    private fun syncAutoInputsLocked(nowMillis: Long): List<AutoConnectCommand> {
        val record = store.load()
        val address = record?.autoConnectAddress
        val bonded = address != null && bluetooth.bondState(address) == PeerBond.BONDED
        val commands = auto.update(
            nowMillis = nowMillis,
            address = address,
            bonded = bonded,
            bluetooth = bluetooth.status(),
            permissionsGranted = permissions.bleAccess(BLE_ACCESS) is PermissionState.Granted,
            foreground = appForeground,
            rideEnded = rideEnded,
        )
        _auto.value = auto.snapshot
        return commands
    }

    /**
     * The identity clock: an operation that outlived its five-second window is
     * retried once and then reported; a confirmed identity without a
     * subscription becomes the data state (INV-5).
     */
    private fun startIdentityTicker() {
        if (identityTickerJob != null) return
        identityTickerJob = scope.launch {
            while (isActive) {
                delay(IDENTITY_TICK_MILLIS)
                val now = clock.nowMillis()
                // The bond broadcast can be missed: read the connection's own
                // state as the fallback before the identity clock runs.
                linkSlot.link?.refreshBond()
                perform(client.onTick(now))
                // The link can be live before the verdict; the identity clock
                // is the second place the session hello becomes due.
                enqueue(client.sessionHello(now))
                driveSubscriptionRetry(now)
            }
        }
    }

    /**
     * The identity is confirmed: the automatic retry of the missing `CCCD` starts.
     *
     * The schedule starts at that fact, not at the first tick, so the 500 ms —
     * 1 s — 2 s — 3 s intervals are counted from the end of the identity check.
     */
    private fun startSubscriptionRetryIfConfirmed() {
        val link = linkSlot.link ?: return
        if (client.isIdentityConfirmed && !link.subscribed.value) {
            subscriptionRetry.start(clock.nowMillis())
        }
    }

    /**
     * One clock tick of the automatic subscription retry.
     *
     * `live` is the same link still being alive, and `bonded` is the OS bond of
     * that link: the policy must not write the encrypted `CCCD` otherwise. The
     * transport repeats both checks before it touches the descriptor.
     */
    private fun driveSubscriptionRetry(nowMillis: Long) {
        val link = linkSlot.link ?: return
        if (client.isIdentityConfirmed && !link.subscribed.value) {
            subscriptionRetry.start(nowMillis)
        }
        val step = subscriptionRetry.step(
            nowMillis = nowMillis,
            live = link.state.value !is LinkState.Lost && link.state.value !is LinkState.Closed,
            bonded = link.bond.value == PeerBond.BONDED,
            subscribed = link.subscribed.value,
        )
        if (step == SubscriptionRetry.Step.Write) link.retrySubscription()
    }

    /** Run the steps the model asked for, in order, on the current link. */
    private fun perform(steps: List<IdentityStep>) {
        if (steps.isEmpty()) return
        val link = linkSlot.link ?: return
        steps.forEach { step -> link.performIdentity(step) }
    }

    /** The link is over: the transport is not reused, the slot is freed (story 5 reconnects). */
    private fun releaseLink(link: BleCompanionTransport) {
        if (!linkSlot.release(link)) return
        scope.launch { link.close() }
    }

    /** The link state as the journal's metadata vocabulary (`docs/journal-format-v1.md`). */
    private fun journalLinkState(state: LinkState) {
        val name = when (state) {
            LinkState.Idle -> "idle"
            LinkState.Connecting -> "connecting"
            is LinkState.Live -> "live"
            is LinkState.Lost -> "lost"
            LinkState.Closed -> "closed"
        }
        val reason = (state as? LinkState.Lost)?.reason?.let { loss ->
            when (loss) {
                LinkLossReason.PEER_CLOSED -> "peer_closed"
                LinkLossReason.CONNECTION_FAILED -> "connection_failed"
                LinkLossReason.LINK_ERROR -> "link_error"
            }
        }
        companionJournal.onLinkState(name, reason)
    }

    /**
     * Build one `media_command` on the shared sequence counter and hand it to
     * the existing outbound channel. A full channel is a rejection: the rider's
     * tap is not queued again (E05-REQ-25, 26, 35).
     */
    private fun sendMediaCommand(command: Int, commandId: Int): Boolean {
        val link = linkSlot.link ?: return false
        if (link.state.value !is LinkState.Live) return false
        if (!client.isIdentityConfirmed) return false
        val frame = Frame(
            seq = client.nextSeq(),
            payload = MediaCommandPayload(command = command, commandId = commandId),
        )
        return outbound.trySend(frame).isSuccess
    }

    private fun enqueue(frames: List<Frame>) {
        frames.forEach { outbound.trySend(it) }
    }

    private companion object {
        /** Outbound capacity: the session frames, not a data stream yet. */
        const val OUTBOUND_CAPACITY: Int = 64

        /** Step of the identity and auto-connect clocks: 250 ms. */
        const val IDENTITY_TICK_MILLIS: Long = 250L
        const val AUTO_TICK_MILLIS: Long = 250L

        /** How many synchronous command chains may nest before deferring to the ticker. */
        const val MAX_AUTO_DISPATCH_DEPTH: Int = 8
        const val AUTO_COMMAND_RETRY_MILLIS: Long = 250L

        /** The auto-connect path needs both permissions: connect and the scan fallback. */
        val BLE_ACCESS: Set<BleAccess> = setOf(BleAccess.SCAN, BleAccess.CONNECT)
    }
}
