package com.velocompanion.companion.link

import com.velocompanion.companion.ble.FrameTransport

/**
 * Владелец одного линка на приложение (F-5).
 *
 * Контракт шва s03 завершает `incoming` при переходе в `Lost`, поэтому
 * транспорт живёт ровно одну сессию связи: после потери связи его не
 * переиспользуют, а создают новый. Слот держит текущий линк и позволяет
 * освободить место только тому, кто закрывает именно его — иначе гонка двух
 * `Lost` оставила бы приложение без транспорта, который ещё жив.
 *
 * Сам слот ничего не запускает: фабрика линка приходит аргументом, поэтому
 * «потеряли связь → повторный поиск создаёт новый транспорт» проверяется на JVM
 * с loopback-транспортом, без Android.
 */
class LinkSlot<T : FrameTransport> {

    private var current: T? = null

    /** Текущий линк или `null`, если связи нет. */
    val link: T? get() = current

    /**
     * Вернуть текущий линк или создать новый.
     *
     * Фабрика возвращает `null`, если линк поднять не удалось (нет разрешения,
     * Bluetooth выключен): слот остаётся пустым, и следующая попытка снова
     * спросит фабрику, а не будет считать, что линк уже есть.
     */
    fun open(create: () -> T?): T? {
        current?.let { return it }
        val created = create() ?: return null
        current = created
        return created
    }

    /** Освободить слот; `true` — закрывать линк нужно вызывающему. */
    fun release(link: T): Boolean {
        if (current !== link) return false
        current = null
        return true
    }

    /**
     * Освободить слот, если линк «завис» — например, скан идёт, а результатов
     * нет. `true` — линк освобождён и его нужно остановить вызывающему.
     *
     * Живой линк (`Live`) под это правило не попадает: повторный поиск не должен
     * рвать уже подтверждённую сессию, только зависшее подключение.
     */
    fun releaseIfStale(link: T, isStale: (T) -> Boolean): Boolean {
        if (current !== link) return false
        if (!isStale(link)) return false
        current = null
        return true
    }
}
