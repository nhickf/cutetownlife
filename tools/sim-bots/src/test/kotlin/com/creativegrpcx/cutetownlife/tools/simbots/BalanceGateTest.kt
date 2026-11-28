package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BalanceGateTest {
    /** The gate CI runs: every bot's mean over the 5 seeds in its range, unless the bot is `pending PO`. */
    @Test
    fun everyBotIsInRangeOrPendingPo() {
        val runs = runAll()
        val results = gate(runs)
        assertEquals(TARGETS.keys, results.map { it.bot }.toSet())
        val failing = results.filterNot { it.passes }
        assertTrue(failing.isEmpty(), "out of range: $failing\n${report(runs)}")
    }

    @Test
    fun theGateFailsWhenABalanceValueIsPushedOutOfRange() {
        // Today's vendor numbers sit inside this band; Balance.DEFAULT.vendorStartingCash enters the game through
        // GameState.newVendor, so pushing it down is done on the start state.
        val band = mapOf("Vendor" to Target(week1 = 1_000L..1_300L, lastWeek = 750L..1_050L))
        fun vendorRuns(startingCash: Long) = runAll { seed ->
            val start = GameState.newVendor(seed)
            listOf(VendorBrain(seed, start.copy(players = listOf(start.players.single().copy(cash = startingCash)))))
        }

        val normal = gate(vendorRuns(Balance.DEFAULT.vendorStartingCash), band).single()
        assertTrue(normal.passes, "$normal")

        val pushed = gate(vendorRuns(startingCash = 300), band).single()
        assertFalse(pushed.passes, "$pushed")
        assertFalse(pushed.week1Ok)
    }

    @Test
    fun aPendingPoBotPassesTheGateButIsStillReported() {
        val pending = TARGETS.getValue("Vendor").copy(pendingPo = "a rule")
        val result = gate(runAll { listOf(VendorBrain(it)) }, mapOf("Vendor" to pending)).single()
        assertTrue(result.passes)
        val text = report(runAll { listOf(VendorBrain(it)) }, mapOf("Vendor" to pending))
        assertTrue("pending PO" in text && "Vendor pending PO: a rule." in text, text)
        val failing = gate(runAll { listOf(VendorBrain(it)) }, mapOf("Vendor" to pending.copy(pendingPo = null)))
        assertFalse(failing.single().passes)
    }
}
