package com.velocompanion.primary.app

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.velocompanion.primary.journal.JournalDevice
import com.velocompanion.primary.journal.JournalExport
import com.velocompanion.primary.journal.PrimaryJournal
import com.velocompanion.primary.journal.SessionJournal
import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.ble.LinkLossReason
import com.velocompanion.primary.link.BlePrimaryTransport
import com.velocompanion.primary.link.IdentityAuthority
import com.velocompanion.primary.link.LinkEventLog
import com.velocompanion.primary.link.LinkSlot
import com.velocompanion.primary.link.LinkStartResult
import com.velocompanion.primary.pairing.DiagnosticIdentity
import com.velocompanion.primary.pairing.GatedSender
import com.velocompanion.primary.pairing.SendOutcome
import com.velocompanion.primary.pairing.PairingCoordinator
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.pairing.PeerBond
import com.velocompanion.primary.pairing.PeerAnnouncement
import com.velocompanion.primary.pairing.IdentityValue
import com.velocompanion.primary.pairing.primaryRequiredPermissions
import com.velocompanion.primary.notifications.CallSignalFacts
import com.velocompanion.primary.media.AndroidMediaSessionBinder
import com.velocompanion.primary.media.PrimaryMediaBridge
import com.velocompanion.primary.notifications.NotificationFilter
import com.velocompanion.primary.notifications.NotificationFilterEngine
import com.velocompanion.primary.notifications.NotificationFilterResult
import com.velocompanion.primary.notifications.NotificationSettings
import com.velocompanion.primary.notifications.NotificationSettingsRepository
import com.velocompanion.primary.notifications.PrimaryNotificationBridge
import com.velocompanion.primary.notifications.PrimaryNotificationPipeline
import com.velocompanion.primary.notifications.SharedPreferencesNotificationSettingsStore
import com.velocompanion.primary.platform.AndroidAppLabel
import com.velocompanion.primary.platform.AndroidBluetoothStatusSource
import com.velocompanion.primary.platform.AndroidBatterySource
import com.velocompanion.primary.platform.AndroidLocationSource
import com.velocompanion.primary.platform.AndroidNotificationListenerAccess
import com.velocompanion.primary.platform.AndroidPairingRecordStore
import com.velocompanion.primary.platform.AndroidPeerIdentityResolver
import com.velocompanion.primary.platform.AndroidPermissionGateway
import com.velocompanion.primary.platform.AndroidPlatformCapabilities
import com.velocompanion.primary.platform.AndroidWakeLockGateway
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.DeviceIdentity
import com.velocompanion.primary.platform.NotificationListenerAccess
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.PrimaryWakeLock
import com.velocompanion.primary.platform.SystemMonotonicClock
import com.velocompanion.primary.platform.SystemWallClock
import com.velocompanion.primary.session.RideMetricsEngine
import com.velocompanion.primary.session.RideSessionController
import com.velocompanion.primary.session.RideSessionSync
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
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
import java.security.SecureRandom

/**
 * Manual container of the `primary` device link (ADR-014).
 *
 * It assembles exactly what this flow needs: the pairing machine, the GATT
 * transport in [LinkSlot], the data gate, the one [LinkEventLog] the transport
 * and the model both write to, and the platform implementations. The ride
 * session, the bounded wake lock and the single ride foreground service live
 * beside it (s07/s08).
 *
 * The stream is one-way and serialised: `transport.incoming` → [PairingCoordinator]
 * → answers into one outbound channel → a single sender → `transport.send`.
 *
 * Identity does not travel on that stream: the transport calls the coordinator
 * through [IdentityAuthority] the moment the peer writes `ANNOUNCE`, and serves
 * the answer from `IDENTITY`. A notification that never arrives cannot stall it.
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
    private val identityResolver = AndroidPeerIdentityResolver(appContext)
    private val listenerAccess: NotificationListenerAccess = AndroidNotificationListenerAccess(appContext)
    private val notificationSettingsRepository = NotificationSettingsRepository(
        SharedPreferencesNotificationSettingsStore(
            appContext.getSharedPreferences(
                SharedPreferencesNotificationSettingsStore.PREFS_NAME,
                Context.MODE_PRIVATE,
            ),
        ),
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** One journal for the whole attempt: the transport and the model both write to it. */
    private val events = LinkEventLog()

    /** Bounded PARTIAL wake lock for the identity exchange only (E01-REQ-85). */
    private val wakeLock = PrimaryWakeLock(AndroidWakeLockGateway(appContext))

    private val localDeviceId: ByteArray = DeviceIdentity(appContext).deviceId()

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
        localDeviceId = localDeviceId,
        store = store,
        events = events,
        resolveIdentityAddress = { address -> identityResolver.resolve(address) },
    )

    private val locationSource = AndroidLocationSource(appContext)
    private val batterySource = AndroidBatterySource(appContext)
    private val metrics = RideMetricsEngine(clock, locationSource, batterySource)

    /** `sessionId` randomness lives in the app, never in `:protocol` (ADR-015). */
    private val secureRandom = SecureRandom()

    /** Local session journal (docs/journal-format-v1.md); never leaves without the tester's share. */
    private val journal = SessionJournal(
        directory = File(appContext.filesDir, "journal"),
        device = JournalDevice.PRIMARY,
        monoClock = clock,
        wallClock = SystemWallClock,
    )
    private val rideJournal = PrimaryJournal(journal, clock)

    /** Active filter, verdict and local favourites; persisted on the device (E04-REQ-12..16). */
    val notificationSettings: StateFlow<NotificationSettings> = notificationSettingsRepository.settings

    /**
     * Filter-before-send seam (E04-REQ-29..36): the notification pipeline of E04
     * s02/s03 hands events here before any frame is queued, and a rejection
     * writes the cumulative `filtered` journal line.
     */
    private val notificationFilter = NotificationFilterEngine(
        settings = { notificationSettingsRepository.settings.value },
        onFiltered = { rideJournal.onFiltered() },
    )

    /**
     * The real notification stream of E04 s02: the listener's extracted title,
     * text and icon go through the s01 filter first and only then become the
     * existing `notification`/`icon` frames. The frames use the same outbound
     * transport as every other frame, so the identity gate applies unchanged.
     */
    private val notificationPipeline = PrimaryNotificationPipeline(
        filter = { event, notifId, sender ->
            notificationFilter.onNotification(event, notifId, sender)
        },
        nextSeq = { coordinator.nextSeq() },
        send = { frames -> enqueue(frames) },
        // The primary's own ongoing ride notification is its own FSM, not an
        // app notification to mirror on the handlebar.
        ownPackage = appContext.packageName,
        // E04-REQ-121: one notification_posted line per accepted posted/call/
        // missed_call frame, only while the ride session is open.
        onNotificationPosted = { kind, notifId ->
            rideJournal.onNotificationPosted(kind, notifId)
        },
    )

    /** Package label lookup for `media_metadata.player` (E05-REQ-12). */
    private val mediaAppLabel = AndroidAppLabel(appContext)

    /** Android framework binding of the media remote; the bridge is created lazily with access. */
    private val mediaSessionBinder = AndroidMediaSessionBinder(appContext)

    @Volatile
    private var activeMediaBridge: PrimaryMediaBridge? = null

    /** The link for which the bound session has already been re-announced (E05-REQ-11). */
    private var mediaReadyLink: Any? = null

    private val notificationBridgeSink = object : PrimaryNotificationBridge.Sink {
        override fun onPosted(
            key: String,
            packageName: String,
            sender: String,
            text: String,
            icon: () -> ByteArray?,
            call: CallSignalFacts,
            isMedia: Boolean,
        ) {
            notificationPipeline.onPosted(key, packageName, sender, text, icon, call, isMedia)
        }

        override fun onRemoved(key: String, packageName: String, isMedia: Boolean) {
            notificationPipeline.onRemoved(key, packageName, isMedia)
        }

        override fun onMediaPosted(key: String, packageName: String, token: Any?, isMedia: Boolean) {
            mediaBridge()?.onMediaNotification(key, packageName, token, isMedia)
        }

        override fun onMediaReplay(key: String, packageName: String, token: Any?, isMedia: Boolean) {
            mediaBridge()?.onMediaReplay(key, packageName, token, isMedia)
        }

        override fun onMediaRemoved(key: String, packageName: String) {
            activeMediaBridge?.onNotificationRemoved(key, packageName)
        }

        override fun onListenerAccessChanged(enabled: Boolean) {
            if (!enabled) dropMediaBridge()
        }
    }

    /**
     * The media bridge exists only while listener access exists (E05-REQ-09):
     * without access it is never constructed, and the listener's media events
     * are ignored. Its frame sink is the same outbound channel and identity
     * gate as every other primary frame.
     */
    @Synchronized
    private fun mediaBridge(): PrimaryMediaBridge? {
        activeMediaBridge?.let { return it }
        if (!listenerAccess.isEnabled()) return null
        return PrimaryMediaBridge(
            resolver = mediaSessionBinder,
            nextSeq = { coordinator.nextSeq() },
            send = { frame -> enqueue(listOf(frame)) },
            playerName = mediaAppLabel::label,
            hasAccess = { listenerAccess.isEnabled() },
            ownPackage = appContext.packageName,
            // E05-REQ-93..95: the replacement grace runs on the graph's scope;
            // a track-change re-post cancels the delayed `state = none`.
            removalTimer = { delayMs, action ->
                val job = scope.launch {
                    delay(delayMs)
                    action()
                }
                val cancel: () -> Unit = { job.cancel() }
                cancel
            },
            // E05-REQ-74: one `applied` line only for a real OK apply in an
            // open ride; the journal itself gates on the open session.
            onApplied = { commandId -> rideJournal.onMediaApplied(commandId) },
        ).also { activeMediaBridge = it }
    }

    @Synchronized
    private fun dropMediaBridge() {
        activeMediaBridge?.onAccessRevoked()
        activeMediaBridge = null
    }

    private fun handleMediaCommand(frame: Frame) {
        val command = frame.payload as? MediaCommandPayload ?: return
        PrimaryMediaBridge.handleIncomingCommand(
            command = command.command,
            commandId = command.commandId,
            bridge = activeMediaBridge,
            nextSeq = { coordinator.nextSeq() },
            send = { ack -> enqueue(listOf(ack)) },
        )
    }

    /**
     * The only 1 Hz owner of the ride stream and its per-ride id (E01-REQ-108).
     * It starts on a confirmed, negotiated live link, duplicates immediately
     * after a reconnect and stops on End ride.
     */
    private val rideSession = RideSessionController(
        scope = scope,
        clock = clock,
        metrics = metrics,
        nextSeq = { coordinator.nextSeq() },
        sendStream = ::onStreamFrame,
        enqueueAnnouncement = { frame -> outbound.trySend(frame).isSuccess },
        newSessionId = { secureRandom.nextLong().toULong() },
        onSessionStarted = { id, monoMillis -> rideJournal.onSessionStarted(id, monoMillis) },
        onSessionEnded = { id, monoMillis -> rideJournal.onSessionEnded(id, monoMillis) },
    )

    private var watchJob: Job? = null
    private var rideWatchJob: Job? = null
    private var senderJob: Job? = null
    private var advertisingJob: Job? = null
    private var identityTickerJob: Job? = null
    private var backgroundJob: Job? = null

    /** `true` once the rider tapped Connect: a lost link re-advertises while the search runs. */
    private var searchOpen: Boolean = false

    /**
     * Auto-advertise after a pair exists (R51, R52, AD-10): while this process
     * lives and no link is up, the primary keeps the door open. The 15 s restart
     * interval is owned by [com.velocompanion.primary.pairing.PairingCoordinator].
     */
    private var autoAdvertise: Boolean = false
    private var backgroundStopped: Boolean = false
    private var foregroundListener: ((Boolean) -> Unit)? = null
    private var bluetoothReceiverRegistered: Boolean = false

    /** A confirmed identity triggers one best-effort legacy-record migration (bug 16). */
    private var wasIdentityConfirmed: Boolean = false

    /** Stable identity address of the paired peer, persisted once the bond list knows it (bug 16). */
    private fun migratePeerIdentity() {
        val record = store.load() ?: return
        if (record.peerIdentityAddress != null) return
        val identity = identityResolver.resolve(record.peerAddress) ?: return
        if (identity.equals(record.peerAddress, ignoreCase = true)) return
        store.save(record.withIdentityAddress(identity))
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            refreshPlatformStatus()
            if (bluetooth.status() != BluetoothStatus.ON) {
                closeNonLiveLink()
            } else if (autoAdvertise || searchOpen) {
                maybeOpenLink()
            }
        }
    }

    /** Platform capabilities: API floor and permission requirements (ADR-011). */
    val platformCapabilities: PlatformCapabilities get() = capabilities

    /** Permission names step 1 asks for. */
    fun onboardingPermissions(): List<String> = primaryRequiredPermissions(capabilities)

    /** Which runtime permissions are missing right now. */
    fun missingPermissions(): List<String> = permissions.missing(onboardingPermissions())

    /** Special access to the notification listener, re-read from system settings (E04-REQ-06, 11). */
    fun notificationListenerEnabled(): Boolean = listenerAccess.isEnabled()

    /** The rider picked one of the three filters (E04-REQ-12..14). */
    fun setNotificationFilter(filter: NotificationFilter) {
        notificationSettingsRepository.setFilter(filter)
    }

    /** Add a local favourite name or number; blank input is ignored (E04-REQ-16..17). */
    fun addFavourite(raw: String): Boolean = notificationSettingsRepository.addFavourite(raw)

    /** Remove a local favourite name or number (E04-REQ-16). */
    fun removeFavourite(entry: String) {
        notificationSettingsRepository.removeFavourite(entry)
    }

    /** Apply the active filter to one notification event before it can become a frame. */
    fun filterNotification(event: Int, notifId: Int, sender: String): NotificationFilterResult =
        notificationFilter.onNotification(event, notifId, sender)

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
    fun recordedAddress(): String? = store.load()?.autoConnectAddress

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
        observeForeground()
        registerBluetoothReceiver()
        // The notification action reports the rider's tap back to this graph;
        // the graph owns the link and the stream (E01-REQ-105/106).
        PrimaryRideSessionBridge.onEndRide = { endRide(notifyPeer = true) }
        // The listener is system-owned; the graph lends it the filter and the
        // live transport while this process is running the primary screen.
        PrimaryNotificationBridge.sink = notificationBridgeSink
        // A media notification may already have been active when the process
        // started; ask the connected listener for its active media notifications.
        PrimaryNotificationBridge.replayActiveMediaIfConnected()
        // A confirmed identity opens the ride stream at once: no waiting for
        // the next stream tick or the identity ticker (E01-REQ-63..65).
        if (rideWatchJob == null) {
            rideWatchJob = scope.launch {
                coordinator.state.collect { state ->
                    if (state is PairingState.Connected) syncRideSession(clock.nowMillis())
                }
            }
        }
        // With a recorded pair there is nothing to wait for: HID-like
        // auto-connect starts the moment the app process is alive (R51).
        wasIdentityConfirmed = false
        migratePeerIdentity()
        autoAdvertise = coordinator.pairRecord() != null
        if (autoAdvertise) maybeOpenLink()
    }

    /** Re-read the platform after returning from a settings screen. */
    fun refresh() {
        refreshPlatformStatus()
        migratePeerIdentity()
        if (!listenerAccess.isEnabled()) dropMediaBridge()
        else PrimaryNotificationBridge.replayActiveMediaIfConnected()
        if (autoAdvertise || searchOpen) maybeOpenLink()
    }

    /**
     * The rider tapped Connect (R39, R40): start the rider-facing search and
     * advertise. Returns `false` when the platform refuses; the screen shows the
     * reason instead of a dead button.
     */
    fun connect(): Boolean {
        refreshPlatformStatus()
        startSender()
        rideJournal.onManualReconnect(clock.nowMillis())
        val started = coordinator.startSearch(clock.nowMillis())
        if (started) {
            searchOpen = true
            autoAdvertise = true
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
     * An identity operation that never answered is not cured by waiting, but
     * dropping the link from this side would leave the bars with nothing to
     * reconnect to (story 5): one fresh identity window is the honest retry
     * there. Everything else — no link, a hung search — simply searches again.
     */
    fun retry(): Boolean {
        refreshPlatformStatus()
        startSender()
        rideJournal.onManualReconnect(clock.nowMillis())
        searchOpen = true
        val link = linkSlot.link
        val live = link != null && link.state.value is LinkState.Live
        // A data state is not cured by waiting and not by a new identity window:
        // the peer never wrote its `CCCD`, so the only real retry from a GATT
        // server is to drop the connection and let the bars subscribe again.
        if (link != null && coordinator.state.value is PairingState.LinkUpNoData &&
            linkSlot.release(link)
        ) {
            link.stop()
            coordinator.onPeerDisconnected(clock.nowMillis())
            maybeOpenLink()
            return true
        }
        if (live && coordinator.state.value is PairingState.NoResponse) {
            coordinator.restartIdentity(clock.nowMillis())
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
     * advertising stops, so nothing is left running. No frame is sent and nothing
     * restarts by itself — the screen falls back to the «Подключиться» step, and
     * the next attempt begins only when the rider taps it again.
     */
    fun forgetPair() {
        refreshPlatformStatus()
        stopRide(notifyPeer = false)
        rideSession.onStartRequested()
        coordinator.forgetPair()
        searchOpen = false
        autoAdvertise = false
        advertisingJob?.cancel()
        advertisingJob = null
        identityTickerJob?.cancel()
        identityTickerJob = null
        closeCurrentLink()
        _linkStage.value = LinkState.Closed
    }

    /** Seconds of the running identity check, or `null` when nothing is being checked. */
    fun identitySeconds(): Long? = coordinator.identitySeconds(clock.nowMillis())

    /**
     * The facts the «Identity» diagnostics row prints (INV-5).
     *
     * Read from the model and the link, never guessed by the screen: the rider
     * sends one screenshot, so the row has to answer «дошло ли объявление, что
     * ответило чтение, есть ли bond и идёт ли подписка» on its own.
     */
    fun identityDiagnostics(): DiagnosticIdentity = DiagnosticIdentity(
        announced = coordinator.announced,
        identityReads = coordinator.identityReads,
        verdict = coordinator.verdict,
        bonded = linkSlot.link?.bond?.value == PeerBond.BONDED,
        subscribed = linkSlot.link?.subscribed?.value == true,
    )

    /** The journal of the link: the last eight facts, oldest first (INV-5). */
    fun linkEvents(): List<String> = events.lines().map { it.display() }

    /** The same journal as one text, ready for the clipboard. */
    fun linkEventsText(): String = events.text()

    /** Share this phone's own session journal through the local share sheet (E01-REQ-92). */
    fun exportJournal(chooserTitle: String): Boolean =
        JournalExport.exportAndShare(appContext, journal, JournalDevice.PRIMARY, SystemWallClock, chooserTitle)

    /**
     * Every stream frame goes through the same data gate as the link: a stream
     * frame only leaves with a confirmed identity on a live link. Control
     * frames (`ride_control(end)`) are always queued because the rider's tap
     * must reach the link even while the peer is momentarily away.
     */
    private fun onStreamFrame(frame: Frame) {
        if (frame.type == FrameType.RIDE_CONTROL) {
            enqueue(listOf(frame))
            return
        }
        val link = linkSlot.link ?: return
        if (link.state.value !is LinkState.Live) return
        if (!coordinator.isIdentityConfirmed || !coordinator.isLinkLive) return
        // An ordinary tick must not overtake the announcement/duplicate on a
        // link that has not yet been synced after the peer's hello.
        if (!rideSession.isStreamingOn(link)) return
        enqueue(listOf(frame))
    }

    /**
     * Starts the ride session on the first confirmed live link whose peer has
     * negotiated a compatible schema, or sends the immediate duplicate when the
     * session already streams over a new link (E01-REQ-63..65, E01-REQ-108).
     *
     * The peer's `hello` must have arrived so the effective version is known:
     * a v2.0 peer gets the stream but no `ride_session`, while v2.1 builds
     * queue the announcement before the first telemetry or the duplicate. A
     * ride ended by `ride_control(end)` never restarts by itself; a fresh
     * `ride_control(start)` or a new process opens a new one.
     */
    @Synchronized
    private fun syncRideSession(nowMillis: Long) {
        val link = linkSlot.link ?: return
        if (link.state.value !is LinkState.Live) return
        if (!coordinator.isIdentityConfirmed || !coordinator.isLinkLive) return
        if (coordinator.negotiatedVersion == null) return
        if (mediaReadyLink !== link) {
            mediaReadyLink = link
            activeMediaBridge?.onLinkLive()
        }
        val result = rideSession.sync(
            nowMillis = nowMillis,
            link = link,
            ready = true,
            peerSupportsRideSession = coordinator.peerSupportsRideSession,
        )
        if (result == RideSessionSync.Started) {
            RideSessionService.start(appContext)
        }
    }

    /** A frame from the peer that changes the ride lifecycle. */
    private fun handleRideControl(frame: Frame) {
        val control = frame.payload as? RideControlPayload ?: return
        when (control.action) {
            RideAction.END -> endRide(notifyPeer = false)
            RideAction.START -> {
                rideSession.onStartRequested()
                syncRideSession(clock.nowMillis())
            }
            // Pause/resume do not stop the stream: the primary remains the
            // source of truth and keeps sending the 1 Hz frames.
            RideAction.PAUSE, RideAction.RESUME -> Unit
            else -> Unit
        }
    }

    /**
     * End of ride issued by the rider's notification action (E01-REQ-106) or
     * received from the companion (E01-REQ-66/67). The control frame is queued
     * before the ticker is stopped, so no stream frame can follow it.
     */
    @Synchronized
    private fun endRide(notifyPeer: Boolean) {
        stopRide(notifyPeer)
    }

    @Synchronized
    private fun stopRide(notifyPeer: Boolean) {
        rideSession.end(notifyPeer = notifyPeer, nowMillis = clock.nowMillis())
        RideSessionService.stop(appContext)
    }

    /** Close the link and the scope; the Activity calls this from `onDestroy`. */
    fun stop() {
        stopRide(notifyPeer = false)
        dropMediaBridge()
        mediaReadyLink = null
        PrimaryRideSessionBridge.onEndRide = null
        if (PrimaryNotificationBridge.sink === notificationBridgeSink) {
            PrimaryNotificationBridge.sink = null
        }
        rideWatchJob?.cancel()
        rideWatchJob = null
        advertisingJob?.cancel()
        advertisingJob = null
        backgroundJob?.cancel()
        backgroundJob = null
        unregisterBluetoothReceiver()
        foregroundListener?.let { AppForeground.remove(it) }
        foregroundListener = null
        senderJob?.cancel()
        senderJob = null
        identityTickerJob?.cancel()
        identityTickerJob = null
        searchOpen = false
        autoAdvertise = false
        closeCurrentLink()
        outbound.close()
        scope.cancel()
    }

    private fun refreshPlatformStatus() {
        coordinator.onPlatformStatus(
            permissions = permissions.bleAccess(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT)),
            bluetooth = bluetooth.status(),
        )
    }

    private fun observeForeground() {
        if (foregroundListener != null) return
        val listener: (Boolean) -> Unit = { foreground ->
            if (foreground) {
                backgroundJob?.cancel()
                backgroundJob = null
                if (backgroundStopped) {
                    backgroundStopped = false
                    autoAdvertise = coordinator.pairRecord() != null
                    if (autoAdvertise || searchOpen) maybeOpenLink()
                }
            } else {
                backgroundJob?.cancel()
                backgroundJob = scope.launch {
                    delay(BACKGROUND_STOP_MILLIS)
                    backgroundStopped = true
                    advertisingJob?.cancel()
                    advertisingJob = null
                    closeNonLiveLink()
                }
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

    /** Close the current link and its watcher before a fresh advertising start. */
    private fun closeCurrentLink() {
        watchJob?.cancel()
        watchJob = null
        val link = linkSlot.link ?: return
        if (linkSlot.release(link)) {
            link.stop()
            scope.launch { link.close() }
        }
    }

    /**
     * After the ten-minute background stop only a live link may stay; an
     * advertising-only server is closed and its door reopens on foreground.
     */
    private fun closeNonLiveLink() {
        val link = linkSlot.link ?: return
        if (link.state.value is LinkState.Live) return
        if (!linkSlot.release(link)) return
        watchJob?.cancel()
        watchJob = null
        coordinator.onPeerDisconnected(clock.nowMillis())
        link.stop()
        scope.launch { link.close() }
    }

    private fun startSender() {
        if (senderJob != null) return
        senderJob = scope.launch {
            for (frame in outbound) {
                // One gate for every frame: a closed identity gate means the frame
                // does not reach the transport at all (ADR-006).
                val link = linkSlot.link ?: continue
                val outcome = GatedSender(coordinator, link).send(frame)
                // A confirmed icon frame is what lets the next notification of
                // the same package omit the icon (E04-REQ-59..61, 63).
                when (outcome) {
                    SendOutcome.Sent -> notificationPipeline.onFrameSent(frame)
                    // A writer stuck inside the Bluetooth stack must not leave the
                    // link claiming live while its outbound queue drops frames
                    // (bug 17): report the loss and let the graph re-advertise.
                    SendOutcome.TimedOut -> link.reportDeliveryStalled()
                    else -> Unit
                }
            }
        }
    }

    /**
     * Advertise now if allowed: no link, no platform block, and the restart
     * interval has passed (AD-10). Otherwise schedule one for later.
     */
    private fun maybeOpenLink() {
        if (!searchOpen && !autoAdvertise) return
        if (backgroundStopped) return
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
            val candidate = BlePrimaryTransport(
                context = appContext,
                capabilities = capabilities,
                permissions = permissions,
                clock = clock,
                localDeviceId = localDeviceId,
                events = events,
                onDrop = { kind -> rideJournal.onDrop(kind) },
            )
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

        // Identity is served from the GATT callback, synchronously: the read that
        // follows the write has to see the verdict, not a coroutine hop later.
        link.identityAuthority = object : IdentityAuthority {
            override fun onAnnounce(
                announcement: PeerAnnouncement,
                address: String,
                bonded: Boolean,
                nowMillis: Long,
            ): IdentityValue = wakeLock.withTimeout {
                coordinator.onPeerAnnounce(announcement, address, nowMillis, bonded)
            }

            override fun onBond(bonded: Boolean, nowMillis: Long): IdentityValue =
                wakeLock.withTimeout { coordinator.onPeerBond(bonded, nowMillis) }

            override fun onServed() = coordinator.onIdentityServed()
        }

        startIdentityTicker()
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
                    journalLinkState(state)
                    when (state) {
                        is LinkState.Live -> {
                            val now = clock.nowMillis()
                            enqueue(coordinator.onLinkLive(now))
                            syncRideSession(now)
                        }
                        is LinkState.Lost -> {
                            // The session stays alive while the link is gone;
                            // a restored link is a new stream target and gets
                            // the immediate duplicate with the same id.
                            wasIdentityConfirmed = false
                            mediaReadyLink = null
                            rideSession.onLinkLost()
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
                    handleRideControl(frame)
                    handleMediaCommand(frame)
                    enqueue(coordinator.onFrame(frame, clock.nowMillis()))
                    // A compatible companion hello decides whether the
                    // session may announce itself; act on it without waiting
                    // for the next identity tick.
                    syncRideSession(clock.nowMillis())
                }
            }
            launch {
                link.subscribed.collect { subscribed ->
                    coordinator.onSubscriptionChanged(subscribed, link.subscriptionFailure.value)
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
                }
            }
        }
    }

    /**
     * The identity clock (R43): one op window per allowed retry, then «Не
     * отвечает»; and the data state when a confirmed identity has no
     * subscription (INV-5).
     */
    private fun startIdentityTicker() {
        if (identityTickerJob != null) return
        identityTickerJob = scope.launch {
            while (isActive) {
                delay(IDENTITY_TICK_MILLIS)
                val now = clock.nowMillis()
                // The bond broadcast can be missed: read the connected peer's
                // own bond state as the fallback before the identity clock runs.
                linkSlot.link?.refreshBond()
                coordinator.onTick(now)
                if (coordinator.isIdentityConfirmed && !wasIdentityConfirmed) {
                    wasIdentityConfirmed = true
                    migratePeerIdentity()
                }
                // The link may go live before the verdict. The session hello is
                // due once both are true, and the identity clock is where a
                // late verdict is noticed without another link event.
                enqueue(coordinator.sessionHello(now))
                // Identity may be confirmed a moment after the link becomes
                // live; this is where the stream learns about it.
                syncRideSession(now)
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
        rideJournal.onLinkState(name, reason)
    }

    private fun enqueue(frames: List<Frame>) {
        frames.forEach { outbound.trySend(it) }
    }

    private companion object {
        /** Outbound capacity: the session frames, not the data stream. */
        const val OUTBOUND_CAPACITY: Int = 64

        /** Step of the identity clock: a five-second window is checked with 250 ms of slack. */
        const val IDENTITY_TICK_MILLIS: Long = 250L

        /** AD-10: more than ten minutes in the background stops the attempts. */
        const val BACKGROUND_STOP_MILLIS: Long = 600_000L
    }
}
