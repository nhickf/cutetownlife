package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * One line of a [Recipe]: [units] of any one of [anyOf] (one item for most lines; grilled fish takes any of three
 * fish), taken oldest first across them, any quality.
 */
@Serializable
data class Ingredient(val anyOf: List<String>, val units: Long) {
    /** Units of this line [inventory] holds, every kind of [anyOf] together. */
    fun held(inventory: Inventory): Long = anyOf.sumOf { inventory.count(it) }
}

/**
 * A recipe cooked at the kitchen counter (CTL-886, design doc "Cooking (decided)"): one batch takes [ingredients]
 * and makes [portions] of [dish]; it needs Cooking [level]. CTL-930: [maxBatches] caps the batches one [Action.Cook]
 * makes (null: no cap), and [minutes] / [stamina] are a batch's own time and stamina (null: [CookingTunables]' own).
 */
@Serializable
data class Recipe(
    val dish: String,
    val ingredients: List<Ingredient>,
    val portions: Int,
    val level: Int,
    val maxBatches: Int? = null,
    val minutes: Int? = null,
    val stamina: Int? = null,
)

/** A batch of [recipe]'s minutes: its own, else [CookingTunables.minutes]. */
fun CookingTunables.minutesOf(recipe: Recipe): Int = recipe.minutes ?: minutes

/** A batch of [recipe]'s stamina before the Refreshed boost: its own, else [CookingTunables.stamina]. */
fun CookingTunables.staminaOf(recipe: Recipe): Int = recipe.stamina ?: stamina

/**
 * Cooking's numbers ([Tunables.cooking], CTL-886; DECISIONS 2026-12-08): a batch takes [minutes] and [stamina] (worn
 * tools don't matter), each portion pays [xpPerPortion] Cooking XP ([XpAction.COOK]); a GOLD dish restores
 * [goldStaminaPercent] of its stamina when eaten. [recipes] by id; portions set so a batch is about 1.6× its
 * ingredients at base prices. Stand-ins until the doc's items exist: cabbage for potato, carrot with it. CTL-924 added
 * the sweet rice cake and the seafood platter (DECISIONS 2026-12-09).
 */
@Serializable
data class CookingTunables(
    val minutes: Int = 30,
    val stamina: Int = 5,
    val xpPerPortion: Long = 10,
    val goldStaminaPercent: Int = 120,
    val recipes: Map<String, Recipe> = DEFAULT_RECIPES,
) {
    companion object {
        private fun one(item: String, units: Long) = Ingredient(listOf(item), units)

        /**
         * The sprint 10 table: fried egg rice, vegetable stew, grilled fish, chicken soup, braised pork; and CTL-924's
         * sweet rice cake and seafood platter ([PANTRY_RECIPES]).
         */
        val DEFAULT_RECIPES: Map<String, Recipe> = mapOf(
            ItemIds.FRIED_EGG_RICE to Recipe(
                ItemIds.FRIED_EGG_RICE,
                listOf(one(ItemIds.RICE, 1), one(ItemIds.EGG, 4)),
                portions = 3,
                level = 1,
            ),
            ItemIds.VEGETABLE_STEW to Recipe(
                ItemIds.VEGETABLE_STEW,
                listOf(one(ItemIds.EGGPLANT, 1), one(ItemIds.PUMPKIN, 1), one(ItemIds.TOMATO, 1)),
                portions = 4,
                level = 2,
            ),
            ItemIds.GRILLED_FISH to Recipe(
                ItemIds.GRILLED_FISH,
                listOf(Ingredient(listOf(ItemIds.TILAPIA, ItemIds.MILKFISH, ItemIds.ROUND_SCAD), 1)),
                portions = 1,
                level = 2,
            ),
            ItemIds.CHICKEN_SOUP to Recipe(
                ItemIds.CHICKEN_SOUP,
                listOf(one(ItemIds.CHICKEN_MEAT, 1), one(ItemIds.CARROT, 1), one(ItemIds.CABBAGE, 1)),
                portions = 2,
                level = 3,
            ),
            ItemIds.BRAISED_PORK to Recipe(
                ItemIds.BRAISED_PORK,
                listOf(one(ItemIds.PORK, 2), one(ItemIds.CARROT, 1)),
                portions = 3,
                level = 4,
            ),
        ) + PANTRY_RECIPES + ROAST_RECIPES

        /**
         * CTL-924's recipes (DECISIONS 2026-12-09): sweet rice cake = 1 kg rice + 1 coconut milk + 1 kg sugar -> 4,
         * Cooking 4; seafood platter = 1 kg each of squid, crab and round scad -> 2, Cooking 6. Save version 38 adds them
         * to an older world's recipes.
         */
        val PANTRY_RECIPES: Map<String, Recipe>
            get() = mapOf(
                ItemIds.SWEET_RICE_CAKE to Recipe(
                    ItemIds.SWEET_RICE_CAKE,
                    listOf(one(ItemIds.RICE, 1), one(ItemIds.COCONUT_MILK, 1), one(ItemIds.SUGAR, 1)),
                    portions = 4,
                    level = 4,
                ),
                ItemIds.SEAFOOD_PLATTER to Recipe(
                    ItemIds.SEAFOOD_PLATTER,
                    listOf(one(ItemIds.SQUID, 1), one(ItemIds.CRAB, 1), one(ItemIds.ROUND_SCAD, 1)),
                    portions = 2,
                    level = 6,
                ),
            )

        /**
         * CTL-930's whole roast pig (DECISIONS 2026-12-09): 12 kg pork -> 1, Cooking 8, one batch an [Action.Cook], 4
         * hours and 20 stamina. Save version 41 adds it to an older world's recipes.
         */
        val ROAST_RECIPES: Map<String, Recipe>
            get() = mapOf(
                ItemIds.WHOLE_ROAST_PIG to Recipe(
                    ItemIds.WHOLE_ROAST_PIG,
                    listOf(one(ItemIds.PORK, 12)),
                    portions = 1,
                    level = 8,
                    maxBatches = 1,
                    minutes = 240,
                    stamina = 20,
                ),
            )
    }
}

/** True when [Player] has a kitchen counter placed in the house (one in the box doesn't count). */
fun Player.hasKitchen(): Boolean = furniture.placed.any { it.kind == FurnitureKind.KITCHEN_COUNTER }

/** How many batches of [recipe] [player]'s bag holds the ingredients for. */
fun batchesHeld(player: Player, recipe: Recipe): Long =
    recipe.ingredients.minOfOrNull { it.held(player.inventory) / it.units } ?: 0L

/** Why [Action.Cook] of [batches] of [recipeId] would be refused for [player] now, or null when it goes through. */
fun Tunables.cookRefusal(player: Player, recipeId: String, batches: Int): Rejection? {
    val recipe = cooking.recipes[recipeId] ?: return Rejection.UnknownRecipe(recipeId)
    val stamina = boostedStamina(player, cooking.staminaOf(recipe) * batches)
    val endsAt = player.clock.minutes + cooking.minutesOf(recipe) * batches
    return when {
        batches < 1 -> Rejection.InvalidQuantity(batches.toLong())
        recipe.maxBatches != null && batches > recipe.maxBatches -> Rejection.InvalidQuantity(batches.toLong())
        !player.hasKitchen() -> Rejection.NoKitchen
        player.scorched != null -> Rejection.KitchenScorched
        player.level(Skill.COOKING) < recipe.level -> Rejection.RecipeLocked(recipe.level)
        batchesHeld(player, recipe) < batches -> Rejection.MissingIngredients(recipeId)
        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)
        endsAt > Clock.DAY_LENGTH -> Rejection.TooLate(endsAt)
        else -> null
    }
}

/**
 * [Action.Cook]: [batches] of [recipeId] at the player's placed kitchen counter. Each batch takes its ingredients
 * oldest first (any quality; an any-of line from the kind whose oldest unit is oldest) and makes the recipe's portions
 * of the dish, fresh today, of the lowest quality among that batch's ingredients. [CookingTunables.minutes] and
 * [CookingTunables.stamina] a batch (the recipe's own when it has them, CTL-930); [CookingTunables.xpPerPortion] Cooking
 * XP a portion. It sets [Player.cookedOn] (a fire's chance, CTL-965).
 */
internal fun GameState.cook(actor: String, recipeId: String, batches: Int): Outcome {
    tunables.cookRefusal(player(actor), recipeId, batches)?.let { return reject(it) }
    val recipe = tunables.cooking.recipes.getValue(recipeId)
    val cost = Cost(tunables.cooking.minutesOf(recipe) * batches, tunables.cooking.staminaOf(recipe) * batches)
    return spend(cost, actor) { player ->
        var inventory = player.inventory
        var booked = player
        repeat(batches) {
            var quality = Quality.GOLD
            recipe.ingredients.forEach { line ->
                val (left, taken) = inventory.takeAnyOf(line)
                inventory = left
                taken.forEach { if (it.quality.ordinal < quality.ordinal) quality = it.quality }
            }
            inventory = inventory.add(recipe.dish, recipe.portions.toLong(), date, quality)
            booked = booked.bookFound(recipe.dish, quality, recipe.portions.toLong(), date.day)
        }
        booked.copy(inventory = inventory, cookedOn = date.day).gainXp(
            tunables,
            XpAction.COOK,
            recipe.portions * batches,
        )
    }
}

/**
 * Takes [line]'s units oldest first across its kinds (a tie goes to the kind listed first): the inventory left and
 * the batches taken.
 */
internal fun Inventory.takeAnyOf(line: Ingredient): Pair<Inventory, List<Batch>> {
    var inventory = this
    val taken = mutableListOf<Batch>()
    repeat(line.units.toInt()) {
        val kind = checkNotNull(nextOfAnyOf(inventory, line)) { "no ${line.anyOf} held" }
        val (left, batch) = inventory.take(kind, 1)
        inventory = left
        taken += batch
    }
    return inventory to taken
}

/** The kind of [line] the next unit comes from in [inventory] (oldest first, the listed order on a tie), or null. */
fun nextOfAnyOf(inventory: Inventory, line: Ingredient): String? = line.anyOf.filter { inventory.count(it) > 0 }
    .minByOrNull { id -> inventory.batches.getValue(id).first().acquiredOn.day }
