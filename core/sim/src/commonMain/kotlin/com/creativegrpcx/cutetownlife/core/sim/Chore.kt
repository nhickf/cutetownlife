package com.creativegrpcx.cutetownlife.core.sim

/**
 * A chore a moved-in spouse does at 06:00 (D-1303's "A daily chore", DECISIONS 2026-12-08 CTL-905). CTL-903 names it
 * for the words; CTL-905 adds the rules (SetChore, the morning step). Mind the stall waits for M4's helpers.
 */
enum class Chore {
    /** Water every planted plot that isn't watered, with the player's watering can. */
    WATER_CROPS,

    /** Feed the herd from the player's feed stock. */
    FEED_ANIMALS,
}
