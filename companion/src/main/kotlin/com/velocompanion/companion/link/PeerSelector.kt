package com.velocompanion.companion.link

/**
 * Чей результат сканирования брать (ADR-006, «Порядок сессии» шаг 3).
 *
 * Когда запись пары хранит адрес пира, `companion` обязан подключаться именно к
 * нему, а не к первому устройству, рекламирующему сервис: на стенде с двумя
 * `primary` иначе кнопка «Найти основной телефон» раз за разом цепляется к
 * чужому. Записи нет — выбирается первый найденный, потому что адреса ещё не
 * существует и его не с чем сверять.
 *
 * Класс вынесен отдельно от GATT-транспорта, чтобы решение «брать этот
 * результат или продолжать скан» проверялось на JVM, без радио.
 */
class PeerSelector(private val expectedAddress: String?) {

    /** Адрес для `ScanFilter.Builder.setDeviceAddress`; `null` — фильтра нет. */
    val scanAddress: String? get() = expectedAddress

    /**
     * Годится ли результат с этим адресом.
     *
     * Сравнение без учёта регистра: Android отдаёт адрес в верхнем регистре, а
     * запись могла сохранить его в любом; `null` с любой стороны — «годится»,
     * если адрес не ожидается.
     */
    fun accepts(address: String?): Boolean {
        val expected = expectedAddress ?: return true
        return expected.equals(address, ignoreCase = true)
    }
}
