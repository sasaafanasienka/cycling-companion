package com.velocompanion.protocol

import com.velocompanion.protocol.payload.FragmentPayload

/**
 * Нарезка bulk-кадра на фрагменты (E01-REQ-22, E01-REQ-23).
 *
 * Чанк данных — `attPayload − 6` байт: 4 байта общего заголовка плюс 2 байта
 * фрагментного заголовка `[messageId:u8][fragmentIndex:u8]` внутри кадра.
 * При MTU 23 (`attPayload` 20) чанк — ровно 14 байт данных, как в ADR-004.
 * Сообщение целиком помещается в `attPayload` — фрагментации нет.
 *
 * Биты уровня сообщения (`ACK_REQUESTED`, `RESPONSE`, `TRUNCATED`) выставляются
 * один раз, на первом фрагменте, и не размножаются по серии: иначе один запрос
 * подтверждения превратился бы в девять, а метаданные стали бы противоречивыми.
 * `FRAGMENT_START` стоит на каждом фрагменте, `FRAGMENT_MORE` — на всех, кроме
 * последнего.
 */
object BulkFragmenter {

    /** Минимальный `attPayload`, при котором остаётся хотя бы 1 байт данных. */
    const val MIN_ATT_PAYLOAD: Int =
        FrameType.FRAME_HEADER_BYTES + FrameType.FRAGMENT_HEADER_BYTES + 1

    fun fragment(frame: Frame, attPayload: Int, messageId: Int): List<Frame> {
        require(frame.type.isBulk) { "фрагментировать можно только bulk-кадр: ${frame.type}" }
        require(frame.payload !is FragmentPayload) { "кадр уже является фрагментом" }
        require(!frame.flags.isFragmented) { "целый кадр не может нести фрагментные биты" }
        require(attPayload >= MIN_ATT_PAYLOAD) { "attPayload меньше минимума: $attPayload" }
        require(messageId in 0..0xFF) { "messageId вне байта: $messageId" }

        val payloadBytes = frame.payload.encode()
        val totalBytes = FrameType.FRAME_HEADER_BYTES + payloadBytes.size
        require(totalBytes <= FrameType.MESSAGE_CEILING_BYTES) {
            "сообщение длиннее потолка: $totalBytes"
        }
        if (totalBytes <= attPayload) return listOf(frame)

        val chunkBytes = attPayload - FrameType.FRAME_HEADER_BYTES - FrameType.FRAGMENT_HEADER_BYTES
        val fragmentCount = (payloadBytes.size + chunkBytes - 1) / chunkBytes
        require(fragmentCount <= FrameType.MAX_FRAGMENTS) {
            "фрагментов больше ${FrameType.MAX_FRAGMENTS}: $fragmentCount"
        }

        val messageFlags = (frame.flags.bits or
            (if (frame.payload.wasTruncated) FrameFlags.TRUNCATED else 0)) and FrameFlags.MESSAGE_BITS

        val fragments = ArrayList<Frame>(fragmentCount)
        var offset = 0
        var index = 0
        var seq = frame.seq
        while (offset < payloadBytes.size) {
            val end = minOf(offset + chunkBytes, payloadBytes.size)
            var flags = FrameFlags.FRAGMENT_START
            if (index == 0) flags = flags or messageFlags
            if (end < payloadBytes.size) flags = flags or FrameFlags.FRAGMENT_MORE
            val data = payloadBytes.copyOfRange(offset, end)
            fragments += Frame(
                version = frame.version,
                seq = seq,
                flags = FrameFlags(flags),
                payload = FragmentPayload(frame.type, messageId, index, data),
            )
            offset = end
            index++
            seq = (seq + 1) and 0xFF
        }
        return fragments
    }
}

/** Почему серия фрагментов прекратила существование. */
enum class DiscardReason {
    /** В сборку пришёл кадр, который не является фрагментом. */
    NOT_A_FRAGMENT,

    /** Продолжение без начала: первого фрагмента не было или он уже выброшен. */
    ORPHAN,

    /** Фрагмент пришёл не в том порядке: индекс не следующий. */
    OUT_OF_ORDER,

    /** Сообщение или серия длиннее объявленных пределов. */
    OVERSIZED,

    /** Фрагмент или собранное сообщение не соответствует раскладке. */
    MALFORMED,
}

/** Что вернула сборка одного фрагмента. */
sealed interface ReassemblyResult {
    /** Сообщение ещё не собрано; половина наружу не отдаётся (E01-REQ-26). */
    data object Incomplete : ReassemblyResult

    /** Собрано целиком — только теперь payload существует как кадр. */
    data class Complete(val frame: Frame) : ReassemblyResult

    /** Фрагмент не подошёл; причина — в [DiscardReason]. */
    data class Discarded(val reason: DiscardReason) : ReassemblyResult

    /** Сообщение не дождалось следующего фрагмента и отброшено (E01-REQ-25). */
    data class TimedOut(val frameType: FrameType, val messageId: Int) : ReassemblyResult
}

/**
 * Результат одного `accept`: что истекло по таймауту перед приёмом кадра и что
 * случилось с самим кадром. Транспорт s03 обязан увидеть и то, и другое, иначе
 * он не сможет записать в журнал, почему серия умерла.
 */
data class ReassemblyAcceptance(
    val expired: List<ReassemblyResult.TimedOut>,
    val result: ReassemblyResult,
)

/**
 * Сборка bulk-сообщения по `(type, messageId)` (E01-REQ-24) с таймаутом 400 мс
 * (E01-REQ-25). Время приходит аргументом — часов внутри контракта нет.
 *
 * Неполная сборка не отдаёт ни байта payload-а: `Complete` появляется только
 * после последнего фрагмента, остальное — `Incomplete`, `Discarded` с причиной
 * или `TimedOut`.
 */
class BulkReassembler(
    private val timeoutMillis: Long = FRAGMENT_TIMEOUT_MILLIS,
    private val maxFragments: Int = FrameType.MAX_FRAGMENTS,
    private val counters: DecodeCounters = DecodeCounters(),
) {

    init {
        require(timeoutMillis > 0) { "таймаут фрагмента должен быть положительным: $timeoutMillis" }
        require(maxFragments in 1..FrameType.MAX_FRAGMENTS) { "maxFragments вне v2: $maxFragments" }
    }

    private data class Key(val frameType: FrameType, val messageId: Int)

    private class Pending(
        val version: Version,
        val firstSeq: Int,
        val baseFlags: Int,
        val chunks: MutableList<ByteArray>,
        var lastSeenMillis: Long,
    ) {
        val payloadBytes: Int get() = chunks.sumOf { it.size }
    }

    private val pending = linkedMapOf<Key, Pending>()

    /** Сколько сообщений ждёт следующий фрагмент; нужно тестам и журналу. */
    val pendingCount: Int get() = pending.size

    fun accept(frame: Frame, nowMillis: Long): ReassemblyAcceptance {
        val expired = expire(nowMillis)
        return ReassemblyAcceptance(expired, acceptFragment(frame, nowMillis))
    }

    private fun acceptFragment(frame: Frame, nowMillis: Long): ReassemblyResult {
        val fragment = frame.payload as? FragmentPayload
            ?: return ReassemblyResult.Discarded(DiscardReason.NOT_A_FRAGMENT)
        if (!frame.flags.has(FrameFlags.FRAGMENT_START)) {
            counters.recordBadFragment()
            return ReassemblyResult.Discarded(DiscardReason.MALFORMED)
        }

        val key = Key(fragment.frameType, fragment.messageId)
        val existing = pending[key]
        if (fragment.fragmentIndex == 0) {
            if (fragment.data.isEmpty()) return ReassemblyResult.Discarded(DiscardReason.MALFORMED)
            val started = Pending(
                version = frame.version,
                firstSeq = frame.seq,
                baseFlags = frame.flags.without(FrameFlags.FRAGMENT_START)
                    .without(FrameFlags.FRAGMENT_MORE).bits,
                chunks = mutableListOf(fragment.data),
                lastSeenMillis = nowMillis,
            )
            pending[key] = started
            return if (frame.flags.has(FrameFlags.FRAGMENT_MORE)) {
                ReassemblyResult.Incomplete
            } else {
                complete(key, started)
            }
        }

        if (existing == null) return ReassemblyResult.Discarded(DiscardReason.ORPHAN)
        if (fragment.fragmentIndex != existing.chunks.size) {
            pending.remove(key)
            return ReassemblyResult.Discarded(DiscardReason.OUT_OF_ORDER)
        }
        existing.chunks += fragment.data
        existing.lastSeenMillis = nowMillis
        if (frame.flags.has(FrameFlags.FRAGMENT_MORE)) {
            if (existing.chunks.size >= maxFragments) {
                pending.remove(key)
                return ReassemblyResult.Discarded(DiscardReason.OVERSIZED)
            }
            return ReassemblyResult.Incomplete
        }
        return complete(key, existing)
    }

    /** Отбрасывает всё, что ждёт дольше таймаута, и отдаёт список отброшенного. */
    fun expire(nowMillis: Long): List<ReassemblyResult.TimedOut> {
        if (pending.isEmpty()) return emptyList()
        val timedOut = ArrayList<ReassemblyResult.TimedOut>(pending.size)
        val iterator = pending.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMillis - entry.value.lastSeenMillis >= timeoutMillis) {
                iterator.remove()
                counters.recordFragmentTimeout()
                timedOut += ReassemblyResult.TimedOut(entry.key.frameType, entry.key.messageId)
            }
        }
        return timedOut
    }

    private fun complete(key: Key, message: Pending): ReassemblyResult {
        pending.remove(key)
        val payloadBytes = message.payloadBytes
        if (payloadBytes > key.frameType.maxPayloadBytes) {
            return ReassemblyResult.Discarded(DiscardReason.OVERSIZED)
        }
        val assembled = ByteArray(FrameType.FRAME_HEADER_BYTES + payloadBytes)
        assembled[0] = message.version.toByte()
        assembled[1] = key.frameType.code.toByte()
        assembled[2] = message.firstSeq.toByte()
        assembled[3] = message.baseFlags.toByte()
        var offset = FrameType.FRAME_HEADER_BYTES
        message.chunks.forEach { chunk ->
            chunk.copyInto(assembled, destinationOffset = offset)
            offset += chunk.size
        }
        val decoded = FrameCodec.decode(assembled, counters)
        return if (decoded is DecodeResult.Decoded) {
            ReassemblyResult.Complete(decoded.frame)
        } else {
            ReassemblyResult.Discarded(DiscardReason.MALFORMED)
        }
    }

    companion object {
        /** Таймаут ожидания следующего фрагмента (E01-REQ-25). */
        const val FRAGMENT_TIMEOUT_MILLIS: Long = 400L
    }
}

/**
 * The transport ingress rule: a whole frame is complete as soon as it is
 * decoded; only a [FragmentPayload] goes through [BulkReassembler]. Calling
 * the reassembler directly for every frame drops every non-fragmented frame
 * as `NOT_A_FRAGMENT`, so the transports must route through here.
 */
fun reassembleOrComplete(
    frame: Frame,
    reassembler: BulkReassembler,
    nowMillis: Long,
): ReassemblyResult =
    if (frame.payload is FragmentPayload) {
        reassembler.accept(frame, nowMillis).result
    } else {
        ReassemblyResult.Complete(frame)
    }
