package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StormsTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** A game on the first day of the Rainy season (day 29). */
    private fun rainySeason(state: GameState) = state.copy(date = GameDate(29))

    /** [state] with a [strength] storm landing tomorrow morning, announced two nights ago. */
    private fun stormTomorrow(state: GameState, strength: StormStrength, lossPercent: Int) = state.copy(
        storms = listOf(
            Storm(strength, landsOn = state.date.next(), announcedOn = GameDate(state.date.day - 2), lossPercent),
        ),
    )

    private fun storm(strength: StormStrength) = Storm(strength, GameDate(29), GameDate(26), cropLossPercent = 0)

    @Test
    fun overAHundredYearsTheCountsPerSeasonMatchTheTable() {
        val perSeason = Simulation.landfalls.groupingBy { it.landsOn.season to it.strength }.eachCount()
        fun average(season: Season, strength: StormStrength) = (perSeason[season to strength] ?: 0) / YEARS.toDouble()

        val table = mapOf(
            (Season.RAINY to StormStrength.STORM) to 2.5,
            (Season.TYPHOON to StormStrength.STORM) to 2.0,
            (Season.TYPHOON to StormStrength.TYPHOON) to 2.5,
            (Season.TYPHOON to StormStrength.SUPER_TYPHOON) to 1.0,
        )
        Season.entries.forEach { season ->
            StormStrength.entries.forEach { strength ->
                val expected = table[season to strength] ?: 0.0
                val actual = average(season, strength)
                assertTrue(abs(actual - expected) <= expected * 0.2, "$season $strength: $actual vs $expected")
            }
        }
        // "Sometimes none": some years have no super typhoon.
        val superYears = Simulation.landfalls.filter { it.strength == StormStrength.SUPER_TYPHOON }
            .map { it.landsOn.year }
            .toSet()
        assertTrue(superYears.size < YEARS)
    }

    @Test
    fun everyStormIsAnnouncedTwoOrThreeDaysBeforeItLands() {
        assertTrue(Simulation.landfalls.size > 500)
        Simulation.landfallsBySeed.forEach { landfall ->
            val storm = landfall.storm
            val seen = Simulation.warnedOn.getValue(landfall)
            val lead = storm.landsOn.day - seen.first().day
            assertTrue(lead in 2..3, "$storm warned $lead days ahead")
            assertEquals((seen.first().day until storm.landsOn.day).toList(), seen.map { it.day }, "$storm")
        }
    }

    @Test
    fun rolledCropLossStaysInTheTableRanges() {
        Simulation.landfalls.forEach { storm ->
            assertTrue(storm.cropLossPercent in Balance.DEFAULT.stormCropLossPercent.getValue(storm.strength), "$storm")
        }
    }

    @Test
    fun theNightSummaryShowsWarningsAndTheLandfall() {
        val warned = Simulation.landfallsBySeed.first()
        var state = Simulation.run(seed = warned.seed, until = GameDate(warned.storm.landsOn.day - 2))
        assertTrue(warned.storm in state.lastNight!!.stormWarnings)
        assertTrue(warned.storm in state.stormWarnings)
        state = state.act(Action.Sleep).act(Action.Sleep)
        assertEquals(warned.storm, state.lastNight!!.landfall)
        assertEquals(warned.storm, state.stormToday)
        assertTrue(state.storms.none { it.landsOn <= state.date })
    }

    @Test
    fun aCropHarvestedBeforeLandfallIsUntouchedOneInTheFieldLosesYield() {
        val ready = Plot.Ready(ItemIds.RICE, daysNeeded = 6, yieldUnits = 40, regrowsLeft = 0)
        val growing = Plot.Growing(ItemIds.RICE, 2, wateredToday = false, daysNeeded = 6, yieldUnits = 40, 0)
        val farm = rainySeason(GameState.newFarmer(seed = 1)).withPlayer {
            it.copy(plots = listOf(ready, ready, growing, Plot.Empty))
        }
        val harvested = farm.act(Action.Harvest(0))

        listOf(
            Triple(StormStrength.STORM, 10, 36L), // 40 x 0.90
            Triple(StormStrength.STORM, 15, 34L), // 40 x 0.85
            Triple(StormStrength.TYPHOON, 30, 28L),
            Triple(StormStrength.TYPHOON, 50, 20L),
        ).forEach { (strength, loss, kept) ->
            val after = stormTomorrow(harvested, strength, loss).act(Action.Sleep)
            assertEquals(40, after.player.inventory.count(ItemIds.RICE), "$strength $loss: harvested crop")
            assertEquals(kept, (after.player.plots[1] as Plot.Ready).yieldUnits, "$strength $loss: ready crop")
            assertEquals(kept, (after.player.plots[2] as Plot.Growing).yieldUnits, "$strength $loss: growing crop")
        }

        val superTyphoon = stormTomorrow(harvested, StormStrength.SUPER_TYPHOON, 100).act(Action.Sleep)
        assertEquals(List(4) { Plot.Empty }, superTyphoon.player.plots)
        assertEquals(40, superTyphoon.player.inventory.count(ItemIds.RICE))
    }

    @Test
    fun landfallTakesAnimalHappiness() {
        // Only the storm each case sets up lands: the season's own odds are off.
        val coop = rainySeason(GameState.newButcher(seed = 1)).withPlayer {
            it.copy(animals = listOf(Animal(id = 1, kind = AnimalKind.CHICKEN, happiness = 50)))
        }.let { it.copy(tunables = it.tunables.copy(stormTenthsPerSeason = emptyMap())) }
        // Unfed overnight: −20 before landfall, then the storm's own loss.
        assertEquals(30, coop.act(Action.Sleep).player.animals.single().happiness)
        assertEquals(
            20,
            stormTomorrow(coop, StormStrength.STORM, 10).act(Action.Sleep).player.animals.single().happiness,
        )
        assertEquals(
            30,
            stormTomorrow(coop, StormStrength.TYPHOON, 30).act(Action.Sleep).player.animals.single().happiness,
        )
        assertEquals(
            0, // 30 − 40, never below 0
            stormTomorrow(coop, StormStrength.SUPER_TYPHOON, 100).act(Action.Sleep).player.animals.single().happiness,
        )
    }

    @Test
    fun onATyphoonDayAnimalsProduceNothing() {
        val adult = Animal(id = 1, kind = AnimalKind.CHICKEN, fedDays = 7, fedToday = true)
        val coop = rainySeason(GameState.newButcher(seed = 1)).withPlayer { it.copy(animals = listOf(adult)) }
        assertEquals(1, coop.act(Action.Sleep).player.inventory.count(ItemIds.EGG))
        val typhoonDay = coop.copy(stormToday = storm(StormStrength.TYPHOON))
        val after = typhoonDay.act(Action.Sleep)
        assertEquals(0, after.player.inventory.count(ItemIds.EGG))
        assertEquals(8, after.player.animals.single().fedDays) // it still grows
        val stormDay = coop.copy(stormToday = storm(StormStrength.STORM))
        assertEquals(1, stormDay.act(Action.Sleep).player.inventory.count(ItemIds.EGG))
    }

    @Test
    fun onASuperTyphoonDayHensDontLayEither() {
        // PO, 2026-12-05 (CTL-813): a super typhoon stops outdoor animals for a day, as a typhoon does.
        val adult = Animal(id = 1, kind = AnimalKind.CHICKEN, fedDays = 7, fedToday = true)
        val coop = rainySeason(GameState.newButcher(seed = 1)).withPlayer { it.copy(animals = listOf(adult)) }
        val after = coop.copy(stormToday = storm(StormStrength.SUPER_TYPHOON)).act(Action.Sleep)
        assertEquals(0, after.player.inventory.count(ItemIds.EGG))
        assertEquals(8, after.player.animals.single().fedDays) // it still grows
    }

    @Test
    fun aStormDayHasTwentyPercentFewerBuyers() {
        // A vendor holding the whole market, with no NPC floor and an open display: it sells every buyer there is.
        val open = Balance.DEFAULT.copy(npcFloorPercent = 0, displayAllowance = 10_000, stallCap = 10_000)
        val vendor = GameState.newVendor(seed = 1, open).withPlayer {
            it.copy(clock = Clock.at(5, 0), inventory = it.inventory.add(ItemIds.TOMATO, 1_000, on = GameDate.FIRST))
        }.act(Action.StockStall(ItemIds.TOMATO, 1_000, Tier.FAIR))
        val normal = StallSales.resolve(vendor).sales.single().sold
        val storm = StallSales.resolve(vendor.copy(stormToday = storm(StormStrength.STORM))).sales.single().sold
        assertTrue(normal > 50)
        assertTrue(abs(storm - normal * 0.8) <= 1.0, "$storm vs 0.8 x $normal")
        val typhoon = StallSales.resolve(vendor.copy(stormToday = storm(StormStrength.TYPHOON))).sales.single().sold
        assertEquals(normal, typhoon)
    }

    @Test
    fun aTyphoonTakesThirtyPercentOfTheWholesaleVegetableStock() {
        val state = rainySeason(
            GameState.new(seed = 1),
        ).copy(wholesaleStock = Wholesale.openingStock(Balance.DEFAULT, Balance.DEFAULT.basePopulation))
        val calm = state.act(Action.Sleep).wholesaleStock
        val hit = stormTomorrow(state, StormStrength.TYPHOON, 30).act(Action.Sleep).wholesaleStock
        Wholesale.goods(Balance.DEFAULT).forEach { id ->
            val vegetable = Catalog.item(id).category == ItemCategory.CROP
            val expected = if (vegetable) (calm.getValue(id) * 70 + 50) / 100 else calm.getValue(id)
            assertEquals(expected, hit.getValue(id), id) // animal products keep their stock
        }
        assertEquals(calm, stormTomorrow(state, StormStrength.STORM, 10).act(Action.Sleep).wholesaleStock)
    }

    @Test
    fun aSuperTyphoonClosesTheMarketForTheDay() {
        val vendor = GameState.newVendor(seed = 1).withPlayer {
            it.copy(clock = Clock.at(6, 0), inventory = it.inventory.add(ItemIds.TOMATO, 10, on = GameDate.FIRST))
        }
        val closed = vendor.copy(stormToday = storm(StormStrength.SUPER_TYPHOON))
        assertEquals(Rejection.MarketClosed, reduce(closed, Action.StockStall(ItemIds.TOMATO, 10, Tier.FAIR)).rejection)
        assertEquals(Rejection.MarketClosed, reduce(closed, Action.BuyWholesale(ItemIds.RICE, 1)).rejection)
        assertEquals(Rejection.MarketClosed, reduce(closed, Action.SellWholesale(ItemIds.TOMATO, 1)).rejection)
        assertTrue(reduce(vendor, Action.StockStall(ItemIds.TOMATO, 10, Tier.FAIR)).accepted)
        // It reopens the next day.
        assertNull(closed.act(Action.Sleep).stormToday)
    }

    @Test
    fun stormsSurviveASave() {
        val warned = Simulation.landfallsBySeed.first()
        val state = Simulation.run(seed = warned.seed, until = GameDate(warned.storm.landsOn.day - 1))
        assertTrue(state.storms.isNotEmpty())
        val landed = state.act(Action.Sleep)
        assertNotNull(landed.stormToday)
        listOf(state, landed).forEach {
            assertEquals(DecodeResult.Ok(it, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(it)))
        }
    }

    /** A storm that landed in the simulation, with the seed of the game it landed in. */
    private data class Landfall(val seed: Int, val storm: Storm)

    /** [YEARS] years of sleeping through, over [SEEDS] seeds, run once for every test that needs it. */
    private object Simulation {
        val landfallsBySeed = mutableListOf<Landfall>()
        private val warnings = mutableMapOf<Landfall, MutableList<GameDate>>()

        init {
            SEEDS.forEach { seed ->
                var state = GameState.new(seed)
                val last = GameDate(YEARS / SEEDS.size * GameDate.DAYS_PER_YEAR)
                while (state.date < last) {
                    state = reduce(state, Action.Sleep).state
                    state.stormWarnings.forEach {
                        warnings.getOrPut(Landfall(seed, it)) { mutableListOf() } +=
                            state.date
                    }
                    state.stormToday?.let { landfallsBySeed += Landfall(seed, it) }
                }
            }
        }

        val landfalls: List<Storm> get() = landfallsBySeed.map { it.storm }

        /** Every morning each storm was in the warnings. */
        val warnedOn: Map<Landfall, List<GameDate>> get() = warnings

        /** The game for [seed] slept through to the morning of [until]. */
        fun run(seed: Int, until: GameDate): GameState {
            var state = GameState.new(seed)
            while (state.date < until) state = reduce(state, Action.Sleep).state
            return state
        }
    }

    private companion object {
        const val YEARS = 100
        val SEEDS = listOf(1, 2, 3, 4, 5)
    }
}
