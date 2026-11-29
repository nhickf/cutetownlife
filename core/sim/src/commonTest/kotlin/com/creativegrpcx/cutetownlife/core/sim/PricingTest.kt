package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals

class PricingTest {
    private val tomato = 80

    @Test
    fun balancedWholesaleIs55PercentOfBase() {
        assertEquals(44.0, Pricing.wholesale(tomato, demand = 100.0, supply = 100.0), 1e-9)
    }

    @Test
    fun wholesaleIsClampedBetweenHalfAndDouble() {
        assertEquals(22.0, Pricing.wholesale(tomato, demand = 1.0, supply = 1_000.0), 1e-9)
        assertEquals(88.0, Pricing.wholesale(tomato, demand = 1_000.0, supply = 1.0), 1e-9)
        assertEquals(88.0, Pricing.wholesale(tomato, demand = 10.0, supply = 0.0), 1e-9)
    }

    @Test
    fun buyingCostsMoreThanSelling() {
        assertEquals(49.28, Pricing.wholesaleBuy(tomato, 100.0, 100.0, surchargePercent = 12), 1e-9)
        assertEquals(38.72, Pricing.wholesaleSell(tomato, 100.0, 100.0, discountPercent = 12), 1e-9)
        assertEquals(46.2, Pricing.wholesaleBuy(tomato, 100.0, 100.0, surchargePercent = 5), 1e-9) // the old ±5%
    }

    @Test
    fun retailFollowsDemandAgainstStock() {
        assertEquals(80.0, Pricing.retail(tomato, demand = 50.0, competitorStock = 30.0, ownStock = 20.0), 1e-9)
        assertEquals(44.0, Pricing.retail(tomato, demand = 1.0, competitorStock = 500.0, ownStock = 500.0), 1e-9)
        assertEquals(144.0, Pricing.retail(tomato, demand = 50.0, competitorStock = 0.0, ownStock = 0.0), 1e-9)
    }
}
