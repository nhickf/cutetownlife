package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGGPLANT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The sprint 2 PO decisions on sprint 1's rules (CTL-201), one test per acceptance criterion. */
class RuleFixesTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    /**
     * A player with a stall holding [units] tomatoes at 05:45, so a stocking is on display at 06:00. The display
     * room is opened up: these rules are about regulars and the buyer split, not effective listings (MarketTest).
     */
    private fun stallWith(units: Long, regulars: Int = 5, role: Role? = null, at: Clock = Clock.at(5, 45)) =
        GameState.new(seed = 1, Balance.DEFAULT.copy(displayAllowance = 10_000, stallCap = 10_000)).withPlayer {
            it.copy(
                clock = at,
                stall = Stall(),
                regulars = regulars,
                role = role,
                inventory = Inventory.of(TOMATO to units),
            )
        }

    /** The smallest Fair listing (from 06:00) that is gone at [hour]:00 but not an hour earlier. */
    private fun unitsSellingOutAt(hour: Int): Long = (1L..100L).first { units ->
        val stocked = stallWith(units).act(Action.StockStall(TOMATO, units, Tier.FAIR))
        StallSales.soldBy(stocked, Clock.at(hour, 0)).single().sold == units &&
            StallSales.soldBy(stocked, Clock.at(hour - 1, 0)).single().sold < units
    }

    private fun regularsAfter(units: Long, tier: Tier, regulars: Int = 5): Int =
        stallWith(units, regulars).act(Action.StockStall(TOMATO, units, tier)).act(Action.Sleep).player.regulars

    // Decision 2: regulars.

    @Test
    fun aFairDaySellingOutAtOnePmGainsARegular() {
        assertEquals(6, regularsAfter(unitsSellingOutAt(13), Tier.FAIR))
    }

    @Test
    fun aFairDaySellingOutAtNineGainsNothing() {
        assertEquals(5, regularsAfter(unitsSellingOutAt(9), Tier.FAIR))
    }

    @Test
    fun aStallFirstStockedAfterTheMorningGainsARegular() {
        val afternoon = stallWith(
            20,
            at = Clock.at(14, 45),
        ).act(Action.StockStall(TOMATO, 20, Tier.FAIR)).act(Action.Sleep)
        assertEquals(6, afternoon.player.regulars)
    }

    @Test
    fun aPremiumDayLosesARegularAndRegularsStopAtSixty() {
        assertEquals(4, regularsAfter(200, Tier.PREMIUM))
        assertEquals(60, regularsAfter(200, Tier.FAIR, regulars = 60))
    }

    // Decision 3: NPC vendors restock every wave.

    @Test
    fun npcVendorsTopUpAtTheStartOfEveryWave() {
        // The afternoon wave is 30 buyers of tomato. A player showing 21 from 15:00 leaves the NPC vendors 9 to
        // bring then (Design Review B2); the morning and noon waves they fill alone (50 + 20).
        val stocked = stallWith(21, regulars = 0, at = Clock.at(14, 45)).act(Action.StockStall(TOMATO, 21, Tier.FAIR))
        val day = StallSales.resolve(stocked, withGoods = true)
        assertEquals(21, day.sales.single().sold)
        assertEquals(50 + 20 + 9, day.goods.single { it.itemId == TOMATO }.npcBrought)
    }

    @Test
    fun anAfternoonStallNoLongerSellsMorePerKgThanAMorningOne() {
        listOf(10L, 20L, 40L).forEach { units ->
            val morning = StallSales.resolve(stallWith(units).act(Action.StockStall(TOMATO, units, Tier.FAIR)))
            val afternoon = StallSales.resolve(
                stallWith(units, at = Clock.at(14, 45)).act(Action.StockStall(TOMATO, units, Tier.FAIR)),
            )
            val perKgMorning = morning.sales.single().sold.toDouble() / units
            val perKgAfternoon = afternoon.sales.single().sold.toDouble() / units
            assertTrue(perKgAfternoon <= perKgMorning, "$units: morning $perKgMorning, afternoon $perKgAfternoon")
        }
    }

    // Decision 6: the season at planting, and the eggplant regrow.

    /** Sleeps with no storm on the way, so growth tests aren't hit by a landfall (see StormsTest). */
    private fun GameState.sleepWithoutStorms(): GameState =
        copy(storms = emptyList(), tunables = tunables.copy(stormTenthsPerSeason = emptyMap())).act(Action.Sleep)

    private fun GameState.waterIfDry(plot: Int = 0): GameState {
        val current = player.plots[plot]
        return if (current is Plot.Growing && !current.wateredToday) act(Action.Water(plot)) else this
    }

    @Test
    fun aCropPlantedOnTheLastDryDayKeepsItsDryDaysAndYield() {
        val farm = GameState.newFarmer(seed = 1).withPlayer { it.copy(role = null) }
        var state = farm.copy(date = GameDate(GameDate.DAYS_PER_SEASON)).act(Action.Plant(0, TOMATO))
        val planted = state.player.plots[0] as Plot.Growing
        assertEquals(4, planted.daysNeeded) // Dry is tomato's best season
        assertEquals(25, planted.yieldUnits)
        while (state.player.plots[0] !is Plot.Ready) state = state.waterIfDry().sleepWithoutStorms()
        assertEquals(Season.RAINY, state.date.season)
        assertEquals(GameDate.DAYS_PER_SEASON + 4, state.date.day)
        assertEquals(25, state.act(Action.Harvest(0)).player.inventory[TOMATO])
    }

    @Test
    fun eggplantRegrowsInCeilOfHalfItsCatalogDaysFromTheFirstHarvest() {
        // The farmer's first eggplant needs 4 days (5 x 0.9, rounded down); the regrow is ceil(5 / 2) = 3 for anyone.
        val rainy = GameState.newFarmer(seed = 1).copy(date = GameDate(GameDate.DAYS_PER_SEASON + 1))
        var state = rainy.act(Action.Plant(0, EGGPLANT))
        assertEquals(4, (state.player.plots[0] as Plot.Growing).daysNeeded)
        while (state.player.plots[0] !is Plot.Ready) state = state.waterIfDry().sleepWithoutStorms()
        state = state.act(Action.Harvest(0))
        val regrowing = state.player.plots[0]
        assertIs<Plot.Growing>(regrowing)
        assertEquals(3, regrowing.daysNeeded)
        val firstHarvest = state.date.day
        while (state.player.plots[0] !is Plot.Ready) state = state.waterIfDry().sleepWithoutStorms()
        assertEquals(firstHarvest + 3, state.date.day)
        assertEquals(44, state.act(Action.Harvest(0)).player.inventory[EGGPLANT]) // same 22 kg twice
    }

    // Decision 7: midpoint pricing.

    private fun seller(units: Long) = GameState.new(seed = 1).withPlayer {
        it.copy(clock = Clock.at(6, 0), cash = 0, inventory = Inventory.of(TOMATO to units))
    }

    @Test
    fun aBigSalePaysTheMidpointOfTheQuotesBeforeAndAfter() {
        val state = seller(100).act(Action.SellWholesale(TOMATO, 100))
        val midpoint =
            (
                Wholesale.sellPrice(Balance.DEFAULT, Balance.DEFAULT.basePopulation, TOMATO, 120) +
                    Wholesale.sellPrice(Balance.DEFAULT, Balance.DEFAULT.basePopulation, TOMATO, 220)
                ) /
                2
        assertEquals(total(midpoint, 100), state.player.cash)
        assertEquals(220, state.wholesaleStock[TOMATO])
    }

    @Test
    fun twoHalfSalesPayAboutTheSameAsOneBigOne() {
        val once = seller(100).act(Action.SellWholesale(TOMATO, 100)).player.cash
        val twice = seller(100).act(Action.SellWholesale(TOMATO, 50)).act(Action.SellWholesale(TOMATO, 50)).player.cash
        assertTrue(kotlin.math.abs(once - twice) <= 100, "once $once, twice $twice") // within P1 per kg
    }

    @Test
    fun aBigBuyAlsoPaysTheMidpoint() {
        val state = GameState.new(seed = 1).withPlayer { it.copy(clock = Clock.at(6, 0), cash = 10_000) }
            .act(Action.BuyWholesale(TOMATO, 60))
        val midpoint =
            (
                Wholesale.buyPrice(Balance.DEFAULT, Balance.DEFAULT.basePopulation, TOMATO, 120, Clock.at(6, 0)) +
                    Wholesale.buyPrice(Balance.DEFAULT, Balance.DEFAULT.basePopulation, TOMATO, 60, Clock.at(6, 0))
                ) /
                2
        assertEquals(10_000 - total(midpoint, 60), state.player.cash)
    }

    // Decision 8: the vendor's bigger share.

    @Test
    fun theVendorsBuyerWeightIsOnePointZeroFiveTimesANonVendors() {
        Tier.entries.forEach { tier ->
            val vendor = StallSales.buyerWeight(Balance.DEFAULT, tier, regulars = 10, role = Role.VENDOR)
            val other = StallSales.buyerWeight(Balance.DEFAULT, tier, regulars = 10, role = null)
            assertEquals(1.05, vendor / other, 1e-12, "$tier")
        }
        // 60 at Fair against the morning wave's 50 buyers and the NPC vendors' 25% floor (12.5): the vendor's
        // bigger share shows in the split.
        fun morningSales(role: Role?): Long {
            val stocked = stallWith(60, regulars = 0, role = role).act(Action.StockStall(TOMATO, 60, Tier.FAIR))
            return StallSales.soldBy(stocked, Clock.at(10, 0)).single().sold
        }
        assertEquals(41, morningSales(role = null)) // 50 x 60 / 72.5 = 41.4
        assertEquals(42, morningSales(Role.VENDOR)) // 50 x 63 / 75.5 = 41.7
    }

    // Decision 9: rent becomes debt; three unpaid nights suspend the stall.

    private val brokeVendor = GameState.newVendor(seed = 1).withPlayer { it.copy(cash = 0) }

    @Test
    fun rentWithNoCashBecomesDebtAndCashStaysZero() {
        val state = brokeVendor.act(Action.Sleep)
        assertEquals(0, state.player.cash)
        assertEquals(100, state.player.debt)
        assertEquals(100, state.lastNight!!.players.single().debt)
    }

    @Test
    fun partOfTheRentCanBePaid() {
        val state = brokeVendor.withPlayer { it.copy(cash = 40) }.act(Action.Sleep)
        assertEquals(0, state.player.cash)
        assertEquals(60, state.player.debt)
    }

    @Test
    fun debtIsPaidFirstFromTheNextIncome() {
        val owing = brokeVendor.act(Action.Sleep).act(Action.Sleep) // P200 owed
        val paid = owing.act(Action.Pay(250))
        assertEquals(0, paid.player.debt)
        assertEquals(50, paid.player.cash)

        // Stall income at night pays the debt before the night's rent is charged.
        val selling = owing.withPlayer { it.copy(clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to 40L)) }
            .act(Action.StockStall(TOMATO, 40, Tier.FAIR))
            .act(Action.Sleep)
        val sale = selling.lastNight!!.players.single().sales.single()
        assertEquals(sale.income - sale.tax - 200 - 100, selling.player.cash)
        assertEquals(0, selling.player.debt)
    }

    @Test
    fun threeUnpaidNightsSuspendTheStallUntilTheDebtIsPaid() {
        // Rice keeps 30 days, so the goods outlast the test.
        var state = brokeVendor.withPlayer { it.copy(inventory = Inventory.of(RICE to 10L)) }
        repeat(2) { state = state.act(Action.Sleep) }
        assertTrue(reduce(state, Action.StockStall(RICE, 1, Tier.FAIR)).accepted, "two unpaid nights don't suspend")

        state = state.act(Action.Sleep)
        assertEquals(300, state.player.debt)
        assertEquals(
            Outcome(state, Rejection.StallSuspended(debt = 300)),
            reduce(state, Action.StockStall(RICE, 1, Tier.FAIR)),
        )

        val partly = state.act(Action.Pay(200))
        assertEquals(
            Rejection.StallSuspended(debt = 100),
            reduce(partly, Action.StockStall(RICE, 1, Tier.FAIR)).rejection,
        )

        val cleared = partly.act(Action.Pay(100))
        assertEquals(0, cleared.player.unpaidRentDays)
        assertTrue(reduce(cleared, Action.StockStall(RICE, 1, Tier.FAIR)).accepted)
    }

    @Test
    fun aWholesaleSaleAlsoPaysDebtFirst() {
        val owing = GameState.new(seed = 1).withPlayer {
            it.copy(
                clock = Clock.at(6, 0),
                cash = 0,
                debt = 100,
                unpaidRentDays = 1,
                inventory = Inventory.of(TOMATO to 10L),
            )
        }
        val state = owing.act(Action.SellWholesale(TOMATO, 10))
        val income = Wholesale.sellTotal(Balance.DEFAULT, Balance.DEFAULT.basePopulation, TOMATO, 120, 10)
        assertEquals(0, state.player.debt)
        assertEquals(income - 100, state.player.cash)
    }
}
