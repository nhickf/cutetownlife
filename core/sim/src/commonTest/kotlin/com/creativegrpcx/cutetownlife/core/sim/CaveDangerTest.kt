package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** CTL-817: the cave danger setting (Design Review M12, D-1103). */
class CaveDangerTest {
    /** A worker at the quarry with the pass and the road, at 09:00. */
    private fun atQuarry(): GameState = GameState.newWorker(seed = 1).build(TownProject.QUARRY_ROAD).let { s ->
        s.copy(
            players = s.players.map {
                it.copy(clock = Clock.at(9, 0), mining = it.mining.copy(pass = true, atQuarry = true))
            },
        )
    }

    private fun GameState.inCave(floor: Int = 1): GameState =
        copy(players = players.map { it.copy(mining = it.mining.copy(floor = floor)) })

    @Test
    fun theSettingChangesTheCaveInChanceAndCostsNothing() {
        val start = atQuarry()
        val player = start.players.single()
        assertEquals(MiningDanger.MILD, start.tunables.mining.danger)
        val mild = start.caveInBasisPoints(player, 1)
        assertEquals(50, mild)

        val off = reduce(start, Action.SetCaveDanger(MiningDanger.OFF))
        assertNull(off.rejection)
        assertEquals(MiningDanger.OFF, off.state.tunables.mining.danger)
        assertEquals(0, off.state.caveInBasisPoints(player, 1))
        assertEquals(0, off.state.caveInBasisPoints(player, 40))
        // No clock, no stamina, no money.
        val after = off.state.players.single()
        assertEquals(player.clock, after.clock)
        assertEquals(player.stamina, after.stamina)
        assertEquals(player.cash, after.cash)

        val real = reduce(off.state, Action.SetCaveDanger(MiningDanger.REAL)).state
        assertEquals(MiningDanger.REAL, real.tunables.mining.danger)
        assertEquals(mild, real.caveInBasisPoints(player, 1))
        // Only the danger changed among the tunables.
        assertEquals(
            start.tunables.copy(mining = start.tunables.mining.copy(danger = MiningDanger.REAL)),
            real.tunables,
        )
    }

    @Test
    fun refusedWhileAnyPlayerIsInTheCave() {
        val inCave = atQuarry().inCave(floor = 3)
        assertEquals(Rejection.DangerLocked, reduce(inCave, Action.SetCaveDanger(MiningDanger.OFF)).rejection)

        // Another player in the cave locks it for everyone.
        val world = GameState.newSolo(seed = 1, role = Role.FARMER)
        val neighbor = world.players.first { !it.human }
        val busy = world.copy(
            players = world.players.map {
                if (it.id == neighbor.id) it.copy(mining = it.mining.copy(atQuarry = true, floor = 1)) else it
            },
        )
        val human = world.players.first { it.human }
        assertEquals(
            Rejection.DangerLocked,
            reduce(busy, PlayerAction(human.id, Action.SetCaveDanger(MiningDanger.REAL))).rejection,
        )

        // Out of the cave, it goes through again.
        val out = reduce(inCave, Action.LeaveCave).state
        assertNull(reduce(out, Action.SetCaveDanger(MiningDanger.OFF)).rejection)
    }

    @Test
    fun onlyAHumanSetsIt() {
        val world = GameState.newSolo(seed = 1, role = Role.FARMER)
        val neighbor = world.players.first { !it.human }
        assertEquals(
            Rejection.HumansOnly,
            reduce(world, PlayerAction(neighbor.id, Action.SetCaveDanger(MiningDanger.OFF))).rejection,
        )
    }

    @Test
    fun aSaveRoundTripKeepsIt() {
        for (danger in MiningDanger.entries) {
            val set = reduce(atQuarry(), Action.SetCaveDanger(danger)).state
            val loaded = SaveCodec.decode(SaveCodec.encode(set))
            assertIs<DecodeResult.Ok>(loaded)
            assertEquals(danger, loaded.state.tunables.mining.danger)
        }
    }
}
