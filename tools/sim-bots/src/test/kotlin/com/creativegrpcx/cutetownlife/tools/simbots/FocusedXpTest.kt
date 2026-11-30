package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.level
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
        // The careful bots of solo, days 1–28, the median of the 5 seeds, on the starter kit the XP table was solved
        // for (CTL-318): with the purchase rule (CTL-312) the farmer leases plots and earns XP on each (PR findings).
        // The butcher's 2 starting hens (CTL-507) came after that kit: with them its line reads 130 (just over); the
        // default world's checks table measures the game as played (129 with them).
        val starter = mapOf(
            "brainPurchaseRule" to JsonPrimitive(false),
            "livestock" to JsonObject(mapOf("butcherStartingHens" to JsonPrimitive(0))),
        )
        val runs = runWorld(Scenarios.named("solo"), seeds = 5, years = 1, overrides = starter)
        val spec = CheckBooks.load().checks.single { it.id == "focused_xp" }
        val measures = CheckRules.FocusedXp.measures(runs.map(SeedTables::of), Band(spec.band))
        assertEquals(listOf("butcher", "farmer", "fisher", "vendor", "worker"), measures.map { it.name })
        measures.forEach { assertEquals(true, it.inBand, "$it") }
    }
}
