package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Design Review M7 and M1: population, the ratcheting size factor, growth, prosperity, wage index, late joiners. */
class TownTest {
    private val t = Balance.DEFAULT

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertEquals(null, outcome.rejection, "$id $action")
        return outcome.state
    }

    @Test
    fun startingPopulationAndCeilingFollowTheHumans() {
        // humans to (size factor, population, village ceiling)
        val table = mapOf(
            1 to Triple(1.0, 120, 300),
            2 to Triple(4 / 3.0, 160, 400),
            4 to Triple(2.0, 240, 600),
            8 to Triple(10 / 3.0, 400, 1_000),
        )
        table.forEach { (humans, expected) ->
            val state = GameState.new(seed = 1).sizedFor(humans)
            assertEquals(expected.first, state.sizeFactor, 1e-9, "$humans")
            assertEquals(expected.second, state.population, "$humans")
            assertEquals(expected.third, state.villageCeiling, "$humans")
            assertEquals(Wholesale.openingStock(t, expected.second), state.wholesaleStock)
        }
        val eight = GameState.new(seed = 1).sizedFor(8)
        assertEquals(3_333, eight.townCeiling) // 1,000 x 3.33, stored for promotion
        assertEquals(10_000, eight.cityCeiling)
        assertEquals(GameState.new(seed = 1), GameState.new(seed = 1).sizedFor(0)) // never below 1.0
    }

    @Test
    fun demandFollowsThePopulation() {
        t.villageDemand.forEach { (itemId, units) ->
            assertEquals(units, t.dailyDemand(itemId, 120), itemId)
            assertEquals(roundDiv(units * 5, 2), t.dailyDemand(itemId, 300), itemId) // 2.5x, rounded half up
        }
        assertEquals(1_000, t.demandPerResidentMilli(ItemIds.RICE)) // 120 a day for 120 residents
        assertEquals(833, t.demandPerResidentMilli(ItemIds.TOMATO))
        // The market reads it: normal wholesale stock and the stall's demand.
        assertEquals(360, Wholesale.normalStock(t, 300, ItemIds.RICE)) // 1.2 days of 300
        val big = GameState.new(seed = 1).copy(population = 300)
        assertEquals(300, StallSales.resolve(big, withGoods = true).goods.single { it.itemId == ItemIds.RICE }.demand)
    }

    /** The world [days] days on: [active] players walk a minute each day (an action), everyone sleeps. */
    private fun GameState.days(days: Int, active: Set<String>): GameState {
        var state = this
        repeat(days) {
            active.forEach { state = state.act(it, Action.Walk(1)) }
            state.players.forEach { player -> state = state.act(player.id, Action.Sleep) }
        }
        return state
    }

    @Test
    fun theSizeFactorRatchetsUpAndNeverDown() {
        // No growth, so the ratchet alone moves the population.
        val calm = t.copy(growthProsperityMin = 101, stormTenthsPerSeason = emptyMap())
        var state = GameState.new(seed = 1, calm).sizedFor(1).days(19, active = setOf("p1"))
        assertEquals(GameDate(20), state.date)
        // Three more humans join on day 20 and play.
        val kit = GameState.newFarmer(seed = 1, calm).players.single()
        listOf("p2", "p3", "p4").forEach { state = state.join(kit.copy(id = it)) }
        val everyone = setOf("p1", "p2", "p3", "p4")
        state = state.days(9, everyone) // to the end of day 28: still 1.0
        assertEquals(GameDate(29), state.date)
        assertEquals(3, state.sizeFactorThirds)
        state = state.days(1, everyone) // day 29: the Rainy season's first night
        assertEquals(6, state.sizeFactorThirds)
        assertEquals(2.0, state.sizeFactor, 1e-9)
        assertEquals(240, state.population)
        assertEquals(600, state.villageCeiling)
        // The three stop playing: by the next season's first night only one human is active, and it stays 2.0.
        state = state.days(GameDate.DAYS_PER_SEASON, active = setOf("p1"))
        assertEquals(1, state.activeHumans())
        assertEquals(6, state.sizeFactorThirds)
        assertEquals(240, state.population)
        // Neighbors never count.
        val neighbors = GameState.new(seed = 1, calm).let {
            it.copy(players = it.players.map { p -> p.copy(human = false) })
        }
        assertEquals(0, neighbors.days(1, setOf("p1")).activeHumans())
    }

    @Test
    fun aPlayersLastActiveDayIsTheLastDayTheyDidSomething() {
        val start = GameState.new(seed = 1)
        assertEquals(0, start.players.single().lastActiveDay)
        val walked = start.act(SOLO_PLAYER_ID, Action.Walk(5))
        assertEquals(1, walked.players.single().lastActiveDay)
        val slept = walked.act(SOLO_PLAYER_ID, Action.Sleep).act(SOLO_PLAYER_ID, Action.Sleep)
        assertEquals(1, slept.players.single().lastActiveDay) // sleeping isn't playing
    }

    /** A world on day 29 (the Rainy season's first night) whose Dry season averaged [prosperity]. */
    private fun afterSeason(prosperity: Int, population: Int = 120): GameState = GameState.new(seed = 1).copy(
        date = GameDate(29),
        population = population,
        prosperitySum = prosperity.toLong() * 28,
        prosperityNights = 28,
    )

    @Test
    fun naturalGrowthFollowsProsperity() {
        assertEquals(121, afterSeason(70).townOvernight(emptyList()).population) // +1%: 1.2, rounded down
        assertEquals(123, afterSeason(100).townOvernight(emptyList()).population) // +3%: 3.6
        assertEquals(120, afterSeason(69).townOvernight(emptyList()).population)
        assertEquals(122, afterSeason(85).townOvernight(emptyList()).population) // +2%: 2.4
        assertEquals(300, afterSeason(100, population = 299).townOvernight(emptyList()).population) // the ceiling
        assertEquals(350, afterSeason(100, population = 350).townOvernight(emptyList()).population) // never down
        // Only on a season's first night; the season's count starts again with tonight.
        val midSeason = afterSeason(100).copy(date = GameDate(30))
        assertEquals(120, midSeason.townOvernight(emptyList()).population)
        val after = afterSeason(100).townOvernight(emptyList())
        assertEquals(1, after.prosperityNights)
        assertEquals(after.prosperity.toLong(), after.prosperitySum)
    }

    @Test
    fun prosperityHasFourParts() {
        val state = GameState.new(seed = 1)
        val fair = GoodDay(ItemIds.RICE, 120, 0, 0, 0, 120, 120, 0, price = 52.0)
        val dear = fair.copy(itemId = ItemIds.TOMATO, price = 80 * 1.2)
        assertEquals(100, state.prosperityTonight(listOf(fair)))
        assertEquals(88, state.prosperityTonight(listOf(fair, dear))) // 12.5 + 25 + 25 + 25, rounded half up
        val owing = state.copy(players = state.players + state.players.single().copy(id = "p2", debt = 50))
        assertEquals(88, owing.prosperityTonight(listOf(fair))) // half the players owe the Village Fund
        // The night keeps it.
        val night = state.act(SOLO_PLAYER_ID, Action.Sleep)
        assertEquals(100, night.prosperity)
        assertEquals(1, night.prosperityNights)
    }

    @Test
    fun projectsJumpThePopulationUpToTheCeiling() {
        val solo = GameState.new(seed = 1)
        assertEquals(130, solo.completeProject(ProjectSize.SMALL).population)
        assertEquals(140, solo.completeProject(ProjectSize.MEDIUM).population)
        assertEquals(160, solo.completeProject(ProjectSize.BIG).population)
        assertEquals(240 + 80, solo.sizedFor(4).completeProject(ProjectSize.BIG).population) // 40 x 2.0
        assertEquals(300, solo.copy(population = 290).completeProject(ProjectSize.BIG).population)
    }

    @Test
    fun theWageIndexFollowsThePopulationAgainstTheStart() {
        assertEquals(1_000, GameState.new(seed = 1).wageIndex())
        assertEquals(1_581, GameState.new(seed = 1).copy(population = 300).wageIndex())
        assertEquals(1_000, GameState.new(seed = 1).sizedFor(4).wageIndex()) // 240 at 2.0
        assertEquals(1_000, GameState.new(seed = 1).copy(population = 100).wageIndex()) // never below 1000
        // Set on a season's first night, and pay reads it.
        val grown = afterSeason(69, population = 300).townOvernight(emptyList())
        assertEquals(1_581, grown.wageIndexPermille)
        val shift = grown.act(SOLO_PLAYER_ID, Action.WorkShift(Job.PORTER)).players.single()
        assertEquals(Balance.DEFAULT.shiftPay(1, null, 1_581), shift.wagesDue)
    }

    @Test
    fun aLateJoinerGetsAQuarterOfTheMedianNetWorthUpToFiftyThousand() {
        fun world(vararg cash: Long) = GameState.new(seed = 1).copy(
            date = GameDate(30),
            players = cash.mapIndexed { i, c -> Player(id = "p${i + 1}", name = "P", cash = c) },
        )
        val kit = GameState.newFarmer(seed = 1).players.single().copy(id = "new")
        val small = world(7_000, 8_000, 9_000).join(kit).players.single { it.id == "new" }
        assertEquals(kit.cash + 2_000, small.cash)
        assertEquals(mapOf(MoneyFlow.JOIN_GRANT to 2_000L), small.flowsToday)
        assertEquals(FlowClass.FAUCET, MoneyFlow.JOIN_GRANT.flowClass)
        val rich = world(100_000, 400_000, 900_000).join(kit).players.single { it.id == "new" }
        assertEquals(kit.cash + 50_000, rich.cash)
        assertTrue(kit.inventory == rich.inventory && kit.plots == rich.plots) // the role's starter kit
    }

    @Test
    fun theTownIsSavedAndOldSavesLoadTheStart() {
        val state = GameState.new(seed = 1).copy(
            population = 300,
            sizeFactorThirds = 6,
            prosperity = 80,
            prosperitySum = 800,
            prosperityNights = 10,
            wageIndexPermille = 1_200,
        )
        assertEquals(state, assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state)

        val save = Json.parseToJsonElement(SaveCodec.encode(GameState.new(seed = 1))).jsonObject
        val keys = setOf(
            "population",
            "sizeFactorThirds",
            "prosperity",
            "prosperitySum",
            "prosperityNights",
            "wageIndexPermille",
        )
        val inner = save.getValue("state").jsonObject
        val old = JsonObject(save + ("state" to JsonObject(inner - keys))).toString()
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old)).state
        assertEquals(120, loaded.population)
        assertEquals(1.0, loaded.sizeFactor, 1e-9)
        assertEquals(1_000, loaded.wageIndexPermille)
    }
}
