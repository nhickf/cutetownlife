package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.RecallResult
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.unreadNotices
import com.creativegrpcx.cutetownlife.core.ui.COUNCIL_VOTE_HEAD
import com.creativegrpcx.cutetownlife.core.ui.RECALL_HEAD
import com.creativegrpcx.cutetownlife.core.ui.councilVoteTodayLine
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.painReason
import com.creativegrpcx.cutetownlife.core.ui.proposalLine
import com.creativegrpcx.cutetownlife.core.ui.recallAskedLine
import com.creativegrpcx.cutetownlife.core.ui.recallChiefLine
import com.creativegrpcx.cutetownlife.core.ui.recallResultLine
import com.creativegrpcx.cutetownlife.core.ui.recallRuleLine
import com.creativegrpcx.cutetownlife.core.ui.recallVotedLine
import com.creativegrpcx.cutetownlife.core.ui.votesCloseLine
import com.creativegrpcx.cutetownlife.core.ui.votesSoFarLine
import com.creativegrpcx.cutetownlife.core.ui.youVotedLine

// Council votes on screen (CTL-940, D-1402): the vote card in Messages' Village Hall thread for a player Councilor,
// the badge and the phone's glow while it waits, Today's line, and the open proposal on the Offices sheet.

internal const val VOTE_NO = "No"
internal const val VOTE_YES = "Yes"

/**
 * The council vote card (CTL-940) in the Village Hall thread: the [proposalId], its [lines] ("Council vote.", the
 * proposal, "Votes close tonight; 1 of 3 has voted."), the [day] it was proposed ("Rainy 12"), and either **No** /
 * **Yes** ([canVote]) or the [voted] line ("You voted yes.").
 */
data class CouncilVoteCard(
    val proposalId: Int,
    val day: String,
    val lines: List<String>,
    val canVote: Boolean,
    val voted: String?,
)

/** The proposer's name: the player's, or the AI Chief's villager name. */
private fun GameState.proposerName(proposal: Proposal): String =
    players.firstOrNull { it.id == proposal.by }?.name ?: Roster.byId(proposal.by)?.name ?: proposal.by

/** The proposal's line ("Chief Rosa proposes the covered market: ₱40,000 from the Fund."). */
private fun GameState.proposalText(proposal: Proposal): String = listOfNotNull(
    proposalLine(
        proposal.change,
        proposerName(proposal),
        (proposal.change as? Change.NextProject)?.let { projectCost(it.project) },
        treasurerOf(proposal.change),
        townLevel,
    ),
    proposal.change.painReason(),
).joinToString(" ")

/** Whether [player] holds a council seat. */
internal fun GameState.isPlayerCouncilor(player: Player): Boolean = Holder.Player(player.id) in offices.council

/** The vote card for [player] while a proposal is open and they sit on the council, else null. */
internal fun GameState.councilVoteCard(player: Player): CouncilVoteCard? {
    val open = proposal ?: return null
    if (!player.human || !isPlayerCouncilor(player)) return null
    val mine = open.votes[player.id]
    return CouncilVoteCard(
        proposalId = open.id,
        day = GameDate(open.day).dayLabel,
        lines = listOf(
            COUNCIL_VOTE_HEAD,
            proposalText(open),
            votesCloseLine(open.votes.size, offices.council.size),
        ),
        canVote = mine == null,
        voted = mine?.let { youVotedLine(it) },
    )
}

/** Whether [player]'s vote card waits for their vote: it counts as unread (the badge, the phone's glow). */
internal fun GameState.councilVoteWaiting(player: Player): Boolean = councilVoteCard(player)?.canVote == true

/**
 * The recall card (CTL-948) in the Village Hall thread for every human while a recall is open: the [lines] ("Recall
 * vote.", "Three players asked to recall Chief Juan.", "Vote by Rainy 20; a majority of voters removes the Chief."), the
 * [day] it opened, and **Keep** / **Recall** ([canVote]) or the [voted] line ("You voted to keep."; the Chief's own line).
 */
data class RecallCard(val day: String, val lines: List<String>, val canVote: Boolean, val voted: String?)

/** The recall card for [player] while a recall is open, else null. */
internal fun GameState.recallCard(player: Player): RecallCard? {
    val open = recall ?: return null
    if (!player.human) return null
    val chief = players.firstOrNull { it.id == open.chief }?.name ?: open.chief
    val mine = open.votes[player.id]
    val isChief = offices.chief == Holder.Player(player.id)
    return RecallCard(
        day = GameDate(open.opened).dayLabel,
        lines = listOf(
            RECALL_HEAD,
            recallAskedLine(tunables.government.recallAskers, chief, townLevel),
            recallRuleLine(GameDate(open.closesOn).dayLabel, townLevel),
        ),
        canVote = mine == null && !isChief,
        voted = if (isChief) recallChiefLine(townLevel) else mine?.let { recallVotedLine(it) },
    )
}

/** Whether [player]'s recall card waits for their vote: it counts as unread (the badge, the phone's glow). */
internal fun GameState.recallVoteWaiting(player: Player): Boolean = recallCard(player)?.canVote == true

/** The Messages tile's badge: unread notices and vote cards not voted yet, null at 0. */
internal fun GameState.messagesBadge(player: Player): String? {
    val count = player.unreadNotices().size + (if (councilVoteWaiting(player)) 1 else 0) +
        if (recallVoteWaiting(player)) 1 else 0
    return count.takeIf { it > 0 }?.toString()
}

/** Today in the village for a Councilor while a proposal is open: "Council vote today: the covered market". */
internal fun GameState.councilVoteToday(player: Player): String? =
    proposal?.takeIf { isPlayerCouncilor(player) }?.let { councilVoteTodayLine(it.change, treasurerOf(it.change)) }

/**
 * The Offices sheet's open proposal for anyone (CTL-940): the proposal line, then the votes so far ("Votes so far:
 * 1 yes, 0 no · 2 to vote tonight"; the AI councilors and players who haven't voted). Empty with none open.
 */
internal fun GameState.proposalRows(): List<String> {
    val open = proposal ?: return emptyList()
    val yes = open.votes.values.count { it }
    val no = open.votes.size - yes
    return listOf(
        councilVoteTodayLine(open.change, treasurerOf(open.change)),
        proposalText(open),
        votesSoFarLine(yes, no, (offices.council.size - open.votes.size).coerceAtLeast(0)),
    )
}

/** A recall's result (CTL-948) as the morning's toast, naming the Chief and who took the seat. */
internal fun GameState.recallResultToast(result: RecallResult): String = recallResultLine(
    passed = result.passed,
    recall = result.recallVotes,
    keep = result.keepVotes,
    chief = players.firstOrNull { it.id == result.chief }?.name ?: result.chief,
    successor = result.successor?.let { treasurerName(it) },
    level = townLevel,
)
