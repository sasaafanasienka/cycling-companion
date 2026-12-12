package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens

/**
 * Предел налезания карточки на полосу карты — одно правило на весь экран
 * (E02-REQ-69..75, INV-19).
 *
 * Связывающее число здесь одно: высота полосы. Предел — `floor(0.27 × band)`:
 * 63dp при эталонной полосе 234dp, 51dp на низком экране 640dp (полоса 192dp) и
 * 68dp на 840dp. Число 64dp из PRD — округление эталона, справочный токен
 * `VeloDimens.CARD_OVERLAP_MAX_DP`; ни одна функция в этом файле его не читает,
 * иначе на экране появился бы второй предел (E02-REQ-70).
 *
 * Вторая половина правила — зарезервированные зоны полосы. Карточка не может
 * закрыть точку положения (круг радиусом 56dp с центром на 62 % высоты) и
 * атрибуцию (96×14dp в `navigationBars + 8dp`). Это не второй предел налезания,
 * а пол под ним: `min(27 %, верх точки, верх атрибуции)`. На всех поддержанных
 * высотах минимум — это 27 % (круг стал бы ограничителем только при полосе ниже
 * 160dp, атрибуция — при навигационной вставке выше 118dp на 192dp), поэтому
 * эталонные 63dp остаются точными, а любая крайность может только уменьшить
 * налезание, но не увеличить (E02-REQ-71, 72).
 *
 * Отсчёт всюду от верха полосы карты: и предел, и зоны полосы меряются от него
 * же ([MapBand.puckTopDp], [MapBand.attributionTopDp]), поэтому сравнение —
 * вычитание, а не пересчёт координат.
 */
object CardOverlap {

    /**
     * Предел налезания, dp от верха полосы: `floor(0.27 × bandHeightDp)`.
     *
     * Целочисленное деление и есть округление вниз, поэтому 234dp дают 63dp, а не
     * 63.18dp и не 64dp (E02-REQ-69, 70).
     */
    fun limitDp(bandHeightDp: Int): Int =
        bandHeightDp * VeloDimens.CARD_OVERLAP_PERCENT / 100

    /**
     * Верхняя граница зарезервированных зон, dp от верха полосы: ближайшая к
     * верху полосы из двух зон.
     *
     * @param navBarInsetDp высота системной навигационной полосы: атрибуция
     *   стоит над ней, поэтому на жестовой навигации её верх ниже.
     */
    fun protectedTopFromBandTopDp(
        bandHeightDp: Int,
        navBarInsetDp: Float = 0f,
    ): Float = minOf(
        MapBand.puckTopDp(bandHeightDp),
        MapBand.attributionTopDp(bandHeightDp, navBarInsetDp),
    )

    /**
     * Сколько карточке разрешено зайти на полосу, dp от её верха: предел 27 %,
     * но не глубже верха зарезервированных зон.
     */
    fun maxOverlapFromBandTopDp(
        bandHeightDp: Int,
        navBarInsetDp: Float = 0f,
    ): Float = minOf(
        limitDp(bandHeightDp).toFloat(),
        protectedTopFromBandTopDp(bandHeightDp, navBarInsetDp),
    )

    /** Центр карточки: 48dp ниже центра экрана (E02-REQ-40). */
    fun centreDp(contentHeightDp: Int): Int =
        contentHeightDp / 2 + VeloDimens.CARD_CENTER_OFFSET_DP

    /** Самый низкий допустимый низ карточки, dp от верха экрана. */
    fun lowestBottomDp(
        contentHeightDp: Int,
        bandHeightDp: Int,
        navBarInsetDp: Float = 0f,
    ): Float = contentHeightDp - bandHeightDp +
        maxOverlapFromBandTopDp(bandHeightDp, navBarInsetDp)

    /**
     * Самая высокая карточка, которую пускает правило.
     *
     * Карточка симметрична относительно своего центра, поэтому её низ —
     * `centre + ceil(height / 2)`. Свободного места под центром
     * `room = floor(lowestBottom − centre)` хватает ровно на `2 × room`, и низ
     * самой высокой карточки приходится на предел точно. Отсюда 342dp на эталоне
     * (высота по содержимому обрезается здесь, а не на 360dp) и 262dp на низком
     * экране.
     */
    fun maxHeightDp(
        contentHeightDp: Int,
        bandHeightDp: Int,
        navBarInsetDp: Float = 0f,
    ): Int {
        val room = lowestBottomDp(contentHeightDp, bandHeightDp, navBarInsetDp) - centreDp(contentHeightDp)
        if (room <= 0f) return 0
        return minOf((room * 2f).toInt(), VeloDimens.CARD_MAX_HEIGHT_DP)
    }

    /**
     * Бюджет карточки: где её центр, насколько высокой ей можно быть и сколько
     * полосы ей позволено закрыть (E02-REQ-69, 70, 74).
     *
     * Это то, что видит слот: центр и предел высоты. Гипотетическую карточку
     * отсюда не строят — для настоящего размещения есть [CardPlacement.place].
     */
    data class CardBudget(
        val centreDp: Int,
        val maxHeightDp: Int,
        val limitDp: Int,
    ) {
        /**
         * Самый низкий допустимый низ нарисованной карточки, dp: у самой высокой
         * карточки он и есть предел, у низкой — её собственный низ.
         */
        val lowestBottomDp: Float get() = centreDp + maxHeightDp / 2f
    }

    /** Бюджет карточки в координатах контента (до вычитания верха сцены). */
    fun budget(
        contentHeightDp: Int,
        bandHeightDp: Int = BandLayout.mapHeightDp(contentHeightDp),
        navBarInsetDp: Float = 0f,
    ): CardBudget = CardBudget(
        centreDp = centreDp(contentHeightDp),
        maxHeightDp = maxHeightDp(contentHeightDp, bandHeightDp, navBarInsetDp),
        limitDp = limitDp(bandHeightDp),
    )

    /**
     * Верх нарисованной карточки с учётом подъёма входа: низ не глубже предела.
     *
     * Вход карточки — 8dp подъёма снизу вверх (E02-REQ-34), то есть на первых
     * кадрах карточка стоит **ниже** своего места. Карточка, прижатая к пределу,
     * ушла бы этими 8dp глубже правила, поэтому нарисованный верх — это
     * `min(место + подъём, предел − высота)`. Карточка с запасом поднимается как
     * обычно, прижатая — только проявляется. Одно правило и для слота: он считает
     * эту же величину, но в пикселях (E02-REQ-69, 73; INV-19).
     *
     * @param cardHeightDp измеренная высота содержимого, dp.
     * @param riseDp подъём входа: 8dp в начале, 0 в покое.
     */
    fun drawnTopDp(budget: CardBudget, cardHeightDp: Float, riseDp: Float): Float =
        minOf(
            budget.centreDp - cardHeightDp / 2f + riseDp,
            budget.lowestBottomDp - cardHeightDp,
        )

    /** Верх карточки заданной высоты: центр минус половина высоты. */
    fun topDp(contentHeightDp: Int, cardHeightDp: Int): Int =
        centreDp(contentHeightDp) - cardHeightDp / 2

    /** Низ карточки заданной высоты, dp от верха экрана. */
    fun bottomDp(contentHeightDp: Int, cardHeightDp: Int): Int =
        topDp(contentHeightDp, cardHeightDp) + cardHeightDp

    /** Фактическое налезание нарисованной карточки, dp (0, если она выше карты). */
    fun overlapDp(contentHeightDp: Int, cardHeightDp: Int, bandHeightDp: Int): Int =
        (bottomDp(contentHeightDp, cardHeightDp) - (contentHeightDp - bandHeightDp))
            .coerceAtLeast(0)
}
