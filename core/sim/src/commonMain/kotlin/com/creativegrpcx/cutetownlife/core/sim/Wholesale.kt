package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.math.abs
import kotlin.math.floor

/**
 * The wholesale market: one stock level per good, priced by [Pricing.wholesale] against the normal stock R.
 * Quotes are pesos per unit; money moves as the quote times the quantity, rounded half up once.
 */
object Wholesale {
    /** The goods the market trades (the village demand table). */
    val goods: Set<String> get() = Balance.VILLAGE_DEMAND.keys

    /** The normal stock R of [itemId]: 1.2 days of village demand, in whole units. */
    fun normalStock(itemId: String): Long =
        (Balance.VILLAGE_DEMAND.getValue(itemId) * Balance.NORMAL_STOCK_PERCENT + 50) / 100

    /** Every good at its normal stock: how the market opens on day 1. */
    fun openingStock(): Map<String, Long> = goods.associateWith(::normalStock)

    /** Whether a trade can start at [clock]. */
    fun isOpen(clock: Clock): Boolean = clock < Balance.WHOLESALE_CLOSES

    /** What a player pays per unit of [itemId] when the market holds [stock], at [clock]. */
    fun buyPrice(itemId: String, stock: Long, clock: Clock): Double {
        val price = Pricing.wholesaleBuy(base(itemId), demand = normalStock(itemId).toDouble(), stock.toDouble())
        val late = clock >= Balance.WHOLESALE_LATE_FROM
        return if (late) price * (100 + Balance.LATE_BUY_SURCHARGE_PERCENT) / 100 else price
    }

    /** What a player gets per unit of [itemId] when the market holds [stock]. */
    fun sellPrice(itemId: String, stock: Long): Double =
        Pricing.wholesaleSell(base(itemId), demand = normalStock(itemId).toDouble(), stock.toDouble())

    /** A night's drift: [stock] moves [Balance.STOCK_DRIFT_PERCENT] of the way back to R, in whole units. */
    fun drifted(itemId: String, stock: Long): Long {
        val gap = normalStock(itemId) - stock
        val step = (abs(gap) * Balance.STOCK_DRIFT_PERCENT + 50) / 100
        return stock + if (gap >= 0) step else -step
    }

    private fun base(itemId: String): Int = Catalog.item(itemId).basePrice
}

/** Pesos for [quantity] units at [unitPrice], rounded half up to a whole peso. */
internal fun total(unitPrice: Double, quantity: Long): Long = floor(unitPrice * quantity + 0.5).toLong()

internal fun GameState.buyWholesale(itemId: String, quantity: Long): Outcome {
    val player = players.first()
    checkTrade(itemId, quantity, player.clock)?.let { return reject(it) }
    val stock = wholesaleStock.getValue(itemId)
    if (stock < quantity) return reject(Rejection.NotEnoughStock(itemId, available = stock))
    val cost = total(Wholesale.buyPrice(itemId, stock, player.clock), quantity)
    if (player.cash < cost) return reject(Rejection.NotEnoughCash(needed = cost, available = player.cash))
    return copy(wholesaleStock = wholesaleStock + (itemId to stock - quantity))
        .spend(Balance.WHOLESALE_TRADE) { it.copy(cash = it.cash - cost).holding(itemId, quantity) }
        .unlessRejected(this)
}

internal fun GameState.sellWholesale(itemId: String, quantity: Long): Outcome {
    val player = players.first()
    checkTrade(itemId, quantity, player.clock)?.let { return reject(it) }
    val held = player.inventory[itemId] ?: 0L
    if (held < quantity) return reject(Rejection.NotEnoughGoods(itemId, available = held))
    val stock = wholesaleStock.getValue(itemId)
    val income = total(Wholesale.sellPrice(itemId, stock), quantity)
    return copy(wholesaleStock = wholesaleStock + (itemId to stock + quantity))
        .spend(Balance.WHOLESALE_TRADE) { it.copy(cash = it.cash + income).holding(itemId, -quantity) }
        .unlessRejected(this)
}

/** The market stock moves before [spend] runs, so a refused trade must hand back the state from [before]. */
private fun Outcome.unlessRejected(before: GameState): Outcome = rejection?.let { Outcome(before, it) } ?: this

private fun checkTrade(itemId: String, quantity: Long, clock: Clock): Rejection? = when {
    itemId !in Wholesale.goods -> Rejection.NotTraded(itemId)
    quantity < 1 -> Rejection.InvalidQuantity(quantity)
    !Wholesale.isOpen(clock) -> Rejection.MarketClosed
    else -> null
}

/** The player with [delta] more units of [itemId]; an item at 0 leaves the inventory. */
internal fun Player.holding(itemId: String, delta: Long): Player {
    val next = (inventory[itemId] ?: 0L) + delta
    return copy(inventory = if (next == 0L) inventory - itemId else inventory + (itemId to next))
}
