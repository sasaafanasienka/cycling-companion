package com.velocompanion.protocol

/**
 * Байт `flags` заголовка (AD-4, ADR-004, ADR-005).
 *
 * Определённые биты v1.0: b0 `FRAGMENT_START`, b1 `FRAGMENT_MORE`, b2
 * `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED`; b5..b7 зарезервированы и
 * читаются как 0. Получатель хранит их как есть и не падает на незнакомых —
 * это правило совместимости AD-5.
 *
 * `FRAGMENT_START` помечает кадр как фрагмент серии и стоит на каждом
 * фрагменте: без него последний фрагмент был бы неотличим от целого кадра того
 * же типа. `FRAGMENT_MORE` стоит только там, где за фрагментом есть ещё данные.
 *
 * `TRUNCATED` выставляет отправитель, если хотя бы одно строковое поле урезано
 * лимитом кадра; `companion` дописывает «…».
 */
@JvmInline
value class FrameFlags(val bits: Int) {

    init {
        require(bits in 0..0xFF) { "flags вне байта: $bits" }
    }

    fun has(flag: Int): Boolean = bits and flag != 0

    fun with(flag: Int): FrameFlags = FrameFlags(bits or flag)

    fun without(flag: Int): FrameFlags = FrameFlags(bits and flag.inv())

    val isFragmented: Boolean get() = has(FRAGMENT_START) || has(FRAGMENT_MORE)

    companion object {
        const val FRAGMENT_START: Int = 0x01
        const val FRAGMENT_MORE: Int = 0x02
        const val ACK_REQUESTED: Int = 0x04
        const val RESPONSE: Int = 0x08
        const val TRUNCATED: Int = 0x10

        /** Биты уровня сообщения, а не отдельного кадра серии. */
        const val MESSAGE_BITS: Int = ACK_REQUESTED or RESPONSE or TRUNCATED

        /** Все биты, которые знает v1; b5..b7 зарезервированы. */
        const val KNOWN_BITS: Int = MESSAGE_BITS or FRAGMENT_START or FRAGMENT_MORE

        val NONE: FrameFlags = FrameFlags(0)
    }
}
