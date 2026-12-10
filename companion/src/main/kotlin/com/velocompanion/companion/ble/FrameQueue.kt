package com.velocompanion.companion.ble

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.payload.FragmentPayload

/**
 * Три класса приоритета отправки (AD-4, ADR-004, «Приоритеты и частота»).
 *
 * Классы и состав кадров заданы хребтом и не расширяются: четвёртый класс
 * потребовал бы нового ADR, потому что меняет правила эфира. Каноническая
 * таблица классификации всех тринадцати типов — в ADR-004, раздел «Приоритеты»
 * (8 CONTROL + 3 EVENT + 2 STREAM); здесь только сами классы.
 */
enum class FramePriority {

    /** Немедленно и всегда первым: команды, подтверждения, рукопожатие. */
    CONTROL,

    /** Следующий слот после CONTROL, не чаще одного логического сообщения в 500 мс. */
    EVENT,

    /** «Последний побеждает»: коалесцируется и не задерживает старшие классы. */
    STREAM,
}

/** Класс приоритета типа кадра; `when` исчерпывающий, новый тип не соберётся. */
val FrameType.priority: FramePriority
    get() = when (this) {
        FrameType.HELLO,
        FrameType.TIME_SYNC,
        FrameType.ACK,
        FrameType.PAIR_REQUEST,
        FrameType.PAIR_REPLY,
        FrameType.PAIR_PROOF,
        FrameType.MEDIA_COMMAND,
        FrameType.RIDE_CONTROL,
        -> FramePriority.CONTROL

        FrameType.NOTIFICATION,
        FrameType.ICON,
        FrameType.MEDIA_METADATA,
        -> FramePriority.EVENT

        FrameType.TELEMETRY,
        FrameType.POSITION,
        -> FramePriority.STREAM
    }

/** Числа политики очереди: одно место на каждое правило (E01-REQ-36..40). */
data class FrameQueueLimits(
    /**
     * Предел очереди CONTROL в кадрах.
     *
     * CONTROL не вытесняется и не теряется молча, поэтому у него есть граница
     * приёма: поток команд (дребезг `media_command`, `ack` на каждый принятый
     * кадр) не должен расти до исчерпания памяти. Кадр сверх предела не
     * принимается — вызывающий видит [EnqueueResult.Rejected] и притормаживает
     * продюсера. 32 кадра — это очередь команд на несколько секунд при любом
     * реалистичном профиле: `ack` идёт по одному на принятый кадр, а `telemetry`
     * идёт 1 Гц.
     */
    val controlDepth: Int = DEFAULT_CONTROL_DEPTH,
    /** Глубина очереди EVENT в логических сообщениях (E01-REQ-39). */
    val eventDepth: Int = DEFAULT_EVENT_DEPTH,
    /** Не чаще одного логического сообщения EVENT в этот интервал (E01-REQ-38). */
    val eventIntervalMillis: Long = DEFAULT_EVENT_INTERVAL_MILLIS,
    /** Сколько STREAM-кадр может ждать, прежде чем его отбросят (E01-REQ-40). */
    val streamExpiryMillis: Long = DEFAULT_STREAM_EXPIRY_MILLIS,
) {

    init {
        require(controlDepth >= 1) { "глубина CONTROL должна быть положительной: $controlDepth" }
        require(eventDepth >= 1) { "глубина EVENT должна быть положительной: $eventDepth" }
        require(eventIntervalMillis >= 0) { "интервал EVENT не может быть отрицательным: $eventIntervalMillis" }
        require(streamExpiryMillis > 0) { "срок жизни STREAM должен быть положительным: $streamExpiryMillis" }
    }

    companion object {
        const val DEFAULT_CONTROL_DEPTH: Int = 32
        const val DEFAULT_EVENT_DEPTH: Int = 5
        const val DEFAULT_EVENT_INTERVAL_MILLIS: Long = 500L
        const val DEFAULT_STREAM_EXPIRY_MILLIS: Long = 2_000L
    }
}

/** Почему кадр не ушёл: политика очереди, а не ошибка программиста. */
enum class DropReason {

    /** Более новый кадр того же STREAM-типа вытеснил ожидавший (E01-REQ-37). */
    STREAM_SUPERSEDED,

    /** Очередь EVENT была полна: самое старое сообщение вытеснено новым (E01-REQ-39). */
    EVENT_OVERFLOW,

    /** STREAM ждал дольше [FrameQueueLimits.streamExpiryMillis] (E01-REQ-40). */
    STREAM_EXPIRED,
}

/**
 * Что именно потеряно и почему.
 *
 * [frames] — потерянное сообщение: один кадр для целого сообщения и несколько
 * для серии фрагментов, которая вытесняется целиком (половина сообщения наружу
 * не отдаётся, E01-REQ-26). Вызывающий узнаёт об этом из
 * [EnqueueResult.Replaced] или [PollResult.expired] — тихих потерь нет.
 */
data class FrameDrop(
    val frames: List<Frame>,
    val priority: FramePriority,
    val reason: DropReason,
    val queuedAtMillis: Long,
    val droppedAtMillis: Long,
) {
    /** Сколько кадр (сообщение) пробыл в очереди до потери. */
    val waitedMillis: Long get() = droppedAtMillis - queuedAtMillis
}

/** Что случилось с кадром на входе в очередь. */
sealed interface EnqueueResult {

    /** Кадр встал в очередь. */
    data object Queued : EnqueueResult

    /** Кадр встал на место вытесненного; вызывающий видит, что потеряно. */
    data class Replaced(val dropped: FrameDrop) : EnqueueResult

    /**
     * Кадр не принят: очередь CONTROL полна ([FrameQueueLimits.controlDepth]).
     *
     * CONTROL не вытесняется — команду нельзя потерять молча, — поэтому при
     * переполнении отказывает вход, а не жертвуется уже стоящий кадр.
     */
    data object Rejected : EnqueueResult
}

/** Что отправлять сейчас и что истекло по дороге. */
data class PollResult(
    /** Кадр к отправке или `null`, если отправлять нечего (или рано). */
    val frame: Frame?,
    /**
     * STREAM-кадры, чьё время вышло при этом вызове (E01-REQ-40).
     *
     * Заполняется **независимо** от [frame]: истечение проверяется до выбора
     * класса, поэтому один опрос может одновременно отдать CONTROL-кадр и
     * список потерянных STREAM. Обрабатывать `expired` нужно на каждом опросе,
     * иначе потери пройдут молча.
     */
    val expired: List<FrameDrop> = emptyList(),
)

/**
 * Очередь отправки одной стороны: три класса приоритета и записанная политика
 * отбрасывания (E01-REQ-36..40, ADR-004).
 *
 * Порядок выдачи: CONTROL (FIFO) → EVENT, если слот наступил → STREAM
 * (по порядку появления типов). Очередь EVENT держит пять **самых новых**
 * сообщений в порядке поступления (старое первым); при переполнении
 * выбрасывается самое старое, поэтому серия из нескольких обновлений подряд
 * оставляет в очереди свежие сообщения, а не первые.
 *
 * CONTROL не вытесняется и не теряется молча, но и не растёт без границы: при
 * заполнении [FrameQueueLimits.controlDepth] кадр не принимается
 * ([EnqueueResult.Rejected]), и вызывающий узнаёт об этом сразу.
 *
 * STREAM не голодает: пока старшие классы молчат, он уходит на первом же
 * опросе, а если старшие не замолкают — сбрасывается по сроку, а не
 * отправляется устаревшим.
 *
 * Серия фрагментов одного сообщения ставится в очередь атомарно — все кадры
 * `(type, messageId)` подряд, без чужих кадров между ними. Продолжение серии
 * дописывается к своему сообщению в любом месте очереди, но разрывать серию
 * другим EVENT-сообщением нельзя: `BulkReassembler` в `:protocol` отвергает
 * фрагменты не по порядку и выбрасывает сообщение целиком (E01-REQ-24,
 * E01-REQ-25).
 *
 * Время приходит аргументом, часов внутри нет — как у `BulkReassembler` в
 * `:protocol`: виртуальные часы в тестах проверяют 500 мс и 2 с без `sleep`.
 * Класс не потокобезопасен намеренно: на сторону одна очередь и один
 * отправитель, синхронизация была бы вторым источником правды о порядке.
 */
class FrameQueue(
    private val limits: FrameQueueLimits = FrameQueueLimits(),
) {

    /** Серия фрагментов одного bulk-сообщения: `(type, messageId)` (AD-4). */
    private data class SeriesKey(val frameType: FrameType, val messageId: Int)

    /** Логическое сообщение EVENT: один кадр или серия его фрагментов. */
    private class EventMessage(
        val series: SeriesKey?,
        val frames: ArrayDeque<Frame>,
        val queuedAtMillis: Long,
    ) {
        /** Первый кадр сообщения уже отдан: продолжение троттлинг не держит. */
        var started: Boolean = false
    }

    private class Pending(val frame: Frame, val queuedAtMillis: Long)

    private val control = ArrayDeque<Pending>()
    private val event = ArrayDeque<EventMessage>()
    private val stream = LinkedHashMap<FrameType, Pending>()

    private var lastEventMessageStartedAtMillis: Long? = null

    /** Сколько кадров ждёт отправки во всех классах. */
    val pendingCount: Int get() = control.size + event.sumOf { it.frames.size } + stream.size

    /** Сколько кадров ждёт отправки в одном классе. */
    fun pendingCount(priority: FramePriority): Int = when (priority) {
        FramePriority.CONTROL -> control.size
        FramePriority.EVENT -> event.sumOf { it.frames.size }
        FramePriority.STREAM -> stream.size
    }

    val isEmpty: Boolean get() = pendingCount == 0

    /**
     * Поставить кадр в очередь по его классу.
     *
     * CONTROL — в хвост своего класса, FIFO: внутри класса порядок отправки
     * совпадает с порядком поступления, поэтому фрагменты одного CONTROL-кадра
     * уходят подряд. Сверх [FrameQueueLimits.controlDepth] кадр не принимается.
     *
     * EVENT — логическим сообщением: серия фрагментов занимает одно место, а
     * продолжение серии дописывается к своему сообщению, где бы оно ни стояло.
     * При полной очереди выбрасывается самое старое сообщение, новое встаёт в
     * хвост.
     *
     * STREAM — один кадр на тип: новый вытесняет ожидавший.
     */
    fun enqueue(frame: Frame, nowMillis: Long): EnqueueResult =
        when (frame.type.priority) {
            FramePriority.CONTROL -> enqueueControl(frame, nowMillis)
            FramePriority.EVENT -> enqueueEvent(frame, nowMillis)
            FramePriority.STREAM -> enqueueStream(frame, nowMillis)
        }

    /**
     * Взять следующий кадр к отправке.
     *
     * Сначала истекают STREAM-кадры, потом выбирается класс: CONTROL, затем
     * EVENT (если слот наступил), затем STREAM. Ожидание слота EVENT не
     * блокирует STREAM — иначе троттлинг EVENT стал бы голоданием STREAM.
     * Список [PollResult.expired] не зависит от того, есть ли кадр к отправке.
     */
    fun poll(nowMillis: Long): PollResult {
        val expired = expireStreams(nowMillis)

        control.removeFirstOrNull()?.let { return PollResult(it.frame, expired) }

        if (eventIsDue(nowMillis)) {
            val head = event.firstOrNull()
            if (head != null) return PollResult(takeEventFrame(head, nowMillis), expired)
        }

        if (stream.isNotEmpty()) {
            val head = stream.entries.first()
            stream.remove(head.key)
            return PollResult(head.value.frame, expired)
        }

        return PollResult(frame = null, expired = expired)
    }

    private fun enqueueControl(frame: Frame, nowMillis: Long): EnqueueResult {
        if (control.size >= limits.controlDepth) return EnqueueResult.Rejected
        control.addLast(Pending(frame, nowMillis))
        return EnqueueResult.Queued
    }

    private fun enqueueEvent(frame: Frame, nowMillis: Long): EnqueueResult {
        val fragment = frame.payload as? FragmentPayload
        val series = fragment?.let { SeriesKey(it.frameType, it.messageId) }

        // Продолжение уже стоящей серии дописывается к её сообщению и не
        // занимает нового места: иначе серия длиннее пяти фрагментов вытеснила
        // бы собственное начало. Ищем по всей очереди, а не только в хвосте:
        // между фрагментами могло встать другое EVENT-сообщение, и тогда
        // продолжение обязано попасть в свою серию, а не начать новую.
        if (fragment != null && fragment.fragmentIndex > 0) {
            val owner = event.firstOrNull { it.series == series }
            if (owner != null) {
                owner.frames.addLast(frame)
                return EnqueueResult.Queued
            }
        }

        val message = EventMessage(series, ArrayDeque<Frame>().apply { addLast(frame) }, nowMillis)
        if (event.size < limits.eventDepth) {
            event.addLast(message)
            return EnqueueResult.Queued
        }

        // Переполнение: очередь держит пять самых новых сообщений в порядке
        // поступления, поэтому выбывает самое старое, а новое встаёт в хвост.
        // Иначе следующее переполнение выбросило бы только что принятое свежее
        // сообщение, и в очереди остались бы четыре устаревших.
        val evicted = event.removeFirst()
        event.addLast(message)
        return EnqueueResult.Replaced(
            FrameDrop(
                frames = evicted.frames.toList(),
                priority = FramePriority.EVENT,
                reason = DropReason.EVENT_OVERFLOW,
                queuedAtMillis = evicted.queuedAtMillis,
                droppedAtMillis = nowMillis,
            ),
        )
    }

    private fun enqueueStream(frame: Frame, nowMillis: Long): EnqueueResult {
        val replaced = stream.put(frame.type, Pending(frame, nowMillis))
        if (replaced == null) return EnqueueResult.Queued
        return EnqueueResult.Replaced(
            FrameDrop(
                frames = listOf(replaced.frame),
                priority = FramePriority.STREAM,
                reason = DropReason.STREAM_SUPERSEDED,
                queuedAtMillis = replaced.queuedAtMillis,
                droppedAtMillis = nowMillis,
            ),
        )
    }

    /** Слот EVENT: первое сообщение — сразу, следующее — не раньше интервала. */
    private fun eventIsDue(nowMillis: Long): Boolean {
        val head = event.firstOrNull() ?: return false
        if (head.started) return true
        val last = lastEventMessageStartedAtMillis ?: return true
        return nowMillis - last >= limits.eventIntervalMillis
    }

    /** Снять первый кадр сообщения; начатое сообщение троттлинг больше не держит. */
    private fun takeEventFrame(message: EventMessage, nowMillis: Long): Frame {
        val frame = message.frames.removeFirst()
        if (!message.started) {
            message.started = true
            lastEventMessageStartedAtMillis = nowMillis
        }
        if (message.frames.isEmpty()) event.removeFirst()
        return frame
    }

    private fun expireStreams(nowMillis: Long): List<FrameDrop> {
        if (stream.isEmpty()) return emptyList()
        val expired = ArrayList<FrameDrop>(stream.size)
        val iterator = stream.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val pending = entry.value
            if (nowMillis - pending.queuedAtMillis > limits.streamExpiryMillis) {
                iterator.remove()
                expired += FrameDrop(
                    frames = listOf(pending.frame),
                    priority = FramePriority.STREAM,
                    reason = DropReason.STREAM_EXPIRED,
                    queuedAtMillis = pending.queuedAtMillis,
                    droppedAtMillis = nowMillis,
                )
            }
        }
        return expired
    }
}
