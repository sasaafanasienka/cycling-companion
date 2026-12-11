package com.velocompanion.companion.ride

/**
 * Жилец центральной сцены — единственная форма, в которой что-либо попадает в
 * центр (INV-18, E02-REQ-46).
 *
 * Слот не знает, откуда пришёл жилец: он видит вид, приоритет, класс размера и
 * источник, и держит ровно одного. `E04` и `E05` добавляют свои жильцы через эту
 * же модель, а не своими контейнерами поверх экрана (`Seams`, «Шов центральной
 * сцены»).
 */
enum class ResidentKind(
    /** Приоритет по ADR-009: звонок → уведомление → плеер → метрики. */
    val priority: Int,
    val sizeClass: SizeClass,
) {
    Call(priority = 900, sizeClass = SizeClass.FullSize),
    Notification(priority = 800, sizeClass = SizeClass.FullSize),
    MissedCall(priority = 800, sizeClass = SizeClass.FullSize),
    Media(priority = 700, sizeClass = SizeClass.FullSize),
    Metrics(priority = 100, sizeClass = SizeClass.Inline),
}

/**
 * Класс размера, а не конкретная высота: полноразмерный жилец заставляет ступень
 * скорости уйти на B (E02-REQ-53, E02-AS-4).
 */
enum class SizeClass {
    Inline,
    FullSize,
}

/** Какой конвейер произвёл жильца; сцена это значение не читает. */
enum class ResidentSource {
    Metrics,
    NotificationPipeline,
    MediaPipeline,
    CallPipeline,
}

/** Почему жилец ушёл: истёк таймер, снят источником или вытеснен. */
sealed interface DismissReason {

    data object TimerExpired : DismissReason

    data object RemovedBySource : DismissReason

    data class Preempted(val by: ResidentKind) : DismissReason
}

/**
 * Запрос жильца — единственный вход сцены (E02-INV-5).
 *
 * Приоритет и класс размера выводятся из вида, но остаются полями: источник
 * обязан назвать их явно, а слот сверяет их с каноном вида и отбрасывает запрос
 * с чужим уровнем, вместо того чтобы угадывать.
 */
data class ResidentRequest(
    val kind: ResidentKind,
    val priority: Int = kind.priority,
    val sizeClass: SizeClass = kind.sizeClass,
    val source: ResidentSource,
)

/** Жилец в сцене: вид, приоритет, класс размера и источник (E02-REQ-46). */
data class Resident(
    val kind: ResidentKind,
    val priority: Int,
    val sizeClass: SizeClass,
    val source: ResidentSource,
) {

    companion object {

        /** Штатный жилец: строка метрик, приоритет 100, без своего конвейера (E02-REQ-55). */
        val Metrics: Resident = Resident(
            kind = ResidentKind.Metrics,
            priority = ResidentKind.Metrics.priority,
            sizeClass = SizeClass.Inline,
            source = ResidentSource.Metrics,
        )
    }
}

/** Канонические уровни сцены; запрос с другим числом отбрасывается. */
val RESIDENT_PRIORITIES: Set<Int> = ResidentKind.entries.map { it.priority }.toSet()
