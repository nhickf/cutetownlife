package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ActionClockTest {
    private fun at(clock: Clock, stamina: Int = Balance.MAX_STAMINA, cash: Long = 1_500): GameState {
        val state = GameState.new(seed = 1)
        val player = state.players.single().copy(clock = clock, stamina = stamina, cash = cash)
        return state.copy(players = listOf(player))
    }

    private val GameState.player: Player get() = players.single()

    private fun passedOut(cash: Long): GameState {
        val outcome = reduce(at(Clock.at(1, 0), cash = cash), Action.Walk(60))
        assertTrue(outcome.state.player.mustChooseWake)
        return outcome.state
    }

    // The ticket's table: activity, minutes, stamina (plot actions 5 min / 3 stamina, Design Review B6).
    private val costTable = listOf(
        Triple(Balance.DEFAULT.plantCost, 5, 3),
        Triple(Balance.DEFAULT.waterCost, 5, 3),
        Triple(Balance.DEFAULT.harvestCost, 5, 3),
        Triple(Balance.DEFAULT.wholesaleTradeCost, 10, 2),
        Triple(Balance.DEFAULT.stallSetupCost, 15, 3),
    )

    @Test
    fun everyActivityCostsTheTablesTimeAndStamina() {
        costTable.forEach { (cost, minutes, stamina) ->
            assertEquals(Cost(minutes, stamina), cost)
            val outcome = at(Clock.at(7, 0)).spend(cost)
            assertNull(outcome.rejection)
            assertEquals(Clock.at(7, 0) + minutes, outcome.state.player.clock, "$cost")
            assertEquals(Balance.MAX_STAMINA - stamina, outcome.state.player.stamina, "$cost")
        }
    }

    @Test
    fun walkingCostsTimeOnly() {
        val outcome = reduce(at(Clock.at(7, 0), stamina = 40), Action.Walk(25))
        assertEquals(Clock.at(7, 25), outcome.state.player.clock)
        assertEquals(40, outcome.state.player.stamina)
    }

    @Test
    fun aWalkMustTakeTime() {
        val state = at(Clock.at(7, 0))
        assertEquals(Outcome(state, Rejection.InvalidMinutes), reduce(state, Action.Walk(0)))
    }

    @Test
    fun sleepingBeforeMidnightWakesWithFullStamina() {
        val state = reduce(at(Clock.at(23, 30), stamina = 12), Action.Sleep).state
        assertEquals(GameDate(2), state.date)
        assertEquals(Clock.DAY_START, state.player.clock)
        assertEquals(100, state.player.stamina)
        assertFalse(state.player.mustChooseWake)
    }

    @Test
    fun sleepingAfterMidnightWakesWithNinety() {
        assertEquals(90, reduce(at(Clock.at(0, 30), stamina = 12), Action.Sleep).state.player.stamina)
        assertEquals(90, reduce(at(Clock.MIDNIGHT), Action.Sleep).state.player.stamina)
        assertEquals(100, reduce(at(Clock.at(23, 59)), Action.Sleep).state.player.stamina)
    }

    @Test
    fun reachingTwoOClockEndsTheDayWithAWakeChoice() {
        val state = reduce(at(Clock.at(1, 30)), Action.Walk(30)).state
        assertEquals(GameDate(2), state.date)
        assertEquals(Clock.DAY_START, state.player.clock)
        assertTrue(state.player.mustChooseWake)
    }

    @Test
    fun runningOutOfStaminaEndsTheDayWithAWakeChoice() {
        val state = at(Clock.at(9, 0), stamina = 3).spend(Balance.DEFAULT.harvestCost).state
        assertEquals(GameDate(2), state.date)
        assertTrue(state.player.mustChooseWake)
    }

    @Test
    fun anActionPastTwoOClockIsTooLate() {
        val state = at(Clock.at(1, 55))
        assertEquals(Outcome(state, Rejection.TooLate(wouldEndAt = 1_270)), state.spend(Balance.DEFAULT.stallSetupCost))
        assertEquals(Outcome(state, Rejection.TooLate(wouldEndAt = 1_265)), reduce(state, Action.Walk(10)))
        assertTrue(reduce(state, Action.Sleep).accepted)
    }

    @Test
    fun anActionNeedingMoreStaminaIsRefused() {
        val state = at(Clock.at(9, 0), stamina = 2)
        assertEquals(
            Outcome(state, Rejection.NotEnoughStamina(needed = 3, available = 2)),
            state.spend(Balance.DEFAULT.harvestCost),
        )
    }

    @Test
    fun nothingElseHappensUntilTheWakeChoice() {
        val state = passedOut(cash = 2_000)
        assertEquals(Outcome(state, Rejection.WakeChoicePending), reduce(state, Action.Walk(10)))
        assertEquals(Outcome(state, Rejection.WakeChoicePending), reduce(state, Action.Sleep))
    }

    @Test
    fun theHealerChargesOnePercentOfNetWorthBetween100And1500() {
        // Design Review M4, the ticket's three points.
        assertEquals(100, Balance.DEFAULT.healerFee(0))
        assertEquals(500, Balance.DEFAULT.healerFee(50_000))
        assertEquals(1_500, Balance.DEFAULT.healerFee(1_000_000))
        assertEquals(100, Balance.DEFAULT.healerFee(-5_000)) // in debt: still the floor
        assertEquals(126, Balance.DEFAULT.healerFee(12_550)) // 125.5 rounds half up
    }

    @Test
    fun theHealerWakesWithNinetyAndChargesOnNetWorth() {
        // The plain new game's player is worth its cash: 1% of 20,000.
        val rich = reduce(passedOut(cash = 20_000), Action.ChooseWake(WakeChoice.HEALER)).state.player
        assertEquals(19_800, rich.cash)
        assertEquals(90, rich.stamina)
        assertFalse(rich.mustChooseWake)

        val modest = reduce(passedOut(cash = 2_000), Action.ChooseWake(WakeChoice.HEALER)).state.player
        assertEquals(1_900, modest.cash) // the ₱100 floor
    }

    @Test
    fun aHealerFeeCashCantCoverBecomesDebt() {
        val broke = reduce(passedOut(cash = 40), Action.ChooseWake(WakeChoice.HEALER)).state.player
        assertEquals(0, broke.cash)
        assertEquals(60, broke.debt)
        assertEquals(0, broke.unpaidRentDays) // not rent: the stall isn't suspended for it
    }

    @Test
    fun restingIsFreeAndWakesWithSeventy() {
        val player = reduce(passedOut(cash = 2_000), Action.ChooseWake(WakeChoice.REST)).state.player
        assertEquals(2_000, player.cash)
        assertEquals(70, player.stamina)
        assertFalse(player.mustChooseWake)
    }

    @Test
    fun aWakeChoiceWithoutPassingOutIsRefused() {
        val state = at(Clock.DAY_START)
        val outcome = reduce(state, Action.ChooseWake(WakeChoice.HEALER))
        assertSame(state, outcome.state)
        assertEquals(Rejection.NoWakeChoicePending, outcome.rejection)
    }
}
