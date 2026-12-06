package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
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
 *
 * A vendor's goods bought to sell are held too, in [stock] (CTL-842): per good, what it holds in its bag, on its stall
 * and in its sell orders on the board ([vendorStock]), bought at what was paid ([MoneyFlow.WHOLESALE_BUY],
 * [MoneyFlow.BOARD_PURCHASES]); they leave, first in first out, when they are sold, spoil or are thrown away. [startStock]
 * is the vendor's stock when watching starts (held at no cost); nobody else's goods are inputs.
 */
class HeldInputs(
    start: Player,
    private val tunables: Tunables = Balance.DEFAULT,
    startStock: Map<String, Long> = emptyMap(),
) {
    val feed = InputLots().apply { add(start.feedGrams, 0) }
    val corn = InputLots().apply { if (start.feedsCorn) add(start.inventory.count(ItemIds.CORN), 0) }

    /** A vendor's goods per item id at what was paid for them (CTL-842); empty for every other role. */
    val stock = mutableMapOf<String, InputLots>().apply {
        if (start.role ==
            Role.VENDOR
        ) {
            startStock.forEach { (itemId, units) -> getOrPut(itemId) { InputLots() }.add(units, 0) }
        }
    }

    /** What a vendor's stock that spoiled has cost so far, at what was paid for it (CTL-848's report). */
    var stockSpoiled: Long = 0
        private set

    /** Per animal id, what the feed it ate before producing cost (CTL-520). */
    val growing = mutableMapOf<Int, Long>()

    /** What the inputs held were paid, the feed in growing animals and a vendor's stock included. */
    val value: Long get() = feed.value + corn.value + growing.values.sum() + stock.values.sumOf { it.value }

    /**
     * A vendor's stock went [was] → [now] (units per good, [vendorStock]) in one action, anyone's: what went out
     * leaves oldest first; what came in is held at [paid], the action's purchases, shared by the units each good got.
     */
    fun stockByDay(was: Map<String, Long>, now: Map<String, Long>, paid: Long) {
        val moved = (was.keys + now.keys).associateWith { (now[it] ?: 0) - (was[it] ?: 0) }
        moved.filterValues { it < 0 }.forEach { (itemId, by) -> stock[itemId]?.take(-by) }
        receive(moved.filterValues { it > 0 }, paid)
    }

    /**
     * A vendor's night (CTL-842), [was] → [now] ([vendorStock]): what came in (supply-contract deliveries) is held at
     * [paid], the night's board purchases; then what [night] sold at its stall and what spoiled leave, oldest first.
     * Deliveries come in before the goods spoil ([com.creativegrpcx.cutetownlife.core.sim.NightStep.CASH_FLOWS] is
     * before SPOILAGE), so a delivered unit can spoil the same night: it is held first, then spent (CTL-846; taken
     * before it was held, it stayed in the lots for good).
     */
    fun stockByNight(was: Map<String, Long>, now: Map<String, Long>, night: PlayerNight, paid: Long) {
        val out = night.sales.groupBy { it.itemId }.mapValues { (_, sales) -> sales.sumOf { it.sold } }
            .let { sold ->
                (sold.keys + night.spoiled.keys).associateWith { (sold[it] ?: 0) + (night.spoiled[it] ?: 0) }
            }
        val goods = was.keys + now.keys + out.keys
        // What else came in or went out than the sales and spoilage: the deliveries, or (never expected) more out.
        val rest = goods.associateWith { (now[it] ?: 0) - (was[it] ?: 0) + (out[it] ?: 0) }
        receive(rest.filterValues { it > 0 }, paid)
        goods.forEach { itemId ->
            val lots = stock[itemId] ?: return@forEach
            // Sales before spoilage, as the night runs them; both leave oldest first.
            val spoiled = night.spoiled[itemId] ?: 0
            val gone = (out[itemId] ?: 0) - spoiled - minOf(0, rest.getValue(itemId))
            if (gone > 0) lots.take(gone)
            if (spoiled > 0) stockSpoiled += lots.take(spoiled)
        }
    }

    /** [units] per good came in for [paid] in all, shared by units (the last good takes what rounding leaves). */
    private fun receive(units: Map<String, Long>, paid: Long) {
        val total = units.values.sum()
        if (total <= 0) return
        var left = paid
        units.entries.forEachIndexed { i, (itemId, quantity) ->
            val cost = if (i == units.size - 1) left else paid * quantity / total
            left -= cost
            stock.getOrPut(itemId) { InputLots() }.add(quantity, cost)
        }
    }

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

    companion object {
        private const val GRAMS_PER_KG = 1_000L

        /** What a vendor paid in [now]'s flows since [was]: wholesale buys and board purchases (CTL-842), as a cost. */
        fun stockPaid(was: Player, now: Player): Long = listOf(MoneyFlow.WHOLESALE_BUY, MoneyFlow.BOARD_PURCHASES)
            .sumOf { -((now.flowsToday[it] ?: 0) - (was.flowsToday[it] ?: 0)) }

        /** Corn a butcher holds is feed; anyone else's is goods to sell (a vendor's held as stock, CTL-842). */
        private val Player.feedsCorn: Boolean get() = role == Role.BUTCHER
    }
}

/**
 * A vendor's goods in this state (CTL-842), units per item id: in its bag, on its stall and in its sell orders on the
 * board. Moving them between those places changes nothing; buying, selling, spoiling or throwing them away does.
 */
fun GameState.vendorStock(playerId: String): Map<String, Long> {
    val player = players.firstOrNull { it.id == playerId } ?: return emptyMap()
    val units = player.inventory.totals.toMutableMap()
    player.stall?.listings.orEmpty().forEach { units.merge(it.itemId, it.quantity, Long::plus) }
    board.filter { it.playerId == playerId }.forEach { order ->
        order.goods.sumOf { it.quantity }.takeIf { it > 0 }?.let { units.merge(order.itemId, it, Long::plus) }
    }
    return units.filterValues { it > 0 }
}
