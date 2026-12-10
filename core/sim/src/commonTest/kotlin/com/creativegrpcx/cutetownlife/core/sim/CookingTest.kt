package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.BRAISED_PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CABBAGE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CARROT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_MEAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_SOUP
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGGPLANT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FRIED_EGG_RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GRILLED_FISH
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.MILKFISH
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PUMPKIN
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.ROUND_SCAD
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.VEGETABLE_STEW
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-886: cooking at the kitchen counter (design doc "Cooking (decided)", DECISIONS 2026-12-08). */
class CookingTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val today = GameDate(5)

    /** Day 5, 12:00, 80 stamina, Cooking 4 (every recipe open), a kitchen counter placed and an empty bag. */
    private val kitchen = GameState.newFarmer(seed = 1).copy(date = today).withPlayer {
        it.copy(
            clock = Clock.at(12, 0),
            stamina = 80,
            inventory = Inventory(),
            skillMilliXp = mapOf(Skill.COOKING to 1_000_000L),
            furniture = it.furniture.copy(placed = it.furniture.placed + Placement(KITCHEN_COUNTER, 3, 4)),
        )
    }

    private fun GameState.holding(vararg items: Pair<String, Long>, quality: Quality = Quality.NORMAL) = withPlayer {
        it.copy(inventory = items.fold(it.inventory) { inv, (id, n) -> inv.add(id, n, today, quality) })
    }

    private fun GameState.dishes(id: String): List<Batch> = player.inventory.batches[id].orEmpty()

    @Test
    fun theRecipesAreTheTicketsTable() {
        val recipes = Balance.DEFAULT.cooking.recipes
        fun line(vararg ids: String, units: Long) = Ingredient(ids.toList(), units)
        assertEquals(
            mapOf(
                FRIED_EGG_RICE to Recipe(FRIED_EGG_RICE, listOf(line(RICE, units = 1), line(EGG, units = 4)), 3, 1),
                VEGETABLE_STEW to Recipe(
                    VEGETABLE_STEW,
                    listOf(line(EGGPLANT, units = 1), line(PUMPKIN, units = 1), line(TOMATO, units = 1)),
                    4,
                    2,
                ),
                GRILLED_FISH to Recipe(GRILLED_FISH, listOf(line(TILAPIA, MILKFISH, ROUND_SCAD, units = 1)), 1, 2),
                CHICKEN_SOUP to Recipe(
                    CHICKEN_SOUP,
                    listOf(line(CHICKEN_MEAT, units = 1), line(CARROT, units = 1), line(CABBAGE, units = 1)),
                    2,
                    3,
                ),
                BRAISED_PORK to Recipe(BRAISED_PORK, listOf(line(PORK, units = 2), line(CARROT, units = 1)), 3, 4),
            ),
            // CTL-924's two (PantryTest holds them to the ticket) and CTL-930's roast pig (RoastPigTest).
            recipes - CookingTunables.PANTRY_RECIPES.keys - CookingTunables.ROAST_RECIPES.keys,
        )
        val c = Balance.DEFAULT.cooking
        assertEquals(listOf(30, 5, 120), listOf(c.minutes, c.stamina, c.goldStaminaPercent))
        assertEquals(10L, c.xpPerPortion)
        // Braised pork is a dish of its own: ₱420, +40 stamina, keeps 2 days as the others.
        val pork = Catalog.item(BRAISED_PORK)
        assertEquals(listOf(420, 40, 2), listOf(pork.basePrice, pork.stamina, pork.shelfDays))
    }

    @Test
    fun eachRecipeTakesItsIngredientsAndMakesItsPortions() {
        fun cooked(recipe: String, vararg items: Pair<String, Long>): GameState =
            kitchen.holding(*items).act(Action.Cook(recipe))

        cooked(FRIED_EGG_RICE, RICE to 1, EGG to 4).let {
            assertEquals(mapOf(FRIED_EGG_RICE to 3L), it.player.inventory.totals)
        }
        cooked(VEGETABLE_STEW, EGGPLANT to 1, PUMPKIN to 1, TOMATO to 1).let {
            assertEquals(mapOf(VEGETABLE_STEW to 4L), it.player.inventory.totals)
        }
        listOf(TILAPIA, MILKFISH, ROUND_SCAD).forEach { fish ->
            assertEquals(mapOf(GRILLED_FISH to 1L), cooked(GRILLED_FISH, fish to 1).player.inventory.totals, fish)
        }
        cooked(CHICKEN_SOUP, CHICKEN_MEAT to 1, CARROT to 1, CABBAGE to 1).let {
            assertEquals(mapOf(CHICKEN_SOUP to 2L), it.player.inventory.totals)
        }
        cooked(BRAISED_PORK, PORK to 2, CARROT to 1).let {
            assertEquals(mapOf(BRAISED_PORK to 3L), it.player.inventory.totals)
        }
    }

    @Test
    fun batchesTakeTimeStaminaAndIngredientsEach() {
        val before = kitchen.holding(EGGPLANT to 4, PUMPKIN to 3, TOMATO to 3)
        val after = before.act(Action.Cook(VEGETABLE_STEW, batches = 3))
        assertEquals(Clock.at(13, 30), after.player.clock)
        assertEquals(80 - 15, after.player.stamina)
        assertEquals(mapOf(EGGPLANT to 1L, VEGETABLE_STEW to 12L), after.player.inventory.totals)
        // A fresh batch, made today.
        assertEquals(listOf(Batch(12, today, Quality.NORMAL)), after.dishes(VEGETABLE_STEW))
    }

    @Test
    fun ingredientsGoOldestFirstAndGrilledFishTakesTheOldestFish() {
        val old = GameDate(3)
        val state = kitchen.withPlayer {
            it.copy(
                inventory = Inventory()
                    .add(EGG, 4, old)
                    .add(EGG, 4, today)
                    .add(RICE, 1, today)
                    .add(TILAPIA, 1, today)
                    .add(ROUND_SCAD, 1, GameDate(4))
                    .add(MILKFISH, 1, today),
            )
        }
        val rice = state.act(Action.Cook(FRIED_EGG_RICE))
        assertEquals(listOf(Batch(4, today)), rice.player.inventory.batches[EGG])
        val fish = state.act(Action.Cook(GRILLED_FISH))
        assertEquals(0, fish.player.inventory.count(ROUND_SCAD))
        assertEquals(1, fish.player.inventory.count(TILAPIA))
        // On a tie the kind listed first goes: tilapia before milkfish.
        val second = fish.act(Action.Cook(GRILLED_FISH))
        assertEquals(
            mapOf(MILKFISH to 1L),
            second.player.inventory.totals.filterKeys { it != EGG && it != RICE } - GRILLED_FISH,
        )
        assertEquals(
            "milkfish",
            nextOfAnyOf(
                second.player.inventory,
                Balance.DEFAULT.cooking.recipes.getValue(GRILLED_FISH).ingredients.single(),
            ),
        )
    }

    @Test
    fun aDishTakesItsLowestIngredientsQuality() {
        val gold = kitchen.holding(PORK to 2, CARROT to 1, quality = Quality.GOLD)
        assertEquals(listOf(Batch(3, today, Quality.GOLD)), gold.act(Action.Cook(BRAISED_PORK)).dishes(BRAISED_PORK))

        val mixed = kitchen.holding(PORK to 2, quality = Quality.GOLD).holding(CARROT to 1, quality = Quality.SILVER)
        assertEquals(listOf(Batch(3, today, Quality.SILVER)), mixed.act(Action.Cook(BRAISED_PORK)).dishes(BRAISED_PORK))

        val oneNormal = kitchen.holding(PORK to 1, CARROT to 1, quality = Quality.GOLD).holding(PORK to 1)
        assertEquals(
            listOf(Batch(3, today, Quality.NORMAL)),
            oneNormal.act(Action.Cook(BRAISED_PORK)).dishes(BRAISED_PORK),
        )

        // Each batch takes its own ingredients' lowest quality: the gold batch first (equal age, gold sorts last, so
        // the normal pork goes first here and the second batch is all gold).
        val two = kitchen.holding(
            PORK to 1,
            quality = Quality.NORMAL,
        ).holding(PORK to 3, CARROT to 2, quality = Quality.GOLD)
        assertEquals(
            listOf(Batch(3, today, Quality.NORMAL), Batch(3, today, Quality.GOLD)),
            two.act(Action.Cook(BRAISED_PORK, batches = 2)).dishes(BRAISED_PORK),
        )
    }

    @Test
    fun aGoldDishRestoresMoreAndSilverEatsAsNormal() {
        val t = Balance.DEFAULT
        val hungry = kitchen.withPlayer { it.copy(stamina = 10) }
        val gold = hungry.holding(BRAISED_PORK to 1, quality = Quality.GOLD).act(Action.Eat(BRAISED_PORK))
        assertEquals(10 + 40 * 120 / 100, gold.player.stamina)
        val silver = hungry.holding(BRAISED_PORK to 1, quality = Quality.SILVER).act(Action.Eat(BRAISED_PORK))
        assertEquals(10 + 40, silver.player.stamina)
        // 35 × 120% = 42, rounded down; Eat picks a quality when asked.
        val both = hungry.holding(CHICKEN_SOUP to 1).holding(CHICKEN_SOUP to 1, quality = Quality.GOLD)
        val ateGold = both.act(Action.Eat(CHICKEN_SOUP, Quality.GOLD))
        assertEquals(10 + 42, ateGold.player.stamina)
        assertEquals(listOf(Batch(1, today, Quality.NORMAL)), ateGold.dishes(CHICKEN_SOUP))
        assertEquals(42, t.foodStamina(CHICKEN_SOUP, Quality.GOLD))
        // The meal cap is unchanged: a fourth meal gives 25% of the gold value, rounded down.
        val fourth = hungry.withPlayer { it.copy(mealsToday = 3) }.holding(BRAISED_PORK to 1, quality = Quality.GOLD)
        assertEquals(10 + 48 * 25 / 100, fourth.act(Action.Eat(BRAISED_PORK)).player.stamina)
    }

    @Test
    fun cookingPaysCookingXpAPortion() {
        val fresh = kitchen.withPlayer { it.copy(skillMilliXp = emptyMap()) }.holding(RICE to 2, EGG to 8)
        val after = fresh.act(Action.Cook(FRIED_EGG_RICE, batches = 2))
        // 6 portions × 10 XP; no role has Cooking as its core, so no +25%.
        assertEquals(60, after.player.xp(Skill.COOKING))
        assertEquals(6, after.player.actionsToday[XpAction.COOK])
    }

    @Test
    fun everyRefusal() {
        fun refusal(state: GameState, action: Action.Cook) = reduce(state, action).rejection

        // A counter in the box is no kitchen.
        val boxed = kitchen.withPlayer {
            it.copy(
                furniture = it.furniture.copy(
                    placed = it.furniture.placed.filter { p -> p.kind != KITCHEN_COUNTER },
                    box = mapOf(KITCHEN_COUNTER to 1),
                ),
            )
        }.holding(RICE to 1, EGG to 4)
        assertEquals(Rejection.NoKitchen, refusal(boxed, Action.Cook(FRIED_EGG_RICE)))

        val novice = kitchen.withPlayer { it.copy(skillMilliXp = mapOf(Skill.COOKING to 350_000L)) } // Cooking 3
            .holding(PORK to 2, CARROT to 1)
        assertEquals(Rejection.RecipeLocked(4), refusal(novice, Action.Cook(BRAISED_PORK)))

        val short = kitchen.holding(RICE to 1, EGG to 7)
        assertEquals(Rejection.MissingIngredients(FRIED_EGG_RICE), refusal(short, Action.Cook(FRIED_EGG_RICE, 2)))

        val tired = kitchen.withPlayer { it.copy(stamina = 9) }.holding(RICE to 2, EGG to 8)
        assertEquals(Rejection.TooTired(10, 9), refusal(tired, Action.Cook(FRIED_EGG_RICE, 2)))

        val late = kitchen.withPlayer { it.copy(clock = Clock.at(1, 40)) }.holding(RICE to 1, EGG to 4)
        assertEquals(
            Rejection.TooLate(Clock.at(1, 40).minutes + 30),
            refusal(late, Action.Cook(FRIED_EGG_RICE)),
        )

        assertEquals(Rejection.UnknownRecipe("fruit_shake"), refusal(kitchen, Action.Cook("fruit_shake")))
        assertEquals(
            Rejection.InvalidQuantity(0),
            refusal(kitchen.holding(RICE to 1, EGG to 4), Action.Cook(FRIED_EGG_RICE, 0)),
        )
    }

    @Test
    fun cookingTunablesAndGoldDishesSurviveASave() {
        val state = kitchen.holding(PORK to 2, CARROT to 1, quality = Quality.GOLD).act(Action.Cook(BRAISED_PORK))
            .let { it.copy(tunables = it.tunables.copy(cooking = it.tunables.cooking.copy(minutes = 25))) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun anOldSaveCooksWithTheDefaults() {
        val state = GameState.newFarmer(seed = 2)
        val saved = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val inner = saved.getValue("state").jsonObject
        val tunables = inner["tunables"]?.jsonObject
        val oldTunables = tunables?.let { JsonObject(it - "cooking") }
        val oldState = if (oldTunables == null) inner else JsonObject(inner + ("tunables" to oldTunables))
        val v25 = JsonObject(mapOf("version" to JsonPrimitive(25), "state" to oldState)).toString()
        val result = SaveCodec.decode(v25)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(25, result.fromVersion)
        assertEquals(CookingTunables(), result.state.tunables.cooking)
        assertEquals(state, result.state)
    }
}
