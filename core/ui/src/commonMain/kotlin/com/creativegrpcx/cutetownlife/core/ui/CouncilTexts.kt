package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.Holder

// The council's words (CTL-940, D-1402): the vote card in Messages, Today's line, the offices sheet's proposal rows.

/** The vote card's first line. */
const val COUNCIL_VOTE_HEAD = "Council vote."

/**
 * What a proposal is about, for the middle of a sentence: "the covered market", "stall rent 110%", "a ₱1,500 fiesta
 * budget", "Lita as Treasurer" (CTL-947; a player reads "a neighbour" until CTL-948 names them).
 */
fun Change.subject(): String = when (this) {
    is Change.Rate -> "${rate.name.lowercase().replace('_', ' ')} $percent%"
    is Change.NextProject -> "the ${project.title.lowercase()}"
    is Change.FiestaBudget -> "a ${pesos(pesos)} fiesta budget"
    is Change.Treasurer -> "${holderName(holder)} as Treasurer"
}

/** A holder's name for the council's words: a villager's name, or "a neighbour" for a player (CTL-947). */
private fun holderName(holder: Holder): String = when (holder) {
    is Holder.Villager -> Villagers.byId(holder.id)?.name ?: "a villager"
    is Holder.Player -> "a neighbour"
}

/**
 * "Chief Rosa proposes the covered market: ₱40,000 from the Fund." or "Chief Juan proposes stall rent 110% from next
 * season." ([cost]: the project's cost after inflation; unused for a rate).
 */
fun proposalLine(change: Change, chief: String, cost: Long?): String = when (change) {
    is Change.Rate -> "Chief $chief proposes ${change.subject()} from next season."
    is Change.NextProject -> "Chief $chief proposes ${change.subject()}: ${pesos(cost ?: 0)} from the Fund."
    is Change.FiestaBudget, is Change.Treasurer -> "Chief $chief proposes ${change.subject()}."
}

/** "Votes close tonight; 1 of 3 has voted." */
fun votesCloseLine(voted: Int, seats: Int): String =
    "Votes close tonight; $voted of $seats ${if (voted == 1) "has" else "have"} voted."

/** "You voted yes." / "You voted no." */
fun youVotedLine(yes: Boolean): String = "You voted ${if (yes) "yes" else "no"}."

/** Today in the village for a Councilor: "Council vote today: the covered market". */
fun councilVoteTodayLine(change: Change): String = "Council vote today: ${change.subject()}"

/** The offices sheet's tally so far: "Votes so far: 1 yes, 0 no · 2 to vote tonight". */
fun votesSoFarLine(yes: Int, no: Int, toVote: Int): String =
    "Votes so far: $yes yes, $no no" + if (toVote > 0) " · $toVote to vote tonight" else ""
