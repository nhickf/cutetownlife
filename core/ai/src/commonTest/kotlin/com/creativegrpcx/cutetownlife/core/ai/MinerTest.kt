package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CTL-704: the miner sub-role on the worker and farmer brains (Design Reviews F2, M12). */
class MinerTest {
    /** No storms, and incidents off as in the sim-bots worlds (CTL-956): brains never answer a theft or a cold. */
    private val t = Balance.DEFAULT.copy(
        stormTenthsPerSeason = emptyMap(),
        drama = Balance.DEFAULT.drama.copy(incidents = IncidentLevel.OFF),
    )

    /** A cave-in on one swing in five, with real danger: warnings come every day. */
    private val risky = t.copy(mining = t.mining.copy(danger = MiningDanger.REAL, caveInBasisPoints = 2_000))

    /** A solo [role] with the miner sub-role and the quarry road built, playing [style] on [tunables]. */
    private fun miner(
        role: Role = Role.WORKER,
        style: Style = Style.CAREFUL,
        tunables: Tunables = t,
        pass: Boolean = false,
        road: Boolean = true,
    ): Brain {
        val start = if (role == Role.WORKER) GameState.newWorker(1, tunables) else GameState.newFarmer(1, tunables)
        val built = if (road) start.build(TownProject.QUARRY_ROAD) else start
        val withPass = built.copy(
            players = built.players.map { it.copy(mining = it.mining.copy(pass = pass), cash = it.cash + 5_000) },
        )
        return brainFor(role, Table(withPass), SOLO_PLAYER_ID, style, miner = true)
    }

    private fun Brain.actions(day: Int? = null): List<Action> =
        log.filter { day == null || it.date.day == day }.map { it.action }

    /** Swings at the quarry's nodes and the cave's rocks. */
    private fun List<Action>.swings(): Int = count { it == Action.MineRock || it == Action.MineNode }

    @Test
    fun theWorkerMinesAfterItsShiftsWithTheStaminaLeft() {
        // At the doc's drops (100%) a shift pays more than the swings its stamina would bring.
        val brain =
            miner(pass = true, tunables = t.copy(mining = t.mining.copy(mineKgPercent = 100, deepFindPercent = 100)))
        brain.play(14)
        assertEquals(emptyList(), brain.rejections)
        (1..14).forEach { day ->
            val actions = brain.actions(day)
            assertEquals(2, actions.count { it is Action.WorkShift }, "day $day: $actions")
            val trip = actions.indexOfFirst { it is Action.GoToQuarry }
            assertTrue(trip > actions.indexOfLast { it is Action.WorkShift }, "day $day: $actions")
            assertTrue(actions.swings() >= 5, "day $day: $actions")
        }
        assertTrue(brain.log.none { it.action is Action.ChooseWake }, "it never passed out")
        assertTrue(brain.actions().any { it is Action.SellToFund || it is Action.SellToHardware })
    }

    @Test
    fun theWorkerSkipsAShiftThatCostsItsTripMoreThanItPays() {
        // At the solved drops a shift's stamina brings more at the quarry than the shift pays (PO review, #181).
        val brain = miner(pass = true)
        brain.play(14)
        assertEquals(emptyList(), brain.rejections)
        (1..14).forEach { day ->
            val actions = brain.actions(day)
            assertEquals(0, actions.count { it is Action.WorkShift }, "day $day: $actions")
            assertTrue(actions.swings() >= 10, "day $day: $actions")
        }
        assertTrue(brain.log.none { it.action is Action.ChooseWake }, "it never passed out")
        // Without the pass it works its shifts.
        val noPass = miner().apply { play(1) }
        assertEquals(2, noPass.actions(1).count { it is Action.WorkShift })
    }

    @Test
    fun theFarmerMinesAfterItsFarm() {
        val brain = miner(Role.FARMER, pass = true)
        brain.play(7)
        assertEquals(emptyList(), brain.rejections)
        (1..7).forEach { day ->
            val actions = brain.actions(day)
            val trip = actions.indexOfFirst { it is Action.GoToQuarry }
            assertTrue(trip > actions.indexOfLast { it is Action.Plant || it is Action.Water }, "day $day: $actions")
        }
    }

    @Test
    fun thePassIsBoughtOnceTheRoadIsOpenAndATripPaysItBack() {
        val noRoad = miner(road = false).apply { play(20) }
        assertTrue(Action.BuyQuarryPass !in noRoad.actions(), "no road, no pass")
        val brain = miner()
        brain.play(20)
        val bought = brain.log.first { it.action == Action.BuyQuarryPass }.date.day
        assertTrue(bought > 1, "it learns what a trip earns first (bought on day $bought)")
        assertTrue(brain.log.any { it.action is Action.GoToQuarry && it.date.day > bought })
        // Without the sub-role nobody buys one.
        val plain =
            brainFor(Role.WORKER, Table(GameState.newWorker(1, t).build(TownProject.QUARRY_ROAD)), SOLO_PLAYER_ID)
        plain.play(20)
        assertTrue(plain.log.none { it.action == Action.BuyQuarryPass || it.action is Action.GoToQuarry })
    }

    @Test
    fun aCarefulMinerStepsBackAndAGreedyOneKeepsSwinging() {
        val careful = miner(pass = true, tunables = risky).apply { play(10) }
        assertEquals(emptyList(), careful.rejections)
        assertTrue(Action.StepBack in careful.actions(), "${careful.actions()}")
        assertTrue(Action.KeepSwinging !in careful.actions())
        assertFalse(careful.state.players.single().mining.injured)

        val greedy = miner(style = Style.GREEDY, pass = true, tunables = risky).apply { play(10) }
        assertEquals(emptyList(), greedy.rejections)
        assertTrue(Action.KeepSwinging in greedy.actions(), "${greedy.actions()}")
    }

    @Test
    fun itNeverBuysTheBackpackOrGearAndSellsClayToTheHardwareStore() {
        val brain = miner(Role.FARMER, pass = true)
        brain.play(28)
        val player = brain.state.players.single()
        assertFalse(player.mining.backpack)
        assertTrue(brain.actions().none { it is Action.BuyMiningGear })
        // Clay's buyer is the Hardware Store (CTL-803); the Village Fund never takes it.
        assertTrue(brain.actions().none { (it as? Action.SellToFund)?.itemId == ItemIds.CLAY })
        assertTrue(brain.actions().any { (it as? Action.SellToHardware)?.itemId == ItemIds.CLAY })
    }

    @Test
    fun onlyAFarmerOrAWorkerMines() {
        assertFailsWith<IllegalArgumentException> {
            brainFor(Role.VENDOR, Table(GameState.newVendor(1, t)), SOLO_PLAYER_ID, miner = true)
        }
    }
}
