package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.TownLevel

// The council's words (CTL-940, D-1402): the vote card in Messages, Today's line, the offices sheet's proposal rows.

/** The vote card's first line. */
const val COUNCIL_VOTE_HEAD = "Council vote."

/**
 * What a proposal is about, for the middle of a sentence: "the covered market", "stall rent 110%", "a ₱1,500 fiesta
 * budget", "Lita as Treasurer" (CTL-947). [treasurer] names a player Treasurer (CTL-948: "Mara as Treasurer"); without
 * it a player reads "a neighbour" (a notice carries no players' names).
 */
fun Change.subject(treasurer: String? = null): String = when (this) {
    is Change.Rate -> "${rate.name.lowercase().replace('_', ' ')} $percent%"
    is Change.NextProject -> "the ${project.title.lowercase()}"
    is Change.FiestaBudget -> "a ${pesos(pesos)} fiesta budget"
    is Change.Treasurer -> "${treasurer ?: holderName(holder)} as Treasurer"
    is Change.CapFranchises -> if (on) "a franchise cap" else "lifting the franchise cap"
    is Change.QuarryQuota -> if (on) "a quarry quota" else "lifting the quarry quota"
}

/** A holder's name for the council's words: a villager's name, or "a neighbour" for a player (CTL-947). */
internal fun holderName(holder: Holder): String = when (holder) {
    is Holder.Villager -> Villagers.byId(holder.id)?.name ?: "a villager"
    is Holder.Player -> "a neighbour"
}

/** The council's result: "The council approved stall rent 110% (2–1)." or "... turned down ... (1–2)." */
fun councilResultLine(subject: String, passed: Boolean, yes: Int, no: Int): String =
    "The council ${if (passed) "approved" else "turned down"} $subject ($yes–$no)."

/**
 * "Chief Rosa proposes the covered market: ₱40,000 from the Fund." or "Chief Juan proposes stall rent 110% from next
 * season." ([cost]: the project's cost after inflation; unused for a rate).
 */
fun proposalLine(
    change: Change,
    chief: String,
    cost: Long?,
    treasurer: String? = null,
    level: TownLevel = TownLevel.VILLAGE,
): String = when (change) {
    is Change.Rate -> "${chiefTitle(level)} $chief proposes ${change.subject()} from next season."

    is Change.NextProject -> "${chiefTitle(
        level,
    )} $chief proposes ${change.subject()}: ${pesos(cost ?: 0)} from the Fund."

    is Change.FiestaBudget, is Change.Treasurer, is Change.CapFranchises, is Change.QuarryQuota ->
        "${chiefTitle(level)} $chief proposes ${change.subject(treasurer)}."
}

/** "Votes close tonight; 1 of 3 has voted." */
fun votesCloseLine(voted: Int, seats: Int): String =
    "Votes close tonight; $voted of $seats ${if (voted == 1) "has" else "have"} voted."

/** "You voted yes." / "You voted no." */
fun youVotedLine(yes: Boolean): String = "You voted ${if (yes) "yes" else "no"}."

/** Today in the village for a Councilor: "Council vote today: the covered market". */
fun councilVoteTodayLine(change: Change, treasurer: String? = null): String =
    "Council vote today: ${change.subject(treasurer)}"

/** The offices sheet's tally so far: "Votes so far: 1 yes, 0 no · 2 to vote tonight". */
fun votesSoFarLine(yes: Int, no: Int, toVote: Int): String =
    "Votes so far: $yes yes, $no no" + if (toVote > 0) " · $toVote to vote tonight" else ""

// The fiesta budget, the Treasurer and recall (CTL-948, D-1402).

/** The desk's fiesta budget: "₱0 → ₱1,500 a festival". */
fun fiestaBudgetLine(now: Long, draft: Long): String = "${pesos(now)} → ${pesos(draft)} a festival"

/** "Next festival: Rainy Day Bazaar, Rainy 14", or that none comes (economy events off). */
fun nextFestivalLine(name: String?, day: String?): String =
    if (name == null || day == null) "No festival coming" else "Next festival: $name, $day"

/** "+3% buyers that day", or "No extra buyers" at ₱0. */
fun fiestaBuyersLine(percent: Int): String = if (percent > 0) "+$percent% buyers that day" else "No extra buyers"

/** The fiesta budget's notes on the desk. */
fun fiestaNotes(reserve: Long): List<String> = listOf(
    "Paid the night before, from the Fund above ${pesos(reserve)}.",
    "Contest prizes stay the same.",
)

/** The Treasurer's note on the desk. */
fun treasurerNote(minReputation: Int, salary: Long): String =
    "Villagers, or players with reputation $minReputation. A player earns ${pesos(salary)} a week."

/** "Treasurer: Carmen" (the Offices sheet). */
fun treasurerLine(name: String): String = "Treasurer: $name"

/** A small count as a word for the recall's words ("Three players"), digits past ten. */
internal fun countWord(n: Int): String = listOf(
    "No", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
).getOrElse(n) { "$n" }

/** The recall card's first line. */
const val RECALL_HEAD = "Recall vote."

/** "Three players asked to recall Chief Juan." */
fun recallAskedLine(askers: Int, chief: String, level: TownLevel = TownLevel.VILLAGE): String =
    "${countWord(askers)} ${if (askers == 1) "player" else "players"} asked to recall ${chiefTitle(level)} $chief."

/** "Vote by Rainy 20; a majority of voters removes the Chief." */
fun recallRuleLine(closes: String, level: TownLevel = TownLevel.VILLAGE): String =
    "Vote by $closes; a majority of voters removes the ${chiefTitle(level)}."

/** The recall card's buttons. */
const val RECALL_KEEP = "Keep"
const val RECALL_RECALL = "Recall"

/** "You voted to keep." / "You voted to recall." */
fun recallVotedLine(keep: Boolean): String = "You voted to ${if (keep) "keep" else "recall"}."

/** The Chief's own card: they don't vote on their recall. */
const val RECALL_CHIEF_LINE = "The Chief doesn't vote on a recall."

/** [RECALL_CHIEF_LINE] for the seat at [level]. */
fun recallChiefLine(level: TownLevel): String = "The ${chiefTitle(level)} doesn't vote on a recall."

/** The Offices sheet's recall button. */
const val ASK_RECALL = "Ask for a recall"

/** "2 of 3 have asked" (the Offices sheet). */
fun recallAskersLine(asked: Int, needed: Int): String = "$asked of $needed ${if (asked == 1) "has" else "have"} asked"

/** The Offices sheet while a recall is open: "Recall vote open · closes Rainy 20". */
fun recallOpenLine(closes: String): String = "Recall vote open · closes $closes"

/** The toast after asking. */
fun recallAskedToast(asked: Int, needed: Int): String =
    if (asked >= needed) "The recall vote is open." else "You asked for a recall (${recallAskersLine(asked, needed)})."

/** The recall's result as the morning's toast: "Recalled: Chief Juan (3–1). Chief now: Ben." / "Chief Juan stays (1–2)." */
fun recallResultLine(
    passed: Boolean,
    recall: Int,
    keep: Int,
    chief: String,
    successor: String?,
    level: TownLevel = TownLevel.VILLAGE,
): String {
    val title = chiefTitle(level)
    return if (passed) {
        "Recalled: $title $chief ($recall–$keep). $title now: ${successor ?: "a neighbour"}."
    } else {
        "$title $chief stays ($recall–$keep)."
    }
}
