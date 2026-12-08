package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.BIBINGKA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.HALO_HALO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK_BBQ
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PUTO_BUMBONG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.VEGETABLE_STEW
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-889 (D-904): the festival food carts, the snacks and the Refreshed boost. */
class FestivalFoodTest {
    private val fruitFair = GameDate(10) // Dry 10, Summer Fruit Fair
    private val christmas = GameDate(3 * GameDate.DAYS_PER_SEASON + 25) // Cool 25, Christmas Festival
    private val ordinary = GameDate(11)

    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    /** A farmer on [on] at [at] with ₱2,000 and 50 stamina, no storms. */
    private fun farmer(on: GameDate = fruitFair, at: Clock = Clock.at(12, 0)): GameState {
        val start = GameState.newFarmer(seed = 1)
        return start.copy(date = on, tunables = start.tunables.copy(stormTenthsPerSeason = emptyMap()))
            .withPlayer { it.copy(clock = at, cash = 2_000, stamina = 50) }
    }

    // The menu and its days

    @Test
    fun theSnacksAreInTheCatalogAsEatableSnacksThatKeepADay() {
        val expected = mapOf(HALO_HALO to 12, BIBINGKA to 10, PORK_BBQ to 15, PUTO_BUMBONG to 12)
        expected.forEach { (id, stamina) ->
            val item = Catalog.item(id)
            assertEquals(ItemCategory.SNACK, item.category)
            assertEquals(stamina, item.stamina)
            assertEquals(1, item.shelfDays)
            assertTrue(isFood(id) && isSnack(id))
        }
        assertFalse(isSnack(VEGETABLE_STEW))
        assertEquals(
            mapOf(HALO_HALO to 60L, BIBINGKA to 50L, PORK_BBQ to 80L, PUTO_BUMBONG to 60L),
            Balance.DEFAULT.festivalFood.menu,
        )
    }

    @Test
    fun theCartsSellOnFestivalDaysOnlyAndPutoBumbongOnlyAtChristmas() {
        assertEquals(mapOf(HALO_HALO to 60L, BIBINGKA to 50L, PORK_BBQ to 80L), farmer(fruitFair).snackMenu())
        assertEquals(
            mapOf(HALO_HALO to 60L, BIBINGKA to 50L, PORK_BBQ to 80L, PUTO_BUMBONG to 60L),
            farmer(christmas).snackMenu(),
        )
        assertEquals(Rejection.NotOnMenu(PUTO_BUMBONG), farmer(fruitFair).refused(Action.BuySnack(PUTO_BUMBONG)))
        assertEquals(1, farmer(christmas).act(Action.BuySnack(PUTO_BUMBONG)).player.inventory.count(PUTO_BUMBONG))

        assertTrue(farmer(ordinary).snackMenu().isEmpty())
        assertEquals(Rejection.NoFestivalToday, farmer(ordinary).refused(Action.BuySnack(HALO_HALO)))
        // Economy events off: no festival, so no carts.
        val off = farmer().let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        assertEquals(Rejection.NoFestivalToday, off.refused(Action.BuySnack(HALO_HALO)))
        assertEquals(Rejection.NotOnMenu(TOMATO), farmer().refused(Action.BuySnack(TOMATO)))
    }

    @Test
    fun theCartsKeepTheirHours() {
        val closed = Rejection.CartClosed(Clock.at(12, 0), Clock.at(21, 0))
        assertEquals(closed, farmer(at = Clock.at(11, 55)).refused(Action.BuySnack(HALO_HALO)))
        assertNull(farmer(at = Clock.at(12, 0)).refused(Action.BuySnack(HALO_HALO)))
        // The visit is an errand (10 minutes) that ends by 21:00.
        assertNull(farmer(at = Clock.at(20, 50)).refused(Action.BuySnack(HALO_HALO)))
        assertEquals(closed, farmer(at = Clock.at(20, 55)).refused(Action.BuySnack(HALO_HALO)))
    }

    @Test
    fun aTyphoonLandfallTakesTheCartsAwayButAPlainStormDoesNot() {
        val typhoon = Storm(StormStrength.TYPHOON, fruitFair, GameDate(8), 40)
        val superTyphoon = Storm(StormStrength.SUPER_TYPHOON, fruitFair, GameDate(8), 70)
        val storm = Storm(StormStrength.STORM, fruitFair, GameDate(8), 10)
        assertEquals(Rejection.NoFestivalToday, farmer().copy(stormToday = typhoon).refused(Action.BuySnack(BIBINGKA)))
        assertEquals(
            Rejection.NoFestivalToday,
            farmer().copy(stormToday = superTyphoon).refused(Action.BuySnack(BIBINGKA)),
        )
        assertNull(farmer().copy(stormToday = storm).refused(Action.BuySnack(BIBINGKA)))
    }

    @Test
    fun aSnackGoesIntoTheBagAtThePriceAfterInflationAsAMealSink() {
        val start = farmer().copy(priceIndexPermille = 1_040)
        assertEquals(62L, start.snackMenu()[HALO_HALO]) // 60 × 1.04 = 62.4
        val bought = start.act(Action.BuySnack(HALO_HALO, 3))
        assertEquals(2_000L - 3 * 62, bought.player.cash)
        assertEquals(3, bought.player.inventory.count(HALO_HALO))
        assertEquals(-186L, bought.player.flowsToday[MoneyFlow.MEALS])
        assertEquals(FlowClass.SINK, MoneyFlow.MEALS.flowClass)
        assertEquals(Clock.at(12, 10), bought.player.clock)
        assertEquals(50, bought.player.stamina)

        val poor = farmer().withPlayer { it.copy(cash = 100) }
        assertEquals(
            Rejection.NotEnoughCash(needed = 160, available = 100),
            poor.refused(Action.BuySnack(PORK_BBQ, 2)),
        )
        assertEquals(Rejection.InvalidQuantity(0), farmer().refused(Action.BuySnack(HALO_HALO, 0)))
    }

    // Refreshed

    @Test
    fun eatingASnackCountsAsAMealAndMakesYouRefreshedForThreeHours() {
        val ate = farmer().act(Action.BuySnack(HALO_HALO)).act(Action.Eat(HALO_HALO))
        assertEquals(62, ate.player.stamina) // 50 + 12
        assertEquals(1, ate.player.mealsToday)
        assertEquals(Boost(BoostKind.REFRESHED, Clock.at(15, 20)), ate.player.boost) // ate 12:10..12:20, + 3 h
        assertTrue(ate.player.refreshed())
        assertFalse(ate.player.copy(clock = Clock.at(15, 20)).refreshed())
        // A dish doesn't refresh.
        val stew = farmer().withPlayer { it.copy(inventory = it.inventory.add(VEGETABLE_STEW, 1, fruitFair)) }
        assertNull(stew.act(Action.Eat(VEGETABLE_STEW)).player.boost)
    }

    @Test
    fun anotherSnackRestartsTheBoostAndTheNightClearsIt() {
        val first = farmer().act(Action.BuySnack(BIBINGKA, 2)).act(Action.Eat(BIBINGKA))
        assertEquals(Clock.at(15, 20), first.player.boost?.until)
        val later = first.withPlayer { it.copy(clock = Clock.at(14, 0)) }.act(Action.Eat(BIBINGKA))
        assertEquals(Boost(BoostKind.REFRESHED, Clock.at(17, 10)), later.player.boost)
        // Late at night the boost runs to the day's end at most.
        val late = farmer(at = Clock.at(20, 50)).act(Action.BuySnack(BIBINGKA)).withPlayer {
            it.copy(clock = Clock.at(0, 30))
        }.act(Action.Eat(BIBINGKA))
        assertEquals(Clock(Clock.DAY_LENGTH), late.player.boost?.until)
        val morning = later.act(Action.Sleep)
        assertEquals(fruitFair.next(), morning.date)
        assertNull(morning.player.boost)
    }

    @Test
    fun refreshedTakesTenPercentOffRoundedDownNeverBelowOne() {
        val t = Balance.DEFAULT
        val fresh = farmer().player.copy(boost = Boost(BoostKind.REFRESHED, Clock.at(15, 0)))
        assertEquals(22, t.boostedStamina(fresh, 25)) // a shift: 22.5
        assertEquals(7, t.boostedStamina(fresh, 8)) // 7.2
        assertEquals(2, t.boostedStamina(fresh, 3)) // 2.7
        assertEquals(1, t.boostedStamina(fresh, 1)) // 0.9, never below 1
        assertEquals(0, t.boostedStamina(fresh, 0)) // a free action stays free
        // Not while the boost is over, nor without one.
        assertEquals(25, t.boostedStamina(fresh.copy(clock = Clock.at(15, 0)), 25))
        assertEquals(25, t.boostedStamina(farmer().player, 25))
    }

    @Test
    fun refreshedAppliesToEveryActionAfterTheWornToolRule() {
        fun plantStamina(hoe: HeldTool, refreshed: Boolean): Int {
            val state = farmer(at = Clock.at(13, 0)).withPlayer {
                it.copy(
                    tools = mapOf(Tool.HOE to hoe),
                    boost = Boost(BoostKind.REFRESHED, Clock.at(15, 0)).takeIf { refreshed },
                )
            }
            return state.player.stamina - state.act(Action.Plant(0, TOMATO)).player.stamina
        }
        assertEquals(3, plantStamina(HeldTool(), refreshed = false))
        assertEquals(2, plantStamina(HeldTool(), refreshed = true)) // 3 × 0.9 = 2.7
        assertEquals(4, plantStamina(HeldTool(condition = 40), refreshed = false)) // worn: 3.6 → 4
        assertEquals(3, plantStamina(HeldTool(condition = 40), refreshed = true)) // then 4 × 0.9 = 3.6 → 3
        assertEquals(1, plantStamina(HeldTool(tier = 2), refreshed = true)) // 2 × 0.9 = 1.8 → 1
        // The pre-checks that name a stamina need read the boosted cost too.
        val tired = farmer().withPlayer {
            it.copy(stamina = 9, boost = Boost(BoostKind.REFRESHED, Clock.at(15, 0)))
        }
        assertEquals(9, Balance.DEFAULT.boostedStamina(tired.player, 10)) // a played contest's 10
    }

    // Gifts

    @Test
    fun everyVillagerLikesASnackUnlessTheirTastesSayOtherwise() {
        Villagers.ALL.forEach { villager ->
            val own = VillagerTastes.of(villager.id)
            val expected = when {
                own.loves.any { it.matches(HALO_HALO, Quality.NORMAL) } -> GiftReaction.LOVED
                own.dislikes.any { it.matches(HALO_HALO, Quality.NORMAL) } -> GiftReaction.DISLIKED
                else -> GiftReaction.LIKED
            }
            assertEquals(expected, reactionTo(villager, HALO_HALO), villager.id)
        }
        assertEquals(GiftReaction.LIKED, reactionTo(Villagers.byId("pilar")!!, PORK_BBQ))
        // A tomato stays neutral for someone without tastes for it.
        assertEquals(GiftReaction.NEUTRAL, reactionTo(Villagers.byId("joy")!!, TOMATO))
    }

    // Save

    @Test
    fun aRefreshedPlayerRoundTripsAndAVersion27SaveLoadsWithNoBoost() {
        assertEquals(29, SaveCodec.CURRENT_VERSION)
        val refreshed = farmer().act(Action.BuySnack(HALO_HALO)).act(Action.Eat(HALO_HALO))
        val again = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(refreshed))).state
        assertEquals(refreshed, again)

        val plain = farmer()
        // As version 27 wrote it: no `festivalFood` tunables, no players' `boost`.
        val root = Json.parseToJsonElement(SaveCodec.encode(plain)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "festivalFood")
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "boost") })
        val old = JsonObject(
            root + ("version" to JsonPrimitive(27)) +
                ("state" to JsonObject(state + ("tunables" to tunables) + ("players" to players))),
        ).toString()
        assertFalse("festivalFood" in old || "\"boost\"" in old)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(27, loaded.fromVersion)
        assertEquals(plain, loaded.state)
        assertEquals(Balance.DEFAULT.festivalFood, loaded.state.tunables.festivalFood)
    }
}
