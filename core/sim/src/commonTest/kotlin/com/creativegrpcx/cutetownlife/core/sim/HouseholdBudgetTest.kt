package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HouseholdBudgetTest {
    /** A village of the base population with one player showing silver tomatoes and pork from 06:00. */
    private fun market(tunables: Tunables): StallDay {
        val state = GameState.new(seed = 1, tunables)
        val tomatoes =
            StallListing(TOMATO, listOf(Batch(30, GameDate.FIRST, Quality.SILVER)), Tier.FAIR, Clock.at(6, 0))
        val pork = StallListing(PORK, listOf(Batch(20, GameDate.FIRST)), Tier.PREMIUM, Clock.at(6, 0))
        val player = state.players.single().copy(stall = Stall(listOf(tomatoes, pork)))
        return StallSales.resolve(state.copy(players = listOf(player)), withGoods = true)
    }

    private val StallDay.paid: Long get() = goods.sumOf { it.income + it.npcIncome }
    private val StallDay.npcUnits: Long get() = goods.sumOf { it.npcSold }

    @Test
    fun theBudgetIsResidentsTimesSpendTimesWageIndex() {
        val state = GameState.new(seed = 1)
        assertEquals(120L * 600, state.householdBudget())
        assertEquals(
            100_620L, // 150 x 600 x 1.118 (CTL-701: ₱600 with fish in the basket)
            state.copy(population = 150, wageIndexPermille = 1_118).householdBudget(),
        )
        // A storm keeps a fifth of the buyers home, and their money with them.
        val storm = state.copy(
            stormToday = Storm(StormStrength.STORM, GameDate.FIRST, GameDate.FIRST, cropLossPercent = 10),
        )
        assertEquals(120L * 600 * 80 / 100, storm.householdBudget())
    }

    @Test
    fun withPricesDoubledNpcBuyersBuyLessAndNeverPayMoreThanTheBudget() {
        val normal = market(Balance.DEFAULT)
        val doubled = market(Balance.DEFAULT.copy(stallPricePercent = 200))
        val budget = GameState.new(seed = 1).householdBudget()

        assertTrue(doubled.npcUnits < normal.npcUnits, "${doubled.npcUnits} < ${normal.npcUnits}")
        assertTrue(normal.paid <= budget, "${normal.paid} <= $budget")
        assertTrue(doubled.paid <= budget, "${doubled.paid} <= $budget")
        // At twice the prices the budget binds: the households spend (nearly) all of it.
        assertTrue(doubled.paid > budget * 95 / 100, "${doubled.paid} > 95% of $budget")
    }

    @Test
    fun staplesAreBoughtFirst() {
        val normal = market(Balance.DEFAULT).goods.associateBy { it.itemId }
        val doubled = market(Balance.DEFAULT.copy(stallPricePercent = 200)).goods.associateBy { it.itemId }
        Balance.DEFAULT.householdStaples.forEach { staple ->
            assertEquals(normal.getValue(staple).npcSold, doubled.getValue(staple).npcSold, staple)
        }
        assertTrue(doubled.getValue(TOMATO).sold < normal.getValue(TOMATO).sold)
    }

    @Test
    fun aBudgetThatIsNeverReachedChangesNothing() {
        val rich = market(Balance.DEFAULT.copy(householdSpendPerResident = 100_000))
        val unlimited = market(Balance.DEFAULT.copy(householdSpendPerResident = 1_000_000))
        assertEquals(unlimited.sales, rich.sales)
        assertEquals(unlimited.goods, rich.goods)
    }
}
