package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Design Review B3, B6 and B8: the canonical night, the weather queue, pacing costs, storm caps, early harvest. */
class NightOrderTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    @Test
    fun theNightRunsTheCanonicalSteps() {
        assertEquals(
            listOf(
                "AI_AND_HELPERS", "STALL_SALES", "CONTESTS", "ELECTION", "COUNCIL", "NEWS", "CASH_FLOWS", "PRODUCTION",
                "AGEING",
                "OVERNIGHT_JOBS",
                "INCIDENTS",
                "WHOLESALE_RESTOCK", "WEATHER_QUEUE", "SEASON_END", "YEAR_END", "TOWN_PROJECT",
            ),
            NightStep.entries.map { it.name },
        )
    }

    /**
     * One night with an event in every step that does something, on a butcher (stall and coop) on the season's last
     * night. Each assertion only holds in the canonical order.
     */
    @Test
    fun aGoldenNightPinsTheOrder() {
        val lastDry = GameDate(GameDate.DAYS_PER_SEASON)
        val start = GameState.newButcher(seed = 3).noStorms().copy(
            date = lastDry,
            wholesaleStock =
                Wholesale.openingStock(Balance.DEFAULT, Balance.DEFAULT.basePopulation) + (ItemIds.RICE to 0L),
        ).withPlayer {
            it.copy(
                cash = 0,
                livestockPermit = true,
                savings = 1_000,
                lowestSavings = 1_000,
                // Tomatoes on their last shelf day (bought two days ago, 3 days' shelf) and an adult hen.
                inventory = it.inventory.add(ItemIds.TOMATO, 10, GameDate(lastDry.day - 2)),
                animals = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 7, fedToday = true)),
                clock = Clock.at(6, 0),
            )
        }.act(Action.StockStall(ItemIds.TOMATO, 10, Tier.CHEAP))
        val after = start.act(Action.Sleep)
        val night = after.lastNight!!.players.single()

        // Stall sales before ageing: the tomatoes on their last day sold, and none spoiled.
        val sold = night.sales.single().sold
        assertTrue(sold > 0, "$night")
        // The unsold ones went back to the inventory and spoiled after the sales, at the end of their shelf life.
        assertEquals(10 - sold, night.spoiled[ItemIds.TOMATO] ?: 0)
        assertEquals(0, after.player.inventory.count(ItemIds.TOMATO))
        assertEquals(null, night.spoiled[ItemIds.EGG])

        // Cash flows after the sales: tonight's income paid the rent, so no rent became debt.
        assertEquals(Balance.DEFAULT.stallRent, night.rent)
        assertEquals(0, after.player.unpaidRentDays)

        // Production after the sales: tonight's egg is in the inventory, not on the stall; and ageing after
        // production keeps it (laid tonight, a fresh batch).
        assertEquals(1, after.player.inventory.count(ItemIds.EGG))

        // Wholesale restock: rice drifted back from 0 toward normal.
        assertTrue(after.wholesaleStock.getValue(ItemIds.RICE) > 0)

        // Weather queue: the forecast reaches day + 3.
        assertEquals((lastDry.day + 1..lastDry.day + 3).toList(), after.forecast.map { it.date.day })

        // Season end, after the cash flows: interest on the season's lowest savings (2% of 1,000), and the permit
        // renewal charged last, from what the sales left after rent (or as debt that isn't rent).
        assertEquals(20, night.interest)
        assertEquals(1_020, after.player.savings)
        assertEquals(-Balance.DEFAULT.livestock.livestockPermitRenewal, night.flows[MoneyFlow.PERMITS])
    }

    @Test
    fun theWeatherIsRolledThreeDaysAheadAndAStormIsAnnouncedAtOnce() {
        val rainy = GameState.new(seed = 5).copy(date = GameDate(29))
        val first = rainy.act(Action.Sleep)
        // The first night fills the queue: days 30, 31 and 32.
        assertEquals(listOf(30, 31, 32), first.forecast.map { it.date.day })
        assertEquals(first.forecast.first().weather, first.weather)
        val second = first.act(Action.Sleep)
        assertEquals(listOf(31, 32, 33), second.forecast.map { it.date.day })
        // Tomorrow's forecast is the weather it gets: rolled once, never again.
        assertEquals(first.forecast[1], second.forecast[0])
        assertEquals(second.forecast[0].weather, second.weather)

        // With a storm certain, tonight's roll for day + 3 is announced tonight.
        val certain = mapOf(Season.RAINY to mapOf(StormStrength.STORM to 280))
        val stormy = first.copy(tunables = first.tunables.copy(stormTenthsPerSeason = certain))
        val tonight = stormy.date
        val next = stormy.act(Action.Sleep)
        val rolled = next.storms.single { it.landsOn.day == tonight.day + 3 }
        assertEquals(tonight, rolled.announcedOn)
        assertTrue(rolled in next.lastNight!!.stormWarnings, "${next.lastNight!!.stormWarnings}")
        assertTrue(rolled in next.stormWarnings)
    }

    @Test
    fun theWholesaleMarketIsOpenFromTheDaysStartUntilTen() {
        val t = Balance.DEFAULT
        assertTrue(Wholesale.isOpen(t, Clock.DAY_START))
        assertEquals(Clock.at(5, 0), Clock.DAY_START)
        assertTrue(Wholesale.isOpen(t, Clock.at(9, 59)))
        assertTrue(!Wholesale.isOpen(t, Clock.at(10, 0)))
        assertEquals(Cost(240, 25), t.shiftCost)
        listOf(t.plantCost, t.waterCost, t.harvestCost).forEach { assertEquals(Cost(5, 3), it) }
    }

    private fun warned(strength: StormStrength, plot: Plot): GameState = GameState.newFarmer(seed = 1).noStorms()
        .copy(
            date = GameDate(57),
            storms = listOf(Storm(strength, landsOn = GameDate(59), announcedOn = GameDate(56), cropLossPercent = 40)),
        ).withPlayer { it.copy(plots = listOf(plot)) }

    @Test
    fun aSuperTyphoonTakesAtMost70Percent() {
        val ready = Plot.Ready(ItemIds.PUMPKIN, daysNeeded = 8, yieldUnits = 10, regrowsLeft = 0)
        val hit = GameState.newFarmer(seed = 1).noStorms().copy(
            date = GameDate(58),
            storms = listOf(Storm(StormStrength.SUPER_TYPHOON, GameDate(59), GameDate(56), cropLossPercent = 70)),
        ).withPlayer { it.copy(plots = listOf(ready)) }.act(Action.Sleep)
        assertEquals(StormStrength.SUPER_TYPHOON, hit.stormToday?.strength)
        assertEquals(3, (hit.player.plots.single() as Plot.Ready).yieldUnits)
        assertEquals(PercentRange(70, 70), Balance.DEFAULT.stormCropLossPercent[StormStrength.SUPER_TYPHOON])
    }

    @Test
    fun anEarlyHarvestBeforeATyphoonGives60Percent() {
        val half = Plot.Growing(
            ItemIds.PUMPKIN,
            daysGrown = 4,
            wateredToday = false,
            daysNeeded = 8,
            yieldUnits = 10,
            regrowsLeft = 0,
        )
        val state = warned(StormStrength.TYPHOON, half)
        val harvested = state.act(Action.EarlyHarvest(0))
        assertEquals(6, harvested.player.inventory.count(ItemIds.PUMPKIN))
        assertEquals(Plot.Empty, harvested.player.plots.single())
        assertEquals(state.player.stamina - 3, harvested.player.stamina)
        assertEquals(state.player.clock + 5, harvested.player.clock)
        val beforeSuper = warned(StormStrength.SUPER_TYPHOON, half).act(Action.EarlyHarvest(0))
        assertEquals(6, beforeSuper.player.inventory.count(ItemIds.PUMPKIN))

        // Typed refusals: no typhoon announced (a plain storm doesn't count), too early, nothing growing.
        val stormOnly = warned(StormStrength.STORM, half)
        assertEquals(Rejection.NoTyphoonWarning, reduce(stormOnly, Action.EarlyHarvest(0)).rejection)
        val quiet = state.copy(storms = emptyList())
        assertEquals(Rejection.NoTyphoonWarning, reduce(quiet, Action.EarlyHarvest(0)).rejection)
        val early = warned(StormStrength.TYPHOON, half.copy(daysGrown = 3))
        assertEquals(Rejection.TooEarly(0, 37), reduce(early, Action.EarlyHarvest(0)).rejection)
        val empty = warned(StormStrength.TYPHOON, Plot.Empty)
        assertEquals(Rejection.NotGrowing(0), reduce(empty, Action.EarlyHarvest(0)).rejection)
        assertEquals(Rejection.NoSuchPlot(3), reduce(state, Action.EarlyHarvest(3)).rejection)
    }
}
