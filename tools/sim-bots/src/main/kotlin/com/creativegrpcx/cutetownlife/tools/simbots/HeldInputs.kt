package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds

/**
 * One kind of held input as lots, first in first out (CTL-515): each lot a quantity and what was paid for it. Stock
 * that wasn't bought (a starter kit) is a lot at no cost. [value] is what the lots still held cost.
 */
class InputLots {
    private class Lot(var quantity: Long, var cost: Long)

    private val lots = ArrayDeque<Lot>()

    /** What the lots still held were paid. */
    val value: Long get() = lots.sumOf { it.cost }

    /** How much is held in lots. */
    val quantity: Long get() = lots.sumOf { it.quantity }

    /** [quantity] more held, paid [cost] for all of it. */
    fun add(quantity: Long, cost: Long) {
        if (quantity > 0) lots.addLast(Lot(quantity, cost.coerceAtLeast(0)))
    }

    /** [quantity] used, sold or spoiled, oldest lots first: what it was paid. Past the lots held, nothing. */
    fun take(quantity: Long): Long {
        var left = quantity
        var cost = 0L
        while (left > 0 && lots.isNotEmpty()) {
            val lot = lots.first()
            val taken = minOf(left, lot.quantity)
            val paid = lot.cost * taken / lot.quantity
            cost += paid
            lot.quantity -= taken
            lot.cost -= paid
            left -= taken
            if (lot.quantity == 0L) lots.removeFirst()
        }
        return cost
    }
}

/**
 * One player's held inputs at what was paid for them (CTL-515): the feed stock in grams and, for a butcher, the corn
 * it holds as feed, in kilos. Seeds are bought as they are planted, so none are ever held. Operating income counts
 * the change in [value]: bought and still held is kept, used or spoiled is spent.
 */
class HeldInputs(start: Player) {
    val feed = InputLots().apply { add(start.feedGrams, 0) }
    val corn = InputLots().apply { if (start.feedsCorn) add(start.inventory.count(ItemIds.CORN), 0) }

    /** What the inputs held were paid. */
    val value: Long get() = feed.value + corn.value

    /**
     * One action by day, [was] → [now]: what came in at the price paid (the action's [MoneyFlow.FEED_AND_SEED] for
     * feed; [MoneyFlow.WHOLESALE_BUY] and [MoneyFlow.BOARD_PURCHASES] for corn), what went out first in first out.
     * Feeding that eats corn uses up the feed stock and the corn, and the grams left over from the corn stay in the
     * stock at the corn's price.
     */
    fun byDay(was: Player, now: Player, fed: Boolean) {
        val cornUsed = if (now.feedsCorn) was.inventory.count(ItemIds.CORN) - now.inventory.count(ItemIds.CORN) else 0
        if (fed && cornUsed > 0) {
            feed.take(was.feedGrams)
            val paid = corn.take(cornUsed)
            val leftOver = paid * now.feedGrams / (cornUsed * GRAMS_PER_KG)
            feed.add(now.feedGrams, leftOver)
            return
        }
        change(feed, now.feedGrams - was.feedGrams, cost = -now.paidSince(was, MoneyFlow.FEED_AND_SEED))
        if (now.feedsCorn) {
            change(
                corn,
                -cornUsed,
                cost = -now.paidSince(was, MoneyFlow.WHOLESALE_BUY) - now.paidSince(was, MoneyFlow.BOARD_PURCHASES),
            )
        }
    }

    /**
     * The night, [evening] → [morning]: [spoiledCorn] kilos gone oldest first, then what came in (supply-contract
     * deliveries) at [boardPurchases], the night's board purchases.
     */
    fun byNight(evening: Player, morning: Player, spoiledCorn: Long, boardPurchases: Long) {
        change(feed, morning.feedGrams - evening.feedGrams, cost = 0)
        if (!morning.feedsCorn) return
        corn.take(spoiledCorn)
        change(
            corn,
            morning.inventory.count(ItemIds.CORN) - evening.inventory.count(ItemIds.CORN) + spoiledCorn,
            cost = -boardPurchases,
        )
    }

    private fun change(lots: InputLots, by: Long, cost: Long) {
        if (by > 0) lots.add(by, cost) else lots.take(-by)
    }

    private fun Player.paidSince(was: Player, kind: MoneyFlow): Long =
        (flowsToday[kind] ?: 0) - (was.flowsToday[kind] ?: 0)

    private companion object {
        const val GRAMS_PER_KG = 1_000L

        /** Corn a butcher holds is feed; anyone else's is goods to sell, in net worth already. */
        val Player.feedsCorn: Boolean get() = role == Role.BUTCHER
    }
}
