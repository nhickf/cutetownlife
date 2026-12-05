package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.isFood
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.mealPrice
import com.creativegrpcx.cutetownlife.core.sim.mealValue
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** One dish on Mel's menu (D-1301): its [name], [price] and the [stamina] it gives as the next meal ("+15 stamina"). */
data class MenuRow(val itemId: String, val name: String, val price: String, val stamina: String)

/**
 * Mel's menu (D-1301): the [hours] line in its [tone], the [meals] count, the dishes, the [selected] one, and the two
 * orders: [eatHere] ("Eat here · ₱45", disabled with [eatHereWhy] when stamina is full or the cash short) and
 * [takeAway] (into the bag).
 */
data class EaterySheet(
    val hours: String,
    val tone: Tone,
    val meals: String,
    val rows: List<MenuRow>,
    val selected: String?,
    val eatHere: String,
    val canEatHere: Boolean,
    val eatHereWhy: String?,
    val takeAway: String,
    val canTakeAway: Boolean,
)

/** One food in the bag (D-1301's Food tab): its [name], how many are held ([count]) and its [stamina] now. */
data class FoodRow(val itemId: String, val name: String, val count: String, val stamina: String)

/**
 * The bag's Food tab (D-1301): the [meals] count, the food held, the [selected] one, and Eat ([eat] is "Eat", or
 * "Stamina is full" while [canEat] is false); [empty] says what to do when there is no food. [tab] is the bag's tab
 * on show (the Skills tab's panel is [WorldUiState.skills], CTL-811).
 */
data class BagSheet(
    val meals: String,
    val rows: List<FoodRow>,
    val selected: String?,
    val eat: String,
    val canEat: Boolean,
    val empty: String?,
    val tab: BagTab = BagTab.Food,
)

/** The fourth meal asks first (D-1301): its [message], then Not now / Eat anyway. */
data class MealConfirmUi(val message: String)

/** "Meals today: 1 of 3 at full value"; past the cap: "Meals today: 4 · more give 25%". */
internal fun GameState.mealsLine(player: Player): String {
    val e = tunables.eating
    return if (player.mealsToday <= e.fullMealsPerDay) {
        "Meals today: ${player.mealsToday} of ${e.fullMealsPerDay} at full value"
    } else {
        "Meals today: ${player.mealsToday} · more give ${e.extraMealPercent}%"
    }
}

/** The toast after a meal (D-1301): "Meals today: 2 of 3". */
internal fun GameState.mealsToast(player: Player): String =
    "Meals today: ${player.mealsToday} of ${tunables.eating.fullMealsPerDay}"

/** "+15 stamina": what [itemId] gives [player] as the next meal. */
private fun GameState.staminaLabel(player: Player, itemId: String): String =
    "+${tunables.mealValue(player, itemId)} stamina"

private fun Player.isFull(state: GameState): Boolean = stamina >= maxStamina(state.tunables)

/** Mel's menu for [player], with [selected] as they chose it (null: the first dish). */
fun GameState.eaterySheet(player: Player, selected: String?): EaterySheet {
    val menu = tunables.eating.menu
    val open = isOpen(Counter.EATERY, player.clock)
    val rows = menu.map { MenuRow(it, itemName(it), pesos(mealPrice(it)), staminaLabel(player, it)) }
    val chosen = selected?.takeIf { it in menu } ?: menu.firstOrNull()
    val price = chosen?.let(::mealPrice)
    val short = (price ?: 0) - player.cash
    val affordable = price != null && short <= 0
    val eatHereWhy = when {
        chosen == null -> null
        player.isFull(this) -> "Stamina is full"
        !affordable -> "Need ${pesos(short)} more"
        else -> null
    }
    val keeper = shopkeeper(Counter.EATERY)
    return EaterySheet(
        hours = if (open) "Open ${hours(Counter.EATERY)}." else "${keeper.closedLine} Open ${hours(Counter.EATERY)}.",
        tone = if (open) Tone.Info else Tone.Danger,
        meals = mealsLine(player),
        rows = rows,
        selected = chosen,
        eatHere = price?.let { "Eat here · ${pesos(it)}" } ?: "Eat here",
        canEatHere = open && chosen != null && eatHereWhy == null,
        eatHereWhy = eatHereWhy,
        takeAway = "Take away",
        canTakeAway = open && affordable,
    )
}

/** The bag's Food tab for [player], with [selected] as they chose it (null: the first food held). */
fun GameState.bagSheet(player: Player, selected: String?): BagSheet {
    val food = Catalog.all.map { it.id }.filter { isFood(it) && player.inventory.count(it) > 0 }
    val rows = food.map { FoodRow(it, itemName(it), "×${player.inventory.count(it)}", staminaLabel(player, it)) }
    val chosen = selected?.takeIf { it in food } ?: food.firstOrNull()
    val full = player.isFull(this)
    return BagSheet(
        meals = mealsLine(player),
        rows = rows,
        selected = chosen,
        eat = if (full) "Stamina is full" else "Eat",
        canEat = chosen != null && !full,
        empty = if (food.isEmpty()) "No food in the bag. Mel's eatery sells meals to take away." else null,
    )
}

/**
 * The question before a meal past the day's full ones (D-1301), or null when it gives its full value: "Already had
 * 3 meals today. This one gives +6 stamina, not +25."
 */
internal fun GameState.mealConfirm(player: Player, itemId: String): MealConfirmUi? {
    val e = tunables.eating
    if (player.mealsToday < e.fullMealsPerDay) return null
    val full = Catalog.item(itemId).stamina ?: 0
    return MealConfirmUi(
        "Already had ${e.fullMealsPerDay} meals today. This one gives +${tunables.mealValue(player, itemId)} " +
            "stamina, not +$full.",
    )
}
