package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.Candidacy
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.applyForPostRefusal
import com.creativegrpcx.cutetownlife.core.sim.askRecallRefusal
import com.creativegrpcx.cutetownlife.core.sim.ballotFor
import com.creativegrpcx.cutetownlife.core.sim.daysInVillage
import com.creativegrpcx.cutetownlife.core.sim.fileRefusal
import com.creativegrpcx.cutetownlife.core.sim.postHolders
import com.creativegrpcx.cutetownlife.core.sim.postShiftPay
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.projectOpen
import com.creativegrpcx.cutetownlife.core.sim.voteRefusal
import com.creativegrpcx.cutetownlife.core.sim.votingToday
import com.creativegrpcx.cutetownlife.core.sim.withdrawRefusal
import com.creativegrpcx.cutetownlife.core.ui.ASK_RECALL
import com.creativegrpcx.cutetownlife.core.ui.LEAVE_POST_LINE
import com.creativegrpcx.cutetownlife.core.ui.chiefTitle
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.leavePostTitle
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.postHoldersLine
import com.creativegrpcx.cutetownlife.core.ui.postLine
import com.creativegrpcx.cutetownlife.core.ui.postNeedLine
import com.creativegrpcx.cutetownlife.core.ui.recallAskersLine
import com.creativegrpcx.cutetownlife.core.ui.recallOpenLine
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.treasurerLine

// Offices and elections on screen (CTL-937, D-1401): the chief desk's Offices sheet, the filing sheet, the ballot.

/** The chief desk's top button, above Fund board (CTL-937). */
internal const val OFFICES_BUTTON = "Offices"

/** The sheet's title. */
internal const val OFFICES_TITLE = "Offices"

internal const val NO_PROMISE = "No promise"
internal const val SECRET_LINE = "Votes stay secret."
internal const val CAST_VOTE = "Cast your vote"
internal const val VOTED_LINE = "You voted today."

/** A seat's name on the sheets, the toasts and the People app. */
internal val Seat.seatTitle: String
    get() = when (this) {
        Seat.CHIEF -> "Chief"
        Seat.COUNCILOR -> "Councilor"
    }

/** The seat's name at [level]: the Chief's is the Mayor's from Town (CTL-996); the engine keeps [Seat.CHIEF]. */
internal fun Seat.titleAt(level: TownLevel): String = when (this) {
    Seat.CHIEF -> chiefTitle(level)
    Seat.COUNCILOR -> seatTitle
}

/** Which page of the Offices sheet is open: the offices, the filing sheet or the ballot. */
enum class OfficesPage { Home, Filing, Ballot }

/**
 * What the Offices sheet remembers while it is open (VM memory, not saved): the [page], the filing's [seat] and
 * [promise], and the ballot's picks ([chief] one, [council] up to the seats).
 */
data class OfficesView(
    val page: OfficesPage = OfficesPage.Home,
    val seat: Seat = Seat.COUNCILOR,
    val promise: TownProject? = null,
    val chief: Holder? = null,
    val council: List<Holder> = emptyList(),
)

/** A button of the sheet: its [label], and [why] it is Disabled when it is. */
data class OfficeButton(val label: String, val enabled: Boolean = true, val why: String? = null)

/** One line of "Your record": [text], with [done] once the line is met (the check shows in the text). */
data class RecordLine(val text: String, val done: Boolean = false)

/** A seat chip on the filing sheet. */
data class SeatChip(val seat: Seat, val label: String, val selected: Boolean)

/** A promise on the filing sheet: [project] null is "No promise". */
data class PromiseRow(val project: TownProject?, val label: String, val selected: Boolean)

/** The filing sheet: seat chips, the promise picker and **File · Councilor** ([file]), Disabled with the engine's why. */
data class FilingUi(val seats: List<SeatChip>, val promises: List<PromiseRow>, val file: OfficeButton)

/** A name on the ballot: the [holder], its [name] ("Rosa", "Mara (you)"), a [detail] line, picked or not. */
data class BallotChoice(
    val holder: Holder,
    val name: String,
    val detail: String,
    val selected: Boolean,
    val enabled: Boolean,
)

/** The ballot: one choice for Chief, up to the seats for Council, the secret line and **Cast your vote**. */
data class BallotUi(
    val chiefTitle: String,
    val chief: List<BallotChoice>,
    val councilTitle: String,
    val council: List<BallotChoice>,
    val secret: String,
    val cast: OfficeButton,
)

/**
 * The Offices sheet (CTL-937, D-1401): the [chief] line ("Chief: Rosa · to Cool 28"), the [council] line and its
 * [holders], the election [rule], [record] (days in the village, reputation, given to the Fund), your [standing] (the
 * seat you hold, or the run you filed), then [run] / [withdraw] / [vote] buttons or [voted]; [filing] and [ballot]
 * on their pages. [proposal]: the council's open proposal and its votes so far, for anyone (CTL-940; empty with none).
 */
data class OfficesUi(
    val page: OfficesPage,
    val chief: String,
    val council: String,
    val holders: List<String>,
    val rule: String,
    val record: List<RecordLine>,
    val standing: String?,
    val voted: String?,
    val run: OfficeButton?,
    val withdraw: OfficeButton?,
    val vote: OfficeButton?,
    val filing: FilingUi?,
    val ballot: BallotUi?,
    val proposal: List<String> = emptyList(),
    val treasurer: String = "",
    val recall: RecallSectionUi? = null,
    val posts: List<PostRowUi> = emptyList(),
)

/**
 * A public post on the Offices sheet (CTL-968, D-1401): its [title] and [line], the reputation it [need]s, who
 * [holders] it ("Tomas and you"), and **Apply** ([apply], Disabled with the engine's refusal) or **Leave** ([leave])
 * for the post the player holds.
 */
data class PostRowUi(
    val post: Post,
    val title: String,
    val line: String,
    val need: String,
    val holders: String,
    val apply: OfficeButton?,
    val leave: OfficeButton?,
)

/** The villager who has always held [post] (CTL-967: they keep it): Tomas the night watchman, Ivy the nurse. */
internal val Post.villagerHolder: String
    get() = when (this) {
        Post.WATCH -> "tomas"
        Post.HEALTH_WORKER -> "ivy"
    }

internal const val APPLY_BUTTON = "Apply"
internal const val LEAVE_BUTTON = "Leave"

/** The Offices sheet's Posts section for [player] (CTL-968): a row a post. */
internal fun GameState.postRows(player: Player): List<PostRowUi> = Post.entries.map { post ->
    val villager = Roster.byId(post.villagerHolder)?.takeIf { it.present }?.name
    val others = postHolders(post).filter { it.id != player.id }.map { it.name }
    val names = listOfNotNull(villager) + others + listOfNotNull("you".takeIf { player.post == post })
    val holds = player.post == post
    val why = applyForPostRefusal(player, post)
    PostRowUi(
        post = post,
        title = post.title,
        line = postLine(post, postShiftPay(player, post)),
        need = postNeedLine(tunables.government.postMinReputation),
        holders = postHoldersLine(names),
        apply = if (holds) null else OfficeButton(APPLY_BUTTON, why == null, why?.officeWhy()),
        leave = if (holds) OfficeButton(LEAVE_BUTTON) else null,
    )
}

/** The Leave question (CTL-968): a ConfirmDialog, **Not now** / **Leave**. */
data class LeavePostUi(val post: Post, val title: String = leavePostTitle(post), val message: String = LEAVE_POST_LINE)

/**
 * The Offices sheet's recall part (CTL-948), while a player is Chief or a recall is open: its [lines] ("2 of 3 have
 * asked", "Recall vote open · closes Rainy 20") and **Ask for a recall** ([ask]) for anyone but the Chief.
 */
data class RecallSectionUi(val lines: List<String>, val ask: OfficeButton?)

/** The Offices sheet's recall part for [player], or null while the Chief is a villager and no recall is open. */
internal fun GameState.recallSection(player: Player): RecallSectionUi? {
    val open = recall
    val chief = offices.chief
    if (open == null && chief !is Holder.Player) return null
    val isChief = chief == Holder.Player(player.id)
    if (open != null) {
        return RecallSectionUi(
            listOfNotNull(recallOpenLine(GameDate(open.closesOn).dayLabel), RECALL_IN_MESSAGES.takeIf { !isChief }),
            null,
        )
    }
    val needed = tunables.government.recallAskers
    val line = recallAskersLine(recallAskers.size, needed)
    if (isChief) return RecallSectionUi(listOf(line), null)
    val why = askRecallRefusal(player)
    return RecallSectionUi(listOf(line), OfficeButton(ASK_RECALL, why == null, why?.officeWhy()))
}

internal const val RECALL_IN_MESSAGES = "Vote on your phone, in Messages."

/** [holder]'s name: the villager's, the player's, or [you] for the viewer. */
internal fun GameState.holderName(holder: Holder, viewer: Player, you: String = "you"): String = when (holder) {
    is Holder.Villager -> Roster.byId(holder.id)?.name ?: holder.id

    is Holder.Player ->
        if (holder.id == viewer.id) you else players.firstOrNull { it.id == holder.id }?.name ?: holder.id
}

/** "Ben, Iris and Dante". */
internal fun List<String>.joinedNames(): String = when (size) {
    0 -> ""
    1 -> first()
    else -> dropLast(1).joinToString(", ") + " and " + last()
}

/** What [player] has given the Fund: the Fund book's donations by them (the book keeps its newest entries). */
internal fun GameState.givenToFund(player: Player): Long =
    fundBook.entries.filter { it.line == FundLine.DONATIONS && it.who == player.id }.sumOf { it.pesos }

/** A refusal of filing, withdrawing or voting as a Disabled reason. */
internal fun Rejection.officeWhy(): String = when (this) {
    is Rejection.HallClosed -> "Hall open ${opens.short()} to ${closes.short()}"
    is Rejection.TooNew -> "$needed days in the village to run (you have $days)"
    is Rejection.FilingClosed -> "Filing closed on ${closedOn.dayLabel}"
    Rejection.AlreadyFiled -> "Already filed"
    Rejection.NotFiled -> "You haven't filed"
    is Rejection.NotAProject -> "Already built"
    is Rejection.NotVotingDay -> "Voting is on ${day.dayLabel}"
    is Rejection.PollsClosed -> "Polls open ${opens.short()} to ${closes.short()}"
    Rejection.AlreadyVoted -> "You voted"
    is Rejection.NotACandidate -> "Not on the ballot"
    is Rejection.TooManyVotes -> "Up to $max council votes"
    is Rejection.NotHere -> "Go to the Village Hall"
    Rejection.AlreadyAsked -> "You asked"
    Rejection.RecallOpen -> "A recall is open"
    Rejection.IsChief -> "You're the Chief"
    Rejection.NoPlayerChief -> "Only a player Chief"
    is Rejection.ReputationTooLow -> "Reputation $needed needed (you have $have)"
    is Rejection.HasPost -> "One post at a time"
    else -> message()
}

/** "Voting day: the Hall is open 6:00 to 18:00." while an election is held today, else null. */
internal fun GameState.votingLine(): String? {
    if (!votingToday()) return null
    val g = tunables.government
    return "Voting day: the Hall is open ${g.pollsOpen.short()} to ${g.pollsClose.short()}."
}

private fun TownProject.promiseLabel(state: GameState): String = "$title · ${pesos(state.projectCost(this))}"

/** "You're running for Councilor · promise: road repair". */
private fun GameState.runningLine(c: Candidacy): String {
    val promise = c.promise?.let { "promise: ${it.title.lowercase()}" } ?: "no promise"
    return "You're running for ${c.seat.titleAt(townLevel)} · $promise"
}

/** The projects a candidate can promise: the Village list not built yet, in the AI Chief's order. */
internal fun GameState.promisable(): List<TownProject> =
    tunables.government.projectOrder.filter { it !in projects && it in tunables.government.projects && projectOpen(it) }

/** The Offices sheet for [player] at [view]. */
fun GameState.officesSheet(player: Player, view: OfficesView): OfficesUi {
    val g = tunables.government
    val days = daysInVillage(player)
    val filed = offices.candidates.firstOrNull { it.playerId == player.id }
    val voted = offices.ballots.any { it.playerId == player.id }
    val voting = votingToday()
    val office = player.office
    val standing = when {
        filed != null -> runningLine(filed)
        office != null -> "You're the ${office.seat.titleAt(townLevel)} · to ${GameDate(office.termEnds).dayLabel}"
        else -> null
    }
    val withdrawWhy = withdrawRefusal(player)
    val voteWhy = voteRefusal(player, null, emptyList())
    return OfficesUi(
        page = view.page,
        chief = "${chiefTitle(
            townLevel,
        )}: ${holderName(offices.chief, player)} · to ${GameDate(offices.termEnds).dayLabel}",
        council = "Council: ${g.councilSeats} seats",
        holders = offices.council.map { holderName(it, player) },
        rule = "Elections at the end of each year. ${g.daysToRun} days in the village to run.",
        record = listOf(
            if (days >= g.daysToRun) {
                RecordLine("Days in the village: $days ✓", done = true)
            } else {
                RecordLine("Days in the village: $days of ${g.daysToRun}")
            },
            RecordLine("Reputation: ${player.reputation}"),
            RecordLine("Given to the Fund: ${pesos(givenToFund(player))}"),
        ),
        standing = standing,
        voted = VOTED_LINE.takeIf { voted },
        run = OfficeButton("Run for office").takeIf { filed == null },
        withdraw = OfficeButton("Withdraw", withdrawWhy == null, withdrawWhy?.officeWhy()).takeIf { filed != null },
        vote = OfficeButton("Vote", voteWhy == null, voteWhy?.officeWhy()).takeIf { voting && !voted },
        filing = filingUi(player, view).takeIf { view.page == OfficesPage.Filing },
        ballot = ballotUi(player, view).takeIf { view.page == OfficesPage.Ballot },
        proposal = proposalRows(),
        treasurer = treasurerLine(treasurerName(offices.treasurer)),
        recall = recallSection(player),
        posts = postRows(player),
    )
}

private fun GameState.filingUi(player: Player, view: OfficesView): FilingUi {
    val refusal = fileRefusal(player, view.seat, view.promise)
    return FilingUi(
        seats = Seat.entries.map { SeatChip(it, it.titleAt(townLevel), it == view.seat) },
        promises = listOf(PromiseRow(null, NO_PROMISE, view.promise == null)) +
            promisable().map { PromiseRow(it, it.promiseLabel(this), it == view.promise) },
        file = OfficeButton("File · ${view.seat.titleAt(townLevel)}", refusal == null, refusal?.officeWhy()),
    )
}

/** The ballot's picks kept to who is on it: one for Chief, at most the seats for Council. */
private fun GameState.picks(view: OfficesView): Pair<Holder?, List<Holder>> {
    val chiefBallot = ballotFor(Seat.CHIEF)
    val councilBallot = ballotFor(Seat.COUNCILOR)
    return view.chief?.takeIf { it in chiefBallot } to
        view.council.filter { it in councilBallot }.distinct().take(tunables.government.councilSeats)
}

private fun GameState.ballotUi(player: Player, view: OfficesView): BallotUi {
    val g = tunables.government
    val (chief, council) = picks(view)
    fun detail(holder: Holder): String {
        val c = offices.candidates.firstOrNull { it.playerId == holder.id }
        return when {
            c == null -> "Incumbent"
            else -> c.promise?.let { "Promise: ${it.title.lowercase()}" } ?: "No promise"
        }
    }
    fun name(holder: Holder) = holderName(holder, player, you = "${player.name} (you)")
    val full = council.size >= g.councilSeats
    return BallotUi(
        chiefTitle = chiefTitle(townLevel),
        chief = ballotFor(Seat.CHIEF).map { BallotChoice(it, name(it), detail(it), it == chief, enabled = true) },
        councilTitle = "Council · up to ${g.councilSeats}",
        council = ballotFor(Seat.COUNCILOR).map {
            BallotChoice(it, name(it), detail(it), it in council, enabled = it in council || !full)
        },
        secret = SECRET_LINE,
        cast = voteRefusal(player, chief, council).let {
            OfficeButton(CAST_VOTE, it == null, it?.officeWhy())
        },
    )
}

/** The ballot's picks as the engine takes them. */
internal fun GameState.ballotOf(view: OfficesView): Pair<Holder?, List<Holder>> = picks(view)

/** [view] with [holder] toggled in [seat]'s race: one for Chief (another replaces it), up to the seats for Council. */
internal fun GameState.picked(view: OfficesView, seat: Seat, holder: Holder): OfficesView {
    val (chief, council) = picks(view)
    return if (seat == Seat.CHIEF) {
        view.copy(chief = if (chief == holder) null else holder, council = council)
    } else {
        val next = when {
            holder in council -> council - holder
            council.size < tunables.government.councilSeats -> council + holder
            else -> council
        }
        view.copy(chief = chief, council = next)
    }
}

/** "You filed for Councilor." */
internal fun filedToast(seat: Seat, level: TownLevel = TownLevel.VILLAGE): String =
    "You filed for ${seat.titleAt(level)}."

internal const val WITHDREW_TOAST = "You withdrew from the race."
internal const val VOTE_TOAST = "Your vote is cast."

/** People: [role] with the seat a villager holds, unless the role already says it ("Councilor", "Village Chief"). */
internal fun GameState.roleWithOffice(villagerId: String, role: String): String {
    val seat = offices.seatOf(Holder.Villager(villagerId)) ?: return role
    val title = seat.titleAt(townLevel)
    // The role may still say "Village Chief" at Town: it reads "Village Mayor" there.
    val said = if (townLevel >= TownLevel.TOWN) role.replace(Seat.CHIEF.seatTitle, title) else role
    return if (said.contains(title)) said else "$said · $title"
}
