package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.model.Weekday
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A seat in the village government (CTL-936, D-1401): the Chief or one of [GovernmentTunables.councilSeats] councilors. */
@Serializable
enum class Seat {
    CHIEF,
    COUNCILOR,
}

/** Who holds a seat or stands on the ballot (CTL-936): a villager (an AI incumbent) or a player. */
@Serializable
sealed interface Holder {
    /** The holder's id: a villager id or a player id. */
    val id: String

    /** A villager in office ([com.creativegrpcx.cutetownlife.core.model.Villager.id]): Rosa, Ben, Iris, Dante. */
    @Serializable
    @SerialName("villager")
    data class Villager(override val id: String) : Holder

    /** A player in office or running ([com.creativegrpcx.cutetownlife.core.sim.Player.id]). */
    @Serializable
    @SerialName("player")
    data class Player(override val id: String) : Holder
}

/** A player's run for [seat] (CTL-936, [Action.FileForOffice]) filed on [filedOn], promising [promise] (or nothing). */
@Serializable
data class Candidacy(val playerId: String, val seat: Seat, val promise: TownProject? = null, val filedOn: Int)

/** A human's vote (CTL-936, [Action.CastVote]): one choice for Chief (or none) and up to the council's seats. */
@Serializable
data class Ballot(val playerId: String, val chief: Holder? = null, val council: List<Holder> = emptyList())

/**
 * The village government (CTL-936, [GameState.offices]): the [chief], the [council] in seat order and the term's last
 * day [termEnds] ([GameDate.day], the year's last, Cool 28), the players who filed this term ([candidates], in filing
 * order) and the ballots humans cast on voting day ([ballots]). The night of [termEnds] counts the votes ([election])
 * and the next term starts the morning after ([withNewTerm]).
 */
@Serializable
data class Offices(
    val chief: Holder,
    val council: List<Holder>,
    val termEnds: Int,
    val candidates: List<Candidacy> = emptyList(),
    val ballots: List<Ballot> = emptyList(),
    /**
     * The Treasurer (CTL-947, D-1402): Carmen to start ([GovernmentTunables.startingTreasurer]); the council names
     * another ([Change.Treasurer]). Kept across elections. A save before version 48 has Carmen.
     */
    val treasurer: Holder = Holder.Villager(DEFAULT_TREASURER),
    /**
     * Villager id -> the times a scandal's hearing caught them (CTL-958); at [DramaTunables.aiCaughtLimit] they don't
     * run or sit again from the year's end ([caughtOut]). Kept across terms.
     */
    val caught: Map<String, Int> = emptyMap(),
) {
    /** The seat [holder] holds now, or null. */
    fun seatOf(holder: Holder): Seat? = when (holder) {
        chief -> Seat.CHIEF
        in council -> Seat.COUNCILOR
        else -> null
    }

    companion object {
        /** A new world's government on [date]: Chief Rosa, Councilors Ben, Iris and Dante, to the year's last day. */
        fun starting(g: GovernmentTunables, date: GameDate): Offices = Offices(
            chief = Holder.Villager(g.startingChief),
            council = g.startingCouncil.take(g.councilSeats).map { Holder.Villager(it) },
            termEnds = yearEnd(date),
            treasurer = Holder.Villager(g.startingTreasurer),
        )

        /** The Treasurer of a save that has none (CTL-947): Carmen, as [GovernmentTunables.startingTreasurer]. */
        const val DEFAULT_TREASURER = "carmen"

        /** The last day ([GameDate.day]) of [date]'s year: Cool 28. */
        fun yearEnd(date: GameDate): Int = date.year * GameDate.DAYS_PER_YEAR
    }
}

/** A player's seat and the last day of its term (CTL-936, [Player.office]). */
@Serializable
data class Office(val seat: Seat, val termEnds: Int)

/** One candidate's count in a race (CTL-936): [votes] and their [percent] of the race's voters, rounded half up. */
@Serializable
data class CandidateVotes(val holder: Holder, val votes: Int, val percent: Int)

/**
 * One race of an election (CTL-936): [seat], the [voters] who voted (villagers and human ballots), every candidate's
 * count ([tally], most votes first) and the [winners] (one for Chief, the council's seats for councilors).
 */
@Serializable
data class RaceResult(val seat: Seat, val voters: Int, val tally: List<CandidateVotes>, val winners: List<Holder>)

/** An election's results (CTL-936, [NightSummary.election]): the [year] it closed and both races. */
@Serializable
data class ElectionResult(val year: Int, val chief: RaceResult, val council: RaceResult) {
    /** The race for [seat]. */
    fun race(seat: Seat): RaceResult = if (seat == Seat.CHIEF) chief else council

    /** The seat [holder] won, or null. */
    fun wonBy(holder: Holder): Seat? = when (holder) {
        in chief.winners -> Seat.CHIEF
        in council.winners -> Seat.COUNCILOR
        else -> null
    }
}

/** The place id [Rejection.NotHere] names for the chief desk (CTL-936). */
const val VILLAGE_HALL_PLACE = "village-hall"

/** The day ([GameDate.day]) filing for the coming election closes: the term's last season's [GovernmentTunables.filingCloseDay]. */
fun GameState.filingCloses(): Int = offices.termEnds - GameDate.DAYS_PER_SEASON + tunables.government.filingCloseDay

/** The days [player] has lived in the village, today included (joined on day 1: day 30 is the 30th). */
fun GameState.daysInVillage(player: Player): Int = date.day - player.joinedDay + 1

/** True on the term's last day when a player filed: an election is held (CTL-936). */
fun GameState.votingToday(): Boolean = date.day == offices.termEnds && offices.candidates.isNotEmpty()

/** True while the chief desk is open at [clock] ([GovernmentTunables.hallOpens] up to [GovernmentTunables.hallCloses]). */
fun GovernmentTunables.hallOpen(clock: Clock): Boolean = clock >= hallOpens && clock < hallCloses

/** Why [player] can't file for [seat] promising [promise] now, or null when they can (CTL-936, [Action.FileForOffice]). */
fun GameState.fileRefusal(player: Player, seat: Seat, promise: TownProject?): Rejection? {
    val g = tunables.government
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)

        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)

        daysInVillage(player) < g.daysToRun -> Rejection.TooNew(g.daysToRun, daysInVillage(player))

        date.day > filingCloses() -> Rejection.FilingClosed(GameDate(filingCloses()))

        offices.candidates.any { it.playerId == player.id } -> Rejection.AlreadyFiled

        promise != null && (promise in projects || promise !in g.projects || !projectOpen(promise)) ->
            Rejection.NotAProject(promise)

        else -> null
    }
}

/** Why [player] can't withdraw now, or null when they can (CTL-936, [Action.WithdrawCandidacy]). */
fun GameState.withdrawRefusal(player: Player): Rejection? {
    val g = tunables.government
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        offices.candidates.none { it.playerId == player.id } -> Rejection.NotFiled
        date.day > filingCloses() -> Rejection.FilingClosed(GameDate(filingCloses()))
        else -> null
    }
}

/**
 * The candidates for [seat] on this term's ballot (CTL-936): the AI incumbents of the race first (in seat order), then
 * the players who filed for it, in filing order. An AI official caught too often ([caughtOut], CTL-958) doesn't run. The AI incumbents stay on the ballot while fewer players filed (both
 * races together) than there are seats, or while fewer players run in this race than it has seats (D-1401 "on a
 * server": an AI holds its seat on the ballot while fewer players run than seats).
 */
fun GameState.ballotFor(seat: Seat): List<Holder> {
    val g = tunables.government
    val running = offices.candidates.filter { it.seat == seat }.map { Holder.Player(it.playerId) }
    val seats = if (seat == Seat.CHIEF) 1 else g.councilSeats
    val incumbents = (if (seat == Seat.CHIEF) listOf(offices.chief) else offices.council)
        .filterIsInstance<Holder.Villager>()
        .filter { !caughtOut(it) }
    val aiStays = offices.candidates.size < 1 + g.councilSeats || running.size < seats
    return (if (aiStays) incumbents else emptyList()) + running
}

/** Why [player] can't cast [chief] and [council] now, or null when they can (CTL-936, [Action.CastVote]). */
fun GameState.voteRefusal(player: Player, chief: Holder?, council: List<Holder>): Rejection? {
    val g = tunables.government
    val chiefBallot = ballotFor(Seat.CHIEF)
    val councilBallot = ballotFor(Seat.COUNCILOR)
    val stranger = listOfNotNull(chief).firstOrNull { it !in chiefBallot }
        ?: council.firstOrNull { it !in councilBallot }
        ?: council.groupBy { it }.entries.firstOrNull { it.value.size > 1 }?.key
    return when {
        !player.human -> Rejection.HumansOnly
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !votingToday() -> Rejection.NotVotingDay(GameDate(offices.termEnds))
        player.clock < g.pollsOpen || player.clock >= g.pollsClose -> Rejection.PollsClosed(g.pollsOpen, g.pollsClose)
        offices.ballots.any { it.playerId == player.id } -> Rejection.AlreadyVoted
        stranger != null -> Rejection.NotACandidate(stranger.id)
        council.size > g.councilSeats -> Rejection.TooManyVotes(g.councilSeats)
        else -> null
    }
}

/**
 * [Action.FileForOffice]: [actor] runs for [seat] in this term's election, promising [promise]. Free; no clock or
 * stamina (an errand at the chief desk, as [Action.Donate] at the fund shelf).
 */
internal fun GameState.fileForOffice(actor: String, seat: Seat, promise: TownProject?): Outcome {
    fileRefusal(player(actor), seat, promise)?.let { return reject(it) }
    val filed = Candidacy(actor, seat, promise, filedOn = date.day)
    return Outcome(copy(offices = offices.copy(candidates = offices.candidates + filed)))
}

/** [Action.WithdrawCandidacy]: [actor]'s candidacy comes off the ballot; they may file again until filing closes. */
internal fun GameState.withdrawCandidacy(actor: String): Outcome {
    withdrawRefusal(player(actor))?.let { return reject(it) }
    return Outcome(copy(offices = offices.copy(candidates = offices.candidates.filter { it.playerId != actor })))
}

/** [Action.CastVote]: [actor]'s ballot, counted with the villagers' on the night ([election]). No clock or stamina. */
internal fun GameState.castVote(actor: String, chief: Holder?, council: List<Holder>): Outcome {
    voteRefusal(player(actor), chief, council)?.let { return reject(it) }
    return Outcome(copy(offices = offices.copy(ballots = offices.ballots + Ballot(actor, chief, council))))
}

/**
 * The votes of the night of the term's last day (CTL-936, [NightStep.ELECTION]), or null when no player filed (the
 * incumbents stay, no result). Each present villager votes for the Chief and for the council's seats by each
 * candidate's score plus a roll 0..[GovernmentTunables.voteNoise] from its own stream (the world seed, the year and the
 * villager, [voteRoll]): a player's score is its reputation, plus [GovernmentTunables.promiseBonus] when its promise was
 * built during the term; an AI Chief's [GovernmentTunables.aiChiefScore], an AI councilor's
 * [GovernmentTunables.aiCouncilScore]. Each human's ballot adds one vote. Ties go to the incumbent, then the earlier
 * filing.
 */
fun GameState.election(): ElectionResult? {
    if (offices.candidates.isEmpty()) return null
    val g = tunables.government
    val chiefBallot = ballotFor(Seat.CHIEF)
    val councilBallot = ballotFor(Seat.COUNCILOR)
    val chiefVotes = mutableMapOf<Holder, Int>()
    val councilVotes = mutableMapOf<Holder, Int>()
    val voters = Villagers.ALL.filter { it.present }
    voters.forEach { villager ->
        val random = SeededRandom(voteSeed(villager.id))
        val chiefPick = chiefBallot.map { it to score(it, Seat.CHIEF) + random.nextInt(0, g.voteNoise + 1) }
        chiefPick.sortedWith(ballotOrder(Seat.CHIEF)).firstOrNull()?.let { (holder, _) ->
            chiefVotes[holder] = (chiefVotes[holder] ?: 0) + 1
        }
        val councilPick = councilBallot.map { it to score(it, Seat.COUNCILOR) + random.nextInt(0, g.voteNoise + 1) }
        councilPick.sortedWith(ballotOrder(Seat.COUNCILOR)).take(g.councilSeats).forEach { (holder, _) ->
            councilVotes[holder] = (councilVotes[holder] ?: 0) + 1
        }
    }
    offices.ballots.forEach { ballot ->
        ballot.chief?.let { chiefVotes[it] = (chiefVotes[it] ?: 0) + 1 }
        ballot.council.forEach { councilVotes[it] = (councilVotes[it] ?: 0) + 1 }
    }
    val counted = voters.size + offices.ballots.size
    return ElectionResult(
        year = GameDate(offices.termEnds).year,
        chief = race(Seat.CHIEF, chiefBallot, chiefVotes, counted, seats = 1),
        council = race(Seat.COUNCILOR, councilBallot, councilVotes, counted, seats = g.councilSeats),
    )
}

/** One race counted: every candidate on [ballot] with its votes, most first (ties as [ballotOrder]), the top [seats] win. */
private fun GameState.race(
    seat: Seat,
    ballot: List<Holder>,
    votes: Map<Holder, Int>,
    voters: Int,
    seats: Int,
): RaceResult {
    val ranked = ballot.map { it to (votes[it] ?: 0) }.sortedWith(ballotOrder(seat))
    return RaceResult(
        seat = seat,
        voters = voters,
        tally = ranked.map { (holder, n) ->
            CandidateVotes(holder, n, if (voters == 0) 0 else roundDiv(n * 100L, voters.toLong()).toInt())
        },
        winners = ranked.take(seats).map { it.first },
    )
}

/** Higher value first; ties to the race's incumbent, then the earlier filing (AI incumbents, unfiled, first). */
private fun GameState.ballotOrder(seat: Seat): Comparator<Pair<Holder, Int>> =
    compareByDescending<Pair<Holder, Int>> { it.second }
        .thenBy { if (offices.seatOf(it.first) == seat) 0 else 1 }
        .thenBy { (holder, _) -> offices.candidates.indexOfFirst { it.playerId == holder.id } }

/** [holder]'s score in the race for [seat] (CTL-936). */
private fun GameState.score(holder: Holder, seat: Seat): Int {
    val g = tunables.government
    return when (holder) {
        is Holder.Villager -> if (seat == Seat.CHIEF) g.aiChiefScore else g.aiCouncilScore

        is Holder.Player -> {
            val player = players.firstOrNull { it.id == holder.id } ?: return 0
            val promise = offices.candidates.firstOrNull { it.playerId == holder.id }?.promise
            player.reputation + if (promise != null && promise in projects) g.promiseBonus else 0
        }
    }
}

/** The seed of [villagerId]'s votes this term: the world seed, the term's year and the villager only. */
private fun GameState.voteSeed(villagerId: String): Int =
    mix(mix(mix(worldSeed, ELECTION_STREAM), GameDate(offices.termEnds).year), voterSalt(villagerId))

/** [villagerId]'s first roll this term, for tests: the same seed always rolls the same. */
internal fun GameState.voteRoll(villagerId: String): Int =
    SeededRandom(voteSeed(villagerId)).nextInt(0, tunables.government.voteNoise + 1)

private fun voterSalt(id: String): Int = id.fold(VOTER_SALT) { h, c -> h * 31 + c.code }

/** Salt for the villagers' votes (CTL-936), so the election never moves the game's own stream. */
private const val ELECTION_STREAM = 0x0E1E_C710
private const val VOTER_SALT = 0x0B41_107

/**
 * The term's handover the night of its last day (CTL-936, [NightStep.YEAR_END]): the winners of [result] take their
 * seats from the morning (a seat nobody won goes back to the villager who held it at the start, [GovernmentTunables]'
 * starting holders), or with no result the incumbents stay; the next term ends a year later, the candidates and
 * ballots are cleared, and each player's [Player.office] follows.
 */
internal fun GameState.withNewTerm(result: ElectionResult?): GameState {
    val g = tunables.government
    val ends = offices.termEnds + GameDate.DAYS_PER_YEAR
    val chief = result?.chief?.winners?.firstOrNull() ?: if (result == null) offices.chief else null
    val council = result?.council?.winners ?: offices.council
    val seatedChief = chief ?: Holder.Villager(g.startingChief)
    val spares = g.startingCouncil.map { Holder.Villager(it) }
        .filter { it != seatedChief && it !in council }
    val (cleanChief, cleanCouncil) = withoutCaughtOut(seatedChief, (council + spares).take(g.councilSeats))
    val next = Offices(
        chief = cleanChief,
        council = cleanCouncil,
        termEnds = ends,
        treasurer = offices.treasurer,
        caught = offices.caught,
    )
    return copy(
        offices = next,
        // The election's counts stay for a recall's successor (CTL-947); a recall and its askers end with the term.
        lastElection = result ?: lastElection,
        recall = null,
        recallAskers = emptyList(),
        players = players.map { player ->
            val seat = next.seatOf(Holder.Player(player.id))
            player.copy(office = seat?.let { Office(it, ends) })
        },
    )
}

/**
 * The seats with no AI official caught too often (CTL-958, [caughtOut]): such a Chief's seat goes to the top AI
 * councilor not caught out (else a starting villager not caught out), and such a councilor's seat to a starting
 * councilor not caught out and not seated (none left: a present villager, in roster order).
 */
private fun GameState.withoutCaughtOut(chief: Holder, council: List<Holder>): Pair<Holder, List<Holder>> {
    val g = tunables.government
    var seatedChief = chief
    var seated = council
    val starting = (listOf(g.startingChief) + g.startingCouncil).map { Holder.Villager(it) }.filter { !caughtOut(it) }
    if (caughtOut(seatedChief)) {
        val top = seated.firstOrNull { it is Holder.Villager && !caughtOut(it) }
            ?: starting.firstOrNull { it !in seated }
        if (top != null) {
            seatedChief = top
            seated = seated - top
        }
    }
    seated = seated.filter { !caughtOut(it) }
    // Starting councilors first; when none is left, the present villagers in roster order fill the seats.
    val spares = (g.startingCouncil + Villagers.ALL.filter { it.present }.map { it.id })
        .map { Holder.Villager(it) }
        .distinct()
        .filter { !caughtOut(it) && it != seatedChief && it !in seated }
    return seatedChief to (seated + spares).take(g.councilSeats)
}

/**
 * The honoraria on a Sunday's night (CTL-936, in [NightStep.CASH_FLOWS]): out of the Village Fund, what it holds, the
 * Chief first, then the councilors in seat order: [GovernmentTunables.chiefHonorariumPesos] and
 * [GovernmentTunables.councilorHonorariumPesos] to player office holders ([MoneyFlow.HONORARIUM], debt first; the
 * Fund book's [FundLine.HONORARIA]), then a player Treasurer's [GovernmentTunables.treasurerSalaryPesos] (CTL-947,
 * [FundLine.SALARIES], [MoneyFlow.HONORARIUM]). AI holders draw nothing.
 */
internal fun GameState.honorariaPaid(): GameState {
    if (date.weekday != Weekday.SUNDAY) return this
    val g = tunables.government
    val due = listOf(Triple(offices.chief, g.chiefHonorariumPesos, FundLine.HONORARIA)) +
        offices.council.map { Triple(it, g.councilorHonorariumPesos, FundLine.HONORARIA) } +
        Triple(offices.treasurer, g.treasurerSalaryPesos, FundLine.SALARIES)
    return due.fold(this) { state, (holder, pesos, line) ->
        if (holder !is Holder.Player || state.players.none { it.id == holder.id }) return@fold state
        val paid = minOf(pesos, state.villageFund).coerceAtLeast(0)
        if (paid == 0L) return@fold state
        state.fundMoved(line, paid, holder.id)
            .updatePlayer(holder.id) { it.earn(paid).flow(MoneyFlow.HONORARIUM, paid) }
    }
}
