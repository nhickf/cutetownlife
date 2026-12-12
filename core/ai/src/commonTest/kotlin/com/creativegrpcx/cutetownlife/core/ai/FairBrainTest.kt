package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.fairEntriesOpen
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * CTL-998, CTL-1028: brains never enter the regional fair (a crop, a dish, a prize animal or a stall): over the entry
 * days of a Town-level solo world, with a butcher and a vendor among the neighbours, no entry is ever made.
 */
class FairBrainTest {
    @Test
    fun brainsNeverEnterTheFair() {
        val solo = GameState.newSolo(seed = 11, role = Role.WORKER, difficulty = Difficulty.NORMAL)
        val start = solo.copy(date = GameDate(3 * GameDate.DAYS_PER_SEASON + 1), townLevel = TownLevel.TOWN)
        assertTrue(start.players.any { !it.human && it.role == Role.BUTCHER && it.animals.isNotEmpty() })
        assertTrue(start.players.any { !it.human && it.role == Role.VENDOR && it.stall != null })
        val table = Table(start)
        val neighbors = Neighbors(table, seed = 11)
        repeat(19) { day ->
            assertTrue(table.state.fairEntriesOpen(), "day ${day + 1}")
            neighbors.playDay()
            assertTrue(table.state.fairEntries.isEmpty(), "day ${day + 1}")
            assertTrue(table.apply(PlayerAction("p1", Action.Sleep)).accepted)
        }
    }
}
