package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-877: the step log writes down the neighbors' day without changing it. */
class StepLogTest {
    @Test
    fun theLogWatchesOnlyAndEveryStepHasItsClock() {
        val plain = Table(GameState.newSolo(seed = 3, role = Role.FARMER))
        val logged = Table(GameState.newSolo(seed = 3, role = Role.FARMER))
        val log = StepLog(logged)
        repeat(3) {
            log.clear()
            Neighbors(plain, seed = 3).playDay()
            Neighbors(log, seed = 3).playDay()
            assertEquals(plain.state, logged.state, "the log changes nothing")
            val steps = log.steps
            assertTrue(steps.isNotEmpty())
            assertTrue(steps.all { it.from <= it.until })
            steps.groupBy { it.playerId }.values.forEach { own ->
                own.zipWithNext().forEach { (a, b) -> assertTrue(a.until <= b.from, "$a then $b") }
            }
            plain.apply(PlayerAction("p1", Action.Sleep))
            logged.apply(PlayerAction("p1", Action.Sleep))
        }
    }
}
