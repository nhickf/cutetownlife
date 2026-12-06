package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import kotlin.test.Test
import kotlin.test.assertEquals

/** CTL-836: the vendor lists [com.creativegrpcx.cutetownlife.core.sim.Tunables.vendorGoodsPerDay] goods a day. */
class VendorGoodsTest {
    /** The most goods the vendor stocked on any one of [days] days, with [goods] a day. */
    private fun mostGoodsADay(goods: Int, days: Int = 14): Int {
        val t = Balance.DEFAULT.copy(vendorGoodsPerDay = goods)
        val brain = VendorBrain(seed = 1, start = GameState.newVendor(1, t))
        brain.play(days)
        assertEquals(emptyList(), brain.rejections)
        return brain.log.filter { it.action is Action.StockStall }
            .groupBy { it.date }
            .maxOf { (_, stocked) -> stocked.map { (it.action as Action.StockStall).itemId }.toSet().size }
    }

    @Test
    fun byDefaultTheVendorListsTwoGoodsADay() {
        assertEquals(2, Balance.DEFAULT.vendorGoodsPerDay)
        assertEquals(2, mostGoodsADay(2))
    }

    @Test
    fun withThreeItListsAThirdGoodOnceItsCashAllows() {
        assertEquals(3, mostGoodsADay(3))
    }

    @Test
    fun belowOneItStillListsOneGood() {
        assertEquals(1, mostGoodsADay(0))
    }
}
