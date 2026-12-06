package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

class FarmTest {
    private val GameState.player: Player get() = players.single()

    private val farmer = GameState.newFarmer(seed = 1)

    /** Same plots and cash as the farmer, without the perk. */
    private val nonFarmer = farmer.copy(players = listOf(farmer.player.copy(role = null)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    /** Sleeps with no storm on the way, so growth tests aren't hit by a landfall (see StormsTest). */
    private fun GameState.sleepWithoutStorms(): GameState =
        copy(storms = emptyList(), tunables = tunables.copy(stormTenthsPerSeason = emptyMap())).act(Action.Sleep)

    /** Waters plot [plot] unless rain already did. */
    private fun GameState.waterIfDry(plot: Int = 0): GameState {
        val current = player.plots[plot]
        return if (current is Plot.Growing && !current.wateredToday) act(Action.Water(plot)) else this
    }

    /** The night's weather roll replaced by a clear day, so a test can leave crops unwatered. */
    private fun GameState.dryMorning(): GameState = copy(
        weather = Weather.CLEAR,
        players = listOf(
            player.copy(plots = player.plots.map { if (it is Plot.Growing) it.copy(wateredToday = false) else it }),
        ),
    )

    /** Plants [cropId] on plot 0, waters it every day, and returns the day it is ready. */
    private fun dayReady(start: GameState, cropId: String): Pair<Int, GameState> {
        var state = start.act(Action.Plant(0, cropId))
        repeat(40) {
            if (state.player.plots[0] is Plot.Ready) return state.date.day to state
            state = state.waterIfDry().sleepWithoutStorms()
        }
        fail("$cropId never got ready")
    }

    @Test
    fun aFarmerStartsWithFourPlotsAnd2500() {
        assertEquals(2_500, farmer.player.cash)
        assertEquals(Role.FARMER, farmer.player.role)
        assertEquals(List(4) { Plot.Empty }, farmer.player.plots)
        assertEquals(emptyList(), GameState.new(seed = 1).player.plots)
    }

    @Test
    fun tomatoOnDryDayOneIsReadyOnDayFiveOrFourForTheFarmer() {
        assertEquals(5, dayReady(nonFarmer, ItemIds.TOMATO).first)
        assertEquals(4, dayReady(farmer, ItemIds.TOMATO).first)
    }

    @Test
    fun offSeasonRiceNeeds39DaysAndYields176() {
        // Rice is a slow staple (26 days in Rainy); planted in Dry it takes half again, into the next season.
        val (day, ready) = dayReady(nonFarmer, ItemIds.RICE)
        assertEquals(Season.DRY, nonFarmer.date.season)
        assertEquals(1 + 39, day)
        assertEquals(176, ready.act(Action.Harvest(0)).player.inventory[ItemIds.RICE])

        val (farmerDay, farmerReady) = dayReady(farmer, ItemIds.RICE)
        assertEquals(1 + 35, farmerDay)
        assertEquals(176, farmerReady.act(Action.Harvest(0)).player.inventory[ItemIds.RICE])
    }

    @Test
    fun growDaysAndYieldsForEveryCrop() {
        // crop to (best-season days, off-season days, farmer off-season days, best yield, off-season yield)
        val expected = mapOf(
            ItemIds.RICE to listOf(26, 39, 35, 252, 176),
            ItemIds.TOMATO to listOf(4, 6, 5, 25, 18),
            ItemIds.EGGPLANT to listOf(5, 8, 7, 22, 15),
            ItemIds.CABBAGE to listOf(3, 5, 4, 25, 18),
            ItemIds.CORN to listOf(20, 30, 27, 183, 128),
            ItemIds.CARROT to listOf(4, 6, 5, 29, 20),
            ItemIds.PUMPKIN to listOf(8, 12, 10, 67, 47),
        )
        Catalog.crops.forEach { crop ->
            val best = crop.crop!!.bestSeason
            val off = Season.entries.first { it != best }
            val actual = listOf(
                Balance.DEFAULT.growDays(crop, best, role = null),
                Balance.DEFAULT.growDays(crop, off, role = null),
                Balance.DEFAULT.growDays(crop, off, Role.FARMER),
                Balance.DEFAULT.yieldUnits(crop, best).toInt(),
                Balance.DEFAULT.yieldUnits(crop, off).toInt(),
            )
            assertEquals(expected.getValue(crop.id), actual, crop.id)
        }
    }

    @Test
    fun theFarmerPerkNeverDropsBelowOneDay() {
        val oneDay = Balance.DEFAULT.copy(cropGrowDays = mapOf(ItemIds.CABBAGE to 1))
        assertEquals(1, oneDay.growDays(Catalog.item(ItemIds.CABBAGE), Season.COOL, Role.FARMER))
    }

    @Test
    fun theTunableYieldsAreTheCatalogs() {
        // The engine reads Tunables.cropYieldKg (back-solved in CTL-310); its defaults are the catalog's.
        assertEquals(
            Catalog.crops.associate {
                it.id to it.crop!!.yieldKgPerPlot.toLong()
            },
            Balance.DEFAULT.cropYieldKg,
        )
    }

    @Test
    fun theTunableGrowDaysAreTheCatalogs() {
        // The engine reads Tunables.cropGrowDays (so a sweep can try them); its defaults are the catalog's.
        assertEquals(Catalog.crops.associate { it.id to it.crop!!.growDays }, Balance.DEFAULT.cropGrowDays)
        assertEquals(26, Balance.DEFAULT.cropGrowDays[ItemIds.RICE])
        assertEquals(20, Balance.DEFAULT.cropGrowDays[ItemIds.CORN])
    }

    @Test
    fun anUnwateredDayNeitherGrowsNorKillsTheCrop() {
        var state = nonFarmer.act(Action.Plant(0, ItemIds.TOMATO))
        repeat(20) { state = state.act(Action.Sleep).dryMorning() }
        val plot = state.player.plots[0]
        assertIs<Plot.Growing>(plot)
        assertEquals(0, plot.daysGrown)

        state = state.act(Action.Water(0)).act(Action.Sleep).dryMorning()
            .act(Action.Sleep).dryMorning()
            .act(Action.Water(0)).act(Action.Sleep)
        assertEquals(2, (state.player.plots[0] as Plot.Growing).daysGrown)
    }

    @Test
    fun eggplantGivesTwoHarvestsThenThePlotIsEmpty() {
        val rainy = nonFarmer.copy(date = GameDate(GameDate.DAYS_PER_SEASON + 1))
        assertEquals(Season.RAINY, rainy.date.season)

        val (firstDay, first) = dayReady(rainy, ItemIds.EGGPLANT)
        assertEquals(rainy.date.day + 5, firstDay)
        var state = first.act(Action.Harvest(0))
        assertEquals(22, state.player.inventory[ItemIds.EGGPLANT])
        assertEquals(3, (state.player.plots[0] as Plot.Growing).daysNeeded) // half of 5, rounded up

        repeat(3) { state = state.waterIfDry().sleepWithoutStorms() }
        assertIs<Plot.Ready>(state.player.plots[0])
        state = state.act(Action.Harvest(0))
        assertEquals(44, state.player.inventory[ItemIds.EGGPLANT])
        assertEquals(Plot.Empty, state.player.plots[0])
    }

    @Test
    fun plantingPaysTheSeedPackAndSpendsTheActivityCost() {
        val state = farmer.act(Action.Plant(2, ItemIds.TOMATO))
        assertEquals(2_500 - 30, state.player.cash)
        assertEquals(Clock.DAY_START + 5, state.player.clock)
        assertEquals(100 - 3, state.player.stamina)
        assertIs<Plot.Growing>(state.player.plots[2])

        val watered = state.act(Action.Water(2))
        assertEquals(100 - 6, watered.player.stamina)
        assertEquals(Clock.DAY_START + 10, watered.player.clock)
    }

    @Test
    fun invalidFarmActionsAreTypedRejections() {
        val planted = farmer.act(Action.Plant(0, ItemIds.TOMATO))
        val broke = farmer.copy(players = listOf(farmer.player.copy(cash = 20)))
        val cases = listOf(
            broke to Action.Plant(0, ItemIds.TOMATO) to Rejection.NotEnoughCash(needed = 30, available = 20),
            farmer to Action.Plant(4, ItemIds.TOMATO) to Rejection.NoSuchPlot(4),
            GameState.new(seed = 1) to Action.Water(0) to Rejection.NoSuchPlot(0),
            planted to Action.Plant(0, ItemIds.CORN) to Rejection.PlotNotEmpty(0),
            farmer to Action.Plant(0, ItemIds.EGG) to Rejection.NotACrop(ItemIds.EGG),
            farmer to Action.Plant(0, "banana") to Rejection.NotACrop("banana"),
            farmer to Action.Water(0) to Rejection.NothingToWater(0),
            planted.act(Action.Water(0)) to Action.Water(0) to Rejection.AlreadyWatered(0),
            planted to Action.Harvest(0) to Rejection.NotReady(0),
            farmer to Action.Harvest(-1) to Rejection.NoSuchPlot(-1),
        )
        cases.forEach { (setup, rejection) ->
            val (state, action) = setup
            assertEquals(Outcome(state, rejection), reduce(state, action), "$action")
        }
    }

    @Test
    fun farmActionsWaitForTheWakeChoiceAndRespectTheClock() {
        val late = farmer.copy(players = listOf(farmer.player.copy(clock = Clock.at(1, 58))))
        assertEquals(Rejection.TooLate(wouldEndAt = 1_263), reduce(late, Action.Plant(0, ItemIds.TOMATO)).rejection)

        val passedOut = late.act(Action.Walk(2))
        assertTrue(passedOut.player.mustChooseWake)
        assertEquals(Rejection.WakeChoicePending, reduce(passedOut, Action.Plant(0, ItemIds.TOMATO)).rejection)
    }

    @Test
    fun theLastStaminaStillHarvestsBeforePassingOut() {
        val (_, ready) = dayReady(farmer, ItemIds.TOMATO)
        val tired = ready.copy(players = listOf(ready.player.copy(stamina = 3)))
        val state = tired.act(Action.Harvest(0))
        assertEquals(25, state.player.inventory[ItemIds.TOMATO])
        assertTrue(state.player.mustChooseWake)
        assertEquals(tired.date.next(), state.date)
    }

    @Test
    fun aSuperTyphoonWarningLowersTheEarlyPickFloorTo25Percent() {
        // CTL-837 (PO decision on PR #232): picking early needs 25% of the crop's days grown before a super typhoon,
        // 50% before a typhoon; the 60% yield is the same.
        fun warned(strength: StormStrength, daysGrown: Int): GameState = farmer.copy(
            date = GameDate(57),
            storms = listOf(Storm(strength, landsOn = GameDate(59), announcedOn = GameDate(56), cropLossPercent = 70)),
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
            players = listOf(
                farmer.player.copy(
                    plots = listOf(
                        Plot.Growing(
                            ItemIds.PUMPKIN,
                            daysGrown = daysGrown,
                            wateredToday = false,
                            daysNeeded = 100,
                            yieldUnits = 10,
                            regrowsLeft = 0,
                        ),
                    ),
                ),
            ),
        )
        assertEquals(25, Balance.DEFAULT.superEarlyHarvestMinGrowthPercent)
        assertEquals(50, Balance.DEFAULT.earlyHarvestMinGrowthPercent)
        assertEquals(25, warned(StormStrength.SUPER_TYPHOON, 0).earlyHarvestMinGrowth())
        assertEquals(50, warned(StormStrength.TYPHOON, 0).earlyHarvestMinGrowth())
        assertEquals(null, warned(StormStrength.STORM, 0).earlyHarvestMinGrowth())
        val tooYoung = warned(StormStrength.SUPER_TYPHOON, daysGrown = 24)
        assertEquals(Rejection.TooEarly(0, 24), reduce(tooYoung, Action.EarlyHarvest(0)).rejection)
        val picked = warned(StormStrength.SUPER_TYPHOON, daysGrown = 25).act(Action.EarlyHarvest(0))
        assertEquals(6, picked.player.inventory.count(ItemIds.PUMPKIN))
        assertEquals(Plot.Empty, picked.player.plots.single())
        val typhoon = warned(StormStrength.TYPHOON, daysGrown = 49)
        assertEquals(Rejection.TooEarly(0, 49), reduce(typhoon, Action.EarlyHarvest(0)).rejection)
        warned(StormStrength.TYPHOON, daysGrown = 50).act(Action.EarlyHarvest(0))
    }
}
