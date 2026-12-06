package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.StallSales
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.contractsOf
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm
import com.creativegrpcx.cutetownlife.core.sim.shelfExtraDays

/*
 * Meat and egg supply contracts (CTL-519): what a butcher's herd can deliver night by night, the test a butcher signs
 * by and a vendor offers by, and what a butcher keeps back from its stall for them.
 */

/** Whether [itemId] is a meat or eggs: what a butcher, not a farmer, supplies on contract (CTL-519). */
internal fun isAnimalProduct(itemId: String): Boolean = Catalog.item(itemId).category == ItemCategory.ANIMAL_PRODUCT

/** [units] of a good dated [acquired], deliverable on the nights [from]..[until]; [held] when the butcher has it now. */
private class Lot(val acquired: Int, val from: Int, val until: Int, var units: Long, val held: Boolean)

/**
 * The last night [player]'s [itemId] dated [acquired] can be delivered: the night before it spoils with its shelf days,
 * the ice box and house days (CTL-848: a delivery takes only units that keep another night).
 */
private fun GameState.lastNight(player: Player, itemId: String, acquired: Int): Int {
    val shelf = Catalog.item(itemId).shelfDays ?: return Int.MAX_VALUE
    return acquired + shelf + player.shelfExtraDays(tunables) - 2
}

/**
 * What butcher [playerId] has of [itemId] for its contracts up to night [until]: the youngest [held] units it holds
 * now, then what its herd brings in. Eggs are laid at night by every hen grown by then (dated that night, delivered
 * from the next one); pork comes on the morning a pig is ready (delivered that night). Every animal counts as fed
 * every day, with no typhoon and no animal bought; chicken meat never comes (no brain butchers a hen).
 */
private fun GameState.herdLots(playerId: String, itemId: String, held: Long, until: Int): List<Lot> {
    val t = tunables
    val player = players.first { it.id == playerId }
    val today = date.day
    val lots = mutableListOf<Lot>()
    var left = held
    player.inventory.batches[itemId].orEmpty().reversed().forEach { batch ->
        val units = minOf(left, batch.quantity)
        if (units <= 0) return@forEach
        val acquired = batch.acquiredOn.day
        lots += Lot(acquired, today, lastNight(player, itemId, acquired), units, held = true)
        left -= units
    }
    when (itemId) {
        ItemIds.EGG -> {
            val chickens = player.animals.filter { it.kind == AnimalKind.CHICKEN }
            (today until until).forEach { night ->
                val hens = chickens.count { it.fedDays + (night - today) >= t.livestock.chickenAdultFedDays }
                val eggs = hens.toLong() * t.livestock.eggsPerHenPerDay
                if (eggs > 0) lots += Lot(night, night + 1, lastNight(player, itemId, night), eggs, held = false)
            }
        }

        ItemIds.PORK -> player.animals.filter { it.kind == AnimalKind.PIG }.forEach { pig ->
            val waits = (t.livestock.pigReadyFedDays - pig.fedDays).coerceAtLeast(0)
            val day = today + if (waits == 0 && marketClosedByStorm) 1 else waits
            if (day <= until) lots += Lot(day, day, lastNight(player, itemId, day), t.livestock.porkYield, held = false)
        }
    }
    return lots.sortedBy { it.acquired }
}

/**
 * The units [contracts] (signed, or as they would be signed) would come up short if butcher [playerId] delivered
 * them from the youngest [held] units of [itemId] it holds and what its herd brings in ([herdLots]), each night's
 * deliveries oldest first, as the night does ([contractsOvernight]).
 */
private fun GameState.shortfall(playerId: String, itemId: String, contracts: List<Contract>, held: Long): Long {
    val today = date.day
    val until = contracts.maxOfOrNull { it.lastDay } ?: return 0
    val lots = herdLots(playerId, itemId, held, until)
    var short = 0L
    (today..until).forEach { night ->
        var need = contracts.filter { night in it.firstDay..it.lastDay }.sumOf { it.kgPerDay }
        lots.filter { night in it.from..it.until && it.units > 0 }.forEach { lot ->
            val take = minOf(need, lot.units)
            lot.units -= take
            need -= take
        }
        short += need
    }
    return short
}

/** Butcher [playerId]'s signed contracts selling [itemId] that still deliver tonight or later. */
private fun GameState.sellingOn(playerId: String, itemId: String): List<Contract> =
    contractsOf(playerId, OrderSide.SELL).filter { it.signed && it.itemId == itemId && it.lastDay >= date.day }

/**
 * What butcher [playerId] keeps back of the [itemId] it holds for its signed contracts (CTL-519): the fewest units
 * (its youngest: the stall and the market take the oldest first) with which they come up no shorter than with all of
 * it, the herd's goods to come counted first.
 */
internal fun GameState.contractKeep(playerId: String, itemId: String): Long {
    val contracts = sellingOn(playerId, itemId)
    if (contracts.isEmpty()) return 0
    val held = players.first { it.id == playerId }.inventory.count(itemId)
    val least = shortfall(playerId, itemId, contracts, held)
    var low = 0L
    var high = held
    while (low < high) {
        val mid = (low + high) / 2
        if (shortfall(playerId, itemId, contracts, mid) <= least) high = mid else low = mid + 1
    }
    return low
}

/**
 * What a unit of [itemId] earns butcher [playerId] another way, what a contract must pay at least (CTL-519): its stall's
 * reference price after sales tax while the stall would take it, and for eggs only while the coop's eggs of a day pay
 * the stall's rent on their own ([eggsPay], CTL-509: a few eggs go wholesale); else the wholesale market's quote.
 */
internal fun GameState.butcherAlternative(playerId: String, itemId: String, kgPerDay: Long): Double {
    val t = tunables
    val player = players.first { it.id == playerId }
    val wholesale = if (itemId in Wholesale.goods(t)) wholesaleSellQuote(itemId) else 0.0
    val stallTakes = itemId in t.villageDemand &&
        (itemId != ItemIds.EGG || eggsPay(player.animals.count { it.kind == AnimalKind.CHICKEN }))
    if (!stallTakes) return wholesale
    val stall = StallSales.referencePrice(t, itemId, kgPerDay) * (100 - t.salesTaxPercent) / 100
    return maxOf(stall, wholesale)
}

/**
 * The most a night, up to [most], of an offer to buy [itemId] at [price] from [startsIn] nights on for [nights] nights
 * that butcher [playerId] would sign (CTL-519), 0 for none: only when the price pays at least its other way to sell
 * ([butcherAlternative]), and only what its herd can deliver ([herdLots]) without its signed contracts coming up any
 * shorter.
 */
internal fun GameState.butcherCanSign(
    playerId: String,
    itemId: String,
    price: Long,
    startsIn: Int,
    nights: Int,
    most: Long,
): Long {
    if (!isAnimalProduct(itemId) || most < 1) return 0
    if (price < butcherAlternative(playerId, itemId, most)) return 0
    val mine = sellingOn(playerId, itemId)
    val held = players.first { it.id == playerId }.inventory.count(itemId)
    val before = shortfall(playerId, itemId, mine, held)
    fun fits(kg: Long): Boolean {
        val offer = Contract(
            id = -1,
            offeredBy = "",
            side = OrderSide.BUY,
            itemId = itemId,
            kgPerDay = kg,
            price = price,
            days = nights,
            startsIn = startsIn,
            offeredOn = date.day,
            signedBy = playerId,
            firstDay = date.day + startsIn,
        )
        return shortfall(playerId, itemId, mine + offer, held) <= before
    }
    return (most downTo 1).firstOrNull { fits(it) } ?: 0
}
