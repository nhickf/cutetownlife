package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * Eating's numbers ([Tunables.eating]; the ticket's names in brackets, Design Review M4): the first [fullMealsPerDay]
 * meals a day restore their full stamina (fullMealsPerDay), later ones [extraMealPercent] of it, rounded down
 * (extraMealPercent); eating takes [eatMinutes]. Mel's eatery takes orders from [eateryOpens] while the visit ends by
 * [eateryCloses] (the design doc's 06:00–21:00) and sells the dishes on its [menu] at their catalog price.
 */
@Serializable
data class EatingTunables(
    val fullMealsPerDay: Int = 3,
    val extraMealPercent: Int = 25,
    val eatMinutes: Int = 10,
    val eateryOpens: Clock = Clock.at(6, 0),
    val eateryCloses: Clock = Clock.at(21, 0),
    val menu: List<String> = listOf(
        ItemIds.FRIED_EGG_RICE,
        ItemIds.VEGETABLE_STEW,
        ItemIds.FRUIT_SHAKE,
        ItemIds.GRILLED_FISH,
        ItemIds.CHICKEN_SOUP,
    ),
)

/** True for an item that can be eaten: it has [com.creativegrpcx.cutetownlife.core.model.Item.stamina]. */
fun isFood(itemId: String): Boolean = (Catalog.item(itemId).stamina ?: 0) > 0

/**
 * The stamina one [itemId] of [quality] restores, before the meal cap: its catalog stamina, or
 * [CookingTunables.goldStaminaPercent] of it (rounded down) for a GOLD one (CTL-886); silver eats as normal.
 */
fun Tunables.foodStamina(itemId: String, quality: Quality = Quality.NORMAL): Int {
    val stamina = Catalog.item(itemId).stamina ?: 0
    return if (quality == Quality.GOLD) stamina * cooking.goldStaminaPercent / 100 else stamina
}

/**
 * The stamina one [itemId] of [quality] restores as [player]'s next meal, before the cap at their maximum: its
 * [foodStamina] for the first [EatingTunables.fullMealsPerDay] meals of the day, then [EatingTunables.extraMealPercent]
 * of it, rounded down.
 */
fun Tunables.mealValue(player: Player, itemId: String, quality: Quality = Quality.NORMAL): Int {
    // The dishes set's bonus (CTL-944) comes after the gold rule and before the meal cap below.
    val base = foodStamina(itemId, quality)
    val category = Catalog.item(itemId).category
    val full = if (player.setComplete(CollectionSet.DISHES) &&
        (category == ItemCategory.DISH || category == ItemCategory.SNACK)
    ) {
        base * collection.dishStaminaPercent / 100
    } else {
        base
    }
    return if (player.mealsToday < eating.fullMealsPerDay) full else full * eating.extraMealPercent / 100
}

/** The stamina [player] would gain from eating [itemId] now: [mealValue], up to their maximum ([maxStamina]). */
fun Tunables.staminaFromMeal(player: Player, itemId: String, quality: Quality = Quality.NORMAL): Int =
    mealValue(player, itemId, quality).coerceAtMost(player.maxStamina(this) - player.stamina).coerceAtLeast(0)

/** True while Mel's eatery takes an [Tunables.errandCost]-long order starting at [clock]. */
fun Tunables.eateryOpen(clock: Clock): Boolean =
    clock >= eating.eateryOpens && clock.minutes + errandCost.minutes <= eating.eateryCloses.minutes

/** What one [itemId] costs at the eatery today: its catalog price after inflation. */
fun GameState.mealPrice(itemId: String): Long = inflated(Catalog.item(itemId).basePrice.toLong())

/**
 * [Action.Eat]: one [itemId] from the bag (the oldest of [quality], or the oldest of any when null),
 * [EatingTunables.eatMinutes], stamina up to the maximum.
 */
internal fun GameState.eat(actor: String, itemId: String, quality: Quality? = null): Outcome {
    val player = player(actor)
    val batches = player.inventory.batches[itemId].orEmpty().filter { quality == null || it.quality == quality }
    return when {
        !isFood(itemId) -> reject(Rejection.NotFood(itemId))

        batches.sumOf { it.quantity } < 1 -> reject(Rejection.NotEnoughGoods(itemId, 0))

        player.stamina >= player.maxStamina(tunables) -> reject(Rejection.StaminaFull(player.maxStamina(tunables)))

        else -> spend(Cost(tunables.eating.eatMinutes, 0), actor) {
            val eaten = batches.first().quality
            it.copy(inventory = it.inventory.takeOfQuality(itemId, eaten, 1)).ate(tunables, itemId, eaten)
        }
    }
}

/**
 * [Action.OrderMeal]: one [itemId] off Mel's menu for [mealPrice] ([MoneyFlow.MEALS]), an errand; eaten there when
 * [eatHere] (and [EatingTunables.eatMinutes] more), else into the bag.
 */
internal fun GameState.orderMeal(actor: String, itemId: String, eatHere: Boolean): Outcome {
    val player = player(actor)
    val price = mealPrice(itemId)
    val max = player.maxStamina(tunables)
    return when {
        itemId !in tunables.eating.menu -> reject(Rejection.NotOnMenu(itemId))

        !tunables.eateryOpen(player.clock) -> reject(Rejection.EateryClosed)

        eatHere && player.stamina >= max -> reject(Rejection.StaminaFull(max))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> {
            val minutes = tunables.errandCost.minutes + if (eatHere) tunables.eating.eatMinutes else 0
            spend(Cost(minutes, tunables.errandCost.stamina), actor) {
                val paid = it.copy(cash = it.cash - price).flow(MoneyFlow.MEALS, -price)
                if (eatHere) paid.ate(tunables, itemId) else paid.copy(inventory = paid.inventory.add(itemId, 1, date))
            }
        }
    }
}

/** [itemId] eaten: stamina up by [staminaFromMeal] and one more meal today; a snack makes the eater Refreshed. */
private fun Player.ate(t: Tunables, itemId: String, quality: Quality = Quality.NORMAL): Player =
    copy(stamina = stamina + t.staminaFromMeal(this, itemId, quality), mealsToday = mealsToday + 1)
        .let { if (isSnack(itemId)) it.ateSnack(t) else it }
