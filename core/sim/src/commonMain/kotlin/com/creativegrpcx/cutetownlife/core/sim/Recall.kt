package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * A recall vote on the player Chief (CTL-947, D-1402; [GameState.recall]): opened on [opened] ([GameDate.day]) once
 * [GovernmentTunables.recallAskers] players asked, it closes the night of [closesOn] ([opened] +
 * [GovernmentTunables.recallDays]). [votes] are each voter's choice (player id to keep).
 */
@Serializable
data class Recall(
    val chief: String,
    val opened: Int,
    val closesOn: Int,
    val votes: Map<String, Boolean> = emptyMap(),
) {
    /** Votes to keep the Chief. */
    val keepVotes: Int get() = votes.values.count { it }

    /** Votes to recall the Chief. */
    val recallVotes: Int get() = votes.values.count { !it }
}

/**
 * How a recall ended (CTL-947, [NightSummary.recall]): the [chief] recalled or kept, the [recallVotes] and [keepVotes],
 * and who took the seat ([successor], null when the Chief was kept).
 */
@Serializable
data class RecallResult(
    val chief: String,
    val recallVotes: Int,
    val keepVotes: Int,
    val passed: Boolean,
    val successor: Holder? = null,
)

/** What the Fund paid toward a festival (CTL-947, [GameState.fiestaSpent]): the festival's [day] and the [pesos]. */
@Serializable
data class FiestaSpend(val day: Int, val pesos: Long)

/**
 * Why [player] can't ask for a recall now, or null when they can (CTL-947, [Action.AskRecall]), in order: not a human,
 * the Chief a villager, the player the Chief, at the quarry, the hall closed, a recall open, asked already.
 */
fun GameState.askRecallRefusal(player: Player): Rejection? {
    val g = tunables.government
    return when {
        !player.human -> Rejection.HumansOnly
        offices.chief !is Holder.Player -> Rejection.NoPlayerChief
        offices.chief == Holder.Player(player.id) -> Rejection.IsChief
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        recall != null -> Rejection.RecallOpen
        player.id in recallAskers -> Rejection.AlreadyAsked
        else -> null
    }
}

/** Why [player] can't vote on the recall now, or null when they can (CTL-947, [Action.RecallVote]). Anywhere, any hour. */
fun GameState.recallVoteRefusal(player: Player): Rejection? = when {
    !player.human -> Rejection.HumansOnly
    recall == null -> Rejection.NoRecall
    offices.chief == Holder.Player(player.id) -> Rejection.IsChief
    player.id in recall.votes -> Rejection.AlreadyVoted
    else -> null
}

/**
 * [Action.AskRecall]: [actor] asks for a recall of the player Chief. The [GovernmentTunables.recallAskers]-th distinct
 * asker opens it ([Recall], closing [GovernmentTunables.recallDays] nights on) and the askers clear; the night writes
 * [NoticeKind.RECALL_OPEN] to every human. No clock or stamina.
 */
internal fun GameState.askRecall(actor: String): Outcome {
    askRecallRefusal(player(actor))?.let { return reject(it) }
    val g = tunables.government
    val askers = recallAskers + actor
    if (askers.size < g.recallAskers) return Outcome(copy(recallAskers = askers))
    val open = Recall(chief = offices.chief.id, opened = date.day, closesOn = date.day + g.recallDays)
    return Outcome(copy(recall = open, recallAskers = emptyList()))
}

/** [Action.RecallVote]: [actor]'s vote, [keep] the Chief or recall them. No clock or stamina. */
internal fun GameState.recallVote(actor: String, keep: Boolean): Outcome {
    recallVoteRefusal(player(actor))?.let { return reject(it) }
    val open = recall!!
    return Outcome(copy(recall = open.copy(votes = open.votes + (actor to keep))))
}

/**
 * Who takes the Chief's seat when a recall passes (CTL-947): of the councilors still on the council, the one with the
 * most votes at the last election ([GameState.lastElection]); with none recorded (or none of them still seated), the
 * starting Chief ([GovernmentTunables.startingChief]).
 */
fun GameState.recallSuccessor(): Holder {
    val seated = lastElection?.council?.tally
        ?.map { it.holder }
        ?.firstOrNull { it in offices.council && it != offices.chief }
    return seated ?: Holder.Villager(tunables.government.startingChief)
}

/**
 * The recall's night (CTL-947, in [NightStep.COUNCIL]): a recall whose [Recall.closesOn] is tonight (or past) closes. It
 * passes when recall votes outnumber keep votes; the seat goes to [recallSuccessor] until the term ends (the councilor's
 * seat goes to the last election's next councilor not seated, else a starting councilor not seated), each player's [Player.office] follows and the askers
 * clear. Null result when nothing closes.
 */
internal fun GameState.recallClosed(): Pair<GameState, RecallResult?> {
    val open = recall ?: return this to null
    if (open.closesOn > date.day) return this to null
    val passed = open.recallVotes > open.keepVotes
    if (!passed) {
        return copy(recall = null, recallAskers = emptyList()) to
            RecallResult(open.chief, open.recallVotes, open.keepVotes, passed = false)
    }
    val g = tunables.government
    val successor = recallSuccessor()
    val left = offices.council.filter { it != successor }
    val runnersUp = lastElection?.council?.tally.orEmpty().map { it.holder }
        .filter { it !is Holder.Player || players.any { p -> p.id == it.id } }
    val spares = (runnersUp + g.startingCouncil.map { Holder.Villager(it) })
        .filter { it != successor && it != offices.chief && it !in left }
        .distinct()
    val council = left + spares.take(offices.council.size - left.size)
    val next = offices.copy(chief = successor, council = council)
    return copy(
        offices = next,
        recall = null,
        recallAskers = emptyList(),
        players = players.map { player ->
            val seat = next.seatOf(Holder.Player(player.id))
            player.copy(office = seat?.let { Office(it, next.termEnds) })
        },
    ) to RecallResult(open.chief, open.recallVotes, open.keepVotes, passed = true, successor = successor)
}

/**
 * The fiesta budget paid the night before a festival (CTL-947, in [NightStep.WEATHER_QUEUE], with the
 * FESTIVAL_TOMORROW notice): [GameState.fiestaBudget], at most what the Village Fund holds above
 * [GovernmentTunables.fundReservePesos], out on [FundLine.FIESTA] by the Treasurer ([MoneyFlow.FIESTA]), kept as
 * [GameState.fiestaSpent] for [festivalDay]. Nothing at a budget of 0.
 */
internal fun GameState.fiestaPaid(festivalDay: Int): GameState {
    val above = (villageFund - tunables.government.fundReservePesos).coerceAtLeast(0)
    val paid = minOf(fiestaBudget, above)
    if (paid <= 0L) return this
    return fundMoved(FundLine.FIESTA, paid, offices.treasurer.id).copy(fiestaSpent = FiestaSpend(festivalDay, paid))
}

/**
 * Today's fiesta budget's share of the demand (CTL-947), in percent, or null: 100 +
 * [GovernmentTunables.fiestaDemandPercentPer500] per [GovernmentTunables.fiestaBudgetStepPesos] the Fund paid toward
 * today's festival, rounded down.
 */
fun GameState.fiestaDemandPercent(): Int? {
    val spent = fiestaSpent?.takeIf { it.day == date.day } ?: return null
    val g = tunables.government
    val points = (spent.pesos / g.fiestaBudgetStepPesos).toInt() * g.fiestaDemandPercentPer500
    return (100 + points).takeIf { points > 0 }
}
