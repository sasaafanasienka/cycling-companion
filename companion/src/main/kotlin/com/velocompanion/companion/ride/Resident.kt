package com.velocompanion.companion.ride

/**
 * Вид жильца центральной сцены (INV-18, E02-REQ-46).
 *
 * Это объявленная величина, а не закрытое перечисление: `E04` и `E05` приходят со
 * своим видом, объявляя его здесь же или рядом с собой, и сцена рисует его по
 * классу размера — ей не нужно знать ни одного идентификатора (E02-REQ-54).
 * Поэтому «неизвестный вид» — это вид, которого сцена не принимает, а не
 * значение, которое невозможно сконструировать (E02-REQ-52).
 *
 * Приоритет и класс размера — часть объявления: источник не выбирает уровень на
 * месте, а называет вид, и слот сверяет запрос с этим каноном, вместо того чтобы
 * угадывать.
 */
class ResidentKind(
    val id: String,
    val priority: Int,
    val sizeClass: SizeClass,
) {

    override fun equals(other: Any?): Boolean = other is ResidentKind &&
        other.id == id &&
        other.priority == priority &&
        other.sizeClass == sizeClass

    override fun hashCode(): Int = (id.hashCode() * 31 + priority) * 31 + sizeClass.ordinal

    override fun toString(): String = id

    companion object {

        /** Звонок: вытесняет всё и уходит вперёд очереди (E02-REQ-28, 29). */
        val Call: ResidentKind = ResidentKind("call", priority = 900, sizeClass = SizeClass.FullSize)

        /** Уведомление: полноразмерная карточка на 800 (E02-REQ-28, 153..156). */
        val Notification: ResidentKind =
            ResidentKind("notification", priority = 800, sizeClass = SizeClass.FullSize)

        /** Пропущенный звонок: та же карточка на 800, но со своей меткой. */
        val MissedCall: ResidentKind =
            ResidentKind("missed_call", priority = 800, sizeClass = SizeClass.FullSize)

        /** Полная карточка плеера: 700, пока сессия активна (ADR-008). */
        val Media: ResidentKind = ResidentKind("media", priority = 700, sizeClass = SizeClass.FullSize)

        /** Штатный жилец: строка метрик, приоритет 100 и никакого конвейера (E02-REQ-55). */
        val Metrics: ResidentKind = ResidentKind("metrics", priority = 100, sizeClass = SizeClass.Inline)

        /**
         * Пять канонических видов эпика. Сцена принимает ровно их, пока ей не
         * объявили ещё один: так «неизвестный вид» остаётся проверяемым, а
         * расширение — объявлением, а не правкой слота (E02-REQ-52, 54).
         */
        val CANONICAL: Set<ResidentKind> = setOf(Call, Notification, MissedCall, Media, Metrics)

        /**
         * Канонические уровни сцены: 900, 800, 700, 100 (E02-REQ-28). Новый вид
         * занимает один из них, а не изобретает пятый уровень.
         */
        val LEVELS: Set<Int> = CANONICAL.map { it.priority }.toSet()
    }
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
