package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-313: the neighbors' driver plays every neighbor's day before the humans act. */
class NeighborsTest {
    @Test
    fun theNeighborsPlayTheirDayFirstAndTheNightWaitsForTheHuman() {
        val table = Table(GameState.newSolo(seed = 1, role = Role.FARMER, difficulty = Difficulty.EASY))
        val neighbors = Neighbors(table, seed = 1)
        neighbors.playDay()
        val players = table.state.players
        assertTrue(players.drop(1).all { it.bedtime != null }, "every neighbor is in bed")
        assertEquals(Clock.DAY_START, players.first().clock) // the human hasn't acted
        assertNull(players.first().bedtime)
        assertEquals(GameDate.FIRST, table.state.date) // no night yet
        // Each neighbor did its role's work: the vendor stocked its stall, the worker worked shifts.
        assertTrue(neighbors.brain("p2").log.any { it.action is Action.StockStall })
        assertTrue(neighbors.brain("p4").log.any { it.action is Action.WorkShift })
        // The human goes to bed: the night runs.
        table.apply(PlayerAction("p1", Action.Sleep))
        assertEquals(GameDate(2), table.state.date)
    }

    @Test
    fun eachNeighborsBrainHasItsRoleAndDifficulty() {
        val table = Table(GameState.newSolo(seed = 1, role = Role.VENDOR, difficulty = Difficulty.HARD))
        val neighbors = Neighbors(table, seed = 1)
        assertTrue(neighbors.brain("p2") is VendorBrain)
        assertTrue(neighbors.brain("p3") is ButcherBrain)
        assertTrue(neighbors.brain("p4") is WorkerBrain)
        assertTrue(neighbors.brain("p5") is FisherBrain) // CTL-702: the seat a farmer stood in
        listOf("p2", "p3", "p4", "p5").forEach { assertEquals(Difficulty.HARD, neighbors.brain(it).difficulty) }
    }

    @Test
    fun theSameSeedGivesTheSameWorld() {
        fun twoWeeks(seed: Int): GameState {
            val table = Table(GameState.newSolo(seed = seed, role = Role.FARMER, difficulty = Difficulty.EASY))
            val neighbors = Neighbors(table, seed)
            repeat(14) {
                neighbors.playDay()
                table.apply(PlayerAction("p1", Action.Sleep))
            }
            return table.state
        }
        assertEquals(twoWeeks(3), twoWeeks(3))
        assertNotNull(twoWeeks(3).lastNight)
    }
}
