package com.velocompanion.companion.link

import java.util.UUID

/**
 * UUID сервиса и характеристик BLE-связки (AD-6, E01-REQ-41, E01-REQ-42).
 *
 * Значения — константы протокола, а не случайность: `primary` объявляет сервис,
 * `companion` ищет его по этому UUID, поэтому файл обязан быть буквально
 * одинаковым в обоих приложениях (проверяется `checkAppCopyParity`).
 *
 * Характеристик две, и обе несут ровно то, что разрешено ADR-006:
 *
 * - [FRAME] — кадры `:protocol`; права `ENCRYPTED_MITM` на чтение и запись, то
 *   есть до шифрования ОС отказывает в доступе, и «первый кадр до шифрования»
 *   невозможен ни одним кодом приложения (INV-12).
 * - [DISCOVERY] — обнаружение: читается без bond и несёт только публичную
 *   строку версии. Ни PIN, ни `pairingKey`, ни `sessionId` здесь не появляются.
 */
object LinkUuids {

    /** Сервис связки: объявляется на `primary`, ищется на `companion`. */
    val SERVICE: UUID = UUID.fromString("5f0c1e01-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** Характеристика кадров: запись от клиента, notify от сервера. */
    val FRAME: UUID = UUID.fromString("5f0c1e02-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** Характеристика обнаружения: только чтение и только публичные константы. */
    val DISCOVERY: UUID = UUID.fromString("5f0c1e03-9d7a-4f2e-8b41-2c5a1d3e7a10")

    /** Стандартный CCCD: без него сервер не шлёт уведомления. */
    val CLIENT_CONFIGURATION: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** Значение характеристики обнаружения; ровно одна публичная строка. */
    const val DISCOVERY_VALUE: String = "velocompanion/1.0"

    /** Локальное имя в scan response: человеку видно, что это `primary`. */
    const val ADVERTISED_NAME: String = "velocompanion-primary"
}
