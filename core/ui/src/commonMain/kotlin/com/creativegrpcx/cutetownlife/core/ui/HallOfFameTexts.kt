package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Plaque

// The Hall of Fame's words (CTL-949, D-1201): a plaque's title, what earns it, the morning line and the notice.
// Every line ≤ HALL_MAX_LINE characters (HallOfFameTextsTest scans them all).

/** The longest line any Hall of Fame text may be. */
const val HALL_MAX_LINE: Int = 70

/** What a plaque nobody can earn yet says. */
const val COMING_LATER: String = "Coming later"

/** The plaque's name on the wall: "Gold harvest". */
fun Plaque.title(): String = when (this) {
    Plaque.GOLD_CROPS -> "Gold harvest"
    Plaque.GOLD_FISH -> "Gold catch"
    Plaque.GOLD_DISHES -> "Gold kitchen"
    Plaque.EVERY_FISH -> "Every fish caught"
    Plaque.TERM_AS_CHIEF -> "A term as Chief"
    Plaque.FRIEND_OF_ALL -> "Friend of all"
    Plaque.COMPLETE_MUSEUM -> "Complete museum"
    Plaque.TYCOON -> "Tycoon"
    Plaque.REGIONAL_FAIR -> "Regional fair"
}

/** What earns the plaque, as the wall says it: "Every fish in your book". */
fun Plaque.earnedBy(): String = when (this) {
    Plaque.GOLD_CROPS -> "Every crop in your book at gold quality"
    Plaque.GOLD_FISH -> "Every fish in your book at gold quality"
    Plaque.GOLD_DISHES -> "Every dish in your book at gold quality"
    Plaque.EVERY_FISH -> "Every fish in your book"
    Plaque.TERM_AS_CHIEF -> "Serve a whole term as Chief"
    Plaque.FRIEND_OF_ALL -> "10 hearts with every villager"
    Plaque.COMPLETE_MUSEUM -> "A museum with every piece"
    Plaque.TYCOON -> "Net worth ₱1,000,000"
    Plaque.REGIONAL_FAIR -> "Win at the regional fair"
}

/** The plaque's phrase inside a sentence, lowercase: "every fish caught". */
private fun Plaque.phrase(): String = when (this) {
    Plaque.GOLD_CROPS -> "gold harvest"
    Plaque.GOLD_FISH -> "gold catch"
    Plaque.GOLD_DISHES -> "gold kitchen"
    Plaque.EVERY_FISH -> "every fish caught"
    Plaque.TERM_AS_CHIEF -> "a term as Chief"
    Plaque.FRIEND_OF_ALL -> "friend of all"
    Plaque.COMPLETE_MUSEUM -> "complete museum"
    Plaque.TYCOON -> "village tycoon"
    Plaque.REGIONAL_FAIR -> "regional fair"
}

/** The morning card's and the notice's line: "A plaque for you at the Hall of Fame: every fish caught." */
fun plaqueMorningLine(plaque: Plaque): String = "A plaque for you at the Hall of Fame: ${plaque.phrase()}."

/** Who earned it and when: "Mara · Rainy 9, year 1". */
fun plaqueWhoLine(name: String, date: GameDate): String = "$name · ${date.dayLabel}, year ${date.year}"

/** The PLAQUE_EARNED notice (args: the plaque's enum name). An unknown name reads as a plain plaque. */
internal fun plaqueEarned(args: List<String>): String {
    val plaque = Plaque.entries.firstOrNull { it.name == args.firstOrNull() }
    return if (plaque != null) plaqueMorningLine(plaque) else "A plaque for you at the Hall of Fame."
}
