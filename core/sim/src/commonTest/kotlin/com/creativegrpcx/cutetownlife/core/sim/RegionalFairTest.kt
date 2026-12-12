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
 * CTL-998: the regional fair in the engine: entries on Cool 1..19 from Town, each refusal, the village's best entry or
 * a villager's, the AI villages' scores, a win's prize, reputation, plaque and year of visitors, a loss, and save 68.
 */
class RegionalFairTest {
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

    /** Two calm farmers, "p1" and "p2" (both human), at 09:00 on [on] at [level]; AI villages score [ai]. */
    private fun world(on: GameDate = cool5, level: TownLevel = TownLevel.TOWN, ai: IntRange = 40..90): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val human = farmer.players.single().copy(
            plots = emptyList(),
            clock = Clock.at(9, 0),
            inventory = Inventory(),
            name = "Mara",
        )
        val government = farmer.tunables.government
        return farmer.copy(
            date = on,
            forecast = emptyList(),
            players = listOf(human, human.copy(id = "p2", name = "Jun")),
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

    private fun GameState.holding(id: String, itemId: String, quality: Quality, daysOld: Int = 0) =
        withPlayer(id) { it.copy(inventory = it.inventory.add(itemId, 2, GameDate(date.day - daysOld), quality)) }

    private fun enter(category: FairCategory, itemId: String, quality: Quality = Quality.GOLD) =
        Action.EnterRegionalFair(category, itemId, quality)

    @Test
    fun theFairIsCoolTwentyAndEntriesTheDaysBefore() {
        assertTrue(world(on = cool20).regionalFairToday())
        assertTrue(world(on = GameDate(cool20.day - 19)).fairEntriesOpen())
        assertTrue(world(on = GameDate(cool20.day - 1)).fairEntriesOpen())
        assertTrue(!world(on = cool20).fairEntriesOpen())
        assertTrue(!world(on = GameDate(cool20.day - 20)).fairEntriesOpen())
        assertTrue(world(on = GameDate(cool20.day + GameDate.DAYS_PER_YEAR)).regionalFairToday())
    }

    @Test
    fun eachRefusalInOrder() {
        val tomato = enter(FairCategory.CROP, "tomato")
        assertEquals(
            Rejection.NotTown,
            world(level = TownLevel.VILLAGE).holding("p1", "tomato", Quality.GOLD).refused(tomato),
        )
        val town = world().holding("p1", "tomato", Quality.GOLD)
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            town.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(tomato),
        )
        val g = town.tunables.government
        assertEquals(
            Rejection.HallClosed(g.hallOpens, g.hallCloses),
            town.withPlayer { it.copy(clock = Clock.at(7, 0)) }.refused(tomato),
        )
        assertEquals(Rejection.FairClosed, town.copy(date = cool20).refused(tomato))
        assertEquals(Rejection.FairClosed, town.copy(date = GameDate(cool5.day - 10)).refused(tomato))
        assertEquals(Rejection.NotAnEntry("tomato"), town.refused(enter(FairCategory.DISH, "tomato")))
        assertEquals(Rejection.NotAnEntry("tilapia"), town.refused(enter(FairCategory.CROP, "tilapia")))
        assertEquals(Rejection.NotAnEntry("nothing"), town.refused(enter(FairCategory.CROP, "nothing")))
        assertEquals(
            Rejection.NotInBag("tomato", Quality.SILVER),
            town.refused(enter(FairCategory.CROP, "tomato", Quality.SILVER)),
        )
        val entered = town.act(tomato)
        assertEquals(Rejection.AlreadyEntered, entered.refused(tomato))
        // One a category: a dish still goes in.
        entered.holding(
            "p1",
            "vegetable_stew",
            Quality.NORMAL,
        ).act(enter(FairCategory.DISH, "vegetable_stew", Quality.NORMAL))
    }

    @Test
    fun anEntryTakesTheFreshestUnitAndScoresAsTheContests() {
        val held = world().holding("p1", "tomato", Quality.GOLD, daysOld = 3).holding("p1", "tomato", Quality.GOLD)
        val entered = held.act(enter(FairCategory.CROP, "tomato"))
        val entry = entered.fairEntryOf("p1", FairCategory.CROP)!!
        assertEquals(held.tunables.judgedScore(Quality.GOLD, 0), entry.score)
        assertEquals(86, entry.score)
        assertEquals(cool5.day, entry.day)
        val batches = entered.p().inventory.batches.getValue("tomato")
        assertEquals(listOf(2L, 1L), batches.sortedBy { it.acquiredOn.day }.map { it.quantity })
        // No clock or stamina.
        assertEquals(held.p().clock, entered.p().clock)
        assertEquals(held.p().stamina, entered.p().stamina)
    }

    @Test
    fun theVillagesEntryIsTheBestTiesToTheEarlier() {
        val both = world()
            .holding("p1", "tomato", Quality.SILVER).holding("p2", "rice", Quality.GOLD)
            .act(enter(FairCategory.CROP, "tomato", Quality.SILVER))
            .act(enter(FairCategory.CROP, "rice"), "p2")
        assertEquals("p2", both.villageFairEntry(FairCategory.CROP)!!.playerId)
        val tie = world()
            .holding("p1", "tomato", Quality.GOLD).holding("p2", "rice", Quality.GOLD)
            .act(enter(FairCategory.CROP, "rice"), "p2")
            .act(enter(FairCategory.CROP, "tomato"))
        assertEquals("p2", tie.villageFairEntry(FairCategory.CROP)!!.playerId)
        assertNull(tie.villageFairEntry(FairCategory.DISH))
    }

    @Test
    fun theAiVillagesScoresAreTheirOwnStream() {
        val fair = world(on = cool20)
        val scores = AI_FAIR_VILLAGES.flatMap { v -> FairCategory.entries.map { fair.aiFairScore(v, it) } }
        scores.forEach { assertTrue(it in 40..90, "$it") }
        assertEquals(
            scores,
            AI_FAIR_VILLAGES.flatMap { v ->
                FairCategory.entries.map { world(on = cool20).aiFairScore(v, it) }
            },
        )
        // Not the game's stream: playing the day doesn't move them, and the shared stream isn't touched.
        val played = fair.copy(rngState = fair.rngState + 7)
        assertEquals(scores, AI_FAIR_VILLAGES.flatMap { v -> FairCategory.entries.map { played.aiFairScore(v, it) } })
        val judged = fair.regionalFair().first
        assertEquals(fair.rngState, judged.rngState)
        // Another world seed rolls another fair.
        val other = fair.copy(worldSeed = fair.worldSeed + 1)
        assertTrue(scores != AI_FAIR_VILLAGES.flatMap { v -> FairCategory.entries.map { other.aiFairScore(v, it) } })
    }

    @Test
    fun aWinPaysTheFundGivesReputationThePlaqueAndAYearOfVisitors() {
        val entered = world(ai = 40..40)
            .holding("p1", "tomato", Quality.GOLD)
            .act(enter(FairCategory.CROP, "tomato"))
        val night = entered.copy(date = cool20).night()
        val fair = assertNotNull(night.lastNight!!.fair)
        val crop = fair.of(FairCategory.CROP)!!
        assertTrue(crop.won)
        assertEquals(listOf(FairVillage.HOME), crop.ranking.take(1).map { it.village })
        assertEquals("p1", crop.winningPlayer)
        assertEquals(2_000, crop.prize)
        // The dish nobody entered: a villager's 50 beats the AI villages' 40 too.
        val dish = fair.of(FairCategory.DISH)!!
        assertTrue(dish.won)
        assertEquals("mel", dish.home.villagerId)
        assertNull(dish.home.playerId)
        assertEquals(50, dish.home.score)
        assertEquals(setOf("p1"), fair.winners)
        // 8,000 into the fund on its book, by the entrant and the village (CTL-1028: Carmen's animal and Rudy's stall
        // at 50 win too).
        assertEquals(entered.villageFund + 8_000, night.villageFund)
        assertEquals(8_000, night.fundBook.thisSeason.total(FundLine.FAIR_PRIZE))
        assertEquals(
            listOf("p1", FundBook.VILLAGE, FundBook.VILLAGE, FundBook.VILLAGE),
            night.fundBook.entries.filter { it.line == FundLine.FAIR_PRIZE }.map { it.who },
        )
        assertEquals(entered.p().reputation + 3, night.p().reputation)
        assertEquals(entered.p("p2").reputation, night.p("p2").reputation)
        assertEquals(cool20.day, night.p().plaques[Plaque.REGIONAL_FAIR])
        assertNull(night.p("p2").plaques[Plaque.REGIONAL_FAIR])
        assertEquals(listOf(Plaque.REGIONAL_FAIR), night.lastNight!!.players.first { it.playerId == "p1" }.plaques)
        assertEquals(cool20.day, night.fairWonOn)
        assertTrue(night.fairEntries.isEmpty())
        // Every human is told.
        listOf("p1", "p2").forEach { id ->
            val notice = night.p(id).inbox.single { it.kind == NoticeKind.FAIR_RESULTS }
            assertEquals(
                listOf(
                    "CROP", "1", "HOME", "p1", "DISH", "1", "HOME", "", "ANIMAL", "1", "HOME", "", "STALL", "1", "HOME",
                    "",
                ),
                notice.args,
            )
        }
        // More visitors on the 112 days after the fair, then not.
        assertEquals(105, night.fairDemandPercent())
        assertEquals(105, night.demandMultiplierPercent())
        assertEquals(105, night.copy(date = GameDate(cool20.day + 112)).fairDemandPercent())
        assertNull(night.copy(date = GameDate(cool20.day + 113)).fairDemandPercent())
        assertNull(night.copy(date = cool20).fairDemandPercent())
    }

    @Test
    fun aLossPaysNothing() {
        val entered = world(ai = 90..90)
            .holding("p1", "tomato", Quality.GOLD)
            .act(enter(FairCategory.CROP, "tomato"))
        val night = entered.copy(date = cool20).night()
        val fair = night.lastNight!!.fair!!
        assertTrue(fair.categories.none { it.won })
        assertEquals(4, fair.of(FairCategory.CROP)!!.home.place)
        assertEquals(0, night.fundBook.thisSeason.total(FundLine.FAIR_PRIZE))
        assertEquals(entered.p().reputation, night.p().reputation)
        assertNull(night.p().plaques[Plaque.REGIONAL_FAIR])
        assertNull(night.fairWonOn)
        assertNull(night.fairDemandPercent())
        assertTrue(night.fairEntries.isEmpty())
        val notice = night.p().inbox.single { it.kind == NoticeKind.FAIR_RESULTS }
        assertEquals("SAN_ISIDRO", notice.args[2])
    }

    @Test
    fun noFairBelowTownOrOnAnotherDay() {
        assertNull(world(on = cool20, level = TownLevel.VILLAGE).night().lastNight!!.fair)
        assertNull(world(on = cool5).night().lastNight!!.fair)
        val held = world(on = cool20).night()
        assertNotNull(held.lastNight!!.fair)
    }

    @Test
    fun entriesAndTheWinSurviveASave() {
        val state = world().holding("p1", "tomato", Quality.GOLD).act(enter(FairCategory.CROP, "tomato"))
            .copy(fairWonOn = 12)
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(91, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aVersion67SaveHasNoEntriesAndNoWin() {
        val played = world()
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val oldTown = JsonObject(town.filterKeys { !it.startsWith("fair") && it != "regionalFairDay" })
        val oldGovernment = JsonObject(government + ("town" to oldTown))
        val old = JsonObject(
            state - "fairEntries" - "fairWonOn" + (
                "tunables" to JsonObject(
                    tunables + ("government" to oldGovernment),
                )
                ),
        )
        val v67 = JsonObject(root + ("version" to JsonPrimitive(67)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v67.toString()))
        assertEquals(67, loaded.fromVersion)
        assertTrue(loaded.state.fairEntries.isEmpty())
        assertNull(loaded.state.fairWonOn)
        assertEquals(TownTunables(), loaded.state.tunables.government.town)
    }
}
