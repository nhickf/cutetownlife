package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CABBAGE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CARROT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_MEAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CORN
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CRAB
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGGPLANT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.MILKFISH
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.ROUND_SCAD
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SQUID
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TUNA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WholesaleTest {
    /** The base population: the village demand table as it stands. */
    private val pop = Balance.DEFAULT.basePopulation

    private val GameState.player: Player get() = players.single()

    private fun at(clock: Clock, cash: Long = 10_000, inventory: Inventory = Inventory()): GameState {
        val state = GameState.new(seed = 1)
        return state.copy(players = listOf(state.player.copy(clock = clock, cash = cash, inventory = inventory)))
    }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.withStock(itemId: String, stock: Long) = copy(
        wholesaleStock =
            wholesaleStock + (itemId to stock),
    )

    @Test
    fun normalStockIsOnePointTwoDaysOfDemand() {
        assertEquals(
            mapOf(
                RICE to 144L,
                TOMATO to 120L,
                EGGPLANT to 96L,
                CABBAGE to 108L,
                CORN to 84L,
                EGG to 288L,
                CHICKEN_MEAT to 30L,
                PORK to 42L,
                // Fish (CTL-701).
                TILAPIA to 48L,
                MILKFISH to 30L,
                ROUND_SCAD to 30L,
                SQUID to 12L,
                CRAB to 7L,
                TUNA to 12L,
            ),
            Wholesale.openingStock(Balance.DEFAULT, pop),
        )
        assertEquals(Wholesale.openingStock(Balance.DEFAULT, pop), GameState.new(seed = 1).wholesaleStock)
    }

    @Test
    fun atNormalStockTomatoBuysAt49AndSellsAt39() {
        // Design Review E4: 12% either side of the middle price (44).
        assertEquals(49.28, Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, stock = 120, Clock.at(5, 30)), 1e-9)
        assertEquals(38.72, Wholesale.sellPrice(Balance.DEFAULT, pop, TOMATO, stock = 120), 1e-9)

        val bought = at(Clock.at(5, 30)).act(Action.BuyWholesale(TOMATO, 1))
        assertEquals(10_000 - 49, bought.player.cash)
        val sold = at(Clock.at(7, 0), inventory = Inventory.of(TOMATO to 1L)).act(Action.SellWholesale(TOMATO, 1))
        assertEquals(10_000 + 39, sold.player.cash)
    }

    @Test
    fun aTradeMovesCashStockAndInventoryAndCostsTenMinutesAndTwoStamina() {
        val state = at(Clock.at(5, 0)).act(Action.BuyWholesale(TOMATO, 10))
        assertEquals(10_000 - 504, state.player.cash) // midpoint of the quotes at stock 120 and 110, x 10
        assertEquals(110, state.wholesaleStock[TOMATO])
        assertEquals(10, state.player.inventory[TOMATO])
        assertEquals(Clock.at(5, 10), state.player.clock)
        assertEquals(98, state.player.stamina)

        val sold = state.act(Action.SellWholesale(TOMATO, 10))
        assertEquals(120, sold.wholesaleStock[TOMATO])
        assertEquals(null, sold.player.inventory[TOMATO])
        assertEquals(96, sold.player.stamina)
    }

    @Test
    fun buyingThenSellingTheSameGoodTheSameHourLosesAbout24Percent() {
        // Design Review E4: the 12% spread either side means a round trip loses 24% of the middle price (21% of
        // what was paid), so reselling the market's own stock never pays.
        val start = at(Clock.at(5, 0))
        val bought = start.act(Action.BuyWholesale(TOMATO, 10))
        val sold = bought.act(Action.SellWholesale(TOMATO, 10))
        val paid = start.player.cash - bought.player.cash
        val got = sold.player.cash - bought.player.cash
        val middle = (Pricing.wholesale(80, 120.0, 120.0) + Pricing.wholesale(80, 120.0, 110.0)) / 2 * 10
        assertEquals(504, paid)
        assertEquals(396, got)
        assertEquals(0.24, (paid - got) / middle, 0.005)
        assertEquals(start.wholesaleStock, sold.wholesaleStock)
    }

    @Test
    fun sellingLowersTheNextQuoteAndBuyingRaisesIt() {
        val start = at(Clock.at(6, 0), inventory = Inventory.of(TOMATO to 100L))
        val before = start.wholesaleStock.getValue(TOMATO)

        val afterSale = start.act(Action.SellWholesale(TOMATO, 100)).wholesaleStock.getValue(TOMATO)
        assertTrue(
            Wholesale.sellPrice(Balance.DEFAULT, pop, TOMATO, afterSale) <
                Wholesale.sellPrice(Balance.DEFAULT, pop, TOMATO, before),
        )
        assertTrue(
            Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, afterSale, Clock.at(6, 0)) <
                Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, before, Clock.at(6, 0)),
        )

        val afterBuy = start.act(Action.BuyWholesale(TOMATO, 50)).wholesaleStock.getValue(TOMATO)
        assertTrue(
            Wholesale.sellPrice(Balance.DEFAULT, pop, TOMATO, afterBuy) >
                Wholesale.sellPrice(Balance.DEFAULT, pop, TOMATO, before),
        )
        assertTrue(
            Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, afterBuy, Clock.at(6, 0)) >
                Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, before, Clock.at(6, 0)),
        )
    }

    @Test
    fun theBuyPriceFollowsTheBuyersOwnHour() {
        // Design Review B4: base before 06:00, +5% from 06:00, +10% from 08:00.
        fun paid(clock: Clock) = 10_000 - at(clock).act(Action.BuyWholesale(TOMATO, 10)).player.cash
        assertEquals(504, paid(Clock.at(5, 30)))
        assertEquals(529, paid(Clock.at(7, 0))) // the same midpoint x 1.05 = 528.9
        assertEquals(554, paid(Clock.at(9, 0))) // x 1.1 = 554.1
        fun quote(clock: Clock) = Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, 120, clock)
        assertEquals(1.05, quote(Clock.at(7, 0)) / quote(Clock.at(5, 30)), 1e-9)
        assertEquals(1.10, quote(Clock.at(9, 0)) / quote(Clock.at(5, 30)), 1e-9)
        // The steps fall on the hour.
        assertEquals(quote(Clock.at(5, 30)), quote(Clock.at(5, 59)))
        assertEquals(quote(Clock.at(7, 0)), quote(Clock.at(6, 0)))
        assertEquals(quote(Clock.at(7, 0)), quote(Clock.at(7, 59)))
        assertEquals(quote(Clock.at(9, 0)), quote(Clock.at(8, 0)))
    }

    @Test
    fun sharedStockGoesInTheOrderActionsReachTheEngine() {
        // Two players at one market: p1 is at 09:00 on its own clock, p2 still at 05:00. Whoever reaches reduce
        // first takes the stock; the other's own early clock doesn't hold any back for it, and stock never goes below 0.
        val two = at(Clock.at(9, 0), cash = 100_000).let { state ->
            state.copy(players = state.players + state.player.copy(id = "p2", clock = Clock.at(5, 0)))
        }
        fun buy(state: GameState, id: String, units: Long) =
            reduce(state, PlayerAction(id, Action.BuyWholesale(TOMATO, units)))
        val first = buy(two, "p1", 100).state
        assertEquals(20, first.wholesaleStock[TOMATO])
        assertEquals(Rejection.NotEnoughStock(TOMATO, available = 20), buy(first, "p2", 21).rejection)
        val second = buy(first, "p2", 20).state
        assertEquals(0, second.wholesaleStock[TOMATO])
        // The other order: p2 first, at the dawn price but the same stock rule.
        val swapped = buy(two, "p2", 100).state
        assertEquals(20, swapped.wholesaleStock[TOMATO])
        assertEquals(Rejection.NotEnoughStock(TOMATO, available = 20), buy(swapped, "p1", 21).rejection)
        // Each pays by its own hour: p1's 100 at 09:00 cost 10% more than p2's 100 at 05:00 from the same stock.
        val p1Paid = 100_000 - first.players.first { it.id == "p1" }.cash
        val p2Paid = 100_000 - swapped.players.first { it.id == "p2" }.cash
        assertEquals(p2Paid * 1.1, p1Paid.toDouble(), 1.0)
    }

    @Test
    fun sellingHasNoLateSurcharge() {
        val early = at(Clock.at(7, 0), inventory = Inventory.of(TOMATO to 10L)).act(Action.SellWholesale(TOMATO, 10))
        val late = at(Clock.at(9, 0), inventory = Inventory.of(TOMATO to 10L)).act(Action.SellWholesale(TOMATO, 10))
        assertEquals(early.player.cash, late.player.cash)
    }

    @Test
    fun theMarketTakesTradesUntilTen() {
        val closed = at(Clock.at(10, 30))
        assertEquals(Outcome(closed, Rejection.MarketClosed), reduce(closed, Action.BuyWholesale(TOMATO, 1)))
        assertEquals(Rejection.MarketClosed, reduce(at(Clock.at(10, 0)), Action.BuyWholesale(TOMATO, 1)).rejection)
        assertTrue(reduce(at(Clock.at(9, 55)), Action.BuyWholesale(TOMATO, 1)).accepted)
    }

    @Test
    fun stockDriftsThirtyPercentBackTowardNormalEachNight() {
        val emptied = at(Clock.at(20, 0)).withStock(TOMATO, 0)
        assertEquals(36, emptied.act(Action.Sleep).wholesaleStock[TOMATO]) // R = 120
        assertEquals(190, Wholesale.drifted(Balance.DEFAULT, pop, TOMATO, 220))
        assertEquals(120, Wholesale.drifted(Balance.DEFAULT, pop, TOMATO, 120))
        assertEquals(43, Wholesale.drifted(Balance.DEFAULT, pop, RICE, 0)) // 30% of 144 = 43.2
    }

    @Test
    fun invalidTradesAreTypedRejections() {
        val open = at(Clock.at(5, 30), cash = 100, inventory = Inventory.of(TOMATO to 5L))
        val cases = listOf(
            Action.BuyWholesale(CARROT, 1) to Rejection.NotTraded(CARROT),
            Action.SellWholesale("banana", 1) to Rejection.NotTraded("banana"),
            Action.BuyWholesale(TOMATO, 0) to Rejection.InvalidQuantity(0),
            Action.SellWholesale(TOMATO, -3) to Rejection.InvalidQuantity(-3),
            Action.BuyWholesale(TOMATO, 121) to Rejection.NotEnoughStock(TOMATO, available = 120),
            Action.BuyWholesale(TOMATO, 3) to Rejection.NotEnoughCash(needed = 149, available = 100),
            Action.SellWholesale(TOMATO, 6) to Rejection.NotEnoughGoods(TOMATO, available = 5),
            Action.SellWholesale(RICE, 1) to Rejection.NotEnoughGoods(RICE, available = 0),
        )
        cases.forEach { (action, rejection) -> assertEquals(Outcome(open, rejection), reduce(open, action), "$action") }
    }

    @Test
    fun aTradeRefusedForStaminaLeavesTheStockAlone() {
        val tired = at(Clock.at(7, 0)).let { it.copy(players = listOf(it.player.copy(stamina = 1))) }
        assertEquals(Outcome(tired, Rejection.NotEnoughStamina(2, 1)), reduce(tired, Action.BuyWholesale(TOMATO, 5)))
    }
}
