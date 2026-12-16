package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.PermissionState

/**
 * Состояние доступа, которое экран поездки читает у платформенного фасада
 * (`E02-REQ-132..134, 141`). Запросов разрешений здесь нет: `E01` онбординг
 * спрашивает, а этот экран только показывает [Granted], [Denied] или
 * [Unavailable] с причиной (ADR-011, INV-5).
 */
sealed interface RideAccess {

    data object Granted : RideAccess

    data class Denied(val reason: String) : RideAccess

    data class Unavailable(val reason: String) : RideAccess
}

/** Перевод фасадного `PermissionState` в значение экрана без Android-типов. */
fun PermissionState.toRideAccess(): RideAccess = when (this) {
    PermissionState.Granted -> RideAccess.Granted
    is PermissionState.Denied -> RideAccess.Denied(reason)
    is PermissionState.Unavailable -> RideAccess.Unavailable(reason)
}

/**
 * Два доступа, которые нужны поездке: Bluetooth — связь с `primary` и метрики
 * (`INV-13`), локация — собственный резерв только в `minimal-fallback`
 * (`INV-14`). Оба читаются один раз на старте и при возврате на экран.
 */
data class RideAccessSnapshot(
    val bluetooth: RideAccess = RideAccess.Granted,
    val location: RideAccess = RideAccess.Granted,
)

/** Чтение снимка доступа у платформенного фасада; реализаций запросов нет. */
fun interface RideAccessSource {
    fun read(): RideAccessSnapshot
}

enum class DegradationKind {
    Denied,
    Unavailable,
}

/**
 * Одна явная строка деградации: что райдер теряет, почему (причина платформы)
 * и одно действие 48dp. Это значение, а не диалог или оверлей (INV-5, INV-9).
 */
data class DegradationNotice(
    val kind: DegradationKind,
    val line: String,
    val reason: String,
    val actionLabel: String = RideCopy.DEGRADATION_ACTION,
)

/**
 * Правила деградаций. Отказ в разрешении и недоступная возможность называют
 * потерю и причину; один снимок даёт не больше одной строки и одного действия
 * (`E02-REQ-132..134`). Если не хватает двух доступов, потери перечисляются в
 * одной строке, а причина — в одной строке причины.
 */
object DegradationRules {

    fun notice(access: RideAccessSnapshot): DegradationNotice? {
        val losses = mutableListOf<String>()
        val reasons = mutableListOf<String>()
        var unavailable = false

        fun add(loss: String, state: RideAccess) {
            when (state) {
                RideAccess.Granted -> Unit
                is RideAccess.Denied -> {
                    losses += loss
                    reasons += state.reason
                }

                is RideAccess.Unavailable -> {
                    losses += loss
                    reasons += state.reason
                    unavailable = true
                }
            }
        }

        add(RideCopy.LOSS_BLUETOOTH, access.bluetooth)
        add(RideCopy.LOSS_LOCATION, access.location)
        if (losses.isEmpty()) return null

        val prefix = if (unavailable) {
            RideCopy.DEGRADATION_UNAVAILABLE_PREFIX
        } else {
            RideCopy.DEGRADATION_DENIED_PREFIX
        }
        return DegradationNotice(
            kind = if (unavailable) DegradationKind.Unavailable else DegradationKind.Denied,
            line = prefix + losses.joinToString(RideCopy.LOSS_SEPARATOR),
            reason = reasons.distinct().joinToString(RideCopy.REASON_SEPARATOR),
            actionLabel = RideCopy.DEGRADATION_ACTION,
        )
    }
}
