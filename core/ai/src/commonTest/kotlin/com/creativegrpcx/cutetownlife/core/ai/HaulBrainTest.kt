package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * CTL-1014: brains never take, load or deliver a haul: over a 30-day solo run with a haul posted every morning, no
 * request is ever taken by an AI neighbour and nothing is loaded.
 */
class HaulBrainTest {
    @Test
    fun brainsNeverHaul() {
        val solo = GameState.newSolo(seed = 7, role = Role.WORKER, difficulty = Difficulty.NORMAL)
        val start = solo.copy(
            tunables = solo.tunables.copy(requests = solo.tunables.requests.copy(haulChancePercent = 100)),
        )
        val table = Table(start)
        val neighbors = Neighbors(table, seed = 7)
        var hauls = 0
        repeat(30) { day ->
            neighbors.playDay()
            val state = table.state
            hauls += state.requests.count { it.kind == RequestKind.HAUL }
            val humans = state.players.filter { it.human }.map { it.id }.toSet()
            assertTrue(state.requests.all { it.takenBy == null || it.takenBy in humans }, "day ${day + 1}")
            assertTrue(state.requests.none { it.pickedUp }, "day ${day + 1}")
            assertTrue(table.apply(PlayerAction("p1", Action.Sleep)).accepted)
        }
        assertTrue(hauls > 0, "hauls were on the board")
    }
}
