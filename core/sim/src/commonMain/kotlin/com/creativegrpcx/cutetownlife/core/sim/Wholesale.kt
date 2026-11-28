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

    /** The normal stock R of [itemId]: 1.2 days of village demand, in whole units. */
    fun normalStock(tunables: Tunables, itemId: String): Long =
        (tunables.villageDemand.getValue(itemId) * tunables.normalStockPercent + 50) / 100

    /** Every good at its normal stock: how the market opens on day 1. */
    fun openingStock(tunables: Tunables): Map<String, Long> =
        goods(tunables).associateWith { normalStock(tunables, it) }

    /** Whether a trade can start at [clock]. */
    fun isOpen(tunables: Tunables, clock: Clock): Boolean = clock < tunables.wholesaleCloses

    /** What a player pays per unit of [itemId] when the market holds [stock], at [clock]. */
    fun buyPrice(tunables: Tunables, itemId: String, stock: Long, clock: Clock): Double {
        val normal = normalStock(tunables, itemId).toDouble()
        val price = Pricing.wholesaleBuy(base(itemId), demand = normal, stock.toDouble())
        val late = clock >= tunables.wholesaleLateFrom
        return if (late) price * (100 + tunables.lateBuySurchargePercent) / 100 else price
    }

    /** What a player gets per unit of [itemId] when the market holds [stock]. */
    fun sellPrice(tunables: Tunables, itemId: String, stock: Long): Double =
        Pricing.wholesaleSell(base(itemId), demand = normalStock(tunables, itemId).toDouble(), stock.toDouble())

    /**
     * A night's restock: [stock] moves [Tunables.stockDriftPercent] of the way back to R, in whole units. Below R the
     * NPC farms top it up, and what players sold into the market today ([soldToday]) makes that top-up as much
     * smaller (never below 0); above R it drifts down as before.
     */
    fun drifted(tunables: Tunables, itemId: String, stock: Long, soldToday: Long = 0): Long {
        val gap = normalStock(tunables, itemId) - stock
        val step = (abs(gap) * tunables.stockDriftPercent + 50) / 100
        return if (gap >= 0) stock + (step - soldToday).coerceAtLeast(0) else stock - step
    }

    /**
     * What [quantity] units of [itemId] cost when the market holds [stock], at [clock]: the midpoint price, less
     * [discountPercent] (haggling, from Business 2).
     */
    fun buyTotal(
        tunables: Tunables,
        itemId: String,
        stock: Long,
        quantity: Long,
        clock: Clock,
        discountPercent: Int = 0,
    ): Long {
        val midpoint =
            (buyPrice(tunables, itemId, stock, clock) + buyPrice(tunables, itemId, stock - quantity, clock)) / 2
        return total(midpoint * (100 - discountPercent) / 100, quantity)
    }

    /** What selling [quantity] units of [itemId] pays when the market holds [stock]: the midpoint price. */
    fun sellTotal(tunables: Tunables, itemId: String, stock: Long, quantity: Long): Long {
        val midpoint = (sellPrice(tunables, itemId, stock) + sellPrice(tunables, itemId, stock + quantity)) / 2
        return total(midpoint, quantity)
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
    val haggle = if (player.level(Skill.BUSINESS) >= tunables.haggleBusinessLevel) tunables.haggleDiscountPercent else 0
    val cost = Wholesale.buyTotal(tunables, itemId, stock, quantity, player.clock, haggle)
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
    val held = player.inventory.count(itemId)
    if (held < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = held))
    val stock = wholesaleStock.getValue(itemId)
    val income = Wholesale.sellTotal(tunables, itemId, stock, quantity)
    val sold = wholesaleSoldToday + (itemId to (wholesaleSoldToday[itemId] ?: 0) + quantity)
    return copy(wholesaleStock = wholesaleStock + (itemId to stock + quantity), wholesaleSoldToday = sold)
        .spend(tunables.wholesaleTradeCost, actor) {
            it.copy(inventory = it.inventory.take(itemId, quantity).first).earn(income)
                .flow(MoneyFlow.WHOLESALE_SELL, income)
                .gainXp(tunables, XpAction.WHOLESALE_TRADE)
        }
        .unlessRejected(this)
}

/** The market stock moves before [spend] runs, so a refused trade must hand back the state from [before]. */
private fun Outcome.unlessRejected(before: GameState): Outcome = rejection?.let { Outcome(before, it) } ?: this

private fun checkTrade(t: Tunables, itemId: String, quantity: Long, clock: Clock, closedByStorm: Boolean): Rejection? =
    when {
        itemId !in Wholesale.goods(t) -> Rejection.NotTraded(itemId)
        quantity < 1 -> Rejection.InvalidQuantity(quantity)
        closedByStorm || !Wholesale.isOpen(t, clock) -> Rejection.MarketClosed
        else -> null
    }
