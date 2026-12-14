package com.velocompanion.companion.link

/** Чем кончилась попытка поднять линк; значение, а не исключение (INV-5). */
sealed interface LinkStartResult {

    data object Started : LinkStartResult

    data class Refused(val cause: LinkStartFailure) : LinkStartResult
}

/** Почему линк не поднялся. */
enum class LinkStartFailure {
    PERMISSION_DENIED,
    BLUETOOTH_OFF,
    NO_ADAPTER,
    NO_LE_ADVERTISER,
    START_FAILED,
}
