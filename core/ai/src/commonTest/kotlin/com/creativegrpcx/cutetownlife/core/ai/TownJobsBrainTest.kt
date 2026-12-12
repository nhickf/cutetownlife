package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * CTL-1032 (and CTL-995's restaurant and repair shop): in a Town, where the town jobs are open, no brain works one:
 * the brains read only the side jobs' start times, so a 30-day solo world of workers never sends a town job's shift.
 */
class TownJobsBrainTest {
    @Test
    fun brainsNeverWorkATownJob() {
        val solo = GameState.newSolo(seed = 5, role = Role.WORKER, difficulty = Difficulty.NORMAL)
        val start = solo.copy(townLevel = TownLevel.TOWN)
        val steps = StepLog(Table(start))
        val neighbors = Neighbors(steps, seed = 5)
        repeat(30) { day ->
            neighbors.playDay()
            assertTrue(steps.apply(PlayerAction("p1", Action.Sleep)).accepted, "day ${day + 1}")
        }
        val shifts = steps.steps.map { it.action }.filterIsInstance<Action.WorkShift>()
        assertTrue(shifts.isNotEmpty(), "the brains worked side jobs")
        val town = shifts.filter { it.job.townLevel != null }
        assertTrue(town.isEmpty(), "$town")
    }
}
