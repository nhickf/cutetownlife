package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.math.abs
import kotlin.math.floor

/**
 * The wholesale market: one stock level per good, priced by [Pricing.wholesale] against the normal stock R.
 * Quotes are pesos per unit. A lot is priced at the midpoint of the quotes before and after the trade, so dumping
 * still moves the price; money moves as that price times the quantity, rounded half up once.
 */
object Wholesale {
    /** The goods the market trades (the village demand table). */
    fun goods(tunables: Tunables): Set<String> = tunables.villageDemand.keys

    /** The normal stock R of [itemId] for a village of [population]: 1.2 days of its demand, in whole units. */
    fun normalStock(tunables: Tunables, population: Int, itemId: String): Long =
        (tunables.dailyDemand(itemId, population) * tunables.normalStockPercent + 50) / 100

    /** Every good at its normal stock: how the market opens on day 1. */
    fun openingStock(tunables: Tunables, population: Int): Map<String, Long> =
        goods(tunables).associateWith { normalStock(tunables, population, it) }

    /** Whether a trade can start at [clock]. */
    fun isOpen(tunables: Tunables, clock: Clock): Boolean = clock < tunables.wholesaleCloses

    /**
     * What a player pays per unit of [itemId] when the market holds [stock], at [clock], the buyer's own hour: the
     * quote ([Tunables.wholesaleBuySurchargePercent] above the middle price), +5% from 06:00 and +10% from 08:00
     * ([buySurchargePercent]), × the day's [factor] from economy events ([GameState.wholesaleBuyFactor]).
     */
    fun buyPrice(
        tunables: Tunables,
        population: Int,
        itemId: String,
        stock: Long,
        clock: Clock,
        factor: Double = 1.0,
    ): Double {
        val normal = normalStock(tunables, population, itemId).toDouble()
        val price = Pricing.wholesaleBuy(
            base(itemId),
            demand = normal,
            stock.toDouble(),
            tunables.wholesaleBuySurchargePercent,
        )
        return price * (100 + buySurchargePercent(tunables, clock)) / 100 * factor
    }

    /** The surcharge on a wholesale buy at the buyer's own [clock], in percent (Design Review B4). */
    fun buySurchargePercent(tunables: Tunables, clock: Clock): Int = when {
        clock >= tunables.wholesaleLateFrom -> tunables.lateBuySurchargePercent
        clock >= tunables.wholesaleEarlyFrom -> tunables.earlyBuySurchargePercent
        else -> 0
    }

    /**
     * What a player gets per unit of [itemId] when the market holds [stock]: [Tunables.wholesaleSellDiscountPercent]
     * below the middle price, × the day's [factor] from economy events ([GameState.wholesaleSellFactor]: demand only,
     * fuel leaves it unchanged).
     */
    fun sellPrice(tunables: Tunables, population: Int, itemId: String, stock: Long, factor: Double = 1.0): Double {
        val normal = normalStock(tunables, population, itemId).toDouble()
        return Pricing.wholesaleSell(
            base(itemId),
            demand = normal,
            stock.toDouble(),
            tunables.wholesaleSellDiscountPercent,
        ) * factor
    }

    /**
     * A night's restock: [stock] moves [Tunables.stockDriftPercent] of the way back to R, in whole units. Below R the
     * NPC farms top it up, and what players sold into the market today ([soldToday]) makes that top-up as much
     * smaller (never below 0); above R it drifts down as before. A bumper harvest drifts it toward [normalPercent]
     * of R instead.
     */
    fun drifted(
        tunables: Tunables,
        population: Int,
        itemId: String,
        stock: Long,
        soldToday: Long = 0,
        normalPercent: Int = 100,
    ): Long {
        val gap = (normalStock(tunables, population, itemId) * normalPercent + 50) / 100 - stock
        val step = (abs(gap) * tunables.stockDriftPercent + 50) / 100
        return if (gap >= 0) stock + (step - soldToday).coerceAtLeast(0) else stock - step
    }

    /**
     * What [quantity] units of [itemId] cost when the market holds [stock], at [clock]: the midpoint price, less
     * [discountPercent] (haggling, from Business 2), × the day's event [factor].
     */
    fun buyTotal(
        tunables: Tunables,
        population: Int,
        itemId: String,
        stock: Long,
        quantity: Long,
        clock: Clock,
        discountPercent: Int = 0,
        factor: Double = 1.0,
    ): Long {
        val before = buyPrice(tunables, population, itemId, stock, clock, factor)
        val after = buyPrice(tunables, population, itemId, stock - quantity, clock, factor)
        return total((before + after) / 2 * (100 - discountPercent) / 100, quantity)
    }

    /** What selling [quantity] units of [itemId] pays when the market holds [stock]: the midpoint price. */
    fun sellTotal(
        tunables: Tunables,
        population: Int,
        itemId: String,
        stock: Long,
        quantity: Long,
        factor: Double = 1.0,
    ): Long {
        val before = sellPrice(tunables, population, itemId, stock, factor)
        val after = sellPrice(tunables, population, itemId, stock + quantity, factor)
        return total((before + after) / 2, quantity)
    }

    /**
     * What selling [batches] of [itemId] pays when the market holds [stock]: the lot's midpoint price, silver and gold
     * units at their quality's factor (CTL-310), × the day's event [factor].
     */
    fun sellTotal(
        tunables: Tunables,
        population: Int,
        itemId: String,
        stock: Long,
        batches: List<Batch>,
        factor: Double = 1.0,
    ): Long {
        val quantity = batches.sumOf { it.quantity }
        val before = sellPrice(tunables, population, itemId, stock, factor)
        val after = sellPrice(tunables, population, itemId, stock + quantity, factor)
        return tunables.valueOf(batches, (before + after) / 2)
    }

    private fun base(itemId: String): Int = Catalog.item(itemId).basePrice
}

/** Pesos for [quantity] units at [unitPrice], rounded half up to a whole peso. */
internal fun total(unitPrice: Double, quantity: Long): Long = floor(unitPrice * quantity + 0.5).toLong()

internal fun GameState.buyWholesale(actor: String, itemId: String, quantity: Long): Outcome {
    val player = player(actor)
    checkTrade(tunables, itemId, quantity, player.clock, marketClosedByStorm)?.let { return reject(it) }
    val stock = wholesaleStock.getValue(itemId)
    if (stock < quantity) return reject(Rejection.NotEnoughStock(itemId, available = stock))
    val cost = wholesaleBuyTotal(actor, itemId, quantity)
    if (player.cash < cost) return reject(Rejection.NotEnoughCash(needed = cost, available = player.cash))
    return copy(wholesaleStock = wholesaleStock + (itemId to stock - quantity))
        .spend(tunables.wholesaleTradeCost, actor) {
            it.copy(cash = it.cash - cost, inventory = it.inventory.add(itemId, quantity, on = date))
                .flow(MoneyFlow.WHOLESALE_BUY, -cost)
                .gainXp(tunables, XpAction.WHOLESALE_TRADE)
        }
        .unlessRejected(this)
}

internal fun GameState.sellWholesale(actor: String, itemId: String, quantity: Long): Outcome {
    val player = player(actor)
    checkTrade(tunables, itemId, quantity, player.clock, marketClosedByStorm)?.let { return reject(it) }
    if (salesBlocked(actor, itemId)) return reject(Rejection.SalesBlocked(itemId))
    val held = player.inventory.count(itemId)
    if (held < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = held))
    val stock = wholesaleStock.getValue(itemId)
    val income = Wholesale.sellTotal(
        tunables,
        population,
        itemId,
        stock,
        player.inventory.take(itemId, quantity).second,
        wholesaleSellFactor(itemId),
    )
    val sold = wholesaleSoldToday + (itemId to (wholesaleSoldToday[itemId] ?: 0) + quantity)
    return copy(wholesaleStock = wholesaleStock + (itemId to stock + quantity), wholesaleSoldToday = sold)
        .spend(tunables.wholesaleTradeCost, actor) {
            it.copy(inventory = it.inventory.take(itemId, quantity).first).earn(income)
                .flow(MoneyFlow.WHOLESALE_SELL, income)
                .gainXp(tunables, XpAction.WHOLESALE_TRADE)
        }
        .unlessRejected(this)
}

/**
 * What [quantity] units of [itemId] cost player [playerId] at the wholesale market now: the market's stock, the
 * player's own hour and haggling, and the day's economy events ([wholesaleBuyFactor]). For the engine and the brains.
 */
fun GameState.wholesaleBuyTotal(playerId: String, itemId: String, quantity: Long): Long {
    val player = player(playerId)
    val haggle = if (player.level(Skill.BUSINESS) >= tunables.haggleBusinessLevel) tunables.haggleDiscountPercent else 0
    val stock = wholesaleStock.getValue(itemId)
    return Wholesale.buyTotal(
        tunables,
        population,
        itemId,
        stock,
        quantity,
        player.clock,
        haggle,
        wholesaleBuyFactor(itemId),
    )
}

/**
 * The market stock (or the board) moves before [spend] runs, so a refused trade must hand back the state from
 * [before].
 */
internal fun Outcome.unlessRejected(before: GameState): Outcome = rejection?.let { Outcome(before, it) } ?: this

private fun checkTrade(t: Tunables, itemId: String, quantity: Long, clock: Clock, closedByStorm: Boolean): Rejection? =
    when {
        itemId !in Wholesale.goods(t) -> Rejection.NotTraded(itemId)
        quantity < 1 -> Rejection.InvalidQuantity(quantity)
        closedByStorm || !Wholesale.isOpen(t, clock) -> Rejection.MarketClosed
        else -> null
    }
