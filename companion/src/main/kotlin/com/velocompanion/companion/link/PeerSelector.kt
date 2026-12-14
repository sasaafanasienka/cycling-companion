package com.velocompanion.companion.link

/**
 * Чей результат сканирования брать (ADR-006, «Порядок сессии» шаг 2).
 *
 * Поиск идёт **по service UUID и никогда по адресу**. `setDeviceAddress` в
 * фильтре — ловушка: приватный адрес пира меняется, а запись пары могла
 * остаться от прошлого телефона, и тогда скан, который «пининт» адрес, не
 * находит никого — райдер видит вечное «Ищем…» вместо отказа. Адрес остаётся
 * проверкой идентичности (INV-20), и проверяется на каждом результате.
 *
 * Чужой адрес не отбрасывается навсегда: он запоминается и, если за
 * [addressGraceMillis] ни один результат не совпал с записью, предлагается как
 * кандидат. Тогда соединение доходит до модели, и та честно говорит «это не та
 * пара» со своими «Забыть пару» и «Повторить» — вместо пустого окна поиска,
 * из которого нет выхода.
 *
 * Класс вынесен отдельно от GATT-транспорта, чтобы решение «брать этот
 * результат или продолжать скан» проверялось на JVM, без радио.
 */
class PeerSelector(
    private val expectedAddress: String?,
    private val addressGraceMillis: Long = ADDRESS_GRACE_MILLIS,
) {

    /**
     * Адрес для `ScanFilter.Builder.setDeviceAddress`; всегда `null`.
     *
     * Свойство оставлено намеренно: это единственное место, где пиннинг мог бы
     * вернуться, и тест держит его пустым. Скан фильтруется только UUID сервиса.
     */
    val scanAddress: String? get() = null

    private var startedAtMillis: Long? = null
    private var foreignCandidate: String? = null

    /** Скан запущен в [nowMillis]: с этого момента считается [addressGraceMillis]. */
    fun onScanStarted(nowMillis: Long) {
        startedAtMillis = nowMillis
        foreignCandidate = null
    }

    /**
     * Годится ли результат с этим адресом для записи пары.
     *
     * Сравнение без учёта регистра: Android отдаёт адрес в верхнем регистре, а
     * запись могла сохранить его в любом. Записи нет — годится любой адрес.
     */
    fun accepts(address: String?): Boolean {
        val expected = expectedAddress ?: return true
        if (address == null) return false
        return expected.equals(address, ignoreCase = true)
    }

    /**
     * К какому адресу подключаться по этому результату; `null` — продолжать скан.
     *
     * Совпадение с записью берётся сразу, чужой адрес — только после
     * [addressGraceMillis] без совпадений (см. KDoc класса). Без
     * [onScanStarted] чужой адрес не берётся никогда: неизвестно, сколько мы
     * уже ищем, а «наверное, это он» — не факт.
     */
    fun choose(address: String?, nowMillis: Long): String? {
        if (address == null) return null
        if (expectedAddress == null || accepts(address)) return address
        foreignCandidate = address
        val started = startedAtMillis ?: return null
        return if (nowMillis - started >= addressGraceMillis) address else null
    }

    companion object {
        /**
         * Сколько искать записанный адрес, прежде чем показать чужой.
         *
         * Десять секунд — компромисс: окно поиска 30 с (R49), и к его концу
         * райдер должен видеть диагноз, а не пустоту; при этом совпадающий
         * адрес успевает ответить первым и чужой не берётся.
         */
        const val ADDRESS_GRACE_MILLIS: Long = 10_000L
    }
}
