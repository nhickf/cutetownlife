package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.CouncilResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ProjectSize
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.proposeRefusal
import com.creativegrpcx.cutetownlife.core.sim.rateNext
import com.creativegrpcx.cutetownlife.core.sim.rateNow
import com.creativegrpcx.cutetownlife.core.sim.rateSeasonEstimate
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.text
import com.creativegrpcx.cutetownlife.core.ui.title

// The Chief's desk on screen (CTL-939, D-1402): the desk sheet, a rate, the next project, the open proposal, and the
// council's result the morning after.

/** The chief desk's button for a player Chief, above Offices (CTL-939). */
internal const val CHIEF_DESK_BUTTON = "Chief's desk"

/** The sheet's title. */
internal const val CHIEF_DESK_TITLE = "Chief's desk"

internal const val SEND_TO_COUNCIL = "Send to the council"
internal const val RATES_NOTE = "Villagers like lower rates; the Fund likes higher ones."
internal const val CAN_PAY_NOW = "Can pay now"
internal const val ALL_PROJECTS = "All"
internal const val NONE_PAYABLE = "The Fund can't pay for any yet. Try All."
internal const val ALL_BUILT = "All built"
internal const val PICK_A_PROJECT = "Pick a project"
internal const val SENT_TOAST = "Sent to the council. Votes close tonight."

/** A rate's name on the desk: "Stall rent". */
internal val Rate.title: String
    get() = when (this) {
        Rate.STALL_RENT -> "Stall rent"
        Rate.PLOT_RENT -> "Plot rent"
        Rate.SALES_TAX -> "Sales tax"
        Rate.LAND_TAX -> "Land tax"
        Rate.PERMITS -> "Permits"
    }

/** A project's size on the desk. */
internal val ProjectSize.title: String
    get() = when (this) {
        ProjectSize.SMALL -> "Small"
        ProjectSize.MEDIUM -> "Medium"
        ProjectSize.BIG -> "Big"
    }

/** Which page of the desk is open: the rows, a rate, or the next project. */
enum class DeskPage { Home, Rate, Project }

/**
 * What the desk remembers while it is open (VM memory, not saved): the [page], the [rate] being set and its [percent]
 * draft (null: the rate's next-season percent), the [project] picked and the [canPayOnly] chip.
 */
data class ChiefDeskView(
    val page: DeskPage = DeskPage.Home,
    val rate: Rate? = null,
    val percent: Int? = null,
    val project: TownProject? = null,
    val canPayOnly: Boolean = true,
)

/** A row of the desk: the [rate] it opens (null: the next project), its [title] and [value] ("100% → 110% from …"). */
data class DeskRowUi(val rate: Rate?, val title: String, val value: String)

/**
 * A rate's page: [percents] ("100% → 110%"), [amounts] ("₱100 a night → ₱110"), the [estimate] line, **−10%** ([down])
 * and **+10%** ([up]), each Disabled at the band's edge with [limit] ("At most ±20%"), the [notes], and [send].
 */
data class RateSheetUi(
    val rate: Rate,
    val title: String,
    val percents: String,
    val amounts: String,
    val estimate: String,
    val down: OfficeButton,
    val up: OfficeButton,
    val limit: String?,
    val notes: List<String>,
    val send: OfficeButton,
)

/** A project on the next-project page: [cost] after inflation, [detail] (size and residents), [opens], picked or not. */
data class ProjectPickRow(
    val project: TownProject,
    val name: String,
    val cost: String,
    val detail: String,
    val opens: String?,
    val affordable: Boolean,
    val selected: Boolean,
)

/** The next-project page: the **Can pay now** / **All** chips ([canPayOnly]), the [rows] (or [empty]), and [send]. */
data class ProjectPickUi(
    val canPayOnly: Boolean,
    val rows: List<ProjectPickRow>,
    val empty: String?,
    val send: OfficeButton,
)

/**
 * The Chief's desk (CTL-939, D-1402): the Fund's balance ([fund]), the [open] proposal's line while one waits for the
 * council, the [rows] (the next project, then the five rates); [rate] and [project] on their pages.
 */
data class ChiefDeskUi(
    val page: DeskPage,
    val fund: String,
    val open: String?,
    val rows: List<DeskRowUi>,
    val rate: RateSheetUi?,
    val project: ProjectPickUi?,
)

/** Whether [player] holds the Chief's seat: only then the desk shows **Chief's desk**. */
internal fun GameState.isPlayerChief(player: Player): Boolean = offices.chief == Holder.Player(player.id)

/** The first day of the season after [date]'s: "Typhoon 1". */
internal fun nextSeasonStart(date: GameDate): GameDate =
    GameDate((date.day - 1) / GameDate.DAYS_PER_SEASON * GameDate.DAYS_PER_SEASON + GameDate.DAYS_PER_SEASON + 1)

/** A proposal refused, as a Disabled reason on the desk. */
internal fun GameState.deskWhy(refusal: Rejection): String {
    val g = tunables.government
    return when (refusal) {
        Rejection.NotChief -> "Only the Chief proposes"

        is Rejection.NotHere -> "Go to the Village Hall"

        is Rejection.HallClosed -> "Hall open ${refusal.opens.short()} to ${refusal.closes.short()}"

        Rejection.ProposalOpen -> "One vote at a time"

        is Rejection.OutOfRange -> if (refusal.percent in g.rateMinPercent..g.rateMaxPercent &&
            (refusal.percent - 100) % g.rateStepPercent == 0
        ) {
            "Pick a new rate"
        } else {
            limitLine()
        }

        is Rejection.NotAProject -> "Can't start that one"

        else -> refusal.message()
    }
}

/** "At most ±20%": the band's widest step from the default. */
private fun GameState.limitLine(): String {
    val g = tunables.government
    return "At most ±${maxOf(g.rateMaxPercent - 100, 100 - g.rateMinPercent)}%"
}

/** [num] / [den] with at most two decimals: 2.2, 0.8, 1. */
private fun decimal(num: Long, den: Long): String {
    val hundredths = (num * 200 + den) / (2 * den)
    val whole = hundredths / 100
    val frac = hundredths % 100
    return when {
        frac == 0L -> "$whole"
        frac % 10 == 0L -> "$whole.${frac / 10}"
        else -> "$whole.${frac.toString().padStart(2, '0')}"
    }
}

private fun half(pesos: Long, percent: Int): Long = (pesos * percent * 2 + 100) / 200

/** What [rate] costs at [percent]: the amount ("₱110", "2.2%") and the unit after it ("a night", "of stall sales"). */
internal fun GameState.rateAmount(rate: Rate, percent: Int): Pair<String, String> {
    val t = tunables
    return when (rate) {
        Rate.STALL_RENT -> pesos(half(t.stallRent, percent)) to "a night"
        Rate.PLOT_RENT -> pesos(half(t.plotRentPerSeason, percent)) to "a plot a season"
        Rate.SALES_TAX -> "${decimal(t.salesTaxPercent.toLong() * percent, 100)}%" to "of stall sales"
        Rate.LAND_TAX -> "${decimal(t.landTaxPermille.toLong() * percent, 1_000)}%" to "of property"
        Rate.PERMITS -> pesos(inflated(half(t.livestock.livestockPermitPrice, percent))) to "livestock permit"
    }
}

/** "100%", or "100% → 110% from Typhoon 1" while the council passed a new one. */
private fun GameState.rateValue(rate: Rate): String {
    val now = rateNow(rate)
    val next = rateNext(rate)
    return if (next == now) "$now%" else "$now% → $next% from ${nextSeasonStart(date).dayLabel}"
}

/** The project the village starts next: the council's choice, else the AI order's next not built, running or skipped. */
internal fun GameState.nextProjectLine(): String {
    val g = tunables.government
    fun open(p: TownProject) = p !in projects && p in g.projects && p != townProject?.project
    chosenProject?.takeIf { open(it) }?.let { return "Chosen: ${it.title}" }
    val order = g.projectOrder.filter { open(it) }
    val next = order.firstOrNull { it !in skippedOnce } ?: order.firstOrNull() ?: return ALL_BUILT
    val chief = Roster.byId(g.startingChief)?.name ?: g.startingChief
    return "$chief's order: ${next.title}"
}

/** What a proposal changes, for the desk and the vote card: "Stall rent 110%", "Waiting shed next". */
internal fun Change.label(): String = when (this) {
    is Change.Rate -> "${rate.title} $percent%"
    is Change.NextProject -> "${project.title} next"
    is Change.FiestaBudget -> "Fiesta budget ${pesos(pesos)}"
    is Change.Treasurer -> "Treasurer"
}

/** "Sent: Stall rent 110%. Votes close tonight." for the Chief's own proposal, else "Council vote: …". */
private fun openLine(proposal: Proposal, player: Player): String {
    val head = if (proposal.by == player.id) "Sent" else "Council vote"
    return "$head: ${proposal.change.label()}. Votes close tonight."
}

/** The Chief's desk for [player] at [view]. */
fun GameState.chiefDesk(player: Player, view: ChiefDeskView): ChiefDeskUi {
    val rows = listOf(DeskRowUi(null, "Next project", nextProjectLine())) +
        Rate.entries.map { DeskRowUi(it, it.title, rateValue(it)) }
    return ChiefDeskUi(
        page = view.page,
        fund = "Village Fund ${pesos(villageFund)}",
        open = proposal?.let { openLine(it, player) },
        rows = rows,
        rate = view.rate?.takeIf { view.page == DeskPage.Rate }?.let { rateSheet(player, it, view.percent) },
        project = projectPick(player, view).takeIf { view.page == DeskPage.Project },
    )
}

/** The draft percent of [rate]: [percent] kept to the band, else the next season's. */
internal fun GameState.draftPercent(rate: Rate, percent: Int?): Int {
    val g = tunables.government
    return (percent ?: rateNext(rate)).coerceIn(g.rateMinPercent, g.rateMaxPercent)
}

private fun GameState.rateSheet(player: Player, rate: Rate, percent: Int?): RateSheetUi {
    val g = tunables.government
    val draft = draftPercent(rate, percent)
    val now = rateNow(rate)
    val (before, unit) = rateAmount(rate, now)
    val after = rateAmount(rate, draft).first
    val estimate = rateSeasonEstimate(rate, draft)
    val payers = when (estimate.payers) {
        0 -> "nobody pays it yet"
        1 -> "1 pays it"
        else -> "${estimate.payers} pay it"
    }
    val canDown = draft - g.rateStepPercent >= g.rateMinPercent
    val canUp = draft + g.rateStepPercent <= g.rateMaxPercent
    val limit = limitLine()
    val step = g.rateReputationPerStep
    val refusal = proposeRefusal(player, Change.Rate(rate, draft))
    return RateSheetUi(
        rate = rate,
        title = rate.title,
        percents = "$now% → $draft%",
        amounts = "$before $unit → $after",
        estimate = "≈ ${pesos(estimate.pesos)} a season to the Fund · $payers",
        down = OfficeButton("−${g.rateStepPercent}%", canDown, limit.takeIf { !canDown }),
        up = OfficeButton("+${g.rateStepPercent}%", canUp, limit.takeIf { !canUp }),
        limit = limit.takeIf { !canDown || !canUp },
        notes = listOf(RATES_NOTE, "Reputation −$step a step up, +$step a step down."),
        send = OfficeButton(SEND_TO_COUNCIL, refusal == null, refusal?.let { deskWhy(it) }),
    )
}

/** The projects the Chief can put next: the Village list not built and not running, in the AI Chief's order. */
internal fun GameState.deskProjects(): List<TownProject> {
    val g = tunables.government
    return g.projectOrder.filter { it !in projects && it in g.projects && it != townProject?.project }
}

private fun GameState.projectPick(player: Player, view: ChiefDeskView): ProjectPickUi {
    val all = deskProjects()
    val shown = if (view.canPayOnly) all.filter { projectCost(it) <= villageFund } else all
    val picked = view.project?.takeIf { it in shown }
    val send = if (picked == null) {
        proposal?.let { OfficeButton(SEND_TO_COUNCIL, false, deskWhy(Rejection.ProposalOpen)) }
            ?: OfficeButton(SEND_TO_COUNCIL, false, PICK_A_PROJECT)
    } else {
        proposeRefusal(player, Change.NextProject(picked)).let {
            OfficeButton(SEND_TO_COUNCIL, it == null, it?.let { r -> deskWhy(r) })
        }
    }
    return ProjectPickUi(
        canPayOnly = view.canPayOnly,
        rows = shown.map {
            val size = tunables.government.projects[it]?.size
            ProjectPickRow(
                project = it,
                name = it.title,
                cost = pesos(projectCost(it)),
                detail = listOfNotNull(size?.title, "+${projectResidents(it)} residents").joinToString(" · "),
                opens = it.opensLine(),
                affordable = projectCost(it) <= villageFund,
                selected = it == picked,
            )
        },
        empty = (if (view.canPayOnly) NONE_PAYABLE else ALL_BUILT).takeIf { shown.isEmpty() },
        send = send,
    )
}

/** The change [view] would send: the drafted rate, or the picked project while it is shown. */
internal fun GameState.deskChange(view: ChiefDeskView): Change? = when (view.page) {
    DeskPage.Home -> null

    DeskPage.Rate -> view.rate?.let { Change.Rate(it, draftPercent(it, view.percent)) }

    DeskPage.Project -> view.project?.takeIf { p ->
        p in deskProjects() && (!view.canPayOnly || projectCost(p) <= villageFund)
    }?.let { Change.NextProject(it) }
}

/**
 * The council's result as the morning's toast (CTL-939): the COUNCIL_RESULT notice's words ("The council approved
 * stall rent 110% (2–1).") and, for a rate that passed, when it starts (" From Typhoon 1."). [night] is the voting day.
 */
internal fun councilResultToast(result: CouncilResult, night: GameDate): String {
    val notice = Notice(
        night.day + 1,
        NoticeFrom.VILLAGE_HALL,
        NoticeKind.COUNCIL_RESULT,
        listOf(
            when (result.change) {
                is Change.Rate -> "rate"
                is Change.NextProject -> "project"
                is Change.FiestaBudget -> "fiesta"
                is Change.Treasurer -> "treasurer"
            },
            when (val c = result.change) {
                is Change.Rate -> c.rate.name
                is Change.NextProject -> c.project.name
                is Change.FiestaBudget -> c.pesos.toString()
                is Change.Treasurer -> c.holder.id
            },
            (result.change as? Change.Rate)?.percent?.toString().orEmpty(),
            result.yes.toString(),
            result.no.toString(),
            result.abstained.toString(),
            if (result.passed) "passed" else "rejected",
            result.by,
        ),
    ).text()
    return if (result.passed && result.change is Change.Rate) {
        "$notice From ${nextSeasonStart(night).dayLabel}."
    } else {
        notice
    }
}

/** The night summary's "New rates: stall rent 110%, sales tax 90%" on a rate's first night (CTL-939). */
internal fun newRatesLine(rates: Map<Rate, Int>): String? {
    if (rates.isEmpty()) return null
    return "New rates: " + Rate.entries.filter { it in rates }
        .joinToString(", ") { "${it.title.lowercase()} ${rates.getValue(it)}%" }
}
