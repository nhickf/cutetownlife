package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** CTL-934: over a 30-day solo run the Fund book agrees with the Village Fund to the peso, every night. */
class FundBookRunTest {
    @Test
    fun theBookSumsToTheFundOverThirtyDays() {
        val start = GameState.newSolo(seed = 5, role = Role.FARMER, difficulty = Difficulty.NORMAL)
        val table = Table(start)
        val neighbors = Neighbors(table, seed = 5)
        repeat(30) { day ->
            neighbors.playDay()
            // The human gives the running project a little on day 3 (a donation passes through the book).
            if (day == 2 && table.state.townProject != null) {
                assertTrue(table.apply(PlayerAction("p1", Action.Donate(200))).accepted)
            }
            table.apply(PlayerAction("p1", Action.Sleep))
            val state = table.state
            assertEquals(state.villageFund, state.fundBook.thisSeason.closing, "night ${day + 1}")
        }
        val book = table.state.fundBook
        val last = assertNotNull(book.lastSeason)
        assertEquals(start.villageFund, last.opening)
        assertEquals(last.closing, book.thisSeason.opening)
        assertEquals(29, book.thisSeason.firstDay)
        // The run moved money on the lines a solo world uses.
        assertTrue(last.total(FundLine.RENT) > 0)
        assertTrue(last.total(FundLine.SALES_TAX) > 0)
        assertTrue(last.total(FundLine.PROJECTS) > 0)
        assertEquals(200, last.total(FundLine.DONATIONS))
    }
}
