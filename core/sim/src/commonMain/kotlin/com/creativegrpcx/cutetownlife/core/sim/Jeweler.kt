package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds

/**
 * The traveling jeweler's goods (CTL-928, D-904, D-1104; DECISIONS 2026-12-09), in menu order: the friendship
 * bracelet, the simple and fine rings, the wedding bands, a gold bar and a ruby.
 */
val JEWELER_GOODS: List<String> = listOf(
    ItemIds.FRIENDSHIP_BRACELET,
    ItemIds.SIMPLE_RING,
    ItemIds.FINE_RING,
    ItemIds.WEDDING_BANDS,
    ItemIds.GOLD_BAR,
    ItemIds.RUBY,
)

/**
 * True when the traveling jeweler stands on the plaza today (CTL-928): the food carts' rule ([foodCartsToday]), in
 * their hours ([FestivalFoodTunables.opens] to [FestivalFoodTunables.closes]).
 */
fun GameState.jewelerStockToday(): Boolean = foodCartsToday()

/**
 * One [itemId] from the jeweler today: [FestivalStallTunables.jewelerPercent] of its catalog price (rounded half up),
 * after inflation. Never cheaper than Ramon's.
 */
fun GameState.jewelerPrice(itemId: String): Long {
    val base = Catalog.item(itemId).basePrice.toLong()
    return inflated((base * tunables.festivalStalls.jewelerPercent + 50) / 100)
}

/**
 * Today's jeweler menu (CTL-928): item id -> [jewelerPrice], in [JEWELER_GOODS]' order. Empty when the jeweler isn't
 * here today ([jewelerStockToday]).
 */
fun GameState.jewelerMenu(): Map<String, Long> =
    if (!jewelerStockToday()) emptyMap() else JEWELER_GOODS.associateWith { jewelerPrice(it) }

/**
 * Why [Action.BuyFromJeweler] of [amount] [itemId] would be refused for [player] now, or null when it goes through
 * (the clock is [spend]'s: [Rejection.TooLate]). In order: [Rejection.NoFestivalToday], [Rejection.JewelerClosed]
 * (a visit outside the food carts' hours, [cartOpen]), [Rejection.NotOnMenu], [Rejection.InvalidQuantity],
 * [Rejection.NotEnoughCash].
 */
fun GameState.jewelerRefusal(player: Player, itemId: String, amount: Long): Rejection? {
    val food = tunables.festivalFood
    return when {
        !jewelerStockToday() -> Rejection.NoFestivalToday

        !tunables.cartOpen(player.clock) -> Rejection.JewelerClosed(food.opens, food.closes)

        itemId !in JEWELER_GOODS -> Rejection.NotOnMenu(itemId)

        amount < 1 -> Rejection.InvalidQuantity(amount)

        player.cash < jewelerPrice(itemId) * amount ->
            Rejection.NotEnoughCash(needed = jewelerPrice(itemId) * amount, available = player.cash)

        else -> null
    }
}

/**
 * [Action.BuyFromJeweler]: [amount] of [itemId] from the traveling jeweler at [jewelerPrice], an errand
 * ([Tunables.errandCost]), [MoneyFlow.JEWELRY] (the sink Ramon's sales use); into the bag. Rings and bands bought here
 * work as Ramon's (asking out, proposing, the wedding).
 */
internal fun GameState.buyFromJeweler(actor: String, itemId: String, amount: Long): Outcome {
    jewelerRefusal(player(actor), itemId, amount)?.let { return reject(it) }
    val price = jewelerPrice(itemId) * amount
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, inventory = it.inventory.add(itemId, amount, date))
            .flow(MoneyFlow.JEWELRY, -price)
    }
}
