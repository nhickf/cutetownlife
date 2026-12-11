package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Rank

// The growing town's words (sprint 25, from CTL-994: ranks by net worth). Every line ≤ TOWN_MAX_LINE characters
// (TownTextsTest scans them all).

/** The longest line any town text may be. */
const val TOWN_MAX_LINE: Int = 70

/** The rank's name, as People shows it: "Known at the Market". */
fun Rank.title(): String = when (this) {
    Rank.NEWCOMER -> "Newcomer"
    Rank.KNOWN_AT_MARKET -> "Known at the Market"
    Rank.ENTREPRENEUR -> "Entrepreneur"
    Rank.VILLAGE_TYCOON -> "Village Tycoon"
}

/**
 * The morning card's and the RANK_UP notice's line for a rank reached at [pesos] net worth: "You're Known at the
 * Market now: net worth ₱50,000."; Village Tycoon's names its plaque: "Net worth ₱1,000,000. A plaque goes up in the
 * Hall of Fame."
 */
fun rankUpLine(rank: Rank, pesos: Long): String = when (rank) {
    Rank.VILLAGE_TYCOON -> "Net worth ${pesos(pesos)}. A plaque goes up in the Hall of Fame."
    Rank.ENTREPRENEUR -> "You're an Entrepreneur now: net worth ${pesos(pesos)}."
    else -> "You're ${rank.title()} now: net worth ${pesos(pesos)}."
}

/** The RANK_UP notice (args: the [Rank] name, the net worth it needs). An unknown name reads as a plain line. */
internal fun rankUp(args: List<String>): String {
    val rank = Rank.entries.firstOrNull { it.name == args.firstOrNull() }
    val pesos = args.getOrNull(1)?.toLongOrNull() ?: 0L
    return if (rank != null) rankUpLine(rank, pesos) else "Your net worth earned you a new rank."
}
