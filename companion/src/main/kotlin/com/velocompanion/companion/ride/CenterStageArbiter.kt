package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.ui.theme.VeloTimings

/**
 * Фаза перехода сцены. В любой момент идёт не больше одного перехода
 * (E02-REQ-31): либо жилец уходит, либо входит победитель.
 */
sealed interface StagePhase {

    data class Steady(val resident: Resident) : StagePhase

    /** Проигравший ещё виден: сцена не пустеет во время смены жильца (E02-REQ-37). */
    data class Exiting(val loser: Resident, val winner: Resident, val endsAt: Long) : StagePhase

    /**
     * @param fromExit `true` — вход идёт после выхода проигравшего (смена жильца,
     *   120ms); `false` — жилец появляется без предшественника (возврат после
     *   600ms, 180ms). Длительность выбирает [StagePresentation.enterMillis].
     */
    data class Entering(
        val winner: Resident,
        val endsAt: Long,
        val fromExit: Boolean,
    ) : StagePhase
}

/** Снимок сцены: ровно один видимый жилец и текущая фаза перехода. */
data class StageSnapshot(
    val visible: Resident,
    val phase: StagePhase,
    val lastDismissal: DismissReason? = null,
)

/**
 * Что сцена рисует в данный момент: один жилец, его прозрачность и подъём.
 *
 * Функция общая для Compose и для теста, поэтому «сцена никогда не пуста»
 * проверяется по тому же правилу, которым рисуется экран, а не по геттеру,
 * который выводит значение из себя же.
 *
 * **Две длительности входа.** Смена жильца идёт 120ms, потому что перед ней уже
 * был выход (E02-REQ-33); появление без предшественника — возврат после 600ms —
 * идёт 180ms, как вход карточки в DESIGN.md (E02-REQ-34). Так оба токена,
 * `STAGE_ENTER_MS` и `CARD_ENTER_MS`, что-то значат.
 *
 * **Стык фаз.** Последовательный кроссфейд — осознанный выбор: INV-18 запрещает
 * двум жильцам быть на сцене одновременно, поэтому уходящий уходит до конца, а
 * входящий начинает не с нуля, а с [ENTER_ALPHA_FLOOR]: иначе на кадре стыка
 * сцена была бы полностью прозрачной (E02-REQ-37).
 */
object StagePresentation {

    /** С какого значения начинается вход: кадр стыка не бывает пустым. */
    const val ENTER_ALPHA_FLOOR: Float = 0.15f

    data class Painted(
        val resident: Resident,
        val alpha: Float,
        val riseDp: Float,
    )

    /** Длительность выхода: звонок вытесняет за 120ms, остальные — за 180ms. */
    fun exitMillis(phase: StagePhase): Int =
        if (phase is StagePhase.Exiting && phase.winner.kind == ResidentKind.Call) {
            VeloTimings.CALL_PREEMPT_MS
        } else {
            VeloTimings.CARD_EXIT_MS
        }

    /** Длительность входа: 120ms после выхода, 180ms при появлении без уходящего. */
    fun enterMillis(phase: StagePhase): Int =
        if (phase is StagePhase.Entering && phase.fromExit) {
            VeloTimings.STAGE_ENTER_MS
        } else {
            VeloTimings.CARD_ENTER_MS
        }

    /**
     * @param progress 0 — начало текущей фазы, 1 — её конец.
     */
    fun painted(phase: StagePhase, progress: Float): Painted {
        val clamped = progress.coerceIn(0f, 1f)
        return when (phase) {
            is StagePhase.Steady -> Painted(phase.resident, alpha = 1f, riseDp = 0f)
            is StagePhase.Exiting -> Painted(
                resident = phase.loser,
                alpha = 1f - clamped,
                riseDp = 0f,
            )

            is StagePhase.Entering -> Painted(
                resident = phase.winner,
                alpha = ENTER_ALPHA_FLOOR + (1f - ENTER_ALPHA_FLOOR) * clamped,
                riseDp = (1f - clamped) * VeloTimings.CARD_ENTER_RISE_DP,
            )
        }
    }
}

/**
 * Арбитр центральной сцены — чистая модель без Compose и без `android.*`.
 *
 * Правила:
 * - в сцене ровно один жилец, и сцена никогда не пустая (INV-18, E02-REQ-27, 37);
 * - приоритеты: звонок 900 → уведомление 800 → плеер 700 → метрики 100
 *   (E02-REQ-28); запрос не выше текущего игнорируется, потому что очереди в
 *   этой истории нет — она живёт у источника (E04);
 * - смена жильца — выход, затем вход: 180ms и 120ms (E02-REQ-33); звонок
 *   вытесняет за 120ms (E02-REQ-29);
 * - после ухода высшего жильца прежний возвращается через 600ms в своём размере
 *   (E02-REQ-35), а до тех пор сцену держат метрики;
 * - вытесненный жилец помнится по виду, и если источник снял его сам, возврата
 *   не будет: `dismiss` снимает совпадающего даже когда держатель другой.
 *
 * Время приходит из [MonotonicClock]; часы подставные, поэтому тест не спит.
 *
 * @param acceptedKinds виды, которые сцена знает. По умолчанию — пять
 *   канонических; `E04`/`E05` приходят со своими видами, объявляя их набором, а не
 *   правкой этого класса (E02-REQ-52, 54). Набор расширяет **виды**, но не
 *   лестницу уровней: она принадлежит сцене (900/800/700/100, E02-REQ-28), и новый
 *   вид занимает один из этих уровней, а не изобретает пятый.
 */
class CenterStageArbiter(
    private val clock: MonotonicClock,
    private val acceptedKinds: Set<ResidentKind> = ResidentKind.CANONICAL,
) {

    private var phase: StagePhase = StagePhase.Steady(Resident.Metrics)
    private val displaced = mutableListOf<Resident>()
    private var restore: Resident? = null
    private var restoreAt: Long = 0L
    private var lastDismissal: DismissReason? = null

    /** Видимый жилец: во время выхода это проигравший, во время входа — победитель. */
    val visible: Resident
        get() = when (val current = phase) {
            is StagePhase.Steady -> current.resident
            is StagePhase.Exiting -> current.loser
            is StagePhase.Entering -> current.winner
        }

    /** Логический держатель сцены: тот, кто победил, даже пока идёт выход проигравшего. */
    val holder: Resident
        get() = when (val current = phase) {
            is StagePhase.Steady -> current.resident
            is StagePhase.Exiting -> current.winner
            is StagePhase.Entering -> current.winner
        }

    val snapshot: StageSnapshot
        get() = StageSnapshot(visible = visible, phase = phase, lastDismissal = lastDismissal)

    /**
     * Запрос жильца. `true` — сцена приняла его и перестраивается; `false` —
     * запрос отброшен (неизвестный вид, чужой уровень или жилец не выше текущего).
     *
     * Порядок проверок — от расширяемости к канону: сначала вид (знает ли сцена
     * его вовсе), потом честность источника (совпадают ли приоритет и класс с
     * объявлением вида), потом уровень (из канонической лестницы ли он) и только
     * затем собственно арбитраж.
     */
    fun request(request: ResidentRequest): Boolean {
        advance()
        if (request.kind !in acceptedKinds) return false
        if (request.priority != request.kind.priority) return false
        if (request.sizeClass != request.kind.sizeClass) return false
        if (request.kind.priority !in ResidentKind.LEVELS) return false
        if (request.kind == holder.kind) return false
        if (request.priority <= holder.priority) return false

        val winner = Resident(
            kind = request.kind,
            priority = request.priority,
            sizeClass = request.sizeClass,
            source = request.source,
        )
        // Прежний полноразмерный жилец запоминается, чтобы вернуться в своём размере.
        if (holder.sizeClass == SizeClass.FullSize && holder.kind != ResidentKind.Metrics) {
            rememberDisplaced(holder)
        }
        restore = null
        beginExit(winner)
        return true
    }

    /**
     * Жилец ушёл: таймер истёк или источник снял его.
     *
     * Сначала снимается запись о вытесненном жильце того же вида — даже если он
     * не держатель: иначе медиа, вытесненное уведомлением, вернулось бы через
     * 600ms после того, как сессия уже закончилась (E02-REQ-35).
     *
     * @return `true`, только если снят держатель сцены.
     */
    fun dismiss(kind: ResidentKind, reason: DismissReason): Boolean {
        advance()
        if (kind == ResidentKind.Metrics) return false

        // Снимаем запись о вытесненном жильце того же вида: возврата не будет.
        displaced.removeAll { it.kind == kind }
        if (restore?.kind == kind) restore = null
        if (holder.kind != kind) return false

        val previous = displaced.lastOrNull()?.takeIf { it.kind != kind }
        restore = previous
        restoreAt = clock.nowMillis() + VeloTimings.RETURN_DELAY_MS
        lastDismissal = reason
        beginExit(Resident.Metrics)
        return true
    }

    /**
     * Конец поездки: сцена сразу возвращается к метрикам, а незавершённые
     * переходы и отложенный возврат снимаются (E02-REQ-110). Так `ride_control(end)`
     * не оставляет на сцене полноразмерную карточку и даёт ступень A в тот же
     * `publish`, без 180/600ms ожидания.
     */
    fun reset() {
        phase = StagePhase.Steady(Resident.Metrics)
        displaced.clear()
        restore = null
        restoreAt = 0L
        lastDismissal = null
    }

    /** Продвинуть переходы по часам: выход → вход → устойчивое состояние → возврат. */
    fun advance() {
        val now = clock.nowMillis()
        while (true) {
            when (val current = phase) {
                is StagePhase.Steady -> break
                is StagePhase.Exiting ->
                    if (now >= current.endsAt) {
                        phase = StagePhase.Entering(
                            winner = current.winner,
                            endsAt = current.endsAt + VeloTimings.STAGE_ENTER_MS,
                            fromExit = true,
                        )
                    } else {
                        break
                    }

                is StagePhase.Entering ->
                    if (now >= current.endsAt) {
                        phase = StagePhase.Steady(current.winner)
                    } else {
                        break
                    }
            }
        }

        val target = restore ?: return
        if (now < restoreAt) return
        if (phase !is StagePhase.Steady) return
        restore = null
        displaced.removeAll { it.kind == target.kind }
        // Возврат идёт без уходящего, поэтому ему положены полные 180ms входа.
        phase = StagePhase.Entering(
            winner = target,
            endsAt = now + VeloTimings.CARD_ENTER_MS,
            fromExit = false,
        )
    }

    /**
     * Ближайший срок, на который сцене нужно проснуться: конец текущего перехода
     * или срок возврата прежнего жильца. Драйвер UI ставит одну задержку на этот
     * срок вместо опроса.
     */
    fun nextDeadlineMillis(): Long? {
        val phaseDeadline = when (val current = phase) {
            is StagePhase.Exiting -> current.endsAt
            is StagePhase.Entering -> current.endsAt
            is StagePhase.Steady -> null
        }
        val restoreDeadline = if (restore != null) restoreAt else null
        return listOfNotNull(phaseDeadline, restoreDeadline).minOrNull()
    }

    /**
     * Выход проигравшего. Длительность — 180ms, у звонка 120ms: он вытесняет
     * текущего жильца быстрее любого другого (E02-REQ-29, 33).
     */
    private fun beginExit(winner: Resident) {
        val exit = if (winner.kind == ResidentKind.Call) {
            VeloTimings.CALL_PREEMPT_MS
        } else {
            VeloTimings.CARD_EXIT_MS
        }
        phase = StagePhase.Exiting(
            loser = visible,
            winner = winner,
            endsAt = clock.nowMillis() + exit,
        )
    }

    private fun rememberDisplaced(resident: Resident) {
        displaced.removeAll { it.kind == resident.kind }
        displaced.add(resident)
    }
}
