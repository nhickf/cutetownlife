package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.BRAISED_PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CARROT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.WHOLE_ROAST_PIG
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-930 (DECISIONS 2026-12-09): the whole roast pig, cooked at home and sold only at festival stalls. */
class RoastPigTest {
    private val fiesta = GameDate(22) // Dry 22, Village Fiesta
    private val neighborsDay = GameDate(76) // Typhoon 20, Neighbors' Day

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.with(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** Cooking 8 is 20,000 XP; 19,999 is still Cooking 7. */
    private fun cookingXp(level: Int): Long = Balance.XP_FOR_LEVEL[level - 1] * 1_000L

    /**
     * Farmer "p1" on [on] at [clock] with [stamina], Cooking [level], a kitchen counter placed and [pork] kg of pork
     * bought that day; ₱2,000; no storms.
     */
    private fun kitchen(
        on: GameDate = GameDate(5),
        clock: Clock = Clock.at(8, 0),
        stamina: Int = 80,
        level: Int = 8,
        pork: Long = 12,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(date = on, tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap())).with {
            it.copy(
                clock = clock,
                stamina = stamina,
                cash = 2_000,
                inventory = Inventory().add(PORK, pork, on),
                skillMilliXp = mapOf(Skill.COOKING to cookingXp(level)),
                furniture = it.furniture.copy(placed = it.furniture.placed + Placement(KITCHEN_COUNTER, 3, 4)),
            )
        }
    }

    // The item and the recipe

    @Test
    fun theRoastPigIsTheTicketsItem() {
        val pig = Catalog.item(WHOLE_ROAST_PIG)
        assertEquals(ItemCategory.ROAST, pig.category)
        assertEquals(ItemUnit.PIECE, pig.unit)
        assertEquals(6_000, pig.basePrice)
        assertEquals(1, pig.shelfDays)
        assertNull(pig.stamina)
        assertEquals(FestivalStallTunables.WHOLE_ROAST_PIG, WHOLE_ROAST_PIG)
    }

    @Test
    fun theRecipeIsTwelveKgOfPorkAtCooking8InOneFourHourBatch() {
        val recipe = Balance.DEFAULT.cooking.recipes.getValue(WHOLE_ROAST_PIG)
        assertEquals(
            Recipe(
                WHOLE_ROAST_PIG,
                listOf(Ingredient(listOf(PORK), 12)),
                portions = 1,
                level = 8,
                maxBatches = 1,
                minutes = 240,
                stamina = 20,
            ),
            recipe,
        )
        // The other recipes keep the cooking tunables' 30 min and 5 stamina, and no cap.
        val c = Balance.DEFAULT.cooking
        (c.recipes - WHOLE_ROAST_PIG).values.forEach {
            assertEquals(listOf(30, 5), listOf(c.minutesOf(it), c.staminaOf(it)), it.dish)
            assertNull(it.maxBatches, it.dish)
        }
        assertEquals(listOf(240, 20), listOf(c.minutesOf(recipe), c.staminaOf(recipe)))
        // 12 kg pork at the catalog price is ₱4,080; the pig's ₱6,000 is about ₱1,900 more.
        assertEquals(4_080, 12 * Catalog.item(PORK).basePrice)
    }

    @Test
    fun cooking8RoastsThePigInFourHoursFor20Stamina() {
        val cooked = kitchen().act(Action.Cook(WHOLE_ROAST_PIG))
        val p = cooked.p()
        assertEquals(mapOf(WHOLE_ROAST_PIG to 1L), p.inventory.totals)
        assertEquals(Clock.at(12, 0), p.clock)
        assertEquals(60, p.stamina)
        // One portion's Cooking XP.
        assertEquals(cookingXp(8) + Balance.DEFAULT.cooking.xpPerPortion * 1_000, p.skillMilliXp[Skill.COOKING])
    }

    @Test
    fun cooking7IsRefusedAndOnlyOneBatchAtATime() {
        assertEquals(Rejection.RecipeLocked(8), kitchen(level = 7).refused(Action.Cook(WHOLE_ROAST_PIG)))
        assertEquals(
            Rejection.InvalidQuantity(2),
            kitchen(pork = 24).refused(Action.Cook(WHOLE_ROAST_PIG, batches = 2)),
        )
        assertEquals(
            Rejection.MissingIngredients(WHOLE_ROAST_PIG),
            kitchen(pork = 11).refused(Action.Cook(WHOLE_ROAST_PIG)),
        )
        // Another recipe still cooks several batches.
        val braised = kitchen(pork = 4).with { it.copy(inventory = it.inventory.add(CARROT, 2, GameDate(5))) }
        assertEquals(mapOf(BRAISED_PORK to 6L), braised.act(Action.Cook(BRAISED_PORK, 2)).p().inventory.totals)
    }

    @Test
    fun theClockAndStaminaRulesCoverFourHours() {
        assertEquals(Rejection.TooTired(20, 19), kitchen(stamina = 19).refused(Action.Cook(WHOLE_ROAST_PIG)))
        val late = kitchen(clock = Clock.at(22, 30))
        val endsAt = late.p().clock.minutes + 240
        assertTrue(endsAt > Clock.DAY_LENGTH)
        assertEquals(Rejection.TooLate(endsAt), late.refused(Action.Cook(WHOLE_ROAST_PIG)))
        // A Refreshed cook spends 10% less: 18.
        val refreshed = kitchen().with { it.copy(boost = Boost(BoostKind.REFRESHED, Clock.at(15, 0))) }
        assertEquals(62, refreshed.act(Action.Cook(WHOLE_ROAST_PIG)).p().stamina)
    }

    @Test
    fun itIsNotEaten() {
        val roasted = kitchen().act(Action.Cook(WHOLE_ROAST_PIG))
        assertFalse(isFood(WHOLE_ROAST_PIG))
        assertEquals(Rejection.NotFood(WHOLE_ROAST_PIG), roasted.refused(Action.Eat(WHOLE_ROAST_PIG)))
    }

    // Selling

    @Test
    fun itIsNeverTradedButAFestivalStallTakesIt() {
        val t = Balance.DEFAULT
        assertFalse(WHOLE_ROAST_PIG in t.villageDemand)
        assertFalse(WHOLE_ROAST_PIG in Wholesale.goods(t))
        assertTrue(t.festivalSellable(WHOLE_ROAST_PIG))
        val holding = kitchen().with { it.copy(inventory = it.inventory.add(WHOLE_ROAST_PIG, 1, GameDate(5))) }
        assertEquals(
            Rejection.NotTraded(WHOLE_ROAST_PIG),
            holding.refused(Action.PostOrder(WHOLE_ROAST_PIG, 1, 6_000, 3)),
        )
        assertEquals(Rejection.NotTraded(WHOLE_ROAST_PIG), holding.refused(Action.SellWholesale(WHOLE_ROAST_PIG, 1)))
    }

    /** "p1" with [pigs] roast pigs made [on], a festival stall rented and the pigs stocked at [tier]; the night's sale. */
    private fun soldAt(on: GameDate, pigs: Long, tier: Tier = Tier.FAIR): StallSale {
        val evening = kitchen(on = on, clock = Clock.at(12, 0))
            .with { it.copy(inventory = it.inventory.add(WHOLE_ROAST_PIG, pigs, on)) }
            .act(Action.RentFestivalStall(0))
            .act(Action.StockFestivalStall(WHOLE_ROAST_PIG, pigs, tier))
        val night = evening.act(Action.Sleep)
        return night.lastNight!!.players.single { it.playerId == "p1" }.festivalSales.single()
    }

    @Test
    fun aFestivalStallSellsTwoAFestivalAndFourAtTheFiestaAtTheCatalogPrice() {
        val fiestaSale = soldAt(fiesta, pigs = 5)
        assertEquals(4L, fiestaSale.sold)
        assertTrue(fiestaSale.festival)
        // Fair tier: ₱6,000 each, the stall's 2% tax.
        assertEquals(24_000L, fiestaSale.income)
        assertEquals(480L, fiestaSale.tax)
        val other = soldAt(neighborsDay, pigs = 3)
        assertEquals(2L, other.sold)
        assertEquals(12_000L, other.income)
        // One pig at the Fiesta: ₱6,000 less ₱120 tax, ₱1,800 more than the ₱4,080 of pork it took.
        val one = soldAt(fiesta, pigs = 1)
        assertEquals(5_880L, one.income - one.tax)
        // Premium: 115%.
        assertEquals(6_900L, soldAt(fiesta, pigs = 1, Tier.PREMIUM).income)
    }

    // Gifts

    @Test
    fun benAndMelLoveItAndEveryoneElseLikesIt() {
        Villagers.ALL.forEach { villager ->
            val expected = if (villager.id in setOf("ben", "mel")) GiftReaction.LOVED else GiftReaction.LIKED
            assertEquals(expected, reactionTo(villager, WHOLE_ROAST_PIG), villager.id)
        }
        assertEquals(GiftReaction.LIKED, childReactionTo(WHOLE_ROAST_PIG))
        assertFalse(cantGive(WHOLE_ROAST_PIG))
    }

    // Save

    /** [played] as a version 40 save wrote it: its cooking recipes changed by [recipes]. */
    private fun asVersion40(played: GameState, recipes: (JsonObject) -> JsonObject): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val cooking = tunables.getValue("cooking").jsonObject
        val older = JsonObject(cooking + ("recipes" to recipes(cooking.getValue("recipes").jsonObject)))
        val olderState = JsonObject(state + ("tunables" to JsonObject(tunables + ("cooking" to older))))
        return JsonObject(mapOf("version" to JsonPrimitive(40), "state" to olderState)).toString()
    }

    @Test
    fun aVersion40SaveGetsTheRoastPigsRecipe() {
        assertEquals(84, SaveCodec.CURRENT_VERSION)
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        val result = SaveCodec.decode(asVersion40(played) { JsonObject(it - WHOLE_ROAST_PIG) })
        assertIs<DecodeResult.Ok>(result)
        assertEquals(40, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(
            CookingTunables.ROAST_RECIPES.getValue(WHOLE_ROAST_PIG),
            result.state.tunables.cooking.recipes[WHOLE_ROAST_PIG],
        )
    }

    @Test
    fun aVersion40SaveKeepsItsOwnRecipes() {
        val played = reduce(GameState.newFarmer(seed = 5), Action.Sleep).state
        // A what-if roast pig of 10 kg at Cooking 6 stays as it was saved.
        val own = Recipe(WHOLE_ROAST_PIG, listOf(Ingredient(listOf(PORK), 10)), 1, 6)
        val json = Json { encodeDefaults = true }
        val result = SaveCodec.decode(
            asVersion40(played) {
                JsonObject(it + (WHOLE_ROAST_PIG to json.encodeToJsonElement(Recipe.serializer(), own)))
            },
        )
        val recipes = assertIs<DecodeResult.Ok>(result).state.tunables.cooking.recipes
        assertEquals(own, recipes[WHOLE_ROAST_PIG])
        assertEquals(Balance.DEFAULT.cooking.recipes - WHOLE_ROAST_PIG, recipes - WHOLE_ROAST_PIG)
        // A current world passes through the migration unchanged and round-trips.
        val state = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject.getValue("state").jsonObject
        assertEquals(state, SaveCodec.roastPig(state))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
    }
}
