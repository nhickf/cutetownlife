package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.cartOpen
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.foodCartsToday
import com.creativegrpcx.cutetownlife.core.sim.snackMenu
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** What the player chose on the food cart's sheet (CTL-890): the snack and the stepper's amount. */
data class FoodCartView(val itemId: String? = null, val amount: Int = 1)

/** One snack on the cart's menu: its [name], "+12 stamina", the unit [price] (after inflation) and its picture. */
data class SnackRow(
    val itemId: String,
    val name: String,
    val stamina: String,
    val price: String,
    val unitPrice: Long,
    val sprite: String?,
)

/**
 * The food cart's sheet (D-904): the menu [rows], the [selected] snack, the stepper's [amount] of 1..[max] (what cash
 * allows), **Buy · ₱N** as [button], [why] the engine's reason when [canBuy] is false, and the [note] on Refreshed.
 */
data class FoodCartSheet(
    val rows: List<SnackRow>,
    val selected: String?,
    val amount: Int,
    val max: Int,
    val button: String,
    val canBuy: Boolean,
    val why: String?,
    val note: String,
)

/** The most snacks one visit buys. */
internal const val MAX_SNACKS = 20

/** A snack's picture (our art v25), or null for anything else. */
internal fun snackSprite(itemId: String): String? = when (itemId) {
    ItemIds.HALO_HALO -> "Snack/Halo-halo"
    ItemIds.BIBINGKA -> "Snack/Bibingka"
    ItemIds.PORK_BBQ -> "Snack/Pork barbecue"
    ItemIds.PUTO_BUMBONG -> "Snack/Puto bumbong"
    else -> null
}

/** "Snacks make you Refreshed: actions cost 10% less stamina for 3 hours." from the tunables. */
internal fun GameState.refreshedNote(): String {
    val food = tunables.festivalFood
    val hours = food.boostMinutes / 60
    val span = if (food.boostMinutes % 60 == 0) {
        if (hours == 1) "1 hour" else "$hours hours"
    } else {
        "${food.boostMinutes} minutes"
    }
    return "Snacks make you Refreshed: actions cost ${food.boostPercent}% less stamina for $span."
}

/** The food cart's sheet for [player] with [view]'s choice (the first snack when none; the amount clamped to cash). */
fun GameState.foodCartSheet(player: Player, view: FoodCartView): FoodCartSheet {
    val menu = snackMenu()
    val rows = menu.map { (id, price) ->
        SnackRow(
            itemId = id,
            name = itemName(id),
            stamina = "+${Catalog.item(id).stamina ?: 0} stamina",
            price = pesos(price),
            unitPrice = price,
            sprite = snackSprite(id),
        )
    }
    val chosen = rows.firstOrNull { it.itemId == view.itemId } ?: rows.firstOrNull()
    val unit = chosen?.unitPrice ?: 0L
    val max = if (unit > 0) (player.cash / unit).coerceIn(1L, MAX_SNACKS.toLong()).toInt() else 1
    val amount = view.amount.coerceIn(1, max)
    val total = unit * amount
    val why = when {
        !foodCartsToday() -> Rejection.NoFestivalToday.message()

        !tunables.cartOpen(player.clock) ->
            Rejection.CartClosed(tunables.festivalFood.opens, tunables.festivalFood.closes).message()

        chosen == null -> null

        player.cash < total -> Rejection.NotEnoughCash(needed = total, available = player.cash).message()

        else -> null
    }
    return FoodCartSheet(
        rows = rows,
        selected = chosen?.itemId,
        amount = amount,
        max = max,
        button = if (chosen != null) "Buy · ${pesos(total)}" else "Buy",
        canBuy = chosen != null && why == null,
        why = why,
        note = refreshedNote(),
    )
}
