package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COCONUT_MILK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.HALO_HALO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PET_TREAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-926 (D-904): festival stalls players rent for the afternoon, their sales at night, the save. */
class FestivalStallsTest {
    private val fiesta = GameDate(22) // Dry 22, Village Fiesta
    private val thanksgiving = GameDate(62) // Typhoon 6, Rice Harvest Thanksgiving
    private val neighborsDay = GameDate(76) // Typhoon 20, Neighbors' Day
    private val ordinary = GameDate(23)

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.with(id: String, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(id: String, action: Action): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.sleepAll(): GameState =
        players.fold(this) { s, p -> if (s.date == date) s.act(p.id, Action.Sleep) else s }

    /** Farmers "p1" and "p2" on [on] at 12:00 with ₱2,000, 80 stamina and 40 pork bought that day; no storms. */
    private fun world(on: GameDate = fiesta): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val first = farmer.players.single().copy(
            clock = Clock.at(12, 0),
            cash = 2_000,
            stamina = 80,
            inventory = Inventory().add(PORK, 40, on),
        )
        return farmer.copy(
            date = on,
            players = listOf(first, first.copy(id = "p2", name = "Maria")),
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        )
    }

    // Renting

    @Test
    fun theNumbersAreTheTickets() {
        val f = Balance.DEFAULT.festivalStalls
        assertEquals(4, f.slots)
        assertEquals(150L, f.rentPesos)
        assertEquals(170, f.buyerPercent)
        assertEquals(30, f.poolPercent)
        assertEquals(170, f.ownGoodsPercent)
        assertEquals(2L, f.roastPigPool)
        assertEquals(4L, f.roastPigFiestaPool)
        assertEquals(setOf(PORK, "chicken_meat", EGG, "whole_roast_pig"), f.ownGoods.getValue("Village Fiesta").toSet())
        assertEquals(listOf("FISH"), f.ownGoods["Rainy Day Bazaar"])
        assertNull(f.ownGoods["Neighbors' Day"])
    }

    @Test
    fun aSlotIsRentedForThePesosIntoTheVillageFund() {
        val rented = world().act("p1", Action.RentFestivalStall(2))
        assertEquals(listOf(FestivalStall(2, "p1")), rented.festivalStalls)
        assertEquals(2_000L - 150, rented.p("p1").cash)
        assertEquals(-150L, rented.p("p1").flowsToday[MoneyFlow.FESTIVAL_STALL_RENT])
        assertEquals(FlowClass.TRANSFER, MoneyFlow.FESTIVAL_STALL_RENT.flowClass)
        assertTrue(MoneyFlow.FESTIVAL_STALL_RENT in FUND_INCOME)
        // An errand: 10 minutes, no stamina.
        assertEquals(Clock.at(12, 10), rented.p("p1").clock)
        assertEquals(80, rented.p("p1").stamina)

        // At night the Village Fund takes the rent in, on top of what it takes without it.
        val fundWithout = world().noTownProjects().sleepAll().villageFund
        assertEquals(fundWithout + 150, rented.noTownProjects().sleepAll().villageFund)

        // The rent follows inflation.
        val inflated = world().copy(priceIndexPermille = 1_040)
        assertEquals(156L, inflated.festivalStallRent())
        assertEquals(2_000L - 156, inflated.act("p1", Action.RentFestivalStall(0)).p("p1").cash)
    }

    @Test
    fun everyRefusalInOrder() {
        val rent = Action.RentFestivalStall(0)
        val closed = Rejection.StallClosed(Clock.at(12, 0), Clock.at(21, 0))
        // Not a food-cart day: an ordinary day, events off, a typhoon landed.
        assertEquals(Rejection.NoFestivalToday, world(ordinary).refused("p1", rent))
        val off = world().let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        assertEquals(Rejection.NoFestivalToday, off.refused("p1", rent))
        val typhoon = world().copy(stormToday = Storm(StormStrength.TYPHOON, fiesta, GameDate(20), 40))
        assertEquals(Rejection.NoFestivalToday, typhoon.refused("p1", rent))
        // The hours: from 12:00, an errand that ends by 21:00; before the cash is looked at.
        val broke = world().with("p1") { it.copy(cash = 0) }
        assertEquals(closed, broke.with("p1") { it.copy(clock = Clock.at(11, 50)) }.refused("p1", rent))
        assertNull(world().with("p1") { it.copy(clock = Clock.at(20, 50)) }.refused("p1", rent))
        assertEquals(closed, world().with("p1") { it.copy(clock = Clock.at(20, 55)) }.refused("p1", rent))
        // No such slot, a slot taken, one a player.
        assertEquals(Rejection.NoSuchSlot(4), world().refused("p1", Action.RentFestivalStall(4)))
        assertEquals(Rejection.NoSuchSlot(-1), world().refused("p1", Action.RentFestivalStall(-1)))
        val taken = world().act("p2", rent)
        assertEquals(Rejection.SlotTaken(0), taken.refused("p1", rent))
        assertEquals(Rejection.AlreadyRented, taken.refused("p2", Action.RentFestivalStall(1)))
        // Then the cash.
        assertEquals(
            Rejection.NotEnoughCash(150, 100),
            world().with("p1") { it.copy(cash = 100) }.refused("p1", rent),
        )
        // The screen's function says the same.
        assertEquals(Rejection.SlotTaken(0), taken.festivalStallRefusal(taken.p("p1"), 0))
        assertNull(taken.festivalStallRefusal(taken.p("p1"), 1))
    }

    @Test
    fun nothingIsRentableOnALandfallFestivalOrWithEventsOff() {
        val superTyphoon = world().copy(stormToday = Storm(StormStrength.SUPER_TYPHOON, fiesta, GameDate(20), 70))
        val off = world().let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        listOf(superTyphoon, off).forEach { state ->
            (0 until 4).forEach {
                assertEquals(Rejection.NoFestivalToday, state.festivalStallRefusal(state.p("p1"), it))
            }
            assertEquals(0L, state.festivalPool(PORK))
        }
        // A plain storm keeps the festival.
        val storm = world().copy(stormToday = Storm(StormStrength.STORM, fiesta, GameDate(20), 10))
        assertNull(storm.refused("p1", Action.RentFestivalStall(0)))
    }

    // Stocking

    @Test
    fun stockingTakesTheOldestFromTheBagOntoTheRentedSlotOnly() {
        assertEquals(Rejection.NoFestivalStall, world().refused("p1", Action.StockFestivalStall(PORK, 5, Tier.FAIR)))
        val rented = world().act("p1", Action.RentFestivalStall(1))
            .with("p1") { it.copy(inventory = it.inventory.add(PORK, 3, GameDate(21))) }
        val stocked = rented.act("p1", Action.StockFestivalStall(PORK, 25, Tier.CHEAP))
        val listing = stocked.festivalStallOf("p1")!!.listings.single()
        assertEquals(PORK, listing.itemId)
        assertEquals(Tier.CHEAP, listing.tier)
        assertEquals(listOf(Batch(3, GameDate(21)), Batch(22, fiesta)), listing.batches)
        assertEquals(Clock.at(12, 25), listing.stockedAt) // rented by 12:10, set up in 15 min
        assertEquals(18L, stocked.p("p1").inventory.count(PORK))
        // No display limit beyond the bag: far past the stall's daily display room.
        assertTrue(25 > Balance.DEFAULT.displayLimit(PORK, 0))
        // The player's own stall is untouched.
        assertEquals(rented.p("p1").stall, stocked.p("p1").stall)
        assertEquals(rented.p("p1").shownToday, stocked.p("p1").shownToday)
    }

    @Test
    fun stockingRefusesGoodsNeverTradedAndKeepsTheRules() {
        val rented = world().act("p1", Action.RentFestivalStall(0)).with("p1") {
            it.copy(
                inventory = it.inventory.add(PET_TREAT, 2, fiesta).add(HALO_HALO, 2, fiesta)
                    .add(COCONUT_MILK, 2, fiesta),
            )
        }
        listOf(PET_TREAT, HALO_HALO, COCONUT_MILK, "hoe").forEach {
            assertEquals(Rejection.NotSellable(it), rented.refused("p1", Action.StockFestivalStall(it, 1, Tier.FAIR)))
        }
        assertFalse(Balance.DEFAULT.festivalSellable(PET_TREAT))
        assertTrue(Balance.DEFAULT.festivalSellable(FestivalStallTunables.WHOLE_ROAST_PIG))
        assertEquals(Rejection.InvalidQuantity(0), rented.refused("p1", Action.StockFestivalStall(PORK, 0, Tier.FAIR)))
        assertEquals(
            Rejection.NotEnoughGoods(PORK, 40),
            rented.refused("p1", Action.StockFestivalStall(PORK, 41, Tier.FAIR)),
        )
        assertEquals(
            Rejection.StallClosed(Clock.at(12, 0), Clock.at(21, 0)),
            rented.with("p1") { it.copy(clock = Clock.at(20, 50)) }
                .refused("p1", Action.StockFestivalStall(PORK, 1, Tier.FAIR)),
        )
    }

    @Test
    fun takeBackReturnsAListingToTheBagWithItsDays() {
        val stocked = world().act("p1", Action.RentFestivalStall(0))
            .act("p1", Action.StockFestivalStall(PORK, 10, Tier.FAIR))
            .act("p1", Action.StockFestivalStall(PORK, 5, Tier.PREMIUM))
        val back = stocked.act("p1", Action.UnstockFestivalStall(PORK))
        assertTrue(back.festivalStallOf("p1")!!.listings.isEmpty())
        assertEquals(listOf(Batch(40, fiesta)), back.p("p1").inventory.batches[PORK])
        assertEquals(Rejection.NothingOnStall, back.refused("p1", Action.UnstockFestivalStall(PORK)))
        assertEquals(Rejection.NoFestivalStall, back.refused("p2", Action.UnstockFestivalStall(PORK)))
    }

    // The pool

    @Test
    fun thePoolIsTheDayDemandTimesThePoolAndTheBuyersAndTheFestivalsOwnGoodsAgain() {
        val atFiesta = world(fiesta)
        val atNeighbors = world(neighborsDay)
        // Every festival's boom brings 1.5× the buyers (the day's demand multiplier).
        assertEquals(150, atFiesta.demandMultiplierPercent())
        assertEquals(150, atNeighbors.demandMultiplierPercent())
        // Pork: 35 a day × 1.5 × 30% × 1.7 = 26.8 -> 27; the Fiesta's own: × 1.7 again = 45.5 -> 46.
        assertEquals(35L, atFiesta.dailyDemand(PORK))
        assertTrue(atFiesta.isFestivalOwnGood(PORK))
        assertFalse(atNeighbors.isFestivalOwnGood(PORK))
        assertEquals(46L, atFiesta.festivalPool(PORK))
        assertEquals(27L, atNeighbors.festivalPool(PORK))
        // Rice is the Thanksgiving's own (120 × 1.5 × 0.3 × 1.7 × 1.7 = 156.1), not the Fiesta's (91.8).
        assertEquals(92L, atFiesta.festivalPool(RICE))
        assertEquals(156L, world(thanksgiving).festivalPool(RICE))
        // Categories count too (the Bazaar's fish).
        assertTrue(world(GameDate(46)).isFestivalOwnGood(TILAPIA)) // Rainy 18, Rainy Day Bazaar
        assertFalse(atFiesta.isFestivalOwnGood(TILAPIA))
        // The roast pig's pool is fixed: 2 a festival, 4 at the Fiesta; nothing on other days.
        assertEquals(4L, atFiesta.festivalPool(FestivalStallTunables.WHOLE_ROAST_PIG))
        assertEquals(2L, atNeighbors.festivalPool(FestivalStallTunables.WHOLE_ROAST_PIG))
        assertEquals(0L, world(ordinary).festivalPool(FestivalStallTunables.WHOLE_ROAST_PIG))
        assertEquals(0L, world(ordinary).festivalPool(PORK))
        // A good nobody buys has no pool.
        assertEquals(0L, atFiesta.festivalPool(PET_TREAT))
    }

    @Test
    fun thePoolIsSplitByStockAndTheRemainderGoesToTheEarliestStocked() {
        // Pool 46 pork at the Fiesta; p1 shows 20 from 12:25, p2 40 from 12:55: 46 × 20/60 = 15.3, 46 × 40/60 = 30.7.
        val evening = world()
            .act("p1", Action.RentFestivalStall(0))
            .act("p1", Action.StockFestivalStall(PORK, 20, Tier.FAIR))
            .with("p2") { it.copy(clock = Clock.at(12, 30)) }
            .act("p2", Action.RentFestivalStall(3))
            .act("p2", Action.StockFestivalStall(PORK, 40, Tier.FAIR))
        val night = evening.sleepAll()
        val summary = night.lastNight!!
        val p1 = summary.players.single { it.playerId == "p1" }.festivalSales.single()
        val p2 = summary.players.single { it.playerId == "p2" }.festivalSales.single()
        assertEquals(16L, p1.sold) // 15 + the remainder's unit
        assertEquals(30L, p2.sold)
        assertTrue(p1.festival && p2.festival)
        assertEquals(20L, p1.stocked)
        // At the stall's price of the day, the stall's tax.
        val price = summary.goods.single { it.itemId == PORK }.price
        assertEquals(total(price, 16), p1.income)
        assertEquals((p1.income * 2 + 50) / 100, p1.tax)
        // The festival sales aren't the stall's: the night's stall sales hold none.
        assertTrue(summary.players.all { it.sales.none { s -> s.festival } })
        // The stalls are cleared.
        assertTrue(night.festivalStalls.isEmpty())
    }

    @Test
    fun aStockUnderThePoolSellsWholeAndCashAndTaxFollow() {
        val evening = world(neighborsDay)
            .act("p1", Action.RentFestivalStall(0))
            .act("p1", Action.StockFestivalStall(PORK, 10, Tier.PREMIUM))
        val cashBefore = evening.p("p1").cash
        val night = evening.sleepAll()
        val sale = night.lastNight!!.players.single { it.playerId == "p1" }.festivalSales.single()
        assertEquals(10L, sale.sold)
        val price = night.lastNight!!.goods.single { it.itemId == PORK }.price
        assertEquals(total(price * Balance.DEFAULT.premiumPricePercent / 100.0, 10), sale.income)
        val flows = night.lastNight!!.players.single { it.playerId == "p1" }.flows
        assertEquals(sale.income, flows[MoneyFlow.TOWN_BUYERS])
        assertEquals(-sale.tax, flows[MoneyFlow.SALES_TAX])
        // Cash: the sale less tax, less the stall rent the night charges every lease.
        val rent = night.lastNight!!.players.single { it.playerId == "p1" }.rent
        assertEquals(cashBefore + sale.income - sale.tax - rent, night.p("p1").cash)
    }

    @Test
    fun unsoldGoodsComeHomeWithTheirDays() {
        // 200 kg of rice bought on Typhoon 1 at the Thanksgiving: pool 156.
        val bought = GameDate(57)
        val evening = world(thanksgiving)
            .with("p1") { it.copy(inventory = Inventory().add(RICE, 200, bought)) }
            .act("p1", Action.RentFestivalStall(0))
            .act("p1", Action.StockFestivalStall(RICE, 200, Tier.FAIR))
        assertEquals(0L, evening.p("p1").inventory.count(RICE))
        val night = evening.sleepAll()
        val pool = evening.festivalPool(RICE)
        assertEquals(156L, pool)
        assertEquals(pool, night.lastNight!!.players.single { it.playerId == "p1" }.festivalSales.single().sold)
        assertEquals(listOf(Batch(200 - pool, bought)), night.p("p1").inventory.batches[RICE])
    }

    @Test
    fun theStallMarketIsTheSameWithOrWithoutFestivalStalls() {
        val base = world().with("p1") { it.copy(inventory = it.inventory.add(TOMATO, 10, fiesta)) }
        val without = base.sleepAll().lastNight!!
        val with = base.act("p1", Action.RentFestivalStall(0))
            .act("p1", Action.StockFestivalStall(PORK, 10, Tier.FAIR))
            .sleepAll().lastNight!!
        assertEquals(without.goods, with.goods)
        assertEquals(without.players.map { it.sales }, with.players.map { it.sales })
    }

    // Save

    @Test
    fun aRentedStallRoundTripsAndAVersion38SaveLoadsWithNone() {
        assertEquals(71, SaveCodec.CURRENT_VERSION)
        val rented = world().act("p1", Action.RentFestivalStall(1))
            .act("p1", Action.StockFestivalStall(PORK, 5, Tier.FAIR))
        assertEquals(DecodeResult.Ok(rented, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(rented)))

        val plain = world()
        // As version 38 wrote it: no `festivalStalls` tunables, no rented stalls.
        val root = Json.parseToJsonElement(SaveCodec.encode(plain)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "festivalStalls")
        val old = JsonObject(
            root + ("version" to JsonPrimitive(38)) +
                ("state" to JsonObject(state - "festivalStalls" + ("tunables" to tunables))),
        ).toString()
        assertFalse("festivalStalls" in old)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(38, loaded.fromVersion)
        assertEquals(plain, loaded.state)
        // A current world passes through the migration unchanged.
        assertEquals(state, SaveCodec.festivalStalls(state))
    }
}
