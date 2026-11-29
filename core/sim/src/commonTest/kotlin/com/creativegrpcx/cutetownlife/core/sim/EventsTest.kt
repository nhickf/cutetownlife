package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.ANIMAL_DISEASE
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.BUMPER_HARVEST
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.CONFLICT_OVERSEAS
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.DROUGHT
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.FESTIVAL_BOOM
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.FUEL_HIKE
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind.INFLATION
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-406: economy events (Design Review E3), how they are rolled and what each one does. */
class EventsTest {
    private val off = Balance.DEFAULT.copy(economyEvents = EventFrequency.OFF)

    private fun GameState.nights(n: Int): GameState {
        var state = this
        repeat(n) { state = reduce(state, Action.Sleep).state }
        return state
    }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.with(vararg events: EconomyEvent): GameState = copy(economyEvents = events.toList())

    private val twoYears = 2 * GameDate.DAYS_PER_YEAR

    @Test
    fun offSchedulesNone() {
        assertEquals(emptyList(), GameState.new(seed = 1, off).nights(twoYears).economyEvents)
    }

    @Test
    fun theSameSeedRollsTheSameEvents() {
        fun events(seed: Int) = GameState.new(seed).nights(twoYears).economyEvents
        assertEquals(events(1), events(1))
        assertEquals(events(7), events(7))
    }

    @Test
    fun rolledEventsKeepTheRules() {
        val events = (1..5).flatMap { seed -> GameState.new(seed).nights(twoYears).economyEvents }
        // Inflation every New Year from year 2 (Normal: 100%), on its first morning.
        assertEquals(5, events.count { it.kind == INFLATION && it.startDay == GameDate.DAYS_PER_YEAR + 1 })
        val seasonal = events.filter { it.kind != INFLATION }
        assertTrue(seasonal.isNotEmpty())
        seasonal.forEach { event ->
            assertTrue(event.startDay > GameDate.DAYS_PER_SEASON, "none in the first season: $event")
            val season = (event.startDay - 1) / GameDate.DAYS_PER_SEASON
            assertEquals(season, (event.endDay - 1) / GameDate.DAYS_PER_SEASON, "over by the season's end: $event")
            assertEquals(event.startDay - Balance.DEFAULT.eventNoticeDays, event.announcedOn)
            assertEquals(Balance.DEFAULT.eventDays[event.kind], event.days)
            assertTrue(event.strength in Balance.DEFAULT.eventStrengthPercent.getValue(event.kind))
            if (event.kind == DROUGHT) assertEquals(Season.DRY, GameDate(event.startDay).season)
        }
        // At most one a season, so never two at once.
        GameState.new(seed = 2).nights(twoYears).economyEvents.filter { it.kind != INFLATION }
            .zipWithNext { a, b -> assertTrue(a.endDay < b.startDay, "$a then $b") }
    }

    @Test
    fun rollingEventsNeverMovesTheWeather() {
        fun weather(tunables: Tunables): List<Weather> {
            var state = GameState.new(seed = 3, tunables)
            return List(twoYears) {
                state = state.nights(1)
                state.weather
            }
        }
        assertEquals(weather(off), weather(Balance.DEFAULT))
    }

    @Test
    fun noEventStartsInAPlayersFirstSeason() {
        val always = Balance.DEFAULT.copy(eventChancePercent = mapOf(EventFrequency.NORMAL to 100))
        val state = GameState.new(seed = 1, always).copy(date = GameDate(GameDate.DAYS_PER_SEASON))
        val tonight = state.date
        assertEquals(1, state.rollEvents(seed = 9, tonight, tonight.next()).size)
        val joiner = state.copy(players = state.players.map { it.copy(joinedDay = GameDate.DAYS_PER_SEASON) })
        assertEquals(emptyList(), joiner.rollEvents(seed = 9, tonight, tonight.next()))
        // A joiner gets the day it joined.
        val joined = GameState.new(seed = 1).copy(date = GameDate(40)).join(Player(id = "p2", name = "B", cash = 0))
        assertEquals(40, joined.players.last().joinedDay)
    }

    @Test
    fun theNewsAnnouncesStartsAndEndsAnEvent() {
        val festival = EconomyEvent(FESTIVAL_BOOM, startDay = 8, days = 3, strength = 50, announcedOn = 5)
        var state = GameState.new(seed = 1, off).with(festival).copy(date = GameDate(4))
        val news = (4..10).associateWith {
            state = state.nights(1)
            state.lastNight!!.news.map { it.what }
        }
        assertEquals(listOf(NewsKind.ANNOUNCED), news[5])
        assertEquals(listOf(NewsKind.STARTS), news[7])
        assertEquals(listOf(NewsKind.ENDS), news[10])
        assertEquals(emptyList(), news[4])
        assertEquals(emptyList(), news[8])
        val day6 = GameState.new(seed = 1, off).with(festival).copy(date = GameDate(6))
        assertEquals(listOf(festival), day6.eventsAhead)
        assertEquals(emptyList(), day6.copy(date = GameDate(8)).eventsAhead)
        assertEquals(listOf(festival), day6.copy(date = GameDate(8)).eventsToday)
    }

    @Test
    fun aFuelHikeRaisesFeedAndWholesalePrices() {
        val butcher = GameState.newButcher(seed = 1, off)
        val hike = butcher.with(EconomyEvent(FUEL_HIKE, startDay = 1, days = 14, strength = 20))
        val player = butcher.players.single()
        assertEquals(120, hike.fuelPercent())
        assertEquals((butcher.tunables.feedPrice(player, 10) * 120 + 50) / 100, hike.feedPrice(player, 10))
        val paid = player.cash - hike.act(Action.BuyFeed(10)).players.single().cash
        assertEquals(hike.feedPrice(player, 10), paid)
        // Half the fuel rise reaches the wholesale market's prices.
        assertEquals(1.10, hike.wholesaleFactor(ItemIds.RICE), 1e-9)
        val normal = butcher.wholesaleBuyTotal(SOLO_PLAYER_ID, ItemIds.CORN, 20)
        val dearer = hike.wholesaleBuyTotal(SOLO_PLAYER_ID, ItemIds.CORN, 20)
        assertTrue(abs(dearer - normal * 1.10) <= 1, "$dearer is 110% of $normal")
    }

    @Test
    fun aConflictRaisesRiceDemandAndCutsTheBudget() {
        val state = GameState.new(seed = 1, off).with(EconomyEvent(CONFLICT_OVERSEAS, 1, 21, strength = 10))
        assertEquals(130, state.goodDemandPercent(ItemIds.RICE))
        assertEquals(100, state.goodDemandPercent(ItemIds.TOMATO))
        assertEquals(110, state.fuelPercent())
        assertEquals(1.05 * sqrt(1.3), state.wholesaleFactor(ItemIds.RICE), 1e-9)
        assertEquals((120L * 415 * 90 + 50) / 100, state.householdBudget())
        // The village buys more rice at the stalls.
        val rice = StallSales.resolve(state, withGoods = true).goods.first { it.itemId == ItemIds.RICE }
        val before = StallSales.resolve(GameState.new(seed = 1, off), withGoods = true).goods
            .first { it.itemId == ItemIds.RICE }
        assertTrue(rice.npcSold > before.npcSold, "${rice.npcSold} > ${before.npcSold}")
    }

    @Test
    fun aDroughtNeedsTwoWateringsAndTakesAFifthOfTheVegetables() {
        val farmer = GameState.newFarmer(seed = 1, off).copy(weather = Weather.CLEAR)
        val dry = farmer.with(EconomyEvent(DROUGHT, startDay = 1, days = 14, strength = 20))
        assertEquals(2, dry.wateringsNeeded())
        val planted = dry.act(Action.Plant(0, ItemIds.TOMATO))
        val once = planted.act(Action.Water(0))
        assertEquals(false, (once.players.single().plots[0] as Plot.Growing).wateredToday)
        val twice = once.act(Action.Water(0))
        assertEquals(true, (twice.players.single().plots[0] as Plot.Growing).wateredToday)
        assertEquals(Rejection.AlreadyWatered(0), reduce(twice, Action.Water(0)).rejection)
        // Watered once in a drought, a crop doesn't grow, and the next day starts from no waterings.
        val next = once.nights(1).players.single().plots[0] as Plot.Growing
        assertEquals(0, next.daysGrown)
        assertEquals(0, next.waterings)

        fun harvested(state: GameState, cropId: String): Long {
            val ready = Plot.Ready(cropId, daysNeeded = 4, yieldUnits = 25, regrowsLeft = 0)
            val withPlot = state.copy(players = state.players.map { it.copy(plots = listOf(ready)) })
            return withPlot.act(Action.Harvest(0)).players.single().inventory.count(cropId)
        }
        assertEquals(20, harvested(dry, ItemIds.TOMATO))
        assertEquals(25, harvested(farmer, ItemIds.TOMATO))
        assertEquals(25, harvested(dry, ItemIds.RICE)) // the staples are spared
    }

    @Test
    fun aBumperHarvestFloodsOneCropsWholesaleStock() {
        val state = GameState.new(seed = 1, off).copy(date = GameDate(10))
            .with(EconomyEvent(BUMPER_HARVEST, startDay = 11, days = 7, strength = 50, itemId = ItemIds.TOMATO))
        val normal = Wholesale.normalStock(state.tunables, state.population, ItemIds.TOMATO)
        assertEquals(normal, state.wholesaleStock[ItemIds.TOMATO])
        val started = state.nights(1)
        assertEquals(normal + (normal * 50 + 50) / 100, started.wholesaleStock[ItemIds.TOMATO])
        assertEquals(state.wholesaleStock[ItemIds.RICE], started.wholesaleStock[ItemIds.RICE])
        // While it runs the NPC farms keep it there; after it ends it drifts back.
        val during = started.nights(5).wholesaleStock.getValue(ItemIds.TOMATO)
        assertTrue(during >= (normal * 150 + 50) / 100 - 1, "$during")
        val after = started.nights(20).wholesaleStock.getValue(ItemIds.TOMATO)
        assertTrue(after < during, "$after < $during")
    }

    @Test
    fun anAnimalDiseaseBlocksLiveSalesAndCutsDemand() {
        val butcher = GameState.newButcher(seed = 1, off)
            .with(EconomyEvent(ANIMAL_DISEASE, startDay = 1, days = 14, strength = 40, itemId = ItemIds.PORK))
        assertEquals(60, butcher.goodDemandPercent(ItemIds.PORK))
        assertEquals(100, butcher.goodDemandPercent(ItemIds.CHICKEN_MEAT))
        assertTrue(butcher.animalSalesBlocked(AnimalKind.PIG))
        val skilled = butcher.copy(
            players = butcher.players.map {
                it.copy(
                    skillMilliXp = mapOf(Skill.LIVESTOCK to 1_000_000),
                    animals = listOf(Animal(id = 1, kind = AnimalKind.PIG, fedDays = 21)),
                )
            },
        )
        assertEquals(
            Rejection.SalesBlocked(AnimalKind.PIG),
            reduce(skilled, Action.BuyAnimal(AnimalKind.PIG)).rejection,
        )
        assertEquals(Rejection.SalesBlocked(AnimalKind.PIG), reduce(skilled, Action.SellAnimal(1)).rejection)
        skilled.act(Action.BuyAnimal(AnimalKind.CHICKEN))
        skilled.act(Action.Butcher(1)) // the butcher may still butcher its own pig
    }

    @Test
    fun aFestivalBoomRaisesBuyersAndTheBudget() {
        val state = GameState.new(seed = 1, off).with(EconomyEvent(FESTIVAL_BOOM, 1, 3, strength = 50))
        assertEquals(150, state.demandMultiplierPercent())
        assertEquals(120L * 415 * 150 / 100, state.householdBudget())
    }

    @Test
    fun inflationRaisesSeedUpgradeAndPermitPricesAndTheWageIndex() {
        val newYear = GameDate(GameDate.DAYS_PER_YEAR)
        val farmer = GameState.newFarmer(seed = 1, off).copy(date = newYear)
            .with(EconomyEvent(INFLATION, startDay = newYear.day + 1, days = 1, strength = 4))
        val after = farmer.nights(1)
        assertEquals(1_040, after.priceIndexPermille)
        assertEquals(1_040, after.wageIndexPermille)
        assertEquals(31, after.seedPrice(ItemIds.TOMATO)) // 30 x 1.04 = 31.2
        assertEquals(4_160, after.upgradePrice(Upgrade.ICE_BOX))
        assertEquals(2_600, after.livestockPermitPrice(after.players.single()))
        assertEquals(260, after.livestockPermitRenewal())
        val cash = after.players.single().cash
        assertEquals(cash - 31, after.act(Action.Plant(0, ItemIds.TOMATO)).players.single().cash)
        // The wage index keeps the inflation when the town sets it again on the season's first night (with growth).
        val later = after.nights(1)
        val withoutInflation = later.copy(priceIndexPermille = GameState.WAGE_INDEX_BASE).wageIndex()
        assertEquals(later.inflated(withoutInflation.toLong()).toInt(), later.wageIndexPermille)
    }
}
