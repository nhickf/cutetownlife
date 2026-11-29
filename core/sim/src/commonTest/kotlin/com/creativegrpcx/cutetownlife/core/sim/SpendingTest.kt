package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-407 (Design Review E2): tools with condition, house upgrade 1 and land tax. */
class SpendingTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val farmer = GameState.newFarmer(seed = 1).withPlayer { it.copy(cash = 50_000) }

    @Test
    fun toolsStartAtTierOneAndWearOnePerUse() {
        assertEquals(HeldTool(tier = 1, condition = 100), farmer.player.tool(Tool.HOE))
        val planted = farmer.act(Action.Plant(0, TOMATO))
        assertEquals(99, planted.player.tool(Tool.HOE).condition)
        assertEquals(100, planted.player.tool(Tool.WATERING_CAN).condition)
        assertEquals(t.plantCost.stamina, farmer.player.stamina - planted.player.stamina)
        val watered = if (planted.weather == Weather.RAIN) planted else planted.act(Action.Water(0))
        if (planted.weather != Weather.RAIN) assertEquals(99, watered.player.tool(Tool.WATERING_CAN).condition)
    }

    @Test
    fun aWornToolCostsTwentyPercentMoreStaminaAndATierTwoOneSavesAQuarter() {
        fun plantStamina(hoe: HeldTool): Int {
            val state = farmer.withPlayer { it.copy(tools = mapOf(Tool.HOE to hoe)) }
            return state.player.stamina - state.act(Action.Plant(0, TOMATO)).player.stamina
        }
        assertEquals(3, plantStamina(HeldTool(tier = 1, condition = 50))) // not worn yet at 50
        assertEquals(4, plantStamina(HeldTool(tier = 1, condition = 49))) // 3 × 1.2 = 3.6, rounded half up
        assertEquals(2, plantStamina(HeldTool(tier = 2))) // 3 × 0.75 = 2.25
        assertEquals(3, plantStamina(HeldTool(tier = 2, condition = 10))) // 3 × 0.75 × 1.2 = 2.7
        assertEquals(Cost(5, 9), t.withTool(Cost(5, 10), HeldTool(tier = 2, condition = 0))) // 10 × 0.75 × 1.2
    }

    @Test
    fun aRepairCostsTenPercentOfTheTierPriceAndRestoresTheTool() {
        val worn = farmer.withPlayer {
            it.copy(
                clock = Clock.at(9, 0),
                tools = mapOf(
                    Tool.HOE to HeldTool(1, 30),
                    Tool.WATERING_CAN to HeldTool(2, 40),
                ),
            )
        }
        val hoe = worn.act(Action.RepairTool(Tool.HOE))
        assertEquals(100, hoe.player.tool(Tool.HOE).condition)
        assertEquals(-40L, hoe.player.flowsToday[MoneyFlow.REPAIRS]) // 10% of ₱400 (tier 1 counts as ₱400)
        val can = hoe.act(Action.RepairTool(Tool.WATERING_CAN))
        assertEquals(HeldTool(2, 100), can.player.tool(Tool.WATERING_CAN))
        assertEquals(-120L, can.player.flowsToday[MoneyFlow.REPAIRS]) // + 10% of ₱800
        assertEquals(50_000 - 120L, can.player.cash)
        assertEquals(Clock.at(9, 20), can.player.clock) // two 10-minute visits
        assertEquals(Rejection.NothingToRepair(Tool.HOE), reduce(can, Action.RepairTool(Tool.HOE)).rejection)
        val early = worn.withPlayer { it.copy(clock = Clock.at(7, 0)) }
        assertEquals(Rejection.HardwareStoreClosed, reduce(early, Action.RepairTool(Tool.HOE)).rejection)
    }

    @Test
    fun tierTwoToolsAreBoughtOnceForEightHundred() {
        val shopping = farmer.withPlayer { it.copy(clock = Clock.at(8, 0)) }
        val bought = shopping.act(Action.BuyUpgrade(Upgrade.HOE_2)).act(Action.BuyUpgrade(Upgrade.WATERING_CAN_2))
        assertEquals(HeldTool(tier = 2), bought.player.tool(Tool.HOE))
        assertEquals(HeldTool(tier = 2), bought.player.tool(Tool.WATERING_CAN))
        assertEquals(-1_600L, bought.player.flowsToday[MoneyFlow.UPGRADES])
        assertTrue(bought.player.owns(Upgrade.HOE_2))
        assertEquals(Rejection.AlreadyOwned(Upgrade.HOE_2), reduce(bought, Action.BuyUpgrade(Upgrade.HOE_2)).rejection)
        // Net worth counts both at the 80% buy-back, like the other upgrades.
        assertEquals(shopping.netWorth("p1") - 1_600 + 1_280, bought.netWorth("p1"))
    }

    @Test
    fun theHouseUpgradeAddsTenMaxStaminaAndADayAtHome() {
        val shopping = farmer.withPlayer { it.copy(clock = Clock.at(8, 0)) }
        val house = shopping.act(Action.BuyUpgrade(Upgrade.HOUSE_UPGRADE_1))
        assertTrue(house.player.houseUpgrade1)
        assertEquals(50_000 - 25_000L, house.player.cash)
        assertEquals(110, house.player.maxStamina(t))
        assertEquals(110, house.act(Action.Sleep).player.stamina) // a full night's sleep fills the bigger bar
        assertEquals(100, shopping.act(Action.Sleep).player.stamina)

        assertEquals(3, Catalog.item(TOMATO).shelfDays)
        fun daysKept(iceBox: Boolean, upgraded: Boolean): Int {
            var state = GameState.new(seed = 1).withPlayer {
                it.copy(
                    iceBox = iceBox,
                    houseUpgrade1 = upgraded,
                    inventory = Inventory.of(TOMATO to 10L, on = GameDate.FIRST),
                )
            }
            var days = 0
            while (state.player.inventory.count(TOMATO) > 0) {
                days++
                state = state.act(Action.Sleep)
            }
            return days
        }
        assertEquals(4, daysKept(iceBox = false, upgraded = true)) // 3 + 1
        assertEquals(6, daysKept(iceBox = true, upgraded = true)) // 3 + 2 + 1: stacks with the ice box
    }

    @Test
    fun propertyValueIsTheHouseTheUpgradesAndTheTools() {
        val start = farmer.player
        assertEquals(20_000 + 400 + 400L, farmer.propertyValue(start)) // tier 1 tools count ₱400 each
        val owned = start.copy(
            houseUpgrade1 = true,
            iceBox = true,
            stallDisplay = true,
            tools = mapOf(Tool.HOE to HeldTool(tier = 2)),
        )
        assertEquals(20_000 + 25_000 + 4_000 + 3_000 + 800 + 400L, farmer.propertyValue(owned))
        assertEquals(532L, farmer.landTax(owned)) // 1% of ₱53,200
    }

    /** Sleeps until the night of [day] is over (the morning after it). */
    private fun GameState.sleepThrough(day: Int): GameState {
        var state = this
        while (state.date.day <= day) state = state.act(Action.Sleep)
        return state
    }

    @Test
    fun landTaxIsChargedOnTheSeasonsLastNightOnly() {
        val worker = GameState.newWorker(seed = 1).withPlayer { it.copy(cash = 5_000) }
        val tax = worker.landTax(worker.player)
        assertEquals(208L, tax) // 1% of ₱20,800 (house and two tier 1 tools)
        val before = worker.sleepThrough(GameDate.DAYS_PER_SEASON - 1)
        assertEquals(0L, before.player.flowsSeason[MoneyFlow.LAND_TAX] ?: 0L)
        val after = before.act(Action.Sleep) // the season's last night
        assertEquals(-tax, after.lastNight!!.players.single().flows[MoneyFlow.LAND_TAX])
        assertEquals(tax, after.lastNight!!.players.single().landTax)
        assertEquals(-tax, after.player.lastSeasonFlows[MoneyFlow.LAND_TAX])
        assertEquals(FlowClass.SINK, MoneyFlow.LAND_TAX.flowClass)
    }

    @Test
    fun unpaidLandTaxBecomesDebtWithoutCountingAsUnpaidRent() {
        val broke = GameState.newWorker(seed = 1).sleepThrough(GameDate.DAYS_PER_SEASON - 1).withPlayer {
            it.copy(cash = 50)
        }
        val after = broke.act(Action.Sleep)
        assertEquals(0L, after.player.cash)
        assertEquals(208L - 50, after.player.debt)
        assertEquals(0, after.player.unpaidRentDays)
    }

    @Test
    fun aSaveFromBeforeUpkeepPlaysWithoutLandTaxOrWear() {
        val saved = SaveCodec.encode(farmer).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":5")
        val old = saved.replace(Regex(",\"landTaxPermille\":\\d+"), "").replace(Regex(",\"toolWearPerUse\":\\d+"), "")
        val loaded = (SaveCodec.decode(old) as DecodeResult.Ok).state
        assertEquals(0, loaded.tunables.landTaxPermille)
        assertEquals(0, loaded.tunables.toolWearPerUse)
        assertEquals(100, loaded.act(Action.Plant(0, TOMATO)).player.tool(Tool.HOE).condition)
        assertFalse(loaded.player.houseUpgrade1)
    }
}
