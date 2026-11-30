package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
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
 *
 * Feed eaten by an animal that hasn't produced yet (a chick not yet laying, any pig) stays held too, in [growing]
 * (CTL-520): part of the animal's value, like its price. A hen lays from the day it is grown, so from then on its
 * feed is spent as it is eaten; what it ate while growing stays with it. When an animal is butchered or sold, its
 * counted feed leaves with it (spent that day, against its meat or its sale).
 */
class HeldInputs(start: Player, private val tunables: Tunables = Balance.DEFAULT) {
    val feed = InputLots().apply { add(start.feedGrams, 0) }
    val corn = InputLots().apply { if (start.feedsCorn) add(start.inventory.count(ItemIds.CORN), 0) }

    /** Per animal id, what the feed it ate before producing cost (CTL-520). */
    val growing = mutableMapOf<Int, Long>()

    /** What the inputs held were paid, the feed in growing animals included. */
    val value: Long get() = feed.value + corn.value + growing.values.sum()

    /**
     * One action by day, [was] → [now]: what came in at the price paid (the action's [MoneyFlow.FEED_AND_SEED] for
     * feed; [MoneyFlow.WHOLESALE_BUY] and [MoneyFlow.BOARD_PURCHASES] for corn), what went out first in first out.
     * Feeding that eats corn uses up the feed stock and the corn, and the grams left over from the corn stay in the
     * stock at the corn's price. An animal gone (butchered or sold) takes its counted feed with it.
     */
    fun byDay(was: Player, now: Player, fed: Boolean) {
        val nowIds = now.animals.map { it.id }.toSet()
        was.animals.filter { it.id !in nowIds }.forEach { growing.remove(it.id) }
        if (!fed) return stock(was, now, fed = false)
        val before = feed.value + corn.value
        stock(was, now, fed = true)
        countGrowing(was.animals.filter { !it.fedToday }, eaten = before - feed.value - corn.value)
    }

    /**
     * What [hungry] ate, [eaten] at cost, shared by their grams: the share of those that haven't produced goes to
     * [growing], the rest (and what rounding leaves) is spent.
     */
    private fun countGrowing(hungry: List<Animal>, eaten: Long) {
        val grams = hungry.sumOf { it.feedGrams(tunables) }
        if (grams <= 0 || eaten <= 0) return
        hungry.filter { !it.producing() }.forEach { animal ->
            growing.merge(animal.id, eaten * animal.feedGrams(tunables) / grams, Long::plus)
        }
    }

    /** A grown hen lays every fed day; a pig's one product is its meat, so it never produces while it lives. */
    private fun Animal.producing(): Boolean = kind == AnimalKind.CHICKEN && grown(tunables)

    private fun stock(was: Player, now: Player, fed: Boolean) {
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
