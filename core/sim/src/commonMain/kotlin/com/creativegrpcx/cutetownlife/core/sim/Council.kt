package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A price or tax the council sets (CTL-938, D-1402). Each is kept as a percent of its default in [GameState.rates]
 * (80..120 in steps of 10): [STALL_RENT] ([Tunables.stallRent]), [PLOT_RENT] ([Tunables.plotRentPerSeason]),
 * [SALES_TAX] ([Tunables.salesTaxPercent]), [LAND_TAX] ([Tunables.landTaxPermille]) and [PERMITS] (the livestock permit,
 * its renewal and the quarry pass).
 */
@Serializable
enum class Rate {
    /** The stall's nightly rent. */
    STALL_RENT,

    /** A plot's rent for a season. */
    PLOT_RENT,

    /** The tax on stall income. */
    SALES_TAX,

    /** The land tax on a season's last night. */
    LAND_TAX,

    /** The livestock permit and its renewal, and the quarry pass. */
    PERMITS,
}

/**
 * What a [Proposal] changes (CTL-938): a rate from next season, or the next town project to start; the fiesta budget or
 * the Treasurer (CTL-947), both at once when passed.
 */
@Serializable
sealed interface Change {
    /** [rate] at [percent] of its default, from the next season's first night. */
    @Serializable
    @SerialName("rate")
    data class Rate(val rate: com.creativegrpcx.cutetownlife.core.sim.Rate, val percent: Int) : Change

    /** [project] starts next, ahead of [GovernmentTunables.projectOrder]. */
    @Serializable
    @SerialName("project")
    data class NextProject(val project: TownProject) : Change

    /** The Fund pays [pesos] toward each festival from the next one (CTL-947, [GameState.fiestaBudget]). */
    @Serializable
    @SerialName("fiesta")
    data class FiestaBudget(val pesos: Long) : Change

    /** [holder] becomes the Treasurer the night it passes (CTL-947, [Offices.treasurer]). */
    @Serializable
    @SerialName("treasurer")
    data class Treasurer(val holder: Holder) : Change

    /**
     * The franchise cap [on] or off the night it passes (CTL-1025, [GameState.franchiseCap]): with it on, traffic ends
     * and no franchise is sold past [GrowingPainsTunables.franchiseCap].
     */
    @Serializable
    @SerialName("franchiseCap")
    data class CapFranchises(val on: Boolean) : Change

    /**
     * The quarry quota [on] or off the night it passes (CTL-1026, [GameState.quarryQuota]): with it on, each player mines
     * at most [GrowingPainsTunables.quarryQuotaKg] kg a day and the new businesses no longer pollute the river.
     */
    @Serializable
    @SerialName("quarryQuota")
    data class QuarryQuota(val on: Boolean) : Change
}

/**
 * The change the council votes on (CTL-938, [GameState.proposal]): [id], the [change], who proposed it ([by]: the player
 * Chief's id, or the AI Chief's villager id), the [day] ([GameDate.day]) whose night closes it, and the player
 * councilors' [votes] so far (player id to yes).
 */
@Serializable
data class Proposal(
    val id: Int,
    val change: Change,
    val by: String,
    val day: Int,
    val votes: Map<String, Boolean> = emptyMap(),
)

/**
 * How the council voted (CTL-938, [NightSummary.councilVote]): the [change] and who proposed it, the [yes], [no] and
 * [abstained] seats, and whether it [passed] (yes at least no: a tie passes, the Chief's casting vote).
 */
@Serializable
data class CouncilResult(
    val change: Change,
    val by: String,
    val yes: Int,
    val no: Int,
    val abstained: Int,
    val passed: Boolean,
)

/** What a [Rate] brings the Village Fund in a season ([rateSeasonEstimate]): [pesos] from [payers] players. */
data class RateEstimate(val pesos: Long, val payers: Int)

/** [rate]'s percent of its default in force now (CTL-938). */
fun GameState.rateNow(rate: Rate): Int = rates[rate] ?: 100

/** [rate]'s percent in force now; the same as [rateNow]. */
fun GameState.ratePercent(rate: Rate): Int = rateNow(rate)

/** [rate]'s percent from the next season: the one the council passed, else the one in force. */
fun GameState.rateNext(rate: Rate): Int = pendingRates[rate] ?: rateNow(rate)

/** [pesos] at [rate]'s percent in force, rounded half up (the default at 100%). */
fun GameState.rated(rate: Rate, pesos: Long): Long = roundDiv(pesos * rateNow(rate), 100)

/** The sales tax on [income] at [ratePercent] percent of [Tunables.salesTaxPercent], rounded half up (CTL-938). */
fun Tunables.salesTax(income: Long, ratePercent: Int): Long = (income * salesTaxPercent * ratePercent + 5_000) / 10_000

/** A stall's rent for a night now: [Tunables.stallRent] at the rate, then rising costs (CTL-1024; not inflated). */
fun GameState.stallRentNow(): Long = risenCost(rated(Rate.STALL_RENT, tunables.stallRent))

/** One plot's rent for a season now: [Tunables.plotRentPerSeason] at the rate, then rising costs (not inflated). */
fun GameState.plotRentNow(): Long = risenCost(rated(Rate.PLOT_RENT, tunables.plotRentPerSeason))

/** The quarry pass today: [MiningTunables.passPrice] at the permits rate, then inflated. */
fun GameState.quarryPassPrice(): Long = inflated(rated(Rate.PERMITS, tunables.mining.passPrice))

/**
 * Why [player] can't propose [change] now, or null when they can (CTL-938, [Action.ProposeChange]), in order: not the
 * player Chief, at the quarry, the hall closed, a proposal open; then a rate outside the band, off the step or
 * unchanged, or a project built, running, unknown or already chosen; a fiesta budget outside 0..max, off the step or
 * unchanged (CTL-947); a Treasurer who is already, or who isn't eligible ([treasurerEligible]).
 */
fun GameState.proposeRefusal(player: Player, change: Change): Rejection? {
    val g = tunables.government
    return when {
        offices.chief != Holder.Player(player.id) -> Rejection.NotChief

        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)

        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)

        proposal != null -> Rejection.ProposalOpen

        change is Change.Rate && (
            change.percent !in g.rateMinPercent..g.rateMaxPercent ||
                (change.percent - 100) % g.rateStepPercent != 0 ||
                change.percent == rateNext(change.rate)
            ) ->
            Rejection.OutOfRange(change.rate, change.percent, g.rateMinPercent, g.rateMaxPercent, g.rateStepPercent)

        change is Change.NextProject && (
            change.project in projects ||
                change.project == townProject?.project ||
                change.project !in g.projects ||
                !projectOpen(change.project) ||
                change.project == chosenProject
            ) -> Rejection.NotAProject(change.project)

        change is Change.FiestaBudget && (
            change.pesos !in 0..g.fiestaBudgetMaxPesos ||
                change.pesos % g.fiestaBudgetStepPesos != 0L ||
                change.pesos == fiestaBudget
            ) -> Rejection.BudgetOutOfRange(change.pesos, g.fiestaBudgetMaxPesos, g.fiestaBudgetStepPesos)

        change is Change.Treasurer && change.holder == offices.treasurer -> Rejection.SameTreasurer(change.holder)

        change is Change.Treasurer && !treasurerEligible(change.holder) ->
            Rejection.NotEligible(change.holder, g.treasurerMinReputation)

        change is Change.CapFranchises && !painsActive() -> Rejection.NoGrowingPains

        change is Change.CapFranchises && change.on == franchiseCap -> Rejection.CapUnchanged(change.on)

        change is Change.QuarryQuota && !painsActive() -> Rejection.NoGrowingPains

        change is Change.QuarryQuota && change.on == quarryQuota -> Rejection.QuotaUnchanged(change.on)

        else -> null
    }
}

/**
 * True when [holder] may be named Treasurer (CTL-947): a present villager, or a player in the village with at least
 * [GovernmentTunables.treasurerMinReputation] reputation.
 */
fun GameState.treasurerEligible(holder: Holder): Boolean = when (holder) {
    is Holder.Villager -> Villagers.ALL.any { it.id == holder.id && it.present }

    is Holder.Player -> players.any {
        it.id == holder.id && it.reputation >= tunables.government.treasurerMinReputation
    }
}

/** Why [player] can't vote [proposalId] now, or null when they can (CTL-938, [Action.CouncilVote]). */
fun GameState.councilVoteRefusal(player: Player, proposalId: Int): Rejection? = when {
    !player.human -> Rejection.HumansOnly
    Holder.Player(player.id) !in offices.council -> Rejection.NotCouncilor
    proposal?.id != proposalId -> Rejection.NoSuchProposal(proposalId)
    player.id in proposal.votes -> Rejection.AlreadyVoted
    else -> null
}

/** [Action.ProposeChange]: [actor], the Chief, puts [change] to the council, which votes tonight. No clock or stamina. */
internal fun GameState.proposeChange(actor: String, change: Change): Outcome {
    proposeRefusal(player(actor), change)?.let { return reject(it) }
    val open = Proposal(nextProposalId, change, by = actor, day = date.day)
    return Outcome(copy(proposal = open, nextProposalId = nextProposalId + 1))
}

/** [Action.CouncilVote]: [actor], a councilor, records their vote on the open proposal. No clock or stamina. */
internal fun GameState.councilVote(actor: String, proposalId: Int, yes: Boolean): Outcome {
    councilVoteRefusal(player(actor), proposalId)?.let { return reject(it) }
    val open = proposal!!
    return Outcome(copy(proposal = open.copy(votes = open.votes + (actor to yes))))
}

/**
 * The night's council (CTL-938, [NightStep.COUNCIL]): a proposal whose day is tonight (or past) closes. Each council seat
 * in order votes: a player's recorded vote or an abstention (no vote, or no longer in the village); an AI councilor by
 * the village's mood: a project yes while [GameState.prosperity] is at least [GovernmentTunables.aiYesProsperity], a
 * raise yes while the Village Fund holds less than [GovernmentTunables.aiRaiseBelowFund], a cut yes while it holds at
 * least that; a fiesta budget raise yes while the fund holds at least [GovernmentTunables.aiRaiseBelowFund], a cut yes
 * while it holds less (CTL-947); a Treasurer always yes (the Chief's pick); the franchise cap yes while [traffic] runs,
 * lifting it yes while traffic wouldn't come back ([trafficWithoutCap] false) (CTL-1025); the quarry quota yes while
 * [polluted], lifting it yes while pollution wouldn't come back without it (CTL-1026). Yes at least no passes. A passed rate
 * becomes [GameState.pendingRates] and the proposing player's reputation moves [GovernmentTunables.rateReputationPerStep] a step (down for a raise, up for a cut, never below 0); a
 * passed project becomes [GameState.chosenProject], a rejected one is added to [GameState.skippedOnce]; a passed fiesta
 * budget becomes [GameState.fiestaBudget] and a passed Treasurer takes [Offices.treasurer] at once (CTL-947); a passed
 * cap sets [GameState.franchiseCap] and a passed quota [GameState.quarryQuota] at once, so tonight's growing pains see
 * them (CTL-1025, CTL-1026). Null
 * result when nothing closes.
 */
internal fun GameState.councilVoteClosed(): Pair<GameState, CouncilResult?> {
    val open = proposal ?: return this to null
    if (open.day > date.day) return this to null
    val g = tunables.government
    val change = open.change
    var yes = 0
    var no = 0
    var abstained = 0
    offices.council.forEach { seat ->
        val vote: Boolean? = when (seat) {
            is Holder.Player -> if (players.any { it.id == seat.id }) open.votes[seat.id] else null

            is Holder.Villager -> when (change) {
                is Change.NextProject -> prosperity >= g.aiYesProsperity

                is Change.Rate -> if (change.percent > rateNext(change.rate)) {
                    villageFund < g.aiRaiseBelowFund
                } else {
                    villageFund >= g.aiRaiseBelowFund
                }

                is Change.FiestaBudget -> if (change.pesos > fiestaBudget) {
                    villageFund >= g.aiRaiseBelowFund
                } else {
                    villageFund < g.aiRaiseBelowFund
                }

                is Change.Treasurer -> true

                // CTL-1025: the cap yes while traffic runs; lifting it yes once it isn't needed.
                is Change.CapFranchises -> if (change.on) traffic() else !trafficWithoutCap()

                // CTL-1026: the quota yes while polluted; lifting it yes once pollution wouldn't come back without it.
                is Change.QuarryQuota -> if (change.on) polluted() else !copy(quarryQuota = false).polluted()
            }
        }
        when (vote) {
            true -> yes++
            false -> no++
            null -> abstained++
        }
    }
    val passed = yes >= no
    val result = CouncilResult(change, open.by, yes, no, abstained, passed)
    var state = copy(proposal = null)
    when (change) {
        is Change.Rate -> if (passed) {
            val before = rateNext(change.rate)
            val steps = kotlin.math.abs(change.percent - before) / g.rateStepPercent
            val delta = (if (change.percent > before) -1 else 1) * steps * g.rateReputationPerStep
            state = state.copy(pendingRates = pendingRates + (change.rate to change.percent))
            if (players.any { it.id == open.by }) {
                state = state.updatePlayer(open.by) { it.copy(reputation = (it.reputation + delta).coerceAtLeast(0)) }
            }
        }

        is Change.NextProject -> state = if (passed) {
            state.copy(chosenProject = change.project)
        } else {
            state.copy(skippedOnce = skippedOnce + change.project)
        }

        is Change.FiestaBudget -> if (passed) state = state.copy(fiestaBudget = change.pesos)

        is Change.Treasurer -> if (passed) state = state.copy(offices = state.offices.copy(treasurer = change.holder))

        is Change.CapFranchises -> if (passed) state = state.copy(franchiseCap = change.on)

        is Change.QuarryQuota -> if (passed) state = state.copy(quarryQuota = change.on)
    }
    return state to result
}

/**
 * The rates that start on a season's first night (CTL-938): [GameState.pendingRates] join [GameState.rates] and the
 * pending ones clear. Returns the state and the rates that became current.
 */
internal fun GameState.pendingRatesApplied(): Pair<GameState, Map<Rate, Int>> {
    if (date.dayOfSeason != 1 || pendingRates.isEmpty()) return this to emptyMap()
    return copy(rates = rates + pendingRates, pendingRates = emptyMap()) to pendingRates
}

/**
 * The town project to start next (CTL-938): the council's [GameState.chosenProject] while it is unbuilt, else the first
 * unbuilt, not running project of [GovernmentTunables.projectOrder] that isn't in [GameState.skippedOnce] (when every
 * unbuilt one is skipped, the first of them). Null when none is left.
 */
internal fun GameState.nextToStart(): TownProject? {
    val g = tunables.government
    chosenProject?.takeIf { it !in projects && it in g.projects && it != townProject?.project }?.let { return it }
    val open = g.projectOrder.filter {
        it !in projects && it in g.projects && it != townProject?.project && projectOpen(it)
    }
    return open.firstOrNull { it !in skippedOnce } ?: open.firstOrNull()
}

/**
 * What [rate] brings the Village Fund in a season at tonight's payers, at [percent] of its default (CTL-938): stalls held
 * x the rent x 28 nights; plots leased x the plot rent; sales tax, land tax and permits scale what the players paid last
 * season (the land tax from their property now) from the percent in force to [percent].
 */
fun GameState.rateSeasonEstimate(rate: Rate, percent: Int = rateNext(rate)): RateEstimate {
    val now = rateNow(rate)
    fun scaled(pesos: Long): Long = roundDiv(pesos * percent, now.toLong())
    fun ratedAt(pesos: Long): Long = risenCost(roundDiv(pesos * percent, 100))
    return when (rate) {
        Rate.STALL_RENT -> {
            val payers = players.count { it.stall != null }
            RateEstimate(payers * ratedAt(tunables.stallRent) * GameDate.DAYS_PER_SEASON, payers)
        }

        Rate.PLOT_RENT -> RateEstimate(
            players.sumOf { it.plots.size * ratedAt(tunables.plotRentPerSeason) },
            players.count { it.plots.isNotEmpty() },
        )

        Rate.SALES_TAX -> lastSeason(MoneyFlow.SALES_TAX, ::scaled)

        Rate.PERMITS -> lastSeason(MoneyFlow.PERMITS, ::scaled)

        Rate.LAND_TAX -> {
            val taxes = players.map { landTax(it) }.filter { it > 0 }
            RateEstimate(taxes.sumOf { scaled(it) }, taxes.size)
        }
    }
}

/** What the players paid last season of [flow] (a magnitude), each scaled by [scale], and how many paid any. */
private fun GameState.lastSeason(flow: MoneyFlow, scale: (Long) -> Long): RateEstimate {
    val paid = players.map { kotlin.math.abs(it.lastSeasonFlows[flow] ?: 0L) }.filter { it > 0 }
    return RateEstimate(paid.sumOf(scale), paid.size)
}
