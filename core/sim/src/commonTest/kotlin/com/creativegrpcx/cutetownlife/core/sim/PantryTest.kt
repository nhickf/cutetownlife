package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.BIBINGKA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COCONUT_MILK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CRAB
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FRIED_EGG_RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.ROUND_SCAD
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SEAFOOD_PLATTER
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SQUID
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SUGAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SWEET_RICE_CAKE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * CTL-924 (DECISIONS 2026-12-09): the sweet rice cake and the seafood platter, the cooperative's pantry (coconut milk,
 * sugar), the tastes that go with them and the save that adds the two recipes to an older world.
 */
class PantryTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private val today = GameDate(5)

    /** Cooking XP at the first point of [level]. */
    private fun cookingAt(level: Int): Map<Skill, Long> =
        mapOf(Skill.COOKING to Balance.XP_FOR_LEVEL[level - 1] * 1_000)

    /** Day 5, 12:00, 80 stamina, Cooking [level], a kitchen counter placed and an empty bag. */
    private fun kitchen(level: Int) = GameState.newFarmer(seed = 1).copy(date = today).withPlayer {
        it.copy(
            clock = Clock.at(12, 0),
            stamina = 80,
            inventory = Inventory(),
            skillMilliXp = cookingAt(level),
            furniture = it.furniture.copy(placed = it.furniture.placed + Placement(KITCHEN_COUNTER, 3, 4)),
        )
    }

    private fun GameState.holding(vararg items: Pair<String, Long>, quality: Quality = Quality.NORMAL) = withPlayer {
        it.copy(inventory = items.fold(it.inventory) { inv, (id, n) -> inv.add(id, n, today, quality) })
    }

    /** A farmer at the cooperative at 09:00 (its hours). */
    private val coop = GameState.newFarmer(seed = 1).withPlayer { it.copy(clock = Clock.at(9, 0)) }

    @Test
    fun theCatalogRowsAreTheDecision() {
        val cake = Catalog.item(SWEET_RICE_CAKE)
        assertEquals(ItemCategory.DISH, cake.category)
        assertEquals(listOf(120, 20, 3), listOf(cake.basePrice, cake.stamina, cake.shelfDays))
        val platter = Catalog.item(SEAFOOD_PLATTER)
        assertEquals(ItemCategory.DISH, platter.category)
        assertEquals(listOf(900, 50, 1), listOf(platter.basePrice, platter.stamina, platter.shelfDays))
        val milk = Catalog.item(COCONUT_MILK)
        assertEquals(ItemCategory.PANTRY, milk.category)
        assertEquals(ItemUnit.PIECE, milk.unit) // a can
        assertEquals(listOf(30, 5), listOf(milk.basePrice, milk.shelfDays))
        val sugar = Catalog.item(SUGAR)
        assertEquals(ItemCategory.PANTRY, sugar.category)
        assertEquals(ItemUnit.KG, sugar.unit)
        assertEquals(listOf(20, 60), listOf(sugar.basePrice, sugar.shelfDays))
        assertEquals(listOf(COCONUT_MILK, SUGAR), pantryGoods.map { it.id })
    }

    @Test
    fun theTwoRecipesAreTheTicketsTable() {
        fun one(id: String) = Ingredient(listOf(id), 1)
        assertEquals(
            mapOf(
                SWEET_RICE_CAKE to Recipe(SWEET_RICE_CAKE, listOf(one(RICE), one(COCONUT_MILK), one(SUGAR)), 4, 4),
                SEAFOOD_PLATTER to Recipe(SEAFOOD_PLATTER, listOf(one(SQUID), one(CRAB), one(ROUND_SCAD)), 2, 6),
            ),
            Balance.DEFAULT.cooking.recipes.filterKeys { it == SWEET_RICE_CAKE || it == SEAFOOD_PLATTER },
        )
        // The sprint 10 five, these two and CTL-930's whole roast pig.
        assertEquals(8, Balance.DEFAULT.cooking.recipes.size)
    }

    @Test
    fun theSweetRiceCakeCooksFromRiceCoconutMilkAndSugar() {
        val start = kitchen(level = 4).holding(RICE to 2, COCONUT_MILK to 1, SUGAR to 1)
        val cooked = start.act(Action.Cook(SWEET_RICE_CAKE))
        val bag = cooked.player.inventory
        assertEquals(4L, bag.count(SWEET_RICE_CAKE))
        assertEquals(listOf(1L, 0L, 0L), listOf(bag.count(RICE), bag.count(COCONUT_MILK), bag.count(SUGAR)))
        // Batch time and stamina as every recipe; 10 Cooking XP a portion (a farmer: no core bonus).
        assertEquals(Clock.at(12, 30), cooked.player.clock)
        assertEquals(75, cooked.player.stamina)
        assertEquals(start.player.xp(Skill.COOKING) + 40, cooked.player.xp(Skill.COOKING))
        // Sugar alone doesn't make it.
        assertEquals(
            Rejection.MissingIngredients(SWEET_RICE_CAKE),
            kitchen(level = 4).holding(RICE to 1, SUGAR to 1).refused(Action.Cook(SWEET_RICE_CAKE)),
        )
    }

    @Test
    fun theSeafoodPlatterCooksFromSquidCrabAndRoundScad() {
        val cooked = kitchen(level = 6).holding(SQUID to 2, CRAB to 2, ROUND_SCAD to 2)
            .act(Action.Cook(SEAFOOD_PLATTER, batches = 2))
        val bag = cooked.player.inventory
        assertEquals(4L, bag.count(SEAFOOD_PLATTER))
        assertEquals(listOf(0L, 0L, 0L), listOf(bag.count(SQUID), bag.count(CRAB), bag.count(ROUND_SCAD)))
        assertEquals(Clock.at(13, 0), cooked.player.clock)
        // Round scad is the only fish its line takes: no stand-in for any of the three.
        assertEquals(
            Rejection.MissingIngredients(SEAFOOD_PLATTER),
            kitchen(level = 6).holding(SQUID to 1, CRAB to 1, TILAPIA to 1).refused(Action.Cook(SEAFOOD_PLATTER)),
        )
    }

    @Test
    fun bothRefuseBelowTheirLevel() {
        val cake = kitchen(level = 3).holding(RICE to 1, COCONUT_MILK to 1, SUGAR to 1)
        assertEquals(Rejection.RecipeLocked(4), cake.refused(Action.Cook(SWEET_RICE_CAKE)))
        val platter = kitchen(level = 5).holding(SQUID to 1, CRAB to 1, ROUND_SCAD to 1)
        assertEquals(Rejection.RecipeLocked(6), platter.refused(Action.Cook(SEAFOOD_PLATTER)))
        assertNull(
            kitchen(level = 6).holding(SQUID to 1, CRAB to 1, ROUND_SCAD to 1).refused(Action.Cook(SEAFOOD_PLATTER)),
        )
    }

    @Test
    fun pantryGoodsAtTheCooperative() {
        val bought = coop.act(Action.BuyPantry(COCONUT_MILK, 2))
        val player = bought.player
        assertEquals(coop.player.cash - 60L, player.cash)
        assertEquals(2L, player.inventory.count(COCONUT_MILK))
        assertEquals(coop.date, player.inventory.batches.getValue(COCONUT_MILK).single().acquiredOn)
        assertEquals(-60L, player.flowsToday[MoneyFlow.PANTRY])
        assertEquals(FlowClass.SINK, MoneyFlow.PANTRY.flowClass)
        assertEquals(coop.player.clock + Balance.DEFAULT.errandCost.minutes, player.clock)
        // Sugar by the kg, after inflation (₱20 × 1.1 = ₱22).
        val dearer = coop.copy(priceIndexPermille = 1_100).act(Action.BuyPantry(SUGAR, 3))
        assertEquals(coop.player.cash - 66L, dearer.player.cash)
        assertEquals(22L, coop.copy(priceIndexPermille = 1_100).pantryPrice(SUGAR))
    }

    @Test
    fun buyPantrysRefusals() {
        assertEquals(Rejection.NotOnMenu(RICE), coop.refused(Action.BuyPantry(RICE, 1)))
        assertEquals(Rejection.NotOnMenu(SWEET_RICE_CAKE), coop.refused(Action.BuyPantry(SWEET_RICE_CAKE, 1)))
        assertEquals(Rejection.InvalidQuantity(0), coop.refused(Action.BuyPantry(SUGAR, 0)))
        val closed = coop.withPlayer { it.copy(clock = Clock.at(5, 0)) }
        assertEquals(Rejection.CooperativeClosed, closed.refused(Action.BuyPantry(SUGAR, 1)))
        val poor = coop.withPlayer { it.copy(cash = 50) }
        assertEquals(
            Rejection.NotEnoughCash(needed = 60, available = 50),
            poor.refused(Action.BuyPantry(COCONUT_MILK, 2)),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 60, available = 50),
            coop.pantryRefusal(poor.player, COCONUT_MILK, 2),
        )
        assertNull(coop.pantryRefusal(coop.player, COCONUT_MILK, 2))
    }

    @Test
    fun pantryGoodsAreNeverTraded() {
        val demand = Balance.DEFAULT.villageDemand
        listOf(COCONUT_MILK, SUGAR).forEach { id ->
            assertFalse(id in demand, id)
            assertFalse(id in Wholesale.goods(Balance.DEFAULT), id)
        }
        val holding = coop.holding(SUGAR to 5)
        assertEquals(Rejection.NotTraded(SUGAR), holding.refused(Action.PostOrder(SUGAR, 5, 20, 3)))
        assertEquals(
            Rejection.NotTraded(COCONUT_MILK),
            coop.refused(Action.PostOrder(COCONUT_MILK, 1, 30, 3, OrderSide.BUY)),
        )
    }

    @Test
    fun pantryGoodsCanBeStoredAndGiven() {
        val holding = coop.holding(SUGAR to 3, COCONUT_MILK to 1)
        val stored = holding.act(Action.StoreItems(SUGAR, Quality.NORMAL, 2))
        assertEquals(2L, stored.player.storage.count(SUGAR))
        assertEquals(1L, stored.player.inventory.count(SUGAR))
        // A neutral gift unless a taste says otherwise.
        assertFalse(cantGive(SUGAR))
        Villagers.ALL.forEach { villager ->
            assertEquals(GiftReaction.NEUTRAL, reactionTo(villager, SUGAR), villager.id)
            assertEquals(GiftReaction.NEUTRAL, reactionTo(villager, COCONUT_MILK), villager.id)
        }
        val given = holding.act(Action.GiveGift("pilar", COCONUT_MILK))
        assertEquals(0L, given.player.inventory.count(COCONUT_MILK))
    }

    @Test
    fun theSweetRiceCakesTastes() {
        fun reaction(id: String) = reactionTo(Villagers.byId(id)!!, SWEET_RICE_CAKE)
        assertEquals(GiftReaction.LOVED, reaction("pilar"))
        assertEquals(GiftReaction.LOVED, reaction("rosa"))
        assertEquals(GiftReaction.DISLIKED, reaction("tomas"))
        assertEquals(GiftReaction.LIKED, reaction("joy"))
        // Pilar's rice stand-in is a like now; Rosa keeps bibingka as a like.
        assertEquals(GiftReaction.LIKED, reactionTo(Villagers.byId("pilar")!!, RICE))
        assertEquals(GiftReaction.LIKED, reactionTo(Villagers.byId("rosa")!!, BIBINGKA))
        // The festival favorite: every other villager likes it, even one who likes no dish (Teddy, Ben).
        Villagers.ALL.filter { it.id !in setOf("pilar", "rosa", "tomas") }.forEach {
            assertEquals(GiftReaction.LIKED, reaction(it.id), it.id)
        }
        // The seafood platter is just a dish: Ben likes no dish, so it's neutral to him.
        assertEquals(GiftReaction.NEUTRAL, reactionTo(Villagers.byId("ben")!!, SEAFOOD_PLATTER))
    }

    /** [played] as a version 37 save wrote it: the cooking recipes without CTL-924's two. */
    private fun asVersion37(played: GameState, recipes: (JsonObject) -> JsonObject): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val cooking = tunables.getValue("cooking").jsonObject
        val older = JsonObject(cooking + ("recipes" to recipes(cooking.getValue("recipes").jsonObject)))
        val olderState = JsonObject(state + ("tunables" to JsonObject(tunables + ("cooking" to older))))
        return JsonObject(mapOf("version" to JsonPrimitive(37), "state" to olderState)).toString()
    }

    @Test
    fun aVersion37SaveGetsTheTwoRecipes() {
        assertEquals(71, SaveCodec.CURRENT_VERSION)
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        val result = SaveCodec.decode(asVersion37(played) { JsonObject(it - setOf(SWEET_RICE_CAKE, SEAFOOD_PLATTER)) })
        assertIs<DecodeResult.Ok>(result)
        assertEquals(37, result.fromVersion)
        assertEquals(played, result.state)
    }

    @Test
    fun aVersion37SaveKeepsItsOwnRecipes() {
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        // A what-if that cooked fried egg rice with 5 eggs, and its own sweet rice cake: both stay.
        val fiveEggs = Recipe(FRIED_EGG_RICE, listOf(Ingredient(listOf(RICE), 1), Ingredient(listOf(EGG), 5)), 3, 1)
        val ownCake = Recipe(SWEET_RICE_CAKE, listOf(Ingredient(listOf(RICE), 2)), 2, 1)
        val json = Json { encodeDefaults = true }
        val result = SaveCodec.decode(
            asVersion37(played) {
                JsonObject(
                    it - SEAFOOD_PLATTER +
                        (FRIED_EGG_RICE to json.encodeToJsonElement(Recipe.serializer(), fiveEggs)) +
                        (SWEET_RICE_CAKE to json.encodeToJsonElement(Recipe.serializer(), ownCake)),
                )
            },
        )
        assertIs<DecodeResult.Ok>(result)
        val recipes = result.state.tunables.cooking.recipes
        assertEquals(fiveEggs, recipes[FRIED_EGG_RICE])
        assertEquals(ownCake, recipes[SWEET_RICE_CAKE])
        assertEquals(CookingTunables.PANTRY_RECIPES[SEAFOOD_PLATTER], recipes[SEAFOOD_PLATTER])
        // A current world passes through the migration unchanged.
        val state = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject.getValue("state").jsonObject
        assertEquals(state, SaveCodec.pantry(state))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
    }
}
