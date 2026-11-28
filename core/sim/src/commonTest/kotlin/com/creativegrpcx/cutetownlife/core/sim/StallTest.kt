package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StallTest {
    private val GameState.player: Player get() = players.single()

    /** A player with a stall and no perk, holding [tomatoes], at [clock]. */
    private fun seller(tomatoes: Long, clock: Clock = Clock.at(5, 45), regulars: Int = 0): GameState {
        val state = GameState.new(seed = 1)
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

    /** Stocks every tomato at [tier] and resolves the day; [npcShare] 0 leaves the player alone at market. */
    private fun day(
        state: GameState,
        tier: Tier = Tier.FAIR,
        npcShare: Int = Balance.DEFAULT.npcVendorSharePercent,
    ): StallDay {
        val stocked = state.act(Action.StockStall(TOMATO, state.player.inventory.count(TOMATO), tier))
        return StallSales.resolve(stocked, npcShare)
    }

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
    fun aStallAloneAtMarketSellsTheReachableShareOfD() {
        // Tomato D = 100. Stocking takes 15 minutes, so 05:45 is on display at 06:00.
        assertEquals(100, day(seller(1_000, Clock.at(5, 45)), npcShare = 0).sold)
        assertEquals(46, day(seller(1_000, Clock.at(10, 45)), npcShare = 0).sold)
        assertEquals(0, day(seller(1_000, Clock.at(18, 45)), npcShare = 0).sold)
        assertEquals(0, day(seller(1_000, Clock.at(20, 0)), npcShare = 0).sold)
    }

    @Test
    fun withNpcVendorsEqualInStockAndTierThePlayerGetsHalf() {
        // The NPC vendors bring 70% of the morning wave's 50 buyers = 35 tomatoes at Fair; the player brings 35.
        val stocked = seller(35).act(Action.StockStall(TOMATO, 35, Tier.FAIR))
        assertEquals(25, StallSales.soldBy(stocked, Clock.at(10, 0)).single().sold)
    }

    @Test
    fun cheaperTiersSellMoreUnits() {
        val cheap = day(seller(70), Tier.CHEAP).sold
        val fair = day(seller(70), Tier.FAIR).sold
        val premium = day(seller(70), Tier.PREMIUM).sold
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

        val price = StallSales.referencePrice(Balance.DEFAULT, TOMATO, listed = 200)
        assertEquals(total(price, sale.sold), sale.income)
        assertEquals((sale.income * 2 + 50) / 100, sale.tax)
        assertEquals(start.player.cash + sale.income - sale.tax, player.cash)
    }

    @Test
    fun tiersPriceOffTheReferencePrice() {
        val cheap = day(seller(70), Tier.CHEAP).sales.single()
        val premium = day(seller(70), Tier.PREMIUM).sales.single()
        val reference = StallSales.referencePrice(Balance.DEFAULT, TOMATO, listed = 70)
        assertEquals(total(reference * 0.88, cheap.sold), cheap.income)
        assertEquals(total(reference * 1.15, premium.sold), premium.income)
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
        assertTrue(day(seller(70, regulars = 30)).sold > day(seller(70)).sold)
    }

    @Test
    fun aVendorStartsWithAStallTenRegularsAndMoreBuyers() {
        val vendor = GameState.newVendor(seed = 1)
        assertEquals(6_000, vendor.player.cash)
        assertEquals(Role.VENDOR, vendor.player.role)
        assertEquals(Stall(), vendor.player.stall)
        assertEquals(10, vendor.player.regulars)

        fun withTomatoes(state: GameState) = state.copy(
            players = listOf(state.player.copy(clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to 70L))),
        )
        val asVendor = day(withTomatoes(vendor)).sold
        val sameRegulars = day(withTomatoes(vendor.copy(players = listOf(vendor.player.copy(role = null))))).sold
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
            Action.StockStall(EGG, 1, Tier.FAIR) to Rejection.NotTraded(EGG),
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
