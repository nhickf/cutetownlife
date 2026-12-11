package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * CTL-1017: no brain buys lumber or spare parts, enrols on the Trades course, buys a workbench, builds or sells furniture
 * or repairs a tool at a workbench, so a 30-day solo world plays as it did before the change: every step the brains take
 * is one they took before it (StepLog sees each), and nobody ends up enrolled or with anything built.
 */
class TradesBrainTest {
    @Test
    fun brainsNeverTakeUpATrade() {
        val start = GameState.newSolo(seed = 11, role = Role.FARMER, difficulty = Difficulty.NORMAL)
        val steps = StepLog(Table(start))
        val neighbors = Neighbors(steps, seed = 11)
        repeat(30) { day ->
            neighbors.playDay()
            assertTrue(steps.apply(PlayerAction("p1", Action.Sleep)).accepted, "day ${day + 1}")
        }
        val tradeActions = steps.steps.map { it.action }.filter {
            it is Action.BuyMaterial || it == Action.EnrolCourse || it == Action.AttendClass ||
                it is Action.BuildFurniture || it is Action.SellFurniture ||
                (it is Action.RepairTool && it.atWorkbench) ||
                (it is Action.BuyFurniture && it.kind == FurnitureKind.WORKBENCH)
        }
        assertTrue(tradeActions.isEmpty(), "$tradeActions")
        steps.state.players.forEach { p ->
            assertTrue(p.trades == null, p.id)
            assertTrue(p.furniture.built.isEmpty(), p.id)
            assertTrue((p.flowsSeason[MoneyFlow.COURSES] ?: 0L) == 0L, p.id)
            assertTrue((p.flowsSeason[MoneyFlow.MATERIALS] ?: 0L) == 0L, p.id)
            assertTrue(p.inventory.count(ItemIds.LUMBER) == 0L, p.id)
        }
        assertTrue(steps.steps.isNotEmpty(), "the brains played")
    }
}
