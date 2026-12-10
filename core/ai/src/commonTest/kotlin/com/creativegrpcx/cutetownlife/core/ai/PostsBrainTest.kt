package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-967: brains never apply for a public post nor work one's shift, even with the reputation for it: over a 30-day
 * solo run nobody holds a post, nobody is on duty and the Fund pays no post shift.
 */
class PostsBrainTest {
    @Test
    fun brainsNeverTakeAPost() {
        val solo = GameState.newSolo(seed = 7, role = Role.WORKER, difficulty = Difficulty.NORMAL)
        // Every neighbour has the reputation a post needs.
        val start = solo.copy(players = solo.players.map { if (it.human) it else it.copy(reputation = 10) })
        val table = Table(start)
        val neighbors = Neighbors(table, seed = 7)
        repeat(30) { day ->
            neighbors.playDay()
            assertTrue(table.apply(PlayerAction("p1", Action.Sleep)).accepted)
            val state = table.state
            assertTrue(state.players.all { it.post == null && it.postShifts == 0 }, "night ${day + 1}")
            assertEquals(emptyMap(), state.onDuty, "night ${day + 1}")
            assertTrue(state.lastNight!!.players.all { it.postPay == 0L }, "night ${day + 1}")
        }
    }
}
