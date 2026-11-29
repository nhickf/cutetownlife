package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NightTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private val GameState.night: PlayerNight get() = lastNight!!.players.single()

    @Test
    fun goodsSoldOnTheirLastDayCountAsSoldBeforeTheRestSpoils() {
        // Tomatoes keep 3 days: these arrived on day 1, so the night of day 3 is their last.
        val dayThree = GameState.new(seed = 1).copy(date = GameDate(3)).withPlayer {
            it.copy(clock = Clock.at(5, 45), stall = Stall(), inventory = Inventory.of(TOMATO to 70L, on = GameDate(1)))
        }
        val state = dayThree.act(Action.StockStall(TOMATO, 70, Tier.FAIR)).act(Action.Sleep)
        val sold = state.night.sales.single().sold
        assertTrue(sold in 1..<70, "$sold")
        assertEquals(mapOf(TOMATO to 70 - sold), state.night.spoiled)
        assertEquals(null, state.player.inventory[TOMATO])
    }

    @Test
    fun unsoldStallGoodsComeBackWithTheirDate() {
        val state = GameState.newVendor(seed = 1)
            .withPlayer { it.copy(clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to 200L)) }
            .act(Action.StockStall(TOMATO, 200, Tier.FAIR))
            .act(Action.Sleep)
        val left = state.player.inventory.batches.getValue(TOMATO)
        assertEquals(listOf(GameDate(1)), left.map { it.acquiredOn })
    }

    private fun boughtTomatoes(iceBox: Boolean): GameState = GameState.new(seed = 1)
        .withPlayer { it.copy(clock = Clock.at(7, 0), iceBox = iceBox) }
        .act(Action.BuyWholesale(TOMATO, 10))

    /** The days on whose night the tomatoes are still held afterwards. */
    private fun heldAfterNights(start: GameState, nights: Int): List<Long?> {
        var state = start
        return List(nights) {
            state = state.act(Action.Sleep)
            state.player.inventory[TOMATO]
        }
    }

    @Test
    fun tomatoesBoughtOnDayOneAreGoneAfterTheNightOfDayThree() {
        assertEquals(listOf(10L, 10L, null, null), heldAfterNights(boughtTomatoes(iceBox = false), 4))
    }

    @Test
    fun anIceBoxKeepsThemUntilTheNightOfDayFive() {
        assertEquals(listOf(10L, 10L, 10L, 10L, null), heldAfterNights(boughtTomatoes(iceBox = true), 5))
    }

    @Test
    fun spoiledUnitsAreInTheSummary() {
        var state = boughtTomatoes(iceBox = false)
        repeat(3) { state = state.act(Action.Sleep) }
        assertEquals(mapOf(TOMATO to 10L), state.night.spoiled)
        assertEquals(GameDate(3), state.lastNight!!.night)
    }

    @Test
    fun agingIsPerBatchAndGoodsLeaveOldestFirst() {
        val dayTwo = boughtTomatoes(iceBox = false).act(Action.Sleep).withPlayer { it.copy(clock = Clock.at(6, 0)) }
        val state = dayTwo
            .act(Action.BuyWholesale(TOMATO, 10))
            .act(Action.SellWholesale(TOMATO, 10)) // the day-1 batch leaves
        assertEquals(listOf(Batch(10, GameDate(2))), state.player.inventory.batches.getValue(TOMATO))
        assertEquals(listOf(10L, null), heldAfterNights(state, 3).drop(1))
    }

    @Test
    fun riceKeepsThirtyDays() {
        val state = GameState.new(seed = 1).withPlayer { it.copy(inventory = Inventory.of(RICE to 5L)) }
        val held = heldAfterNightsOf(state, RICE, 30)
        assertEquals(5L, held[28])
        assertEquals(null, held[29])
    }

    private fun heldAfterNightsOf(start: GameState, itemId: String, nights: Int): List<Long?> {
        var state = start
        return List(nights) {
            state = state.act(Action.Sleep)
            state.player.inventory[itemId]
        }
    }

    @Test
    fun aStallPaysRentEveryNight() {
        val vendor = GameState.newVendor(seed = 1).act(Action.Sleep)
        assertEquals(2_000 - 100, vendor.player.cash)
        assertEquals(100, vendor.night.rent)

        // No stall, but 4 leased plots: plot rent on the season's first night (CTL-310), then none until the next.
        val plotRent = 4 * Balance.DEFAULT.plotRentPerSeason
        val farmer = GameState.newFarmer(seed = 1).act(Action.Sleep)
        assertEquals(2_500 - plotRent, farmer.player.cash)
        assertEquals(plotRent, farmer.night.rent)
        assertEquals(0, farmer.act(Action.Sleep).night.rent)
    }

    @Test
    fun theNightPaysStallIncomeAndThenRent() {
        val state = GameState.newVendor(seed = 1)
            .withPlayer { it.copy(clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to 70L)) }
            .act(Action.StockStall(TOMATO, 70, Tier.FAIR))
            .act(Action.Sleep)
        val sale = state.night.sales.single()
        assertEquals(2_000 + sale.income - sale.tax - 100, state.player.cash)
    }

    @Test
    fun theSameSeedGivesTheSameWeatherAndSummaries() {
        fun play(seed: Int): List<NightSummary> {
            var state = GameState.newVendor(seed)
            return List(GameDate.DAYS_PER_YEAR) {
                state = state.withPlayer {
                    it.copy(clock = Clock.at(5, 45), inventory = it.inventory.add(TOMATO, 60, state.date))
                }
                // A super typhoon closes the market for the day.
                if (!state.marketClosedByStorm) state = state.act(Action.StockStall(TOMATO, 60, Tier.FAIR))
                state = state.act(Action.Sleep)
                state.lastNight!!
            }
        }
        val first = play(seed = 42)
        assertEquals(first, play(seed = 42))
        assertNotEquals(first.map { it.weatherTomorrow }, play(seed = 43).map { it.weatherTomorrow })
    }

    @Test
    fun rainFollowsTheSeasonsChances() {
        var state = GameState.new(seed = 7)
        val rainy = mutableMapOf<Season, Int>()
        val days = mutableMapOf<Season, Int>()
        repeat(GameDate.DAYS_PER_YEAR * 40) {
            state = state.act(Action.Sleep)
            val season = state.date.season
            days[season] = (days[season] ?: 0) + 1
            if (state.weather == Weather.RAIN) rainy[season] = (rainy[season] ?: 0) + 1
            assertEquals(state.lastNight!!.weatherTomorrow, state.weather)
        }
        Balance.DEFAULT.rainChancePercent.forEach { (season, percent) ->
            val share = 100.0 * (rainy[season] ?: 0) / days.getValue(season)
            assertTrue(share in percent - 4.0..percent + 4.0, "$season rained $share% of days, expected $percent%")
        }
    }

    @Test
    fun rainWatersEveryPlotForTheDay() {
        var state = GameState.newFarmer(seed = 3).act(Action.Plant(0, TOMATO))
        while (state.weather != Weather.RAIN) state = state.act(Action.Sleep)
        assertTrue((state.player.plots[0] as Plot.Growing).wateredToday)
        assertEquals(Rejection.AlreadyWatered(0), reduce(state, Action.Water(0)).rejection)

        val planted = state.act(Action.Plant(1, TOMATO))
        assertTrue((planted.player.plots[1] as Plot.Growing).wateredToday)
    }

    @Test
    fun passingOutRunsTheSameNight() {
        val state = GameState.newVendor(seed = 1).withPlayer { it.copy(clock = Clock.at(1, 30)) }.act(Action.Walk(30))
        assertTrue(state.player.mustChooseWake)
        assertEquals(GameDate(1), state.lastNight!!.night)
        assertEquals(100, state.night.rent)
    }
}
