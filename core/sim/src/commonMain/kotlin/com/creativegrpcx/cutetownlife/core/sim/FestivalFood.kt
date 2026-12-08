package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * The festival food carts' numbers ([Tunables.festivalFood], CTL-889, D-904; DECISIONS 2026-12-08): the carts sell
 * from [opens] while the visit ends by [closes] on a festival day; the [menu] is snack id -> price in pesos (before
 * inflation); a snack in [festivalOnly] is sold only at the festival named there. Eating a snack makes the eater
 * Refreshed for [boostMinutes]: every action's stamina cost [boostPercent] lower ([boostedStamina]).
 */
@Serializable
data class FestivalFoodTunables(
    val opens: Clock = Clock.at(12, 0),
    val closes: Clock = Clock.at(21, 0),
    val boostPercent: Int = 10,
    val boostMinutes: Int = 180,
    val menu: Map<String, Long> = mapOf(
        ItemIds.HALO_HALO to 60L,
        ItemIds.BIBINGKA to 50L,
        ItemIds.PORK_BBQ to 80L,
        ItemIds.PUTO_BUMBONG to 60L,
    ),
    val festivalOnly: Map<String, String> = mapOf(ItemIds.PUTO_BUMBONG to "Christmas Festival"),
)

/** The kinds of short boost a player can have (CTL-889); one at a time. */
@Serializable
enum class BoostKind {
    /** From a festival snack: actions cost [FestivalFoodTunables.boostPercent] less stamina. */
    REFRESHED,
}

/** A short boost (CTL-889, [Player.boost]): [kind], lasting while the player's clock is before [until]. */
@Serializable
data class Boost(val kind: BoostKind, val until: Clock)

/** True for a festival snack ([ItemCategory.SNACK]). */
fun isSnack(itemId: String): Boolean = Catalog.all.any { it.id == itemId && it.category == ItemCategory.SNACK }

/**
 * True when the food carts stand today (CTL-889): a festival day ([Calendar.festivalOn]) with economy events on, and
 * no typhoon or super typhoon landed today.
 */
fun GameState.foodCartsToday(): Boolean = tunables.economyEvents != EventFrequency.OFF &&
    Calendar.festivalOn(date) != null &&
    stormToday?.strength != StormStrength.TYPHOON &&
    stormToday?.strength != StormStrength.SUPER_TYPHOON

/**
 * Today's food-cart menu (CTL-889): snack id -> price after inflation, in [FestivalFoodTunables.menu]'s order; a
 * [FestivalFoodTunables.festivalOnly] snack only at its festival. Empty when the carts don't stand today.
 */
fun GameState.snackMenu(): Map<String, Long> {
    if (!foodCartsToday()) return emptyMap()
    val festival = Calendar.festivalOn(date)?.name
    val food = tunables.festivalFood
    return food.menu.filterKeys { id -> food.festivalOnly[id]?.let { it == festival } ?: true }
        .mapValues { inflated(it.value) }
}

/** True while a food-cart visit ([Tunables.errandCost]) starting at [clock] ends by the carts' closing. */
fun Tunables.cartOpen(clock: Clock): Boolean =
    clock >= festivalFood.opens && clock.minutes + errandCost.minutes <= festivalFood.closes.minutes

/** True while [this] player is Refreshed at their clock. */
fun Player.refreshed(): Boolean {
    val boost = boost ?: return false
    return boost.kind == BoostKind.REFRESHED && clock < boost.until
}

/**
 * The stamina an action costing [stamina] takes from [player] (CTL-889): while Refreshed,
 * [FestivalFoodTunables.boostPercent] less, rounded down and never below 1; a free action stays free. Applied after
 * the worn-tool rule (the cost passed in already holds it).
 */
fun Tunables.boostedStamina(player: Player, stamina: Int): Int {
    if (stamina <= 0 || !player.refreshed()) return stamina
    return (stamina * (100 - festivalFood.boostPercent) / 100).coerceAtLeast(1)
}

/**
 * [Action.BuySnack]: [amount] of [itemId] from a food cart at [snackMenu]'s price ([MoneyFlow.MEALS], a sink), into
 * the bag; an errand ([Tunables.errandCost]).
 */
internal fun GameState.buySnack(actor: String, itemId: String, amount: Long): Outcome {
    val player = player(actor)
    val menu = snackMenu()
    val price = menu[itemId]
    return when {
        !foodCartsToday() -> reject(Rejection.NoFestivalToday)

        !tunables.cartOpen(player.clock) ->
            reject(Rejection.CartClosed(tunables.festivalFood.opens, tunables.festivalFood.closes))

        price == null -> reject(Rejection.NotOnMenu(itemId))

        amount < 1 -> reject(Rejection.InvalidQuantity(amount))

        player.cash < price * amount -> reject(
            Rejection.NotEnoughCash(needed = price * amount, available = player.cash),
        )

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price * amount, inventory = it.inventory.add(itemId, amount, date))
                .flow(MoneyFlow.MEALS, -price * amount)
        }
    }
}

/** A snack eaten: the player is Refreshed (again) until [FestivalFoodTunables.boostMinutes] after their clock. */
internal fun Player.ateSnack(t: Tunables): Player = copy(
    boost = Boost(
        BoostKind.REFRESHED,
        Clock((clock.minutes + t.festivalFood.boostMinutes).coerceAtMost(Clock.DAY_LENGTH)),
    ),
)
