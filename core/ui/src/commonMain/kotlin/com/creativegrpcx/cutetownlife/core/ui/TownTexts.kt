package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.TownLevel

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

/** The settlement level's name (CTL-995): "Village", "Town", "City". */
fun TownLevel.title(): String = when (this) {
    TownLevel.VILLAGE -> "Village"
    TownLevel.TOWN -> "Town"
    TownLevel.CITY -> "City"
}

/**
 * What the Chief is called at [level] (CTL-995, D-1504): "Chief" in a Village, "Mayor" from Town on. A title only:
 * the seat stays the engine's Seat.CHIEF.
 */
fun chiefTitle(level: TownLevel): String = if (level >= TownLevel.TOWN) "Mayor" else "Chief"

/** The TOWN_LEVEL notice's line for [level] reached (CTL-995). */
fun townLevelLine(level: TownLevel): String = when (level) {
    TownLevel.VILLAGE -> "We're a Village."
    TownLevel.TOWN -> "We're a Town! The Chief is the Mayor now, and town jobs open."
    TownLevel.CITY -> "We're a City! Our legacy projects made it."
}

/** The TOWN_LEVEL notice (args: the [TownLevel] name). An unknown name reads as a plain line. */
internal fun townLevel(args: List<String>): String =
    TownLevel.entries.firstOrNull { it.name == args.firstOrNull() }?.let(::townLevelLine) ?: "The village grew a level."
