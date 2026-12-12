package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * CTL-971: the young adult's choice: [Action.ChooseFuture] and its refusals, the helper's full chore after the
 * spouse's and the teens', moving out (population and its ceiling, reputation, the notice, the bed, the refusals), the
 * season's letter, starting a family counting only children at home, and the save.
 */
class YoungAdultTest {
    private fun GameState.p(): Player = players.first { it.id == "p1" }

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == "p1") change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    private fun GameState.calm() = copy(
        forecast = emptyList(),
        tunables = tunables.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { 0 },
        ),
    )

    private fun Player.married() = copy(
        spouse = Spouse("ivy", since = GameDate(1), ring = RingTier.SIMPLE, movedIn = true),
        friendship = friendship + ("ivy" to Friendship(points = 1_000, met = true, married = true)),
    )

    /** A child of [age] years on day 1 (arrived then): 0 a baby, 1 a child, 2 a teen, 3 a young adult. */
    private fun kid(n: Int, age: Int, name: String) =
        Child("child-$n", name, Pronoun.SHE, GameDate(1), adopted = age > 0, ageAtArrival = age)

    private val baby = kid(1, 0, "Tala")
    private val teen = kid(3, 2, "Nico")
    private val grown = kid(4, 3, "Ana")

    /** A married farmer on [day] at [clock] with [children]. */
    private fun home(day: Int = 6, clock: Clock = Clock.at(9, 0), vararg children: Child) =
        GameState.newFarmer(seed = 1).calm().copy(date = GameDate(day)).withPlayer {
            it.married().copy(clock = clock, family = Family(children.toList()))
        }

    private fun GameState.kid(id: String): Child = p().family.children.first { it.id == id }

    private fun growing() = Plot.Growing(
        ItemIds.TOMATO,
        daysGrown = 0,
        wateredToday = false,
        daysNeeded = 100,
        yieldUnits = 10,
        regrowsLeft = 0,
    )

    /** [home] with six growing plots; married when [married]. */
    private fun farm(married: Boolean = true, vararg children: Child) = home(6, Clock.at(9, 0), *children).withPlayer {
        val p = it.copy(plots = List(6) { growing() })
        if (married) p else p.copy(spouse = null)
    }

    @Test
    fun theNewFamilyNumbers() {
        val family = Balance.DEFAULT.family
        assertEquals(2, family.ownLifeReputation)
        assertEquals(300, family.letterPesos)
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
    }

    @Test
    fun choosingIsRefusedInOrder() {
        val state = home(children = arrayOf(teen, grown))
        assertEquals(Rejection.NoSuchChild("child-9"), state.refused(Action.ChooseFuture("child-9", Future.HELPER)))
        assertEquals(Rejection.NotYoungAdult("child-3"), state.refused(Action.ChooseFuture("child-3", Future.HELPER)))
        val chosen = state.act(Action.ChooseFuture("child-4", Future.HELPER))
        assertEquals(Future.HELPER, chosen.kid("child-4").future)
        assertEquals(
            Rejection.AlreadyChosen("child-4"),
            chosen.refused(Action.ChooseFuture("child-4", Future.OWN_LIFE)),
        )
        // No clock, stamina or money.
        assertEquals(state.p().clock, chosen.p().clock)
        assertEquals(state.p().stamina, chosen.p().stamina)
        assertEquals(state.p().cash, chosen.p().cash)
    }

    @Test
    fun anUnchosenYoungAdultStaysHomeAndMayBeAskedAnyDay() {
        val later = home(children = arrayOf(grown)).act(Action.Sleep).act(Action.Sleep)
        assertNull(later.kid("child-4").future)
        assertFalse(later.kid("child-4").movedOut)
        // Still at home: talk works; no chore before a choice.
        later.act(Action.Talk("child-4"))
        assertEquals(
            Rejection.NotATeen("child-4"),
            later.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-4")),
        )
        assertEquals(Future.OWN_LIFE, later.act(Action.ChooseFuture("child-4", Future.OWN_LIFE)).kid("child-4").future)
    }

    @Test
    fun aHelperDoesEveryPlotLeftAfterTheSpouseAndTheTeens() {
        // No spouse chore: the teen takes half of 6 (3), the helper all 3 left.
        val asked = farm(married = false, teen, grown)
            .act(Action.ChooseFuture("child-4", Future.HELPER))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-4"))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-3"))
        val morning = asked.act(Action.Sleep).p()
        assertEquals(6, morning.plots.count { it is Plot.Growing && it.wateredToday })
        assertEquals(
            listOf(
                ChoreResult(Chore.WATER_CROPS, done = 3, childId = "child-3"),
                ChoreResult(Chore.WATER_CROPS, done = 3, childId = "child-4"),
            ),
            morning.morning!!.teenChores,
        )
        // No pay, no XP.
        assertEquals(asked.p().cash, morning.cash)
        // Alone, a helper does every plot.
        val alone = farm(married = false, grown)
            .act(Action.ChooseFuture("child-4", Future.HELPER))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-4"))
            .act(Action.Sleep).p()
        assertEquals(listOf(ChoreResult(Chore.WATER_CROPS, 6, childId = "child-4")), alone.morning!!.teenChores)
        // After the spouse's same chore, nothing is left.
        val withSpouse = farm(married = true, grown)
            .act(Action.ChooseFuture("child-4", Future.HELPER))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-4"))
            .act(Action.Sleep).p().morning!!
        assertEquals(ChoreResult(Chore.WATER_CROPS, done = 6), withSpouse.chore)
        assertEquals(listOf(ChoreResult(Chore.WATER_CROPS, 0, childId = "child-4")), withSpouse.teenChores)
    }

    @Test
    fun aHelperFeedsEveryHungryAnimal() {
        val herd = (1..3).map { Animal(id = it, kind = AnimalKind.CHICKEN) }
        val morning = farm(married = false, grown)
            .withPlayer { it.copy(animals = herd, feedGrams = 10_000) }
            .act(Action.ChooseFuture("child-4", Future.HELPER))
            .act(Action.SetChore(Chore.FEED_ANIMALS, everyDay = true, childId = "child-4"))
            .act(Action.Sleep).p()
        assertTrue(morning.animals.all { it.fedToday })
        assertEquals(listOf(ChoreResult(Chore.FEED_ANIMALS, 3, childId = "child-4")), morning.morning!!.teenChores)
    }

    @Test
    fun aHelperKeepsTalksAndGifts() {
        val helper = home(children = arrayOf(grown)).act(Action.ChooseFuture("child-4", Future.HELPER))
            .act(Action.Sleep)
        val gifted = helper.withPlayer { it.copy(inventory = it.inventory.add(ItemIds.TOMATO, 1, helper.date)) }
        assertFalse(helper.kid("child-4").movedOut)
        helper.act(Action.Talk("child-4"))
        gifted.act(Action.GiveGift("child-4", ItemIds.TOMATO, Quality.NORMAL))
    }

    @Test
    fun ownLifeMovesOutTheNightAfter() {
        val chosen = home(children = arrayOf(grown.copy(chore = Chore.WATER_CROPS, choreEveryDay = true)))
            .act(Action.ChooseFuture("child-4", Future.OWN_LIFE))
        // Still home until the night.
        assertFalse(chosen.kid("child-4").movedOut)
        val before = chosen.p().reputation
        val population = chosen.population
        val after = chosen.act(Action.Sleep)
        val child = after.kid("child-4")
        assertEquals(7, child.movedOutOn)
        assertTrue(child.movedOut)
        assertNull(child.chore)
        assertEquals(population + 1, after.population)
        assertEquals(before + 2, after.p().reputation)
        assertEquals(
            Notice(7, NoticeFrom.FAMILY, NoticeKind.MOVED_OUT, listOf("child-4", "Ana")),
            after.p().inbox.single { it.kind == NoticeKind.MOVED_OUT },
        )
        assertTrue(after.p().family.atHome.isEmpty())
        // Only once: the next night changes nothing.
        val later = after.act(Action.Sleep)
        assertEquals(7, later.kid("child-4").movedOutOn)
        assertEquals(after.p().reputation, later.p().reputation)
        assertEquals(1, later.p().inbox.count { it.kind == NoticeKind.MOVED_OUT })
    }

    @Test
    fun movingOutNeverPassesTheVillageCeiling() {
        val full = home(children = arrayOf(grown)).act(Action.ChooseFuture("child-4", Future.OWN_LIFE))
        val ceiling = full.villageCeiling
        val after = full.copy(population = ceiling).act(Action.Sleep)
        assertTrue(after.kid("child-4").movedOut)
        assertTrue(after.population <= maxOf(ceiling, after.villageCeiling), "${after.population} > $ceiling")
        // The reputation still comes.
        assertEquals(full.p().reputation + 2, after.p().reputation)
    }

    @Test
    fun aMovedOutChildRefusesTalksGiftsTeachingAndChores() {
        val gone = home(children = arrayOf(grown)).act(Action.ChooseFuture("child-4", Future.OWN_LIFE))
            .act(Action.Sleep)
            .withPlayer {
                it.copy(
                    inventory = it.inventory.add(ItemIds.TOMATO, 1, GameDate(7)),
                    skillMilliXp = mapOf(Skill.FARMING to 120_000L),
                )
            }
        assertEquals(Rejection.MovedOut("child-4"), gone.refused(Action.Talk("child-4")))
        assertEquals(
            Rejection.MovedOut("child-4"),
            gone.refused(Action.GiveGift("child-4", ItemIds.TOMATO, Quality.NORMAL)),
        )
        assertEquals(Rejection.MovedOut("child-4"), gone.refused(Action.Teach("child-4", Skill.FARMING)))
        assertEquals(
            Rejection.MovedOut("child-4"),
            gone.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-4")),
        )
        assertEquals(
            Rejection.AlreadyChosen("child-4"),
            gone.refused(Action.ChooseFuture("child-4", Future.HELPER)),
        )
        // No school fee for them.
        assertEquals(0L, gone.schoolFee(gone.p()))
    }

    @Test
    fun aMovedOutChildFreesTheirBed() {
        // A baby born on day 1 turns CHILD on day 113; one child's bed placed; the young adult moved out.
        val moved = grown.copy(future = Future.OWN_LIFE, movedOutOn = 50)
        val home = home(112, Clock.at(9, 0), baby, moved).withPlayer {
            it.copy(
                furniture = it.furniture.copy(
                    placed =
                        it.furniture.placed + Placement(FurnitureKind.CHILD_BED, 4, 4),
                ),
            )
        }
        assertTrue(home.act(Action.Sleep).p().inbox.none { it.kind == NoticeKind.NEEDS_BED })
        // Had they stayed home, the bed would be theirs.
        val stayed = home.withPlayer { it.copy(family = Family(listOf(baby, grown))) }
        assertTrue(stayed.act(Action.Sleep).p().inbox.any { it.kind == NoticeKind.NEEDS_BED })
    }

    /** The first day whose night turns the season. */
    private val seasonsLastDay = (1..200).first { GameDate(it).next().season != GameDate(it).season }

    @Test
    fun eachMovedOutChildSendsALetterOnTheSeasonsFirstMorning() {
        val moved = grown.copy(future = Future.OWN_LIFE, movedOutOn = 2)
        val evening = home(seasonsLastDay, Clock.at(20, 0), moved).copy(priceIndexPermille = 1_100)
            .withPlayer { it.copy(debt = 100) }
        val without = evening.withPlayer { it.copy(family = Family(listOf(grown))) }
        val after = evening.act(Action.Sleep)
        val twin = without.act(Action.Sleep)
        // ₱300 × 1.1 = ₱330: ₱100 of debt first, ₱230 in cash.
        assertEquals(0L, after.p().debt)
        assertEquals(100L, twin.p().debt)
        assertEquals(twin.p().cash + 230, after.p().cash)
        assertEquals(330L, evening.letterPesos())
        assertEquals(
            Notice(seasonsLastDay + 1, NoticeFrom.FAMILY, NoticeKind.FAMILY_LETTER, listOf("child-4", "Ana", "330")),
            after.p().inbox.single { it.kind == NoticeKind.FAMILY_LETTER },
        )
        assertEquals(MoneyFlow.FAMILY_GIFT.flowClass, FlowClass.FAUCET)
        // Not on other nights.
        val midSeason = home(seasonsLastDay - 1, Clock.at(20, 0), moved).act(Action.Sleep)
        assertTrue(midSeason.p().inbox.none { it.kind == NoticeKind.FAMILY_LETTER })
    }

    @Test
    fun startingAFamilyCountsOnlyChildrenAtHome() {
        // House level 0 holds one child; maxChildren 3.
        val gone = grown.copy(future = Future.OWN_LIFE, movedOutOn = 2)
        val oneHome = home(children = arrayOf(gone))
        assertNull(oneHome.startFamilyRefusal(oneHome.p(), FamilyKind.BABY))
        val withTeen = home(children = arrayOf(gone, teen))
        assertEquals(Rejection.NeedBiggerHouse, withTeen.startFamilyRefusal(withTeen.p(), FamilyKind.BABY))
        val three = home(children = arrayOf(gone, kid(5, 3, "Mia").copy(movedOutOn = 3), kid(6, 3, "Ben")))
            .withPlayer { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }
        assertNull(three.startFamilyRefusal(three.p(), FamilyKind.BABY))
        // A new child's id still counts every child.
        val started = three.act(Action.StartFamily(FamilyKind.ADOPT))
        val arrived = (1..7).fold(started) { s, _ -> s.act(Action.Sleep) }
        assertTrue(arrived.p().family.children.any { it.id == "child-4" && it.adopted && it.name != "Ana" })
    }

    @Test
    fun aSavedWorldKeepsTheChoiceAndAnOlderOneStartsWithout() {
        val played = home(children = arrayOf(grown, kid(5, 3, "Mia")))
            .act(Action.ChooseFuture("child-4", Future.OWN_LIFE))
            .act(Action.ChooseFuture("child-5", Future.HELPER))
            .act(Action.Sleep)
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(90, SaveCodec.CURRENT_VERSION)
        // A version 58 save: children without a future, family tunables without the new numbers.
        val root = Json.parseToJsonElement(SaveCodec.encode(home(6, Clock.at(9, 0), grown))).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val family = JsonObject(tunables.getValue("family").jsonObject - setOf("ownLifeReputation", "letterPesos"))
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject
                val fam = p["family"]?.jsonObject ?: return@map p
                val kids = JsonArray(
                    fam.getValue("children").jsonArray.map {
                        JsonObject(it.jsonObject - setOf("future", "movedOutOn"))
                    },
                )
                JsonObject(p + ("family" to JsonObject(fam + ("children" to kids))))
            },
        )
        val v58 = JsonObject(
            root + ("version" to JsonPrimitive(58)) +
                (
                    "state" to JsonObject(
                        state + ("tunables" to JsonObject(tunables + ("family" to family))) + ("players" to players),
                    )
                    ),
        )
        val decoded = SaveCodec.decode(v58.toString()) as DecodeResult.Ok
        assertEquals(58, decoded.fromVersion)
        assertEquals(grown, decoded.state.kid("child-4"))
        assertEquals(Balance.DEFAULT.family, decoded.state.tunables.family)
    }
}
