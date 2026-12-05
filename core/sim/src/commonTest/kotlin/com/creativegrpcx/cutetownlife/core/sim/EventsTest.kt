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
        val played = GameState.new(seed = 1, off).nights(twoYears)
        assertEquals(emptyList(), played.economyEvents)
        // Nor the calendar's: no festival, no inflation.
        assertEquals(emptyList(), off.calendarEvents(GameDate(10)))
        assertEquals(emptyList(), off.calendarEvents(GameDate(GameDate.DAYS_PER_YEAR + 1)))
        assertEquals(GameState.WAGE_INDEX_BASE, played.priceIndexPermille)
    }

    @Test
    fun theSameSeedRollsTheSameEvents() {
        fun events(seed: Int) = GameState.new(seed).nights(twoYears).economyEvents
        assertEquals(events(1), events(1))
        assertEquals(events(7), events(7))
    }

    @Test
    fun whatThePlayersDoNeverMovesTheEvents() {
        // CTL-517: the events come from the world seed and the season. One world sleeps through; the other buys feed
        // each morning and its game stream is somewhere else entirely, as a different brain would leave it.
        val years = 5 * GameDate.DAYS_PER_YEAR
        fun idle(seed: Int) = GameState.newButcher(seed).nights(years)
        fun busy(seed: Int): GameState {
            var state = GameState.newButcher(seed).let { it.copy(rngState = it.rngState xor 0x5A5A_1234) }
            repeat(years) {
                val player = state.players.single()
                if (state.feedPrice(player, 1) <= player.cash) state = state.act(Action.BuyFeed(1))
                state = state.nights(1)
            }
            return state
        }
        val (a, b) = idle(3) to busy(3)
        assertTrue(a.rngState != b.rngState && a.players != b.players, "the two worlds played differently")
        assertTrue(a.economyEvents.any { it.kind in ROLLED_KINDS }, "${a.economyEvents}")
        assertEquals(a.economyEvents, b.economyEvents)
        assertEquals(a.priceIndexPermille, b.priceIndexPermille)
        // Another seed, other events; the same seed again, the same world.
        assertTrue(idle(4).economyEvents != a.economyEvents)
        assertEquals(a, idle(3))
    }

    @Test
    fun anAnimalDiseasesAffectedPlayersComeFromTheWorldSeed() {
        val butcher = GameState.newButcher(seed = 1, off)
        val first = butcher.players.single()
        val butchers = (1..12).map { first.copy(id = "b$it", name = "B$it") }
        val disease = EconomyEvent(ANIMAL_DISEASE, startDay = 2, days = 14, strength = 40, itemId = ItemIds.PORK)
        val world = butcher.copy(players = butchers).with(disease)
        fun GameState.affected() = eventStarts(disease, eventStartSeed(disease)).economyEvents.single().affected
        val affected = world.affected().orEmpty()
        assertTrue(affected.isNotEmpty() && affected.size < butchers.size, "$affected")
        assertTrue("b4" in affected, "$affected")
        // The game stream elsewhere, or a player without the permit, leaves the others' rolls as they were.
        assertEquals(affected, world.copy(rngState = world.rngState xor 0x7777).affected())
        val noPermit = world.copy(
            players = butchers.map {
                if (it.id ==
                    "b4"
                ) {
                    it.copy(livestockPermit = false)
                } else {
                    it
                }
            },
        )
        assertEquals(affected - "b4", noPermit.affected())
        // Another world seed, other players.
        assertTrue(world.copy(worldSeed = 2).affected() != affected)
    }

    @Test
    fun rolledEventsKeepTheRules() {
        val t = Balance.DEFAULT
        val worlds = (1..8).map { seed -> GameState.new(seed).nights(3 * GameDate.DAYS_PER_YEAR).economyEvents }
        val events = worlds.flatten()
        assertEquals(ROLLED_KINDS.toSet(), events.map { it.kind }.toSet(), "every rolled kind comes up")
        events.forEach { event ->
            assertTrue(event.startDay > GameDate.DAYS_PER_SEASON, "none in the first season: $event")
            val season = (event.startDay - 1) / GameDate.DAYS_PER_SEASON
            assertEquals(season, (event.endDay - 1) / GameDate.DAYS_PER_SEASON, "over by the season's end: $event")
            assertEquals(event.startDay - t.eventNoticeDays.getValue(event.kind), event.announcedOn)
            assertEquals(t.eventDays[event.kind], event.days)
            assertTrue(event.strength in t.eventStrengthPercent.getValue(event.kind))
            val on = GameDate(event.startDay).season
            if (event.kind == DROUGHT) assertEquals(Season.DRY, on, "$event")
            if (event.kind == BUMPER_HARVEST) assertEquals(Season.TYPHOON, on, "after a Rainy season: $event")
        }
        // The five are capped at one running at a time.
        worlds.forEach { world -> world.zipWithNext { a, b -> assertTrue(a.endDay < b.startDay, "$a then $b") } }
    }

    @Test
    fun eachKindRollsItsOwnChanceAndLowHalvesIt() {
        val t = Balance.DEFAULT
        assertEquals(
            mapOf(FUEL_HIKE to 25, CONFLICT_OVERSEAS to 10, DROUGHT to 33, BUMPER_HARVEST to 30, ANIMAL_DISEASE to 8),
            t.eventChancePercent,
        )
        assertEquals(
            mapOf(FUEL_HIKE to 3, CONFLICT_OVERSEAS to 5, DROUGHT to 7, BUMPER_HARVEST to 2, ANIMAL_DISEASE to 3),
            t.eventNoticeDays,
        )
        // Only fuel hikes, always: every season gets one; on Low about half of them.
        val fuelOnly = t.copy(eventChancePercent = mapOf(FUEL_HIKE to 100))
        fun hikes(tunables: Tunables): Int {
            val state = GameState.new(seed = 1, tunables).copy(date = GameDate(GameDate.DAYS_PER_SEASON))
            return (1..400).count { seed -> state.rollEvents(seed, state.date, state.date.next()).isNotEmpty() }
        }
        assertEquals(400, hikes(fuelOnly))
        val low = hikes(fuelOnly.copy(economyEvents = EventFrequency.LOW))
        assertTrue(low in 160..240, "$low of 400")
        // A drought only for a Dry season: rolled at 100% for a Rainy one, none.
        val droughtOnly = t.copy(eventChancePercent = mapOf(DROUGHT to 100))
        val rainy = GameState.new(seed = 1, droughtOnly).copy(date = GameDate(GameDate.DAYS_PER_SEASON))
        assertEquals(emptyList(), rainy.rollEvents(seed = 3, rainy.date, rainy.date.next()))
        val dry = rainy.copy(date = GameDate(GameDate.DAYS_PER_YEAR))
        assertEquals(listOf(DROUGHT), dry.rollEvents(seed = 3, dry.date, dry.date.next()).map { it.kind })
        // Several that hit in one season are placed while they fit (a 21-day conflict leaves no room), never two at
        // once.
        val all = t.copy(eventChancePercent = ROLLED_KINDS.associateWith { 100 })
        val typhoon = GameState.new(seed = 1, all).copy(date = GameDate(2 * GameDate.DAYS_PER_SEASON))
        val seasons = (1..50).map { seed -> typhoon.rollEvents(seed, typhoon.date, typhoon.date.next()) }
        seasons.forEach { rolled ->
            assertTrue(rolled.isNotEmpty())
            rolled.zipWithNext { a, b -> assertTrue(a.endDay < b.startDay, "$a then $b") }
        }
        assertTrue(seasons.any { it.size >= 2 })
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
        val always = Balance.DEFAULT.copy(eventChancePercent = mapOf(FUEL_HIKE to 100))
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
    fun aFuelHikeRaisesFeedAndTheWholesaleBuyPrice() {
        val butcher = GameState.newButcher(seed = 1, off)
        val hike = butcher.with(EconomyEvent(FUEL_HIKE, startDay = 1, days = 14, strength = 20))
        val player = butcher.players.single()
        assertEquals(120, hike.fuelPercent())
        assertEquals((butcher.tunables.feedPrice(player, 10) * 120 + 50) / 100, hike.feedPrice(player, 10))
        val paid = player.cash - hike.act(Action.BuyFeed(10)).players.single().cash
        assertEquals(hike.feedPrice(player, 10), paid)
        // The buy price x (1 + (index - 1) / 2); the sell price unchanged.
        assertEquals(1.10, hike.wholesaleBuyFactor(ItemIds.RICE), 1e-9)
        assertEquals(1.0, hike.wholesaleSellFactor(ItemIds.RICE), 1e-9)
        val normal = butcher.wholesaleBuyTotal(SOLO_PLAYER_ID, ItemIds.CORN, 20)
        val dearer = hike.wholesaleBuyTotal(SOLO_PLAYER_ID, ItemIds.CORN, 20)
        assertTrue(abs(dearer - normal * 1.10) <= 1, "$dearer is 110% of $normal")
        fun sold(state: GameState): Long {
            val withEggs = state.copy(
                players = state.players.map { it.copy(inventory = it.inventory.add(ItemIds.EGG, 10, on = state.date)) },
            )
            val after = withEggs.act(Action.SellWholesale(ItemIds.EGG, 10))
            return after.players.single().cash - withEggs.players.single().cash
        }
        assertEquals(sold(butcher), sold(hike))
    }

    @Test
    fun aConflictRaisesRiceDemandAndCutsTheBudget() {
        val state = GameState.new(seed = 1, off).with(EconomyEvent(CONFLICT_OVERSEAS, 1, 21, strength = 10))
        assertEquals(130, state.goodDemandPercent(ItemIds.RICE))
        assertEquals(100, state.goodDemandPercent(ItemIds.TOMATO))
        assertEquals(110, state.fuelPercent())
        assertEquals(1.05 * sqrt(1.3), state.wholesaleBuyFactor(ItemIds.RICE), 1e-9)
        assertEquals((120L * 600 * 90 + 50) / 100, state.householdBudget())
        // The village buys more rice at the stalls.
        val rice = StallSales.resolve(state, withGoods = true).goods.first { it.itemId == ItemIds.RICE }
        val before = StallSales.resolve(GameState.new(seed = 1, off), withGoods = true).goods
            .first { it.itemId == ItemIds.RICE }
        assertTrue(rice.npcSold > before.npcSold, "${rice.npcSold} > ${before.npcSold}")
    }

    @Test
    fun aDroughtTakesAFifthOfTheVegetablesAndNothingElse() {
        val farmer = GameState.newFarmer(seed = 1, off).copy(weather = Weather.CLEAR)
        val dry = farmer.with(EconomyEvent(DROUGHT, startDay = 1, days = 14, strength = 20))
        // One watering still grows a crop: no second watering until irrigation exists.
        val watered = dry.act(Action.Plant(0, ItemIds.TOMATO)).act(Action.Water(0))
        assertEquals(1, (watered.nights(1).players.single().plots[0] as Plot.Growing).daysGrown)

        fun harvested(state: GameState, cropId: String): Long {
            val ready = Plot.Ready(cropId, daysNeeded = 4, yieldUnits = 25, regrowsLeft = 0)
            val withPlot = state.copy(players = state.players.map { it.copy(plots = listOf(ready)) })
            return withPlot.act(Action.Harvest(0)).players.single().inventory.count(cropId)
        }
        assertEquals(20, harvested(dry, ItemIds.TOMATO))
        assertEquals(25, harvested(farmer, ItemIds.TOMATO))
        assertEquals(25, harvested(dry, ItemIds.RICE)) // the staples are spared
        assertEquals(25, harvested(dry, ItemIds.CORN))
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
    fun anAnimalDiseaseKeepsItsAffectedPlayersFromSellingThatMeat() {
        val butcher = GameState.newButcher(seed = 1, off)
        val first = butcher.players.single()
        val butchers = (1..12).map { first.copy(id = "b$it", name = "B$it") }
        val farmer = first.copy(id = "f", name = "F", livestockPermit = false)
        val disease = EconomyEvent(ANIMAL_DISEASE, startDay = 1, days = 14, strength = 40, itemId = ItemIds.PORK)
        val world = butcher.copy(players = butchers + farmer).with(disease)
        val started = world.eventStarts(disease, seed = 5)
        val affected = started.economyEvents.single().affected.orEmpty()
        // Each permit holder 50/50: some, not all; never a player without the permit; the same seed, the same ones.
        assertTrue(affected.isNotEmpty() && affected.size < butchers.size, "$affected")
        assertTrue("f" !in affected)
        assertEquals(started, world.eventStarts(disease, seed = 5))
        // Demand for pork x 0.6 for everyone; chicken meat untouched.
        assertEquals(60, started.goodDemandPercent(ItemIds.PORK))
        assertEquals(100, started.goodDemandPercent(ItemIds.CHICKEN_MEAT))

        val hit = affected.first()
        val spared = butchers.first { it.id !in affected }.id
        assertTrue(started.salesBlocked(hit, ItemIds.PORK))
        assertTrue(!started.salesBlocked(spared, ItemIds.PORK))
        assertTrue(!started.salesBlocked(hit, ItemIds.CHICKEN_MEAT))
        val ready = started.copy(
            players = started.players.map {
                it.copy(
                    skillMilliXp = mapOf(Skill.LIVESTOCK to 1_000_000),
                    animals = listOf(Animal(id = 1, kind = AnimalKind.PIG, fedDays = 21)),
                    inventory = it.inventory.add(ItemIds.PORK, 5, on = started.date),
                )
            },
        )
        fun by(id: String, action: Action) = reduce(ready, PlayerAction(id, action)).rejection
        val blocked = Rejection.SalesBlocked(ItemIds.PORK)
        assertEquals(blocked, by(hit, Action.SellAnimal(1)))
        assertEquals(blocked, by(hit, Action.StockStall(ItemIds.PORK, 5, Tier.FAIR)))
        assertEquals(blocked, by(hit, Action.SellWholesale(ItemIds.PORK, 5)))
        assertEquals(null, by(spared, Action.StockStall(ItemIds.PORK, 5, Tier.FAIR)))
        assertEquals(null, by(spared, Action.SellAnimal(1)))
        // Buying and butchering stay open to everyone.
        assertEquals(null, by(hit, Action.BuyAnimal(AnimalKind.PIG)))
        assertEquals(null, by(hit, Action.Butcher(1)))
    }

    @Test
    fun aFestivalBoomRaisesBuyersAndTheBudget() {
        val state = GameState.new(seed = 1, off).with(EconomyEvent(FESTIVAL_BOOM, 1, 3, strength = 50))
        assertEquals(150, state.demandMultiplierPercent())
        assertEquals(120L * 600 * 150 / 100, state.householdBudget())
    }

    @Test
    fun eachSeasonsTwoFestivalDaysBoomAndNoOtherDayDoes() {
        // CTL-821: the doc's calendar, two festivals a season, never on a payday.
        val expected = mapOf(
            Season.DRY to listOf(10, 22),
            Season.RAINY to listOf(3, 18),
            Season.TYPHOON to listOf(6, 20),
            Season.COOL to listOf(12, 25),
        )
        val state = GameState.new(seed = 1)
        for (day in 1..GameDate.DAYS_PER_YEAR) {
            val date = GameDate(day)
            val boom = state.copy(date = date).festivalPercent()
            val festival = date.dayOfSeason in expected.getValue(date.season)
            assertEquals(if (festival) 150 else null, boom, "${date.season} ${date.dayOfSeason}")
        }
        expected.values.flatten().forEach { assertTrue(it != 15 && it != 28, "festival on payday $it") }
        assertEquals((120L * 600 * 150 + 50) / 100, state.copy(date = GameDate(10)).householdBudget())
    }

    @Test
    fun theNewsNamesTheFestival() {
        // Rainy 3 is the Planting Festival: announced and starting on the night of Rainy 2, over on its own night.
        val eve = GameState.new(seed = 1).copy(date = GameDate(GameDate.DAYS_PER_SEASON + 2)).nights(1)
        val news = eve.lastNight!!.news.filter { it.event.kind == FESTIVAL_BOOM }
        assertEquals(listOf(NewsKind.ANNOUNCED, NewsKind.STARTS), news.map { it.what })
        assertEquals(listOf("Planting Festival"), news.mapNotNull { it.festival?.name }.distinct())
        val over = eve.nights(1).lastNight!!.news.filter { it.event.kind == FESTIVAL_BOOM }
        assertEquals(listOf(NewsKind.ENDS), over.map { it.what })
        assertEquals("Planting Festival", over.single().festival?.name)
        // Any other event, or a scheduled boom on a day without a festival, has no name.
        val fuel = EconomyEvent(FUEL_HIKE, GameDate.DAYS_PER_SEASON + 3, 14, 20)
        assertEquals(null, EventNews(fuel, NewsKind.STARTS).festival)
        assertEquals(null, EventNews(EconomyEvent(FESTIVAL_BOOM, 4, 1, 50), NewsKind.STARTS).festival)
    }

    @Test
    fun paydaysRaiseTheDemandMultiplierCapped() {
        assertEquals(130, Balance.DEFAULT.calendar.paydayDemandPercent)
        val state = GameState.new(seed = 1, off)
        assertEquals(130, state.copy(date = GameDate(15)).demandMultiplierPercent())
        assertEquals(130, state.copy(date = GameDate(28)).demandMultiplierPercent())
        assertEquals(100, state.copy(date = GameDate(16)).demandMultiplierPercent())
        // A payday storm: 130 × 80 / 100 = 104.
        val storm = Storm(StormStrength.STORM, GameDate(15), GameDate(15), 10)
        assertEquals(104, state.copy(date = GameDate(15), stormToday = storm).demandMultiplierPercent())
        // A payday with a big boom stays at the cap: 130 × 170 / 100 = 221 → 200.
        val capped = state.copy(date = GameDate(28)).with(EconomyEvent(FESTIVAL_BOOM, 28, 1, strength = 70))
        assertEquals(Balance.DEFAULT.maxDemandMultiplierPercent, capped.demandMultiplierPercent())
        assertEquals(200, capped.demandMultiplierPercent())
        // The household budget follows the payday.
        assertEquals((120L * 600 * 130 + 50) / 100, state.copy(date = GameDate(15)).householdBudget())
    }

    @Test
    fun inflationComesOnEachNewYearAfterTheFirst() {
        assertEquals(4, Balance.DEFAULT.inflationPercent)
        val eve = GameState.newFarmer(seed = 1).copy(date = GameDate(GameDate.DAYS_PER_YEAR))
        val after = eve.nights(1)
        assertEquals(GameDate.DAYS_PER_YEAR + 1, after.date.day)
        assertEquals(Season.DRY, after.date.season)
        assertEquals(1_040, after.priceIndexPermille)
        // Year 1 has none; the next New Year adds 4% more.
        assertEquals(GameState.WAGE_INDEX_BASE, GameState.newFarmer(seed = 1).nights(1).priceIndexPermille)
        val year3 = after.copy(date = GameDate(2 * GameDate.DAYS_PER_YEAR)).nights(1)
        assertEquals(1_081, year3.priceIndexPermille)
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
