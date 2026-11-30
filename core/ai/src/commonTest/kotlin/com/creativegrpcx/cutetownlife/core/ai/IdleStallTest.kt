package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-412: brains give an empty stall up and take it again when there is stock to list. */
class IdleStallTest {
    /** Nights in [reports] that charged stall rent with nothing on the stall. */
    private fun idleRentNights(reports: List<DayReport>): Int =
        reports.count { report -> report.night.players.single().let { it.rent > 0 && it.sales.isEmpty() } }

    @Test
    fun aButcherGivesTheStallUpBetweenBatchesAndTakesItAgain() {
        val brain = ButcherBrain(seed = 1)
        val reports = brain.play(56)
        assertEquals(emptyList(), brain.rejections)
        assertEquals(0, idleRentNights(reports))
        // The chicks lay from their adult days: the stall waits for the first eggs, then is taken for them.
        val first = brain.log.first { it.action == Action.GiveUpStall }
        val taken = brain.log.first { it.action == Action.TakeStall }
        assertEquals(1, first.date.day)
        assertTrue(taken.date > first.date)
        assertTrue(brain.log.any { it.action is Action.StockStall && it.date > taken.date })
    }

    @Test
    fun withMoreIdleDaysTheButcherKeepsAShortGap() {
        // The chicks' first days are a gap shorter than stallIdleDays: the stall stays. A rent of ₱1 lets the eggs
        // alone pay for it (CTL-509: at ₱100 a few eggs go wholesale and the stall is given up).
        val t = Balance.DEFAULT.copy(stallIdleDays = 2 * Balance.DEFAULT.livestock.chickenAdultFedDays, stallRent = 1)
        val brain = ButcherBrain(seed = 1, start = GameState.newButcher(1, t))
        brain.play(28)
        assertEquals(emptyList(), brain.log.filter { it.action == Action.GiveUpStall })
    }

    @Test
    fun theIdleStyleGivesTheStallUpOnItsOffDays() {
        val brain = VendorBrain(Table(GameState.newVendor(1)), SOLO_PLAYER_ID, Style.IDLE, styleSeed = 3)
        val reports = brain.play(28)
        assertEquals(emptyList(), brain.rejections)
        assertEquals(0, idleRentNights(reports))
        assertTrue(brain.log.any { it.action == Action.TakeStall })
        assertTrue(brain.log.any { it.action is Action.StockStall })
    }

    @Test
    fun aVendorThatStartsAfterTheMarketClosesWorksSideJobs() {
        // The clock-skew scenario's late seat: 6 h behind, it starts at 11:00, after the wholesale market closes.
        val brain = VendorBrain(seed = 1).apply { startDelayMinutes = 360 }
        val reports = List(7) {
            brain.playDay()
            brain.wake()
            brain.state.lastNight!!
        }
        assertEquals(emptyList(), brain.rejections)
        assertEquals(emptyList(), brain.log.filter { it.action is Action.BuyWholesale })
        assertTrue(brain.log.count { it.action is Action.WorkShift } >= 7)
        assertTrue(reports.all { night -> night.players.single().rent == 0L })
    }

    @Test
    fun aCarefulVendorKeepsItsStall() {
        // No storms: a super typhoon closes the market, and that day's empty stall is given up too.
        val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())
        val brain = VendorBrain(seed = 1, start = GameState.newVendor(1, t))
        brain.play(28)
        assertEquals(emptyList(), brain.log.filter { it.action == Action.GiveUpStall })
    }
}
