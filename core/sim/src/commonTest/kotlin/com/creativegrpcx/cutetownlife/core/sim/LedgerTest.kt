package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LedgerTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.at(clock: Clock) = withPlayer { it.copy(clock = clock) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val GameState.dayFlows: Map<MoneyFlow, Long> get() = lastNight!!.players.single().flows

    /**
     * Sleeps one night and checks both ledger views against [dayStart], the player at the start of the day: all
     * flows move [money]; all but loan principal move money less [loanLeft].
     */
    private fun GameState.sleepChecked(dayStart: Player = player): GameState {
        val before = dayStart
        val after = act(Action.Sleep).at(Balance.DEFAULT.cooperativeOpens)
        val flows = after.dayFlows
        assertEquals(after.player.money - before.money, flows.values.sum(), "${after.date}: $flows")
        assertEquals(
            (after.player.money - after.player.loanLeft) - (before.money - before.loanLeft),
            flows.filterKeys { !it.isLoanPrincipal }.values.sum(),
            "${after.date}: $flows",
        )
        return after
    }

    private val opening = GameState.new(seed = 1).withPlayer { it.copy(cash = 10_000) }.at(Clock.at(8, 0))

    @Test
    fun aLoanPaysOutAndIsRepaidInPrincipalAndInterest() {
        var state = opening.act(Action.TakeLoan(5_000))
        assertEquals(mapOf(MoneyFlow.LOAN_OUT to 5_000L), state.player.flowsToday)
        assertEquals(5_000, state.player.loanLeft)
        repeat(Balance.DEFAULT.loanDays) { night ->
            state =
                state.sleepChecked(if (night == 0) opening.player else state.player)
        }

        assertNull(state.player.loan)
        val season = state.player.lastSeasonFlows // 28 nights from day 1 end the season
        assertEquals(-5_000, season.getValue(MoneyFlow.LOAN_REPAY))
        assertEquals(
            -(Balance.DEFAULT.loanDailyPayment(5_000) * Balance.DEFAULT.loanDays - 5_000),
            season.getValue(MoneyFlow.LOAN_INTEREST),
        )
    }

    @Test
    fun aMissedLoanPaymentStillBalancesThroughDebt() {
        var state = opening.act(Action.TakeLoan(5_000)).act(Action.Pay(-15_000))
        assertEquals(0, state.player.cash)
        state = state.sleepChecked(dayStart = opening.player)
        assertEquals(Balance.DEFAULT.loanDailyPayment(5_000), state.player.debt)
        assertEquals(
            -Balance.DEFAULT.loanDailyPayment(5_000),
            state.dayFlows.filterKeys {
                it != MoneyFlow.LOAN_OUT &&
                    it.name.startsWith("LOAN")
            }.values.sum(),
        )
    }

    @Test
    fun savingsMovesAreNotFlowsButInterestIs() {
        var state = opening.act(Action.Deposit(10_000)).act(Action.Withdraw(4_000))
        assertEquals(emptyMap(), state.player.flowsToday)
        repeat(GameDate.DAYS_PER_SEASON) { night ->
            state =
                state.sleepChecked(if (night == 0) opening.player else state.player)
        }

        // The season's last night paid interest and took the land tax (CTL-407); on the new season's first morning
        // its totals moved.
        val lastNight = mapOf(MoneyFlow.SAVINGS_INTEREST to 120L, MoneyFlow.LAND_TAX to -208L)
        assertEquals(GameDate(29), state.date)
        assertEquals(lastNight, state.player.lastSeasonFlows)
        assertEquals(emptyMap(), state.player.flowsSeason)
        assertEquals(lastNight, state.dayFlows)
    }

    @Test
    fun theHealerAndAPaymentAreTagged() {
        val woken = opening.withPlayer { it.copy(stamina = 0, mustChooseWake = true) }
            .act(Action.ChooseWake(WakeChoice.HEALER))
        assertEquals(-Balance.DEFAULT.healerFee(10_000), woken.player.flowsToday.getValue(MoneyFlow.HILOT))
        assertEquals(-300, woken.act(Action.Pay(-300)).player.flowsToday.getValue(MoneyFlow.OTHER))
    }

    @Test
    fun rentUnpaidIsStillAFlowAndTheNightClosesTheDay() {
        val state = GameState.newVendor(seed = 1).withPlayer { it.copy(cash = 50) }.sleepChecked()
        assertEquals(mapOf(MoneyFlow.RENT to -Balance.DEFAULT.stallRent), state.dayFlows)
        assertEquals(Balance.DEFAULT.stallRent - 50, state.player.debt)
        assertEquals(emptyMap(), state.player.flowsToday)
    }

    @Test
    fun activeMinutesCountActionsNotSleep() {
        val state = opening.act(Action.Walk(30)).act(Action.Deposit(100)).sleepChecked(dayStart = opening.player)
        assertEquals(30 + Balance.DEFAULT.errandCost.minutes, state.lastNight!!.players.single().activeMinutes)
        assertEquals(0, state.player.activeMinutesToday)
    }

    @Test
    fun theNightSummarisesEveryGoodsMarket() {
        val start = GameState.newVendor(seed = 1)
        val stocked = start.withPlayer { it.copy(inventory = it.inventory.add(ItemIds.TOMATO, 20, GameDate(1))) }
            .act(Action.StockStall(ItemIds.TOMATO, 20, Tier.FAIR))
        val goods = stocked.act(Action.Sleep).lastNight!!.goods
        assertEquals(Balance.DEFAULT.villageDemand.keys, goods.map { it.itemId }.toSet())

        val tomato = goods.single { it.itemId == ItemIds.TOMATO }
        assertEquals(20, tomato.listed)
        val sale = stocked.act(Action.Sleep).lastNight!!.players.single().sales.single()
        assertEquals(sale.sold, tomato.sold)
        assertEquals(sale.income, tomato.income)

        goods.filter { it.itemId != ItemIds.TOMATO }.forEach { good ->
            assertEquals(0, good.listed)
            // No player listing: the NPC vendors bring exactly the day's demand (Design Review B2).
            assertEquals(good.demand, good.npcBrought, good.itemId)
            assertTrue(good.npcSold in 1..good.npcBrought, "$good")
            assertTrue(good.npcIncome > 0, "$good")
        }
    }
}
