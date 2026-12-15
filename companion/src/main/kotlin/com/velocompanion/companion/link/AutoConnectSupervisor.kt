package com.velocompanion.companion.link

import com.velocompanion.companion.platform.BluetoothStatus
import kotlin.math.roundToLong
import kotlin.random.Random

/**
 * Auto-connect policy of the handlebar phone (R51, R52, E01-REQ-52..54, AD-10).
 *
 * The supervisor is a pure value machine: time comes in as an argument, jitter
 * comes from an injectable source, and everything it wants the radio to do is a
 * [AutoConnectCommand]. The graph executes the commands on the GATT client and
 * feeds link and platform facts back. This is the only way the 1/2/4/8/15 s
 * schedule, the scan budget and the ten-minute background stop can be proved on
 * the JVM without two phones (ADR-014).
 */
enum class AutoConnectMode {
    AUTO_CONNECT,
    SCAN,
}

/** Why no attempt is running right now. */
enum class AutoConnectBlockReason {
    BLUETOOTH_OFF,
    NO_ADAPTER,
    PERMISSIONS,
}

/** Why a running schedule was stopped and will resume only on a new trigger. */
enum class AutoConnectStopReason {
    BACKGROUND,
    RIDE_ENDED,
}

/** What the rider-facing screen and the diagnostics read as one value. */
sealed interface AutoConnectPhase {

    /** No pair record: the onboarding pairing flow owns the radio. */
    data object Inactive : AutoConnectPhase

    /** A record exists but the OS bond does not: pairing is needed on the primary (INV-20). */
    data object NeedsPairing : AutoConnectPhase

    /** One `connectGatt(address, autoConnect = true)` attempt is in flight. */
    data object Connecting : AutoConnectPhase

    /** Waiting for the next attempt; [mode] says autoConnect or the scan fallback. */
    data class Waiting(val mode: AutoConnectMode, val nextAttemptAtMillis: Long) : AutoConnectPhase

    /** A bounded 10 s scan window is running. */
    data class Scanning(val startedAtMillis: Long) : AutoConnectPhase

    /** The link is up. */
    data class Connected(val sinceMillis: Long) : AutoConnectPhase

    /** The platform forbids attempts; the state names the reason (INV-5). */
    data class Blocked(val reason: AutoConnectBlockReason) : AutoConnectPhase

    /** Attempts stopped by lifecycle; foreground/new ride resumes. */
    data class Stopped(val reason: AutoConnectStopReason) : AutoConnectPhase
}

/**
 * One value the screen and the diagnostics block read (the story's `LinkSnapshot`:
 * state and the time of the next retry come from the same source).
 */
data class AutoConnectSnapshot(
    val phase: AutoConnectPhase = AutoConnectPhase.Inactive,
    val attempt: Int = 0,
    val failures: Int = 0,
    val scanWindowsUsed: Int = 0,
    val attemptInFlight: Boolean = false,
    val nextMode: AutoConnectMode? = null,
    val nextAttemptAtMillis: Long? = null,
) {

    /** Milliseconds until the next attempt, or `null` when nothing is scheduled. */
    fun retryInMillis(nowMillis: Long): Long? =
        nextAttemptAtMillis?.let { (it - nowMillis).coerceAtLeast(0L) }

    /** Seconds shown next to «Повторяем через…», rounded up so 0.2 s is not "через 0 с". */
    fun retryInSeconds(nowMillis: Long): Long? =
        retryInMillis(nowMillis)?.let { (it + 999L) / 1_000L }
}

/** What the supervisor asks the transport to do. */
sealed interface AutoConnectCommand {

    /** Close any current link and open `connectGatt(address, autoConnect = true)`. */
    data class Connect(val address: String) : AutoConnectCommand

    /** Close any current link and start a bounded fallback scan for this address. */
    data class Scan(val address: String) : AutoConnectCommand

    /** Close the current link or scan; no new attempt is started by this command. */
    data object StopCurrent : AutoConnectCommand
}

/** Numbers of the policy, one place per rule (ADR-010). */
data class AutoConnectPolicyConfig(
    val retryDelaysMillis: List<Long> = DEFAULT_RETRY_DELAYS_MILLIS,
    val jitterFraction: Double = DEFAULT_JITTER_FRACTION,
    val maxRetryDelayMillis: Long = DEFAULT_MAX_RETRY_DELAY_MILLIS,
    val stableMillis: Long = DEFAULT_STABLE_MILLIS,
    val scanWindowMillis: Long = DEFAULT_SCAN_WINDOW_MILLIS,
    val scanIntervalMillis: Long = DEFAULT_SCAN_INTERVAL_MILLIS,
    val maxScanWindows: Int = DEFAULT_MAX_SCAN_WINDOWS,
    val scanAfterFailures: Int = DEFAULT_SCAN_AFTER_FAILURES,
    val scanAfterOutageMillis: Long = DEFAULT_SCAN_AFTER_OUTAGE_MILLIS,
    val backgroundStopMillis: Long = DEFAULT_BACKGROUND_STOP_MILLIS,
) {

    init {
        require(retryDelaysMillis.isNotEmpty()) { "the retry schedule needs at least one step" }
        require(retryDelaysMillis.all { it > 0L }) { "retry steps must be positive: $retryDelaysMillis" }
        require(jitterFraction in 0.0..1.0) { "jitter must be a fraction: $jitterFraction" }
        require(maxRetryDelayMillis > 0L) { "the delay ceiling must be positive" }
        require(stableMillis > 0L) { "the stable-link threshold must be positive" }
        require(scanWindowMillis > 0L) { "the scan window must be positive" }
        require(scanIntervalMillis > 0L) { "the scan interval must be positive" }
        require(maxScanWindows >= 0) { "the scan window cap cannot be negative" }
        require(scanAfterFailures >= 1) { "at least one failure is needed before a scan" }
        require(scanAfterOutageMillis > 0L) { "the outage threshold must be positive" }
        require(backgroundStopMillis > 0L) { "the background stop must be positive" }
    }

    companion object {
        val DEFAULT_RETRY_DELAYS_MILLIS: List<Long> = listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L)
        const val DEFAULT_JITTER_FRACTION: Double = 0.20
        const val DEFAULT_MAX_RETRY_DELAY_MILLIS: Long = 15_000L
        const val DEFAULT_STABLE_MILLIS: Long = 30_000L
        const val DEFAULT_SCAN_WINDOW_MILLIS: Long = 10_000L
        const val DEFAULT_SCAN_INTERVAL_MILLIS: Long = 60_000L
        const val DEFAULT_MAX_SCAN_WINDOWS: Int = 3
        const val DEFAULT_SCAN_AFTER_FAILURES: Int = 3
        const val DEFAULT_SCAN_AFTER_OUTAGE_MILLIS: Long = 30_000L
        const val DEFAULT_BACKGROUND_STOP_MILLIS: Long = 600_000L
    }
}

/**
 * The 1/2/4/8/15 s series with ±20 % jitter and a 15 s ceiling.
 *
 * [peekDelayMillis] and [consumeDelayMillis] return the same sampled value for
 * the current step, so a jitter draw is never silently redone between deciding
 * how long an attempt may live and starting the next one. The step advances only
 * when [consumeDelayMillis] is called; [reset] puts the series back to 1 s after
 * a 30 s stable link, a new foreground start or another fresh schedule.
 */
class ReconnectSchedule(
    private val config: AutoConnectPolicyConfig = AutoConnectPolicyConfig(),
    private val jitter: () -> Double = {
        Random.nextDouble(
            -AutoConnectPolicyConfig.DEFAULT_JITTER_FRACTION,
            AutoConnectPolicyConfig.DEFAULT_JITTER_FRACTION,
        )
    },
) {

    private var index: Int = 0
    private var cachedMillis: Long? = null

    /** The delay of the current step, sampled once. */
    fun peekDelayMillis(): Long = cachedMillis ?: sampleDelay(config.retryDelaysMillis[index]).also {
        cachedMillis = it
    }

    /** Consume the current step and move to the next (clamped at the ceiling step). */
    fun consumeDelayMillis(): Long {
        val delay = peekDelayMillis()
        if (index < config.retryDelaysMillis.lastIndex) index++
        cachedMillis = null
        return delay
    }

    /** The series restarts at 1 s. */
    fun reset() {
        index = 0
        cachedMillis = null
    }

    private fun sampleDelay(baseMillis: Long): Long {
        val fraction = jitter().coerceIn(-config.jitterFraction, config.jitterFraction)
        val sampled = (baseMillis * (1.0 + fraction)).roundToLong()
        return sampled.coerceIn(1L, minOf(config.maxRetryDelayMillis, Long.MAX_VALUE))
    }
}

/**
 * The whole auto-connect schedule as a pure machine (R51, R52, ADR-010).
 *
 * `companion` is the GATT client, so it owns the attempts. A pending
 * `autoConnect=true` connection is re-armed at the next schedule interval; this
 * is not counted as a failed GATT attempt (the OS has not failed, it simply has
 * not found the peer yet). Three explicit GATT failures — or 30 s without any
 * link — open the bounded scan fallback. A scan is 10 s, starts at most once per
 * 60 s and at most three windows in a row; after the third window the schedule
 * returns to `autoConnect` and does not scan again until a connection succeeds.
 *
 * Every entry point is [Synchronized]: the graph calls it from the ticker, the
 * link callbacks and the UI, and a snapshot must never mix two transitions.
 */
class AutoConnectSupervisor(
    private val config: AutoConnectPolicyConfig = AutoConnectPolicyConfig(),
    private val jitter: () -> Double = {
        Random.nextDouble(
            -AutoConnectPolicyConfig.DEFAULT_JITTER_FRACTION,
            AutoConnectPolicyConfig.DEFAULT_JITTER_FRACTION,
        )
    },
) {

    private val schedule = ReconnectSchedule(config, jitter)

    private var address: String? = null
    private var bonded: Boolean = false
    private var bluetooth: BluetoothStatus = BluetoothStatus.OFF
    private var permissionsGranted: Boolean = false
    private var foreground: Boolean = true
    private var backgroundSince: Long? = null
    private var rideEnded: Boolean = false
    private var haltedByBackground: Boolean = false

    private var linkUp: Boolean = false
    private var stableSince: Long? = null
    private var stableResetDone: Boolean = false

    private var phase: AutoConnectPhase = AutoConnectPhase.Inactive
    private var attempt: Int = 0
    private var failures: Int = 0
    private var scanWindows: Int = 0
    private var scanExhausted: Boolean = false
    private var lastScanStartedAt: Long? = null
    private var scanStartedAt: Long? = null
    private var nextAttemptAt: Long? = null
    private var nextMode: AutoConnectMode? = null
    private var attemptDeadlineAt: Long? = null
    private var attemptInFlight: Boolean = false
    private var outageSince: Long? = null

    /** The screen and the diagnostics read this one value. */
    var snapshot: AutoConnectSnapshot = AutoConnectSnapshot()
        private set

    /**
     * Platform, record and lifecycle facts. Called at start, on a Bluetooth or
     * permission change and on every ticker tick; it is idempotent.
     */
    @Synchronized
    fun update(
        nowMillis: Long,
        address: String?,
        bonded: Boolean,
        bluetooth: BluetoothStatus,
        permissionsGranted: Boolean,
        foreground: Boolean,
        rideEnded: Boolean,
    ): List<AutoConnectCommand> {
        this.address = address
        this.bonded = bonded
        this.bluetooth = bluetooth
        this.permissionsGranted = permissionsGranted
        this.rideEnded = rideEnded

        if (foreground != this.foreground) {
            if (foreground) {
                backgroundSince = null
                haltedByBackground = false
            } else {
                backgroundSince = nowMillis
            }
            this.foreground = foreground
        }

        val commands = mutableListOf<AutoConnectCommand>()

        if (address == null) {
            if (isActive()) {
                stopOperations()
                phase = AutoConnectPhase.Inactive
                commands += AutoConnectCommand.StopCurrent
            } else {
                phase = AutoConnectPhase.Inactive
                stopOperations()
            }
            return publish(commands)
        }

        val block = when {
            bluetooth == BluetoothStatus.NO_ADAPTER -> AutoConnectBlockReason.NO_ADAPTER
            bluetooth == BluetoothStatus.OFF -> AutoConnectBlockReason.BLUETOOTH_OFF
            !permissionsGranted -> AutoConnectBlockReason.PERMISSIONS
            else -> null
        }
        if (block != null) {
            val wasActive = isActive()
            stopOperations()
            phase = AutoConnectPhase.Blocked(block)
            if (wasActive) commands += AutoConnectCommand.StopCurrent
            return publish(commands)
        }

        if (!bonded) {
            val wasActive = isActive()
            stopOperations()
            phase = AutoConnectPhase.NeedsPairing
            if (wasActive) commands += AutoConnectCommand.StopCurrent
            return publish(commands)
        }

        if (rideEnded) {
            val wasActive = isActive()
            stopOperations()
            linkUp = false
            stableSince = null
            phase = AutoConnectPhase.Stopped(AutoConnectStopReason.RIDE_ENDED)
            if (wasActive) commands += AutoConnectCommand.StopCurrent
            return publish(commands)
        }

        val backgroundAt = backgroundSince
        if (!foreground && backgroundAt != null && nowMillis - backgroundAt >= config.backgroundStopMillis) {
            if (linkUp) {
                // A live link is not an attempt; keep it, but never schedule a retry
                // after it drops while the ten-minute stop still holds.
                haltedByBackground = true
                phase = AutoConnectPhase.Connected(stableSince ?: nowMillis)
                return publish(commands)
            }
            val wasActive = isActive()
            stopOperations()
            haltedByBackground = true
            phase = AutoConnectPhase.Stopped(AutoConnectStopReason.BACKGROUND)
            if (wasActive) commands += AutoConnectCommand.StopCurrent
            return publish(commands)
        }

        val wasStopped = phase is AutoConnectPhase.Blocked ||
            phase is AutoConnectPhase.Stopped ||
            phase is AutoConnectPhase.NeedsPairing ||
            phase is AutoConnectPhase.Inactive

        if (linkUp) {
            if (phase !is AutoConnectPhase.Connected) phase = AutoConnectPhase.Connected(stableSince ?: nowMillis)
            return publish(commands)
        }

        if (wasStopped) {
            // A fresh start: Bluetooth came back, permissions were granted, the
            // app returned to the foreground or the bond was restored.
            resetForFreshStart()
            return publish(commands + startAttempt(nowMillis))
        }

        return publish(commands)
    }

    /**
     * The link is up (subscription + identity path). A stable 30 s link resets
     * the schedule; anything shorter keeps the current step for the next drop.
     */
    @Synchronized
    fun onLinkUp(nowMillis: Long): List<AutoConnectCommand> {
        if (linkUp && phase is AutoConnectPhase.Connected) return publish(emptyList())
        linkUp = true
        attemptInFlight = false
        attemptDeadlineAt = null
        scanStartedAt = null
        nextAttemptAt = null
        nextMode = null
        outageSince = null
        stableSince = nowMillis
        stableResetDone = false
        failures = 0
        // A successful connection ends the current run of consecutive scan windows.
        scanWindows = 0
        scanExhausted = false
        phase = AutoConnectPhase.Connected(nowMillis)
        return publish(emptyList())
    }

    /**
     * A link that was up dropped. The first retry waits on the current schedule
     * step; the 30 s stability reset is what makes it 1 s again.
     */
    @Synchronized
    fun onLinkDown(nowMillis: Long): List<AutoConnectCommand> {
        val hadStability = stableSince
        if (hadStability != null && nowMillis - hadStability >= config.stableMillis) {
            schedule.reset()
        }
        linkUp = false
        stableSince = null
        outageSince = nowMillis
        failures = 0
        attemptInFlight = false
        attemptDeadlineAt = null

        if (address == null) {
            phase = AutoConnectPhase.Inactive
            return publish(emptyList())
        }
        if (rideEnded) {
            phase = AutoConnectPhase.Stopped(AutoConnectStopReason.RIDE_ENDED)
            return publish(emptyList())
        }
        val backgroundAt = backgroundSince
        if (!foreground && backgroundAt != null &&
            nowMillis - backgroundAt >= config.backgroundStopMillis
        ) {
            haltedByBackground = true
            phase = AutoConnectPhase.Stopped(AutoConnectStopReason.BACKGROUND)
            return publish(emptyList())
        }
        blockReason()?.let { reason ->
            phase = AutoConnectPhase.Blocked(reason)
            return publish(emptyList())
        }
        if (!bonded) {
            phase = AutoConnectPhase.NeedsPairing
            return publish(emptyList())
        }

        val delay = schedule.consumeDelayMillis()
        nextAttemptAt = nowMillis + delay
        nextMode = AutoConnectMode.AUTO_CONNECT
        phase = AutoConnectPhase.Waiting(AutoConnectMode.AUTO_CONNECT, nextAttemptAt!!)
        return publish(emptyList())
    }

    /**
     * A GATT connect attempt failed with a callback (the OS gave a status, or the
     * stack refused the call). Three of these open the scan fallback.
     */
    @Synchronized
    fun onAttemptFailed(nowMillis: Long): List<AutoConnectCommand> {
        if (!attemptInFlight) return publish(emptyList())
        attemptInFlight = false
        attemptDeadlineAt = null
        failures++

        if (isStoppedOrBlocked()) return publish(emptyList())

        if (scanTriggerActive(nowMillis) && canScan(nowMillis)) {
            return publish(startScan(nowMillis, preempt = false))
        }

        val delay = schedule.consumeDelayMillis()
        nextAttemptAt = nowMillis + delay
        nextMode = AutoConnectMode.AUTO_CONNECT
        phase = AutoConnectPhase.Waiting(AutoConnectMode.AUTO_CONNECT, nextAttemptAt!!)
        return publish(emptyList())
    }

    /** The bounded scan window could not start or died early. */
    @Synchronized
    fun onScanFailed(nowMillis: Long): List<AutoConnectCommand> {
        if (phase !is AutoConnectPhase.Scanning) return publish(emptyList())
        return publish(finishScanWindow(nowMillis))
    }

    /**
     * The rider tapped Connect (or «Подключиться сейчас»): attempt immediately,
     * whatever the schedule was waiting for. No attempt is made while blocked.
     */
    @Synchronized
    fun onConnectTapped(nowMillis: Long): List<AutoConnectCommand> {
        if (address == null || linkUp || attemptInFlight) return publish(emptyList())
        if (phase is AutoConnectPhase.Blocked ||
            phase is AutoConnectPhase.Stopped ||
            phase is AutoConnectPhase.NeedsPairing ||
            phase is AutoConnectPhase.Inactive
        ) {
            return publish(emptyList())
        }
        schedule.reset()
        failures = 0
        nextAttemptAt = null
        nextMode = null
        scanStartedAt = null
        return publish(startAttempt(nowMillis))
    }

    /**
     * Retry from a diagnosis: the graph has already closed the current link and
     * wants a fresh autoConnect attempt now, even if the supervisor still thought
     * the link was up or an attempt was in flight. The scan budget is kept (it is
     * a hard energy rule), the schedule restarts at 1 s. A blocked device, a
     * missing bond or a stopped schedule still yields no attempt.
     */
    @Synchronized
    fun reconnectNow(nowMillis: Long): List<AutoConnectCommand> {
        if (address == null ||
            phase is AutoConnectPhase.Blocked ||
            phase is AutoConnectPhase.Stopped ||
            phase is AutoConnectPhase.NeedsPairing ||
            phase is AutoConnectPhase.Inactive
        ) {
            return publish(emptyList())
        }
        schedule.reset()
        failures = 0
        linkUp = false
        stableSince = null
        stableResetDone = false
        attemptInFlight = false
        attemptDeadlineAt = null
        nextAttemptAt = null
        nextMode = null
        scanStartedAt = null
        outageSince = nowMillis
        return publish(startAttempt(nowMillis))
    }

    /**
     * Advance the clock: re-arm a pending autoConnect attempt, finish a scan
     * window, start the next scheduled action, or stop after the ten-minute
     * background stay. A stable 30 s link resets the schedule here.
     */
    @Synchronized
    fun tick(nowMillis: Long): List<AutoConnectCommand> {
        val commands = mutableListOf<AutoConnectCommand>()

        if (phase is AutoConnectPhase.Inactive ||
            phase is AutoConnectPhase.NeedsPairing ||
            phase is AutoConnectPhase.Blocked ||
            phase is AutoConnectPhase.Stopped
        ) {
            return publish(commands)
        }

        if (linkUp) {
            val since = stableSince
            if (since != null && !stableResetDone && nowMillis - since >= config.stableMillis) {
                stableResetDone = true
                schedule.reset()
                failures = 0
            }
            return publish(commands)
        }

        val backgroundAt = backgroundSince
        if (!foreground && backgroundAt != null &&
            nowMillis - backgroundAt >= config.backgroundStopMillis
        ) {
            if (linkUp) {
                haltedByBackground = true
                return publish(commands)
            }
            val wasActive = isActive()
            stopOperations()
            haltedByBackground = true
            phase = AutoConnectPhase.Stopped(AutoConnectStopReason.BACKGROUND)
            if (wasActive) commands += AutoConnectCommand.StopCurrent
            return publish(commands)
        }

        if (phase is AutoConnectPhase.Scanning) {
            val started = scanStartedAt
            if (started != null && nowMillis - started >= config.scanWindowMillis) {
                commands += finishScanWindow(nowMillis)
            }
            return publish(commands)
        }

        // While the fallback is needed and the 60 s scan budget allows it, a scan
        // wins over an autoConnect wait or an in-flight pending attempt: close the
        // attempt first, then scan (never both at once).
        if (scanTriggerActive(nowMillis) && canScan(nowMillis)) {
            val preempt = attemptInFlight
            commands += startScan(nowMillis, preempt = preempt)
            return publish(commands)
        }

        when (val current = phase) {
            is AutoConnectPhase.Waiting -> {
                val due = nextAttemptAt ?: current.nextAttemptAtMillis
                if (nowMillis >= due) {
                    if (current.mode == AutoConnectMode.SCAN) {
                        commands += startScan(nowMillis, preempt = false)
                    } else {
                        commands += startAttempt(nowMillis)
                    }
                }
            }

            is AutoConnectPhase.Connecting -> {
                val deadline = attemptDeadlineAt
                if (attemptInFlight && deadline != null && nowMillis >= deadline) {
                    // The pending autoConnect did not fail; it is re-armed at the
                    // next schedule step. The dwell itself was the step interval.
                    schedule.consumeDelayMillis()
                    commands += startAttempt(nowMillis)
                }
            }

            else -> Unit
        }
        return publish(commands)
    }

    private fun startAttempt(nowMillis: Long): List<AutoConnectCommand> {
        val current = address ?: return emptyList()
        if (outageSince == null) outageSince = nowMillis
        linkUp = false
        attemptInFlight = true
        attempt++
        attemptDeadlineAt = nowMillis + schedule.peekDelayMillis()
        nextAttemptAt = null
        nextMode = null
        stableSince = null
        stableResetDone = false
        phase = AutoConnectPhase.Connecting
        return listOf(AutoConnectCommand.Connect(current))
    }

    private fun startScan(nowMillis: Long, preempt: Boolean): List<AutoConnectCommand> {
        val current = address ?: return emptyList()
        val commands = mutableListOf<AutoConnectCommand>()
        if (preempt) commands += AutoConnectCommand.StopCurrent
        attemptInFlight = false
        attemptDeadlineAt = null
        nextAttemptAt = null
        nextMode = null
        schedule.reset()
        scanStartedAt = nowMillis
        lastScanStartedAt = nowMillis
        scanWindows++
        phase = AutoConnectPhase.Scanning(nowMillis)
        commands += AutoConnectCommand.Scan(current)
        return commands
    }

    private fun finishScanWindow(nowMillis: Long): List<AutoConnectCommand> {
        scanStartedAt = null
        val commands = mutableListOf<AutoConnectCommand>()
        commands += AutoConnectCommand.StopCurrent
        if (scanWindows >= config.maxScanWindows) {
            // Three windows in a row are spent: back to autoConnect and no more
            // scans until a successful connection resets the run.
            scanExhausted = true
            failures = 0
            schedule.reset()
            commands += startAttempt(nowMillis)
        } else {
            val lastStart = lastScanStartedAt ?: nowMillis
            val next = lastStart + config.scanIntervalMillis
            nextAttemptAt = next
            nextMode = AutoConnectMode.SCAN
            phase = AutoConnectPhase.Waiting(AutoConnectMode.SCAN, next)
        }
        return commands
    }

    private fun scanTriggerActive(nowMillis: Long): Boolean {
        if (failures >= config.scanAfterFailures) return true
        val outage = outageSince ?: return false
        return nowMillis - outage >= config.scanAfterOutageMillis
    }

    private fun canScan(nowMillis: Long): Boolean {
        if (scanExhausted || scanWindows >= config.maxScanWindows) return false
        val last = lastScanStartedAt ?: return true
        return nowMillis - last >= config.scanIntervalMillis
    }

    private fun blockReason(): AutoConnectBlockReason? = when {
        bluetooth == BluetoothStatus.NO_ADAPTER -> AutoConnectBlockReason.NO_ADAPTER
        bluetooth == BluetoothStatus.OFF -> AutoConnectBlockReason.BLUETOOTH_OFF
        !permissionsGranted -> AutoConnectBlockReason.PERMISSIONS
        else -> null
    }

    private fun isStoppedOrBlocked(): Boolean =
        phase is AutoConnectPhase.Blocked ||
            phase is AutoConnectPhase.Stopped ||
            phase is AutoConnectPhase.NeedsPairing ||
            phase is AutoConnectPhase.Inactive ||
            rideEnded

    private fun isActive(): Boolean = when (phase) {
        is AutoConnectPhase.Inactive,
        is AutoConnectPhase.NeedsPairing,
        is AutoConnectPhase.Blocked,
        is AutoConnectPhase.Stopped,
        -> false

        else -> true
    }

    private fun stopOperations() {
        linkUp = false
        stableSince = null
        stableResetDone = false
        attemptInFlight = false
        attemptDeadlineAt = null
        nextAttemptAt = null
        nextMode = null
        scanStartedAt = null
    }

    private fun resetForFreshStart() {
        schedule.reset()
        linkUp = false
        failures = 0
        scanWindows = 0
        scanExhausted = false
        lastScanStartedAt = null
        scanStartedAt = null
        outageSince = null
        stableSince = null
        stableResetDone = false
        attemptDeadlineAt = null
        nextAttemptAt = null
        nextMode = null
        attemptInFlight = false
    }

    private fun publish(commands: List<AutoConnectCommand>): List<AutoConnectCommand> {
        val mode = when (val p = phase) {
            is AutoConnectPhase.Waiting -> p.mode
            is AutoConnectPhase.Connecting -> AutoConnectMode.AUTO_CONNECT
            is AutoConnectPhase.Scanning -> AutoConnectMode.SCAN
            else -> null
        }
        val nextAt = when (val p = phase) {
            is AutoConnectPhase.Waiting -> p.nextAttemptAtMillis
            is AutoConnectPhase.Connecting -> attemptDeadlineAt
            is AutoConnectPhase.Scanning -> scanStartedAt?.plus(config.scanWindowMillis)
            else -> null
        }
        snapshot = AutoConnectSnapshot(
            phase = phase,
            attempt = attempt,
            failures = failures,
            scanWindowsUsed = scanWindows,
            attemptInFlight = attemptInFlight,
            nextMode = mode,
            nextAttemptAtMillis = nextAt,
        )
        return commands
    }
}
