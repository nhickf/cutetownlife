package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain

// Growing pains on screen (CTL-1027, D-1504): the World setting, the Village Daily's lines, Today's clean-up line, the
// Chief's desk rows for the franchise cap and the quarry quota, the river's clean-up and the "City prices" tag. Every
// line ≤ PAINS_MAX_LINE characters.

/** The longest line these words may be (the narrowest panel). */
const val PAINS_MAX_LINE: Int = 70

/** The World setting's label (Settings → World, character creation's World row). */
const val GROWING_PAINS_LABEL: String = "Growing pains"

/** The World setting's line under the On / Off chips. */
const val GROWING_PAINS_LINE: String = "At City level: traffic, pollution and rising costs"

/** The setting's chips. */
fun growingPainsTitle(on: Boolean): String = if (on) "On" else "Off"

/** The Village Daily's news line while [pain] runs. */
fun painNewsLine(pain: GrowingPain): String = when (pain) {
    GrowingPain.COSTS -> "Rents are up with the town's prosperity."
    GrowingPain.TRAFFIC -> "Traffic: rides take longer until the town acts."
    GrowingPain.POLLUTION -> "The river is dirty: fewer fish, more colds."
}

/** The Village Daily's line the morning [pain] ended (the GROWING_PAIN notice's ended words). */
fun painEndedNewsLine(pain: GrowingPain): String = growingPainLine(pain, started = false)

/** Today in the village while the river is polluted: "Clean-up drive at the river: 3 of 5 joined". */
fun cleanUpTodayLine(joined: Int, needed: Int): String = "Clean-up drive at the river: $joined of $needed joined"

/** The river's context button. */
const val CLEAN_UP_VERB: String = "Clean up"

/** The clean-up's Disabled labels. */
const val CLEAN_UP_DONE_TODAY: String = "Done today"

/**
 * The toast after a turn: "Thank you! The river is a little cleaner. 3 of 5 joined.", or, for the turn that cleans it,
 * "Thank you! The river is clean again. 5 of 5 joined."
 */
fun cleanUpToast(joined: Int, needed: Int): String {
    val how = if (joined >= needed) "The river is clean again." else "The river is a little cleaner."
    return "Thank you! $how $joined of $needed joined."
}

/** The "· City prices" tag on a rent line while costs rise. */
const val CITY_PRICES: String = "City prices"

/** A rent line with the tag while [risen]: "Stall rent ₱115 a night · City prices". */
fun rentLine(line: String, risen: Boolean): String = if (risen) "$line · $CITY_PRICES" else line

/** The desk's rows. */
const val FRANCHISE_CAP_ROW: String = "Franchise cap"
const val QUARRY_QUOTA_ROW: String = "Quarry quota"

/** "On" / "Off" on a desk row and its page: "Off → On". */
fun onOffLine(now: Boolean, draft: Boolean): String = "${growingPainsTitle(now)} → ${growingPainsTitle(draft)}"

/** What the franchise cap does, with [cap] franchises. */
fun franchiseCapLine(cap: Int): String = "No new franchises once $cap tricycles and jeepneys hold one."

/** What the quarry quota does, with [kg] a player a day. */
fun quarryQuotaLine(kg: Int): String = "Each player mines at most $kg kg a day at the quarry."

/** The pain the franchise cap fixes, with trips taking [percent]% of their time while traffic runs. */
fun franchiseCapFixes(percent: Int): String = "Eases traffic: motor trips take ${percent - 100}% longer in it."

/** The pain the quarry quota fixes. */
const val QUARRY_QUOTA_FIXES: String = "Eases pollution: fewer fish and more colds while the river is dirty."

/** Whether the pain runs now, under the desk's lines. */
fun painNowLine(pain: GrowingPain, running: Boolean): String = when (pain) {
    GrowingPain.TRAFFIC -> if (running) "Traffic now: yes" else "Traffic now: no"
    GrowingPain.POLLUTION -> if (running) "River polluted now: yes" else "River polluted now: no"
    GrowingPain.COSTS -> if (running) "Costs rising now: yes" else "Costs rising now: no"
}

/** The desk's Disabled reason below a City or with growing pains off. */
const val PAINS_ONLY_AT_CITY: String = "Only in a City with growing pains on"

/**
 * Why the council would vote on a growing pains change, for the vote card after core:ui's proposalLine ("to ease
 * traffic"), or null for other changes.
 */
fun Change.painReason(): String? = when (this) {
    is Change.CapFranchises -> if (on) "It would ease traffic." else "Traffic would come back with more franchises."
    is Change.QuarryQuota -> if (on) "It would ease pollution." else "More mining may dirty the river again."
    else -> null
}
