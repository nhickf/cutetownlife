package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.pantryGoods
import com.creativegrpcx.cutetownlife.core.sim.pantryPrice
import com.creativegrpcx.cutetownlife.core.sim.pantryRefusal
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * One pantry good on the cooperative's Bait · Treats · Pantry tab (CTL-925): its [name] and atlas [icon], the [price]
 * a unit after inflation ("₱30 a can", "₱20 a kg"), what the bag [has], its own stepper ([quantity] up to
 * [maxQuantity], what the cash covers, at least 1), the [total] and the [button] ("Buy · ₱60"), Disabled with [why]
 * (the engine's [pantryRefusal]) when it can't be bought now.
 */
data class PantryRow(
    val itemId: String,
    val name: String,
    val icon: String?,
    val price: String,
    val has: String,
    val quantity: Long,
    val maxQuantity: Long,
    val total: String,
    val button: String,
    val why: String?,
) {
    /** **Buy** goes through. */
    val canBuy: Boolean get() = why == null
}

/** The atlas pictures of the pantry goods (our art v30, CTL-925); null for a good without one. */
internal fun pantrySprite(itemId: String): String? = when (itemId) {
    ItemIds.COCONUT_MILK -> "Item/Coconut milk"
    ItemIds.SUGAR -> "Item/Sugar"
    else -> null
}

/** A row per pantry good, in catalog order, with the stepper each was left at in [quantities] (missing: 1). */
internal fun GameState.pantryRows(player: Player, quantities: Map<String, Long>): List<PantryRow> =
    pantryGoods.map { item ->
        val price = pantryPrice(item.id)
        val amount = (quantities[item.id] ?: 1).coerceAtLeast(1)
        val kg = item.unit == ItemUnit.KG
        val total = price * amount
        PantryRow(
            itemId = item.id,
            name = itemName(item.id),
            icon = pantrySprite(item.id),
            price = "${pesos(price)} ${if (kg) "a kg" else "a can"}",
            has = "Have ${player.inventory.count(item.id)}${if (kg) " kg" else ""}",
            quantity = amount,
            maxQuantity = (if (price > 0) player.cash / price else 0).coerceAtLeast(1),
            total = pesos(total),
            button = "Buy · ${pesos(total)}",
            why = pantryRefusal(player, item.id, amount)?.let { it.pantryReason() ?: it.message() },
        )
    }

/** The pantry's own words for a refusal; null leaves it to [Rejection.message]. */
internal fun Rejection.pantryReason(): String? = when (this) {
    is Rejection.NotOnMenu -> "The cooperative doesn't sell that."
    else -> null
}

/** What a pantry buy says: "Bought 2 coconut milk for ₱60.", "Bought 3 kg sugar for ₱60.". */
internal fun pantryBoughtToast(itemId: String, amount: Long, paid: Long): String {
    val kg = Catalog.item(itemId).unit == ItemUnit.KG
    return "Bought $amount ${if (kg) "kg " else ""}${itemName(itemId).lowercase()} for ${pesos(paid)}."
}
