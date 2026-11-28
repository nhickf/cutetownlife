package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.math.floor
import kotlin.math.pow
import kotlinx.serialization.Serializable

/** A stall's price tier, a factor on the day's retail reference price. */
@Serializable
enum class Tier {
    /** Cheaper than the reference: more buyers, and regulars grow. */
    CHEAP,

    /** The reference price. */
    FAIR,

    /** Dearer than the reference: fewer buyers, and regulars drift away. */
    PREMIUM,
    ;

    /** This tier's price as a multiple of the reference price. */
    fun priceFactor(tunables: Tunables): Double = when (this) {
        CHEAP -> tunables.cheapPricePercent / 100.0
        FAIR -> 1.0
        PREMIUM -> tunables.premiumPricePercent / 100.0
    }
}

/** Goods on a stall: [batches] of [itemId] (oldest first, still aging) at [tier], on display from [stockedAt]. */
@Serializable
data class StallListing(val itemId: String, val batches: List<Batch>, val tier: Tier, val stockedAt: Clock) {
    /** Units on display. */
    val quantity: Long get() = batches.sumOf { it.quantity }
}

/** A leased market stall and what is on it today. Sales resolve at night ([StallSales.resolve]). */
@Serializable
data class Stall(val listings: List<StallListing> = emptyList())

/**
 * What one listing did in a day: units [sold] of the [stocked], gross [income] and the [tax] taken from it.
 * [soldOutInMorning] is true when it was on display in the morning wave and had nothing left when it ended (10:00).
 */
@Serializable
data class StallSale(
    val playerId: String,
    val itemId: String,
    val tier: Tier,
    val stocked: Long,
    val sold: Long,
    val income: Long,
    val tax: Long,
    val soldOutInMorning: Boolean = false,
)

/** The state after a day of stall sales, what each listing sold and, at night, the day's market per good. */
data class StallDay(val state: GameState, val sales: List<StallSale>, val goods: List<GoodDay> = emptyList())

/**
 * One good's stall market for a day: the village's [demand], the units players [listed] and [sold] (and their gross
 * [income]), and the units NPC vendors [npcBrought] and [npcSold] at Fair for [npcIncome]. Units rounded half up.
 */
@Serializable
data class GoodDay(
    val itemId: String,
    val demand: Long,
    val listed: Long,
    val sold: Long,
    val income: Long,
    val npcBrought: Long,
    val npcSold: Long,
    val npcIncome: Long,
)

/**
 * The stall market. Each good has the village's daily demand D ([Tunables.villageDemand]), shopping in
 * [Tunables.buyerWaves]. NPC vendors restock at the start of every wave with 70% of that wave's demand. In each wave
 * the buyers split between every seller on display (player listings and the NPC vendors) by weight
 * `stock × priceMultiplier^-4 × (1 + regulars / 60)`, × 1.05 for a vendor.
 */
object StallSales {
    /** The day's retail reference price of [itemId] when players have listed [listed] units in total. */
    fun referencePrice(tunables: Tunables, itemId: String, listed: Long): Double =
        referencePrice(tunables, itemId, listed, npcStock(tunables, itemId, tunables.npcVendorSharePercent))

    /** The share of a day's buyers (0..1) a listing on display from [stockedAt] can still meet. */
    fun reachableShare(tunables: Tunables, stockedAt: Clock): Double =
        tunables.buyerWaves.sumOf { it.sharePercent / 100.0 * it.fractionFrom(stockedAt) }

    /**
     * Resolves every stall in [state] for the day: buyers shop, cash (income less sales tax) goes to the sellers,
     * unsold goods go back to the inventory with their dates (they keep aging), the stalls are cleared and regulars
     * move. Sales take the oldest units first. Pure: the same state always gives the same day.
     */
    fun resolve(state: GameState): StallDay = resolve(state, state.tunables.npcVendorSharePercent)

    /**
     * What each listing in [state] has sold by [at] today, on the same split as [resolve]. Read-only: a player (or
     * a bot) can check mid-day whether a stall sold out; the real sales still resolve at night.
     */
    fun soldBy(state: GameState, at: Clock): List<StallSale> =
        sell(state, state.tunables.npcVendorSharePercent, until = at).map { it.second }

    /** As [resolve]; [withGoods] also summarises every good's market ([GoodDay]), which the night keeps. */
    internal fun resolve(state: GameState, withGoods: Boolean): StallDay {
        val day = resolve(state, state.tunables.npcVendorSharePercent)
        return if (withGoods) day.copy(goods = goods(state, state.tunables.npcVendorSharePercent)) else day
    }

    internal fun resolve(state: GameState, npcSharePercent: Int): StallDay {
        val results = sell(state, npcSharePercent, until = Clock.DAY_END)
        val players = state.players.map { player ->
            if (player.stall == null) return@map player
            val own = results.filter { (_, sale) -> sale.playerId == player.id }
            val inventory = own.fold(player.inventory) { inventory, (listing, sale) ->
                inventory.addAll(listing.itemId, splitOldest(listing.batches, sale.sold).first)
            }
            val premiumSales = own.count { (_, sale) -> sale.tier == Tier.PREMIUM && sale.sold > 0 }
            player.copy(
                inventory = inventory,
                stall = Stall(),
                regulars = nextRegulars(state.tunables, player.regulars, own.map { it.second }),
            ).earn(own.sumOf { (_, sale) -> sale.income - sale.tax })
                .flow(MoneyFlow.TOWN_BUYERS, own.sumOf { (_, sale) -> sale.income })
                .flow(MoneyFlow.SALES_TAX, -own.sumOf { (_, sale) -> sale.tax })
                .gainBonusXp(state.tunables, Skill.BUSINESS, state.tunables.premiumSaleXp * premiumSales)
        }
        return StallDay(state.copy(players = players), results.map { it.second })
    }

    private fun sell(state: GameState, npcSharePercent: Int, until: Clock): List<Pair<StallListing, StallSale>> =
        state.listings().groupBy { (_, listing) -> listing.itemId }.flatMap { (itemId, ofItem) ->
            sellItem(state.tunables, itemId, ofItem, npcSharePercent, until, state.buyerPercent()).sales
        }

    /** Every good's day, listed by players or not, on the same split as [sell]. */
    private fun goods(state: GameState, npcSharePercent: Int): List<GoodDay> {
        val byItem = state.listings().groupBy { (_, listing) -> listing.itemId }
        val t = state.tunables
        return t.villageDemand.keys.map { itemId ->
            val item =
                sellItem(t, itemId, byItem[itemId].orEmpty(), npcSharePercent, Clock.DAY_END, state.buyerPercent())
            GoodDay(
                itemId = itemId,
                demand = t.villageDemand.getValue(itemId),
                listed = item.sales.sumOf { it.second.stocked },
                sold = item.sales.sumOf { it.second.sold },
                income = item.sales.sumOf { it.second.income },
                npcBrought = floor(item.npcBrought + 0.5).toLong(),
                npcSold = item.npcSold,
                npcIncome = total(item.price * Tier.FAIR.priceFactor(t), item.npcSold),
            )
        }
    }

    private fun GameState.listings(): List<Pair<Player, StallListing>> =
        players.flatMap { player -> player.stall?.listings.orEmpty().map { player to it } }

    private fun GameState.buyerPercent(): Int =
        if (stormToday?.strength == StormStrength.STORM) tunables.stormBuyerPercent else 100

    /** One good's day: each listing's sale, the reference [price], and what the NPC vendors brought and sold. */
    private class ItemDay(
        val sales: List<Pair<StallListing, StallSale>>,
        val price: Double,
        val npcBrought: Double,
        val npcSold: Long,
    )

    private fun sellItem(
        t: Tunables,
        itemId: String,
        listings: List<Pair<Player, StallListing>>,
        npcSharePercent: Int,
        until: Clock,
        buyerPercent: Int,
    ): ItemDay {
        val demand = demandOf(t, itemId)
        // A storm day keeps buyers home; NPC vendors still bring their usual stock.
        val buyers = demand * buyerPercent / 100
        val sellers = listings.map { (player, listing) ->
            Seller(
                listing.quantity.toDouble(),
                buyerWeight(t, listing.tier, player.regulars, player.role),
                listing.stockedAt,
            )
        }
        val npc = Seller(0.0, buyerWeight(t, Tier.FAIR, regulars = 0, role = null), Clock.DAY_START)
        val everyone = sellers + npc
        val morningEnd = t.buyerWaves.first().end
        var leftAtMorningEnd: List<Double>? = null
        var npcBrought = 0.0
        t.buyerWaves.forEach { wave ->
            // NPC vendors restock with their share of this wave's demand (what they didn't sell stays out).
            if (wave.start < until) {
                val restock = demand * wave.sharePercent / 100.0 * npcSharePercent / 100.0
                npc.remaining += restock
                npcBrought += restock
            }
            sellWave(wave, buyers, everyone, until)
            if (wave.end == morningEnd) leftAtMorningEnd = sellers.map { it.remaining }
        }

        val listed = listings.sumOf { it.second.quantity }
        val price = referencePrice(t, itemId, listed, npcStock(t, itemId, npcSharePercent))
        val sales = listings.zip(sellers).mapIndexed { i, (pair, seller) ->
            val (player, listing) = pair
            val sold = floor(seller.sold + 0.5).toLong().coerceAtMost(listing.quantity)
            val income = total(price * listing.tier.priceFactor(t), sold)
            val tax = (income * t.salesTaxPercent + 50) / 100
            val outInMorning = listing.stockedAt < morningEnd && (leftAtMorningEnd?.get(i) ?: 1.0) < 0.5
            listing to StallSale(player.id, itemId, listing.tier, listing.quantity, sold, income, tax, outInMorning)
        }
        return ItemDay(sales, price, npcBrought, floor(npc.sold + 0.5).toLong())
    }

    /**
     * Splits one wave's buyers, time segment by time segment, between the sellers on display in each.
     * Segments after [until] don't shop.
     */
    private fun sellWave(wave: BuyerWave, demand: Double, sellers: List<Seller>, until: Clock) {
        val length = (wave.end.minutes - wave.start.minutes).toDouble()
        val inner = sellers.map { it.from } + until
        val cuts = (listOf(wave.start, wave.end) + inner.filter { it > wave.start && it < wave.end })
            .distinct()
            .sorted()
            .filter { it <= until }
        cuts.zipWithNext { from, to ->
            val buyers = demand * wave.sharePercent / 100.0 * (to.minutes - from.minutes) / length
            fill(buyers, sellers.filter { it.from <= from })
        }
    }

    /** Buyers go to sellers by weight; those who find a stall sold out try the others. */
    private fun fill(buyers: Double, present: List<Seller>) {
        var left = buyers
        var open = present.filter { it.remaining > EPSILON }
        while (left > EPSILON && open.isNotEmpty()) {
            val weights = open.map { it.remaining * it.weight }
            val total = weights.sum()
            var unmet = 0.0
            open.forEachIndexed { i, seller ->
                val wanted = left * weights[i] / total
                val taken = minOf(wanted, seller.remaining)
                seller.remaining -= taken
                seller.sold += taken
                unmet += wanted - taken
            }
            left = unmet
            open = open.filter { it.remaining > EPSILON }
        }
    }

    /**
     * Regulars: −1 for a day with Premium sales; +1 for a Cheap or Fair day where nothing ran out before the
     * morning wave ended (a sell-out later in the day is a good day); no change otherwise. Range 0..60.
     */
    private fun nextRegulars(t: Tunables, regulars: Int, sales: List<StallSale>): Int {
        val selling = sales.filter { it.sold > 0 }
        val change = when {
            selling.isEmpty() -> 0
            selling.any { it.tier == Tier.PREMIUM } -> -1
            sales.none { it.soldOutInMorning } -> 1
            else -> 0
        }
        return (regulars + change).coerceIn(0, t.maxRegulars)
    }

    /**
     * How strongly a listing at [tier] draws buyers, before its stock: `priceMultiplier^-4 × (1 + regulars / 60)`,
     * × 1.05 for a vendor (the vendor's perk is a bigger share; village demand stays the same).
     */
    internal fun buyerWeight(t: Tunables, tier: Tier, regulars: Int, role: Role?): Double {
        val base = tier.priceFactor(t).pow(-t.priceWeightExponent) * (1 + regulars.toDouble() / t.regularsWeightDivisor)
        return if (role == Role.VENDOR) base * (100 + t.vendorBuyerBonusPercent) / 100 else base
    }

    private fun referencePrice(t: Tunables, itemId: String, listed: Long, npcStock: Long): Double =
        Pricing.retail(Catalog.item(itemId).basePrice, demandOf(t, itemId), npcStock.toDouble(), listed.toDouble())

    private fun demandOf(t: Tunables, itemId: String): Double = t.villageDemand.getValue(itemId).toDouble()

    private fun npcStock(t: Tunables, itemId: String, sharePercent: Int): Long =
        (t.villageDemand.getValue(itemId) * sharePercent + 50) / 100

    private fun BuyerWave.fractionFrom(stockedAt: Clock): Double {
        val from = maxOf(start.minutes, stockedAt.minutes)
        return ((end.minutes - from).coerceAtLeast(0)).toDouble() / (end.minutes - start.minutes)
    }

    /** One seller in the day's split; mutable only inside [sellItem]. */
    private class Seller(var remaining: Double, val weight: Double, val from: Clock) {
        var sold: Double = 0.0
    }

    private const val EPSILON = 1e-9
}

/** Puts [quantity] units of [itemId] from the inventory on the stall at [tier]; on display once setup is done. */
internal fun GameState.stockStall(actor: String, itemId: String, quantity: Long, tier: Tier): Outcome {
    val player = player(actor)
    val stall = player.stall ?: return reject(Rejection.NoStall)
    if (player.stallSuspended(tunables)) return reject(Rejection.StallSuspended(player.debt))
    if (marketClosedByStorm) return reject(Rejection.MarketClosed)
    if (itemId !in tunables.villageDemand) return reject(Rejection.NotTraded(itemId))
    if (quantity < 1) return reject(Rejection.InvalidQuantity(quantity))
    val held = player.inventory.count(itemId)
    if (held < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = held))
    return spend(tunables.stallSetupCost, actor) { after ->
        val (left, taken) = after.inventory.take(itemId, quantity)
        val listing = StallListing(itemId, taken, tier, stockedAt = after.clock)
        after.copy(inventory = left, stall = stall.copy(listings = stall.listings + listing))
            .gainXp(tunables, XpAction.STOCK_STALL)
    }
}
