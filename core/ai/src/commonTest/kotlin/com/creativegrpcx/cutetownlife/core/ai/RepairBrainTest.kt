package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * CTL-1018: brains never take or finish a repair: over a 30-day solo run whose human is Trades certified and a repair
 * is posted every morning, no request is ever taken by an AI neighbour.
 */
class RepairBrainTest {
    @Test
    fun brainsNeverRepair() {
        val solo = GameState.newSolo(seed = 7, role = Role.WORKER, difficulty = Difficulty.NORMAL)
        val start = solo.copy(
            tunables = solo.tunables.copy(requests = solo.tunables.requests.copy(repairChancePercent = 100)),
            players = solo.players.map {
                if (it.human) it.copy(trades = TradesCourse(enrolledOn = 1, classesDone = 3, certifiedOn = 1)) else it
            },
        )
        val table = Table(start)
        val neighbors = Neighbors(table, seed = 7)
        var repairs = 0
        repeat(30) { day ->
            neighbors.playDay()
            val state = table.state
            repairs += state.requests.count { it.kind == RequestKind.REPAIR }
            val humans = state.players.filter { it.human }.map { it.id }.toSet()
            assertTrue(state.requests.all { it.takenBy == null || it.takenBy in humans }, "day ${day + 1}")
            assertTrue(table.apply(PlayerAction("p1", Action.Sleep)).accepted)
        }
        assertTrue(repairs > 0, "repairs were on the board")
    }
}
