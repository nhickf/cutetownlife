package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-311: the stall display and the ice box, bought at the Hardware Store. */
class UpgradesTest {
    /** The rule is measured at the pre-E1 stall cap of 60, where one seller can show more than a wave takes. */
    private val t = Balance.DEFAULT.copy(stallCap = 60)
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val shopping = GameState.newVendor(seed = 1).withPlayer { it.copy(clock = Clock.at(8, 0), cash = 10_000) }

    @Test
    fun bothUpgradesAreBoughtOnceAtTheHardwareStore() {
        val display = shopping.act(Action.BuyUpgrade(Upgrade.STALL_DISPLAY))
        assertTrue(display.player.stallDisplay)
        assertEquals(10_000 - t.stallDisplayPrice, display.player.cash)
        assertEquals(-t.stallDisplayPrice, display.player.flowsToday[MoneyFlow.UPGRADES])
        assertEquals(Clock.at(8, 10), display.player.clock) // 10 minutes
        assertEquals(shopping.player.stamina, display.player.stamina) // no stamina
        val both = display.act(Action.BuyUpgrade(Upgrade.ICE_BOX))
        assertTrue(both.player.iceBox)
        assertEquals(10_000 - 1_200 - 4_000L, both.player.cash)
        assertEquals(-5_200, both.player.flowsToday[MoneyFlow.UPGRADES])
        assertEquals(
            Rejection.AlreadyOwned(Upgrade.STALL_DISPLAY),
            reduce(both, Action.BuyUpgrade(Upgrade.STALL_DISPLAY)).rejection,
        )
        assertEquals(
            Rejection.AlreadyOwned(Upgrade.ICE_BOX),
            reduce(both, Action.BuyUpgrade(Upgrade.ICE_BOX)).rejection,
        )
        // Net worth counts both at the 80% buy-back.
        assertEquals(both.player.cash + 5_200 * 80 / 100, both.netWorth("p1") - goodsWorth(both))
    }

    private fun goodsWorth(state: GameState): Long =
        state.netWorth("p1") - state.player.cash - (if (state.player.iceBox) t.iceBoxPrice * 80 / 100 else 0) -
            if (state.player.stallDisplay) t.stallDisplayPrice * 80 / 100 else 0

    @Test
    fun theStoreKeepsItsHoursAndTheDisplayNeedsAStall() {
        fun at(clock: Clock) =
            reduce(shopping.withPlayer { it.copy(clock = clock) }, Action.BuyUpgrade(Upgrade.ICE_BOX))
        assertEquals(Rejection.HardwareStoreClosed, at(Clock.at(7, 55)).rejection)
        assertEquals(Rejection.HardwareStoreClosed, at(Clock.at(17, 55)).rejection) // the visit would end at 18:05
        assertNull(at(Clock.at(17, 50)).rejection)
        val noStall = GameState.newFarmer(seed = 1).withPlayer { it.copy(clock = Clock.at(9, 0), cash = 10_000) }
        assertEquals(Rejection.NoStall, reduce(noStall, Action.BuyUpgrade(Upgrade.STALL_DISPLAY)).rejection)
        assertNull(reduce(noStall, Action.BuyUpgrade(Upgrade.ICE_BOX)).rejection) // anyone can keep goods cold
        val poor = shopping.withPlayer { it.copy(cash = 1_199) }
        assertEquals(
            Rejection.NotEnoughCash(needed = 1_200, available = 1_199),
            reduce(poor, Action.BuyUpgrade(Upgrade.STALL_DISPLAY)).rejection,
        )
    }

    @Test
    fun aDisplaySellsAboutFifteenPercentMoreOfAContestedWave() {
        // Two sellers with equal stock and tier, more than the day's demand between them: one has the display.
        fun seller(id: String, display: Boolean) = Player(
            id = id,
            name = id,
            cash = 0,
            clock = Clock.at(5, 45),
            stall = Stall(),
            stallDisplay = display,
            inventory = Inventory.of(TOMATO to 60L),
            soldYesterday = mapOf(TOMATO to 60L), // shows all 60
        )
        // One wave all day, so the split is that one wave's (later waves re-weigh by the stock left).
        val oneWave = t.copy(buyerWaves = listOf(BuyerWave(Clock.at(6, 0), Clock.at(19, 0), sharePercent = 100)))
        var state = GameState.new(seed = 1, oneWave).copy(players = listOf(seller("a", true), seller("b", false)))
        listOf("a", "b").forEach { id ->
            state = reduce(state, PlayerAction(id, Action.StockStall(TOMATO, 60, Tier.FAIR))).state
        }
        val sales = StallSales.resolve(state).sales.associateBy { it.playerId }
        val withDisplay = sales.getValue("a").sold.toDouble()
        val without = sales.getValue("b").sold.toDouble()
        assertEquals(45.0 to 39.0, withDisplay to without)
        assertTrue(without < 60 && withDisplay < 60, "contested: $withDisplay, $without")
        assertTrue(withDisplay / without in 1.13..1.17, "$withDisplay vs $without") // 45 vs 39: x 1.15, rounded
    }

    /**
     * The vendor's stall net (income less tax) on a day it shows the most it may of every good the village buys:
     * 60 units each at Fair from 05:45, more than the morning wave takes, so every wave is contested.
     */
    private fun fullStallNet(display: Boolean): Long {
        val shown = t.villageDemand.keys.associateWith { t.stallCap }
        val start = GameState.newVendor(seed = 1, t)
        var state = start.withPlayer { player ->
            player.copy(
                clock = Clock.at(5, 45),
                stallDisplay = display,
                inventory = shown.entries.fold(Inventory()) { inventory, (id, units) ->
                    inventory.add(id, units, start.date)
                },
                soldYesterday = shown,
            )
        }
        shown.forEach { (id, units) -> state = state.act(Action.StockStall(id, units, Tier.FAIR)) }
        return StallSales.resolve(state).sales.sumOf { it.income - it.tax }
    }

    /** CTL-501: ₱1,200 and "within one season" (CTL-311's 5–10 days at ₱3,000 before). */
    @Test
    fun theDisplayPaysBackWithinOneSeason() {
        assertEquals(1_200, Balance.DEFAULT.stallDisplayPrice)
        val extraPerDay = fullStallNet(display = true) - fullStallNet(display = false)
        val days = t.stallDisplayPrice.toDouble() / extraPerDay
        assertTrue(days > 0 && days <= GameDate.DAYS_PER_SEASON, "P$extraPerDay a day: $days days")
    }

    @Test
    fun anIceBoxKeepsTomatoesFiveDays() {
        assertEquals(3, Catalog.item(TOMATO).shelfDays)
        fun daysKept(iceBox: Boolean): Int {
            var state = GameState.new(seed = 1).withPlayer {
                it.copy(iceBox = iceBox, inventory = Inventory.of(TOMATO to 10L, on = GameDate.FIRST))
            }
            var days = 0
            while (state.player.inventory.count(TOMATO) > 0) {
                days++
                state = state.act(Action.Sleep)
            }
            return days
        }
        assertEquals(3, daysKept(iceBox = false))
        assertEquals(5, daysKept(iceBox = true)) // 3 + 2
    }
}
