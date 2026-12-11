package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetWorthTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    @Test
    fun waitMovesTheClockWithoutStaminaOrActiveTime() {
        val start = GameState.new(seed = 1)
        val waited = start.act(Action.Wait(90))
        assertEquals(Clock.at(6, 30), waited.player.clock)
        assertEquals(start.player.stamina, waited.player.stamina)
        assertEquals(0, waited.player.activeMinutesToday)
        assertEquals(90, start.act(Action.Walk(90)).player.activeMinutesToday)
        assertEquals(Rejection.InvalidMinutes, reduce(start, Action.Wait(0)).rejection)

        // Waiting to 02:00 still ends the day (the player passes out).
        val late = start.act(Action.Wait(Clock.DAY_LENGTH))
        assertEquals(GameDate(2), late.date)
        assertEquals(0, late.lastNight!!.players.single().activeMinutes)
    }

    @Test
    fun netWorthCountsGoodsAtTheWholesaleQuoteAndAssetsAt80Percent() {
        val t = Balance.DEFAULT
        val state = GameState.new(seed = 1).withPlayer {
            it.copy(cash = 1_000, inventory = it.inventory.add(ItemIds.TOMATO, 10, GameDate(1)), iceBox = true)
        }
        val tomatoes =
            total(
                Wholesale.sellPrice(t, t.basePopulation, ItemIds.TOMATO, state.wholesaleStock.getValue(ItemIds.TOMATO)),
                10,
            )
        assertTrue(tomatoes > 0)
        assertEquals(1_000 + tomatoes + 3_200, state.netWorth(SOLO_PLAYER_ID))
    }

    @Test
    fun netWorthTakesSavingsAnimalsLoansAndDebtIntoAccount() {
        val loan = Loan(5_000, Balance.DEFAULT.loanDailyPayment(5_000), paymentsLeft = 14)
        val state = GameState.newButcher(seed = 1).withPlayer {
            it.copy(
                cash = 2_000,
                savings = 500,
                debt = 300,
                loan = loan,
                animals = listOf(Animal(1, AnimalKind.CHICKEN), Animal(2, AnimalKind.PIG)),
                // Eggs trade at the wholesale market (CTL-308) and count at its quote; carrots don't, so count 0.
                inventory = it.inventory.add(ItemIds.EGG, 12, GameDate(1)).add(ItemIds.CARROT, 5, GameDate(1)),
            )
        }
        val animals = (Balance.DEFAULT.livestock.chickPrice + Balance.DEFAULT.livestock.pigletPrice) * 80 / 100
        val t = Balance.DEFAULT
        val eggs =
            total(Wholesale.sellPrice(t, t.basePopulation, ItemIds.EGG, state.wholesaleStock.getValue(ItemIds.EGG)), 12)
        assertTrue(eggs > 0)
        assertEquals(2_000 + 500 + eggs + animals - 2_500 - 300, state.netWorth(SOLO_PLAYER_ID))
    }

    @Test
    fun everyFlowIsAFaucetASinkOrATransfer() {
        val byClass = MoneyFlow.entries.groupBy { it.flowClass }
        assertEquals(
            listOf(
                MoneyFlow.PLAYER_TO_PLAYER,
                MoneyFlow.BOARD_PURCHASES,
                MoneyFlow.CONTRACT_PENALTY,
                // Out of the Village Fund (CTL-867: "a transfer", as the ticket says).
                MoneyFlow.CONTEST_PRIZE,
                // Into the Village Fund (CTL-926: "a transfer", as the ticket says).
                MoneyFlow.FESTIVAL_STALL_RENT,
                MoneyFlow.PROJECT_FUNDING,
                // Out of the Village Fund to player office holders (CTL-936).
                MoneyFlow.HONORARIUM,
                // A player Chief's skim out of the Village Fund (CTL-958).
                MoneyFlow.SKIM,
                // A tricycle's boundary from the lessee to its owner (CTL-1013).
                MoneyFlow.BOUNDARY,
            ),
            byClass[FlowClass.TRANSFER],
        )
        assertEquals(FlowClass.SINK, MoneyFlow.BOARD_FEE.flowClass)
        assertTrue(MoneyFlow.TOWN_BUYERS in byClass.getValue(FlowClass.FAUCET))
        assertTrue(MoneyFlow.RENT in byClass.getValue(FlowClass.SINK))
        assertEquals(MoneyFlow.entries.size, byClass.values.sumOf { it.size })
    }
}
