package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog

/**
 * The cooperative's pantry (CTL-924, DECISIONS 2026-12-09): the catalog's [ItemCategory.PANTRY] goods (coconut milk,
 * sugar), in catalog order. They cook into the sweet rice cake; never traded (not in the village demand), but they can
 * be stored and given.
 */
val pantryGoods: List<Item> get() = Catalog.all.filter { it.category == ItemCategory.PANTRY }

/** True when [itemId] is a pantry good the cooperative sells. */
fun isPantry(itemId: String): Boolean = pantryGoods.any { it.id == itemId }

/** One unit of the pantry good [itemId] at the cooperative today: its catalog price after inflation. */
fun GameState.pantryPrice(itemId: String): Long = inflated(Catalog.item(itemId).basePrice.toLong())

/**
 * Why [Action.BuyPantry] of [amount] [itemId] would be refused for [player] now, or null when it goes through (the
 * clock is [spend]'s: [Rejection.TooLate]). In order: [Rejection.NotOnMenu], [Rejection.InvalidQuantity],
 * [Rejection.CooperativeClosed], [Rejection.NotEnoughCash].
 */
fun GameState.pantryRefusal(player: Player, itemId: String, amount: Long): Rejection? = when {
    !isPantry(itemId) -> Rejection.NotOnMenu(itemId)

    amount < 1 -> Rejection.InvalidQuantity(amount)

    !tunables.cooperativeOpen(player.clock) -> Rejection.CooperativeClosed

    player.cash < pantryPrice(itemId) * amount ->
        Rejection.NotEnoughCash(needed = pantryPrice(itemId) * amount, available = player.cash)

    else -> null
}

/**
 * [Action.BuyPantry]: [amount] of the pantry good [itemId] at the cooperative, as pet treats and bait are bought: an
 * errand ([Tunables.errandCost]), the price after inflation, [MoneyFlow.PANTRY] (a sink); fresh today into the bag.
 */
internal fun GameState.buyPantry(actor: String, itemId: String, amount: Long): Outcome {
    pantryRefusal(player(actor), itemId, amount)?.let { return reject(it) }
    val price = pantryPrice(itemId) * amount
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, inventory = it.inventory.add(itemId, amount, date))
            .flow(MoneyFlow.PANTRY, -price)
    }
}
