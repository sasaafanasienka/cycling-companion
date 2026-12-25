package com.velocompanion.companion.network

/**
 * Состояние интернет-пути руля (E06-REQ-01..08, ADR-012).
 *
 * Ровно пять состояний контракта; `wire` — фиксированный токен `state`
 * аддитивной строки `network` журнала (`docs/journal-format-v1.md`).
 */
enum class NetworkState(val wire: String) {

    /** Платформа ещё ничего не сообщила (E06-REQ-01). */
    UNKNOWN("unknown"),

    /** Нет сети с интернетом; после Up потеря сети даёт [DROPPED], а не [OFF]. */
    OFF("off"),

    /** Есть валидированная сеть Bluetooth-тетеринга или Wi-Fi (E06-REQ-03, 04). */
    UP("up"),

    /** Сеть с интернетом есть, но она не валидирована — интернета у основного нет. */
    NO_UPSTREAM("no_upstream"),

    /** Сеть была Up и пропала (E06-REQ-07). */
    DROPPED("dropped"),
}

/**
 * Предпочитаемый транспорт пути (E06-REQ-09..11, R25).
 *
 * Порядок предпочтения: Bluetooth-тетеринг → Wi-Fi (ручной резерв) → нет сети.
 * `bluetooth` появляется только при валидированной Bluetooth-сети, `wifi` —
 * только когда валидированной Bluetooth-сети нет.
 */
enum class NetworkTransport(val wire: String) {
    BLUETOOTH("bluetooth"),
    WIFI("wifi"),
    NONE("none"),
}

/**
 * Вердикт доступности тайлов для карты (E06-REQ-15, 16).
 *
 * Два значения и ни одного «загружается»: карта E03 не держит ожидание, когда
 * тайлы недоступны (E06-REQ-17, A-7).
 */
enum class TileAccess {
    AVAILABLE,
    UNAVAILABLE,
}

/** Наблюдение за сетью: работает или явно недоступно (E06-REQ-21, INV-5). */
sealed interface NetworkObservation {

    data object Available : NetworkObservation

    /** Платформа отказала в наблюдении; причина — факт для диагностики. */
    data class Unavailable(val reason: String) : NetworkObservation
}

/**
 * Сокращённые факты одного сообщённого сетевого интерфейса.
 *
 * Сюда попадают только транспортные и интернет-факты; приложение не читает
 * имя сети, адрес, SSID и прочие данные (INV-6, E06-REQ-27). Учитываются
 * только Bluetooth и Wi-Fi: интернет на руле приходит тетерингом основного или
 * ручным Wi-Fi-резервом райдера — это и есть порядок предпочтения E06.
 */
data class NetworkFacts(
    val bluetooth: Boolean = false,
    val wifi: Boolean = false,
    val internet: Boolean = false,
    val validated: Boolean = false,
) {

    /** Сеть с интернетом на транспорте, который E06 умеет предпочитать. */
    val internetPath: Boolean
        get() = internet && (bluetooth || wifi)

    /** Валидированный интернет-путь: только такая сеть поднимает состояние Up. */
    val usablePath: Boolean
        get() = internetPath && validated
}

/**
 * Одно состояние сети для экрана, диагностики и карты E03 (E06-REQ-13..17).
 *
 * `transport` — предпочитаемый транспорт, а не список всех; `tileAccess`
 * выводится из состояния, поэтому у него не может быть третьего, «ждущего»
 * значения. `suggestWifiReserve` — единственный ответ на вопрос «можно ли
 * звать райдера в ручной Wi-Fi-резерв»: пока тетеринг поднят, он `false`
 * (E06-REQ-12).
 */
data class NetworkSnapshot(
    val state: NetworkState = NetworkState.UNKNOWN,
    val transport: NetworkTransport = NetworkTransport.NONE,
    val observation: NetworkObservation = NetworkObservation.Available,
) {

    /** Тайлы доступны только при Up (E06-REQ-15, 16). */
    val tileAccess: TileAccess
        get() = if (state == NetworkState.UP) TileAccess.AVAILABLE else TileAccess.UNAVAILABLE

    /** `true`, пока платформа не отказала в наблюдении. */
    val observationAvailable: Boolean
        get() = observation is NetworkObservation.Available

    /** Валидированный Bluetooth-тетеринг сейчас несёт интернет. */
    val bluetoothTetheringUp: Boolean
        get() = state == NetworkState.UP && transport == NetworkTransport.BLUETOOTH

    /** Подсказывать Wi-Fi-резерв можно только без валидированного пути. */
    val suggestWifiReserve: Boolean
        get() = state != NetworkState.UP
}
