package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CARROT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StallTest {
    private val GameState.player: Player get() = players.single()

    /**
     * The buyer split is tested on any size of listing: the display room (Design Review B2, see [MarketTest]) is
     * opened up so a listing shows what was stocked. Haggles are off: they have [HaggleTest].
     */
    private val wide =
        Balance.DEFAULT.copy(displayAllowance = 10_000, stallCap = 10_000, haggling = HaggleTunables(chancePercent = 0))

    /** A player with a stall and no perk, holding [tomatoes], at [clock]. */
    private fun seller(tomatoes: Long, clock: Clock = Clock.at(5, 45), regulars: Int = 0): GameState {
        val state = GameState.new(seed = 1, wide)
        val player = state.player.copy(
            clock = clock,
            stall = Stall(),
            regulars = regulars,
            inventory = Inventory.of(TOMATO to tomatoes),
        )
        return state.copy(players = listOf(player))
    }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    /** Stocks every tomato at [tier] and resolves the day, with the day's market per good. */
    private fun day(state: GameState, tier: Tier = Tier.FAIR): StallDay {
        val stocked = state.act(Action.StockStall(TOMATO, state.player.inventory.count(TOMATO), tier))
        return StallSales.resolve(stocked, withGoods = true)
    }

    /** The day's tomato reference price. */
    private val StallDay.price: Double get() = goods.single { it.itemId == TOMATO }.price

    private val StallDay.sold: Long get() = sales.single().sold

    @Test
    fun theReachableShareFollowsTheWaves() {
        assertEquals(1.0, StallSales.reachableShare(Balance.DEFAULT, Clock.at(6, 0)), 1e-9)
        assertEquals(1.0, StallSales.reachableShare(Balance.DEFAULT, Clock.at(5, 15)), 1e-9)
        assertEquals(0.46, StallSales.reachableShare(Balance.DEFAULT, Clock.at(11, 0)), 1e-9) // 4/5 x 20% + 30%
        assertEquals(0.0, StallSales.reachableShare(Balance.DEFAULT, Clock.at(19, 0)), 1e-9)
        assertEquals(0.0, StallSales.reachableShare(Balance.DEFAULT, Clock.at(22, 0)), 1e-9)
    }

    @Test
    fun aStallHoldingTheWholeMarketSellsAllOfD() {
        // Tomato D = 100. Stocking takes 15 minutes, so 05:45 is on display at 06:00. With no NPC floor and the
        // player holding more than every wave's D, the NPC vendors bring nothing.
        val alone = { clock: Clock ->
            seller(1_000, clock).let { it.copy(tunables = it.tunables.copy(npcFloorPercent = 0)) }
        }
        assertEquals(100, day(alone(Clock.at(5, 45))).sold)
        assertEquals(0, day(alone(Clock.at(20, 0))).sold)
    }

    @Test
    fun npcVendorsFillTheGapThePlayerLeaves() {
        // The morning wave is 50 tomatoes; the player shows 35, so the NPC vendors bring the other 15 and both sell
        // out by 10:00.
        val stocked = seller(35).act(Action.StockStall(TOMATO, 35, Tier.FAIR))
        assertEquals(35, StallSales.soldBy(stocked, Clock.at(10, 0)).single().sold)
    }

    @Test
    fun cheaperTiersSellMoreUnits() {
        val cheap = day(seller(200), Tier.CHEAP).sold
        val fair = day(seller(200), Tier.FAIR).sold
        val premium = day(seller(200), Tier.PREMIUM).sold
        assertTrue(cheap > fair && fair > premium, "cheap $cheap, fair $fair, premium $premium")
    }

    @Test
    fun unsoldGoodsGoBackToTheInventoryAndIncomeIsPaidLessTax() {
        val start = seller(200)
        val result = day(start)
        val sale = result.sales.single()
        val player = result.state.player
        assertEquals(200 - sale.sold, player.inventory[TOMATO])
        assertEquals(Stall(), player.stall)

        assertEquals(total(result.price, sale.sold), sale.income)
        assertEquals((sale.income * 2 + 50) / 100, sale.tax)
        assertEquals(start.player.cash + sale.income - sale.tax, player.cash)
    }

    @Test
    fun tiersPriceOffTheReferencePrice() {
        val cheapDay = day(seller(70), Tier.CHEAP)
        val premiumDay = day(seller(70), Tier.PREMIUM)
        val cheap = cheapDay.sales.single()
        val premium = premiumDay.sales.single()
        assertEquals(total(cheapDay.price * 0.88, cheap.sold), cheap.income)
        assertEquals(total(premiumDay.price * 1.15, premium.sold), premium.income)
    }

    @Test
    fun regularsGrowOnAFullFairDayAndShrinkOnAPremiumDay() {
        assertEquals(6, day(seller(200, regulars = 5)).state.player.regulars)
        assertEquals(6, day(seller(200, regulars = 5), Tier.CHEAP).state.player.regulars)
        assertEquals(4, day(seller(200, regulars = 5), Tier.PREMIUM).state.player.regulars)
        assertEquals(0, day(seller(200, regulars = 0), Tier.PREMIUM).state.player.regulars)
        assertEquals(60, day(seller(200, regulars = 60)).state.player.regulars)
    }

    @Test
    fun aStockoutEarnsNoRegular() {
        val result = day(seller(10, regulars = 5))
        assertEquals(10, result.sold)
        assertEquals(5, result.state.player.regulars)
    }

    @Test
    fun aDayWithoutSalesLeavesRegularsAlone() {
        assertEquals(5, day(seller(50, Clock.at(20, 0), regulars = 5)).state.player.regulars)
    }

    @Test
    fun regularsBringBuyers() {
        // More than the market (D = 100): the NPC vendors bring their floor and the split decides.
        assertTrue(day(seller(200, regulars = 30)).sold > day(seller(200)).sold)
    }

    @Test
    fun aVendorStartsWithAStallTenRegularsAndMoreBuyers() {
        val vendor = GameState.newVendor(seed = 1)
        assertEquals(2_000, vendor.player.cash)
        assertEquals(Role.VENDOR, vendor.player.role)
        assertEquals(Stall(), vendor.player.stall)
        assertEquals(10, vendor.player.regulars)

        fun withTomatoes(state: GameState) = state.copy(
            tunables = wide,
            players = listOf(state.player.copy(clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to 60L))),
        )

        // 60 tomatoes against the morning's 50 buyers and the NPC floor: the vendor's weight wins a bigger share.
        fun morning(state: GameState): Long {
            val stocked = withTomatoes(state).act(Action.StockStall(TOMATO, 60, Tier.FAIR))
            return StallSales.soldBy(stocked, Clock.at(10, 0)).single().sold
        }
        val asVendor = morning(vendor)
        val sameRegulars = morning(vendor.copy(players = listOf(vendor.player.copy(role = null))))
        assertTrue(asVendor > sameRegulars, "vendor $asVendor, without the perk $sameRegulars")
    }

    @Test
    fun stockingMovesGoodsAndCostsFifteenMinutesAndThreeStamina() {
        val state = seller(40, Clock.at(7, 0)).act(Action.StockStall(TOMATO, 25, Tier.CHEAP))
        assertEquals(15, state.player.inventory[TOMATO])
        assertEquals(
            listOf(StallListing(TOMATO, listOf(Batch(25, GameDate.FIRST)), Tier.CHEAP, Clock.at(7, 15))),
            state.player.stall!!.listings,
        )
        assertEquals(Clock.at(7, 15), state.player.clock)
        assertEquals(97, state.player.stamina)
    }

    @Test
    fun invalidStockingIsATypedRejection() {
        val open = seller(40, Clock.at(7, 0))
        val noStall = GameState.new(seed = 1)
        assertEquals(Outcome(noStall, Rejection.NoStall), reduce(noStall, Action.StockStall(TOMATO, 1, Tier.FAIR)))
        val cases = listOf(
            Action.StockStall(CARROT, 1, Tier.FAIR) to Rejection.NotTraded(CARROT),
            Action.StockStall(TOMATO, 0, Tier.FAIR) to Rejection.InvalidQuantity(0),
            Action.StockStall(TOMATO, 41, Tier.FAIR) to Rejection.NotEnoughGoods(TOMATO, available = 40),
        )
        cases.forEach { (action, rejection) -> assertEquals(Outcome(open, rejection), reduce(open, action), "$action") }
    }

    @Test
    fun resolvingIsPure() {
        val stocked = seller(120).act(Action.StockStall(TOMATO, 120, Tier.FAIR))
        assertEquals(StallSales.resolve(stocked), StallSales.resolve(stocked))
    }

    @Test
    fun soldByReadsTheSameSplitUpToATime() {
        val stocked = seller(70).act(Action.StockStall(TOMATO, 70, Tier.FAIR))
        val morning = StallSales.soldBy(stocked, Clock.at(10, 0)).single().sold
        val byThree = StallSales.soldBy(stocked, Clock.at(15, 0)).single().sold
        val wholeDay = StallSales.soldBy(stocked, Clock.DAY_END).single().sold
        assertTrue(morning in 1..<byThree && byThree < wholeDay, "$morning, $byThree, $wholeDay")
        assertEquals(StallSales.resolve(stocked).sales.single().sold, wholeDay)
        assertEquals(0, StallSales.soldBy(stocked, Clock.at(6, 0)).single().sold)
    }
}
