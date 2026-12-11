package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CABBAGE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class BoardTest {
    /** A farmer (p1) holding 20 kg of tomato and a vendor (p2), both at 05:00 on day 1. */
    private val world: GameState = GameState.newFarmer(seed = 1).let { state ->
        val farmer = state.players.single().copy(inventory = Inventory.of(TOMATO to 20L))
        val vendor = GameState.newVendor(seed = 1).players.single().copy(id = "p2", name = "Vendor")
        state.copy(players = listOf(farmer, vendor))
    }

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    private fun GameState.refused(id: String, action: Action): Rejection {
        val outcome = reduce(this, PlayerAction(id, action))
        assertEquals(this, outcome.state, "a refusal changes nothing")
        return outcome.rejection!!
    }

    private fun GameState.sleepAll(): GameState = players.fold(this) { s, p -> s.act(p.id, Action.Sleep) }

    @Test
    fun aSellOrderFilledByAnotherPlayerMovesGoodsAndMoneyOnceAndTheFeeGoesToTheFund() {
        val posted = world.act("p1", Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 1))
        val fee = 48L // 3% of 20 × ₱80
        assertEquals(fee, Balance.DEFAULT.boardFee(20, 80))
        assertEquals(world.p("p1").cash - fee, posted.p("p1").cash)
        assertEquals(0, posted.p("p1").inventory.count(TOMATO), "the goods are in the board's storage")
        assertEquals(mapOf(MoneyFlow.BOARD_FEE to -fee), posted.p("p1").flowsToday)
        val order = posted.board.single()
        assertEquals(BoardOrder(1, "p1", OrderSide.SELL, TOMATO, 20, 80, lastDay = 1, order.goods), order)

        // p1 is asleep: the board fills the order without them.
        val away = posted.act("p1", Action.Sleep)
        val filled = away.act("p2", Action.FillOrder(order.id, 15))
        assertEquals(away.p("p2").cash - 15 * 80, filled.p("p2").cash)
        assertEquals(15, filled.p("p2").inventory.count(TOMATO))
        assertEquals(away.p("p1").cash + 15 * 80, filled.p("p1").cash)
        assertEquals(1_200L, filled.p("p1").flowsToday[MoneyFlow.PLAYER_TO_PLAYER])
        assertEquals(-1_200L, filled.p("p2").flowsToday[MoneyFlow.BOARD_PURCHASES])
        assertEquals(5, filled.board.single().quantity)
        assertEquals(
            world.players.sumOf { it.money } - fee,
            filled.players.sumOf { it.money },
            "only the fee leaves the players: the trade itself is counted once",
        )

        assertEquals(Rejection.NotEnoughStock(TOMATO, available = 5), filled.refused("p2", Action.FillOrder(1, 6)))
        val emptied = filled.act("p2", Action.FillOrder(1, 5))
        assertTrue(emptied.board.isEmpty(), "a filled order comes down")
        assertEquals(20, emptied.p("p2").inventory.count(TOMATO))
        assertEquals(Rejection.NoSuchOrder(1), emptied.refused("p2", Action.FillOrder(1, 1)))
    }

    @Test
    fun aBuyOrderHoldsItsMoneyOnTheBoardAndPaysTheSellerWhoFillsIt() {
        val posted = world.act("p2", Action.PostOrder(TOMATO, 10, 70, days = 3, side = OrderSide.BUY))
        val fee = Balance.DEFAULT.boardFee(10, 70) // 21
        assertEquals(world.p("p2").cash - 700 - fee, posted.p("p2").cash)
        assertEquals(700, posted.p("p2").boardCash)
        assertEquals(world.p("p2").money - fee, posted.p("p2").money, "money on the board is still theirs")

        val filled = posted.act("p1", Action.FillOrder(1, 10))
        assertEquals(world.p("p1").cash + 700, filled.p("p1").cash)
        assertEquals(10, filled.p("p1").inventory.count(TOMATO))
        assertEquals(10, filled.p("p2").inventory.count(TOMATO))
        assertEquals(0, filled.p("p2").boardCash)
        assertEquals(700L, filled.p("p1").flowsToday[MoneyFlow.PLAYER_TO_PLAYER])
        assertEquals(-700L, filled.p("p2").flowsToday[MoneyFlow.BOARD_PURCHASES])
        assertTrue(filled.board.isEmpty())
    }

    @Test
    fun unfilledOrdersComeDownOnTheirLastNightGoodsAndMoneyBack() {
        val posted = world
            .act("p1", Action.PostOrder(TOMATO, 20, 80, days = 2))
            .act("p2", Action.PostOrder(CABBAGE, 5, 60, days = 1, side = OrderSide.BUY))
        val cash = posted.p("p2").cash

        val night1 = posted.sleepAll()
        assertEquals(listOf(1), night1.board.map { it.id }, "the buy order's one day is over, the sell order stays")
        assertEquals(
            cash + 300 - Balance.DEFAULT.stallRent,
            night1.p("p2").cash,
            "the money back, the stall's rent paid",
        )
        assertEquals(0, night1.p("p2").boardCash)

        val night2 = night1.sleepAll()
        assertTrue(night2.board.isEmpty())
        val back = night2.p("p1").inventory.batches.getValue(TOMATO)
        assertEquals(listOf(Batch(20, GameDate(1))), back, "the goods come back as they went up, dates kept")
    }

    @Test
    fun goodsOnTheBoardSpoilLikeGoodsAtHome() {
        // Tomato keeps 3 days: bought on day 1, it spoils on night 3, on the board as at home.
        var state = world.act("p1", Action.PostOrder(TOMATO, 20, 80, days = 7))
        repeat(2) { state = state.sleepAll() }
        assertEquals(20, state.board.single().quantity)
        state = state.sleepAll()
        assertTrue(state.board.isEmpty(), "nothing left to sell")
        assertEquals(mapOf(TOMATO to 20L), state.lastNight!!.players.first { it.playerId == "p1" }.spoiled)
    }

    @Test
    fun postingMovesNetWorthOnlyByTheFee() {
        val posted = world.act("p1", Action.PostOrder(TOMATO, 20, 80, days = 1))
        assertEquals(world.netWorth("p1") - 48, posted.netWorth("p1"))
    }

    @Test
    fun theBoardRefusesWhatItCantDo() {
        val posted = world.act("p1", Action.PostOrder(TOMATO, 10, 80, days = 1))
        assertEquals(Rejection.OwnOrder(1), posted.refused("p1", Action.FillOrder(1, 1)))
        assertEquals(Rejection.InvalidDays(0, 7), world.refused("p1", Action.PostOrder(TOMATO, 1, 80, days = 0)))
        assertEquals(Rejection.InvalidDays(8, 7), world.refused("p1", Action.PostOrder(TOMATO, 1, 80, days = 8)))
        assertEquals(Rejection.NotTraded("feed"), world.refused("p1", Action.PostOrder("feed", 1, 80, days = 1)))
        assertEquals(Rejection.InvalidQuantity(0), world.refused("p1", Action.PostOrder(TOMATO, 0, 80, days = 1)))
        assertEquals(Rejection.InvalidAmount(0), world.refused("p1", Action.PostOrder(TOMATO, 1, 0, days = 1)))
        assertEquals(
            Rejection.NotEnoughGoods(TOMATO, available = 20),
            world.refused("p1", Action.PostOrder(TOMATO, 21, 80, days = 1)),
        )
        val broke = world.copy(players = world.players.map { if (it.id == "p2") it.copy(cash = 100) else it })
        assertIs<Rejection.NotEnoughCash>(broke.refused("p2", Action.PostOrder(TOMATO, 2, 50, 1, OrderSide.BUY)))
        assertIs<Rejection.NotEnoughCash>(posted.copy(players = broke.players).refused("p2", Action.FillOrder(1, 2)))
        val wanted = posted.act("p2", Action.PostOrder(CABBAGE, 5, 60, 1, OrderSide.BUY))
        assertEquals(Rejection.NotEnoughGoods(CABBAGE, available = 0), wanted.refused("p1", Action.FillOrder(2, 1)))
    }

    @Test
    fun thePosterCancelsAnOrderGoodsOrMoneyBackTheFeeStaysPaid() {
        val posted = world
            .act("p1", Action.PostOrder(TOMATO, 20, 80, days = 3))
            .act("p2", Action.PostOrder(CABBAGE, 5, 60, days = 3, side = OrderSide.BUY))
        val sellFee = Balance.DEFAULT.boardFee(20, 80)
        val buyFee = Balance.DEFAULT.boardFee(5, 60)

        assertEquals(Rejection.NotYourOrder(1), posted.refused("p2", Action.CancelOrder(1)))
        assertEquals(Rejection.NotYourOrder(2), posted.refused("p1", Action.CancelOrder(2)))

        val sellDown = posted.act("p1", Action.CancelOrder(1))
        assertEquals(listOf(2), sellDown.board.map { it.id })
        assertEquals(listOf(Batch(20, GameDate(1))), sellDown.p("p1").inventory.batches.getValue(TOMATO))
        assertEquals(world.p("p1").cash - sellFee, sellDown.p("p1").cash, "the fee isn't refunded")
        assertEquals(mapOf(MoneyFlow.BOARD_FEE to -sellFee), sellDown.p("p1").flowsToday)

        val buyDown = sellDown.act("p2", Action.CancelOrder(2))
        assertTrue(buyDown.board.isEmpty())
        assertEquals(0, buyDown.p("p2").boardCash)
        assertEquals(world.p("p2").cash - buyFee, buyDown.p("p2").cash, "the held money back, the fee kept")
        assertEquals(world.players.sumOf { it.money } - sellFee - buyFee, buyDown.players.sumOf { it.money })

        assertEquals(Rejection.NoSuchOrder(1), buyDown.refused("p1", Action.CancelOrder(1)))
        val night = buyDown.sleepAll()
        assertEquals(20, night.p("p1").inventory.count(TOMATO), "nothing comes back twice on the last night")
    }

    @Test
    fun anOrderPricedOutsideHalfToTwiceTheWholesaleMidpointIsRefused() {
        val mid = world.wholesaleMidPrice("p1", TOMATO)
        val low = (mid + 1) / 2 // half the midpoint, rounded up: the cheapest price allowed
        val high = mid * 2
        val limits = Rejection.PriceOutOfRange(low - 1, min = low, max = high)
        assertEquals(limits, world.refused("p1", Action.PostOrder(TOMATO, 1, low - 1, days = 1)))
        assertEquals(
            limits.copy(price = high + 1),
            world.refused("p1", Action.PostOrder(TOMATO, 1, high + 1, days = 1)),
        )
        assertEquals(
            limits.copy(price = high + 1),
            world.refused("p2", Action.PostOrder(TOMATO, 1, high + 1, days = 1, side = OrderSide.BUY)),
            "buy orders too",
        )
        assertEquals(low, world.act("p1", Action.PostOrder(TOMATO, 1, low, days = 1)).board.single().price)
        assertEquals(high, world.act("p1", Action.PostOrder(TOMATO, 1, high, days = 1)).board.single().price)

        val wide = world.copy(tunables = world.tunables.copy(boardMinPricePercent = 10, boardMaxPricePercent = 1_000))
        wide.act("p1", Action.PostOrder(TOMATO, 1, high + 1, days = 1))
    }

    @Test
    fun anOpenOrderSurvivesASaveAndAnOldSaveLoadsWithAnEmptyBoard() {
        val posted = world
            .act("p1", Action.PostOrder(TOMATO, 20, 80, days = 3))
            .act("p2", Action.PostOrder(CABBAGE, 5, 60, days = 3, side = OrderSide.BUY))
        assertEquals(DecodeResult.Ok(posted, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(posted)))

        val saved = Json.parseToJsonElement(SaveCodec.encode(world)).jsonObject
        val v6State = JsonObject(saved.getValue("state").jsonObject - "board" - "nextOrderId")
        val v6 = JsonObject(mapOf("version" to JsonPrimitive(6), "state" to v6State)).toString()
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v6))
        assertEquals(6, loaded.fromVersion)
        assertEquals(world, loaded.state)
    }

    /** [world] on day 3: p1 holds 10 tomatoes from day 1 (tomato keeps 3 days: they spoil tonight) and 10 from today. */
    private val spoilingDay: GameState = world.copy(date = GameDate(3)).let { state ->
        val mixed = Inventory().add(TOMATO, 10, GameDate(1)).add(TOMATO, 10, GameDate(3))
        state.copy(players = state.players.map { if (it.id == "p1") it.copy(inventory = mixed) else it })
    }

    @Test
    fun aSellOrderFillsFromTheUnitsThatKeepOnlyTheSpoilingOnesStayAndSpoilOnTheBoard() {
        val posted = spoilingDay.act("p1", Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 3))
        val order = posted.board.single()
        assertEquals(10, posted.keepingForFill("p2", order))
        assertEquals(
            Rejection.NotEnoughFresh(TOMATO, keeping = 10),
            posted.refused("p2", Action.FillOrder(order.id, 11)),
        )

        val filled = posted.act("p2", Action.FillOrder(order.id, 10))
        assertEquals(
            listOf(Batch(10, GameDate(3))),
            filled.p("p2").inventory.batches.getValue(TOMATO),
            "the fresh ones",
        )
        assertEquals(listOf(Batch(10, GameDate(1))), filled.board.single().goods, "the spoiling ones stay")
        assertEquals(0, filled.keepingForFill("p2", filled.board.single()))
        assertEquals(
            Rejection.NotEnoughFresh(TOMATO, keeping = 0),
            filled.refused("p2", Action.FillOrder(order.id, 1)),
        )

        val night = filled.sleepAll()
        assertTrue(night.board.isEmpty(), "they spoiled on the board")
        assertEquals(mapOf(TOMATO to 10L), night.lastNight!!.players.first { it.playerId == "p1" }.spoiled)
        assertEquals(10, night.p("p2").inventory.count(TOMATO), "the buyer's tomatoes kept")
    }

    @Test
    fun aBuyOrderTakesOnlyTheFillersUnitsThatKeepAtTheBuyerOldestOfThoseFirst() {
        val wanted = spoilingDay.act("p2", Action.PostOrder(TOMATO, 15, 70, days = 3, side = OrderSide.BUY))
        val order = wanted.board.single()
        assertEquals(10, wanted.keepingForFill("p1", order))
        assertEquals(Rejection.NotEnoughFresh(TOMATO, keeping = 10), wanted.refused("p1", Action.FillOrder(1, 15)))

        val filled = wanted.act("p1", Action.FillOrder(1, 6))
        assertEquals(listOf(Batch(6, GameDate(3))), filled.p("p2").inventory.batches.getValue(TOMATO))
        assertEquals(
            listOf(Batch(10, GameDate(1)), Batch(4, GameDate(3))),
            filled.p("p1").inventory.batches.getValue(TOMATO),
            "the spoiling units stay with the filler",
        )
    }

    @Test
    fun aBuyOrderFilledWithSpoilingUnitsOnlyIsRefusedEvenWhenTheFillerKeepsThemLonger() {
        // p1 has an ice box (its tomatoes keep 2 more days at home) but the buyer hasn't: the fewer days count.
        val old = spoilingDay.copy(
            players = spoilingDay.players.map {
                if (it.id == "p1") it.copy(iceBox = true, inventory = Inventory().add(TOMATO, 10, GameDate(1))) else it
            },
        )
        val wanted = old.act("p2", Action.PostOrder(TOMATO, 5, 70, days = 3, side = OrderSide.BUY))
        assertEquals(Rejection.NotEnoughFresh(TOMATO, keeping = 0), wanted.refused("p1", Action.FillOrder(1, 5)))

        // With an ice box at both ends they keep, and the fill goes through.
        val both = wanted.copy(players = wanted.players.map { it.copy(iceBox = true) })
        assertEquals(5, both.keepingForFill("p1", both.board.single()))
        assertEquals(5, both.act("p1", Action.FillOrder(1, 5)).p("p2").inventory.count(TOMATO))
    }

    @Test
    fun aFillRecordsTheTradeForBothPartiesWithTheOtherPlayerUnitsAndPesos() {
        val sell = world.act("p1", Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 1))
        val filled = sell.act("p2", Action.FillOrder(1, 15))
        assertEquals(
            listOf(BoardTrade(1, OrderSide.SELL, TOMATO, 15, 1_200, otherPlayerId = "p1", posted = false)),
            filled.p("p2").boardTradesToday,
        )
        assertEquals(
            listOf(BoardTrade(1, OrderSide.SELL, TOMATO, 15, 1_200, otherPlayerId = "p2", posted = true)),
            filled.p("p1").boardTradesToday,
        )

        val buy = world.act("p2", Action.PostOrder(TOMATO, 10, 70, days = 3, side = OrderSide.BUY))
        val sold = buy.act("p1", Action.FillOrder(1, 4))
        assertEquals(
            BoardTrade(1, OrderSide.BUY, TOMATO, 4, 280, otherPlayerId = "p2", posted = false),
            sold.p("p1").boardTradesToday.single(),
        )
        assertEquals(
            BoardTrade(1, OrderSide.BUY, TOMATO, 4, 280, otherPlayerId = "p1", posted = true),
            sold.p("p2").boardTradesToday.single(),
        )
    }

    @Test
    fun aRefusedFillRecordsNoTrade() {
        val posted = world.act("p1", Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 1))
        posted.refused("p2", Action.FillOrder(1, 21))
        posted.refused("p1", Action.FillOrder(1, 1))
        assertTrue(posted.players.all { it.boardTradesToday.isEmpty() })
    }

    @Test
    fun theNightMovesTodaysTradesToThePlayerNightAndClearsThem() {
        val filled = world.act("p1", Action.PostOrder(TOMATO, quantity = 20, price = 80, days = 2))
            .act("p2", Action.FillOrder(1, 5))
            .act("p2", Action.FillOrder(1, 3))
        val night = filled.sleepAll()
        val summary = night.lastNight!!.players
        assertEquals(2, summary.first { it.playerId == "p2" }.boardTrades.size)
        assertEquals(
            listOf(5L to 400L, 3L to 240L),
            summary.first { it.playerId == "p1" }.boardTrades.map { it.units to it.pesos },
        )
        assertTrue(night.players.all { it.boardTradesToday.isEmpty() }, "the next day starts empty")
    }

    @Test
    fun aVersion63SaveLoadsWithNoBoardTradesToday() {
        assertEquals(75, SaveCodec.CURRENT_VERSION)
        val text = SaveCodec.encode(world).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":63")
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(63, loaded.fromVersion)
        assertTrue(loaded.state.players.all { it.boardTradesToday.isEmpty() })
        assertEquals(world, loaded.state)
    }
}
