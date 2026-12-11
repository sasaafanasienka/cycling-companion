package com.velocompanion.primary.pairing

import com.velocompanion.primary.platform.BleAccess

/**
 * Состояние сопряжения на `primary` (E01-REQ-43..50, INV-5).
 *
 * Состояния — значения, а не диалоги: экран показывает то, что здесь лежит, и не
 * блокирует поездку. `WindowOpen` единственное место, где существует PIN, и его
 * [toString] PIN не печатает — иначе одна строка лога нарушила бы E01-REQ-51.
 */
sealed interface PairingState {

    /** Ни окна, ни пары: ждём действия райдера. */
    data object Idle : PairingState

    /** Окно открыто: PIN на экране, `pair_request` принимается до [expiresAtMillis]. */
    class WindowOpen(
        val pin: String,
        val expiresAtMillis: Long,
        val failures: Int,
    ) : PairingState {

        /** PIN не попадает в текст: состояние печатается в логах и журнале. */
        override fun toString(): String =
            "WindowOpen(expiresAt=$expiresAtMillis, failures=$failures)"

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is WindowOpen) return false
            return pin == other.pin &&
                expiresAtMillis == other.expiresAtMillis &&
                failures == other.failures
        }

        override fun hashCode(): Int = 31 * (31 * pin.hashCode() + expiresAtMillis.hashCode()) + failures
    }

    /** Окно истекло само: `pair_request` получает `not-ready`, окно открывает райдер. */
    data class WindowExpired(val failures: Int) : PairingState

    /** Окно закрыто тремя отказами: райдер должен осознанно открыть его заново. */
    data class WindowClosed(val failures: Int) : PairingState

    /** Пара подтверждена; [sessionId] — номер сессии из записи пары. */
    data class Paired(val sessionId: Long) : PairingState

    /** Пара недействительна: replay или сброс данных, нужно сопряжение заново. */
    data object PairAgainNeeded : PairingState

    /**
     * Подключился телефон с чужим `deviceId` при уже существующей записи пары:
     * ни тега, ни потока он не получает, запись остаётся прежней (F-4, A-2).
     */
    data object ForeignPeer : PairingState
}

/** Почему сопряжение сейчас невозможно — явное состояние, а не молчание (INV-5). */
sealed interface PairingDegradation {

    /** Нет runtime-разрешений BLE: показывается причина и что именно недоступно. */
    data class PermissionDenied(
        val missing: Set<BleAccess>,
        val reason: String,
    ) : PairingDegradation

    /** Bluetooth выключен; окно и скан ждут включения адаптера. */
    data object BluetoothOff : PairingDegradation

    /** Адаптера нет или платформа его не поддерживает. */
    data object BluetoothUnavailable : PairingDegradation
}
