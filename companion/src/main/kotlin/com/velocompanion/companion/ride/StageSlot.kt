package com.velocompanion.companion.ride

/**
 * Что слот рисует для жильца: строку метрик или карточку.
 *
 * Выбор — по классу размера, а не по виду: карточку рисует любой полноразмерный
 * жилец, и её содержимое приносит вид через хук слота (E02-REQ-53, 54).
 */
enum class StageContent {
    Metrics,
    Card,
}

/**
 * Правило содержимого центральной сцены — один источник истины для отрисовки и
 * для теста.
 *
 * Слот решает, **что это** (строка или карточка), вход, выход и возврат; **что
 * внутри карточки** решает вид, приходящий в слот лямбдой `cardContent`. Поэтому
 * `E04` и `E05` приносят содержимое, не трогая ни размер, ни арбитраж, ни
 * геометрию (E02-REQ-47, 48).
 *
 * [pick] существует, чтобы это правило проверялось на JVM без Compose: тест
 * подставляет своё содержимое и видит, что оно выбрано ровно для
 * полноразмерного жильца.
 */
object StageSlotRule {

    fun content(resident: Resident): StageContent =
        if (resident.sizeClass == SizeClass.FullSize) StageContent.Card else StageContent.Metrics

    fun <T> pick(resident: Resident, card: (Resident) -> T, metrics: () -> T): T =
        when (content(resident)) {
            StageContent.Card -> card(resident)
            StageContent.Metrics -> metrics()
        }
}
