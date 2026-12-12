package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PainsTextsTest {
    @Test
    fun theLinesHaveTheirForm() {
        assertEquals("On", growingPainsTitle(true))
        assertEquals("Off → On", onOffLine(now = false, draft = true))
        assertEquals("Traffic: rides take longer until the town acts.", painNewsLine(GrowingPain.TRAFFIC))
        assertEquals("The river is dirty: fewer fish, more colds.", painNewsLine(GrowingPain.POLLUTION))
        assertEquals("Clean-up drive at the river: 3 of 5 joined", cleanUpTodayLine(3, 5))
        assertEquals("Thank you! The river is a little cleaner. 3 of 5 joined.", cleanUpToast(3, 5))
        assertEquals("Thank you! The river is clean again. 5 of 5 joined.", cleanUpToast(5, 5))
        assertEquals("Stall rent ₱115 a night · City prices", rentLine("Stall rent ₱115 a night", risen = true))
        assertEquals("Stall rent ₱100 a night", rentLine("Stall rent ₱100 a night", risen = false))
        assertEquals("Eases traffic: motor trips take 25% longer in it.", franchiseCapFixes(125))
        assertEquals("River polluted now: no", painNowLine(GrowingPain.POLLUTION, false))
    }

    @Test
    fun theVoteReasonsAreForTheTwoChangesOnly() {
        assertEquals("It would ease traffic.", Change.CapFranchises(true).painReason())
        assertEquals("It would ease pollution.", Change.QuarryQuota(true).painReason())
        assertTrue(Change.CapFranchises(false).painReason()!!.isNotEmpty())
        assertNull(Change.FiestaBudget(500).painReason())
    }

    @Test
    fun everyLineFitsTheNarrowestPanel() {
        val lines = buildList {
            add(GROWING_PAINS_LABEL)
            add(GROWING_PAINS_LINE)
            add(CLEAN_UP_VERB)
            add(CLEAN_UP_DONE_TODAY)
            add(FRANCHISE_CAP_ROW)
            add(QUARRY_QUOTA_ROW)
            add(QUARRY_QUOTA_FIXES)
            add(PAINS_ONLY_AT_CITY)
            add(rentLine("Stall rent ₱1,150 a night", risen = true))
            add(franchiseCapLine(3))
            add(franchiseCapFixes(125))
            add(quarryQuotaLine(60))
            add(cleanUpTodayLine(5, 5))
            add(cleanUpToast(3, 5))
            add(cleanUpToast(5, 5))
            add(onOffLine(now = true, draft = false))
            GrowingPain.entries.forEach {
                add(painNewsLine(it))
                add(painEndedNewsLine(it))
                add(painNowLine(it, true))
                add(painNowLine(it, false))
            }
            listOf(
                Change.CapFranchises(true),
                Change.CapFranchises(false),
                Change.QuarryQuota(true),
                Change.QuarryQuota(false),
            )
                .forEach { add(it.painReason().orEmpty()) }
        }
        lines.forEach { assertTrue(it.length <= PAINS_MAX_LINE, "too long (${it.length}): $it") }
    }
}
