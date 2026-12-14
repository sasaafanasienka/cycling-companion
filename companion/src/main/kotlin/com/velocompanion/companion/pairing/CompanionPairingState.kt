package com.velocompanion.companion.pairing

import com.velocompanion.companion.platform.BleAccess

/**
 * Состояние сопряжения на `companion` (E01-REQ-43..50, INV-5).
 *
 * Каждое состояние — то, что экран показывает полосой или карточкой; ни одно не
 * является диалогом и не блокирует экран поездки. PIN здесь не хранится вовсе:
 * райдер вводит его в поле экрана, а дальше живёт только выведенный ключ.
 */
sealed interface CompanionPairingState {

    /** Ничего не происходит: связь не поднята. */
    data object Idle : CompanionPairingState

    /** Идёт поиск `primary` (скан — через фасад платформы). */
    data object Scanning : CompanionPairingState

    /** Для линка нужен OS-bond; [encryptionRequired] — OS уже отказала до шифрования. */
    data class BondRequired(val encryptionRequired: Boolean) : CompanionPairingState

    /** Пара не подтверждена, райдер вводит PIN с экрана `primary`. */
    data object PinEntry : CompanionPairingState

    /** Обмен идёт: [failures] — сколько отказов уже было в этом окне. */
    data class PairingInProgress(val failures: Int) : CompanionPairingState

    /** Пара подтверждена; [sessionId] — номер сессии из записи пары. */
    data class Paired(val sessionId: Long) : CompanionPairingState

    /** PIN не подошёл; [attemptsLeft] — сколько попыток осталось до закрытия окна. */
    data class WrongPin(val attemptsLeft: Int) : CompanionPairingState

    /** `primary` закрыл окно (три отказа или истёкшие пять минут). */
    data object WindowClosed : CompanionPairingState

    /** Три отрицательных `ack` или таймаут: попытки прекращаются, пара не подтверждена. */
    data object PairNotConfirmed : CompanionPairingState

    /** Нужно сопряжение заново: потерян bond, ключ не читается или `sessionId` сброшен. */
    data object PairAgainNeeded : CompanionPairingState

    /**
     * `hello` пришёл от `primary` с чужим `deviceId` при существующей паре:
     * доказательство не отправляется, запись цела, экран объясняет (F-4, A-2).
     */
    data object ForeignPeer : CompanionPairingState
}

/** Почему сопряжение сейчас невозможно — явное состояние, а не пустой экран (INV-5). */
sealed interface CompanionDegradation {

    data class PermissionDenied(
        val missing: Set<BleAccess>,
        val reason: String,
    ) : CompanionDegradation

    data object BluetoothOff : CompanionDegradation

    data object BluetoothUnavailable : CompanionDegradation
}

/**
 * Что стало с нажатием «Подтвердить PIN» (E01-REQ-78, INV-5).
 *
 * `Boolean` здесь было дефектом: экран не мог сказать, почему кнопка ничего не
 * сделала, и райдер оставался гадать. Каждое значение — то, что экран
 * проговаривает рядом с полем.
 */
sealed interface PinSubmitResult {

    /** `pair_request` собран и ушёл в линк: ждём `pair_reply`. */
    data object Sent : PinSubmitResult

    /** Связки нет или она ещё не `Live`: PIN отправлять некуда. */
    data object NoLink : PinSubmitResult

    /** Нет runtime-разрешений Bluetooth: сначала шаг 1 онбординга. */
    data object MissingPermissions : PinSubmitResult

    /** В поле не шесть цифр: это ошибка ввода, а не отказ пары. */
    data object InvalidPin : PinSubmitResult

    /**
     * PIN не принят сейчас: окно закрыто, пара не подтверждена, отвечает чужой
     * `primary` или кадр не встал в очередь.
     */
    data object NotAccepted : PinSubmitResult
}
