package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-962: the miner brain stays on floors 1–20 unless [MiningTunables.brainMaxFloor] says deeper. */
class DeepCaveMinerTest {
    /** A worker's miner plan with every elevator down to floor 40 reached. */
    private fun miner(tunables: Tunables): Miner {
        val start = GameState.newWorker(1, tunables)
        val state = start.copy(
            players = start.players.map { it.copy(mining = it.mining.copy(pass = true, elevator = 40)) },
        )
        return Miner(SOLO_PLAYER_ID, keepsSwinging = false, { state }, { Clock.at(22, 0) }, {})
    }

    @Test
    fun theBrainNeverGoesBelowFloor20ByDefault() {
        assertEquals(40, Balance.DEFAULT.mining.floors)
        assertEquals(20, Balance.DEFAULT.mining.brainMaxFloor)
        val plan = miner(Balance.DEFAULT)
        assertTrue(plan.targetFloor() <= 20, "target ${plan.targetFloor()}")
        assertTrue(plan.entryFloor() <= 20, "entry ${plan.entryFloor()}")
    }

    @Test
    fun itGoesDeeperWithBrainMaxFloor40() {
        val deep = Balance.DEFAULT.copy(mining = Balance.DEFAULT.mining.copy(brainMaxFloor = 40))
        val plan = miner(deep)
        assertTrue(plan.targetFloor() > 20, "target ${plan.targetFloor()}")
        assertTrue(plan.entryFloor() > 20, "entry ${plan.entryFloor()}")
    }
}
