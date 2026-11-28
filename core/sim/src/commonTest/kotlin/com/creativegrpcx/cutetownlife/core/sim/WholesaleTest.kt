package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CABBAGE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CARROT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_MEAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CORN
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGGPLANT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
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
            ),
            Wholesale.openingStock(Balance.DEFAULT, pop),
        )
        assertEquals(Wholesale.openingStock(Balance.DEFAULT, pop), GameState.new(seed = 1).wholesaleStock)
    }

    @Test
    fun atNormalStockTomatoBuysAt46AndSellsAt42() {
        assertEquals(46.2, Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, stock = 120, Clock.at(7, 0)), 1e-9)
        assertEquals(41.8, Wholesale.sellPrice(Balance.DEFAULT, pop, TOMATO, stock = 120), 1e-9)

        val bought = at(Clock.at(7, 0)).act(Action.BuyWholesale(TOMATO, 1))
        assertEquals(10_000 - 46, bought.player.cash)
        val sold = at(Clock.at(7, 0), inventory = Inventory.of(TOMATO to 1L)).act(Action.SellWholesale(TOMATO, 1))
        assertEquals(10_000 + 42, sold.player.cash)
    }

    @Test
    fun aTradeMovesCashStockAndInventoryAndCostsTenMinutesAndTwoStamina() {
        val state = at(Clock.at(6, 0)).act(Action.BuyWholesale(TOMATO, 10))
        assertEquals(10_000 - 472, state.player.cash) // midpoint of the quotes at stock 120 and 110, x 10
        assertEquals(110, state.wholesaleStock[TOMATO])
        assertEquals(10, state.player.inventory[TOMATO])
        assertEquals(Clock.at(6, 10), state.player.clock)
        assertEquals(98, state.player.stamina)

        val sold = state.act(Action.SellWholesale(TOMATO, 10))
        assertEquals(120, sold.wholesaleStock[TOMATO])
        assertEquals(null, sold.player.inventory[TOMATO])
        assertEquals(96, sold.player.stamina)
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
    fun buyingAtNineCostsTenPercentMoreThanAtSeven() {
        val early = 10_000 - at(Clock.at(7, 0)).act(Action.BuyWholesale(TOMATO, 10)).player.cash
        val late = 10_000 - at(Clock.at(9, 0)).act(Action.BuyWholesale(TOMATO, 10)).player.cash
        assertEquals(472, early)
        assertEquals(519, late) // the same midpoint x 1.1 = 519.2
        assertEquals(
            1.1,
            Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, 120, Clock.at(9, 0)) /
                Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, 120, Clock.at(7, 0)),
            1e-9,
        )
        assertEquals(
            Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, 120, Clock.at(7, 59)),
            Wholesale.buyPrice(Balance.DEFAULT, pop, TOMATO, 120, Clock.at(7, 0)),
        )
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
        val open = at(Clock.at(7, 0), cash = 100, inventory = Inventory.of(TOMATO to 5L))
        val cases = listOf(
            Action.BuyWholesale(CARROT, 1) to Rejection.NotTraded(CARROT),
            Action.SellWholesale("banana", 1) to Rejection.NotTraded("banana"),
            Action.BuyWholesale(TOMATO, 0) to Rejection.InvalidQuantity(0),
            Action.SellWholesale(TOMATO, -3) to Rejection.InvalidQuantity(-3),
            Action.BuyWholesale(TOMATO, 121) to Rejection.NotEnoughStock(TOMATO, available = 120),
            Action.BuyWholesale(TOMATO, 3) to Rejection.NotEnoughCash(needed = 139, available = 100),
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
