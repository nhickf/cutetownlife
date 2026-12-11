package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.math.floor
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
 * [haggles] counts the hagglers among its buyers ([Haggling], settled at night). [festival] marks a festival stall's
 * sale (CTL-926, [festivalStallsSettled]).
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
    val haggles: Int = 0,
    val festival: Boolean = false,
)

/** The state after a day of stall sales, what each listing sold and, at night, the day's market per good. */
data class StallDay(val state: GameState, val sales: List<StallSale>, val goods: List<GoodDay> = emptyList())

/**
 * One good's stall market for a day: the village's [demand], the units players [listed] and [sold] (and their gross
 * [income]), and the units NPC vendors [npcBrought] and [npcSold] at Fair for [npcIncome]; [price] is the day's
 * reference price. Units rounded half up.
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
    val price: Double = 0.0,
)

/**
 * The stall market (Design Review B2). Each good has the village's daily demand ([GameState.dailyDemand]) × the
 * day's demand multiplier ([demandMultiplierPercent]), shopping in [Tunables.buyerWaves]. Players show only their
 * effective listings ([displayLimit]). At the start of every wave NPC vendors top their stock up to clamp(D − L,
 * floor × D, D) of that wave's demand D, L being the players' stock still on display ([npcTopUp]). In each wave the
 * buyers split between every seller on display by weight `stock × priceMultiplier^-4 × (1 + regulars / 60)`, × 1.05
 * for a vendor. The day's price is [Pricing.retail] on the day's demand and all the stock that was on sale: what the
 * NPCs brought plus the players' effective listings. What the buyers pay is capped by the day's NPC household
 * budget ([householdBudget], Design Review E5): staples first, then the rest, cheapest offers first.
 */
object StallSales {
    /**
     * The day's retail reference price of [itemId] when players have [listed] units on display from the day's start,
     * on an ordinary day (no demand multiplier) in a village of the base population.
     */
    fun referencePrice(tunables: Tunables, itemId: String, listed: Long): Double {
        val seller = Player(id = "", name = "", cash = 0)
        val listing = StallListing(itemId, listOf(Batch(listed, GameDate.FIRST)), Tier.FAIR, Clock.DAY_START)
        val listings = if (listed > 0) listOf(seller to listing) else emptyList()
        return sellItem(
            tunables,
            tunables.basePopulation,
            itemId,
            listings,
            Clock.DAY_END,
            multiplierPercent = 100,
        ).price
    }

    /** The share of a day's buyers (0..1) a listing on display from [stockedAt] can still meet. */
    fun reachableShare(tunables: Tunables, stockedAt: Clock): Double =
        tunables.buyerWaves.sumOf { it.sharePercent / 100.0 * it.fractionFrom(stockedAt) }

    /**
     * The NPC vendors' top-up at a wave's start: what brings their stock on display ([npcOnDisplay]) to clamp(D − L,
     * [floorPercent] × D, D) for the wave's demand [waveDemand] and the players' stock on display [playerStock].
     * Never negative: NPCs don't take stock away.
     */
    fun npcTopUp(waveDemand: Double, playerStock: Double, npcOnDisplay: Double, floorPercent: Int): Double {
        val target = (waveDemand - playerStock).coerceIn(waveDemand * floorPercent / 100.0, waveDemand)
        return (target - npcOnDisplay).coerceAtLeast(0.0)
    }

    /**
     * Resolves every stall in [state] for the day: buyers shop, cash (income less sales tax) goes to the sellers,
     * unsold goods go back to the inventory with their dates (they keep aging), the stalls are cleared and regulars
     * move. Sales take the oldest units first. Pure: the same state always gives the same day.
     */
    fun resolve(state: GameState): StallDay = resolve(state, withGoods = false)

    /**
     * What each listing in [state] has sold by [at] today, on the same split as [resolve]. Read-only: a player (or
     * a bot) can check mid-day whether a stall sold out; the real sales still resolve at night.
     */
    fun soldBy(state: GameState, at: Clock): List<StallSale> = sell(state, until = at).map { it.second }

    /** The units each of [playerId]'s listings has sold by [at] today, in the stall's order, as [soldBy] counts them. */
    fun soldByListing(state: GameState, playerId: String, at: Clock): List<Long> {
        val sales = sell(state, until = at)
        return state.player(playerId).stall?.listings.orEmpty().map { listing ->
            sales.firstOrNull { it.first === listing }?.second?.sold ?: 0L
        }
    }

    /** As [resolve]; [withGoods] also summarises every good's market ([GoodDay]), which the night keeps. */
    internal fun resolve(state: GameState, withGoods: Boolean): StallDay {
        val market = market(state, Clock.DAY_END).map { it.haggled(state) }
        val results = market.flatMap { it.sales }
        val t = state.tunables
        val players = state.players.map { player ->
            if (player.stall == null) return@map player
            val own = results.filter { (_, sale) -> sale.playerId == player.id }
            val inventory = own.fold(player.inventory) { inventory, (listing, sale) ->
                inventory.addAll(listing.itemId, splitOldest(listing.batches, sale.sold).first)
            }
            val premiumSales = own.count { (_, sale) -> sale.tier == Tier.PREMIUM && sale.sold > 0 }
            val regulars = nextRegulars(t, player.regulars, own.map { it.second }) + Haggling.regularsChange(t, player)
            val sold = own.sumOf { (_, sale) -> sale.sold }
            val tally = player.tally.copy(
                stallSaleDays = player.tally.stallSaleDays + if (sold > 0) 1 else 0,
                unitsSold = player.tally.unitsSold + sold,
            )
            player.copy(
                inventory = inventory,
                stall = Stall(),
                regulars = regulars.coerceIn(0, t.maxRegulars),
                tally = tally,
            ).earn(own.sumOf { (_, sale) -> sale.income - sale.tax })
                .flow(MoneyFlow.TOWN_BUYERS, own.sumOf { (_, sale) -> sale.income })
                .flow(MoneyFlow.SALES_TAX, -own.sumOf { (_, sale) -> sale.tax })
                .gainBonusXp(t, Skill.BUSINESS, t.premiumSaleXp.toLong() * premiumSales)
                .gainXp(t, XpAction.SELL, units = sold.toInt())
                .gainXp(t, XpAction.HAGGLE, units = own.sumOf { (_, sale) -> sale.haggles })
        }
        val day = StallDay(state.copy(players = players), results.map { it.second })
        return if (withGoods) day.copy(goods = goods(state, market)) else day
    }

    private fun sell(state: GameState, until: Clock): List<Pair<StallListing, StallSale>> =
        market(state, until).flatMap { it.sales }

    /** Every good's day, listed by players or not, on the same split as [sell]. */
    private fun goods(state: GameState, market: List<ItemDay>): List<GoodDay> {
        val t = state.tunables
        return market.map { item ->
            val itemId = item.itemId
            GoodDay(
                itemId = itemId,
                demand = state.dailyDemand(itemId),
                listed = item.sales.sumOf { it.second.stocked },
                sold = item.sales.sumOf { it.second.sold },
                income = item.sales.sumOf { it.second.income },
                npcBrought = floor(item.npcBrought + 0.5).toLong(),
                npcSold = item.npcSold,
                npcIncome = total(item.price * Tier.FAIR.priceFactor(t), item.npcSold),
                price = item.price,
            )
        }
    }

    private fun GameState.listings(): List<Pair<Player, StallListing>> =
        players.flatMap { player -> player.stall?.listings.orEmpty().map { player to it } }

    /** One good's day: each listing's sale, the reference [price], and what the NPC vendors brought and sold. */
    private class ItemDay(
        val sales: List<Pair<StallListing, StallSale>>,
        val price: Double,
        val npcBrought: Double,
        val npcSold: Long,
        val itemId: String = "",
    ) {
        /** This day with every listing's haggles settled ([Haggling.settle]). */
        fun haggled(state: GameState): ItemDay {
            val settled = sales.map { (listing, sale) ->
                val player = state.player(sale.playerId)
                val index = player.stall?.listings.orEmpty().indexOfFirst { it === listing }
                // The stall keeper never haggles (CTL-980).
                listing to
                    if (index < 0 || player.stallKept()) sale else Haggling.settle(state, player, index, listing, sale)
            }
            return ItemDay(settled, price, npcBrought, npcSold, itemId)
        }
    }

    /**
     * The whole stall market's day until [until], every good the village buys in [Tunables.villageDemand] order
     * (Design Review E5). Each good's reference price is the day's as without a budget ([sellItem]); then the
     * buyers shop wave by wave on the [householdBudget], each wave its share of it. In every time segment of a wave
     * they buy the staples ([Tunables.householdStaples]) first, then fish, then the rest, and a good whose buyers would spend
     * more than the money left buys fewer units, cheapest offers first. Money a segment leaves goes to the next
     * one in the same wave; the day's money left is not kept.
     */
    private fun market(state: GameState, until: Clock): List<ItemDay> {
        val t = state.tunables
        val multiplier = state.demandMultiplierPercent()
        val byItem = state.listings().groupBy { (_, listing) -> listing.itemId }
        val goods = t.villageDemand.keys.map { itemId ->
            val listings = byItem[itemId].orEmpty()
            // A good's own demand from the day's economy events (rice in a conflict, meat in a disease).
            val percent = multiplier * state.goodDemandPercent(itemId) / 100
            val day = state.date.day
            val price = sellItem(t, state.population, itemId, listings, Clock.DAY_END, percent, day = day).price
            Good(itemId, listings, t.dailyDemand(itemId, state.population) * percent / 100.0, price, t, day)
        }
        // Needs first: the staples, then fish (CTL-701), then the rest.
        val (needs, rest) = goods.partition { it.itemId in t.householdStaples }
        val (fish, others) = rest.partition { Catalog.item(it.itemId).category == ItemCategory.FISH }
        val shopping = needs + fish + others
        val budget = state.householdBudget().toDouble()
        val morningEnd = t.buyerWaves.first().end
        t.buyerWaves.forEach { wave ->
            if (wave.start < until) {
                goods.forEach { good ->
                    val waveDemand = good.demand * wave.sharePercent / 100.0
                    val onDisplay = good.sellers.filter { it.from <= wave.start }.sumOf { it.remaining }
                    val topUp = npcTopUp(waveDemand, onDisplay, good.npc.remaining, t.npcFloorPercent)
                    good.npc.remaining += topUp
                    good.npcBrought += topUp
                }
            }
            val length = (wave.end.minutes - wave.start.minutes).toDouble()
            val inner = goods.flatMap { good -> good.sellers.map { it.from } } + until
            val cuts = (listOf(wave.start, wave.end) + inner.filter { it > wave.start && it < wave.end })
                .distinct()
                .sorted()
                .filter { it <= until }
            var money = 0.0
            cuts.zipWithNext { from, to ->
                val share = wave.sharePercent / 100.0 * (to.minutes - from.minutes) / length
                money += budget * share
                shopping.forEach { good ->
                    money -= buy(good.demand * share, good.everyone.filter { it.from <= from }, money)
                }
            }
            if (wave.end == morningEnd) goods.forEach { it.leftAtMorningEnd = it.sellers.map { s -> s.remaining } }
        }
        val taxRate = state.ratePercent(Rate.SALES_TAX)
        val days = goods.map { it.day(t, morningEnd, taxRate) }
        return trimToBudget(t, days, state.householdBudget(), taxRate)
    }

    /**
     * Buyers go to sellers by weight; those who find a stall sold out try the others. When what they'd take costs
     * more than [money], they take fewer units, the cheapest offers first. Returns the pesos spent.
     */
    private fun buy(buyers: Double, present: List<Seller>, money: Double): Double {
        val taken = DoubleArray(present.size)
        val left = present.map { it.remaining }.toDoubleArray()
        var wanting = buyers
        var open = present.indices.filter { left[it] > EPSILON }
        while (wanting > EPSILON && open.isNotEmpty()) {
            val weights = open.map { left[it] * present[it].weight }
            val total = weights.sum()
            var unmet = 0.0
            open.forEachIndexed { i, index ->
                val wanted = wanting * weights[i] / total
                val take = minOf(wanted, left[index])
                left[index] -= take
                taken[index] += take
                unmet += wanted - take
            }
            wanting = unmet
            open = open.filter { left[it] > EPSILON }
        }
        var budget = money.coerceAtLeast(0.0)
        var spent = 0.0
        present.indices.sortedBy { present[it].unitPrice }.forEach { index ->
            val seller = present[index]
            val units = if (seller.unitPrice <= 0.0) taken[index] else minOf(taken[index], budget / seller.unitPrice)
            seller.remaining -= units
            seller.sold += units
            budget -= units * seller.unitPrice
            spent += units * seller.unitPrice
        }
        return spent
    }

    /**
     * Whole units round half up, so a day's pay can pass the budget by a few units' price: those units go unsold,
     * the dearest offers first, until what the buyers pay is within [budget].
     */
    private fun trimToBudget(t: Tunables, days: List<ItemDay>, budget: Long, taxRate: Int): List<ItemDay> {
        fun paid(of: List<ItemDay>) = of.sumOf { day ->
            day.sales.sumOf { it.second.income } + total(day.price * Tier.FAIR.priceFactor(t), day.npcSold)
        }
        var trimmed = days
        while (paid(trimmed) > budget) {
            // The dearest unit still sold: a listing's price per unit sold, or an NPC unit at Fair.
            data class Unit(val good: Int, val sale: Int?, val price: Double)
            val units = trimmed.flatMapIndexed { g, day ->
                day.sales.mapIndexedNotNull { s, (_, sale) ->
                    if (sale.sold > 0) Unit(g, s, sale.income.toDouble() / sale.sold) else null
                } + listOfNotNull(if (day.npcSold > 0) Unit(g, null, day.price * Tier.FAIR.priceFactor(t)) else null)
            }
            val dearest = units.maxByOrNull { it.price } ?: break
            trimmed = trimmed.mapIndexed { g, day ->
                if (g != dearest.good) return@mapIndexed day
                if (dearest.sale ==
                    null
                ) {
                    return@mapIndexed ItemDay(day.sales, day.price, day.npcBrought, day.npcSold - 1, day.itemId)
                }
                val sales = day.sales.mapIndexed { s, pair ->
                    if (s !=
                        dearest.sale
                    ) {
                        pair
                    } else {
                        pair.first to
                            pair.first.saleOf(t, pair.second, pair.second.sold - 1, day.price, taxRate)
                    }
                }
                ItemDay(sales, day.price, day.npcBrought, day.npcSold, day.itemId)
            }
        }
        return trimmed
    }

    /** [sale] with only [sold] units sold, its income and tax recomputed at the day's [price]. */
    private fun StallListing.saleOf(t: Tunables, sale: StallSale, sold: Long, price: Double, taxRate: Int): StallSale {
        val income = t.valueOf(splitOldest(batches, sold).second, price * tier.priceFactor(t))
        return sale.copy(sold = sold, income = income, tax = t.salesTax(income, taxRate))
    }

    /** One good in the day's [market]: its sellers (the players' listings and the NPC vendors) at fixed prices. */
    private class Good(
        val itemId: String,
        val listings: List<Pair<Player, StallListing>>,
        val demand: Double,
        val price: Double,
        t: Tunables,
        day: Int,
    ) {
        val sellers = listings.map { (player, listing) ->
            // The budget prices a listing at its best quality, so the buyers never pay more than they hold.
            val best = listing.batches.maxOfOrNull { t.qualityFactor(it.quality) } ?: 1.0
            Seller(
                listing.quantity.toDouble(),
                buyerWeight(
                    t,
                    listing.tier,
                    player.regulars,
                    player.role,
                    player.stallDisplay,
                    player.scandalBuyerPercent(t, day),
                ),
                listing.stockedAt,
                price * listing.tier.priceFactor(t) * best,
            )
        }
        val npc = Seller(
            0.0,
            buyerWeight(t, Tier.FAIR, regulars = 0, role = null),
            Clock.DAY_START,
            price * Tier.FAIR.priceFactor(t),
        )
        val everyone = sellers + npc
        var npcBrought = 0.0
        var leftAtMorningEnd: List<Double>? = null

        fun day(t: Tunables, morningEnd: Clock, taxRate: Int): ItemDay {
            val sales = listings.zip(sellers).mapIndexed { i, (pair, seller) ->
                val (player, listing) = pair
                val full = floor(seller.sold + 0.5).toLong().coerceAtMost(listing.quantity)
                // The stall keeper's buyers take a share of what the player's would have (CTL-980), rounded down.
                val sold = if (player.stallKept()) full * t.helpers.stallKeeperSalesPercent / 100 else full
                val outInMorning = listing.stockedAt < morningEnd && (leftAtMorningEnd?.get(i) ?: 1.0) < 0.5
                val sale = StallSale(player.id, itemId, listing.tier, listing.quantity, 0, 0, 0, outInMorning)
                listing to listing.saleOf(t, sale, sold, price, taxRate)
            }
            return ItemDay(sales, price, npcBrought, floor(npc.sold + 0.5).toLong(), itemId)
        }
    }

    private fun sellItem(
        t: Tunables,
        population: Int,
        itemId: String,
        listings: List<Pair<Player, StallListing>>,
        until: Clock,
        multiplierPercent: Int,
        taxRate: Int = 100,
        day: Int = 0,
    ): ItemDay {
        // D: the day's demand × the day's multiplier (a storm keeps buyers home). NPC supply and price use it too.
        val demand = t.dailyDemand(itemId, population) * multiplierPercent / 100.0
        val sellers = listings.map { (player, listing) ->
            Seller(
                listing.quantity.toDouble(),
                buyerWeight(
                    t,
                    listing.tier,
                    player.regulars,
                    player.role,
                    player.stallDisplay,
                    player.scandalBuyerPercent(t, day),
                ),
                listing.stockedAt,
            )
        }
        val npc = Seller(0.0, buyerWeight(t, Tier.FAIR, regulars = 0, role = null), Clock.DAY_START)
        val everyone = sellers + npc
        val morningEnd = t.buyerWaves.first().end
        var leftAtMorningEnd: List<Double>? = null
        var npcBrought = 0.0
        t.buyerWaves.forEach { wave ->
            if (wave.start < until) {
                val waveDemand = demand * wave.sharePercent / 100.0
                val onDisplay = sellers.filter { it.from <= wave.start }.sumOf { it.remaining }
                val topUp = npcTopUp(waveDemand, onDisplay, npc.remaining, t.npcFloorPercent)
                npc.remaining += topUp
                npcBrought += topUp
            }
            sellWave(wave, demand, everyone, until)
            if (wave.end == morningEnd) leftAtMorningEnd = sellers.map { it.remaining }
        }

        val listed = listings.sumOf { it.second.quantity }
        val price = Pricing.retail(Catalog.item(itemId).basePrice, demand, npcBrought, listed.toDouble()) *
            t.stallPricePercent / 100.0
        val sales = listings.zip(sellers).mapIndexed { i, (pair, seller) ->
            val (player, listing) = pair
            val sold = floor(seller.sold + 0.5).toLong().coerceAtMost(listing.quantity)
            // The units sold leave oldest first; silver and gold ones sell for more (CTL-310).
            val income = t.valueOf(splitOldest(listing.batches, sold).second, price * listing.tier.priceFactor(t))
            val tax = t.salesTax(income, taxRate)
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
    internal fun buyerWeight(
        t: Tunables,
        tier: Tier,
        regulars: Int,
        role: Role?,
        display: Boolean = false,
        scandalPercent: Int = 100,
    ): Double {
        val base =
            DetMath.pow(tier.priceFactor(t), -t.priceWeightExponent) *
                (1 + regulars.toDouble() / t.regularsWeightDivisor)
        val vendor = if (role == Role.VENDOR) base * (100 + t.vendorBuyerBonusPercent) / 100 else base
        val shown = if (display) vendor * t.stallDisplayWeightPercent / 100 else vendor
        // After a scandal's hearing fewer villagers stop at the player's stall (CTL-958), after the display weight.
        return if (scandalPercent == 100) shown else shown * scandalPercent / 100
    }

    private fun BuyerWave.fractionFrom(stockedAt: Clock): Double {
        val from = maxOf(start.minutes, stockedAt.minutes)
        return ((end.minutes - from).coerceAtLeast(0)).toDouble() / (end.minutes - start.minutes)
    }

    /** One seller in the day's split; mutable only inside [sellItem]. */
    private class Seller(
        var remaining: Double,
        val weight: Double,
        val from: Clock,
        /** What the buyers pay for one unit (the budget's price; 0 where no budget applies). */
        val unitPrice: Double = 0.0,
    ) {
        var sold: Double = 0.0
    }

    private const val EPSILON = 1e-9
}

/**
 * How many units of [itemId] a player who sold [soldYesterday] of it yesterday may show today (Design Review B2):
 * min(max(1.5 × sold yesterday rounded half up, the allowance), the stall cap), per good.
 */
fun Tunables.displayLimit(itemId: String, soldYesterday: Long): Long {
    val allowance = displayAllowanceByGood[itemId] ?: displayAllowance
    val cap = stallCapByGood[itemId] ?: stallCap
    return maxOf((soldYesterday * effectiveListingPercent + 50) / 100, allowance).coerceAtMost(cap)
}

/** What player [playerId] may still put on display of [itemId] today: the limit less what they already showed. */
fun GameState.displayRoom(playerId: String, itemId: String): Long {
    val player = player(playerId)
    val limit = tunables.displayLimit(itemId, player.soldYesterday[itemId] ?: 0)
    return (limit - (player.shownToday[itemId] ?: 0)).coerceAtLeast(0)
}

/**
 * The day's demand multiplier in percent: every multiplier of the day multiplied together, capped at
 * [Tunables.maxDemandMultiplierPercent]: a payday's ([CalendarTunables.paydayDemandPercent], CTL-821), a storm's
 * ([Tunables.stormBuyerPercent]), a festival boom's ([festivalPercent]) and a fine ring's wedding day's
 * ([RelationshipTunables.fineWeddingDemandPercent], [fineWeddingToday], CTL-902) and the fiesta budget's
 * ([fiestaDemandPercent], CTL-947).
 */
fun GameState.demandMultiplierPercent(): Int = tunables.combinedMultiplierPercent(
    listOfNotNull(
        tunables.calendar.paydayDemandPercent.takeIf { Calendar.isPayday(date) },
        if (stormToday?.strength == StormStrength.STORM) tunables.stormBuyerPercent else null,
        festivalPercent(),
        tunables.relationships.fineWeddingDemandPercent.takeIf { fineWeddingToday() },
        fiestaDemandPercent(),
        legacyDemandPercent(),
        fairDemandPercent(),
    ),
)

/**
 * What the village's households spend at the stalls today (Design Review E5): residents ×
 * [Tunables.householdSpendPerResident] × the wage index × the day's demand multiplier ([demandMultiplierPercent]:
 * fewer buyers on a storm day, more on a festival boom) × the events' own ([eventBudgetPercent]: a conflict
 * overseas), rounded half up. Computed fresh each day.
 */
fun GameState.householdBudget(): Long {
    val pesos = population.toLong() * tunables.householdSpendPerResident * wageIndexPermille * demandMultiplierPercent()
    val divisor = GameState.WAGE_INDEX_BASE * 100L * 100L
    return (pesos * eventBudgetPercent() + divisor / 2) / divisor
}

/** [percents] multiplied together (100 = 1.0×), capped at [Tunables.maxDemandMultiplierPercent]. */
fun Tunables.combinedMultiplierPercent(percents: List<Int>): Int = percents.fold(100L) { acc, percent ->
    acc * percent / 100
}.coerceAtMost(maxDemandMultiplierPercent.toLong()).toInt()

/**
 * Puts [quantity] units of [itemId] from the inventory on the stall at [tier], as far as the day's display room
 * allows ([displayRoom]): the units shown leave the inventory, the rest stay there (and age as usual). The listing
 * is on display once setup is done; its size is fixed for the day.
 */
internal fun GameState.stockStall(actor: String, itemId: String, quantity: Long, tier: Tier): Outcome {
    val player = player(actor)
    val stall = player.stall ?: return reject(Rejection.NoStall)
    if (player.stallSuspended(tunables)) return reject(Rejection.StallSuspended(player.debt))
    if (marketClosedByStorm) return reject(Rejection.MarketClosed)
    if (itemId !in tunables.villageDemand) return reject(Rejection.NotTraded(itemId))
    if (salesBlocked(actor, itemId)) return reject(Rejection.SalesBlocked(itemId))
    if (quantity < 1) return reject(Rejection.InvalidQuantity(quantity))
    val held = player.inventory.count(itemId)
    if (held < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = held))
    val room = displayRoom(actor, itemId)
    if (room == 0L) {
        val limit = tunables.displayLimit(itemId, player.soldYesterday[itemId] ?: 0)
        return reject(Rejection.DisplayFull(itemId, limit))
    }
    val shown = minOf(quantity, room)
    return spend(tunables.stallSetupCost, actor) { after ->
        val (left, taken) = after.inventory.take(itemId, shown)
        val listing = StallListing(itemId, taken, tier, stockedAt = after.clock)
        after.copy(
            inventory = left,
            stall = stall.copy(listings = stall.listings + listing),
            shownToday = after.shownToday + (itemId to (after.shownToday[itemId] ?: 0) + shown),
            lastListed = after.listedToday(date.day, itemId, tier),
        ).gainXp(tunables, XpAction.STOCK_STALL)
    }
}

/** [Player.lastListed] with [itemId] at [tier] listed on [day] (CTL-980): a new day starts the list again. */
private fun Player.listedToday(day: Int, itemId: String, tier: Tier): LastListed {
    val tiers = lastListed?.takeIf { it.day == day }?.tiers.orEmpty()
    return LastListed(day, tiers + (itemId to tier))
}

/**
 * [Action.GiveUpStall] (CTL-412): the lease ends now, so the night charges no stall rent; what is listed comes back to
 * the inventory, still aging. What was shown today still counts against the day's display room.
 */
internal fun GameState.giveUpStall(actor: String): Outcome {
    val stall = player(actor).stall ?: return reject(Rejection.NoStall)
    return spend(tunables.errandCost, actor) { after ->
        val inventory = stall.listings.fold(after.inventory) { inventory, listing ->
            inventory.addAll(listing.itemId, listing.batches)
        }
        // Today's haggles name listings of the stall given up: they go with it.
        after.copy(inventory = inventory, stall = null, haggle = null, haggleDeals = emptyList())
    }
}

/** [Action.TakeStall] (CTL-412): an empty stall, its rent charged from tonight like any lease. */
internal fun GameState.takeStall(actor: String): Outcome {
    if (player(actor).stall != null) return reject(Rejection.HasStall)
    return spend(tunables.errandCost, actor) { it.copy(stall = Stall()) }
}
