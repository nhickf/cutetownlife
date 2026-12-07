package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.landTax
import com.creativegrpcx.cutetownlife.core.sim.tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-407 (Design Review E2): brains buy from the wish list and repair worn tools, keeping the reserve. */
class WishListTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    /** A farmer whose day is only the shared purchases, repairs and wants. */
    private class Shopper(table: GameTable, style: Style, private val busyUntil: Clock?) :
        Brain(table, SOLO_PLAYER_ID, style) {
        override val name = "Shopper"

        override fun planDay() {
            val until = busyUntil ?: return
            act(Action.Wait(until.minutes - state.players.single().clock.minutes))
        }

        override fun purchaseOptions(): List<Purchase> = emptyList()
    }

    private fun shopper(
        cash: Long,
        style: Style = Style.CAREFUL,
        tools: Map<Tool, HeldTool> = emptyMap(),
        house: Int = 0,
        savings: Long = 0,
        busyUntil: Clock? = null,
    ): Shopper {
        val start = GameState.newFarmer(seed = 1, t).let { state ->
            state.copy(
                players = state.players.map {
                    it.copy(
                        cash = cash,
                        savings = savings,
                        tools = tools,
                        houseUpgrade1 = house >= 1,
                        houseUpgrade2 = house >= 2,
                    )
                },
            )
        }
        return Shopper(Table(start), style, busyUntil)
    }

    private val tier2 = mapOf(Tool.WATERING_CAN to HeldTool(tier = 2), Tool.HOE to HeldTool(tier = 2))

    private fun Shopper.bought(): List<Upgrade> = log.mapNotNull { (it.action as? Action.BuyUpgrade)?.upgrade }

    private fun Shopper.furnitureBought(): List<FurnitureKind> =
        log.mapNotNull { (it.action as? Action.BuyFurniture)?.kind }

    /** Cash that covers [price] and the reserve exactly: next season's plot rent and this season's land tax. */
    private fun Shopper.covering(price: Long): Long {
        val player = state.players.single()
        return price + player.plots.size * t.plotRentPerSeason + state.landTax(player)
    }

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

    @Test
    fun afterHouseUpgradeOneComeUpgradeTwoThenTheFurnitureOnePieceADay() {
        val brain = shopper(cash = 1_000_000).apply { play(14) }
        assertEquals(
            listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2, Upgrade.HOUSE_UPGRADE_1, Upgrade.HOUSE_UPGRADE_2),
            brain.bought(),
        )
        val set = listOf(
            FurnitureKind.TABLE,
            FurnitureKind.CHAIR,
            FurnitureKind.CHAIR,
            FurnitureKind.PLANT,
            FurnitureKind.SMALL_PLANT,
            FurnitureKind.WARDROBE,
            FurnitureKind.KITCHEN_COUNTER,
            FurnitureKind.CHEST,
        )
        assertEquals(set, brain.furnitureBought())
        val days = brain.log.filter { it.action is Action.BuyUpgrade || it.action is Action.BuyFurniture }
        assertEquals((1..12).toList(), days.map { it.date.day }) // one want a day, nothing after the set
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
        // Brains don't decorate: the pieces wait in the box, the starter bed and chest stand alone.
        val furniture = brain.state.players.single().furniture
        assertEquals(
            mapOf(
                FurnitureKind.TABLE to 1,
                FurnitureKind.CHAIR to 2,
                FurnitureKind.PLANT to 1,
                FurnitureKind.SMALL_PLANT to 1,
                FurnitureKind.WARDROBE to 1,
                FurnitureKind.KITCHEN_COUNTER to 1,
                FurnitureKind.CHEST to 1,
            ),
            furniture.box.filterValues { it > 0 },
        )
        assertEquals(setOf(FurnitureKind.BED, FurnitureKind.CHEST), furniture.placed.map { it.kind }.toSet())
    }

    @Test
    fun houseUpgradeTwoWaitsForTheReserve() {
        val probe = shopper(cash = 0, style = Style.GREEDY, tools = tier2, house = 1)
        val needed = probe.covering(t.house.upgrade2Price)
        val short = shopper(cash = needed - 1, style = Style.GREEDY, tools = tier2, house = 1).apply { play(1) }
        assertEquals(emptyList(), short.bought())
        assertEquals(emptyList(), short.furnitureBought()) // the house comes first: no furniture while it waits
        val enough = shopper(cash = needed, style = Style.GREEDY, tools = tier2, house = 1).apply { play(1) }
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_2), enough.bought())
    }

    @Test
    fun aCarefulBrainWaitsForOneAndAHalfTimesUpgradeTwo() {
        // ₱110,000 covers ₱80,000 and the reserve, not the careful ₱120,000.
        val careful = shopper(cash = 110_000, tools = tier2, house = 1).apply { play(1) }
        assertEquals(emptyList(), careful.bought())
        val greedy = shopper(cash = 110_000, style = Style.GREEDY, tools = tier2, house = 1).apply { play(1) }
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_2), greedy.bought())
        assertEquals(
            listOf(Upgrade.HOUSE_UPGRADE_2),
            shopper(cash = 120_000, tools = tier2, house = 1).apply {
                play(1)
            }.bought(),
        )
    }

    @Test
    fun furnitureNeedsOnlyTheReserveAndComesOneADay() {
        // A careful brain buys a ₱800 table without waiting for 1.5×: the house rule is for the house alone.
        val probe = shopper(cash = 0, tools = tier2, house = 2)
        val needed = probe.covering(t.furniture.prices.getValue(FurnitureKind.TABLE))
        assertEquals(
            emptyList(),
            shopper(cash = needed - 1, tools = tier2, house = 2).apply {
                play(1)
            }.furnitureBought(),
        )
        val brain = shopper(cash = needed + 300, tools = tier2, house = 2).apply { play(1) }
        assertEquals(listOf(FurnitureKind.TABLE), brain.furnitureBought()) // the chair's cash is there; one a day
    }

    private fun Shopper.withdrawals(): List<Long> = log.mapNotNull { (it.action as? Action.Withdraw)?.amount }

    @Test
    fun savingsPayForAWantAtTheCooperative() {
        // CTL-884: ₱6,000 cash can't pay ₱25,000; the brain withdraws what the house and the reserve need, then buys.
        val brain = shopper(cash = 6_000, savings = 200_000, tools = tier2)
        val needed = brain.covering(t.houseUpgrade1Price) // before the house raises the land tax
        brain.play(1)
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_1), brain.bought())
        assertEquals(listOf(needed - 6_000), brain.withdrawals())
        val player = brain.state.players.single()
        assertEquals(200_000 - (needed - 6_000), player.savings)
        val withdrew = brain.log.indexOfFirst { it.action is Action.Withdraw }
        val bought = brain.log.indexOfFirst { it.action is Action.BuyUpgrade }
        assertTrue(withdrew in 0 until bought, "withdraws before buying")
        assertTrue(brain.log[withdrew].at >= t.cooperativeOpens)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun noWithdrawalOutsideTheCooperativesHours() {
        // At 17:00 the cooperative is closed (the Hardware Store isn't): no withdrawal, no house.
        val late = shopper(cash = 6_000, savings = 200_000, tools = tier2, busyUntil = Clock.at(17, 0)).apply {
            play(1)
        }
        assertEquals(emptyList(), late.withdrawals())
        assertEquals(emptyList(), late.bought())
        assertTrue(late.rejections.isEmpty(), "${late.rejections}")
        // Busy until 16:00, it still goes.
        val inTime = shopper(cash = 6_000, savings = 200_000, tools = tier2, busyUntil = Clock.at(16, 0))
            .apply { play(1) }
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_1), inTime.bought())
    }

    @Test
    fun theCarefulTestCountsSavings() {
        // ₱6,000 + ₱25,000 covers ₱25,000 and the reserve, not the careful ₱37,500; ₱6,000 + ₱32,000 does.
        val careful = shopper(cash = 6_000, savings = 25_000, tools = tier2).apply { play(1) }
        assertEquals(emptyList(), careful.bought())
        assertEquals(emptyList(), careful.withdrawals())
        val greedy = shopper(cash = 6_000, savings = 25_000, style = Style.GREEDY, tools = tier2).apply { play(1) }
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_1), greedy.bought())
        val richer = shopper(cash = 6_000, savings = 32_000, tools = tier2).apply { play(1) }
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_1), richer.bought())
    }

    @Test
    fun aBrainWithoutSavingsIsUnchanged() {
        val brain = shopper(cash = 6_000, tools = tier2).apply { play(3) }
        assertEquals(emptyList(), brain.bought())
        assertEquals(emptyList(), brain.withdrawals())
        // Cash that covers it alone: no errand to the cooperative.
        val rich = shopper(cash = 50_000, savings = 200_000, tools = tier2).apply { play(1) }
        assertEquals(listOf(Upgrade.HOUSE_UPGRADE_1), rich.bought())
        assertEquals(emptyList(), rich.withdrawals())
    }
}
