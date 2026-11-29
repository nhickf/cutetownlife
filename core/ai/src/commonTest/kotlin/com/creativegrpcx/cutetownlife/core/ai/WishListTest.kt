package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-407 (Design Review E2): brains buy from the wish list and repair worn tools, keeping the reserve. */
class WishListTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    /** A farmer whose day is only the shared purchases, repairs and wants. */
    private class Shopper(table: GameTable, style: Style) : Brain(table, SOLO_PLAYER_ID, style) {
        override val name = "Shopper"

        override fun planDay() = Unit

        override fun purchaseOptions(): List<Purchase> = emptyList()
    }

    private fun shopper(cash: Long, style: Style = Style.CAREFUL, tools: Map<Tool, HeldTool> = emptyMap()): Shopper {
        val start = GameState.newFarmer(seed = 1, t).let { state ->
            state.copy(players = state.players.map { it.copy(cash = cash, tools = tools) })
        }
        return Shopper(Table(start), style)
    }

    private fun Shopper.bought(): List<Upgrade> = log.mapNotNull { (it.action as? Action.BuyUpgrade)?.upgrade }

    @Test
    fun theWishListIsTierTwoToolsThenTheHouseOneADay() {
        val brain = shopper(cash = 50_000)
        brain.play(4)
        assertEquals(listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2, Upgrade.HOUSE_UPGRADE_1), brain.bought())
        assertEquals(listOf(1, 2, 3), brain.log.filter { it.action is Action.BuyUpgrade }.map { it.date.day })
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aCarefulBrainWaitsForOneAndAHalfTimesTheHousePrice() {
        // ₱36,000 less the tools' ₱1,600 and the plot rent's ₱1,100 covers ₱25,000 and the reserve, not ₱37,500.
        val careful = shopper(cash = 36_000).apply { play(4) }
        assertEquals(listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2), careful.bought())
        val greedy = shopper(cash = 36_000, style = Style.GREEDY).apply { play(4) }
        assertEquals(listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2, Upgrade.HOUSE_UPGRADE_1), greedy.bought())
    }

    @Test
    fun noWantIsBoughtIntoTheReserve() {
        // The plots' rent next season (4 × ₱275) and this season's land tax stay in cash: ₱800 + ₱1,000 isn't enough.
        val brain = shopper(cash = 1_800).apply { play(2) }
        assertEquals(emptyList(), brain.bought())
        assertEquals(listOf(Upgrade.WATERING_CAN_2), shopper(cash = 2_200).apply { play(2) }.bought())
    }

    @Test
    fun aWornToolIsRepaired() {
        val worn = mapOf(
            Tool.HOE to HeldTool(tier = 1, condition = 49),
            Tool.WATERING_CAN to HeldTool(tier = 1, condition = 50),
        )
        val brain = shopper(cash = 1_500, tools = worn).apply { play(1) }
        assertEquals(
            listOf<Action>(Action.RepairTool(Tool.HOE)),
            brain.log.map {
                it.action
            }.filterIsInstance<Action.RepairTool>(),
        )
        assertEquals(100, brain.state.players.single().tool(Tool.HOE).condition)
        assertEquals(50, brain.state.players.single().tool(Tool.WATERING_CAN).condition) // not worn yet
    }
}
