package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.xp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-1023: Health and Tech XP come only from a post and photos, which brains never take: over a 30-day solo run no AI
 * neighbour earns any, and none holds a post or an album.
 */
class HealthTechBrainTest {
    @Test
    fun brainsNeverEarnHealthOrTechXp() {
        val table = Table(GameState.newSolo(seed = 7, role = Role.WORKER, difficulty = Difficulty.NORMAL))
        val neighbors = Neighbors(table, seed = 7)
        repeat(30) { day ->
            neighbors.playDay()
            table.state.players.filter { !it.human }.forEach { p ->
                assertEquals(0L, p.xp(Skill.HEALTH), "${p.id} day ${day + 1}")
                assertEquals(0L, p.xp(Skill.TECH), "${p.id} day ${day + 1}")
                assertEquals(null, p.post, p.id)
                assertTrue(p.album.isEmpty(), p.id)
            }
            assertTrue(table.apply(PlayerAction("p1", Action.Sleep)).accepted)
        }
    }
}
