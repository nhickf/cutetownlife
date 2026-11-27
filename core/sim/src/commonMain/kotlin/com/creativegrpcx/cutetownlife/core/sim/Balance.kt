package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds

/** What one activity takes from the acting player: game [minutes] on the action clock and [stamina]. */
data class Cost(val minutes: Int, val stamina: Int)

/** One wave of stall buyers: [sharePercent] of a day's village demand shops between [start] and [end]. */
data class BuyerWave(val start: Clock, val end: Clock, val sharePercent: Int)

/**
 * Every tunable number of the engine in one place, so balancing changes one file. Values come from the design
 * doc's detailed tables; the bots in tools/sim-bots check them against the Balancing targets.
 */
object Balance {
    /** Stamina runs 0..[MAX_STAMINA]; a normal night's sleep refills it. */
    const val MAX_STAMINA = 100

    /** Going to bed between midnight and 02:00 wakes the player with this much stamina instead of the maximum. */
    const val LATE_SLEEP_STAMINA = 90

    /** After passing out, resting is free and wakes with this much stamina. */
    const val REST_STAMINA = 70

    /** After passing out, the healer charges this percent of cash (rounded half up), at most [HEALER_MAX_FEE]. */
    const val HEALER_FEE_PERCENT = 5

    /** The most the healer ever charges. */
    const val HEALER_MAX_FEE = 500L

    /** A new farmer's cash. */
    const val FARMER_STARTING_CASH = 2_500L

    /** A new farmer's leased plots. Other roles start with none. */
    const val FARMER_STARTING_PLOTS = 4

    /** Off-season (the season isn't the crop's best): days needed in percent, rounded up. */
    const val OFF_SEASON_GROW_PERCENT = 150

    /** Off-season yield in percent, rounded half up to whole units. */
    const val OFF_SEASON_YIELD_PERCENT = 70

    /** The farmer's core perk: days needed in percent, rounded down, at least 1. Applied after the season. */
    const val FARMER_GROW_PERCENT = 90

    /** What the village eats per day, in units, for each good the wholesale market trades. */
    val VILLAGE_DEMAND: Map<String, Long> = mapOf(
        ItemIds.RICE to 120,
        ItemIds.TOMATO to 100,
        ItemIds.EGGPLANT to 80,
        ItemIds.CABBAGE to 90,
        ItemIds.CORN to 70,
    )

    /** The wholesale market's normal stock R, in percent of a day's village demand (1.2 days). */
    const val NORMAL_STOCK_PERCENT = 120

    /** Each night the wholesale stock moves this percent of the way back to R (rounded half up). */
    const val STOCK_DRIFT_PERCENT = 30

    /** The wholesale market takes its last trade before this time (it opens before anyone wakes). */
    val WHOLESALE_CLOSES: Clock = Clock.at(10, 0)

    /** From this time until closing, buying at the wholesale market costs [LATE_BUY_SURCHARGE_PERCENT] more. */
    val WHOLESALE_LATE_FROM: Clock = Clock.at(8, 0)

    /** The late-hours surcharge on wholesale buys, in percent. */
    const val LATE_BUY_SURCHARGE_PERCENT = 10

    /** A new vendor's cash; the vendor also starts with a stall lease. */
    const val VENDOR_STARTING_CASH = 6_000L

    /** The vendor's core perk: regulars at the start of the game. */
    const val VENDOR_STARTING_REGULARS = 10

    /** The vendor's core perk: this many percent more buyers, applied to the vendor's weight in every wave. */
    const val VENDOR_BUYER_BONUS_PERCENT = 5

    /**
     * What NPC vendors bring (C), in percent of demand, at the Fair tier. They restock at the start of every buyer
     * wave with this share of that wave's demand, so over a day they bring this share of the village demand.
     */
    const val NPC_VENDOR_SHARE_PERCENT = 70

    /** The day's stall buyers, in order. Shares add up to 100% of village demand. */
    val BUYER_WAVES: List<BuyerWave> = listOf(
        BuyerWave(Clock.at(6, 0), Clock.at(10, 0), sharePercent = 50),
        BuyerWave(Clock.at(10, 0), Clock.at(15, 0), sharePercent = 20),
        BuyerWave(Clock.at(15, 0), Clock.at(19, 0), sharePercent = 30),
    )

    /** The Cheap tier's price, in percent of the day's retail reference price. */
    const val CHEAP_PRICE_PERCENT = 88

    /** The Premium tier's price, in percent of the day's retail reference price. */
    const val PREMIUM_PRICE_PERCENT = 115

    /** A seller's buyer weight falls with price as `priceMultiplier^-PRICE_WEIGHT_EXPONENT` (the prototype's 4). */
    const val PRICE_WEIGHT_EXPONENT = 4

    /** A seller's buyer weight grows as `1 + regulars / REGULARS_WEIGHT_DIVISOR` (the prototype's 60). */
    const val REGULARS_WEIGHT_DIVISOR = 60

    /** A player never has more regulars than this. */
    const val MAX_REGULARS = 60

    /** Sales tax on stall income, in percent (rounded half up). */
    const val SALES_TAX_PERCENT = 2

    /** Stall rent, charged every night to each player with a stall lease. Unpaid rent becomes debt. */
    const val STALL_RENT = 100L

    /** After this many nights of unpaid rent the stall is suspended until the debt is paid. */
    const val SUSPEND_AFTER_UNPAID_DAYS = 3

    /** An ice box keeps goods this many days longer before they spoil. */
    const val ICE_BOX_EXTRA_DAYS = 2

    /** The chance of rain tomorrow, in percent, by the season of the day the weather is rolled for. */
    val RAIN_CHANCE_PERCENT: Map<Season, Int> = mapOf(
        Season.DRY to 10,
        Season.RAINY to 60,
        Season.TYPHOON to 70,
        Season.COOL to 30,
    )

    // Activity costs, per plot or per trade (the doc's detailed table: 5 and 10 minutes, not the intro's 10 and 30).
    val PLANT = Cost(minutes = 5, stamina = 2)
    val WATER = Cost(minutes = 5, stamina = 2)
    val HARVEST = Cost(minutes = 5, stamina = 3)
    val WHOLESALE_TRADE = Cost(minutes = 10, stamina = 2)
    val STALL_SETUP = Cost(minutes = 15, stamina = 3)
}
