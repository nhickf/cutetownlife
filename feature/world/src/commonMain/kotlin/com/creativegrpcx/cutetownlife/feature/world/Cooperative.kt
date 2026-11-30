package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * The cooperative's animals and feed counter (CTL-707): the [hours] line in its [tone], then the **Bait** row only
 * until sprint 8's animal screens: its [name] and the atlas [icon] (the name alone without it), the [price] a piece
 * after inflation, what the bag [has], the [quantity] (the stepper stops at [maxQuantity], what the cash covers, at
 * least 1), the [total], the [cost] line, and whether [canBuy] (while open; the engine refuses what the cash can't
 * cover, with its reason).
 */
data class CoopSheet(
    val hours: String,
    val tone: Tone,
    val name: String,
    val icon: String,
    val price: String,
    val has: String,
    val quantity: Long,
    val maxQuantity: Long,
    val total: String,
    val cost: String,
    val canBuy: Boolean,
)

/** The animals and feed counter for [player], with the [quantity] they set (null: 1). */
fun GameState.coopSheet(player: Player, quantity: Long?): CoopSheet {
    val open = isOpen(Counter.COOP_ANIMALS, player.clock)
    val price = inflated(tunables.fishing.baitPrice)
    val amount = (quantity ?: 1).coerceAtLeast(1)
    val hours = if (open) {
        "Open ${hours(Counter.COOP_ANIMALS)}. Animals and feed come later."
    } else {
        "${shopkeeper(Counter.COOP_ANIMALS).closedLine} Open ${hours(Counter.COOP_ANIMALS)}."
    }
    return CoopSheet(
        hours = hours,
        tone = if (open) Tone.Info else Tone.Danger,
        name = itemName(ItemIds.BAIT),
        icon = BAIT_ICON,
        price = "${pesos(price)} each",
        has = "Have ${player.inventory.count(ItemIds.BAIT)}",
        quantity = amount,
        maxQuantity = (if (price > 0) player.cash / price else 0).coerceAtLeast(1),
        total = pesos(price * amount),
        cost = "${costLabel(tunables.errandCost)} · cash ${pesos(player.cash)}",
        canBuy = open,
    )
}

/** D-1101's bait tin in the atlas (our-art v8 on). */
internal const val BAIT_ICON = "Icon/Bait"
