package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import java.util.Locale

/**
 * Микрокопия экрана поездки — дословно из EXPERIENCE.md и DESIGN.md.
 *
 * Живёт в Kotlin, а не в `strings.xml`, чтобы одна и та же строка была и на
 * экране, и в JVM-тесте: правило «райдер читает на скорости» проверяется
 * сравнением строк, а не скриншотом. Ни одного знака препинания здесь не
 * придумано: «Связи нет · 4 с», «Нет карты», «УСТАРЕЛО · 4 с», «—».
 */
object RideCopy {

    const val SPEED_UNIT = "км/ч"
    const val NO_DATA = "—"

    const val LABEL_TIME = "ВРЕМЯ"
    const val LABEL_DISTANCE = "ДИСТАНЦИЯ"
    const val LABEL_AVERAGE = "СРЕДНЯЯ"

    const val DISTANCE_UNIT = "км"

    const val MAP_NO_MAP = "Нет карты"
    const val MAP_TETHERING_HINT = "Тетеринг на основном телефоне"

    /** E03-REQ-93: the local >300 m return state shown in the map band. */
    const val POSITION_UPDATED = "позиция обновлена"

    const val VERSIONS_INCOMPATIBLE = "Версии несовместимы"
    const val FALLBACK_ACTION = "Минимальный + свой GPS"

    /** Подпись собственной позиции в `minimal-fallback` (E02-REQ-142). */
    const val FALLBACK_POSITION_LABEL = "GPS телефона на руле"

    /** Состояние режима резерва в статус-строке (E02-REQ-139). */
    const val FALLBACK_ACTIVE_LINE = "Минимальный режим · $FALLBACK_POSITION_LABEL"
    const val FALLBACK_STOP = "Выключить"

    /** Что именно теряет райдер при отказе или недоступной возможности. */
    const val LOSS_BLUETOOTH = "связь с основным телефоном"
    const val LOSS_LOCATION = FALLBACK_POSITION_LABEL
    const val LOSS_SEPARATOR = " и "
    const val REASON_SEPARATOR = " · "
    const val DEGRADATION_DENIED_PREFIX = "Нет доступа: "
    const val DEGRADATION_UNAVAILABLE_PREFIX = "Недоступно: "

    /** Единственное действие строки деградации: 48dp-кнопка (E02-REQ-133). */
    const val DEGRADATION_ACTION = "Настройки"

    const val GPS_NO_FIX = "—"
    const val GPS_TWO_D = "2D"
    const val GPS_THREE_D = "3D"

    /** Озвучка: «—» — не пустое место, а честное «нет данных» (EXPERIENCE, TalkBack). */
    const val TALKBACK_NO_DATA = "нет данных"

    /** Озвучка ступени: «Скорость 37 километров в час». */
    fun talkBackSpeed(kmh: Int): String = "Скорость $kmh километров в час"

    /** Озвучка средней: значение производное от данных `primary` (E02-REQ-81). */
    const val TALKBACK_AVERAGE_DERIVED = "Средняя скорость, производная от данных основного телефона"

    /** Озвучка часов: они единственный вход в настройки (E02-REQ-92). */
    const val TALKBACK_OPEN_SETTINGS = "Открыть настройки"

    /** Озвучка чипа пропущенного звонка: он открывает последний пропущенный. */
    const val TALKBACK_MISSED_CALL = "Открыть пропущенный звонок"

    /** Подписи карточек звонка и пропущенного (E04-REQ-101, 102, DESIGN.md). */
    const val CALL_LABEL = "ЗВОНОК"
    const val CALL_ON_PRIMARY = "на основном телефоне"
    const val MISSED_CALL_LABEL = "ПРОПУЩЕННЫЙ ЗВОНОК"

    /** Озвучка кнопки плеера: она переключает форму карточки. */
    const val TALKBACK_PLAYER = "Плеер"

    fun primaryBattery(percent: Int): String = "P $percent"

    fun companionBattery(percent: Int): String = "C $percent"

    /** Развёрнутая строка статуса: «Связи нет · 12 с» (E02-REQ-97). */
    fun linkDown(seconds: Long): String = "Связи нет · $seconds с"

    /** Чип stale в статус-строке: «УСТАРЕЛО · 4 с» (DESIGN, `stale-chip`). */
    fun staleChip(seconds: Long): String = "УСТАРЕЛО · $seconds с"
}

/**
 * Форматы значений поездки (E02-REQ-78..80, 82).
 *
 * Все числа — арабские, единицы — полностью, время — 24 часа. Форматирование
 * идёт через `Locale.US` и замену точки на запятую: результат не зависит от
 * локали устройства, и тест сравнивает строку с контрактом, а не с локалью.
 */
object RideFormat {

    /** `H:MM` или `HH:MM`: `1:12`, `0:00`, `10:05`. */
    fun elapsed(elapsedMillis: Long): String {
        val totalSeconds = (elapsedMillis / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        return String.format(Locale.US, "%d:%02d", hours, minutes)
    }

    /** `24,8 км`: километры с одним знаком и полными единицами. */
    fun distance(distanceMeters: Double): String =
        "${oneDecimal(distanceMeters / 1_000.0)} ${RideCopy.DISTANCE_UNIT}"

    /** `20,7 км/ч`. */
    fun average(averageKmh: Double): String = "${oneDecimal(averageKmh)} ${RideCopy.SPEED_UNIT}"

    /** Средняя — производная: дистанция делённая на время из принятых кадров (AD-7). */
    fun averageFrom(distanceMeters: Double?, elapsedMillis: Long?): Double {
        if (distanceMeters == null || elapsedMillis == null || elapsedMillis <= 0L) return 0.0
        val hours = elapsedMillis / 3_600_000.0
        if (hours <= 0.0) return 0.0
        return distanceMeters / 1_000.0 / hours
    }

    /** Скорость без ведущих нулей: `0`, `7`, `37`, `104`. */
    fun speed(kmh: Int): String = kmh.toString()

    /**
     * Часы в 24-часовом виде. Локаль прибита к `Locale.US`, как и остальные
     * форматы: арабские цифры и двоеточие не должны зависеть от системы
     * (E02-REQ-92).
     */
    fun clock(hour: Int, minute: Int): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    private fun oneDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value).replace('.', ',')
}

/** Сколько колонок помещается в строку метрик (E02-REQ-82). */
enum class MetricColumns {
    Three,
    Two,
    ;

    companion object {

        /**
         * Решение принимается по ширине **экрана**, а не контента: эталон 360dp
         * обязан остаться трёхколоночным, а 320dp — двух. Системный шрифт выше
         * 1.15× тоже отдаёт колонку: иначе значения обрезаются по `Clip`.
         */
        fun forWidth(widthDp: Float, fontScale: Float = 1f): MetricColumns =
            if (widthDp < VeloDimens.METRICS_TWO_COLUMNS_BELOW_DP ||
                fontScale > VeloDimens.METRICS_TWO_COLUMNS_ABOVE_FONT_SCALE
            ) {
                Two
            } else {
                Three
            }
    }
}

/** Значения строки метрик; `null` — показатель ещё не приходил. */
data class RideMetrics(
    val elapsedMillis: Long? = null,
    val distanceMeters: Double? = null,
) {

    /** Средняя всегда производная от двух предыдущих, а не отдельный кадр. */
    val averageKmh: Double?
        get() = if (elapsedMillis == null || distanceMeters == null) {
            null
        } else {
            RideFormat.averageFrom(distanceMeters, elapsedMillis)
        }
}
