package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * The festival stalls' numbers ([Tunables.festivalStalls], CTL-926, D-904; DECISIONS 2026-12-09): [slots] stalls on
 * the plaza rented for [rentPesos] (after inflation) on a food-cart day ([foodCartsToday]), open in the food carts'
 * hours. At night each good's pool is its day demand × [poolPercent] × [buyerPercent] (× [ownGoodsPercent] for the
 * festival's [ownGoods]: festival name -> item ids or [com.creativegrpcx.cutetownlife.core.model.ItemCategory] names).
 * The whole roast pig has no day demand: [roastPigPool] a festival, [roastPigFiestaPool] at the Village Fiesta.
 * CTL-928: the traveling jeweler sells at [jewelerPercent] of the catalog price ([jewelerPrice]).
 * CTL-969: each piece of crafted jewelry ([CRAFTED_JEWELRY]) has a fixed pool too: [craftedPool] a festival,
 * [craftedFiestaPool] at the Village Fiesta, sold at the catalog price.
 */
@Serializable
data class FestivalStallTunables(
    val slots: Int = 4,
    val rentPesos: Long = 150,
    val buyerPercent: Int = 170,
    val poolPercent: Int = 30,
    val ownGoodsPercent: Int = 170,
    val ownGoods: Map<String, List<String>> = mapOf(
        // Fruiting crops stand in for fruit, as the Fruit Fair's contest does (CTL-867).
        "Summer Fruit Fair" to listOf(ItemIds.TOMATO, ItemIds.EGGPLANT, ItemIds.PUMPKIN),
        "Village Fiesta" to listOf(ItemIds.PORK, ItemIds.CHICKEN_MEAT, ItemIds.EGG, WHOLE_ROAST_PIG),
        "Rainy Day Bazaar" to listOf("FISH"),
        "Rice Harvest Thanksgiving" to listOf(ItemIds.RICE),
        "Harvest Fair" to listOf("CROP"),
    ),
    val roastPigPool: Long = 2,
    val roastPigFiestaPool: Long = 4,
    val jewelerPercent: Int = 150,
    val craftedPool: Long = 2,
    val craftedFiestaPool: Long = 4,
) {
    companion object {
        /** The whole roast pig's id (in the catalog since CTL-930); its festival pool is fixed. */
        const val WHOLE_ROAST_PIG = "whole_roast_pig"

        /** The festival whose stalls sell [roastPigFiestaPool] roast pigs. */
        const val VILLAGE_FIESTA = "Village Fiesta"
    }
}

/** One festival stall rented today (CTL-926): [slot] on the plaza, the renter [playerId] and what it shows. */
@Serializable
data class FestivalStall(val slot: Int, val playerId: String, val listings: List<StallListing> = emptyList())

/** The festival stall [playerId] rented today, or null. */
fun GameState.festivalStallOf(playerId: String): FestivalStall? = festivalStalls.firstOrNull { it.playerId == playerId }

/** Today's festival stall rent: [FestivalStallTunables.rentPesos] after inflation. */
fun GameState.festivalStallRent(): Long = inflated(tunables.festivalStalls.rentPesos)

/**
 * True when [itemId] may go on a festival stall: a good the village buys ([Tunables.villageDemand]), the whole roast
 * pig or a piece of crafted jewelry (CTL-969). Never-traded goods (pantry, other jewelry, pet food, tools) and snacks
 * are not.
 */
fun Tunables.festivalSellable(itemId: String): Boolean = itemId in villageDemand || hasFixedFestivalPool(itemId)

/** True for goods whose festival pool is fixed and sold at the catalog price: the roast pig and crafted jewelry. */
internal fun hasFixedFestivalPool(itemId: String): Boolean =
    itemId == FestivalStallTunables.WHOLE_ROAST_PIG || isCraftedJewelry(itemId)

/** True when [itemId] is today's festival's own good ([FestivalStallTunables.ownGoods]); false on other days. */
fun GameState.isFestivalOwnGood(itemId: String): Boolean {
    val festival = Calendar.festivalOn(date)?.name ?: return false
    val own = tunables.festivalStalls.ownGoods[festival].orEmpty()
    if (itemId in own) return true
    val category = Catalog.all.firstOrNull { it.id == itemId }?.category ?: return false
    return category.name in own
}

/**
 * Today's festival stall buyers for [itemId] in whole units (rounded half up): its day demand (with the day's demand
 * multiplier and the events' own, as the stall market's) × [FestivalStallTunables.poolPercent] ×
 * [FestivalStallTunables.buyerPercent], × [FestivalStallTunables.ownGoodsPercent] for the festival's own goods. The whole
 * roast pig's is fixed ([FestivalStallTunables.roastPigPool], [FestivalStallTunables.roastPigFiestaPool] at the Village
 * Fiesta), and so is each crafted piece's ([FestivalStallTunables.craftedPool], [FestivalStallTunables.craftedFiestaPool];
 * CTL-969). 0 for a good nobody buys and on a day without food carts.
 */
fun GameState.festivalPool(itemId: String): Long {
    if (!foodCartsToday()) return 0
    val f = tunables.festivalStalls
    val fiesta = Calendar.festivalOn(date)?.name == FestivalStallTunables.VILLAGE_FIESTA
    if (itemId == FestivalStallTunables.WHOLE_ROAST_PIG) return if (fiesta) f.roastPigFiestaPool else f.roastPigPool
    if (isCraftedJewelry(itemId)) return if (fiesta) f.craftedFiestaPool else f.craftedPool
    if (itemId !in tunables.villageDemand) return 0
    val dayPercent = demandMultiplierPercent().toLong() * goodDemandPercent(itemId) / 100
    val own = if (isFestivalOwnGood(itemId)) f.ownGoodsPercent.toLong() else 100L
    return roundDiv(
        dailyDemand(itemId) * dayPercent * f.poolPercent * f.buyerPercent * own,
        100L * 100L * 100L * 100L,
    )
}

/** True while a festival stall visit costing [cost] from [clock] ends by its closing (the food carts' hours). */
private fun Tunables.festivalStallOpen(clock: Clock, cost: Cost): Boolean =
    clock >= festivalFood.opens && clock.minutes + cost.minutes <= festivalFood.closes.minutes

/**
 * Why [Action.RentFestivalStall] of [slot] would be refused for [player] now, or null when it goes through (the
 * clock is [spend]'s). In order: [Rejection.NoFestivalToday], [Rejection.StallClosed], [Rejection.NoSuchSlot],
 * [Rejection.SlotTaken], [Rejection.AlreadyRented], [Rejection.NotEnoughCash].
 */
fun GameState.festivalStallRefusal(player: Player, slot: Int): Rejection? = when {
    !foodCartsToday() -> Rejection.NoFestivalToday

    !tunables.festivalStallOpen(player.clock, tunables.errandCost) ->
        Rejection.StallClosed(tunables.festivalFood.opens, tunables.festivalFood.closes)

    slot !in 0 until tunables.festivalStalls.slots -> Rejection.NoSuchSlot(slot)

    festivalStalls.any { it.slot == slot } -> Rejection.SlotTaken(slot)

    festivalStallOf(player.id) != null -> Rejection.AlreadyRented

    player.cash < festivalStallRent() -> Rejection.NotEnoughCash(festivalStallRent(), player.cash)

    else -> null
}

/**
 * [Action.RentFestivalStall]: [slot] for the afternoon, an errand ([Tunables.errandCost]); the rent
 * ([festivalStallRent]) is [MoneyFlow.FESTIVAL_STALL_RENT], which the Village Fund takes in at night ([FUND_INCOME]).
 */
internal fun GameState.rentFestivalStall(actor: String, slot: Int): Outcome {
    festivalStallRefusal(player(actor), slot)?.let { return reject(it) }
    val rent = festivalStallRent()
    // The slot is taken before the clock moves, so a night the errand ends (passing out) already holds it.
    val staged = copy(festivalStalls = (festivalStalls + FestivalStall(slot, actor)).sortedBy { it.slot })
    val rented = staged.spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - rent).flow(MoneyFlow.FESTIVAL_STALL_RENT, -rent)
    }
    return rented.rejection?.let { reject(it) } ?: rented
}

/**
 * [Action.StockFestivalStall]: [quantity] of [itemId] from the bag onto the player's festival stall at [tier], oldest
 * batches first, as [stockStall] does but with no display limit beyond the bag ([Tunables.stallSetupCost]). Refused
 * [Rejection.NoFestivalStall] without a rented slot, [Rejection.StallClosed] outside its hours,
 * [Rejection.NotSellable] for goods never traded ([festivalSellable]), [Rejection.SalesBlocked] during a disease,
 * [Rejection.InvalidQuantity], [Rejection.NotEnoughGoods].
 */
internal fun GameState.stockFestivalStall(actor: String, itemId: String, quantity: Long, tier: Tier): Outcome {
    val player = player(actor)
    val stall = festivalStallOf(actor) ?: return reject(Rejection.NoFestivalStall)
    if (!tunables.festivalStallOpen(player.clock, tunables.stallSetupCost)) {
        return reject(Rejection.StallClosed(tunables.festivalFood.opens, tunables.festivalFood.closes))
    }
    if (!tunables.festivalSellable(itemId)) return reject(Rejection.NotSellable(itemId))
    if (salesBlocked(actor, itemId)) return reject(Rejection.SalesBlocked(itemId))
    if (quantity < 1) return reject(Rejection.InvalidQuantity(quantity))
    val held = player.inventory.count(itemId)
    if (held < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = held))
    val (left, taken) = player.inventory.take(itemId, quantity)
    val listing = StallListing(itemId, taken, tier, stockedAt = player.clock + tunables.stallSetupCost.minutes)
    // On the stall before the clock moves, so a night the setup ends (passing out) sells it.
    val staged = copy(
        festivalStalls = festivalStalls.map {
            if (it.slot == stall.slot) it.copy(listings = it.listings + listing) else it
        },
    )
    val stocked = staged.spend(tunables.stallSetupCost, actor) { after ->
        after.copy(inventory = left).gainXp(tunables, XpAction.STOCK_STALL)
    }
    return stocked.rejection?.let { reject(it) } ?: stocked
}

/**
 * [Action.UnstockFestivalStall]: every listing of [itemId] on the player's festival stall back to the bag with its
 * days; no clock. Refused [Rejection.NoFestivalStall] without a rented slot, [Rejection.NothingOnStall] when none is
 * listed.
 */
internal fun GameState.unstockFestivalStall(actor: String, itemId: String): Outcome {
    val stall = festivalStallOf(actor) ?: return reject(Rejection.NoFestivalStall)
    val (back, kept) = stall.listings.partition { it.itemId == itemId }
    if (back.isEmpty()) return reject(Rejection.NothingOnStall)
    val state = updatePlayer(actor) { player ->
        player.copy(inventory = back.fold(player.inventory) { bag, l -> bag.addAll(l.itemId, l.batches) })
    }
    val stalls = state.festivalStalls.map { if (it.slot == stall.slot) it.copy(listings = kept) else it }
    return Outcome(state.copy(festivalStalls = stalls))
}

/** The night's festival stalls settled: the state (stalls cleared) and every listing's [StallSale] (festival). */
internal data class FestivalNight(val state: GameState, val sales: List<StallSale>)

/**
 * The night's festival stall sales (CTL-926), after the stall market ([goods] holds each good's price of the day).
 * For each good its [festivalPool] is shared among the listings in proportion to their stock (whole units, rounded
 * down; the remainder to the earliest stocked, as far as their stock goes), at the stall's tier price of the day
 * (the roast pig and crafted jewelry at their catalog price); the units leave oldest first and silver and gold sell for more. Stall tax as
 * the stall's; income is [MoneyFlow.TOWN_BUYERS], tax [MoneyFlow.SALES_TAX]. Unsold goods go back to the bag with
 * their days, and the stalls are cleared.
 */
internal fun GameState.festivalStallsSettled(goods: List<GoodDay>): FestivalNight {
    if (festivalStalls.isEmpty()) return FestivalNight(this, emptyList())
    val t = tunables
    data class Listed(val playerId: String, val listing: StallListing, val order: Int)
    val all = festivalStalls.flatMap { stall -> stall.listings.map { stall.playerId to it } }
        .mapIndexed { i, (id, listing) -> Listed(id, listing, i) }
    val sold = mutableMapOf<Int, Long>()
    all.groupBy { it.listing.itemId }.forEach { (itemId, listed) ->
        val pool = festivalPool(itemId)
        val stock = listed.sumOf { it.listing.quantity }
        if (stock <= pool) {
            listed.forEach { sold[it.order] = it.listing.quantity }
            return@forEach
        }
        listed.forEach { sold[it.order] = pool * it.listing.quantity / stock }
        var left = pool - listed.sumOf { sold.getValue(it.order) }
        listed.sortedWith(compareBy({ it.listing.stockedAt.minutes }, { it.order })).forEach {
            val more = minOf(left, it.listing.quantity - sold.getValue(it.order))
            sold[it.order] = sold.getValue(it.order) + more
            left -= more
        }
    }
    val sales = all.map { (playerId, listing, order) ->
        val units = sold[order] ?: 0L
        val price = if (hasFixedFestivalPool(listing.itemId)) {
            Catalog.item(listing.itemId).basePrice.toDouble()
        } else {
            goods.firstOrNull { it.itemId == listing.itemId }?.price ?: 0.0
        }
        val income = t.valueOf(splitOldest(listing.batches, units).second, price * listing.tier.priceFactor(t))
        val tax = t.salesTax(income, ratePercent(Rate.SALES_TAX))
        val sale =
            StallSale(playerId, listing.itemId, listing.tier, listing.quantity, units, income, tax, festival = true)
        Triple(listing, units, sale)
    }
    val players = players.map { player ->
        val own = sales.filter { it.third.playerId == player.id }
        if (own.isEmpty()) return@map player
        val bag = own.fold(player.inventory) { bag, (listing, units, _) ->
            bag.addAll(listing.itemId, splitOldest(listing.batches, units).first)
        }
        val units = own.sumOf { it.second }
        val income = own.sumOf { it.third.income }
        val tax = own.sumOf { it.third.tax }
        player.copy(inventory = bag, tally = player.tally.copy(unitsSold = player.tally.unitsSold + units))
            .earn(income - tax)
            .flow(MoneyFlow.TOWN_BUYERS, income)
            .flow(MoneyFlow.SALES_TAX, -tax)
            .gainXp(t, XpAction.SELL, units = units.toInt())
    }
    return FestivalNight(copy(players = players, festivalStalls = emptyList()), sales.map { it.third })
}
