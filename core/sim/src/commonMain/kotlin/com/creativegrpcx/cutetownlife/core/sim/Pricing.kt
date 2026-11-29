package com.creativegrpcx.cutetownlife.core.sim

import kotlin.math.pow
import kotlin.math.sqrt

/** The economy's price formulas (design doc, Economy). All prices are in pesos. */
object Pricing {
    private const val WHOLESALE_SHARE = 0.55
    private const val RETAIL_ELASTICITY = 0.45

    /**
     * The wholesale market's middle price: `0.55 * base * clamp(sqrt(demand / supply), 0.5, 2)`.
     * With no supply at all the price sits at its ceiling.
     */
    fun wholesale(basePrice: Int, demand: Double, supply: Double): Double {
        val pressure = if (supply <= 0.0) 2.0 else sqrt(demand / supply).coerceIn(0.5, 2.0)
        return WHOLESALE_SHARE * basePrice * pressure
    }

    /** What a player pays when buying at the wholesale market: the middle price plus [surchargePercent]. */
    fun wholesaleBuy(basePrice: Int, demand: Double, supply: Double, surchargePercent: Int): Double =
        wholesale(basePrice, demand, supply) * (100 + surchargePercent) / 100

    /** What a player gets when selling to the wholesale market: the middle price less [discountPercent]. */
    fun wholesaleSell(basePrice: Int, demand: Double, supply: Double, discountPercent: Int): Double =
        wholesale(basePrice, demand, supply) * (100 - discountPercent) / 100

    /**
     * A stall's fair price for the day: `base * clamp((demand / (competitorStock + ownStock))^0.45, 0.55, 1.8)`.
     * With nothing on sale anywhere the price sits at its ceiling.
     */
    fun retail(basePrice: Int, demand: Double, competitorStock: Double, ownStock: Double): Double {
        val stock = competitorStock + ownStock
        val pressure = if (stock <= 0.0) 1.8 else (demand / stock).pow(RETAIL_ELASTICITY).coerceIn(0.55, 1.8)
        return basePrice * pressure
    }
}
