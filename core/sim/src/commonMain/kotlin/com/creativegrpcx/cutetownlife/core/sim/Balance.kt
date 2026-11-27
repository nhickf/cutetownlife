package com.creativegrpcx.cutetownlife.core.sim

/** What one activity takes from the acting player: game [minutes] on the action clock and [stamina]. */
data class Cost(val minutes: Int, val stamina: Int)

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

    // Activity costs, per plot or per trade (the doc's detailed table: 5 and 10 minutes, not the intro's 10 and 30).
    val PLANT = Cost(minutes = 5, stamina = 2)
    val WATER = Cost(minutes = 5, stamina = 2)
    val HARVEST = Cost(minutes = 5, stamina = 3)
    val WHOLESALE_TRADE = Cost(minutes = 10, stamina = 2)
    val STALL_SETUP = Cost(minutes = 15, stamina = 3)
}
