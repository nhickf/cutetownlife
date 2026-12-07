package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContractsTest {
    /** A farmer (p1) holding 20 kg of tomato and 200 kg of rice, and a vendor (p2), both at 05:00 on day 1. */
    private val world: GameState = GameState.newFarmer(seed = 1).let { state ->
        val farmer = state.players.single().copy(inventory = Inventory.of(TOMATO to 20L, RICE to 200L))
        val vendor = GameState.newVendor(seed = 1).players.single().copy(id = "p2", name = "Vendor")
        state.copy(players = listOf(farmer, vendor))
    }

    private val price: Long = world.wholesaleMidPrice("p2", TOMATO)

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

    private fun GameState.night(id: String): PlayerNight = lastNight!!.players.first { it.playerId == id }

    /** The vendor offers to buy [kgPerDay] of [itemId] a night for [days] nights from tomorrow; the farmer signs. */
    private fun signed(itemId: String = TOMATO, kgPerDay: Long = 10, days: Int = 7, from: GameState = world) = from
        .act("p2", Action.OfferContract(itemId, kgPerDay, from.wholesaleMidPrice("p2", itemId), days))
        .act("p1", Action.AcceptContract(1))

    @Test
    fun aDeliveryMovesGoodsAndMoneyOnceAndTheBuyerPaysTheFeeAtSigning() {
        val offered = world.act("p2", Action.OfferContract(TOMATO, kgPerDay = 10, price = price, days = 7))
        assertEquals(world.p("p2").cash, offered.p("p2").cash, "nothing is paid for an offer")
        val contract = offered.contracts.single()
        assertEquals(Contract(1, "p2", OrderSide.BUY, TOMATO, 10, price, 7, startsIn = 1, offeredOn = 1), contract)

        val signed = offered.act("p1", Action.AcceptContract(1))
        val fee = Balance.DEFAULT.boardFee(70, price)
        assertEquals(offered.p("p2").cash - fee, signed.p("p2").cash)
        assertEquals(mapOf(MoneyFlow.BOARD_FEE to -fee), signed.p("p2").flowsToday)
        assertEquals(offered.p("p1").cash, signed.p("p1").cash, "the seller pays no fee")
        assertEquals(2, signed.contracts.single().firstDay)

        // Night 1 comes before the first delivery.
        val day2 = signed.sleepAll()
        assertEquals(20, day2.p("p1").inventory.count(TOMATO))
        assertEquals(0L, day2.night("p1").contractSales)

        val day3 = day2.sleepAll()
        assertEquals(10, day3.p("p1").inventory.count(TOMATO))
        assertEquals(10, day3.p("p2").inventory.count(TOMATO))
        assertEquals(10 * price, day3.night("p1").flows[MoneyFlow.PLAYER_TO_PLAYER])
        assertEquals(-10 * price, day3.night("p2").flows[MoneyFlow.BOARD_PURCHASES])
        assertEquals(10 * price, day3.night("p1").contractSales)
        assertNull(day3.night("p1").flows[MoneyFlow.CONTRACT_PENALTY], "a full delivery owes nothing")
        assertEquals(10, day3.contracts.single().delivered)
    }

    @Test
    fun aPartSigningLeavesTheRestOpenAndTheFeeIsPaidOnThePart() {
        val third = world.p("p1").copy(id = "p3", name = "Farmer 2")
        val three = world.copy(players = world.players + third)
        val offered = three.act("p2", Action.OfferContract(TOMATO, kgPerDay = 10, price = price, days = 7))
        val part = offered.act("p1", Action.AcceptContract(1, kgPerDay = 4))

        val fee = Balance.DEFAULT.boardFee(4L * 7, price)
        assertEquals(offered.p("p2").cash - fee, part.p("p2").cash, "the fee on the 4 kg signed")
        assertEquals(
            listOf(
                Contract(1, "p2", OrderSide.BUY, TOMATO, 6, price, 7, startsIn = 1, offeredOn = 1),
                Contract(2, "p2", OrderSide.BUY, TOMATO, 4, price, 7, 1, 1, signedBy = "p1", firstDay = 2),
            ),
            part.contracts,
        )
        assertEquals(3, part.nextContractId)

        // Another farmer signs the rest: the offer is gone and each part delivers on its own.
        val all = part.act("p3", Action.AcceptContract(1))
        assertEquals(listOf("p3" to 6L, "p1" to 4L), all.contracts.map { it.signedBy to it.kgPerDay })
        val day3 = all.sleepAll().sleepAll()
        assertEquals(10, day3.p("p2").inventory.count(TOMATO))
        assertEquals(4 * price, day3.night("p1").contractSales)
        assertEquals(6 * price, day3.night("p3").contractSales)

        // A part is at least 2 kg and less than all; it counts toward the cap on both sides.
        assertEquals(Rejection.InvalidContractPart(1, 2, 9), offered.refused("p1", Action.AcceptContract(1, 1)))
        assertEquals(Rejection.InvalidContractPart(11, 2, 9), offered.refused("p1", Action.AcceptContract(1, 11)))
        val full = (1..2).fold(offered) { s, _ ->
            s.act("p2", Action.OfferContract(RICE, 2, s.wholesaleMidPrice("p2", RICE), 7))
        }
        assertEquals(Rejection.TooManyContracts(3), full.refused("p1", Action.AcceptContract(1, 4)))
        assertEquals(1, full.act("p1", Action.AcceptContract(1)).contracts.count { it.signed }, "all of it still fits")
    }

    @Test
    fun aShortDeliveryPaysTheBuyerThePenalty() {
        // Tomatoes from day 2, so the last 5 kg still keep on night 3 (CTL-848: day 1's would spoil that night).
        val fresh = world.copy(
            players = world.players.map {
                if (it.id == "p1") it.copy(inventory = Inventory.of(TOMATO to 20L, on = GameDate(2))) else it
            },
        )
        val day3 = signed(kgPerDay = 15, from = fresh).sleepAll().sleepAll()
        assertEquals(15, day3.p("p2").inventory.count(TOMATO))
        // Night 3: 5 kg left of the 15 due, 10 missing at 20% of their value.
        val day4 = day3.sleepAll()
        val penalty = (10 * price * 20 + 50) / 100
        assertEquals(5 * price, day4.night("p1").flows[MoneyFlow.PLAYER_TO_PLAYER])
        assertEquals(-penalty, day4.night("p1").flows[MoneyFlow.CONTRACT_PENALTY])
        assertEquals(penalty, day4.night("p2").flows[MoneyFlow.CONTRACT_PENALTY])
        assertEquals(20L to 10L, day4.contracts.single().let { it.delivered to it.missed })
        // The night summary names the contract's night for each side (CTL-826).
        val delivery = ContractNight(1, TOMATO, seller = true, units = 5, pesos = 5 * price, missing = 10, penalty)
        assertEquals(listOf(delivery), day4.night("p1").contracts)
        assertEquals(listOf(delivery.copy(seller = false)), day4.night("p2").contracts)
        // Between the two of them, the contract's money nets to zero.
        val kinds = listOf(MoneyFlow.PLAYER_TO_PLAYER, MoneyFlow.BOARD_PURCHASES, MoneyFlow.CONTRACT_PENALTY)
        assertEquals(0L, day4.lastNight!!.players.sumOf { p -> kinds.sumOf { p.flows[it] ?: 0L } })
    }

    /**
     * Day 3, a contract for 10 kg of tomato a night from tonight; the farmer holds [batches] (tomato keeps 3 nights: a
     * batch from day 1 spoils tonight).
     */
    private fun deliveringTonight(vararg batches: Batch): GameState {
        val day3 = GameDate(3)
        val contract = Contract(1, "p2", OrderSide.BUY, TOMATO, 10, price, 7, 1, 2, signedBy = "p1", firstDay = 3)
        val farmer = world.p("p1").copy(inventory = Inventory().addAll(TOMATO, batches.toList()))
        return world.copy(
            date = day3,
            players = listOf(farmer, world.p("p2")),
            contracts = listOf(contract),
            nextContractId = 2,
        )
    }

    @Test
    fun aDeliveryTakesOnlyUnitsThatKeepAnotherNightAndTheSpoilingOnesStayWithTheSeller() {
        val old = Batch(10, GameDate(1))
        val fresh = Batch(10, GameDate(3))
        val day4 = deliveringTonight(old, fresh).sleepAll()
        // The fresh batch goes; the old one would spoil tonight, so it stays and spoils at the farmer's (CTL-848).
        assertEquals(listOf(Batch(10, GameDate(3))), day4.p("p2").inventory.batches[TOMATO])
        assertEquals(10L, day4.night("p1").spoiled[TOMATO])
        assertNull(day4.night("p2").spoiled[TOMATO], "the vendor paid for tomatoes that keep")
        assertEquals(0, day4.p("p1").inventory.count(TOMATO))
        assertNull(day4.night("p1").flows[MoneyFlow.CONTRACT_PENALTY], "a full delivery owes nothing")
        assertEquals(10L to 0L, day4.contracts.single().let { it.delivered to it.missed })
    }

    @Test
    fun holdingOnlyUnitsThatSpoilTonightIsAShortDeliveryWithThePenalty() {
        val day4 = deliveringTonight(Batch(10, GameDate(1))).sleepAll()
        val penalty = (10 * price * 20 + 50) / 100
        assertEquals(0, day4.p("p2").inventory.count(TOMATO))
        assertEquals(10L, day4.night("p1").spoiled[TOMATO])
        assertNull(day4.night("p1").flows[MoneyFlow.PLAYER_TO_PLAYER])
        assertEquals(-penalty, day4.night("p1").flows[MoneyFlow.CONTRACT_PENALTY])
        assertEquals(penalty, day4.night("p2").flows[MoneyFlow.CONTRACT_PENALTY])
        assertEquals(0L to 10L, day4.contracts.single().let { it.delivered to it.missed })
    }

    @Test
    fun aUnitThatKeepsAtTheSellerButSpoilsAtTheBuyerStays() {
        // The farmer's house upgrade keeps its day-1 tomatoes a night longer; the vendor's home doesn't (CTL-848: they
        // must keep at both ends).
        val upgraded = deliveringTonight(Batch(10, GameDate(1))).let { s ->
            s.copy(players = s.players.map { if (it.id == "p1") it.copy(houseUpgrade1 = true) else it })
        }
        val day4 = upgraded.sleepAll()
        assertEquals(0, day4.p("p2").inventory.count(TOMATO))
        assertEquals(10, day4.p("p1").inventory.count(TOMATO), "kept at the farmer's")
        assertEquals(10L, day4.contracts.single().missed)
    }

    @Test
    fun aBuyerShortOfCashPaysWhatItCanAndTheRestIsDebt() {
        val day2 = signed().sleepAll()
        // No stall (no rent) and ₱100 left: the delivery takes the ₱100 and the rest is owed to the Village Fund.
        val broke = day2.copy(
            players = day2.players.map {
                if (it.id ==
                    "p2"
                ) {
                    it.copy(cash = 100, stall = null)
                } else {
                    it
                }
            },
        )
        val day3 = broke.sleepAll()
        assertEquals(0, day3.p("p2").cash)
        assertEquals(10 * price - 100, day3.p("p2").debt)
        assertEquals(10, day3.p("p2").inventory.count(TOMATO), "the goods arrive all the same")
        assertEquals(10 * price, day3.night("p1").contractSales, "the seller is paid in full")
    }

    @Test
    fun aContractEndsOnItsLastNight() {
        // Rice keeps 30 days: 7 nights of 10 kg from night 2 to night 8.
        var state = signed(itemId = RICE, days = 7)
        repeat(7) { state = state.sleepAll() }
        assertEquals(60, state.contracts.single().delivered, "still running before its last night")
        state = state.sleepAll()
        assertEquals(emptyList(), state.contracts)
        assertEquals(130, state.p("p1").inventory.count(RICE))
        state = state.sleepAll()
        assertEquals(130, state.p("p1").inventory.count(RICE), "nothing moves after it ended")
    }

    @Test
    fun anOfferNobodySignsComesDownAfterTheBoardsDays() {
        var state = world.act("p2", Action.OfferContract(RICE, 10, world.wholesaleMidPrice("p2", RICE), 7))
        repeat(Balance.DEFAULT.boardMaxDays - 1) { state = state.sleepAll() }
        assertEquals(1, state.contracts.size)
        state = state.sleepAll()
        assertEquals(emptyList(), state.contracts)
    }

    @Test
    fun theSameSeedAndActionsGiveTheSameContracts() {
        fun run(): GameState {
            val rice = world.wholesaleMidPrice("p1", RICE)
            val sell = Action.OfferContract(RICE, 5, rice, days = 10, side = OrderSide.SELL, startsIn = 3)
            var state = signed(kgPerDay = 6).act("p1", sell).act("p2", Action.AcceptContract(2))
            repeat(12) { state = state.sleepAll() }
            return state
        }
        assertEquals(run(), run())
    }

    @Test
    fun aSellOfferMadeToOnePlayerIsSignedOnlyByThem() {
        val third = world.p("p2").copy(id = "p3", name = "Other")
        val three = world.copy(players = world.players + third)
        val mid = three.wholesaleMidPrice("p1", RICE)
        val offered = three.act(
            "p1",
            Action.OfferContract(RICE, 5, mid, 7, to = "p2", side = OrderSide.SELL, startsIn = 2),
        )
        assertEquals(Rejection.NotOfferedToYou(1), offered.refused("p3", Action.AcceptContract(1)))
        assertEquals(Rejection.OwnContract(1), offered.refused("p1", Action.AcceptContract(1)))
        val signed = offered.act("p2", Action.AcceptContract(1))
        assertEquals("p1" to "p2", signed.contracts.single().let { it.seller to it.buyer })
        assertEquals(3, signed.contracts.single().firstDay)
        assertEquals(Rejection.NoSuchContract(1), signed.refused("p3", Action.AcceptContract(1)))
    }

    @Test
    fun aContractCanBeCancelledOnlyBeforeItStarts() {
        val signed = signed()
        val withThird = signed.copy(players = signed.players + signed.p("p2").copy(id = "p3"))
        assertEquals(Rejection.NotYourContract(1), withThird.refused("p3", Action.CancelContract(1)))
        val fee = Balance.DEFAULT.boardFee(70, price)
        val cancelled = signed.act("p1", Action.CancelContract(1))
        assertEquals(emptyList(), cancelled.contracts)
        assertEquals(world.p("p2").cash - fee, cancelled.p("p2").cash, "the fee stays paid")
        val started = signed.sleepAll()
        assertEquals(Rejection.ContractStarted(1), started.refused("p2", Action.CancelContract(1)))
        // An open offer comes down at its offerer's word.
        val offered = world.act("p2", Action.OfferContract(TOMATO, 10, price, 7))
        assertEquals(emptyList(), offered.act("p2", Action.CancelContract(1)).contracts)
    }

    @Test
    fun offersOutsideTheLimitsAreRefused() {
        val t = Balance.DEFAULT
        assertEquals(
            Rejection.InvalidContractDays(6, t.contractMinDays, t.contractMaxDays),
            world.refused("p2", Action.OfferContract(TOMATO, 10, price, days = 6)),
        )
        assertEquals(
            Rejection.InvalidContractDays(29, t.contractMinDays, t.contractMaxDays),
            world.refused("p2", Action.OfferContract(TOMATO, 10, price, days = 29)),
        )
        assertEquals(
            Rejection.InvalidContractDays(0, 1, t.contractMaxStartDays),
            world.refused("p2", Action.OfferContract(TOMATO, 10, price, days = 7, startsIn = 0)),
        )
        assertIs<Rejection.PriceOutOfRange>(world.refused("p2", Action.OfferContract(TOMATO, 10, price * 3, 7)))
        assertEquals(Rejection.ContractWithSelf, world.refused("p2", Action.OfferContract(TOMATO, 10, price, 7, "p2")))
        assertEquals(Rejection.InvalidQuantity(0), world.refused("p2", Action.OfferContract(TOMATO, 0, price, 7)))
        // At most 3 a side.
        val three = (1..3).fold(world) { s, _ -> s.act("p2", Action.OfferContract(TOMATO, 1, price, 7)) }
        assertEquals(Rejection.TooManyContracts(3), three.refused("p2", Action.OfferContract(TOMATO, 1, price, 7)))
        // The fee is the buyer's: a buyer who can't pay it can't have the offer signed.
        val broke = world.copy(players = world.players.map { if (it.id == "p2") it.copy(cash = 0) else it })
            .act("p2", Action.OfferContract(TOMATO, 10, price, 7))
        assertIs<Rejection.NotEnoughCash>(broke.refused("p1", Action.AcceptContract(1)))
    }

    @Test
    fun contractsSaveAndLoad() {
        val state = signed(days = 10)
        val loaded = SaveCodec.decode(SaveCodec.encode(state))
        assertIs<DecodeResult.Ok>(loaded)
        assertEquals(state, loaded.state)
        assertTrue(loaded.state.contracts.single().signed)
    }
}
