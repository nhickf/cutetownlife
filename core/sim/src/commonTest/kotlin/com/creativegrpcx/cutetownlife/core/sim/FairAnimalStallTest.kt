package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * CTL-1028: the regional fair's prize animal and best stall: each refusal, both scores, the animal locked until the
 * fair's night, the ranking with four categories, the notice's args, and save 89.
 */
class FairAnimalStallTest {
    private val cool5 = GameDate(3 * GameDate.DAYS_PER_SEASON + 5)
    private val cool20 = GameDate(3 * GameDate.DAYS_PER_SEASON + 20)

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.night(): GameState =
        players.filter { it.bedtime == null }.map { it.id }.fold(this) { s, id -> s.act(Action.Sleep, id) }

    private val grownPig = Animal(id = 1, kind = AnimalKind.PIG, fedDays = 21, happiness = 100, fedToday = true)
    private val grownHen = Animal(id = 2, kind = AnimalKind.CHICKEN, fedDays = 7, happiness = 70)
    private val chick = Animal(id = 3, kind = AnimalKind.CHICKEN, fedDays = 2)

    /**
     * Two humans at 09:00 on [on] at [level]: "p1" keeps [grownPig], [grownHen] and [chick] and has a stall, "p2" has
     * neither. AI villages score [ai].
     */
    private fun world(on: GameDate = cool5, level: TownLevel = TownLevel.TOWN, ai: IntRange = 40..90): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val human = farmer.players.single().copy(
            plots = emptyList(),
            clock = Clock.at(9, 0),
            inventory = Inventory(),
            name = "Mara",
            stall = null,
            regulars = 0,
        )
        val government = farmer.tunables.government
        return farmer.copy(
            date = on,
            forecast = emptyList(),
            players = listOf(
                human.copy(
                    stall = Stall(),
                    livestockPermit = true,
                    coopCapacity = 8,
                    penCapacity = 4,
                    animals = listOf(grownPig, grownHen, chick),
                    feedGrams = 100_000,
                ),
                human.copy(id = "p2", name = "Jun"),
            ),
            townLevel = level,
            villageFund = 0,
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = government.copy(
                    aiChiefBuilds = false,
                    town = government.town.copy(fairAiScoreMin = ai.first, fairAiScoreMax = ai.last),
                ),
            ),
        )
    }

    private val animal = Action.EnterRegionalFairAnimal(1)
    private val stall = Action.EnterRegionalFairStall

    @Test
    fun theFairHasFourCategoriesAndTheTwoNewTakeNoItem() {
        assertEquals(
            listOf(FairCategory.CROP, FairCategory.DISH, FairCategory.ANIMAL, FairCategory.STALL),
            FairCategory.entries,
        )
        assertNull(FairCategory.ANIMAL.itemCategory)
        assertNull(FairCategory.STALL.itemCategory)
        assertEquals("carmen", TownTunables().fairVillagers[FairCategory.ANIMAL])
        assertEquals("rudy", TownTunables().fairVillagers[FairCategory.STALL])
        // An item on them is NotAnEntry, even one held.
        val holding = world().withPlayer { it.copy(inventory = it.inventory.add("pork", 2, cool5, Quality.GOLD)) }
        assertEquals(
            Rejection.NotAnEntry("pork"),
            holding.refused(Action.EnterRegionalFair(FairCategory.ANIMAL, "pork", Quality.GOLD)),
        )
        assertEquals(
            Rejection.NotAnEntry("pork"),
            holding.refused(Action.EnterRegionalFair(FairCategory.STALL, "pork", Quality.GOLD)),
        )
    }

    @Test
    fun theAnimalsRefusalsInOrder() {
        assertEquals(Rejection.NotTown, world(level = TownLevel.VILLAGE).refused(animal))
        val town = world()
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            town.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(animal),
        )
        val g = town.tunables.government
        assertEquals(
            Rejection.HallClosed(g.hallOpens, g.hallCloses),
            town.withPlayer { it.copy(clock = Clock.at(7, 0)) }.refused(animal),
        )
        assertEquals(Rejection.FairClosed, town.copy(date = cool20).refused(animal))
        assertEquals(Rejection.NoSuchAnimal(99), town.refused(Action.EnterRegionalFairAnimal(99)))
        assertEquals(Rejection.NoSuchAnimal(1), town.refused(animal, "p2"))
        assertEquals(Rejection.NotGrown(3), town.refused(Action.EnterRegionalFairAnimal(3)))
        val entered = town.act(animal)
        assertEquals(Rejection.AlreadyEntered, entered.refused(Action.EnterRegionalFairAnimal(2)))
        // One a category: the stall still goes in. No clock or stamina either way.
        val both = entered.act(stall)
        assertEquals(town.p().clock, both.p().clock)
        assertEquals(town.p().stamina, both.p().stamina)
        assertEquals(town.p().animals, both.p().animals)
    }

    @Test
    fun theStallsRefusalsInOrder() {
        assertEquals(Rejection.NotTown, world(level = TownLevel.VILLAGE).refused(stall))
        val town = world()
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            town.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(stall),
        )
        assertEquals(Rejection.FairClosed, town.copy(date = GameDate(cool5.day - 10)).refused(stall))
        assertEquals(Rejection.NoStall, town.refused(stall, "p2"))
        assertEquals(Rejection.AlreadyEntered, town.act(stall).refused(stall))
    }

    @Test
    fun theAnimalsScore() {
        val t = Balance.DEFAULT
        // 30 + happiness × 6 ÷ 10, + 10 when it ate yesterday and today.
        assertEquals(30, t.animalFairScore(grownHen.copy(happiness = 0)))
        assertEquals(72, t.animalFairScore(grownHen))
        assertEquals(72, t.animalFairScore(grownHen.copy(fedToday = true)))
        assertEquals(72, t.animalFairScore(grownHen.copy(fedYesterday = true)))
        assertEquals(82, t.animalFairScore(grownHen.copy(fedYesterday = true, fedToday = true)))
        assertEquals(90, t.animalFairScore(grownHen.copy(happiness = 100)))
        assertEquals(100, t.animalFairScore(grownPig.copy(fedYesterday = true)))
        // Happiness clamped to 0..100.
        assertEquals(30, t.animalFairScore(grownHen.copy(happiness = -20)))
        assertEquals(90, t.animalFairScore(grownHen.copy(happiness = 140)))
        assertEquals(34, t.animalFairScore(grownHen.copy(happiness = 7)))
        // The entry keeps the score, the animal's id and kind, and no item.
        val entry = world().withPlayer { p ->
            p.copy(animals = p.animals.map { if (it.id == 1) it.copy(fedYesterday = true, happiness = 50) else it })
        }.act(animal).fairEntryOf("p1", FairCategory.ANIMAL)!!
        assertEquals(30 + 30 + 10, entry.score)
        assertEquals(1, entry.animalId)
        assertEquals(AnimalKind.PIG, entry.animalKind)
        assertEquals("", entry.itemId)
    }

    @Test
    fun theNightMovesFedTodayToFedYesterday() {
        val fed = world().act(Action.FeedAnimals)
        assertTrue(fed.p().animals.all { it.fedToday })
        val night = fed.night()
        assertTrue(night.p().animals.all { it.fedYesterday && !it.fedToday })
        val hungry = night.night()
        assertTrue(hungry.p().animals.none { it.fedYesterday })
    }

    @Test
    fun theStallsScore() {
        val t = Balance.DEFAULT
        val p = world().p()
        // 30 + 2 a regular + units sold yesterday ÷ 5, at most 100.
        assertEquals(30, t.stallFairScore(p))
        assertEquals(44, t.stallFairScore(p.copy(regulars = 5, soldYesterday = mapOf("tomato" to 12L, "egg" to 9L))))
        assertEquals(31, t.stallFairScore(p.copy(soldYesterday = mapOf("tomato" to 9L))))
        assertEquals(100, t.stallFairScore(p.copy(regulars = 30, soldYesterday = mapOf("tomato" to 100L))))
        val entry = world().withPlayer { it.copy(regulars = 4, soldYesterday = mapOf("rice" to 20L)) }
            .act(stall).fairEntryOf("p1", FairCategory.STALL)!!
        assertEquals(42, entry.score)
        assertNull(entry.animalId)
    }

    @Test
    fun theEnteredAnimalIsLockedUntilTheFairsNight() {
        val entered = world().act(animal)
        assertTrue(entered.animalAtTheFair("p1", 1))
        assertTrue(!entered.animalAtTheFair("p1", 2))
        assertEquals(Rejection.AtTheFair(1), entered.refused(Action.Butcher(1)))
        assertEquals(Rejection.AtTheFair(1), entered.refused(Action.SellAnimal(1)))
        // Another animal isn't.
        entered.act(Action.Butcher(2))
        // Still locked on the fair's day, free after its night.
        val fairDay = entered.copy(date = cool20)
        assertEquals(Rejection.AtTheFair(1), fairDay.refused(Action.Butcher(1)))
        val after = fairDay.night()
        assertTrue(after.fairEntries.isEmpty())
        assertTrue(!after.animalAtTheFair("p1", 1))
        after.act(Action.Butcher(1))
    }

    @Test
    fun fourCategoriesRankAndTheNoticeCarriesThemAll() {
        val entered = world(ai = 40..40)
            .withPlayer { p -> p.copy(animals = p.animals.map { it.copy(fedYesterday = true) }) }
            .act(animal)
            .withPlayer("p2") { it.copy(stall = Stall()) }
            .act(stall, "p2")
        assertEquals(100, entered.fairEntryOf("p1", FairCategory.ANIMAL)!!.score)
        assertEquals(30, entered.fairEntryOf("p2", FairCategory.STALL)!!.score)
        val night = entered.copy(date = cool20).night()
        val fair = assertNotNull(night.lastNight!!.fair)
        assertEquals(FairCategory.entries, fair.categories.map { it.category })
        // The prize animal: p1's pig wins.
        val prize = fair.of(FairCategory.ANIMAL)!!
        assertTrue(prize.won)
        assertEquals("p1", prize.winningPlayer)
        assertEquals(AnimalKind.PIG, prize.home.animalKind)
        assertNull(prize.home.itemId)
        assertNull(prize.home.quality)
        assertEquals(2_000, prize.prize)
        // Best stall: p2's 30 is the village's entry (not Rudy's 50) and loses to the AI villages' 40.
        val best = fair.of(FairCategory.STALL)!!
        assertTrue(!best.won)
        assertEquals(4, best.home.place)
        assertEquals("p2", best.home.playerId)
        assertEquals(30, best.home.score)
        // Nobody entered a crop or a dish: Pilar's and Mel's 50 win.
        assertEquals("pilar", fair.of(FairCategory.CROP)!!.home.villagerId)
        assertEquals("mel", fair.of(FairCategory.DISH)!!.home.villagerId)
        assertEquals(setOf("p1"), fair.winners)
        assertEquals(6_000, night.fundBook.thisSeason.total(FundLine.FAIR_PRIZE))
        assertEquals(entered.p().reputation + 3, night.p().reputation)
        assertEquals(entered.p("p2").reputation, night.p("p2").reputation)
        assertEquals(cool20.day, night.p().plaques[Plaque.REGIONAL_FAIR])
        assertNull(night.p("p2").plaques[Plaque.REGIONAL_FAIR])
        assertEquals(cool20.day, night.fairWonOn)
        listOf("p1", "p2").forEach { id ->
            val notice = night.p(id).inbox.single { it.kind == NoticeKind.FAIR_RESULTS }
            assertEquals(
                listOf(
                    "CROP", "1", "HOME", "", "DISH", "1", "HOME", "", "ANIMAL", "1", "HOME", "p1", "STALL", "4",
                    "SAN_ISIDRO", "",
                ),
                notice.args,
            )
        }
    }

    @Test
    fun nobodyEnteredSendsCarmensAnimalAndRudysStall() {
        val night = world(on = cool20, ai = 60..60).night()
        val fair = night.lastNight!!.fair!!
        assertEquals("carmen", fair.of(FairCategory.ANIMAL)!!.home.villagerId)
        assertEquals("rudy", fair.of(FairCategory.STALL)!!.home.villagerId)
        assertEquals(50, fair.of(FairCategory.STALL)!!.home.score)
        assertTrue(fair.categories.none { it.won })
    }

    @Test
    fun entriesSurviveASave() {
        val state = world().act(animal).act(stall)
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(92, SaveCodec.CURRENT_VERSION)
    }

    /** [state]'s save as version 88 wrote it, its town's fair villagers [villagers]. */
    private fun asVersion88(state: GameState, villagers: Map<String, String>): String {
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val saved = root.getValue("state").jsonObject
        val tunables = saved.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val newKeys = setOf(
            "fairAnimalBase",
            "fairHappinessPermille",
            "fairFedBonus",
            "fairStallBase",
            "fairRegularPoints",
            "fairUnitsPerPoint",
            "fairStallMax",
        )
        val town = JsonObject(
            government.getValue("town").jsonObject.filterKeys { it !in newKeys } +
                ("fairVillagers" to JsonObject(villagers.mapValues { JsonPrimitive(it.value) })),
        )
        val old = JsonObject(
            saved + ("tunables" to JsonObject(tunables + ("government" to JsonObject(government + ("town" to town))))),
        )
        return JsonObject(root + ("version" to JsonPrimitive(88)) + ("state" to old)).toString()
    }

    @Test
    fun aVersion88SaveGetsCarmenAndRudy() {
        val played = world()
        val loaded = assertIs<DecodeResult.Ok>(
            SaveCodec.decode(asVersion88(played, mapOf("CROP" to "pilar", "DISH" to "mel"))),
        )
        assertEquals(88, loaded.fromVersion)
        assertEquals(
            TownTunables(),
            loaded.state.tunables.government.town.copy(fairAiScoreMin = 40, fairAiScoreMax = 90),
        )
        assertEquals(TownTunables.DEFAULT_FAIR_VILLAGERS, loaded.state.tunables.government.town.fairVillagers)
        // Saved entries kept.
        val custom = assertIs<DecodeResult.Ok>(
            SaveCodec.decode(asVersion88(played, mapOf("CROP" to "rosa", "DISH" to "mel", "ANIMAL" to "ben"))),
        )
        assertEquals(
            mapOf(
                FairCategory.CROP to "rosa",
                FairCategory.DISH to "mel",
                FairCategory.ANIMAL to "ben",
                FairCategory.STALL to "rudy",
            ),
            custom.state.tunables.government.town.fairVillagers,
        )
    }
}
