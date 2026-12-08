package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Ingredient
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Recipe
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.batchesHeld
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.cookRefusal
import com.creativegrpcx.cutetownlife.core.sim.foodStamina
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.nextOfAnyOf
import com.creativegrpcx.cutetownlife.core.ui.itemName

/** The kitchen counter's sheet (CTL-887): the [level] line and a [CookRow] per recipe, cheapest dish first. */
data class CookSheet(val level: String, val rows: List<CookRow>)

/** One ingredient line of a [CookRow]: "Eggplant 2 / 1 kg" ([text]), [enough] when the bag holds what the batches need. */
data class CookLine(val text: String, val enough: Boolean)

/**
 * One recipe on the cook sheet: the [dishId]'s [name] and [sprite], what a batch gives ([summary]), the [lines] the
 * chosen [batches] need (of at most [maxBatches]), the button ([button], [canCook]) and [why] it can't. A [locked]
 * recipe says [lockLine] and has no stepper or button.
 */
data class CookRow(
    val recipeId: String,
    val dishId: String,
    val sprite: String?,
    val name: String,
    val summary: String,
    val lines: List<CookLine>,
    val locked: Boolean,
    val lockLine: String?,
    val batches: Int,
    val maxBatches: Int,
    val button: String,
    val canCook: Boolean,
    val why: String?,
)

/** The dish pictures in the atlas (our art v24, D-886; v30, CTL-925), by item id; null for a dish without one. */
internal fun dishSprite(itemId: String): String? = when (itemId) {
    ItemIds.FRIED_EGG_RICE -> "Dish/Fried egg with rice"
    ItemIds.VEGETABLE_STEW -> "Dish/Vegetable stew"
    ItemIds.GRILLED_FISH -> "Dish/Grilled fish"
    ItemIds.FRUIT_SHAKE -> "Dish/Fruit shake"
    ItemIds.CHICKEN_SOUP -> "Dish/Chicken soup"
    ItemIds.BRAISED_PORK -> "Dish/Braised pork"
    ItemIds.SWEET_RICE_CAKE -> "Dish/Sweet rice cake"
    ItemIds.SEAFOOD_PLATTER -> "Dish/Seafood platter"
    else -> null
}

/** The context button at your kitchen counter: Cook, or Disabled when a batch can't be started now (CTL-887). */
internal fun GameState.cookVerb(player: Player): InReach {
    val cooking = tunables.cooking
    val blocked = when {
        player.stamina < cooking.stamina ->
            Blocked("Too tired", "Cooking takes ${cooking.stamina} stamina a batch.")

        player.clock.minutes + cooking.minutes > Clock.DAY_LENGTH ->
            Blocked("Too late", "Cooking takes ${cooking.minutes} min; it's too late today.")

        else -> null
    }
    return InReach(Verb.Cook, blocked = blocked, cost = costLabel(Cost(cooking.minutes, cooking.stamina)))
}

/** The most batches of [recipe] [player] can start now: the ingredients, the stamina and the clock each limit it. */
internal fun GameState.maxBatches(player: Player, recipe: Recipe): Int {
    val cooking = tunables.cooking
    val byStamina = player.stamina / cooking.stamina
    val byClock = (Clock.DAY_LENGTH - player.clock.minutes) / cooking.minutes
    return minOf(batchesHeld(player, recipe), byStamina.toLong(), byClock.toLong()).coerceAtLeast(0).toInt()
}

/** "Cooking 2 · next recipe at 3", or "Cooking 4 · every recipe learned". */
private fun GameState.levelLine(level: Int): String {
    val next = tunables.cooking.recipes.values.map { it.level }.filter { it > level }.minOrNull()
    return if (next == null) "Cooking $level · every recipe learned" else "Cooking $level · next recipe at $next"
}

/** "Eggplant 2 / 1 kg": held / needed of an ingredient line; an any-of line names the kind taken next. */
private fun Player.ingredientLine(line: Ingredient, batches: Int): CookLine {
    val kind = nextOfAnyOf(inventory, line) ?: line.anyOf.first()
    val have = line.held(inventory)
    val name = if (line.anyOf.size > 1 && have == 0L) ANY_FISH else itemName(kind)
    val need = line.units * batches
    val unit = if (Catalog.item(kind).unit == ItemUnit.KG) " kg" else ""
    return CookLine("$name $have / $need$unit", have >= need)
}

/** The kitchen's sheet for [player]; [batches] holds the stepper each recipe was left at (missing: 1). */
fun GameState.cookSheet(player: Player, batches: Map<String, Int>): CookSheet {
    val level = player.level(Skill.COOKING)
    val rows = tunables.cooking.recipes.entries.sortedBy { (_, recipe) -> Catalog.item(recipe.dish).basePrice }
        .map { (id, recipe) ->
            val max = maxBatches(player, recipe)
            val chosen = (batches[id] ?: 1).coerceIn(1, maxOf(1, max))
            val locked = recipe.level > level
            val refusal = tunables.cookRefusal(player, id, chosen)
            CookRow(
                recipeId = id,
                dishId = recipe.dish,
                sprite = dishSprite(recipe.dish),
                name = itemName(recipe.dish),
                summary = "+${tunables.foodStamina(recipe.dish, Quality.NORMAL)} stamina · ${recipe.portions} portions",
                lines = recipe.ingredients.map { player.ingredientLine(it, chosen) },
                locked = locked,
                lockLine = if (locked) "Cooking ${recipe.level}" else null,
                batches = chosen,
                maxBatches = max,
                button = "Cook · ${tunables.cooking.minutes * chosen} min",
                canCook = refusal == null,
                why = if (locked) null else refusal?.message(),
            )
        }
    return CookSheet(levelLine(level), rows)
}

/** What a finished cook says: "Cooked 4 vegetable stew · +40 Cooking XP". */
internal fun cookedToast(dishId: String, portions: Long, xp: Long): String =
    "Cooked $portions ${itemName(dishId).lowercase()} · +$xp Cooking XP"

private const val ANY_FISH = "Fish"
