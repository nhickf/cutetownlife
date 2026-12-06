package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.level
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Design Review B5's targets, on the solved table. */
class FocusedXpTest {
    @Test
    fun dayOneEndsAtLevelTwoInTheCoreSkillForEveryRole() {
        val world = World(Scenarios.named("solo").actors, seed = 1).apply { play(1) }
        world.seats.forEach { actor ->
            val player = world.state.players.single { it.id == actor.playerId }
            val core = Balance.CORE_SKILL.getValue(actor.spec.role)
            assertTrue(player.level(core) >= 2, "${actor.playerId} ${actor.spec.role}: ${player.skillMilliXp}")
        }
        assertEquals(
            setOf(Role.FARMER, Role.VENDOR, Role.BUTCHER, Role.WORKER, Role.FISHER),
            world.seats.map {
                it.spec.role
            }.toSet(),
        )
    }

    @Test
    fun eachCoreRoleEarns110To130XpAFocusedDay() {
        // The careful bots of solo, days 1–28, the median of the 5 seeds, in the game as played. CTL-318 solved the
        // table on a starter kit (no purchase rule, no starting hens); with the purchase rule the farmer leases plots
        // and read 223 a day, so CTL-832 re-solved PLANT, WATER, HARVEST (8) and CATCH (10) on the default world,
        // the one the checks table measures.
        val runs = runWorld(Scenarios.named("solo"), seeds = 5, years = 1)
        val spec = CheckBooks.load().checks.single { it.id == "focused_xp" }
        val measures = CheckRules.FocusedXp.measures(runs.map(SeedTables::of), Band(spec.band))
        assertEquals(listOf("butcher", "farmer", "fisher", "vendor", "worker"), measures.map { it.name })
        measures.forEach { assertEquals(true, it.inBand, "$it") }
    }
}
