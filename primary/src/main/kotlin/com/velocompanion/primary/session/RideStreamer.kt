package com.velocompanion.primary.session

import com.velocompanion.primary.platform.MonotonicClock
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.PositionPayload
import com.velocompanion.protocol.payload.RideAction
import com.velocompanion.protocol.payload.RideControlPayload
import com.velocompanion.protocol.payload.TelemetryPayload
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Поток `telemetry` + `position` 1 Гц (E01-REQ-63..69, ADR-004, ADR-007).
 *
 * Один компонент владеет каденцией: тикер отправляет кадры сразу на старте
 * сессии и затем раз в секунду. `duplicateNow()` заставляет тот же тикер
 * отправить пару немедленно после восстановления связи, не дожидаясь
 * следующего тика (E01-REQ-65, ADR-007). При `end()` сначала уходит
 * `ride_control(action=end)`, и только потом гаснут тикер и источник позиции
 * (E01-REQ-66/67/106).
 *
 * Оба кадра собираются здесь из одного [RideMetricsSnapshot], поэтому
 * `telemetry` и `position` одного тика говорят об одном и том же моменте.
 * `telemetry` и `position` не bulk-кадры и всегда ровно 20 байт — фрагментация
 * к ним не применяется даже при `attPayload = 20` (MTU 23, E01-REQ-69).
 *
 * [send] не приостанавливается: граф ставит кадр в исходящую очередь, а
 * транспорт живёт за швом. Вызывается он вне замка состояния: кадры сначала
 * строятся под замком и попадают в FIFO-очередь, которую один поток отдаёт
 * наружу уже после его освобождения. Отмена области видимости гасит тикер, не
 * вызывая `end`: это остановка процесса, а не конец поездки.
 */
class RideStreamer(
    private val scope: CoroutineScope,
    private val clock: MonotonicClock,
    private val metrics: RideMetricsEngine,
    private val nextSeq: () -> Int,
    private val send: (Frame) -> Unit,
    private val tickMillis: Long = TICK_MILLIS,
) {

    init {
        require(tickMillis > 0L) { "tick must be positive: $tickMillis" }
    }

    private val lock = Any()
    private var active: Boolean = false
    private var job: Job? = null

    /**
     * Кадры, построенные под [lock], но ещё не переданные в [send].
     *
     * [send] — внешний код (граф, журнал, исходящая очередь): он не должен
     * вызываться под замком, иначе тик держит замок стримера и заходит в
     * `RideSessionController`, пока `sync` держит замок контроллера и заходит
     * в стример. Очередь сохраняет порядок построения, а drain идёт вне замка.
     */
    private val outbox = ArrayDeque<Frame>()
    private var draining: Boolean = false

    /** Идёт ли сейчас поток; после `end` — `false`. */
    val isActive: Boolean
        get() = synchronized(lock) { active }

    /**
     * Старт сессии: первый кадр уходит сразу, следующие — раз в [tickMillis].
     * Повторный вызов, пока сессия жива, ничего не делает.
     */
    fun start(nowMillis: Long = clock.nowMillis()) {
        synchronized(lock) {
            if (active) return
            active = true
            metrics.start(nowMillis)
            outbox.addAll(framesLocked(nowMillis, gapBefore = false))
            job = scope.launch {
                while (isActive) {
                    delay(tickMillis)
                    synchronized(lock) {
                        if (active) outbox.addAll(framesLocked(clock.nowMillis(), gapBefore = false))
                    }
                    drainOutbox()
                }
            }
        }
        drainOutbox()
    }

    /**
     * Немедленный дубль `telemetry` + `position` после реконнекта
     * (E01-REQ-65). Позиция помечается `gapBefore`, чтобы `companion` знал о
     * разрыве линии трека (ADR-007); каденция тикера не сбрасывается.
     */
    fun duplicateNow(
        nowMillis: Long = clock.nowMillis(),
        gapBefore: Boolean = true,
    ) {
        synchronized(lock) {
            if (!active) return
            outbox.addAll(framesLocked(nowMillis, gapBefore))
        }
        drainOutbox()
    }

    /**
     * Конец поездки. При [notifyPeer] `ride_control(end)` ставится в очередь до
     * остановки потока (E01-REQ-106); после этого ни одного `telemetry`/`position`
     * кадра не отправляется. Повторный вызов безопасен.
     */
    fun end(notifyPeer: Boolean, nowMillis: Long = clock.nowMillis()) {
        synchronized(lock) {
            if (!active) return
            if (notifyPeer) {
                outbox.addLast(
                    Frame(
                        seq = nextSeq(),
                        payload = RideControlPayload(RideAction.END),
                    ),
                )
            }
            active = false
            job?.cancel()
            job = null
            metrics.stop()
        }
        drainOutbox()
    }

    /**
     * Отправляет накопленные кадры в порядке построения. Замок держится только
     * на чтении очереди; [send] вызывается без него. Одновременно дренаж ведёт
     * один поток: остальные видят [draining] и оставляют свои кадры ему.
     */
    private fun drainOutbox() {
        synchronized(lock) {
            if (draining || outbox.isEmpty()) return
            draining = true
        }
        try {
            while (true) {
                val batch = synchronized(lock) {
                    if (outbox.isEmpty()) {
                        draining = false
                        return
                    }
                    val next = outbox.toList()
                    outbox.clear()
                    next
                }
                batch.forEach { frame -> send(frame) }
            }
        } catch (failure: Throwable) {
            synchronized(lock) { draining = false }
            throw failure
        }
    }

    /** Строит пару кадров одного замера. Вызывается только под [lock]. */
    private fun framesLocked(nowMillis: Long, gapBefore: Boolean): List<Frame> {
        val snapshot = metrics.onTick(nowMillis)
        val speedCentimeters = (snapshot.speedMetersPerSecond * 100.0)
            .roundToInt()
            .coerceIn(0, 0xFFFF)
        val telemetry = Frame(
            seq = nextSeq(),
            payload = TelemetryPayload(
                speedCentimetersPerSecond = speedCentimeters,
                distanceMeters = snapshot.distanceMeters.coerceIn(0, 0xFFFF_FFFFL),
                elapsedSeconds = snapshot.elapsedSeconds.coerceIn(0, 0xFFFF_FFFFL),
                sampledAtMillis = snapshot.sampledAtMillis.coerceIn(0, 0xFFFF_FFFFL),
                batteryPercent = snapshot.batteryPercent.coerceIn(0, 0xFF),
                gpsFix = snapshot.gpsFix,
                gpsStale = snapshot.gpsStale,
                rideRunning = snapshot.rideRunning,
            ),
        )
        val position = Frame(
            seq = nextSeq(),
            payload = PositionPayload(
                latitudeE7 = if (snapshot.hasPosition) snapshot.latitudeE7 else 0,
                longitudeE7 = if (snapshot.hasPosition) snapshot.longitudeE7 else 0,
                speedCentimetersPerSecond = speedCentimeters,
                accuracyDecimeters = if (snapshot.hasPosition) snapshot.accuracyDecimeters else 0,
                fixQuality = snapshot.gpsFix,
                ownFix = false,
                gapBefore = gapBefore,
                sampledAtMillis = snapshot.sampledAtMillis.coerceIn(0, 0xFFFF_FFFFL),
            ),
        )
        return listOf(telemetry, position)
    }

    companion object {
        /** Каденция потока: ровно одно измерение в секунду (E01-REQ-63/64). */
        const val TICK_MILLIS: Long = 1_000L
    }
}
