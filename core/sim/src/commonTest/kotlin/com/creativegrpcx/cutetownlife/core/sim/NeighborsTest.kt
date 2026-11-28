package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-313: AI neighbors are real players in the world. */
class NeighborsTest {
    @Test
    fun aNewSoloWorldHasTheHumanAndFourNeighbors() {
        Role.entries.forEach { role ->
            val world = GameState.newSolo(seed = 1, role = role, difficulty = Difficulty.HARD)
            assertEquals(5, world.players.size, "$role")
            assertEquals(4, world.players.count { it.isNeighbor }, "$role")
            assertEquals(listOf(role) + SOLO_NEIGHBOR_ROLES, world.players.map { it.role })
            assertEquals(listOf("p1", "p2", "p3", "p4", "p5"), world.players.map { it.id })
            assertEquals(
                listOf(null, Difficulty.HARD, Difficulty.HARD, Difficulty.HARD, Difficulty.HARD),
                world.players.map {
                    it.difficulty
                },
            )
            // Neighbors don't count toward the size factor: 1.0 and 120 residents, as for one human.
            assertEquals(1.0, world.sizeFactor, 1e-9)
            assertEquals(120, world.population)
            assertEquals(1, world.players.count { it.human })
        }
    }

    @Test
    fun aServerWorldFillsTheEmptyCoreRolesAndALateJoinerKeepsThem() {
        val world = GameState.newServer(seed = 1, humans = listOf(Role.FARMER, Role.VENDOR))
        assertEquals(listOf(Role.FARMER, Role.VENDOR, Role.BUTCHER, Role.WORKER), world.players.map { it.role })
        assertEquals(listOf(false, false, true, true), world.players.map { it.isNeighbor })
        assertEquals(4.0 / 3, world.sizeFactor, 1e-9) // sized for the 2 humans
        assertTrue(GameState.newServer(seed = 1, humans = CORE_ROLES).players.none { it.isNeighbor })
        // A butcher joins later: the neighbor butcher stays.
        val kit = GameState.newButcher(seed = 1).players.single().copy(id = "p5")
        val joined = world.join(kit)
        assertEquals(5, joined.players.size)
        assertEquals(2, joined.players.count { it.isNeighbor })
        assertEquals(2, joined.players.count { it.role == Role.BUTCHER })
    }

    @Test
    fun aNeighborIsRefusedWhatAHumanWouldBe() {
        // A neighbor vendor (p2 of a farmer's solo world) and a human vendor (p1 of a vendor's), the same moment.
        val neighbors = GameState.newSolo(seed = 1, role = Role.FARMER)
        val humans = GameState.newSolo(seed = 1, role = Role.VENDOR)
        fun at(state: GameState, id: String, clock: Clock) =
            state.copy(players = state.players.map { if (it.id == id) it.copy(clock = clock) else it })
        val cases = listOf(
            Clock.at(11, 0) to Action.BuyWholesale(ItemIds.TOMATO, 1), // the market is closed
            Clock.at(6, 0) to Action.Plant(0, ItemIds.TOMATO), // a vendor has no plots
            Clock.at(6, 0) to Action.BuyWholesale(ItemIds.TOMATO, 1_000), // more than the stock
            Clock.at(6, 0) to Action.StockStall(ItemIds.RICE, 5, Tier.FAIR), // nothing to stock
            Clock.at(6, 0) to Action.WorkShift(Job.PORTER), // no porter shift starts at 06:00
        )
        cases.forEach { (clock, action) ->
            val neighbor = reduce(at(neighbors, "p2", clock), PlayerAction("p2", action)).rejection
            val human = reduce(at(humans, "p1", clock), PlayerAction("p1", action)).rejection
            assertTrue(neighbor != null, "$action")
            assertEquals(human, neighbor, "$action")
        }
        assertTrue(neighbors.players.first { it.id == "p2" }.isNeighbor && !humans.players.first().isNeighbor)
    }
}
