package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The fiesta budget's, the Treasurer's and the recall's words (CTL-948). */
class CouncilTextsTest {
    @Test
    fun theProposalNamesAPlayerTreasurerWhenGivenTheName() {
        val change = Change.Treasurer(Holder.Player("p1"))
        assertEquals("Chief Juan proposes a neighbour as Treasurer.", proposalLine(change, "Juan", null))
        assertEquals("Chief Juan proposes Mara as Treasurer.", proposalLine(change, "Juan", null, "Mara"))
        assertEquals(
            "Chief Juan proposes Lita as Treasurer.",
            proposalLine(Change.Treasurer(Holder.Villager("lita")), "Juan", null),
        )
        assertEquals(
            "Chief Juan proposes a ₱1,500 fiesta budget.",
            proposalLine(Change.FiestaBudget(1_500), "Juan", null),
        )
        assertEquals("Council vote today: Mara as Treasurer", councilVoteTodayLine(change, "Mara"))
    }

    @Test
    fun theCouncilResultReadsAsTheNoticeDid() {
        assertEquals("The council approved stall rent 110% (2–1).", councilResultLine("stall rent 110%", true, 2, 1))
        assertEquals(
            "The council turned down Mara as Treasurer (1–2).",
            councilResultLine("Mara as Treasurer", false, 1, 2),
        )
    }

    @Test
    fun theFiestaBudgetsLines() {
        assertEquals("₱0 → ₱1,500 a festival", fiestaBudgetLine(0, 1_500))
        assertEquals("Next festival: Rainy Day Bazaar, Rainy 14", nextFestivalLine("Rainy Day Bazaar", "Rainy 14"))
        assertEquals("No festival coming", nextFestivalLine(null, null))
        assertEquals("+3% buyers that day", fiestaBuyersLine(3))
        assertEquals("No extra buyers", fiestaBuyersLine(0))
    }

    @Test
    fun theRecallsLines() {
        assertEquals("Three players asked to recall Chief Juan.", recallAskedLine(3, "Juan"))
        assertEquals("Vote by Rainy 20; a majority of voters removes the Chief.", recallRuleLine("Rainy 20"))
        assertEquals("You voted to keep.", recallVotedLine(true))
        assertEquals("You voted to recall.", recallVotedLine(false))
        assertEquals("2 of 3 have asked", recallAskersLine(2, 3))
        assertEquals("1 of 3 has asked", recallAskersLine(1, 3))
        assertEquals("The recall vote is open.", recallAskedToast(3, 3))
        assertEquals("Recalled: Chief Juan (3–1). Chief now: Ben.", recallResultLine(true, 3, 1, "Juan", "Ben"))
        assertEquals("Chief Juan stays (1–2).", recallResultLine(false, 1, 2, "Juan", null))
    }

    @Test
    fun everyLineFitsSeventy() {
        val lines = listOf(
            recallAskedLine(3, "Sixteen letters!"),
            recallRuleLine("Typhoon 28"),
            recallResultLine(true, 10, 10, "Sixteen letters!", "Sixteen letters!"),
            treasurerNote(5, 300),
            RECALL_CHIEF_LINE,
            recallOpenLine("Typhoon 28"),
        ) + fiestaNotes(3_000)
        lines.forEach { assertTrue(it.length <= 70, "≤ 70: $it") }
    }

    @Test
    fun theSeatReadsMayorFromTown() {
        val change = Change.Treasurer(Holder.Villager("lita"))
        assertTrue(proposalLine(change, "Rosa", null, level = TownLevel.TOWN).startsWith("Mayor Rosa proposes"))
        assertEquals(
            "Vote by Rainy 20; a majority of voters removes the Mayor.",
            recallRuleLine("Rainy 20", TownLevel.CITY),
        )
        assertEquals("Mayor Juan stays (1–2).", recallResultLine(false, 1, 2, "Juan", null, TownLevel.TOWN))
        assertEquals("The Mayor doesn't vote on a recall.", recallChiefLine(TownLevel.TOWN))
        assertEquals("Chief Juan stays (1–2).", recallResultLine(false, 1, 2, "Juan", null))
    }
}
